package com.aurix.studio.playback.djintelligence

import kotlin.math.abs
import kotlin.math.ln

data class DjSkillDeck(
    val trackId: String,
    val bpm: Double? = null,
    val beatPhase: Double? = null,
    val beatConfidence: Double = 0.0,
    val camelotKey: String? = null,
    val keyConfidence: Double = 0.0,
    val energy: Double? = null,
    val loudnessDb: Double? = null,
    val vocalActivity: Double? = null,
    val bassActivity: Double? = null,
    val phraseBeats: Int? = null,
    val vocalStem: Boolean = false,
    val drumStem: Boolean = false,
    val bassStem: Boolean = false,
    val instrumentalStem: Boolean = false
)

data class DjSkillContext(
    val outgoing: DjSkillDeck,
    val incoming: DjSkillDeck,
    val personality: String = "SMOOTH",
    val maxTempoChangePercent: Double = 8.0,
    val requestedTransitionMs: Long? = null,
    val phraseBars: Int = 4,
    val headroomDb: Double = 6.0,
    val cpuHeadroomPercent: Double = 50.0,
    val stemModelReady: Boolean = false
)

enum class DjSkillState { EXECUTED, NEEDS_ANALYSIS, ENGINE_ADAPTER_REQUIRED, REJECTED }

sealed interface DjSkillCommand {
    data class TempoMatch(val targetBpm: Double, val rateChangePercent: Double) : DjSkillCommand
    data class PhaseAlign(val phaseDelta: Double) : DjSkillCommand
    data class HarmonicFit(val score: Double, val compatible: Boolean, val reason: String) : DjSkillCommand
    data class EnergyFlow(val delta: Double, val direction: String) : DjSkillCommand
    data class Transition(val style: String, val durationMs: Long, val curve: String, val phraseAligned: Boolean, val instructions: List<String>) : DjSkillCommand
    data class Eq(val band: String, val outgoingDb: Double, val incomingDb: Double, val reason: String) : DjSkillCommand
    data class StemMix(val available: Set<String>, val fallbackToFullMix: Boolean, val reason: String) : DjSkillCommand
    data class Safety(val allowed: Boolean, val reason: String) : DjSkillCommand
    data class CandidateScore(val score: Double, val explanation: String) : DjSkillCommand
    data class Guidance(val instruction: String) : DjSkillCommand
}

data class DjSkillResult(val id: CapabilityId, val state: DjSkillState, val commands: List<DjSkillCommand> = emptyList(), val explanation: String)

/**
 * Native on-device decision runtime for AURIX's 83 DJ skills.
 * It prepares bounded commands for existing audio engines; it never writes to the audio
 * render callback and never claims to execute a missing analyzer/model/device adapter.
 */
class DjSkillRuntime {
    val skills: List<DjRuntimeSkill> = DjCapabilityRegistry.all.map { spec ->
        DjRuntimeSkill(
            spec,
            "Use measured signals only. " + spec.purpose + " Respect confidence, phrase boundaries, headroom, CPU budgets and user personality. Never invent missing analysis.",
            inputsFor(spec.id),
            executionFor(spec.id)
        )
    }
    private val byId = skills.associateBy { it.spec.id }

    fun get(id: CapabilityId): DjRuntimeSkill = requireNotNull(byId[id]) { "No runtime skill registered for " + id }

