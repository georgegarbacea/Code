package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import java.io.File
import kotlin.math.abs

/** The catalog of Super Sync 2.0: complete, made of measurements that are still true, and printed for people to read. */
class EffectCatalogTest {
    @Test fun everyEffectIsInTheCatalogOnce() {
        assertEquals(Effects.ALL.map { it.id }, EffectCatalog.ALL.map { it.effectId }); assertEquals(EffectCatalog.ALL.size, EffectCatalog.ALL.map { it.effectId }.toSet().size)
        for (c in EffectCatalog.ALL) { assertTrue(c.effectId, c.minimumEnergy in 0..c.optimalEnergy && c.optimalEnergy <= c.maximumEnergy && c.maximumEnergy <= 100); assertTrue(c.effectId, c.minimumBPM < c.maximumBPM && c.minimumDuration in 4..c.maximumDuration && c.cooldown > 0)
            assertTrue(c.effectId, listOf(c.visualIntensity, c.visualComplexity, c.motionSpeed, c.symmetry, c.spatialCoverage).all { it in 0..100 }); if (c.canBeBaseEffect) assertTrue(c.effectId, c.compatibleMovingHeadPatterns.isNotEmpty() && c.suitableMusicSections.isNotEmpty() && c.suitableGenres.isNotEmpty()) }
        // nothing that somebody has to ask for comes by itself: Christmas, fireworks, whole-wall flashes
        assertTrue(EffectCatalog.automatic.none { it.occasion.isNotEmpty() && !it.canBeDropEffect && !it.canBeBaseEffect }); assertTrue(EffectCatalog.automatic.size > 120)
        // at every strength of music and in every part of a song there is a real choice
        for (e in 5..95 step 10) assertTrue("$e", EffectCatalog.automatic.count { e in it.minimumEnergy..it.maximumEnergy } >= 20)
        println("SYNC catalog ${EffectCatalog.ALL.size}, automatic ${EffectCatalog.automatic.size}, families ${EffectCatalog.ALL.groupingBy { it.effectFamily }.eachCount()}")
    }

    @Test fun theReadingsAreStillTrue() {
        // an effect that has been changed has to be measured again (EffectMeter.read(info).row())
        val said = EFFECT_READINGS.trim().lines().associate { val p = it.split(' '); p[0] to p.drop(1).take(18).map { v -> v.toFloat() } }
        val off = Effects.ALL.parallelStream().map { e -> val now = EffectMeter.read(e).row().split(' ').drop(1).take(18).map { it.toFloat() }; val was = said[e.id]!!
            val far = listOf(0 to 6f, 1 to 6f, 3 to 9f, 10 to 12f, 12 to 14f, 15 to 12f, 17 to 14f).filter { (i, tol) -> abs(now[i] - was[i]) > tol }; if (far.isEmpty()) "" else "${e.id}: " + far.joinToString { (i, _) -> "#$i ${was[i]} -> ${now[i]}" } }.toList().filter { it.isNotEmpty() }
        assertTrue("measure again: $off", off.isEmpty())
        assertTrue("black effects", said.none { it.key != "strobe" && it.value[0] < 1f && it.value[1] < 1f && it.value[3] < 1f })
    }

    @Test fun theTableForPeopleIsUpToDate() {
        val f = listOf(File("docs/CATALOG-EFECTE.md"), File("../docs/CATALOG-EFECTE.md")).firstOrNull { it.exists() } ?: File("../docs/CATALOG-EFECTE.md"); val want = head() + EffectCatalog.table()
        if (System.getenv("WRITE_DOCS") != null) { f.parentFile?.mkdirs(); f.writeText(want) }
        assertTrue("run the tests once with WRITE_DOCS=1", f.exists() && f.readText() == want)
    }
    private fun head() = "# Catalogul efectelor – Super Sync 2.0\n\nTabel scris de aplicație (`EffectCatalog.table()`), nu de mână. Cifrele vin din măsurarea fiecărui efect: a fost rulat 36 de secunde cu aceeași muzică de probă, tare și încet, " +
        "iar imaginea lui a fost analizată (`EffectMeter`). Intensitate, detaliu, viteză, simetrie, acoperire și răspuns la bătaie sunt pe scara 0–100.\n\n" +
        "Total: ${EffectCatalog.ALL.size} efecte; ${EffectCatalog.automatic.size} pot fi alese singure de regizor; restul apar doar la cerere (${EffectCatalog.ALL.filter { it !in EffectCatalog.automatic }.joinToString(", ") { it.effectName }}).\n\n" +
        EffectCatalog.ALL.groupBy { it.effectFamily }.toSortedMap().entries.joinToString("\n") { (f, l) -> "- **${f.label}** (${l.size}): ${l.joinToString(", ") { it.effectName }}" } + "\n\n"
}
