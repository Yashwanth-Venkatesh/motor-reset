package com.test.motorReset.data

data class ResetData(
    val resetBy: String = "",
    val resetAt: Long = 0L,
    val resetDate: String = ""  // "YYYY-MM-DD" format
)
