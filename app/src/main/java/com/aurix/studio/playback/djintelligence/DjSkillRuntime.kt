package com.aurix.studio.playback.djintelligence

import com.aurix.studio.playback.MusicKey
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

enum class SkillExecutionStatus { READY, PARTIAL, NEEDS_ANALYSIS, UNSUPPORTED }

data class DjTrackSnapshot(
    val id: String,
    val bpm: Double? = null, val bpmConfidence: Double = 0.0,
    val camelotKey: String? = null, val keyConfidence: Double = 0.0,
    val energy: Double? = null, val loudnessLufs: Double? = null,
    val durationMs: Long? = null, val introMs: Long? = null, val outroMs: Long? = null,
    val phraseLengthBeats: Int = 16, val beatPhaseMs: Double? = null,
    val stemsAvailable: Set<String> = emptySet(),
    val vocalActivity: Double? = null, val drumActivity: Double? = null, val bassActivity: Double? = null,
    val spectralLow: Double? = null, val spectralMid: Double? = null, val spectralHigh: Double? = null,
    val peakDbfs: Double? = null, val waveformAvailable: Boolean = false, val videoAvailable: Boolean = false
)

data class DjSkillContext(
    val outgoing: DjTrackSnapshot? = null, val incoming: DjTrackSnapshot? = null,
    val candidates: List<DjTrackSnapshot> = emptyList(), val elapsedMs: Long = 0,
    val transitionDurationMs: Long? = null, val userTempoLimitPercent: Double = 6.0,
    val userEnergyTarget: Double? = null, val currentEnergy: Double? = null,
    val recentSkips: Int = 0, val recentReplays: Int = 0,
    val recentTransitionsAccepted: Int = 0, val recentTransitionsRejected: Int = 0,
    // Unknown telemetry is not a free budget: callers must provide measured CPU/headroom before automation is approved.
    val availableCpuBudget: Double = 0.0, val audioHeadroomDb: Double = 0.0,
    val deviceHasCueOutput: Boolean = false, val videoRenderAvailable: Boolean = false,
    val modelCapabilities: Set<String> = emptySet(), val explicitUserControl: Boolean = false
)

data class DjSkillResult(
    val id: CapabilityId, val status: SkillExecutionStatus, val confidence: Double,
    val summary: String, val parameters: Map<String, Double> = emptyMap(),
    val labels: Map<String, String> = emptyMap(), val evidence: List<String> = emptyList()
)

/** Native deterministic DJ decision runtime. No network, model inference or DSP runs in this layer. */
class DjSkillRuntime {
    private val registered = CapabilityId.entries.toSet()
    fun availableSkills(): Set<CapabilityId> = registered

