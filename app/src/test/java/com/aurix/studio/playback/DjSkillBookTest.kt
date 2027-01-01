package com.aurix.studio.playback

import com.aurix.studio.playback.DjPersonality.CHILL
import com.aurix.studio.playback.DjPersonality.PARTY
import com.aurix.studio.playback.DjPersonality.SMOOTH
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The AI DJ's skills: asked for every decision, and each one changes what's played. */
class DjSkillBookTest {
    private val c = MusicKey(0, false, 0.2f); private val g = MusicKey(7, false, 0.2f); private val f = MusicKey(5, false, 0.2f); private val fSharp = MusicKey(6, false, 0.2f)
    private fun ask(t: DjTask, mood: DjPersonality = SMOOTH, a: DjDeck = DjDeck(), b: DjDeck = DjDeck(), flow: DjFlow = mood.flow) = DjSkillBook.ask(t, DjScene(mood, flow, a, b))
    private fun tempo(bpm: Double, first: Long = 800, lengthMs: Long = 260_000): Tempo {
        val beat = 60_000 / bpm; val n = ((lengthMs - 3_000 - first) / beat).toLong()
        return Tempo(bpm, 9.0, 300, lengthMs - 2_000, first, Math.round(first + n * beat), 0, 0)
    }

    @Test fun everySkillIsFoundForItsTasksAndTaughtInWords() {
        for (s in DjSkill.entries) { assertTrue(s.name, s.tasks.isNotEmpty() && s.lesson.length > 30); for (t in DjTask.entries) assertEquals(s in DjSkillBook.skillsFor(t), t in s.tasks) }
        for (t in DjTask.entries) assertTrue("$t", DjSkillBook.skillsFor(t).isNotEmpty())
    }

    @Test fun nothingKnownIsNotGuessedAt() {
        for (t in listOf(DjTask.SET_ORDER, DjTask.HAND_OVER, DjTask.LAYERS)) for (m in DjPersonality.entries) assertTrue("$t $m", ask(t, m).skills.isEmpty())
    }

    @Test fun aHarderSongComesInQuicklyAndACalmerOneSoftly() {
        val calm = DjDeck(100.0, c, feel = -14.0); val hard = DjDeck(100.0, c, feel = -8.0)
        val up = ask(DjTask.LAYERS, PARTY, calm, hard)
        assertTrue(up.hurry && DjSkill.LIFT_QUICKLY in up.skills && up.sounds == 1f)
        assertEquals(8, up.beats(16, 600.0, 27_000.0))
        val down = ask(DjTask.LAYERS, PARTY, hard, calm)
        assertTrue(down.sweep && down.sounds < 0.5f && DjSkill.LAND_SOFTLY in down.skills)
    }

    @Test fun songsThatFitStayInTheMixWhereThereIsRoom() {
        val call = ask(DjTask.LAYERS, SMOOTH, DjDeck(110.0, c, -10.0), DjDeck(111.0, g, -10.5))
        assertEquals(listOf(DjSkill.MEET_ON_THE_PHRASE, DjSkill.LET_IT_RIDE), call.skills)
        assertEquals(48, call.beats(32, 60_000 / 110.0, 27_000.0))
        assertEquals("no room: as usual, never cut in half", 32, call.beats(32, 60_000 / 90.0, 27_000.0))
        assertFalse("a party moves on", ask(DjTask.LAYERS, PARTY, DjDeck(110.0, c, -10.0), DjDeck(111.0, g, -10.5)).linger)
    }

