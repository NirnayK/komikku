package eu.kanade.tachiyomi.ui.setting.track

import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import eu.kanade.tachiyomi.data.sync.service.GoogleDriveService
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.sy.SYMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class GoogleDriveLoginActivity : BaseOAuthLoginActivity() {
    private val googleDriveService = Injekt.get<GoogleDriveService>()
    override fun handleResult(uri: Uri) {
        val code = uri.getQueryParameter("code")
        val error = uri.getQueryParameter("error")
        // KMK -->
        val state = uri.getQueryParameter("state")
        if (!trackPreferences.consumeGoogleDriveOAuthState(state)) {
            logcat(LogPriority.WARN) { "Rejected Google Drive OAuth callback: invalid or missing state" }
            Toast.makeText(
                this@GoogleDriveLoginActivity,
                stringResource(SYMR.strings.google_drive_login_failed, "Invalid OAuth state"),
                Toast.LENGTH_LONG,
            ).show()
            returnToSettings()
            return
        }
        // KMK <--
        if (!code.isNullOrBlank()) {
            lifecycleScope.launchIO {
                googleDriveService.handleAuthorizationCode(
                    code,
                    this@GoogleDriveLoginActivity,
                    onSuccess = {
                        Toast.makeText(
                            this@GoogleDriveLoginActivity,
                            stringResource(SYMR.strings.google_drive_login_success),
                            Toast.LENGTH_LONG,
                        ).show()

                        returnToSettings()
                    },
                    onFailure = { error ->
                        Toast.makeText(
                            this@GoogleDriveLoginActivity,
                            stringResource(SYMR.strings.google_drive_login_failed, error),
                            Toast.LENGTH_LONG,
                        ).show()
                        returnToSettings()
                    },
                )
            }
        } else if (error != null) {
            // KMK -->
            trackPreferences.googleDrivePkceCodeVerifier.delete()
            // KMK <--
            Toast.makeText(
                this@GoogleDriveLoginActivity,
                stringResource(SYMR.strings.google_drive_login_failed, error),
                Toast.LENGTH_LONG,
            ).show()

            returnToSettings()
        } else {
            returnToSettings()
        }
    }
}
