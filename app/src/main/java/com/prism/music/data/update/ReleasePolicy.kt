package com.prism.music.data.update

internal object ReleasePolicy {
    const val CURRENT_REPOSITORY = "jared-dot/BitPrism"
    const val RENAMED_REPOSITORY = "jared-dot/BitPrism"
    private val names = Regex("(?i)^(?:prism(?:-glass)?|bitprism)(?:[-_.]v?[0-9]+(?:[.-][0-9a-z]+)*)?\\.apk$")
    /** A release's page on GitHub. */
    fun page(tag: String) = "https://github.com/$CURRENT_REPOSITORY/releases/tag/" + java.net.URLEncoder.encode(tag, "UTF-8")
    fun apkName(name: String) = names.matches(name)
    fun eligible(draft: Boolean, prerelease: Boolean, allowPrerelease: Boolean) = !draft && (!prerelease || allowPrerelease)
    fun newer(installed: Long, candidate: Long) = candidate > installed && installed > 0
    private val version = Regex("^[vV]?(\\d{1,6}(?:\\.\\d{1,6}){0,3})(-[0-9A-Za-z.-]+)?$")

    /**
     * Whether the release tagged [tag] is newer than [installed], for one published without its metadata file. False when
     * either can't be read, so a tag like "nightly" never nags. A pre-release comes before the version it leads up to.
     */
    fun newerVersion(installed: String, tag: String): Boolean {
        val a = version.matchEntire(tag.trim()) ?: return false
        val b = version.matchEntire(installed.trim()) ?: return false
        val x = a.groupValues[1].split(".").map { it.toInt() }
        val y = b.groupValues[1].split(".").map { it.toInt() }
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return c > 0
        }
        return a.groupValues[2].isEmpty() && b.groupValues[2].isNotEmpty()
    }

    /** Release notes are Markdown: this keeps the words and the bullets. */
    fun plainNotes(markdown: String): String = markdown.replace("\r", "").lines().joinToString("\n") { line ->
        line.trimEnd().replace(Regex("^#{1,6}\\s+"), "").replace(Regex("^(\\s*)[-*+]\\s+"), "$1• ")
            .replace(Regex("!?\\[([^\\]]*)]\\([^)]*\\)"), "$1").replace(Regex("\\*\\*|__|`"), "")
    }.replace(Regex("\n{3,}"), "\n\n").trim()

    fun trusted(host: String, https: Boolean) = https && (host == "api.github.com" || host == "github.com" || host == "release-assets.githubusercontent.com" || host == "objects.githubusercontent.com" || host == "github-releases.githubusercontent.com")
    fun compatible(installedPackage: String, archivePackage: String, installedCode: Long, archiveCode: Long, installedCerts: Set<String>, archiveCerts: Set<String>) =
        installedPackage == archivePackage && newer(installedCode, archiveCode) && installedCerts.isNotEmpty() && installedCerts == archiveCerts
    // Older releases may omit digests. Never downgrade a malformed digest to an absent one.
    fun validDigests(asset: String?, metadata: String?): Boolean {
        val a = asset?.let { sha256(it) ?: return false }
        val m = metadata?.let { sha256(it) ?: return false }
        return a == null || m == null || a == m
    }

    fun sha256(value: String?) = value?.removePrefix("sha256:")?.lowercase()?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
}