    @Test fun theHandOverIsPlayedAsTheSkillsSay() {
        val leaves = DjSegment(60_000, 135_000, 1.0); val enters = DjSegment(70_300, 145_300, 1.0)
        fun place(b: Double, key: MusicKey, call: DjCall) = DjMoves.place(MixSide(tempo(100.0), c, null, 260_000), leaves, MixSide(tempo(b), key, null, 260_000), enters, call = call)!!
        val usual = place(100.0, g, DjCall.USUAL)
        assertEquals(Move.BASS_SWAP, usual.move)
        val stretched = ask(DjTask.HAND_OVER, a = DjDeck(100.0, c), b = DjDeck(107.0, g))
        assertEquals(listOf(DjSkill.MEET_ON_THE_PHRASE, DjSkill.SHORT_WHEN_STRETCHED), stretched.skills)
        assertEquals("two bars for four", 4_800, place(107.0, g, stretched).lengthMs)
        val thin = ask(DjTask.HAND_OVER, a = DjDeck(100.0, c, bass = 0.5f), b = DjDeck(100.0, g, bass = 0.01f))
        assertEquals(Move.FILTER_OUT, place(100.0, g, thin).move)
        assertTrue(ask(DjTask.HAND_OVER, a = DjDeck(100.0, c), b = DjDeck(100.0, fSharp)).hurry)
    }

    @Test fun aSongIsPlayedAsLongAsTheRoomWantsInWholePhrases() {
        fun ms(m: DjPersonality, t: Tempo?) = ask(DjTask.EXCERPT, m).excerptMs(t)
        assertTrue(ms(PARTY, null) < ms(SMOOTH, null) && ms(SMOOTH, null) < ms(CHILL, null))
        for (m in DjPersonality.entries) for (bpm in listOf(72.0, 90.0, 100.0, 128.0, 150.0)) {
            val t = tempo(bpm); val x = ms(m, t)
            assertTrue("$m at $bpm: $x", x in DjSegmentPlanner.MIN_LENGTH_MS..DjSegmentPlanner.MAX_LENGTH_MS)
            val phrases = x / (t.periodMs * 16)
            assertEquals("$m at $bpm", Math.round(phrases).toDouble(), phrases, 0.001)
        }
        // And that's what's picked of a song.
        val s = DjSegmentPlanner.pick(120_000, null, tempo(120.0), 260_000, ms(PARTY, tempo(120.0)))!!
        assertEquals(64_000, s.durationMs)
    }

    @Test fun aSetBuildsUpTheWheelAndWithoutFallingBack() {
        fun cost(a: DjDeck, b: DjDeck, flow: DjFlow) = ask(DjTask.SET_ORDER, a = a, b = b, flow = flow).cost
        assertTrue("one hour on, not back", cost(DjDeck(key = c), DjDeck(key = g), DjFlow.BUILD) < cost(DjDeck(key = c), DjDeck(key = f), DjFlow.BUILD))
        assertTrue(cost(DjDeck(120.0), DjDeck(105.0), DjFlow.BUILD) > cost(DjDeck(105.0), DjDeck(120.0), DjFlow.BUILD))
        assertTrue(cost(DjDeck(90.0), DjDeck(105.0), DjFlow.WIND_DOWN) > 0)
        assertEquals("half the count is the same speed", 0.0, cost(DjDeck(120.0), DjDeck(60.0), DjFlow.BUILD), 0.0)
        assertTrue(cost(DjDeck(feel = -16.0), DjDeck(feel = -7.0), DjFlow.STEADY) > cost(DjDeck(feel = -11.0), DjDeck(feel = -7.0), DjFlow.STEADY))
        // The order itself follows: F and G are as near to C as each other, and a building set goes up to G.
        fun t(id: String, k: MusicKey) = DjTrack(id, k, 120.0, null, id)
        for (given in listOf(listOf(t("f", f), t("g", g)), listOf(t("g", g), t("f", f)))) assertEquals("g", DjSequencer.newSetLead(t("c", c), given))
    }

    private fun DjSequencer.newSetLead(start: DjTrack, tracks: List<DjTrack>) =
        tracks.minBy { step(start, it, 0.5, 0.5, 1, 2, DjFlow.BUILD, taught = taught(start, it, DjFlow.BUILD, SMOOTH)) }.id
}
