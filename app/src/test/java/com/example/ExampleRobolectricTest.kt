package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.MathAiRepository
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("MathStep", appName)
    }

    @Test
    fun `parse structured math solution json and round trip entity`() {
        val sampleJson = """
            {
              "topic": "Linear Equations",
              "problemRestated": "2x + 4 = 10",
              "difficulty": "Easy",
              "formulaUsed": null,
              "steps": [
                {
                  "stepNumber": 1,
                  "title": "Subtract 4 from both sides",
                  "expression": "2x = 10 - 4 = 6",
                  "explanation": "Dono sides se 4 minus karein."
                },
                {
                  "stepNumber": 2,
                  "title": "Divide by 2",
                  "expression": "x = 6 ÷ 2 = 3",
                  "explanation": "Ab x ki value nikalne ke liye 2 se divide karein."
                }
              ],
              "finalAnswer": "x = 3",
              "quickTip": "Put x = 3 back into 2x + 4 to verify: 2(3) + 4 = 10."
            }
        """.trimIndent()

        val parsed = MathAiRepository.parseMathSolutionJson(sampleJson, "Hinglish")
        assertEquals("Linear Equations", parsed.topic)
        assertEquals("2x + 4 = 10", parsed.problemRestated)
        assertNull(parsed.formulaUsed)
        assertEquals(2, parsed.steps.size)
        assertEquals("x = 3", parsed.finalAnswer)

        val roundTripped = parsed.toEntity().toDomain()
        assertEquals(parsed.topic, roundTripped.topic)
        assertEquals(parsed.steps.size, roundTripped.steps.size)
        assertEquals("x = 6 ÷ 2 = 3", roundTripped.steps[1].expression)
    }
}
