package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.AppConfig
import ro.geovila.lightstudio.core.AudioFeatures
import ro.geovila.lightstudio.core.DMX_NODE_IP
import ro.geovila.lightstudio.core.DmxNodeCfg
import ro.geovila.lightstudio.core.HeadFxLib
import ro.geovila.lightstudio.core.MhProgram
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.ShowEngine
import ro.geovila.lightstudio.core.ShowState
import ro.geovila.lightstudio.core.sanitize

class HeadsTest {
    @Test fun theConvertorIsFilledInOnceAndATypedAddressStays() {
        val fresh = AppConfig().dmxNode
        assertEquals(DMX_NODE_IP, fresh.ip); assertTrue(fresh.enabled); assertEquals(0, fresh.universe)
        val old = sanitize(AppConfig(version = 4, dmxNode = DmxNodeCfg(ip = "", enabled = false)))
        assertEquals(DMX_NODE_IP, old.dmxNode.ip); assertTrue(old.dmxNode.enabled)
        val typed = sanitize(AppConfig(version = 4, dmxNode = DmxNodeCfg(ip = "10.0.0.9", enabled = false, universe = 2)))
        assertEquals("10.0.0.9", typed.dmxNode.ip); assertEquals(false, typed.dmxNode.enabled); assertEquals(2, typed.dmxNode.universe)
        assertEquals(listOf(1, 14), AppConfig().fixtures.map { it.address })
    }

    @Test fun everyLookLightsTheHeadsAndKeepsThemInTheirWindow() {
        for (look in HeadFxLib.list.filter { !it.auto }) for (mode in listOf(Mode.CHALET, Mode.PARTY)) {
            val engine = ShowEngine(AppConfig())
            var f = engine.step(1f / 60f, AudioFeatures(), ShowState(mode = mode, headFx = look.id))
            var moved = 0f; var lastX = 0f
            repeat(600) {
                f = engine.step(1f / 60f, AudioFeatures(), ShowState(mode = mode, headFx = look.id))
                for (h in f.heads) assertTrue(look.id, h.px in -1f..1f && h.py in -1f..1f)
                moved += kotlin.math.abs(f.heads[0].px - lastX) + kotlin.math.abs(f.heads[0].py); lastX = f.heads[0].px
            }
            assertTrue("${look.id} dark in $mode", f.heads.all { it.dimmer > 0f })
            assertEquals(look.id, look.program, f.program)
            if (look.program != MhProgram.HOME) assertTrue("${look.id} still", moved > 1f)
            assertTrue(look.id, f.dmx.any { it.toInt() != 0 })
        }
    }

    @Test fun headsOffAndBlackoutStillWin() {
        for (st in listOf(ShowState(headFx = "circle", headsEnabled = false), ShowState(headFx = "circle", blackout = true))) {
            val engine = ShowEngine(AppConfig())
            var f = engine.step(1f / 60f, AudioFeatures(), st)
            repeat(200) { f = engine.step(1f / 60f, AudioFeatures(), st) }
            assertTrue(f.heads.all { it.dimmer == 0f })
        }
    }
}
