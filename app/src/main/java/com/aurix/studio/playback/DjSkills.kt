package com.aurix.studio.playback

import com.aurix.studio.playback.DjPersonality.CHILL
import com.aurix.studio.playback.DjPersonality.DESI
import com.aurix.studio.playback.DjPersonality.PARTY
import com.aurix.studio.playback.DjPersonality.RETRO
import com.aurix.studio.playback.DjPersonality.SMOOTH
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToLong

/** What the AI DJ is about to decide. Each of these asks the skill book first ([DjSkillBook.ask]). */
enum class DjTask {
    /** Which song follows which ([DjSequencer]). */
    SET_ORDER,
    /** How much of a song is played ([DjSegmentPlanner]). */
    EXCERPT,
    /** How two songs are mixed on two players ([DjMoves]). */
    HAND_OVER,
    /** How two songs are mixed layer by layer on the live decks ([com.aurix.studio.playback.stem.DjDecks]). */
    LAYERS,
}

/** One song as a DJ sees it. What isn't known is null, and no skill makes it up. */
data class DjDeck(
    val bpm: Double? = null,
    val key: MusicKey? = null,
    /** How intense it feels (dB: its loudness, ten BPM counting as one), as [DjSequencer.energies] has it. */
    val feel: Double? = null,
    /** How much bass it has where the two meet (0 … 1 of its loudest second). */
    val bass: Float? = null,
) {
    companion object {
        fun feel(loudness: Float?, bpm: Double?): Double? =
            loudness?.takeIf { it.isFinite() }?.let { it + ((bpm?.takeIf { b -> b.isFinite() && b > 0 } ?: 110.0) - 110.0) / 10.0 }
    }
}

/** What's in front of the DJ: the song [ending], the one coming ([next]), and the [mood] and [flow] of the set. */
data class DjScene(val mood: DjPersonality, val flow: DjFlow = mood.flow, val ending: DjDeck = DjDeck(), val next: DjDeck = DjDeck()) {
    /** How much more intense the next song feels (below 0: calmer). */
    val lift: Double? get() = if (ending.feel != null && next.feel != null) next.feel - ending.feel else null
    /** How far the next song's speed is moved to meet the other's (0.05: five in a hundred), octave-free. */
    val stretch: Double? get() = DjSequencer.tempoGap(ending.bpm, next.bpm)
    /** How much the keys clash; null when either isn't clear. */
    val clash: Double? get() = MixMoves.clash(ending.key, next.key)
}

/** What one skill says about a scene. Everything left as it is says nothing. */
class DjAdvice(
    /** [DjTask.SET_ORDER]: what this step costs on top (below 0: it's a good one). */
    val cost: Double = 0.0,
    /** Get it over with: half the usual overlap. */
    val hurry: Boolean = false,
    /** Take the time: half as long again, where there's room. */
    val linger: Boolean = false,
    /** Sweep the one out under the other, rather than trading basses. */
    val sweep: Boolean = false,
    /** How loud the DJ's own sounds may be (risers, hits), 0 … 1. */
    val sounds: Float = 1f,
    /** [DjTask.EXCERPT]: how long to play. */
    val playMs: Long? = null,
    /** [DjTask.EXCERPT]: play whole phrases, so the song is left where one ends. */
    val wholePhrases: Boolean = false,
    /** Where lines of both songs can be told, one ends as the other begins. */
    val onPhrase: Boolean = false,
)

/**
 * What a professional DJ knows, taught to the AI DJ one skill at a time: a [lesson] in words, the [tasks] it's for, and
 * the same lesson as a rule ([teach]) that answers a scene with advice, or null when it has nothing to say there. To teach
 * the DJ something new, add a skill here: [DjSkillBook] finds it wherever its tasks are decided.
 */
enum class DjSkill(val lesson: String, val tasks: Set<DjTask>, internal val teach: (DjScene) -> DjAdvice?) {
    // ---- Building a set

