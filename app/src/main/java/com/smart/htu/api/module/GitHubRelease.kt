package com.smart.htu.api.module

import com.google.gson.annotations.SerializedName

data class GitHubRelease(
    val name: String?,
    @SerializedName("tag_name") val tag: String?,
    val body: String?,
    val assets: List<Asset>?
) {
    data class Asset(@SerializedName("browser_download_url") val url: String?)

    fun toUpdate(currentVersionCode: Int): UpdateRes {
        // SmartHNU titles include the Android versionCode, e.g. v3.2.0_202607072.
        val match = requireNotNull(Regex("""v(\d+(?:\.\d+)+)_(\d+)""").matchEntire(name.orEmpty()))
        val (version, code) = match.destructured
        require(tag == "v$version")
        val versionCode = code.toInt()
        require(versionCode > 0)
        val prefix = "https://github.com/JiaLiFuNia/SmartHNU/releases/download/$tag/"
        val apk = requireNotNull(assets?.mapNotNull { it.url }?.firstOrNull {
            it.startsWith(prefix) && it.endsWith(".apk") && '/' !in it.removePrefix(prefix)
        })
        val newer = versionCode > currentVersionCode
        return UpdateRes(
            code = 200,
            message = "GitHub Releases",
            data = UpdateEntity(
                versionName = "v$version",
                versionCode = versionCode,
                isNeedUpdate = newer,
                update = if (newer) UpdateData(apk, body.orEmpty().take(400)) else null
            ),
            captchaModelVersion = CaptchaVersionEntity()
        )
    }
}
