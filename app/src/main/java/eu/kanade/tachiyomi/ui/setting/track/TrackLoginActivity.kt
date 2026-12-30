package eu.kanade.tachiyomi.ui.setting.track

import android.net.Uri
import androidx.lifecycle.lifecycleScope
import eu.kanade.tachiyomi.data.track.Tracker
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

class TrackLoginActivity : BaseOAuthLoginActivity() {

    override fun handleResult(uri: Uri) {
        val data = when {
            !uri.encodedQuery.isNullOrBlank() -> uri.encodedQuery
            !uri.encodedFragment.isNullOrBlank() -> uri.encodedFragment
            else -> null
        }
            ?.split("&")
            ?.filter { it.isNotBlank() }
            ?.associate {
                val parts = it.split("=", limit = 2).map<String, String>(Uri::decode)
                parts[0] to parts.getOrNull(1)
            }
            .orEmpty()

        lifecycleScope.launch {
            try {
                // KMK -->
                val state = data["state"]
                when (uri.host) {
                    "anilist-auth" -> if (verifyState(trackerManager.aniList, state)) handleAniList(data["access_token"])
                    "bangumi-auth" -> if (verifyState(trackerManager.bangumi, state)) handleBangumi(data["code"])
                    "myanimelist-auth" -> if (verifyState(trackerManager.myAnimeList, state)) handleMyAnimeList(data["code"])
                    "shikimori-auth" -> if (verifyState(trackerManager.shikimori, state)) handleShikimori(data["code"])
                }
                // KMK <--
            } finally {
                returnToSettings()
            }
        }
    }

    // KMK -->
    private fun verifyState(tracker: Tracker, returnedState: String?): Boolean {
        val valid = trackPreferences.consumeOAuthState(tracker, returnedState)
        if (!valid) {
            logcat(LogPriority.WARN) { "Rejected OAuth callback for ${tracker.name}: invalid or missing state" }
        }
        return valid
    }

    private suspend fun handleAniList(accessToken: String?) {
        if (!accessToken.isNullOrBlank()) {
            trackerManager.aniList.login(accessToken)
        }
    }

    private suspend fun handleBangumi(code: String?) {
        if (!code.isNullOrBlank()) {
            trackerManager.bangumi.login(code)
        }
    }

    private suspend fun handleMyAnimeList(code: String?) {
        if (!code.isNullOrBlank()) {
            trackerManager.myAnimeList.login(code)
        }
    }

    private suspend fun handleShikimori(code: String?) {
        if (!code.isNullOrBlank()) {
            trackerManager.shikimori.login(code)
        }
    }
    // KMK <--
}