    ENERGY_IN_STEPS(
        "Take the floor up and down in steps. A jump from a calm song straight to the hardest one loses people both ways.",
        setOf(DjTask.SET_ORDER),
        { s ->
            val jump = abs(s.lift ?: 0.0)
            if (jump > STEP) DjAdvice(cost = 0.4 * ((jump - STEP) / STEP).coerceAtMost(1.0)) else null
        },
    ),
    TEMPO_ONE_WAY(
        "Let the tempo travel one way. While you build, don't fall back to a slower song; while you wind down, don't speed up again.",
        setOf(DjTask.SET_ORDER),
        { s ->
            val moved = turn(s.ending.bpm, s.next.bpm)
            when {
                moved == null -> null
                s.flow == DjFlow.BUILD && moved < -FELT || s.flow == DjFlow.WIND_DOWN && moved > FELT -> DjAdvice(cost = 0.25)
                else -> null
            }
        },
    ),
    KEY_LIFT(
        "When you build, go up the Camelot wheel: one hour on (8B to 9B) lifts the room, one hour back lets it down.",
        setOf(DjTask.SET_ORDER),
        { s ->
            val a = s.ending.key; val b = s.next.key
            if (s.flow != DjFlow.BUILD || a?.sure != true || b?.sure != true || a.minor != b.minor) null
            else when (Math.floorMod(b.camelotNumber - a.camelotNumber, 12)) { 1 -> DjAdvice(cost = -0.06); 11 -> DjAdvice(cost = 0.06); else -> null }
        },
    ),

    // ---- Choosing what to play of a song

    READ_THE_ROOM(
        "Play as much of a song as the room wants: a party moves on after a minute, a late, quiet room lets a song breathe.",
        setOf(DjTask.EXCERPT),
        { s -> DjAdvice(playMs = when (s.mood) { PARTY -> 60_000L; RETRO -> 68_000L; SMOOTH, DESI -> DjSegmentPlanner.DEFAULT_LENGTH_MS; CHILL -> 95_000L }) },
    ),
    LEAVE_ON_THE_PHRASE(
        "Leave a song where a phrase ends, never in the middle of a line: music counts in sixteens.",
        setOf(DjTask.EXCERPT),
        { DjAdvice(wholePhrases = true) },
    ),

    // ---- Mixing

    MEET_ON_THE_PHRASE(
        "Bring the next song in where a line of it begins, as a line of the old one ends. On the beat but off the phrase still sounds like a mistake.",
        setOf(DjTask.HAND_OVER, DjTask.LAYERS),
        { s -> if (s.ending.bpm != null && s.next.bpm != null) DjAdvice(onPhrase = true) else null },
    ),
    LIFT_QUICKLY(
        "Going up, be quick: a harder song brought in slowly spends its power under the old one.",
        setOf(DjTask.HAND_OVER, DjTask.LAYERS),
        { s -> if ((s.lift ?: 0.0) >= LIFTS) DjAdvice(hurry = true) else null },
    ),
    LAND_SOFTLY(
        "Coming down, be gentle: sweep the big song out and leave the risers and hits alone. They promise a drop that isn't coming.",
        setOf(DjTask.HAND_OVER, DjTask.LAYERS),
        { s -> if ((s.lift ?: 0.0) <= -LIFTS) DjAdvice(sweep = true, sounds = 0.3f) else null },
    ),
    SHORT_WHEN_STRETCHED(
        "The further a song is stretched, the shorter it should be heard that way: past five in a hundred voices begin to sound wrong.",
        setOf(DjTask.HAND_OVER, DjTask.LAYERS),
        { s -> if (s.stretch?.let { it > ln(1.05) && it <= ln(1 + DjMoves.MAX_STRETCH) } == true) DjAdvice(hurry = true) else null },
    ),
    SHORT_WHEN_KEYS_CLASH(
        "Songs whose keys fight are kept together as briefly as the beat allows.",
        setOf(DjTask.HAND_OVER, DjTask.LAYERS),
        { s -> if ((s.clash ?: 0.0) >= 1.0) DjAdvice(hurry = true) else null },
    ),
    NO_BASS_NO_SWAP(
        "Trading basses only works when both songs have one. With a thin song on either side, sweep instead.",
        setOf(DjTask.HAND_OVER),
        { s -> if (s.ending.bass?.let { it < THIN } == true || s.next.bass?.let { it < THIN } == true) DjAdvice(sweep = true) else null },
    ),
    LET_IT_RIDE(
        "When two songs truly fit, in key, tempo and energy, stay in the mix and let the room enjoy it.",
        setOf(DjTask.LAYERS),
        { s ->
            val fits = (s.clash ?: 1.0) <= 0.25 && (s.stretch ?: 1.0) <= ln(1.02) && (s.lift?.let { abs(it) } ?: 9.0) <= 1.5
            if (fits && (s.mood == SMOOTH || s.mood == CHILL || s.mood == DESI)) DjAdvice(linger = true) else null
        },
    ),
}

