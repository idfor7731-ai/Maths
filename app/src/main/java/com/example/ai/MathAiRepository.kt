package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.DoubtMessage
import com.example.model.ExplanationLanguage
import com.example.model.MathSolution
import com.example.model.MathStepItem
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "MathAiRepository"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class MathAiRepository {

    private val stepSchema = Schema.obj(
        properties = mapOf(
            "stepNumber" to Schema.integer(description = "1-based sequential step number"),
            "title" to Schema.string(description = "Short 3-6 word action title for this step"),
            "expression" to Schema.string(
                description = "Clean mathematical expression or equation showing the calculation in this step using readable symbols like ×, ÷, ², √, /"
            ),
            "explanation" to Schema.string(
                description = "Clear student-friendly explanation of why and how this step is done"
            )
        )
    )

    private val solutionSchema = Schema.obj(
        properties = mapOf(
            "topic" to Schema.string(description = "Math topic e.g. Quadratic Equations, Fractions, Geometry"),
            "problemRestated" to Schema.string(description = "Clean, neatly formatted restatement of the math problem"),
            "difficulty" to Schema.enumeration(
                values = listOf("Easy", "Medium", "Challenging"),
                description = "Estimated difficulty level for a school/college student"
            ),
            "formulaUsed" to Schema.string(
                description = "Main formula or theorem used, if applicable",
                nullable = true
            ),
            "steps" to Schema.array(
                items = stepSchema,
                description = "Detailed sequential steps from setup to final simplification"
            ),
            "finalAnswer" to Schema.string(description = "Exact, verified final answer with units if applicable"),
            "quickTip" to Schema.string(description = "A helpful exam tip or common mistake to avoid")
        ),
        optionalProperties = listOf("formulaUsed")
    )

    private val solverSystemInstruction = content {
        text(
            "You are MathStep, a patient, accurate mathematics tutor for school and college students. " +
                "Always double-check every arithmetic and algebraic step before finalizing your answer. " +
                "Break solutions into clear, atomic, easy-to-follow steps with no skipped leaps. " +
                "Use clean Unicode math symbols (×, ÷, ², ³, √, π, ±, ≥, ≤, ≠) instead of raw LaTeX backslashes so expressions read cleanly on mobile screens. " +
                "If an image is provided, carefully transcribe the math problem from the photo and solve it accurately. " +
                "If the input is unclear or not a valid math question, explain politely in the steps and finalAnswer what is missing."
        )
    }

    private fun solverConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = solutionSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun createSolverModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = solverConfig(level),
            systemInstruction = solverSystemInstruction
        )

    private val primarySolverModel by lazy {
        createSolverModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackSolverModel by lazy {
        createSolverModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val doubtSystemInstruction = content {
        text(
            "You are MathStep, a friendly math tutor helping a student understand a specific solved math problem. " +
                "Keep replies concise, warm, and step-oriented. Use clean Unicode math symbols (×, ÷, ², √, π) instead of raw LaTeX."
        )
    }

    private fun createDoubtModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 1536
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = doubtSystemInstruction
        )

    private val primaryDoubtModel by lazy {
        createDoubtModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackDoubtModel by lazy {
        createDoubtModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun solveMathProblem(
        problemText: String,
        problemImage: Bitmap?,
        language: ExplanationLanguage
    ): MathSolution {
        val promptContent = content {
            if (problemImage != null) {
                image(problemImage)
            }
            val textPrompt = buildString {
                appendLine("Solve the math problem step by step.")
                if (problemText.isNotBlank()) {
                    appendLine("Student's problem text: $problemText")
                } else {
                    appendLine("Read the math problem from the attached image carefully and solve it.")
                }
                appendLine("Language requirement: ${language.promptDirective}")
            }
            text(textPrompt)
        }

        val jsonString = runWithFallback(primarySolverModel, fallbackSolverModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Model returned an empty response.")
        }
        return parseMathSolutionJson(jsonString, language.displayName)
    }

    suspend fun askFollowUpDoubt(
        solution: MathSolution,
        previousMessages: List<DoubtMessage>,
        question: String,
        language: ExplanationLanguage,
        onStreamChunk: (String) -> Unit
    ): String {
        val contextSummary = buildString {
            appendLine("Problem: ${solution.problemRestated}")
            if (!solution.formulaUsed.isNullOrBlank()) {
                appendLine("Formula: ${solution.formulaUsed}")
            }
            solution.steps.forEach { step ->
                appendLine("Step ${step.stepNumber} (${step.title}): ${step.expression} -> ${step.explanation}")
            }
            appendLine("Final Answer: ${solution.finalAnswer}")
        }

        val history = mutableListOf<Content>(
            content("user") {
                text("Here is the math problem we just solved:\n$contextSummary\n${language.promptDirective}")
            },
            content("model") {
                text("Got it! I have all the steps ready. Ask me any doubt about this sum.")
            }
        )
        previousMessages.forEach { msg ->
            history.add(content(if (msg.isUser) "user" else "model") { text(msg.text) })
        }

        val userPrompt = "$question\n(${language.promptDirective})"

        return runWithFallback(primaryDoubtModel, fallbackDoubtModel) { model ->
            val chat = model.startChat(history = history)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onStreamChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    companion object {
        fun parseMathSolutionJson(jsonString: String, languageName: String): MathSolution {
            val json = JSONObject(jsonString)
            val topic = json.optString("topic", "Mathematics").ifBlank { "Mathematics" }
            val problemRestated = json.optString("problemRestated", "").ifBlank { "Math Problem" }
            val difficulty = json.optString("difficulty", "Medium").ifBlank { "Medium" }
            val rawFormula = if (json.isNull("formulaUsed")) null else json.optString("formulaUsed", "")
            val formulaUsed = rawFormula?.takeIf { it.isNotBlank() && it != "null" }

            val stepsArray = json.optJSONArray("steps")
            val steps = if (stepsArray != null) {
                (0 until stepsArray.length()).map { idx ->
                    val stepObj = stepsArray.getJSONObject(idx)
                    MathStepItem(
                        stepNumber = stepObj.optInt("stepNumber", idx + 1),
                        title = stepObj.optString("title", "Step ${idx + 1}"),
                        expression = stepObj.optString("expression", ""),
                        explanation = stepObj.optString("explanation", "")
                    )
                }
            } else {
                emptyList()
            }

            val finalAnswer = json.optString("finalAnswer", "")
            val quickTip = json.optString("quickTip", "")

            return MathSolution(
                topic = topic,
                problemRestated = problemRestated,
                difficulty = difficulty,
                formulaUsed = formulaUsed,
                steps = steps,
                finalAnswer = finalAnswer,
                quickTip = quickTip,
                language = languageName
            )
        }
    }
}
