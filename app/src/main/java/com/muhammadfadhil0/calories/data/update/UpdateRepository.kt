package com.muhammadfadhil0.calories.data.update

import com.muhammadfadhil0.calories.BuildConfig
import com.muhammadfadhil0.calories.data.supabase
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val RELEASES_BUCKET = "releases"

@Serializable
private data class ReleaseRow(
    @SerialName("version_code") val versionCode: Int,
    @SerialName("version_name") val versionName: String,
    val notes: String,
    @SerialName("apk_path") val apkPath: String,
    val sha256: String,
    @SerialName("size_bytes") val sizeBytes: Long,
    @SerialName("min_version_code") val minVersionCode: Int
)

/** Releases are published by scripts/release.sh into app_releases and the "releases" bucket. */
object UpdateRepository {
    /** The newest release if it is newer than this build, null when up to date. Throws when offline. */
    suspend fun latest(): UpdateInfo? {
        val row = supabase.from("app_releases").select {
            order("version_code", Order.DESCENDING)
            limit(1)
        }.decodeSingleOrNull<ReleaseRow>() ?: return null
        if (row.versionCode <= BuildConfig.VERSION_CODE) return null
        return UpdateInfo(
            versionCode = row.versionCode,
            versionName = row.versionName,
            notes = row.notes,
            apkUrl = supabase.storage.from(RELEASES_BUCKET).publicUrl(row.apkPath),
            sha256 = row.sha256,
            sizeBytes = row.sizeBytes,
            required = BuildConfig.VERSION_CODE < row.minVersionCode
        )
    }
}
