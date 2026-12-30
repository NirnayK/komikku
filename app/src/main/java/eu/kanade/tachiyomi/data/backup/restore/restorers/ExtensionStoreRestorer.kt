package eu.kanade.tachiyomi.data.backup.restore.restorers

import eu.kanade.tachiyomi.data.backup.models.BackupExtensionStore
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import tachiyomi.data.Database
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class ExtensionStoreRestorer(
    private val database: Database = Injekt.get(),
) {

    suspend operator fun invoke(
        backupStore: BackupExtensionStore,
    ) {
        // KMK -->
        val indexUrl = if (backupStore.isLegacy == null) {
            backupStore.indexUrl.removeSuffix("/index.min.json").removeSuffix("/index.json")
                .removeSuffix("/repo.json") + "/repo.json"
        } else {
            backupStore.indexUrl
        }
        require(indexUrl.toHttpUrlOrNull()?.isHttps == true) {
            "Extension store index URL must use HTTPS"
        }
        val extensionListUrl = backupStore.extensionListUrl?.takeIf { it.isNotBlank() }
        if (extensionListUrl != null) {
            require(extensionListUrl.toHttpUrlOrNull()?.isHttps == true) {
                "Extension list URL must use HTTPS"
            }
        }
        require(SIGNING_KEY_REGEX.matches(backupStore.signingKey)) {
            "Extension store signing key must be a valid 64-character SHA-256 hex digest"
        }
        // KMK <--
        database.extension_storeQueries.upsert(
            indexUrl = indexUrl,
            name = backupStore.name,
            badgeLabel = backupStore.badgeLabel ?: backupStore.name,
            signingKey = backupStore.signingKey,
            contactWebsite = backupStore.contactWebsite,
            contactDiscord = backupStore.contactDiscord,
            isLegacy = backupStore.isLegacy ?: true,
            extensionListUrl = extensionListUrl,
        )
    }

    // KMK -->
    companion object {
        private val SIGNING_KEY_REGEX = Regex("^[0-9a-fA-F]{64}$")
    }
    // KMK <--
}
