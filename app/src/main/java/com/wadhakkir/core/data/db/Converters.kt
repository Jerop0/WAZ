package com.wadhakkir.core.data.db

import androidx.room.TypeConverter
import com.wadhakkir.feature.purpose.data.PurposeLevel

class Converters {
    @TypeConverter
    fun purposeLevelToString(level: PurposeLevel): String = level.name

    @TypeConverter
    fun stringToPurposeLevel(value: String): PurposeLevel = PurposeLevel.valueOf(value)
}