    fun evaluate(id: CapabilityId, c: DjSkillContext): DjSkillResult {
        if (id !in registered || !c.valid()) return result(id, SkillExecutionStatus.UNSUPPORTED, 0.0, "Invalid context; no action produced")
        val a = c.outgoing; val b = c.incoming
        fun ready(s: String, confidence: Double = 0.85, p: Map<String, Double> = emptyMap(), l: Map<String, String> = emptyMap()) =
            result(id, SkillExecutionStatus.READY, confidence, s, p, l)
        fun partial(s: String, p: Map<String, Double> = emptyMap()) = result(id, SkillExecutionStatus.PARTIAL, 0.45, s, p)
        fun missing(s: String) = result(id, SkillExecutionStatus.NEEDS_ANALYSIS, 0.0, "Needs $s; no value inferred")
        fun pair() = if (a != null && b != null) a to b else null
        fun bpmGap(x: Double?, y: Double?): Double? {
            if (x == null || y == null || !x.isFinite() || !y.isFinite() || x <= 0 || y <= 0) return null
            return listOf(y, y * 2, y / 2).filter { it in 30.0..300.0 }.minOfOrNull { abs(ln(it / x)) }
        }
        fun keyScore(x: String?, y: String?): Double? {
            val rx = Regex("^(1[0-2]|[1-9])([AB])$", RegexOption.IGNORE_CASE)
            val mx = x?.let(rx::matchEntire) ?: return null
            val my = y?.let(rx::matchEntire) ?: return null
            val nx = mx.groupValues[1].toInt(); val ny = my.groupValues[1].toInt()
            val d = min(abs(nx - ny), 12 - abs(nx - ny))
            return when {
                d == 0 && mx.groupValues[2].equals(my.groupValues[2], true) -> 1.0
                d == 1 && mx.groupValues[2].equals(my.groupValues[2], true) -> 0.85
                d == 0 -> 0.72
                else -> 0.2
            }
        }
        fun score(t: DjTrackSnapshot): Double {
            val current = a ?: return 0.0
            val tempo = bpmGap(current.bpm, t.bpm)?.let { 1.0 - (it / ln(1.25)).coerceIn(0.0, 1.0) } ?: 0.5
            val key = keyScore(current.camelotKey, t.camelotKey) ?: 0.5
            val energy = if (current.energy != null && t.energy != null) 1.0 - abs(current.energy - t.energy) else 0.5
            return (tempo * 0.45 + key * 0.35 + energy * 0.20).coerceIn(0.0, 1.0)
        }
        return when (id) {
            CapabilityId.MI_01 -> a?.bpm?.let { ready("Measured track tempo", a.bpmConfidence, mapOf("bpm" to it)) } ?: missing("BPM")
            CapabilityId.MI_02 -> a?.camelotKey?.let { ready("Measured musical key", a.keyConfidence, l = mapOf("camelot" to it)) } ?: missing("musical key")
            CapabilityId.MI_03 -> a?.energy?.let { ready("Track energy available", 0.8, mapOf("energy" to it)) } ?: missing("energy analysis")
            CapabilityId.MI_04 -> a?.loudnessLufs?.let { ready("Integrated loudness available", 0.8, mapOf("lufs" to it)) } ?: missing("loudness analysis")
            CapabilityId.MI_05 -> missing("trusted genre/style classifier or verified genre metadata")
            CapabilityId.MI_06 -> if (a != null && c.candidates.isNotEmpty()) partial("Preliminary candidate ranking by tempo, key and energy; full descriptor similarity is not implemented", c.candidates.mapIndexed { i,t -> "candidate_$i" to score(t) }.toMap()) else missing("candidate tracks")
            CapabilityId.MI_07 -> a?.let { partial("BPM/key confidence surfaced; per-field provenance is not yet available", mapOf("bpmConfidence" to it.bpmConfidence,"keyConfidence" to it.keyConfidence)) } ?: missing("track analysis")
            CapabilityId.MI_08 -> partial("Re-analysis is delegated to MixTempo scanner; this evaluator performs no I/O")

            CapabilityId.MS_01 -> a?.bpm?.let { ready("Beat period derived from measured BPM",a.bpmConfidence,mapOf("beatPeriodMs" to 60_000.0/it)) } ?: missing("beat grid")
            CapabilityId.MS_02 -> a?.beatPhaseMs?.let { ready("Downbeat phase supplied by analysis",a.bpmConfidence,mapOf("phaseMs" to it)) } ?: missing("downbeat phase")
            CapabilityId.MS_03 -> a?.let { ready("Meter/phrase length supplied by analysis",0.7,mapOf("phraseBeats" to it.phraseLengthBeats.toDouble())) } ?: missing("meter analysis")
            CapabilityId.MS_04 -> a?.introMs?.let { ready("Intro boundary available",0.8,mapOf("introMs" to it.toDouble())) } ?: missing("intro boundary")
            CapabilityId.MS_05 -> a?.outroMs?.let { ready("Outro boundary available",0.8,mapOf("outroMs" to it.toDouble())) } ?: missing("outro boundary")
            CapabilityId.MS_06 -> a?.energy?.let { ready("Measured energy cue available",0.6,mapOf("energy" to it)) } ?: missing("section energy curve")
            CapabilityId.MS_07 -> partial("Breakdown detection needs a time-series section classifier")
            CapabilityId.MS_08 -> partial("Section segmentation needs a complete track structure timeline")

            CapabilityId.BS_01 -> pair()?.let { (x,y) -> bpmGap(x.bpm,y.bpm)?.let { ready("Octave-aware tempo relationship calculated", min(x.bpmConfidence,y.bpmConfidence), mapOf("logTempoGap" to it, "withinLimit" to if (it <= ln(1+c.userTempoLimitPercent/100)) 1.0 else 0.0)) } ?: missing("valid deck tempos") } ?: missing("both decks")
            CapabilityId.BS_02 -> pair()?.let { (x,y) -> if (x.beatPhaseMs != null && y.beatPhaseMs != null) ready("Beat phase offset calculated",min(x.bpmConfidence,y.bpmConfidence),mapOf("phaseOffsetMs" to (x.beatPhaseMs-y.beatPhaseMs))) else missing("both beat phases") } ?: missing("both decks")
            CapabilityId.BS_03 -> partial("Drift correction is executed by BeatSynchronizer",mapOf("safeToSync" to if (min(a?.bpmConfidence ?: 0.0,b?.bpmConfidence ?: 0.0) >= 0.65) 1.0 else 0.0))
            CapabilityId.BS_04 -> pair()?.let { (x,y) -> if (x.bpm != null && y.bpm != null) ready("Half/double-time relation resolved",0.9,mapOf("ratio" to (x.bpm/y.bpm),"matchedGap" to (bpmGap(x.bpm,y.bpm) ?: 0.0))) else missing("both BPM readings") } ?: missing("both decks")
            CapabilityId.BS_05 -> partial("Tempo curve tracking is owned by the per-track BeatClock")
            CapabilityId.BS_06 -> ready("Sync confidence gate evaluated",min(a?.bpmConfidence ?: 0.0,b?.bpmConfidence ?: 0.0),mapOf("allowSync" to if (min(a?.bpmConfidence ?: 0.0,b?.bpmConfidence ?: 0.0) >= 0.65) 1.0 else 0.0))
            CapabilityId.BS_07 -> partial("Safe re-anchoring command must be scheduled by BeatSynchronizer outside the audio callback")
            CapabilityId.BS_08 -> if (a?.beatPhaseMs != null && b?.beatPhaseMs != null) ready("Deck phase telemetry",0.9,mapOf("phaseErrorMs" to abs(a.beatPhaseMs-b.beatPhaseMs))) else missing("deck phase telemetry")

            CapabilityId.HM_01, CapabilityId.HM_02, CapabilityId.HM_04, CapabilityId.HM_05 ->
                pair()?.let { (x,y) -> val k=keyScore(x.camelotKey,y.camelotKey) ?: return@let missing("reliable Camelot keys"); if (min(x.keyConfidence,y.keyConfidence)<MusicKey.MIN_CONFIDENCE) missing("reliable key readings") else ready("Harmonic compatibility scored",min(x.keyConfidence,y.keyConfidence),mapOf("compatibility" to k,"allowBlend" to if(k>=0.65) 1.0 else 0.0)) } ?: missing("both deck keys")
            CapabilityId.HM_03 -> partial("Key shifting requires a pitch-preserving engine and quality limits")

            CapabilityId.PT_01, CapabilityId.PT_03 -> a?.bpm?.let { ready("Phrase boundary interval calculated",a.bpmConfidence,mapOf("phraseMs" to 60_000.0/it*a.phraseLengthBeats)) } ?: missing("outgoing beat grid")
            CapabilityId.PT_02 -> pair()?.let { (x,y) -> ready("Phrase lengths compared",0.8,mapOf("outgoingBeats" to x.phraseLengthBeats.toDouble(),"incomingBeats" to y.phraseLengthBeats.toDouble(),"compatible" to if(x.phraseLengthBeats==y.phraseLengthBeats) 1.0 else 0.0)) } ?: missing("both tracks")
            CapabilityId.PT_04 -> b?.bpm?.let { ready("Incoming phrase interval calculated",b.bpmConfidence,mapOf("phraseMs" to 60_000.0/it*b.phraseLengthBeats)) } ?: missing("incoming beat grid")
            CapabilityId.PT_05 -> partial("Phrase recovery requires a fresh BeatClock anchor after seek/interruption")

            CapabilityId.EQ_01 -> pair()?.let { (x,y) -> if(x.bassActivity!=null && y.bassActivity!=null) ready("Bass overlap analysed",0.8,mapOf("swapRecommended" to if(x.bassActivity>0.4 && y.bassActivity>0.4) 1.0 else 0.0)) else missing("bass activity") } ?: missing("both decks")
            CapabilityId.EQ_02 -> pair()?.let { (x,y) -> if(x.spectralMid!=null && y.spectralMid!=null) partial("Preliminary midrange overlap estimate; no live vocal separation is applied",mapOf("maskingRisk" to (x.spectralMid+y.spectralMid).coerceAtMost(1.0))) else missing("midrange spectra") } ?: missing("both decks")
            CapabilityId.EQ_03 -> pair()?.let { (x,y) -> if(x.spectralHigh!=null && y.spectralHigh!=null) partial("Preliminary high-frequency buildup estimate; dynamic EQ is not applied here",mapOf("buildup" to (x.spectralHigh+y.spectralHigh).coerceAtMost(1.0))) else missing("high-frequency spectra") } ?: missing("both decks")
            CapabilityId.EQ_04, CapabilityId.EQ_05 -> partial("Per-deck EQ automation must be compiled by the existing ParametricEq/MixMoves chain")
            CapabilityId.EQ_06 -> pair()?.let { (x,y) -> if(x.spectralLow!=null && y.spectralLow!=null && x.spectralMid!=null && y.spectralMid!=null) partial("Preliminary spectral overlap estimate; corrective EQ planning is not implemented",mapOf("lowOverlap" to (x.spectralLow+y.spectralLow).coerceAtMost(1.0),"midOverlap" to (x.spectralMid+y.spectralMid).coerceAtMost(1.0))) else missing("spectral profiles") } ?: missing("both decks")

            CapabilityId.TR_01 -> pair()?.let { (x,y) ->
                val gap = bpmGap(x.bpm, y.bpm)
                val key = if (min(x.keyConfidence, y.keyConfidence) >= MusicKey.MIN_CONFIDENCE) keyScore(x.camelotKey, y.camelotKey) ?: 0.5 else 0.5
                val syncAllowed = gap != null && gap <= ln(1.06) &&
                    min(x.bpmConfidence, y.bpmConfidence) >= 0.65
                val move = when {
                    syncAllowed && key >= 0.65 -> "BASS_SWAP"
                    syncAllowed -> "FILTER_OUT"
                    x.bpm != null && x.bpmConfidence >= 0.65 -> "ECHO_OUT"
                    else -> "FILTER_OUT"
                }
                ready("Transition move aligned to DjMoves execution choices", 0.75, l = mapOf("move" to move))
            } ?: missing("both deck analyses")
            CapabilityId.TR_02 -> ready("Equal-power crossfade is the neutral default",0.95,l=mapOf("curve" to "EQUAL_POWER"))
            CapabilityId.TR_03 -> { val phrase=a?.bpm?.let { 60_000.0/it*(a.phraseLengthBeats.coerceIn(4,64)) }; val d=c.transitionDurationMs?.toDouble() ?: phrase; if(d==null) missing("BPM or requested duration") else ready("Phrase-aware duration bounded",a?.bpmConfidence ?: 0.6,mapOf("durationMs" to d.coerceIn(2000.0,60000.0))) }
            CapabilityId.TR_04 -> if(a?.bpm!=null && b?.bpm!=null) ready("Two-deck beat timeline",min(a.bpmConfidence,b.bpmConfidence),mapOf("outgoingBeatMs" to 60000.0/a.bpm,"incomingBeatMs" to 60000.0/b.bpm)) else missing("both deck tempos")
            CapabilityId.TR_05, CapabilityId.TR_06, CapabilityId.TR_08 -> partial("Transition DSP/preview plan must be handed to MixEngine and MixPreview")
            CapabilityId.TR_07 -> ready("Stable transition style can be persisted by host settings",0.9)

            CapabilityId.ST_01, CapabilityId.ST_02, CapabilityId.ST_03, CapabilityId.ST_04 ->
                if(a==null) missing("outgoing deck") else { val stem=when(id){CapabilityId.ST_01->"vocal";CapabilityId.ST_02->"drums";CapabilityId.ST_03->"bass";else->"instrumental"}; if(stem in a.stemsAvailable) ready("$stem stem is available",0.95,l=mapOf("stem" to stem)) else missing("$stem stem/model output") }
            CapabilityId.ST_05 -> ready("Stem alignment must use shared source-frame timestamps",0.95,l=mapOf("clock" to "source-frame"))
            CapabilityId.ST_06 -> ready("Per-stem gain range bounded",0.95,mapOf("minGain" to 0.0,"maxGain" to 1.0))
            CapabilityId.ST_07 -> pair()?.let { (x,y) -> partial("Shared stem availability surfaced; stem-aware transition planning is not yet compiled",mapOf("availableStemCount" to (x.stemsAvailable intersect y.stemsAvailable).size.toDouble())) } ?: missing("both deck stem states")
            CapabilityId.ST_08 -> ready("Stem provenance required; missing stems fall back to full mix",1.0,l=mapOf("fallback" to "full-mix"))
            
            CapabilityId.CR_01 -> a?.bpm?.let { ready("Beat-quantised loop interval",a.bpmConfidence,mapOf("beatMs" to 60000.0/it,"barMs" to 240000.0/it)) } ?: missing("BPM")
            CapabilityId.CR_03 -> a?.bpm?.let { partial("Hot-cue timing grid calculated; cue sequencing is not yet connected",mapOf("beatMs" to 60000.0/it,"barMs" to 240000.0/it)) } ?: missing("BPM")
            CapabilityId.CR_02 -> a?.beatPhaseMs?.let { partial("Beat phase available for cue placement; cue storage and triggering are not connected",mapOf("cuePhaseMs" to it)) } ?: missing("beat phase")
            CapabilityId.CR_04 -> ready("Mashup composition delegated to the existing MashupMaker",0.95,l=mapOf("engine" to "MashupMaker"))
            CapabilityId.CR_05 -> if(a!=null && a.stemsAvailable.isNotEmpty()) ready("Live stem controls can target verified stems",0.8,mapOf("stemCount" to a.stemsAvailable.size.toDouble())) else missing("prepared stems")

            CapabilityId.FX_01 -> ready("Filter range bounded and smoothed",0.95,mapOf("minHz" to 20.0,"maxHz" to 18000.0))
            CapabilityId.FX_02, CapabilityId.FX_04 -> a?.bpm?.let { ready("Tempo-synchronised effect interval",a.bpmConfidence,mapOf("beatMs" to 60000.0/it,"barMs" to 240000.0/it)) } ?: missing("BPM")
            CapabilityId.FX_03 -> ready("Reverb wet level bounded",0.95,mapOf("maxWet" to 0.35))
            CapabilityId.FX_05 -> partial("Effect feedback/wet limits are proposed; TransitionFx must enforce them before execution",mapOf("maxFeedback" to 0.75,"maxWet" to 0.5,"cpuBudget" to c.availableCpuBudget))

            CapabilityId.AQ_01 -> pair()?.let { (x,y) -> if(x.loudnessLufs!=null && y.loudnessLufs!=null) ready("Loudness delta measured",0.9,mapOf("deltaLufs" to (x.loudnessLufs-y.loudnessLufs))) else missing("both loudness readings") } ?: missing("both decks")
            CapabilityId.AQ_02 -> pair()?.let { (x,y) -> if(x.peakDbfs!=null && y.peakDbfs!=null) ready("Peak headroom assessed",0.9,mapOf("worstPeakDbfs" to max(x.peakDbfs,y.peakDbfs),"gainReductionNeeded" to if(max(x.peakDbfs,y.peakDbfs)>-1.0) 1.0 else 0.0)) else missing("peak readings") } ?: missing("both decks")
            CapabilityId.AQ_03 -> ready("Output headroom budget surfaced",0.95,mapOf("headroomDb" to c.audioHeadroomDb.coerceAtLeast(0.0)))
            CapabilityId.AQ_04 -> ready("Audio health monitoring owned by AudioDiagnostics",1.0,l=mapOf("monitor" to "AudioDiagnostics"))
            CapabilityId.AQ_05 -> partial("Dropout recovery is owned by PlaybackService/buffer lifecycle")

            CapabilityId.SP_01 -> if(c.candidates.isNotEmpty()) ready("Candidate energy curve measured",0.7,mapOf("meanEnergy" to c.candidates.mapNotNull{it.energy}.average().takeIf{it.isFinite()} .orZero())) else missing("candidate energy")
            CapabilityId.SP_02 -> if(a!=null && c.candidates.isNotEmpty()) ready("Candidate set scored",0.75,c.candidates.mapIndexed{i,t->"candidate_$i" to score(t)}.toMap()) else missing("current track and candidates")
            CapabilityId.SP_03 -> ready("DJ personality weights delegated to DjSequencer",0.95,l=mapOf("engine" to "DjSequencer"))
            CapabilityId.SP_04 -> if(c.candidates.isNotEmpty()) ready("Candidate continuity metadata available",0.7,mapOf("candidateCount" to c.candidates.size.toDouble())) else missing("candidate metadata")
            CapabilityId.SP_05 -> ready("Set diversity state surfaced",0.8,mapOf("candidateCount" to c.candidates.size.toDouble()))

            CapabilityId.LP_01 -> ready("Two-deck transport controlled by PlaybackService",1.0,l=mapOf("authority" to "PlaybackService"))
            CapabilityId.LP_02 -> ready("Live meter authority is LevelMeter/DJ console",1.0,l=mapOf("authority" to "LevelMeter"))
            CapabilityId.LP_03 -> if(b?.waveformAvailable==true) partial("Incoming waveform availability reported; rendering and analysis are not connected") else missing("incoming waveform")
            CapabilityId.LP_04 -> if(c.deviceHasCueOutput) ready("Independent cue output available",0.9) else result(id,SkillExecutionStatus.UNSUPPORTED,0.0,"No verified independent cue output")
            CapabilityId.LP_05 -> a?.bpm?.let{ready("Live controls quantised to beat/bar grid",a.bpmConfidence,mapOf("beatMs" to 60000.0/it,"barMs" to 240000.0/it))} ?: missing("beat grid")

            CapabilityId.IA_01 -> partial("Preference learning requires a persisted local feedback model",mapOf("enabled" to if(c.explicitUserControl) 1.0 else 0.0))
            CapabilityId.IA_02 -> ready("Skip/replay feedback summarised",0.85,mapOf("skips" to c.recentSkips.toDouble(),"replays" to c.recentReplays.toDouble()))
            CapabilityId.IA_03 -> partial("Transition outcome counters are surfaced; a learning/update pipeline is still required",mapOf("accepted" to c.recentTransitionsAccepted.toDouble(),"rejected" to c.recentTransitionsRejected.toDouble()))
            CapabilityId.IA_04 -> partial("Confidence scale is calculated but is not yet applied to every automation control",mapOf("automationScale" to min(a?.bpmConfidence ?: 0.0,b?.bpmConfidence ?: 0.0)))
            CapabilityId.IA_05 -> result(id, SkillExecutionStatus.PARTIAL, 0.45, "Local reset/disable controls must be connected to the persisted personalisation store", labels = mapOf("storage" to "local-only"))

            CapabilityId.VD_01 -> if(a?.bpm!=null && a.videoAvailable) ready("Video cuts can align to measured beat grid",a.bpmConfidence) else missing("video and beat grid")
            CapabilityId.VD_02 -> if(c.videoRenderAvailable) partial("Renderer capability is reported; audio-reactive visual generation is not yet implemented") else result(id,SkillExecutionStatus.UNSUPPORTED,0.0,"Video render path unavailable")
            CapabilityId.VD_03 -> if(a!=null && b!=null && c.videoRenderAvailable) ready("Visual transition can follow audio timeline",0.8) else missing("audio plan and video renderer")
            CapabilityId.VD_04 -> a?.energy?.let{partial("Visual intensity target derived from energy; renderer adaptation is not connected",mapOf("intensity" to it))} ?: missing("energy analysis")
            CapabilityId.VD_05 -> ready("Video output requires frame timing/dimension validation",0.95,l=mapOf("validator" to "Media3 Transformer"))

            CapabilityId.QA_01 -> ready("Registry and runtime handler parity",1.0,mapOf("registered" to registered.size.toDouble()))
            CapabilityId.QA_02 -> ready("Playback regression suite remains authoritative",1.0,l=mapOf("suite" to "playback-tests"))
            CapabilityId.QA_03 -> partial("Realtime budget is surfaced; automated device performance tests are not yet implemented",mapOf("cpuBudget" to c.availableCpuBudget))
            CapabilityId.QA_04 -> ready("Device route capability surfaced",0.9,mapOf("cueOutput" to if(c.deviceHasCueOutput) 1.0 else 0.0))
            CapabilityId.QA_05 -> partial("Decision status and confidence are returned; evidence provenance is not yet populated for every capability")

            CapabilityId.OR_01 -> partial("All canonical skill handlers are registered; dependency-aware orchestration is still being integrated",mapOf("skillCount" to registered.size.toDouble()))
            CapabilityId.OR_02 -> partial("Measured CPU budget is surfaced; active resource governance is not yet enforced",mapOf("cpuBudget" to c.availableCpuBudget))
            CapabilityId.OR_03 -> result(id, SkillExecutionStatus.PARTIAL, 0.45, "Existing playback remains the fallback; per-capability fallback routing is not fully wired", labels = mapOf("fallback" to "existing-playback"))
        }
    }

