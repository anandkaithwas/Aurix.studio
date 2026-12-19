package com.aurix.studio.data

import android.content.Context
import android.webkit.CookieManager
import androidx.work.WorkManager
import java.io.File
import java.security.KeyStore

/**
 * Clears what two removed account connections left on phones that used an older version: their saved sign-ins, cookies,
 * cached lists and scheduled work. Nothing here connects anywhere. Run at each start, after a pending backup is restored,
 * so an old backup can't bring a sign-in back. Playlists and plays already in the library stay.
 */
object RetiredAccounts {
    private const val MUSIC = "spotify"
    private const val CHAT = "discord"

    fun clear(context: Context) {
        for (name in listOf(MUSIC, "${MUSIC}_auth", CHAT)) context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry("prism_${MUSIC}_tokens") }
        runCatching { WorkManager.getInstance(context).cancelUniqueWork("${MUSIC}_sync") }
        runCatching { File(context.filesDir, MUSIC).deleteRecursively() }
        runCatching { File(context.filesDir, "${MUSIC}_canvas.json").delete() }
        runCatching { clearCookies() }
    }

    private fun clearCookies() {
        val manager = CookieManager.getInstance()
        for (host in listOf("open", "accounts", "www")) {
            val url = "https://$host.$MUSIC.com"
            manager.getCookie(url).orEmpty().split(';').map { it.substringBefore('=').trim() }.filter { it.isNotEmpty() }.distinct().forEach { name ->
                manager.setCookie(url, "$name=; Max-Age=0; Path=/")
                manager.setCookie(url, "$name=; Max-Age=0; Path=/; Domain=.$MUSIC.com")
            }
        }
        manager.flush()
    }
}
