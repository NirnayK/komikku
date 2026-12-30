@file:Suppress("PropertyName")

package exh.md.utils

import android.util.Base64
import androidx.core.net.toUri
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.mdlist.MdList
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.security.MessageDigest
import kotlin.time.Duration.Companion.minutes

object MdConstants {
    const val baseUrl = "https://mangadex.org"
    const val cdnUrl = "https://uploads.mangadex.org"
    const val atHomeReportUrl = "https://api.mangadex.network/report"

    object Types {
        const val author = "author"
        const val artist = "artist"
        const val coverArt = "cover_art"
        const val manga = "manga"
        const val scanlator = "scanlation_group"
    }

    val mdAtHomeTokenLifespan = 5.minutes.inWholeMilliseconds

    object Login {
        const val redirectUri = "tachiyomisy://mangadex-auth"
        const val clientId = "tachiyomisy"
        const val authorizationCode = "authorization_code"
        const val refreshToken = "refresh_token"

        // KMK -->
        // Request an offline refresh token so the app can keep renewing the session on its
        // own (offline tokens survive the browser SSO session) without forcing a re-login.
        // Only sent in the authorization URL at login: the code exchange and refresh requests
        // inherit the scope granted there. Tokens issued before this scope was added stay
        // online tokens until the next login.
        const val scope = "openid offline_access"
        // KMK <--

        fun authUrl(
            codeVerifier: String,
            // KMK -->
            trackPreferences: TrackPreferences = Injekt.get(),
            mdList: MdList = Injekt.get<TrackerManager>().mdList,
            // KMK <--
        ): String {
            val bytes = codeVerifier.toByteArray()
            val messageDigest = MessageDigest.getInstance("SHA-256")
            messageDigest.update(bytes)
            val digest = messageDigest.digest()
            val encoding = Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
            val codeChallenge = Base64.encodeToString(digest, encoding)

            return (MdApi.baseAuthUrl + MdApi.login).toUri().buildUpon()
                .appendQueryParameter("client_id", clientId)
                .appendQueryParameter("response_type", "code")
                .appendQueryParameter("redirect_uri", redirectUri)
                .appendQueryParameter("code_challenge", codeChallenge)
                .appendQueryParameter("code_challenge_method", "S256")
                // KMK -->
                .appendQueryParameter("scope", scope)
                .appendQueryParameter("state", trackPreferences.newOAuthState(mdList))
                // KMK <--
                .build().toString()
        }
    }
}
