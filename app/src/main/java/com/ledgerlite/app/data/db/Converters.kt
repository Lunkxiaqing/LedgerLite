package com.ledgerlite.app.data.db

import androidx.room.TypeConverter
import com.ledgerlite.app.data.model.PendingStatus
import com.ledgerlite.app.domain.parser.ParseConfidence

class Converters {
    @TypeConverter
    fun pendingStatusToString(value: PendingStatus?): String? = value?.name

    @TypeConverter
    fun stringToPendingStatus(value: String?): PendingStatus? =
        value?.let { runCatching { PendingStatus.valueOf(it) }.getOrNull() }

    @TypeConverter
    fun parseConfidenceToString(value: ParseConfidence?): String? = value?.name

    @TypeConverter
    fun stringToParseConfidence(value: String?): ParseConfidence? =
        value?.let { runCatching { ParseConfidence.valueOf(it) }.getOrNull() }
}
