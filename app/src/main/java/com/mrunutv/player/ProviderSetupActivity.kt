package com.mrunutv.player

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Base64
import android.util.Log
import android.widget.Toast
import com.mrunutv.player.data.AutoSyncScheduler
import com.mrunutv.player.data.CredentialsStore
import com.mrunutv.player.data.XtreamCredentials

/**
 * Saves the provider sent by the install scripts, then opens the app. It has no screen of its own.
 *
 * The manifest guards it with android.permission.DUMP, which adb has and ordinary apps can't get,
 * so another app on the TV can't change the provider. Values arrive as Base64 so that no
 * character in a password needs escaping on its way through the shells.
 */
class ProviderSetupActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val host = extra("host_b64")
        val username = extra("user_b64")
        val password = extra("pass_b64")

        if (host.isNullOrBlank() || username.isNullOrBlank() || password.isNullOrBlank()) {
            Log.w("MrunuTV", "Provider setup ignored: host, username or password is missing")
            Toast.makeText(this, "Provider details were incomplete", Toast.LENGTH_LONG).show()
        } else {
            val store = CredentialsStore(applicationContext)
            val current = store.load()
            val updated = current.copy(
                host = XtreamCredentials.normalizeHost(host),
                username = username.trim(),
                password = password
            )
            if (updated != current) {
                store.save(updated)
                AutoSyncScheduler.cancel(this)
                store.clearNewItems()
                store.clearLastSuccessfulSyncMillis()
            }
        }

        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        finish()
    }

    private fun extra(name: String): String? = intent.getStringExtra(name)?.let {
        runCatching { String(Base64.decode(it, Base64.DEFAULT), Charsets.UTF_8) }.getOrNull()
    }
}
