package com.test.motorReset.data

data class AppUpdateInfo(
    val latestVersionCode: Long,
    val latestVersionName: String,
    val downloadUrl: String,
    val releaseNotes: String
)