    fun execute(id: CapabilityId, c: DjSkillContext): DjSkillResult {
        if (!valid(c)) return result(id, DjSkillState.REJECTED, "Invalid confidence, phase or resource values.")
        return when (id) {
            CapabilityId.MI_01, CapabilityId.BS_01, CapabilityId.BS_04 -> tempo(id, c)
            CapabilityId.MI_02, CapabilityId.HM_01, CapabilityId.HM_02, CapabilityId.HM_04, CapabilityId.HM_05 -> harmony(id, c)
            CapabilityId.MI_03, CapabilityId.SP_01 -> energy(id, c)
            CapabilityId.MI_04, CapabilityId.AQ_01 -> loudness(id, c)
            CapabilityId.BS_02, CapabilityId.BS_03, CapabilityId.BS_06, CapabilityId.BS_07 -> phase(id, c)
            CapabilityId.PT_02, CapabilityId.PT_03, CapabilityId.PT_04 -> phrase(id, c)
            CapabilityId.EQ_01, CapabilityId.EQ_02, CapabilityId.EQ_03, CapabilityId.EQ_04, CapabilityId.EQ_05 -> eq(id, c)
            CapabilityId.TR_01, CapabilityId.TR_02, CapabilityId.TR_03, CapabilityId.TR_04, CapabilityId.TR_05, CapabilityId.TR_06, CapabilityId.TR_08 -> transition(id, c)
            CapabilityId.ST_05, CapabilityId.ST_06, CapabilityId.ST_07, CapabilityId.ST_08, CapabilityId.CR_05 -> stems(id, c)
            CapabilityId.FX_05, CapabilityId.AQ_02, CapabilityId.AQ_03, CapabilityId.OR_02 -> safety(id, c)
            CapabilityId.SP_02, CapabilityId.SP_03, CapabilityId.SP_04, CapabilityId.SP_05, CapabilityId.IA_04 -> candidate(id, c)
            CapabilityId.QA_05, CapabilityId.OR_01, CapabilityId.OR_03 -> explain(id, c)
            else -> result(id, DjSkillState.ENGINE_ADAPTER_REQUIRED,
                get(id).spec.name + " is packaged and registered. Its dedicated analyzer, model, device or playback adapter is required before live execution.")
        }
    }

    fun planTransition(c: DjSkillContext): List<DjSkillResult> = listOf(
        CapabilityId.MI_01, CapabilityId.MI_02, CapabilityId.MI_03,
        CapabilityId.BS_01, CapabilityId.BS_02, CapabilityId.BS_06,
        CapabilityId.HM_02, CapabilityId.PT_03, CapabilityId.EQ_01,
        CapabilityId.TR_01, CapabilityId.TR_02, CapabilityId.TR_03,
        CapabilityId.TR_04, CapabilityId.AQ_02
    ).map { execute(it, c) }

    private fun tempo(id: CapabilityId, c: DjSkillContext): DjSkillResult {
        val a = c.outgoing.bpm ?: return missing(id, "Outgoing BPM unavailable.")
        val b = c.incoming.bpm ?: return missing(id, "Incoming BPM unavailable.")
        if (!a.isFinite() || !b.isFinite() || a <= 0.0 || b <= 0.0) return missing(id, "Invalid BPM.")
        val target = listOf(b, b * 2.0, b / 2.0).filter { it in 40.0..240.0 }.minByOrNull { abs(ln(it / a)) }
            ?: return missing(id, "No valid half/double-time BPM candidate.")
        val change = (a / target - 1.0) * 100.0
        if (abs(change) > c.maxTempoChangePercent.coerceIn(1.0, 16.0)) return result(id, DjSkillState.REJECTED, "Tempo change exceeds configured safe pitch range.")
        return success(id, DjSkillCommand.TempoMatch(a, change), "Tempo target prepared for BeatSynchronizer.")
    }

    private fun harmony(id: CapabilityId, c: DjSkillContext): DjSkillResult {
        val a = c.outgoing.camelotKey ?: return missing(id, "Outgoing key unavailable.")
        val b = c.incoming.camelotKey ?: return missing(id, "Incoming key unavailable.")
        if (minOf(c.outgoing.keyConfidence, c.incoming.keyConfidence) < 0.55) return missing(id, "Key confidence insufficient.")
        val score = camelotScore(a, b)
        val fit = score >= 0.65
        return success(id, DjSkillCommand.HarmonicFit(score, fit, if (fit) "Compatible Camelot relationship." else "Potential key clash; avoid simultaneous melodic overlap."),
            if (fit) "Harmonic fit accepted." else "Harmonic clash flagged.")
    }

    private fun energy(id: CapabilityId, c: DjSkillContext): DjSkillResult {
        val a = c.outgoing.energy ?: return missing(id, "Outgoing energy unavailable.")
        val b = c.incoming.energy ?: return missing(id, "Incoming energy unavailable.")
        if (a !in 0.0..1.0 || b !in 0.0..1.0) return missing(id, "Energy must be normalized to 0..1.")
        val delta = b - a
        val direction = when { delta > 0.25 -> "BUILD"; delta < -0.25 -> "RELEASE"; else -> "BLEND" }
        return success(id, DjSkillCommand.EnergyFlow(delta, direction), "Energy progression classified as " + direction + ".")
    }

