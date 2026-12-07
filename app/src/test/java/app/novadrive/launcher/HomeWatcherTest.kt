package app.novadrive.launcher

import app.novadrive.launcher.apps.HeadunitPreset
import app.novadrive.launcher.system.AutoSetup
import app.novadrive.launcher.system.HomeWatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeWatcherTest {
    private val oem = setOf("oem.launcher")

    @Test fun bouncesOnlyOemLauncher() {
        assertTrue(HomeWatcher.shouldBounce("oem.launcher", oem, enabled = true, now = 10_000, lastJump = 0))
        assertFalse(HomeWatcher.shouldBounce("com.spotify.music", oem, enabled = true, now = 10_000, lastJump = 0))
    }

    @Test fun respectsToggle() {
        assertFalse(HomeWatcher.shouldBounce("oem.launcher", oem, enabled = false, now = 10_000, lastJump = 0))
    }

    @Test fun debounces500ms() {
        assertFalse(HomeWatcher.shouldBounce("oem.launcher", oem, enabled = true, now = 10_499, lastJump = 10_000))
        assertTrue(HomeWatcher.shouldBounce("oem.launcher", oem, enabled = true, now = 10_500, lastJump = 10_000))
    }

    @Test fun explicitOpenIsKeptUntilAnotherAppComesToFront() {
        HomeWatcher.allow("oem.launcher")
        assertFalse(HomeWatcher.onWindow("oem.launcher", oem, enabled = true, now = 10_000, lastJump = 0))
        assertFalse(HomeWatcher.onWindow("oem.launcher", oem, enabled = true, now = 20_000, lastJump = 0))
        assertFalse(HomeWatcher.onWindow("com.spotify.music", oem, enabled = true, now = 30_000, lastJump = 0))
        assertTrue(HomeWatcher.onWindow("oem.launcher", oem, enabled = true, now = 40_000, lastJump = 0))
    }
}

class AutoSetupTest {
    private val me = "app.novadrive.launcher/app.novadrive.launcher.system.HomeWatcherService"

    @Test fun addsKeepingOthers() {
        assertEquals("other/.Svc:$me", AutoSetup.members("other/.Svc", me, present = true))
        assertEquals(me, AutoSetup.members(null, me, present = true))
        assertNull(AutoSetup.members("other/.Svc:$me", me, present = true))
    }

    @Test fun removesKeepingOthers() {
        assertEquals("other/.Svc", AutoSetup.members("other/.Svc:$me", me, present = false))
        assertNull(AutoSetup.members("other/.Svc", me, present = false))
    }
}

class HeadunitPresetTest {
    @Test fun matchesOpenHeadunitBackupFormat() {
        val root = org.json.JSONObject(HeadunitPreset.json())
        assertEquals("open-headunit-settings", root.getString("format"))
        assertEquals(1, root.getInt("version"))
        val s = root.getJSONObject("settings")
        assertTrue(s.getBoolean("sync-media-session-aa-metadata"))
        assertTrue(s.getBoolean("auto-start-on-usb"))
        assertTrue(s.getBoolean("auto-connect-single-usb"))
        assertTrue(s.getBoolean("listen-for-usb-devices"))
        // Mesmo padrão de nome que o Open Headunit procura em Download/.
        assertTrue(Regex("""open-headunit-settings-\d{8}-\d{6}\.json""").matches(HeadunitPreset.fileName()))
    }
}
