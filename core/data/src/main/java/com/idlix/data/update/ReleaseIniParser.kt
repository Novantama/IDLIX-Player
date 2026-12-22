package com.idlix.data.update

enum class AppPlatform(val sectionName: String) {
    TV("TV"),
    MOBILE("Mobile")
}

data class ReleaseSectionInfo(
    val version: String,
    val link: String,
    val changelog: String? = null
)

data class UpstreamConfig(
    val primary: String?,
    val mirrors: List<String>
)

object ReleaseIniParser {

    fun parseUpstream(iniContent: String): UpstreamConfig? {
        val sanitized = iniContent.removePrefix("\uFEFF")
        var currentSection: String? = null
        var primary: String? = null
        val mirrors = LinkedHashSet<String>()

        fun normalizeUpstreamUrl(raw: String): String? {
            val trimmed = raw.trim().removeSurrounding("\"").removeSurrounding("'").trim()
            if (trimmed.isBlank()) return null
            val withScheme = if (!trimmed.contains("://")) "https://$trimmed" else trimmed
            return withScheme.trimEnd('/').takeIf { it.isNotBlank() }
        }

        for (rawLine in sanitized.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) {
                continue
            }

            if (line.startsWith("[") && line.endsWith("]")) {
                currentSection = line.substring(1, line.length - 1).trim()
                continue
            }

            if (currentSection != null && currentSection.equals("Upstream", ignoreCase = true)) {
                val eqIndex = line.indexOf('=')
                if (eqIndex > 0) {
                    val key = line.substring(0, eqIndex).trim()
                    val value = line.substring(eqIndex + 1).trim()
                        .removeSurrounding("\"")
                        .removeSurrounding("'")
                        .trim()

                    when {
                        key.equals("Primary", ignoreCase = true) -> {
                            primary = normalizeUpstreamUrl(value)
                        }
                        key.equals("Mirrors", ignoreCase = true) -> {
                            value.split(',', ';', ' ', '\t')
                                .mapNotNull { normalizeUpstreamUrl(it) }
                                .forEach { mirrors.add(it) }
                        }
                    }
                }
            }
        }

        if (primary == null && mirrors.isEmpty()) {
            return null
        }

        val orderedMirrors = LinkedHashSet<String>()
        if (primary != null) {
            orderedMirrors.add(primary)
        }
        orderedMirrors.addAll(mirrors)

        return UpstreamConfig(
            primary = primary,
            mirrors = orderedMirrors.toList()
        )
    }

    fun parse(iniContent: String, platform: AppPlatform): ReleaseSectionInfo? {
        val sanitized = iniContent.removePrefix("\uFEFF")
        var currentSection: String? = null
        var version: String? = null
        var link: String? = null
        var changelog: String? = null

        for (rawLine in sanitized.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) {
                continue
            }

            if (line.startsWith("[") && line.endsWith("]")) {
                currentSection = line.substring(1, line.length - 1).trim()
                continue
            }

            if (currentSection != null && currentSection.equals(platform.sectionName, ignoreCase = true)) {
                val eqIndex = line.indexOf('=')
                if (eqIndex > 0) {
                    val key = line.substring(0, eqIndex).trim()
                    val value = line.substring(eqIndex + 1).trim()
                        .removeSurrounding("\"")
                        .removeSurrounding("'")
                        .trim()

                    when {
                        key.equals("Version", ignoreCase = true) -> version = value
                        key.equals("Link", ignoreCase = true) -> link = value
                        key.equals("Changelog", ignoreCase = true) -> changelog = value
                    }
                }
            }
        }

        val resolvedVersion = version?.takeIf { it.isNotBlank() } ?: return null
        val resolvedLink = link?.takeIf { it.isNotBlank() } ?: return null
        return ReleaseSectionInfo(version = resolvedVersion, link = resolvedLink, changelog = changelog)
    }

    fun normalizeVersion(version: String): String {
        return version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .trim()
    }

    /**
     * Membandingkan dua string versi secara semantik per segmen titik.
     * Mengembalikan nilai < 0 jika currentVersion < remoteVersion,
     * 0 jika setara secara numerik, atau > 0 jika currentVersion > remoteVersion.
     */
    fun compareSemanticVersion(currentVersion: String, remoteVersion: String): Int {
        val currentParts = normalizeVersion(currentVersion).split(".")
        val remoteParts = normalizeVersion(remoteVersion).split(".")
        val maxLen = maxOf(currentParts.size, remoteParts.size)

        for (i in 0 until maxLen) {
            val curStr = currentParts.getOrNull(i)?.filter { it.isDigit() }.orEmpty()
            val remStr = remoteParts.getOrNull(i)?.filter { it.isDigit() }.orEmpty()

            val curNum = curStr.toIntOrNull() ?: 0
            val remNum = remStr.toIntOrNull() ?: 0

            if (curNum != remNum) {
                return curNum.compareTo(remNum)
            }
        }
        return 0
    }

    /**
     * Mengembalikan true HANYA jika remoteVersion secara semantik lebih tinggi dari currentVersion.
     * Mencegah aplikasi mendownload atau meminta update ke versi lama (downgrade).
     */
    fun isUpdateRequired(currentVersion: String, remoteVersion: String): Boolean {
        val cleanCurrent = normalizeVersion(currentVersion)
        val cleanRemote = normalizeVersion(remoteVersion)
        if (cleanRemote.isEmpty()) return false
        if (cleanCurrent.equals(cleanRemote, ignoreCase = true)) return false
        return compareSemanticVersion(cleanCurrent, cleanRemote) < 0
    }
}