    private fun loudness(id: CapabilityId, c: DjSkillContext): DjSkillResult {
        val a = c.outgoing.loudnessDb ?: return missing(id, "Outgoing loudness unavailable.")
        val b = c.incoming.loudnessDb ?: return missing(id, "Incoming loudness unavailable.")
        if (!a.isFinite() || !b.isFinite()) return missing(id, "Invalid loudness measurement.")
        return success(id, DjSkillCommand.Eq("GAIN", 0.0, (a - b).coerceIn(-6.0, 6.0), "Measured loudness compensation; correction capped at 6 dB."),
            "Gain compensation recommendation prepared.")
    }

    private fun phase(id: CapabilityId, c: DjSkillContext): DjSkillResult {
        if (minOf(c.outgoing.beatConfidence, c.incoming.beatConfidence) < 0.65) return missing(id, "Beat confidence too low; release sync steering.")
        val a = c.outgoing.beatPhase ?: return missing(id, "Outgoing phase unavailable.")
        val b = c.incoming.beatPhase ?: return missing(id, "Incoming phase unavailable.")
        var delta = (a - b) % 1.0
        if (delta > 0.5) delta -= 1.0
        if (delta < -0.5) delta += 1.0
        return success(id, DjSkillCommand.PhaseAlign(delta), "Measured phase correction prepared for BeatSynchronizer.")
    }

    private fun phrase(id: CapabilityId, c: DjSkillContext): DjSkillResult {
        if (minOf(c.outgoing.beatConfidence, c.incoming.beatConfidence) < 0.65) return missing(id, "Reliable beat grids required.")
        val beats = c.outgoing.phraseBeats ?: c.incoming.phraseBeats ?: 16
        if (beats !in 4..128) return missing(id, "Phrase length outside supported bounds.")
        return success(id, DjSkillCommand.Guidance("Schedule on a shared " + beats + "-beat phrase boundary; quantize only against a confident grid."),
            "Phrase timing instruction prepared.")
    }

    private fun eq(id: CapabilityId, c: DjSkillContext): DjSkillResult {
        val va = c.outgoing.vocalActivity ?: return missing(id, "Outgoing vocal analysis unavailable.")
        val vb = c.incoming.vocalActivity ?: return missing(id, "Incoming vocal analysis unavailable.")
        val ba = c.outgoing.bassActivity ?: return missing(id, "Outgoing bass analysis unavailable.")
        val bb = c.incoming.bassActivity ?: return missing(id, "Incoming bass analysis unavailable.")
        val moves = buildList {
            if (id == CapabilityId.EQ_01 && ba > 0.35 && bb > 0.35) add(DjSkillCommand.Eq("LOW", -6.0, 0.0, "Phrase-aligned bass handover prevents competing kick/bass energy."))
            if (id == CapabilityId.EQ_02 && va > 0.45 && vb > 0.45) add(DjSkillCommand.Eq("MID", -3.0, -3.0, "Both decks have active vocals; reduce masking or choose non-vocal sections."))
            if (id == CapabilityId.EQ_03) add(DjSkillCommand.Eq("HIGH", -1.5, -1.5, "Prevent cumulative high-frequency buildup."))
            if (id == CapabilityId.EQ_04 || id == CapabilityId.EQ_05) add(DjSkillCommand.Guidance("Use deck-specific EQ automation and clamp changes to engine safety limits."))
        }
        return DjSkillResult(id, DjSkillState.EXECUTED, moves, if (moves.isEmpty()) "No corrective EQ move indicated." else "Bounded EQ recommendations prepared.")
    }

    private fun transition(id: CapabilityId, c: DjSkillContext): DjSkillResult {
        val ea = c.outgoing.energy ?: return missing(id, "Outgoing energy unavailable.")
        val eb = c.incoming.energy ?: return missing(id, "Incoming energy unavailable.")
        val bpm = c.outgoing.bpm?.takeIf { it.isFinite() && it > 0.0 } ?: return missing(id, "Valid outgoing BPM required.")
        val vocalsOverlap = (c.outgoing.vocalActivity ?: 0.0) > 0.55 && (c.incoming.vocalActivity ?: 0.0) > 0.55
        val delta = abs(eb - ea)
        val style = when { vocalsOverlap -> "PHRASE_SWAP"; delta > 0.35 -> "ENERGY_CUT"; else -> "HARMONIC_BLEND" }
        val defaultDuration = (60_000.0 * c.phraseBars.coerceIn(1, 16) * 4.0 / bpm).toLong()
        val duration = (c.requestedTransitionMs ?: defaultDuration).coerceIn(4_000L, 90_000L)
        val curve = if (style == "ENERGY_CUT") "FAST_EQUAL_POWER" else "EQUAL_POWER"
        val notes = buildList {
            if (vocalsOverlap) add("Avoid overlapping lead vocals; exchange at phrase boundary.")
            if (delta > 0.35) add("Use a shorter handover to control the energy jump.")
            if (c.headroomDb < 3.0) add("Reduce summed gain before adding effects.")
            add("Existing AURIX MixEngine executes the approved plan.")
        }
        return success(id, DjSkillCommand.Transition(style, duration, curve, true, notes), "Transition plan prepared; this layer does not directly change audio.")
    }

