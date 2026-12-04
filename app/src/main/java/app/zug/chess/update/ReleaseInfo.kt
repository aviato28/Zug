package app.zug.chess.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** An available update, distilled from a GitHub release. */
data class UpdateInfo(
    val version: SemVer,
    val changelog: String,
    val apkUrl: String,
    val apkSize: Long,
) {
    val apkFileName: String get() = "zug-$version.apk"
}

@Serializable
internal data class GitHubRelease(
    @SerialName("tag_name") val tagName: String,
    val body: String? = null,
    val assets: List<GitHubAsset> = emptyList(),
)

@Serializable
internal data class GitHubAsset(
    val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
    val size: Long = 0,
)

object ReleaseParser {
    private val json = Json { ignoreUnknownKeys = true }
    private val apkName = Regex("""^zug-.*\.apk$""")

    /** Returns null when the JSON is malformed, the tag is not semver, or no `zug-*.apk` asset exists. */
    fun parse(body: String): UpdateInfo? {
        val release = runCatching { json.decodeFromString<GitHubRelease>(body) }.getOrNull() ?: return null
        val version = SemVer.parseOrNull(release.tagName) ?: return null
        val asset = release.assets.firstOrNull { apkName.matches(it.name) } ?: return null
        return UpdateInfo(
            version = version,
            changelog = release.body.orEmpty().trim(),
            apkUrl = asset.browserDownloadUrl,
            apkSize = asset.size,
        )
    }

    /** Turns simple markdown (headings, bullets, bold, code ticks) into plain lines. */
    fun toPlainText(markdown: String): String = markdown.lines().joinToString("\n") { raw ->
        raw.trimEnd()
            .replace(Regex("""^\s{0,3}#{1,6}\s+"""), "")
            .replace(Regex("""^\s*[-*+]\s+"""), "• ")
            .replace("**", "").replace("__", "").replace("`", "")
    }.trim()
}
