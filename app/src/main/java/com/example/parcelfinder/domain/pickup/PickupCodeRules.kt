package com.example.parcelfinder.domain.pickup

data class PickupCodeValidation(
    val normalizedCode: String,
    val error: PickupCodeError? = null,
) {
    val isValid: Boolean
        get() = error == null
}

enum class PickupCodeError {
    EMPTY,
    UNSUPPORTED_CHARACTERS,
}

object PickupCodeRules {
    private val supportedPattern = Regex("[0-9-]+")

    /** 当前只做必要的标准化，让后续匹配规则可以独立演进。 */
    fun normalize(rawCode: String): String = rawCode.trim()

    fun validate(rawCode: String): PickupCodeValidation {
        val normalizedCode = normalize(rawCode)
        val error = when {
            normalizedCode.isEmpty() -> PickupCodeError.EMPTY
            !supportedPattern.matches(normalizedCode) -> PickupCodeError.UNSUPPORTED_CHARACTERS
            else -> null
        }

        return PickupCodeValidation(normalizedCode = normalizedCode, error = error)
    }
}
