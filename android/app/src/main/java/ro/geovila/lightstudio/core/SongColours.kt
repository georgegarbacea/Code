package ro.geovila.lightstudio.core

/**
 * The colours of one song, the same on the wall and on the heads: cold in the verse, warm in the chorus, deep in the quiet
 * parts, one going over into the other in the climb.  The drop strikes white (see [ShowEngine]) and then wears both.
 */
class SongColours private constructor(val id: String, val name: String, val verse: IntArray, val chorus: IntArray) {
    private fun ring(part: String, vararg c: Int) = Palette("song_${id}_$part", name, c + c[0], true)
    private fun deep(c: Int): Int { val k = 0.62f; return ((c shr 16 and 255) * k).toInt() shl 16 or (((c shr 8 and 255) * k).toInt() shl 8) or (c and 255) }
    private val quietP = ring("quiet", *IntArray(verse.size) { deep(verse[it]) })
    private val verseP = ring("verse", *verse)
    private val climbP = ring("climb", verse[0], verse[1], chorus[2], chorus[0], verse[2])
    private val chorusP = ring("chorus", *chorus)
    private val dropP = ring("drop", chorus[0], chorus[1], verse[0], chorus[2], chorus[0], verse[1])

    fun at(part: SongPart): Palette = when (part) {
        SongPart.CHORUS -> chorusP; SongPart.DROP -> dropP; SongPart.BUILD -> climbP; SongPart.VERSE -> verseP; else -> quietP
    }

    companion object {
        /** The owner wants the colours of the effect for this song, as for any other. */
        const val NONE = "none"
        val ALL = listOf(
            SongColours("ice_fire", "Gheață și foc", intArrayOf(0x0050ff, 0x00a8ff, 0x30e0ff), intArrayOf(0xff2000, 0xff6a00, 0xffa800)),
            SongColours("ocean_neon", "Ocean și neon", intArrayOf(0x0070ff, 0x00c8e8, 0x00a0c0), intArrayOf(0xff1080, 0xff3050, 0xff40a0)),
            SongColours("night_gold", "Noapte și aur", intArrayOf(0x3020ff, 0x6a30ff, 0x2058ff), intArrayOf(0xffa000, 0xffcc40, 0xff7000)),
            SongColours("forest_sunset", "Pădure și apus", intArrayOf(0x00d060, 0x00ffa0, 0x00b8b0), intArrayOf(0xff4a20, 0xff2a60, 0xff9030)),
            SongColours("violet_sun", "Violet și soare", intArrayOf(0x7020ff, 0xa040ff, 0x4840ff), intArrayOf(0xffe000, 0xffb000, 0xff8000)),
            SongColours("mint_ruby", "Mentă și rubin", intArrayOf(0x20ffc0, 0x40e0ff, 0x10d0a0), intArrayOf(0xff1030, 0xff4030, 0xff2060)),
        )
        private val parts = listOf(SongPart.CHORUS, SongPart.DROP, SongPart.BUILD, SongPart.VERSE, SongPart.BREAK)
        private val byPalette: Map<String, Palette> by lazy { ALL.flatMap { s -> parts.map { s.at(it) } }.associateBy { it.id } }
        fun palette(id: String): Palette? = if (id.startsWith("song_")) byPalette[id] else null

        /** For a song that has just been learned: the colours the others wear least. */
        fun fresh(others: List<LearnedSong>): String { val worn = others.groupingBy { it.dress?.id }.eachCount(); return ALL.minByOrNull { worn[it.id] ?: 0 }!!.id }
        fun of(s: LearnedSong): SongColours? = if (s.colours == NONE) null else ALL.firstOrNull { it.id == s.colours } ?: ALL[Math.floorMod(s.name.hashCode() + s.print.size, ALL.size)]
    }
}
