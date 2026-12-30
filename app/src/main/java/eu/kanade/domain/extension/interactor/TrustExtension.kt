package eu.kanade.domain.extension.interactor

import android.content.pm.PackageInfo
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.util.system.isDebugBuildType
import mihon.domain.extension.model.KOMIKKU_SIGNATURE
import mihon.domain.extension.model.NO_SIGNING_KEY
import mihon.domain.extension.repository.ExtensionStoreRepository
import tachiyomi.core.common.preference.getAndSet

class TrustExtension(
    private val repository: ExtensionStoreRepository,
    private val preferences: SourcePreferences,
) {

    suspend fun isTrusted(pkgInfo: PackageInfo, fingerprints: List<String>): Boolean {
        // KMK -->
        // Debug builds auto-trust extensions for local development; release/preview builds enforce signature checks.
        if (isDebugBuildType) return true
        if (fingerprints.isEmpty()) return false
        val trustedFingerprints = repository.getAll()
            .mapNotNull { it.signingKey.takeUnless { key -> key == NO_SIGNING_KEY }?.lowercase() }
            .toHashSet()
        val currentFingerprints = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            pkgInfo.signingInfo?.hasMultipleSigners() == true
        ) {
            fingerprints
        } else {
            listOf(fingerprints.last())
        }
        val trustedByStoreOrKomikku = currentFingerprints.all { fp ->
            val normalized = fp.lowercase()
            normalized == KOMIKKU_SIGNATURE.lowercase() || normalized in trustedFingerprints
        }
        // KMK <--
        val key = "${pkgInfo.packageName}:${PackageInfoCompat.getLongVersionCode(pkgInfo)}:${fingerprints.last()}"
        return /* KMK --> */ trustedByStoreOrKomikku /* KMK <-- */ || key in preferences.trustedExtensions.get()
    }

    fun trust(pkgName: String, versionCode: Long, signatureHash: String) {
        preferences.trustedExtensions.getAndSet { exts ->
            // Remove previously trusted versions
            val removed = exts.filterNot { it.startsWith("$pkgName:") }.toMutableSet()

            removed.also { it += "$pkgName:$versionCode:$signatureHash" }
        }
    }

    fun revokeAll() {
        preferences.trustedExtensions.delete()
    }
}
