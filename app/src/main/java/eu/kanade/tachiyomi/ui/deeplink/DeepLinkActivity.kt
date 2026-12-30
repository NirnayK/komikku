package eu.kanade.tachiyomi.ui.deeplink

import android.app.Activity
import android.app.SearchManager
import android.content.Intent
import android.os.Bundle
import eu.kanade.tachiyomi.ui.main.MainActivity

class DeepLinkActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // KMK -->
        val allowedActions = setOf(
            Intent.ACTION_SEARCH,
            Intent.ACTION_SEND,
            "com.google.android.gms.actions.SEARCH_ACTION",
            MainActivity.INTENT_SEARCH,
        )
        val action = intent?.action?.takeIf { it in allowedActions }
        if (action != null) {
            val forwardedIntent = Intent(applicationContext, MainActivity::class.java).apply {
                this.action = action
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                intent.getStringExtra(SearchManager.QUERY)?.let { putExtra(SearchManager.QUERY, it) }
                intent.getStringExtra(Intent.EXTRA_TEXT)?.let { putExtra(Intent.EXTRA_TEXT, it) }
                intent.getStringExtra(MainActivity.INTENT_SEARCH_QUERY)?.let {
                    putExtra(MainActivity.INTENT_SEARCH_QUERY, it)
                }
                intent.getStringExtra(MainActivity.INTENT_SEARCH_FILTER)?.let {
                    putExtra(MainActivity.INTENT_SEARCH_FILTER, it)
                }
            }
            startActivity(forwardedIntent)
        }
        // KMK <--
        finish()
    }
}
