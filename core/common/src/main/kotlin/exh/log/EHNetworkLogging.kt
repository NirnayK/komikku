package exh.log

import com.elvishew.xlog.XLog
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor

fun OkHttpClient.Builder.maybeInjectEHLogger(): OkHttpClient.Builder {
    // KMK -->
    if (EHLogLevel.isExtremeLogging()) {
        // KMK <--
        val xlogBorder = XLog.tag("||EH-NETWORK-JSON").build()
        val xlogNoBorder = XLog.tag("||EH-NETWORK-JSON").disableBorder().build()
        val logger: HttpLoggingInterceptor.Logger = HttpLoggingInterceptor.Logger { message ->
            // KMK -->
            val sanitized = redactSensitiveValues(message)
            // KMK <--
            try {
                Json.decodeFromString<Any>(/* KMK --> */ sanitized /* KMK <-- */)
                xlogBorder.json(/* KMK --> */ sanitized /* KMK <-- */)
            } catch (ex: Exception) {
                xlogNoBorder.d(/* KMK --> */ sanitized /* KMK <-- */)
            }
        }
        return addInterceptor(
            HttpLoggingInterceptor(logger).apply {
                level = HttpLoggingInterceptor.Level.BODY
                // KMK -->
                redactHeader("Authorization")
                redactHeader("Proxy-Authorization")
                redactHeader("Cookie")
                redactHeader("Set-Cookie")
                redactQueryParams("apiKey", "api_key", "access_token", "refresh_token", "code")
                // KMK <--
            },
        )
    }
    return this
}

// KMK -->
private val SENSITIVE_QUERY_PARAM_REGEX = Regex(
    """(?i)([?&;](?:apiKey|api_key|access_token|refresh_token|code|code_verifier|password|client_secret)=)([^&\s"']*)""",
)
private val SENSITIVE_FORM_OR_JSON_REGEX = Regex(
    """(?i)(["']?(?:apiKey|api_key|access_token|refresh_token|code_verifier|password|client_secret)["']?\s*[:=]\s*["']?)([^"',\s&}]+)""",
)

private fun redactSensitiveValues(message: String): String {
    return message
        .replace(SENSITIVE_QUERY_PARAM_REGEX, "$1██")
        .replace(SENSITIVE_FORM_OR_JSON_REGEX, "$1██")
}
// KMK <--