    private fun stems(id: CapabilityId, c: DjSkillContext): DjSkillResult {
        if (!c.stemModelReady) return missing(id, "Stem model unavailable; use full-mix fallback.")
        val available = buildSet {
            if (c.outgoing.vocalStem) add("OUTGOING_VOCAL")
            if (c.incoming.vocalStem) add("INCOMING_VOCAL")
            if (c.outgoing.drumStem) add("OUTGOING_DRUMS")
            if (c.incoming.drumStem) add("INCOMING_DRUMS")
            if (c.outgoing.bassStem) add("OUTGOING_BASS")
            if (c.incoming.bassStem) add("INCOMING_BASS")
            if (c.outgoing.instrumentalStem) add("OUTGOING_INSTRUMENTAL")
            if (c.incoming.instrumentalStem) add("INCOMING_INSTRUMENTAL")
        }
        if (available.isEmpty()) return missing(id, "No verified aligned stem buffers available.")
        return success(id, DjSkillCommand.StemMix(available, true, "Use verified timeline-aligned buffers; preserve full-mix fallback."),
            "Stem routing proposal prepared.")
    }

    private fun safety(id: CapabilityId, c: DjSkillContext): DjSkillResult {
        val allowed = c.headroomDb >= 1.0 && c.cpuHeadroomPercent >= 10.0
        return success(id, DjSkillCommand.Safety(allowed,
            if (allowed) "Headroom and CPU satisfy minimum guardrails." else "Block added processing; reduce gain or use simpler transition."),
            if (allowed) "Safety guard passed." else "Safety guard blocked added processing.")
    }

    private fun candidate(id: CapabilityId, c: DjSkillContext): DjSkillResult {
        val key = if (c.outgoing.camelotKey != null && c.incoming.camelotKey != null) camelotScore(c.outgoing.camelotKey, c.incoming.camelotKey) else 0.5
        val tempo = if (c.outgoing.bpm != null && c.incoming.bpm != null && c.outgoing.bpm > 0 && c.incoming.bpm > 0) {
            val ratio = minOf(c.outgoing.bpm / c.incoming.bpm, c.incoming.bpm / c.outgoing.bpm)
            (1.0 - abs(1.0 - ratio)).coerceIn(0.0, 1.0)
        } else 0.5
        val energy = if (c.outgoing.energy != null && c.incoming.energy != null) 1.0 - abs(c.outgoing.energy - c.incoming.energy) else 0.5
        val score = (key * 0.35 + tempo * 0.35 + energy * 0.30).coerceIn(0.0, 1.0)
        return success(id, DjSkillCommand.CandidateScore(score, "Harmonic 35%, tempo 35%, energy 30%; unknown signals receive neutral weight."),
            "Candidate scoring completed.")
    }

    private fun explain(id: CapabilityId, c: DjSkillContext) =
        success(id, DjSkillCommand.Guidance("Measured BPM/key/energy and confidence only. Stem model ready: " + c.stemModelReady + ". Personality: " + c.personality + ". Preserve engine fallback."),
            "Decision explanation prepared.")

    private fun camelotScore(a: String, b: String): Double {
        val rx = Regex("^(1[0-2]|[1-9])([AB])$", RegexOption.IGNORE_CASE)
        val x = rx.matchEntire(a.trim()) ?: return 0.5
        val y = rx.matchEntire(b.trim()) ?: return 0.5
        val nx = x.groupValues[1].toInt()
        val ny = y.groupValues[1].toInt()
        val distance = minOf((nx - ny + 12) % 12, (ny - nx + 12) % 12)
        val sameMode = x.groupValues[2].equals(y.groupValues[2], true)
        return when { sameMode && distance == 0 -> 1.0; sameMode && distance == 1 -> 0.9; !sameMode && distance == 0 -> 0.82; else -> 0.15 }
    }

