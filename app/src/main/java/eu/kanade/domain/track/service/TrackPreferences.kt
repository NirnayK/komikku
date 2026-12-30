package eu.kanade.domain.track.service

import eu.kanade.domain.track.model.AutoTrackState
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

class TrackPreferences(
    private val preferenceStore: PreferenceStore,
) {

    fun trackUsername(tracker: Tracker) = preferenceStore.getString(
        Preference.privateKey("pref_mangasync_username_${tracker.id}"),
        "",
    )

    fun trackPassword(tracker: Tracker) = preferenceStore.getString(
        Preference.privateKey("pref_mangasync_password_${tracker.id}"),
        "",
    )

    fun trackAuthExpired(tracker: Tracker) = preferenceStore.getBoolean(
        Preference.privateKey("pref_tracker_auth_expired_${tracker.id}"),
        false,
    )

    fun setCredentials(tracker: Tracker, username: String, password: String) {
        trackUsername(tracker).set(username)
        trackPassword(tracker).set(password)
        trackAuthExpired(tracker).set(false)
    }

    fun trackToken(tracker: Tracker) = preferenceStore.getString(Preference.privateKey("track_token_${tracker.id}"), "")

    // KMK -->
    /**
     * PKCE code verifier of the login in progress in the browser, until its code exchange. Stored rather than
     * kept in memory, so the login still completes when the app process is killed while the browser is open.
     *
     * App state rather than private: private preferences go into backups and sync when the user includes
     * private settings, and a sync restoring another device's verifier during a login would fail it.
     */
    fun trackPkceCodeVerifier(tracker: Tracker) = preferenceStore.getString(
        Preference.appStateKey("track_pkce_code_verifier_${tracker.id}"),
        "",
    )

    /**
     * Single-use OAuth CSRF `state` for an in-flight tracker login.
     */
    fun trackOAuthState(tracker: Tracker) = preferenceStore.getString(
        Preference.appStateKey("track_oauth_state_${tracker.id}"),
        "",
    )

    fun newOAuthState(tracker: Tracker): String {
        return generateOAuthState().also { trackOAuthState(tracker).set(it) }
    }

    fun consumeOAuthState(tracker: Tracker, returnedState: String?): Boolean {
        val pref = trackOAuthState(tracker)
        val expected = pref.get()
        val matched = statesEqual(expected, returnedState)
        if (matched) pref.delete()
        return matched
    }

    val googleDriveOAuthState: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("google_drive_oauth_state"),
        "",
    )

    val googleDrivePkceCodeVerifier: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("google_drive_pkce_code_verifier"),
        "",
    )

    fun newGoogleDriveOAuthState(): String {
        return generateOAuthState().also { googleDriveOAuthState.set(it) }
    }

    fun consumeGoogleDriveOAuthState(returnedState: String?): Boolean {
        val expected = googleDriveOAuthState.get()
        val matched = statesEqual(expected, returnedState)
        if (matched) googleDriveOAuthState.delete()
        return matched
    }

    private fun generateOAuthState(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun statesEqual(expected: String, actual: String?): Boolean {
        if (expected.isEmpty() || actual.isNullOrEmpty()) return false
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            actual.toByteArray(Charsets.UTF_8),
        )
    }
    // KMK <--

    val anilistScoreType: Preference<String> = preferenceStore.getString("anilist_score_type", Anilist.POINT_10)

    val autoUpdateTrack: Preference<Boolean> = preferenceStore.getBoolean("pref_auto_update_manga_sync_key", true)

    val trackOnAddingToLibrary: Preference<Boolean> = preferenceStore.getBoolean("track_on_adding_to_library", true)

    val autoUpdateTrackOnMarkRead: Preference<AutoTrackState> = preferenceStore.getEnum(
        "pref_auto_update_manga_on_mark_read",
        AutoTrackState.ALWAYS,
    )

    // SY -->
    val resolveUsingSourceMetadata: Preference<Boolean> = preferenceStore.getBoolean(
        "pref_resolve_using_source_metadata_key",
        true,
    )
    // SY <--

    // KMK -->
    val autoSyncProgressFromTrackers: Preference<Boolean> = preferenceStore.getBoolean("pref_auto_sync_progress_from_trackers_key", true)
    // KMK <--
}
