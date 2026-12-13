package com.muhammadfadhil0.calories.data.update

/** A release newer than the installed app. [required] hides "Later" for versions too old to keep running. */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val notes: String,
    val apkUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val required: Boolean = false
)
