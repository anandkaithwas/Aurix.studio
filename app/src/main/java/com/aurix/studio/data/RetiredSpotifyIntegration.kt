package com.aurix.studio.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.work.WorkManager
import java.io.File
import java.security.KeyStore

/**
 * One-time retirement of the old Spotify account integration.
 *
 * Spotify's downloaded data importer is independent and is not touched. Existing playlists already written to Room
 * remain as ordinary local playlists; only account tokens, session cookies, sync metadata and scheduled sync work go.
 */
object RetiredSpotifyIntegration {
    private const val AUTH_PREFS = "spotify_auth"
    private const val ACCOUNT_PREFS = "spotify"
    private const val KEYSTORE_ALIAS = "prism_spotify_tokens"
    private const val WORK_NAME = "spotify_sync"
    private const val MARKER = "spotify-account-integration-removed-v1"

    private val cookieHosts = listOf(
        "https://open.spotify.com",
        "https://accounts.spotify.com",
        "https://www.spotify.com",
        "https://spotify.com",
        "https://challenge.spotify.com",
        "https://api-partner.spotify.com",
    )

    fun run(context: Context) {
        val marker = File(context.noBackupFilesDir, MARKER)
        if (marker.exists()) return

        context.getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences(ACCOUNT_PREFS, Context.MODE_PRIVATE).edit().clear().commit()

        runCatching {
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(KEYSTORE_ALIAS)
        }
        clearSpotifyCookies()
        runCatching { WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME) }

        // The old mirror/sync cache is retired. Room playlists are deliberately preserved as local playlists.
        runCatching { File(context.filesDir, "spotify").deleteRecursively() }
        runCatching { File(context.filesDir, "spotify_canvas.json").delete() }

        marker.parentFile?.mkdirs()
        runCatching { marker.createNewFile() }
    }

    private fun clearSpotifyCookies() = runCatching {
        val manager = CookieManager.getInstance()
        cookieHosts.forEach { host ->
            val names = manager.getCookie(host).orEmpty()
                .split(';')
                .map { it.substringBefore('=').trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            names.forEach { name ->
                manager.setCookie(host, "$name=; Max-Age=0; Path=/")
                manager.setCookie(host, "$name=; Max-Age=0; Path=/; Domain=.spotify.com")
            }
            WebStorage.getInstance().deleteOrigin(host)
        }
        manager.flush()
    }
}