    private fun valid(c: DjSkillContext): Boolean =
        c.maxTempoChangePercent.isFinite() && c.headroomDb.isFinite() && c.cpuHeadroomPercent.isFinite() &&
            c.phraseBars in 1..16 &&
            listOf(c.outgoing.beatConfidence, c.incoming.beatConfidence, c.outgoing.keyConfidence, c.incoming.keyConfidence)
                .all { it.isFinite() && it in 0.0..1.0 } &&
            listOfNotNull(c.outgoing.beatPhase, c.incoming.beatPhase).all { it.isFinite() && it in 0.0..1.0 }

    private fun inputsFor(id: CapabilityId): Set<String> = when (id.family) {
        CapabilityFamily.MUSIC_INTELLIGENCE -> setOf("track-analysis", "confidence")
        CapabilityFamily.MUSICAL_STRUCTURE, CapabilityFamily.BEAT_SYNC, CapabilityFamily.PHRASE_TIMING -> setOf("beat-grid", "phrase-map", "confidence")
        CapabilityFamily.HARMONIC_MIXING -> setOf("musical-key", "key-confidence")
        CapabilityFamily.EQ_MIXING, CapabilityFamily.AUDIO_QUALITY -> setOf("frequency-analysis", "headroom")
        CapabilityFamily.TRANSITION_DESIGN, CapabilityFamily.EFFECTS -> setOf("deck-state", "beat-grid", "headroom")
        CapabilityFamily.STEM_INTELLIGENCE -> setOf("stem-buffers", "provenance", "alignment")
        CapabilityFamily.CREATIVE_PERFORMANCE -> setOf("cue-loop-state", "beat-grid")
        CapabilityFamily.SET_PLANNING, CapabilityFamily.ADAPTATION -> setOf("history", "preferences", "track-analysis")
        CapabilityFamily.LIVE_PERFORMANCE -> setOf("deck-state", "audio-route")
        CapabilityFamily.VIDEO_DJ -> setOf("video-timeline", "beat-grid")
        CapabilityFamily.QUALITY_ASSURANCE -> setOf("telemetry", "invariants")
        CapabilityFamily.PLATFORM_ORCHESTRATION -> setOf("resource-budget", "capability-state")
    }

    private fun executionFor(id: CapabilityId): String = when (id) {
        CapabilityId.MI_01, CapabilityId.MI_02, CapabilityId.MI_03, CapabilityId.MI_04,
        CapabilityId.BS_01, CapabilityId.BS_02, CapabilityId.BS_03, CapabilityId.BS_04,
        CapabilityId.BS_06, CapabilityId.BS_07, CapabilityId.HM_01, CapabilityId.HM_02,
        CapabilityId.HM_04, CapabilityId.HM_05, CapabilityId.PT_02, CapabilityId.PT_03,
        CapabilityId.PT_04, CapabilityId.EQ_01, CapabilityId.EQ_02, CapabilityId.EQ_03,
        CapabilityId.EQ_04, CapabilityId.EQ_05, CapabilityId.TR_01, CapabilityId.TR_02,
        CapabilityId.TR_03, CapabilityId.TR_04, CapabilityId.TR_05, CapabilityId.TR_06,
        CapabilityId.TR_08, CapabilityId.ST_05, CapabilityId.ST_06, CapabilityId.ST_07,
        CapabilityId.ST_08, CapabilityId.CR_05, CapabilityId.FX_05, CapabilityId.AQ_01,
        CapabilityId.AQ_02, CapabilityId.AQ_03, CapabilityId.SP_01, CapabilityId.SP_02,
        CapabilityId.SP_03, CapabilityId.SP_04, CapabilityId.SP_05, CapabilityId.IA_04,
        CapabilityId.QA_05, CapabilityId.OR_01, CapabilityId.OR_02, CapabilityId.OR_03 -> "NATIVE_DECISION_HANDLER"
        else -> "ENGINE_OR_ANALYSIS_ADAPTER_REQUIRED"
    }

    private fun result(id: CapabilityId, state: DjSkillState, text: String) = DjSkillResult(id, state, explanation = text)
    private fun missing(id: CapabilityId, text: String) = result(id, DjSkillState.NEEDS_ANALYSIS, text)
    private fun success(id: CapabilityId, command: DjSkillCommand, text: String) = DjSkillResult(id, DjSkillState.EXECUTED, listOf(command), text)
}

data class DjRuntimeSkill(val spec: CapabilitySpec, val instruction: String, val inputs: Set<String>, val execution: String)
