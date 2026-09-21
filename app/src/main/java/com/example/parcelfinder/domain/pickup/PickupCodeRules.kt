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
    private val whitespaceAroundHyphen = Regex("\\s*-\\s*")
    private val repeatedWhitespace = Regex("\\s+")

    /** 保留字符语义，只统一空白与普通横杠格式，避免数字粘连造成误匹配。 */
    fun normalize(rawCode: String): String = rawCode
        .trim()
        .replace(whitespaceAroundHyphen, "-")
        .replace(repeatedWhitespace, " ")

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
