package mihon.data.extension.service

import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.okio.decodeFromBufferedSource
import kotlinx.serialization.protobuf.ProtoBuf
import logcat.LogPriority
import mihon.data.extension.model.NetworkExtensionStore
import mihon.data.extension.model.NetworkLegacyExtension
import mihon.data.extension.model.NetworkLegacyExtensionRepo
import mihon.data.extension.model.toAvailableExtensions
import mihon.domain.extension.model.ChangedExtensionStore
import mihon.domain.extension.model.ExtensionStore
import mihon.domain.extension.model.ExtensionStoreChangedException
import mihon.domain.extension.model.NO_SIGNING_KEY
import mihon.domain.extension.model.isValidSigningKey
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.Source
import okio.buffer
import okio.gzip
import tachiyomi.core.common.util.system.logcat
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

class ExtensionStoreService(
    private val network: NetworkHelper,
    private val json: Json,
    private val protoBuf: ProtoBuf,
) {
    suspend fun fetch(indexUrl: String): Result<ExtensionStore> =
        // KMK -->
        fetchInternal(indexUrl = indexUrl, visited = emptySet(), depth = 0)

    private suspend fun fetchInternal(
        indexUrl: String,
        visited: Set<String>,
        depth: Int,
    ): Result<ExtensionStore> {
        var updatedIndexUrl: String = indexUrl
        return try {
            if (depth > MAX_INDEX_REDIRECT_DEPTH) {
                throw IllegalArgumentException("Too many extension store index redirects")
            }
            if (updatedIndexUrl in visited) {
                throw IllegalArgumentException("Circular extension store index redirect")
            }
            val parsedIndexUrl = requireHttpsUrl(updatedIndexUrl)
            val nextVisited = visited + updatedIndexUrl
            val store = network.client.newCall(GET(parsedIndexUrl.toString())).awaitSuccess().use { response ->
                val source = response.body.source().decompressIfGzipped().bounded()
                // KMK <--
                val networkStore = when (source.peek().readByte()) {
                    // "[..."
                    0x5B.toByte() -> run {
                        if (!indexUrl.endsWith("/index.min.json")) {
                            throw IllegalArgumentException("Provided legacy store url is not valid")
                        }
                        updatedIndexUrl = indexUrl.replace("/index.min.json", "/repo.json")
                        // KMK -->
                        val legacyRepoUrl = requireHttpsUrl(updatedIndexUrl)
                        network.client.newCall(GET(legacyRepoUrl.toString())).awaitSuccess().use {
                            json.decodeFromBufferedSource<NetworkLegacyExtensionRepo>(it.body.source().bounded())
                        }
                        // KMK <--
                    }
                    // "{..."
                    0x7B.toByte() -> try {
                        json.decodeFromBufferedSource<NetworkLegacyExtensionRepo>(source.peek())
                        // KMK -->
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        // KMK <--
                        json.decodeFromBufferedSource<NetworkExtensionStore>(source)
                    }
                    else -> protoBuf.decodeFromByteArray<NetworkExtensionStore>(source.readByteArray())
                }

                if (networkStore is NetworkLegacyExtensionRepo && networkStore.indexV2 != null) {
                    // KMK -->
                    return fetchInternal(networkStore.indexV2, nextVisited, depth + 1)
                    // KMK <--
                }

                networkStore.toExtensionStore(updatedIndexUrl)
            }
            // KMK -->
            if (!isValidSigningKey(store.signingKey)) {
                throw IllegalArgumentException("Extension store returned an invalid signing key")
            }
            if (store.extensionListUrl != null) {
                requireHttpsUrl(store.extensionListUrl!!)
            }
            // KMK <--
            Result.success(store)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) {
                "Failed to add extension store '$updatedIndexUrl'"
            }
            Result.failure(e)
        }
    }

    suspend fun getExtensions(store: ExtensionStore): Result<List<Extension.Available>> {
        return try {
            val extensions = if (store.extensionListUrl != null) {
                // KMK -->
                val listUrl = requireHttpsUrl(store.extensionListUrl!!)
                network.client.newCall(GET(listUrl.toString())).awaitSuccess().use { response ->
                    val source = response.body.source().decompressIfGzipped().bounded()
                    // KMK <--
                    when (source.peek().readByte()) {
                        // "{..."
                        0x7B.toByte() -> json.decodeFromBufferedSource<NetworkExtensionStore.ExtensionList>(source)
                        else -> protoBuf.decodeFromByteArray<NetworkExtensionStore.ExtensionList>(
                            source.readByteArray(),
                        )
                    }
                        .toAvailableExtensions(store)
                }
            } else if (!store.isLegacy) {
                // KMK -->
                val storeUrl = requireHttpsUrl(store.indexUrl)
                network.client.newCall(GET(storeUrl.toString())).awaitSuccess().use { response ->
                    val source = response.body.source().decompressIfGzipped().bounded()
                    // KMK <--
                    when (source.peek().readByte()) {
                        // "{..."
                        0x7B.toByte() -> json.decodeFromBufferedSource<NetworkExtensionStore>(source)
                        else -> protoBuf.decodeFromByteArray<NetworkExtensionStore>(source.readByteArray())
                    }
                        // KMK -->
                        // The extensions are listed under the saved store's signing key, so only accept
                        // them if the index is still signed by that key. Otherwise the URL serves another
                        // store now, and a refresh of the store decides what to do with it.
                        .also { fetched ->
                            if (!isValidSigningKey(fetched.signingKey)) {
                                throw IllegalArgumentException("Extension store returned an invalid signing key")
                            }
                            if (store.signingKey != NO_SIGNING_KEY && fetched.signingKey != store.signingKey) {
                                throw ExtensionStoreChangedException(
                                    ChangedExtensionStore(store, servedName = fetched.name),
                                )
                            }
                        }
                        // KMK <--
                        .extensionList!!
                        .toAvailableExtensions(store)
                }
            } else {
                val storeBaseUrl = store.indexUrl.removeSuffix("/repo.json")
                // KMK -->
                val legacyIndexUrl = requireHttpsUrl("$storeBaseUrl/index.min.json")
                network.client.newCall(GET(legacyIndexUrl.toString())).awaitSuccess().use { response ->
                    val source = response.body.source().decompressIfGzipped().bounded()
                    // KMK <--
                    json.decodeFromBufferedSource<List<NetworkLegacyExtension>>(source)
                        .map { it.toAvailableExtension(store, storeBaseUrl) }
                }
            }
            Result.success(extensions)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun BufferedSource.decompressIfGzipped(): BufferedSource {
        val isGzip = peek().use { peeked ->
            try {
                peeked.readShort().toInt() == 0x1f8b
            } catch (_: Exception) {
                false
            }
        }

        return if (isGzip) gzip().buffer() else this
    }

    // KMK -->
    private fun requireHttpsUrl(url: String) =
        url.toHttpUrlOrNull()?.takeIf { it.isHttps }
            ?: throw IllegalArgumentException("Extension store URL must use HTTPS")

    private fun Source.bounded(maxBytes: Long = MAX_STORE_RESPONSE_BYTES): BufferedSource {
        var totalRead = 0L
        return object : ForwardingSource(this) {
            override fun read(sink: Buffer, byteCount: Long): Long {
                val read = super.read(sink, byteCount)
                if (read > 0L) {
                    totalRead += read
                    if (totalRead > maxBytes) {
                        throw IOException("Extension store response exceeded $maxBytes bytes")
                    }
                }
                return read
            }
        }.buffer()
    }

    private companion object {
        const val MAX_INDEX_REDIRECT_DEPTH = 2
        const val MAX_STORE_RESPONSE_BYTES = 20L * 1024L * 1024L
    }
    // KMK <--
}
