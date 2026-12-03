package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.MathSolution
import com.example.model.MathStepItem
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "solved_maths")
data class SolvedMathEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val topic: String,
    val problemRestated: String,
    val difficulty: String,
    val formulaUsed: String?,
    val stepsJson: String,
    val finalAnswer: String,
    val quickTip: String,
    val language: String,
    val isBookmarked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

fun SolvedMathEntity.toDomain(): MathSolution {
    val parsedSteps = runCatching {
        val array = JSONArray(stepsJson)
        (0 until array.length()).map { idx ->
            val obj = array.getJSONObject(idx)
            MathStepItem(
                stepNumber = obj.optInt("stepNumber", idx + 1),
                title = obj.optString("title", "Step ${idx + 1}"),
                expression = obj.optString("expression", ""),
                explanation = obj.optString("explanation", "")
            )
        }
    }.getOrDefault(emptyList())

    return MathSolution(
        id = id,
        topic = topic,
        problemRestated = problemRestated,
        difficulty = difficulty,
        formulaUsed = formulaUsed,
        steps = parsedSteps,
        finalAnswer = finalAnswer,
        quickTip = quickTip,
        language = language,
        isBookmarked = isBookmarked,
        createdAt = createdAt
    )
}

fun MathSolution.toEntity(): SolvedMathEntity {
    val array = JSONArray()
    steps.forEach { step ->
        array.put(
            JSONObject().apply {
                put("stepNumber", step.stepNumber)
                put("title", step.title)
                put("expression", step.expression)
                put("explanation", step.explanation)
            }
        )
    }
    return SolvedMathEntity(
        id = id,
        topic = topic,
        problemRestated = problemRestated,
        difficulty = difficulty,
        formulaUsed = formulaUsed,
        stepsJson = array.toString(),
        finalAnswer = finalAnswer,
        quickTip = quickTip,
        language = language,
        isBookmarked = isBookmarked,
        createdAt = createdAt
    )
}