    fun evaluateFamily(family: CapabilityFamily, context: DjSkillContext) =
        CapabilityId.entries.filter { it.family == family }.map { evaluate(it, context) }

    fun evaluateTransition(context: DjSkillContext) =
        CapabilityId.entries.filter { it.family in TRANSITION_FAMILIES }.map { evaluate(it, context) }

    private fun result(id: CapabilityId, status: SkillExecutionStatus, confidence: Double, summary: String,
                       parameters: Map<String,Double> = emptyMap(), labels: Map<String,String> = emptyMap()) =
        DjSkillResult(id,status,confidence.coerceIn(0.0,1.0),summary,parameters,labels)

    private fun DjSkillContext.valid(): Boolean {
        if(!userTempoLimitPercent.isFinite() || userTempoLimitPercent !in 0.0..16.0 ||
           !availableCpuBudget.isFinite() || availableCpuBudget !in 0.0..1.0 ||
           !audioHeadroomDb.isFinite() || elapsedMs < 0) return false
        if(userEnergyTarget?.let{!it.isFinite() || it !in 0.0..1.0}==true || currentEnergy?.let{!it.isFinite() || it !in 0.0..1.0}==true) return false
        if(listOf(recentSkips,recentReplays,recentTransitionsAccepted,recentTransitionsRejected).any{it<0}) return false
        return (listOfNotNull(outgoing, incoming) + candidates).all { t ->
            listOf(t.bpmConfidence,t.keyConfidence).all{it.isFinite() && it in 0.0..1.0} &&
            listOfNotNull(t.energy,t.vocalActivity,t.drumActivity,t.bassActivity,t.spectralLow,t.spectralMid,t.spectralHigh).all{it.isFinite() && it in 0.0..1.0} &&
            (t.bpm==null || (t.bpm.isFinite() && t.bpm in 30.0..300.0)) &&
            (t.loudnessLufs==null || t.loudnessLufs.isFinite()) &&
            (t.durationMs==null || t.durationMs>=0) && (t.introMs==null || t.introMs>=0) &&
            (t.outroMs==null || t.outroMs>=0) && t.phraseLengthBeats in 1..256 &&
            (t.beatPhaseMs==null || t.beatPhaseMs.isFinite()) && (t.peakDbfs==null || t.peakDbfs.isFinite())
        }
    }

    private fun Double?.orZero() = this ?: 0.0
    companion object {
        private val TRANSITION_FAMILIES = setOf(CapabilityFamily.MUSIC_INTELLIGENCE,CapabilityFamily.MUSICAL_STRUCTURE,
            CapabilityFamily.BEAT_SYNC,CapabilityFamily.HARMONIC_MIXING,CapabilityFamily.PHRASE_TIMING,
            CapabilityFamily.EQ_MIXING,CapabilityFamily.TRANSITION_DESIGN,CapabilityFamily.STEM_INTELLIGENCE,
            CapabilityFamily.EFFECTS,CapabilityFamily.AUDIO_QUALITY)
    }
}
