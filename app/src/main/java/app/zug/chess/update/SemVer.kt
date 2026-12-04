package app.zug.chess.update

/**
 * Minimal semantic version: `MAJOR.MINOR.PATCH` with an optional `-suffix` (e.g. `-dev`, `-rc1`).
 * A leading `v` is accepted.
 */
data class SemVer(val major: Int, val minor: Int, val patch: Int, val suffix: String? = null) {

    val isDev: Boolean get() = suffix.equals("dev", ignoreCase = true)

    override fun toString(): String = "$major.$minor.$patch" + (suffix?.let { "-$it" } ?: "")

    companion object {
        private val REGEX = Regex("""^v?(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.-]+))?(?:\+.*)?$""")

        fun parseOrNull(raw: String): SemVer? {
            val m = REGEX.matchEntire(raw.trim()) ?: return null
            return SemVer(
                m.groupValues[1].toIntOrNull() ?: return null,
                m.groupValues[2].toIntOrNull() ?: return null,
                m.groupValues[3].toIntOrNull() ?: return null,
                m.groupValues[4].ifEmpty { null },
            )
        }

        /**
         * True when [candidate] (a release tag) is newer than [current] (the running build).
         * A `-dev` build is older than any release; any other pre-release suffix sorts just
         * below its plain release (1.2.0-rc1 < 1.2.0).
         */
        fun isNewer(candidate: SemVer, current: SemVer): Boolean {
            if (candidate.isDev) return false
            if (current.isDev) return true
            val core = compareValuesBy(candidate, current, SemVer::major, SemVer::minor, SemVer::patch)
            if (core != 0) return core > 0
            val c = candidate.suffix
            val k = current.suffix
            return when {
                c == k -> false
                c == null -> true
                k == null -> false
                else -> c > k
            }
        }
    }
}
