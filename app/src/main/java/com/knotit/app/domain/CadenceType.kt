package com.knotit.app.domain

enum class CadenceType(val wireValue: String, val displayNameZh: String) {
    INHERIT("INHERIT", "继承一级设置"),
    CONTINUOUS("CONTINUOUS", "持续养成"),
    PERIODIC("PERIODIC", "周期循环"),
    OBSERVATION("OBSERVATION", "低频观察"),
    ANNIVERSARY("ANNIVERSARY", "纪念锚点");

    companion object {
        fun fromString(value: String?): CadenceType {
            return entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) }
                ?: CONTINUOUS
        }
    }
}
