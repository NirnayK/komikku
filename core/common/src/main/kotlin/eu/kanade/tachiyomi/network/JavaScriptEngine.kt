package eu.kanade.tachiyomi.network

import android.content.Context
import app.cash.quickjs.QuickJs
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Util for evaluating JavaScript in sources.
 */
@Suppress("UNUSED", "UNCHECKED_CAST")
class JavaScriptEngine(@Suppress("UNUSED_PARAMETER") context: Context) {

    /**
     * Evaluate arbitrary JavaScript code and get the result as a primitive type
     * (e.g., String, Int).
     *
     * @since extensions-lib 1.4
     * @param script JavaScript to execute.
     * @return Result of JavaScript code as a primitive type.
     */
    suspend fun <T> evaluate(script: String): T = /* KMK --> */ withTimeout(EVALUATION_TIMEOUT_MS) {
        suspendCancellableCoroutine { continuation ->
            val future = try {
                jsExecutor.submit {
                    try {
                        val result = QuickJs.create().use {
                            it.evaluate(script) as T
                        }
                        if (continuation.isActive) {
                            continuation.resume(result)
                        }
                    } catch (e: Throwable) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(e)
                        }
                    }
                }
            } catch (e: RejectedExecutionException) {
                continuation.resumeWithException(e)
                return@suspendCancellableCoroutine
            }
            continuation.invokeOnCancellation {
                future.cancel(true)
            }
        }
    }
    // KMK <--

    // KMK -->
    private companion object {
        private const val EVALUATION_TIMEOUT_MS = 15_000L
        private const val MAX_JS_THREADS = 4
        private const val MAX_QUEUED_SCRIPTS = 32
        private val threadCounter = AtomicInteger(0)

        private val jsExecutor = ThreadPoolExecutor(
            0,
            MAX_JS_THREADS,
            60L,
            TimeUnit.SECONDS,
            LinkedBlockingQueue(MAX_QUEUED_SCRIPTS),
            ThreadFactory { runnable ->
                Thread(runnable, "komikku-js-${threadCounter.incrementAndGet()}").apply {
                    isDaemon = true
                }
            },
        )
    }
    // KMK <--
}
