package com.aurix.studio

import com.aurix.studio.data.ModelStore
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The big files some features need come from Aurix.Studio's own release, and nothing from Prism's. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ModelDownloadsTest {
    @Test fun theyComeFromOurOwnRelease() {
        assertEquals("https://github.com/anandkaithwas/Aurix.studio/releases/download/models-v1", ModelStore.BASE)
        assertTrue(ModelStore.Model.entries.none { it.url.orEmpty().contains("Yigder") })
    }

    /** Each one downloaded, checked and unpacked by the app itself. Live. */
    @Category(LiveNetwork::class)
    @Test fun eachOneReallyDownloads() = runBlocking {
        val store = ModelStore(RuntimeEnvironment.getApplication(), OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build())
        ModelStore.Model.entries.forEach { m ->
            val ok = store.download(m)
            println("[live] ${m.file}: ${store.states.value[m]}, ${store.sizeOnPhone(m)} bytes")
            assertTrue(m.file, ok && File(store.dir(m).path).isDirectory)
        }
    }
}
