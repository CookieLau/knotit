package com.knotit.app.domain

enum class CadenceType(val wireValue: String, val displayNameZh: String) {
    NONE("NONE", "不设节律"),
    INHERIT("INHERIT", "沿用主事项"),
    CONTINUOUS("CONTINUOUS", "持续养成"),
    PERIODIC("PERIODIC", "周期循环"),
    OBSERVATION("OBSERVATION", "低频观察"),
    ANNIVERSARY("ANNIVERSARY", "纪念锚点");

    val supportsReminder: Boolean
        get() = this == CONTINUOUS || this == PERIODIC

    companion object {
        fun fromString(value: String?): CadenceType {
            return entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) }
                ?: NONE
        }
    }
}
