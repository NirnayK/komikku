package exh.md

import android.net.Uri
import androidx.lifecycle.lifecycleScope
import eu.kanade.tachiyomi.ui.setting.track.BaseOAuthLoginActivity
import exh.log.xLogE
import exh.log.xLogW
import exh.md.utils.MdUtil
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class MangaDexLoginActivity : BaseOAuthLoginActivity() {

    override fun handleResult(uri: Uri) {
        val code = uri.getQueryParameter("code")
        // KMK -->
        val state = uri.getQueryParameter("state")
        if (code.isNullOrBlank()) {
            returnToSettings()
            return
        }
        if (!trackPreferences.consumeOAuthState(trackerManager.mdList, state)) {
            xLogW("Rejected MangaDex OAuth callback: invalid or missing state")
            returnToSettings()
            return
        }
        // KMK <--
        lifecycleScope.launchIO {
            val sourceManager = Injekt.get<SourceManager>()
            sourceManager.isInitialized.first { it }
            // KMK -->
            // Nothing caught a failure here, such as an Error from the extension's headers (TODO(), a class
            // missing from the app), which crashed the app
            try {
                // KMK <--
                MdUtil.getEnabledMangaDex(sourceManager = sourceManager)?.login(code)
                // KMK -->
            } catch (e: Throwable) {
                // Rethrows only this coroutine's own cancellation: a CancellationException from the extension (its
                // own timeout) is a failure like any other
                ensureActive()
                this@MangaDexLoginActivity.xLogE("Failed to log in to MangaDex", e)
            }
            // KMK <--
            returnToSettings()
        }
    }
}
