package app.novadrive.launcher

import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.novadrive.launcher.media.MediaState
import app.novadrive.launcher.media.NowPlaying
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Sessão de mídia REAL do Android (como a do Open Headunit com a sincronização ligada) →
 * MediaRepository → o que o cartão "Tocando agora" mostra, e os botões chegando à sessão.
 */
@RunWith(AndroidJUnit4::class)
class NowPlayingDeviceTest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private val container = (ctx.applicationContext as NovaDriveApp).container
    private val main = Handler(Looper.getMainLooper())
    private lateinit var session: MediaSession
    private val commands = CopyOnWriteArrayList<String>()

    @Before fun setUp() {
        // Mesma coisa que o usuário faz em "Acesso às notificações".
        val me = "${ctx.packageName}/app.novadrive.launcher.media.MediaListenerService"
        shell("settings put secure enabled_notification_listeners $me")
        instr.runOnMainSync {
            session = MediaSession(ctx, "teste-open-headunit")
            session.setCallback(object : MediaSession.Callback() {
                override fun onPlay() { commands += "play" }
                override fun onPause() { commands += "pause" }
                override fun onSkipToNext() { commands += "next" }
                override fun onSkipToPrevious() { commands += "previous" }
            }, main)
            @Suppress("DEPRECATION")
            session.setFlags(MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS or MediaSession.FLAG_HANDLES_MEDIA_BUTTONS)
            session.setMetadata(track("Evidências", "Chitãozinho & Xororó"))
            session.setPlaybackState(state(PlaybackState.STATE_PLAYING, 12_000))
            session.isActive = true
            container.media.start()
        }
    }

    @After fun tearDown() {
        instr.runOnMainSync {
            container.media.stop()
            session.release()
        }
    }

    @Test fun metadataReachesCard() {
        val np = await { it.title == "Evidências" }
        assertEquals("Chitãozinho & Xororó", np.artist)
        assertTrue(np.isPlaying)
        assertEquals(240_000L, np.durationMs)
        val art = awaitArt()
        // Capa de 720 px reduzida para no máximo 256 px (RAM).
        assertTrue("capa ${art.width}x${art.height}", art.width <= 256 && art.height <= 256)
    }

    @Test fun stateUpdatesKeepSameCover() {
        await { it.title == "Evidências" }
        val art = awaitArt()
        // O Open Headunit atualiza o estado a cada segundo: a capa não pode ser decodificada de novo.
        repeat(5) { i ->
            instr.runOnMainSync { session.setPlaybackState(state(PlaybackState.STATE_PLAYING, 13_000L + i * 1_000)) }
            SystemClock.sleep(300)
        }
        assertSame(art, current().art)
    }

    @Test fun newTrackUpdatesCard() {
        await { it.title == "Evidências" }
        instr.runOnMainSync { session.setMetadata(track("Ainda Gosto Dela", "Skank")) }
        val np = await { it.title == "Ainda Gosto Dela" }
        assertEquals("Skank", np.artist)
    }

    @Test fun pauseShowsPlayButton() {
        await { it.isPlaying }
        instr.runOnMainSync { session.setPlaybackState(state(PlaybackState.STATE_PAUSED, 20_000)) }
        val np = await { !it.isPlaying }
        assertEquals("Evidências", np.title)
    }

    @Test fun buttonsReachSession() {
        await { it.isPlaying }
        instr.runOnMainSync { container.media.playPause() }
        instr.runOnMainSync { container.media.next() }
        instr.runOnMainSync { container.media.previous() }
        val deadline = SystemClock.elapsedRealtime() + 5_000
        while (commands.size < 3 && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(100)
        assertEquals(listOf("pause", "next", "previous"), commands.toList())
    }

    @Test fun diagnosticsListsSession() {
        await { it.title == "Evidências" }
        val s = container.media.sessions.value.firstOrNull { it.packageName == ctx.packageName }
        assertNotNull(s)
        assertEquals(PlaybackState.STATE_PLAYING, s!!.state)
        assertEquals("Evidências", s.title)
        assertTrue(s.hasArt)
        assertTrue(s.chosen)
    }

    @Test fun noMetadataFallsBackWithoutCrash() {
        await { it.title == "Evidências" }
        instr.runOnMainSync { session.setMetadata(null) }
        val np = await { it.title.isEmpty() }
        assertFalse(np.artist.isNotEmpty())
    }

    // ---- utilitários ----

    private fun track(title: String, artist: String): MediaMetadata {
        val cover = Bitmap.createBitmap(720, 720, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        return MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, "Teste")
            .putLong(MediaMetadata.METADATA_KEY_DURATION, 240_000)
            .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover)
            .build()
    }

    private fun state(s: Int, pos: Long) = PlaybackState.Builder()
        .setState(s, pos, if (s == PlaybackState.STATE_PLAYING) 1f else 0f)
        .setActions(
            PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS,
        )
        .build()

    private fun current(): NowPlaying = (container.media.state.value as MediaState.Active).now

    private fun await(cond: (NowPlaying) -> Boolean): NowPlaying {
        val deadline = SystemClock.elapsedRealtime() + 10_000
        while (SystemClock.elapsedRealtime() < deadline) {
            val s = container.media.state.value
            if (s is MediaState.Active && s.now.packageName == ctx.packageName && cond(s.now)) return s.now
            SystemClock.sleep(100)
        }
        throw AssertionError("tempo esgotado; estado = ${container.media.state.value}")
    }

    private fun awaitArt(): androidx.compose.ui.graphics.ImageBitmap {
        val deadline = SystemClock.elapsedRealtime() + 10_000
        while (SystemClock.elapsedRealtime() < deadline) {
            (container.media.state.value as? MediaState.Active)?.now?.art?.let { return it }
            SystemClock.sleep(100)
        }
        throw AssertionError("capa não chegou")
    }

    private fun shell(cmd: String) {
        // Lê a saída até o fim: fechar antes pode interromper o comando.
        instr.uiAutomation.executeShellCommand(cmd).use { pfd ->
            java.io.FileInputStream(pfd.fileDescriptor).use { it.readBytes() }
        }
    }
}
