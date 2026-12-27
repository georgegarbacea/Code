package ro.geovila.lightstudio

import org.junit.Assert.*
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.abs
import kotlin.math.exp

/** The heads leave for their next place before the beat, so that the blow of the light finds them there. */
class PreparedTest {
    private val dt = 1f / 60f
    private fun song(i: Int, bpm: Float): AudioFeatures { val bt = i * dt * bpm / 60f; val b = bt.toInt(); val ph = bt - b; val hit = exp(-ph * 5f)
        return AudioFeatures(t = i * dt, level = 0.8f, bass = 0.4f + 0.5f * hit, sub = hit, mid = 0.5f, high = 0.4f, onset = hit, bpm = bpm, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = b, energy = 0.85f, energyLong = 0.8f, silent = false, silenceS = 0f) }

    /** Where the head came from somewhere else for this beat: how far it still moves while the blow is at its brightest (0.07 s), and how many beats find it in place. */
    private class Way(val missed: Map<String, Int>, val leaps: Int, val there: Int, val onBeat: Float, val lit: Float, val travel: Float)
    private fun way(cfg: AppConfig, st: ShowState, bpm: Float): Way {
        val e = ShowEngine(cfg); val p = cfg.profile(cfg.fixtures[0].profileId)!!; val at = ArrayList<Pair<Float, Float>>(); val light = ArrayList<Float>(); val n = 60 * 60; val leap = ArrayList<Boolean>(); val name = ArrayList<String>(); val missed = java.util.TreeMap<String, Int>()
        repeat(n) { i -> val f = e.step(dt, song(i, bpm), st); at += FixtureDmx.angles(cfg.fixtures[0], p, f.heads[0].px, f.heads[0].py); light += f.heads[0].dimmer; name += e.mh.stage?.let { "${it.picture}/${it.beat}" } ?: f.program.name; leap += e.mh.stage.let { if (it == null) f.program == MhProgram.WHIP || f.program == MhProgram.RANDOM || f.program == MhProgram.NOD else it.picture in setOf(0, 1, 3, 5, 9, 12, 13) } }
        fun d(a: Int, b: Int) = maxOf(abs(at[a].first - at[b].first), abs(at[a].second - at[b].second))
        var leaps = 0; var there = 0; var sum = 0f; var lit = 0; var all = 0f
        for (i in 900 until n - 60) { all += d(i, i - 1); if (light[i] > 0.1f) lit++
            if ((i * dt * bpm / 60f).toInt() == ((i - 1) * dt * bpm / 60f).toInt()) continue
            val half = (60f / bpm * 30f).toInt(); if (!leap[i] || d(i - half, i + half) < 12f) continue
            leaps++; val left = d(i, i + 4); sum += left; if (left < 4f) there++ else missed.merge(name[i], 1, Int::plus) }
        return Way(missed, leaps, there, sum / leaps, lit / (n - 960f), all / (n - 960) * 60f)
    }

    @Test fun theHeadIsThereWhenTheBeatFalls() {
        val jobs = ArrayList<() -> String>(); val late = ArrayList<String>()
        for ((name, st) in listOf("supersync" to Duos.byId(Duos.SYNC)!!.apply(ShowState()), "stage" to Duos.byId("stage")!!.apply(ShowState()), "bass" to Duos.byId("bass")!!.apply(ShowState()), "fireworks" to Duos.byId("fireworks")!!.apply(ShowState()), "fire" to Duos.byId("fire")!!.apply(ShowState()), "ai" to ShowState(mode = Mode.PARTY, partyStyle = Moods.DIRECTOR)))
            for (bpm in listOf(100f, 128f, 150f)) jobs += { val w = way(installedConfig(), st, bpm)
                "SYNC way $name at $bpm: there ${w.there} of ${w.leaps}, ${"%.1f".format(w.onBeat)} deg still to go, lit ${(w.lit * 100).toInt()}%, ${w.travel.toInt()} deg/s ${w.missed}".also { said -> if (w.there < w.leaps * (if (bpm > 140f) 0.75f else 0.9f)) synchronized(late) { late += said } } }
        jobs.parallelStream().map { it() }.toList().forEach { println(it) }; assertTrue(late.joinToString("; "), late.isEmpty())
    }
}
