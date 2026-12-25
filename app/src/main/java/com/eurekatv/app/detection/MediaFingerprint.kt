package com.eurekatv.app.detection

import java.util.Locale

object MediaFingerprint {

    private val ignoredPackages = setOf(
        "com.eurekatv.app",
        "com.google.android.tvlauncher",
        "com.google.android.apps.tv.launcherx",
        "com.android.tv.settings",
        "com.android.systemui",
        "com.google.android.katniss",
        "com.google.android.inputmethod.latin"
    )

    private val genericTitles = setOf(
        "home",
        "search",
        "settings",
        "loading",
        "loading...",
        "buffering",
        "buffering...",
        "advertisement",
        "ad",
        "menu",
        "guide",
        "live tv",
        "apps",
        "library",
        "profile",
        "sign in",
        "who's watching?"
    )

    fun isIgnoredPackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return true
        return ignoredPackages.contains(packageName.lowercase(Locale.US))
    }

    fun isGenericUiText(text: String?): Boolean {
        if (text.isNullOrBlank()) return true
        val cleaned = text.trim().lowercase(Locale.US)
        if (cleaned.length < 2) return true
        if (genericTitles.contains(cleaned)) return true
        // Ignore pure timestamps like "12:34" or "01:22:10"
        if (cleaned.matches(Regex("^\\d{1,2}:\\d{2}(:\\d{2})?(\\s*/\\s*\\d{1,2}:\\d{2}(:\\d{2})?)?$"))) {
            return true
        }
        return false
    }

    fun build(
        packageName: String,
        title: String,
        subtitle: String = "",
        artistOrChannel: String = ""
    ): String {
        val normPkg = normalize(packageName)
        val normTitle = normalize(title)
        val normSub = normalize(subtitle)
        val normArtist = normalize(artistOrChannel)
        return listOf(normPkg, normTitle, normSub, normArtist)
            .filter { it.isNotEmpty() }
            .joinToString("|")
    }

    private fun normalize(raw: String): String {
        return raw.trim()
            .lowercase(Locale.US)
            .replace(Regex("\\s+"), " ")
            .replace(Regex("[^a-z0-9 ]"), "")
            .trim()
    }
}
