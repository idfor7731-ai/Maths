package com.example.model

enum class ExplanationLanguage(val displayName: String, val promptDirective: String) {
    ENGLISH(
        displayName = "English",
        promptDirective = "Write all titles, explanations, and tips in clear, encouraging, student-friendly English."
    ),
    HINGLISH(
        displayName = "Hinglish",
        promptDirective = "Write explanations and tips in natural, easy-to-understand Hinglish (Hindi written in Roman/English script mixed with standard English math terms, e.g. 'Dono sides mein 5 add karein', 'Ab formula apply karte hain'). Keep step titles short and clear."
    ),
    HINDI(
        displayName = "Hindi",
        promptDirective = "Write explanations and tips in clear, simple Hindi (Devanagari script) while keeping mathematical expressions and symbols clean and readable."
    )
}

enum class LearningMode {
    FULL_STEPS,
    HINT_FIRST
}

data class MathStepItem(
    val stepNumber: Int,
    val title: String,
    val expression: String,
    val explanation: String
)

data class MathSolution(
    val id: Long = 0L,
    val topic: String,
    val problemRestated: String,
    val difficulty: String,
    val formulaUsed: String?,
    val steps: List<MathStepItem>,
    val finalAnswer: String,
    val quickTip: String,
    val language: String,
    val isBookmarked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class DoubtMessage(
    val id: String,
    val isUser: Boolean,
    val text: String
)

data class FormulaItem(
    val category: String,
    val name: String,
    val formula: String,
    val note: String,
    val practiceSum: String
)

object MathFormulasCatalog {
    val sampleSums: List<Pair<String, String>> = listOf(
        "Quadratic" to "2x² + 5x - 3 = 0",
        "Fractions" to "(3/4) + (5/6) × (2/5)",
        "Geometry" to "Find the area and circumference of a circle with radius 7 cm",
        "Word Problem" to "A train travels 180 km in 3 hours. Find its speed in m/s",
        "Percentage" to "If a jacket costs ₹1200 after a 20% discount, what was its original price?",
        "Calculus" to "Find d/dx (3x⁴ - 2x² + 7x - 5)"
    )

    val quickSymbols: List<String> = listOf(
        "+", "-", "×", "÷", "=", "x", "y", "²", "√", "(", ")", "/", "^", "π", "%"
    )

    val formulas: List<FormulaItem> = listOf(
        FormulaItem(
            category = "Algebra",
            name = "Quadratic Formula",
            formula = "x = (-b ± √(b² - 4ac)) / 2a",
            note = "Solves ax² + bx + c = 0 where a ≠ 0. Discriminant D = b² - 4ac.",
            practiceSum = "Solve x² - 7x + 12 = 0 using the quadratic formula"
        ),
        FormulaItem(
            category = "Algebra",
            name = "Square of Sum & Difference",
            formula = "(a + b)² = a² + 2ab + b²\n(a - b)² = a² - 2ab + b²",
            note = "Also remember: a² - b² = (a + b)(a - b).",
            practiceSum = "Expand and simplify (3x + 4)² - (2x - 1)²"
        ),
        FormulaItem(
            category = "Arithmetic",
            name = "Percentage Change",
            formula = "% Change = ((New - Old) / Old) × 100",
            note = "For profit/loss: Profit% = (Profit / Cost Price) × 100.",
            practiceSum = "A book bought for ₹250 is sold for ₹300. Find the profit percentage."
        ),
        FormulaItem(
            category = "Arithmetic",
            name = "Simple & Compound Interest",
            formula = "SI = (P × R × T) / 100\nCI Amount = P(1 + R/100)ⁿ",
            note = "P = Principal, R = Annual rate %, T or n = Time in years.",
            practiceSum = "Find compound interest on ₹5000 at 10% per annum for 2 years"
        ),
        FormulaItem(
            category = "Geometry",
            name = "Circle Area & Circumference",
            formula = "Area = πr²\nCircumference = 2πr",
            note = "Take π ≈ 22/7 when radius is a multiple of 7, otherwise 3.14.",
            practiceSum = "Find the radius of a circle whose circumference is 88 cm"
        ),
        FormulaItem(
            category = "Geometry",
            name = "Pythagoras Theorem",
            formula = "a² + b² = c²",
            note = "In a right-angled triangle, c is the hypotenuse (longest side).",
            practiceSum = "A ladder 13 m long reaches a wall 12 m high. How far is the foot from the wall?"
        ),
        FormulaItem(
            category = "Trigonometry",
            name = "Fundamental Identities",
            formula = "sin²θ + cos²θ = 1\n1 + tan²θ = sec²θ\n1 + cot²θ = csc²θ",
            note = "Also tanθ = sinθ / cosθ.",
            practiceSum = "If sinθ = 3/5 and θ is acute, find cosθ and tanθ"
        ),
        FormulaItem(
            category = "Calculus",
            name = "Power Rule (Derivative)",
            formula = "d/dx (xⁿ) = n · xⁿ⁻¹",
            note = "Derivative of any constant c is 0.",
            practiceSum = "Differentiate f(x) = 5x³ - 4x + 9 with respect to x"
        )
    )
}
