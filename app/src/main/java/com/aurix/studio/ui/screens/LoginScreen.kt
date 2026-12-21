package com.aurix.studio.ui.screens

import com.aurix.studio.R
import com.aurix.studio.tr
import com.aurix.studio.ui.components.AurixTextButton
import com.aurix.studio.ui.theme.AurixIcons
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.aurix.studio.ui.theme.LocalContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.LaunchedEffect

/**
 * Signs in through Google's own web sign-in page. Prism never sees your
 * password — it only keeps the resulting YouTube Music session cookies.
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(onDone: () -> Unit, onBack: () -> Unit, addAccount: Boolean = false) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf(0f) }
    var finishing by remember { mutableStateOf(false) }
    var pasteDialog by remember { mutableStateOf(false) }
    // Adding an account goes through Google's "add another account", which keeps the ones already signed in on this
    // web session. Signed in with a pasted cookie, there's no such session here: it's then an ordinary sign-in.
    val adding = remember {
        addAccount && CookieManager.getInstance().getCookie("https://music.youtube.com")?.contains("SAPISID=") == true
    }
    /** While adding: Google's pages have been shown, so landing back on YouTube Music means the account is in. */
    var sawGoogle by remember { mutableStateOf(false) }

    /** The session now holds one more Google account: kept, and the account list opens from Settings. */
    fun completeAdd(cookie: String) {
        if (finishing) return
        finishing = true
        scope.launch {
            CookieManager.getInstance().flush()
            val s = c.settings.current
            c.settings.saveIdentity(s.authUser, s.dataSyncId, cookie)
            android.widget.Toast.makeText(
                c.app, tr(R.string.account_added_pick_its_channel_under), android.widget.Toast.LENGTH_LONG,
            ).show()
            onBack()
        }
    }

    fun complete(cookie: String) {
        if (finishing) return
        // The web page goes away as soon as the session exists, so nobody is left on YouTube's site.
        finishing = true
        scope.launch {
            CookieManager.getInstance().flush()
            val (visitor, dataSync) = withTimeoutOrNull(10_000) { c.innerTube.sessionInfo(cookie) } ?: (null to null)
            c.settings.saveAccount(cookie, visitor.orEmpty(), dataSync.orEmpty())
            c.settings.setOnboarded(true)
            // Wait until the saved cookie is what requests will actually use,
            // otherwise the first account/library calls go out signed-out.
            c.settings.flow.first { it.cookie == cookie }
            // Name, picture and library fill in once Prism is open; no need to hold sign-in up for them.
            c.scope.launch {
                val info = withTimeoutOrNull(15_000) { runCatching { c.ytm.accountInfo() }.getOrNull() }
                if (info != null) c.settings.saveAccountInfo(info.name, info.email, info.avatar)
                c.library.syncInBackground()
            }
            onDone()
        }
    }

    /** Signed in once the YouTube session cookies exist, whatever page the WebView is on. */
    fun checkCookies() {
        // Adding: the cookies are there from the start; [completeAdd] waits for the way back to YouTube Music.
        if (finishing || adding) return
        val cm = CookieManager.getInstance()
        val cookie = cm.getCookie("https://music.youtube.com") ?: cm.getCookie("https://www.youtube.com") ?: return
        if (cookie.contains("SAPISID=") || cookie.contains("__Secure-3PAPISID=")) complete(cookie)
    }

    LaunchedEffect(Unit) {
        while (isActive && !finishing) {
            checkCookies()
            delay(500)
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = { Text(tr(R.string.sign_in_to_youtube_music)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(AurixIcons.ArrowBack, tr(R.string.back)) } },
            actions = { AurixTextButton(onClick = { pasteDialog = true }) { Text(tr(R.string.use_cookie)) } },
        )
        if (finishing) {
            Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                com.aurix.studio.ui.components.AurixSpinner(Modifier.size(30.dp))
                Spacer(Modifier.height(20.dp))
                Text(tr(R.string.signing_you_in_to_aurix), style = MaterialTheme.typography.titleMedium)
            }
            return@Column
        }
        if (progress < 1f) com.aurix.studio.ui.components.AurixProgressBar({ progress }, Modifier.fillMaxWidth(), height = 2.dp)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            onRelease = { it.stopLoading(); it.destroy() },
            factory = { ctx ->
                WebView(ctx).apply {
                    // Fills the box (see a WRAP_CONTENT WebView measures viewport units as 0).
                    layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    // Google blocks sign-in from user agents flagged as embedded web views.
                    settings.userAgentString = settings.userAgentString.replace("; wv", "")
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webChromeClient = object : android.webkit.WebChromeClient() {
                        override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress / 100f }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean {
                            checkCookies()
                            if (finishing) return true
                            // Keep everything inside this WebView; app-link schemes
                            // (intent://, vnd.youtube://) would otherwise dead-end.
                            val scheme = request.url.scheme ?: return false
                            if (scheme != "http" && scheme != "https") {
                                if (view.url?.contains("music.youtube.com") != true) view.loadUrl("https://music.youtube.com/")
                                return true
                            }
                            return false
                        }

                        // Catch the session the moment a redirect sets it, before YouTube's page draws.
                        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) { checkCookies() }
                        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) { checkCookies() }

                        override fun onPageFinished(view: WebView, url: String) {
                            checkCookies()
                            if (finishing) return
                            val host = android.net.Uri.parse(url).host.orEmpty()
                            if (adding) {
                                if (host == "accounts.google.com") sawGoogle = true
                                else if (sawGoogle && host == "music.youtube.com") {
                                    CookieManager.getInstance().getCookie("https://music.youtube.com")?.let(::completeAdd)
                                }
                                return
                            }
                            val cm = CookieManager.getInstance()
                            // Signed in, but left on a YouTube or Google page that isn't Music
                            // (youtube.com's home, Google's account page): hop to Music so its session cookies get set.
                            val strayYouTube = host.endsWith("youtube.com") && host != "music.youtube.com" &&
                                cm.getCookie("https://www.youtube.com")?.contains("SID=") == true
                            val strayGoogle = (host == "myaccount.google.com" || host == "www.google.com") &&
                                cm.getCookie("https://accounts.google.com")?.contains("SID=") == true
                            if (strayYouTube || strayGoogle) view.loadUrl("https://music.youtube.com/")
                        }
                    }
                    loadUrl(
                        if (adding) "https://accounts.google.com/AddSession?continue=https%3A%2F%2Fmusic.youtube.com%2F&service=youtube"
                        else "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com%2F&service=youtube&passive=true",
                    )
                }
            },
        )
    }

    if (pasteDialog) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pasteDialog = false },
            title = { Text(tr(R.string.sign_in_with_a_cookie)) },
            text = {
                Column {
                    Text(
                        tr(R.string.if_google_blocks_the_embedded_sign),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(10.dp))
                    com.aurix.studio.ui.components.AurixTextField(text, { text = it }, Modifier.fillMaxWidth().height(140.dp), placeholder = { Text(tr(R.string.sapisid_secure_3papisid)) })
                }
            },
            confirmButton = {
                AurixTextButton(enabled = text.contains("SAPISID"), onClick = { pasteDialog = false; complete(text.trim()) }) { Text(tr(R.string.sign_in)) }
            },
            dismissButton = { AurixTextButton(onClick = { pasteDialog = false }) { Text(tr(R.string.cancel)) } },
        )
    }
}