/** A change of energy up to this (as [DjDeck.feel]) is a step; twice as much is as bad as a jump gets. */
private const val STEP = 5.0
/** Tempos closer than this feel the same (4 %). */
private val FELT = ln(1.04)
/** A song this much more (or less) intense is a lift (or a landing): about three dB, or 30 BPM. */
private const val LIFTS = 3.0
/** Less bass than this and there's none to trade. */
private const val THIN = 0.08f

/** How far the tempo goes from [a] to [b] (ln; below 0: slower), octave-free. */
private fun turn(a: Double?, b: Double?): Double? {
    if (DjSequencer.tempoGap(a, b) == null) return null
    return listOf(b!!, b * 2, b / 2).map { ln(it / a!!) }.minBy { abs(it) }
}

/** What the skills that had something to say come to together, and which they were ([skills]: also for the diagnostics). */
class DjCall(
    val skills: List<DjSkill> = emptyList(), val cost: Double = 0.0, val hurry: Boolean = false, val linger: Boolean = false,
    val sweep: Boolean = false, val sounds: Float = 1f, val playMs: Long? = null, val wholePhrases: Boolean = false, val onPhrase: Boolean = false,
) {
    /** How many beats the mix takes, [usual] ones where nothing else is said: in whole bars, and never past [mostMs] at [beatMs] a beat. */
    fun beats(usual: Int, beatMs: Double?, mostMs: Double): Int = when {
        hurry -> (usual / 2).coerceAtLeast(8)
        // Longer only where it fits: past the most, the timeline would halve it instead.
        linger && beatMs != null && usual * 3 / 2 * beatMs <= mostMs -> usual * 3 / 2
        else -> usual
    }

    /** How much of a song is played: [playMs], in whole phrases of [tempo] when its beat is clear. */
    fun excerptMs(tempo: Tempo?): Long {
        val want = playMs ?: DjSegmentPlanner.DEFAULT_LENGTH_MS
        val phrase = tempo?.takeIf { wholePhrases && it.steady }?.let { it.periodMs * MixMoves.PHRASE_BEATS }?.takeIf { it.isFinite() && it > 0 } ?: return want
        return (Math.round(want / phrase).coerceAtLeast(1) * phrase).roundToLong().coerceIn(DjSegmentPlanner.MIN_LENGTH_MS, DjSegmentPlanner.MAX_LENGTH_MS)
    }

    /** "land softly, short when keys clash": for the diagnostics line. */
    override fun toString(): String = if (skills.isEmpty()) "the usual way" else skills.joinToString { it.name.lowercase().replace('_', ' ') }

    companion object { val USUAL = DjCall() }
}

/**
 * The AI DJ's memory of what it has been taught. Every decision asks it afresh ([ask]): it looks up the skills for that
 * task, puts the scene to each, and answers with one [DjCall]. On the phone, plain arithmetic, nothing kept between calls.
 */
object DjSkillBook {
    private val byTask: Map<DjTask, List<DjSkill>> = DjTask.entries.associateWith { t -> DjSkill.entries.filter { t in it.tasks } }

    fun skillsFor(task: DjTask): List<DjSkill> = byTask.getValue(task)

    fun ask(task: DjTask, scene: DjScene): DjCall {
        var used: ArrayList<DjSkill>? = null
        var cost = 0.0; var hurry = false; var linger = false; var sweep = false; var sounds = 1f; var play: Long? = null; var phrases = false; var line = false
        for (skill in skillsFor(task)) {
            val a = skill.teach(scene) ?: continue
            (used ?: ArrayList<DjSkill>().also { used = it }) += skill
            cost += a.cost
            hurry = hurry || a.hurry; linger = linger || a.linger; sweep = sweep || a.sweep; phrases = phrases || a.wholePhrases; line = line || a.onPhrase
            // The most careful of them is listened to.
            sounds = minOf(sounds, a.sounds)
            play = a.playMs ?: play
        }
        // A reason to be brief counts for more than one to stay.
        return used?.let { DjCall(it, cost, hurry, linger && !hurry, sweep, sounds, play, phrases, line) } ?: DjCall.USUAL
    }
}
