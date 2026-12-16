package com.prism.music.data.update

internal object ReleasePolicy {
    const val CURRENT_REPOSITORY = "jared-dot/Prism-Glass"
    const val RENAMED_REPOSITORY = "jared-dot/BitPrism"
    private val names = Regex("(?i)^(?:prism(?:-glass)?|bitprism)(?:[-_.]v?[0-9]+(?:[.-][0-9a-z]+)*)?\\.apk$")
    fun apkName(name: String) = names.matches(name)
    fun eligible(draft: Boolean, prerelease: Boolean, allowPrerelease: Boolean) = !draft && (!prerelease || allowPrerelease)
    fun newer(installed: Long, candidate: Long) = candidate > installed && installed > 0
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
