package com.ledgerlite.app.data.model

data class FilterSummary(
    val totalCents: Long,
    val count: Int,
)

data class DailyCategorySum(
    val day: String,
    val categoryId: Long,
    val totalCents: Long,
)

data class CategorySum(
    val categoryId: Long,
    val totalCents: Long,
)

data class ItemSum(
    val itemId: Long,
    val totalCents: Long,
)

data class TimeBucketSum(
    val bucket: String,
    val totalCents: Long,
)
