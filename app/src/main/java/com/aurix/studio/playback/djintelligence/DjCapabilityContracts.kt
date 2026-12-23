package com.aurix.studio.playback.djintelligence

/**
 * Stable identifiers for the AURIX Professional DJ Intelligence capability surface.
 * Existing playback engines remain the execution authority; these contracts coordinate them.
 */
enum class CapabilityFamily {
    MUSIC_INTELLIGENCE, MUSICAL_STRUCTURE, BEAT_SYNC, HARMONIC_MIXING,
    PHRASE_TIMING, EQ_MIXING, TRANSITION_DESIGN, STEM_INTELLIGENCE,
    CREATIVE_PERFORMANCE, EFFECTS, AUDIO_QUALITY, SET_PLANNING,
    LIVE_PERFORMANCE, ADAPTATION, VIDEO_DJ, QUALITY_ASSURANCE,
    PLATFORM_ORCHESTRATION
}

enum class CapabilityStatus {
    CONTRACT_DEFINED,
    REUSES_EXISTING_IMPLEMENTATION,
    PARTIALLY_IMPLEMENTED,
    IMPLEMENTATION_REQUIRED,
    MODEL_OR_DEVICE_DEPENDENCY
}

enum class CapabilityId(val family: CapabilityFamily) {
    MI_01(CapabilityFamily.MUSIC_INTELLIGENCE), MI_02(CapabilityFamily.MUSIC_INTELLIGENCE),
    MI_03(CapabilityFamily.MUSIC_INTELLIGENCE), MI_04(CapabilityFamily.MUSIC_INTELLIGENCE),
    MI_05(CapabilityFamily.MUSIC_INTELLIGENCE), MI_06(CapabilityFamily.MUSIC_INTELLIGENCE),
    MI_07(CapabilityFamily.MUSIC_INTELLIGENCE), MI_08(CapabilityFamily.MUSIC_INTELLIGENCE),

    MS_01(CapabilityFamily.MUSICAL_STRUCTURE), MS_02(CapabilityFamily.MUSICAL_STRUCTURE),
    MS_03(CapabilityFamily.MUSICAL_STRUCTURE), MS_04(CapabilityFamily.MUSICAL_STRUCTURE),
    MS_05(CapabilityFamily.MUSICAL_STRUCTURE), MS_06(CapabilityFamily.MUSICAL_STRUCTURE),
    MS_07(CapabilityFamily.MUSICAL_STRUCTURE), MS_08(CapabilityFamily.MUSICAL_STRUCTURE),

    BS_01(CapabilityFamily.BEAT_SYNC), BS_02(CapabilityFamily.BEAT_SYNC),
    BS_03(CapabilityFamily.BEAT_SYNC), BS_04(CapabilityFamily.BEAT_SYNC),
    BS_05(CapabilityFamily.BEAT_SYNC), BS_06(CapabilityFamily.BEAT_SYNC),
    BS_07(CapabilityFamily.BEAT_SYNC), BS_08(CapabilityFamily.BEAT_SYNC),

    HM_01(CapabilityFamily.HARMONIC_MIXING), HM_02(CapabilityFamily.HARMONIC_MIXING),
    HM_03(CapabilityFamily.HARMONIC_MIXING), HM_04(CapabilityFamily.HARMONIC_MIXING),
    HM_05(CapabilityFamily.HARMONIC_MIXING),

    PT_01(CapabilityFamily.PHRASE_TIMING), PT_02(CapabilityFamily.PHRASE_TIMING),
    PT_03(CapabilityFamily.PHRASE_TIMING), PT_04(CapabilityFamily.PHRASE_TIMING),
    PT_05(CapabilityFamily.PHRASE_TIMING),

    EQ_01(CapabilityFamily.EQ_MIXING), EQ_02(CapabilityFamily.EQ_MIXING),
    EQ_03(CapabilityFamily.EQ_MIXING), EQ_04(CapabilityFamily.EQ_MIXING),
    EQ_05(CapabilityFamily.EQ_MIXING), EQ_06(CapabilityFamily.EQ_MIXING),

    TR_01(CapabilityFamily.TRANSITION_DESIGN), TR_02(CapabilityFamily.TRANSITION_DESIGN),
    TR_03(CapabilityFamily.TRANSITION_DESIGN), TR_04(CapabilityFamily.TRANSITION_DESIGN),
    TR_05(CapabilityFamily.TRANSITION_DESIGN), TR_06(CapabilityFamily.TRANSITION_DESIGN),
    TR_07(CapabilityFamily.TRANSITION_DESIGN), TR_08(CapabilityFamily.TRANSITION_DESIGN),

    ST_01(CapabilityFamily.STEM_INTELLIGENCE), ST_02(CapabilityFamily.STEM_INTELLIGENCE),
    ST_03(CapabilityFamily.STEM_INTELLIGENCE), ST_04(CapabilityFamily.STEM_INTELLIGENCE),
    ST_05(CapabilityFamily.STEM_INTELLIGENCE), ST_06(CapabilityFamily.STEM_INTELLIGENCE),
    ST_07(CapabilityFamily.STEM_INTELLIGENCE), ST_08(CapabilityFamily.STEM_INTELLIGENCE),

    CR_01(CapabilityFamily.CREATIVE_PERFORMANCE), CR_02(CapabilityFamily.CREATIVE_PERFORMANCE),
    CR_03(CapabilityFamily.CREATIVE_PERFORMANCE), CR_04(CapabilityFamily.CREATIVE_PERFORMANCE),
    CR_05(CapabilityFamily.CREATIVE_PERFORMANCE),

    FX_01(CapabilityFamily.EFFECTS), FX_02(CapabilityFamily.EFFECTS),
    FX_03(CapabilityFamily.EFFECTS), FX_04(CapabilityFamily.EFFECTS),
    FX_05(CapabilityFamily.EFFECTS),

    AQ_01(CapabilityFamily.AUDIO_QUALITY), AQ_02(CapabilityFamily.AUDIO_QUALITY),
    AQ_03(CapabilityFamily.AUDIO_QUALITY), AQ_04(CapabilityFamily.AUDIO_QUALITY),
    AQ_05(CapabilityFamily.AUDIO_QUALITY),

    SP_01(CapabilityFamily.SET_PLANNING), SP_02(CapabilityFamily.SET_PLANNING),
    SP_03(CapabilityFamily.SET_PLANNING), SP_04(CapabilityFamily.SET_PLANNING),
    SP_05(CapabilityFamily.SET_PLANNING),

    LP_01(CapabilityFamily.LIVE_PERFORMANCE), LP_02(CapabilityFamily.LIVE_PERFORMANCE),
    LP_03(CapabilityFamily.LIVE_PERFORMANCE), LP_04(CapabilityFamily.LIVE_PERFORMANCE),
    LP_05(CapabilityFamily.LIVE_PERFORMANCE),

    IA_01(CapabilityFamily.ADAPTATION), IA_02(CapabilityFamily.ADAPTATION),
    IA_03(CapabilityFamily.ADAPTATION), IA_04(CapabilityFamily.ADAPTATION),
    IA_05(CapabilityFamily.ADAPTATION),

    VD_01(CapabilityFamily.VIDEO_DJ), VD_02(CapabilityFamily.VIDEO_DJ),
    VD_03(CapabilityFamily.VIDEO_DJ), VD_04(CapabilityFamily.VIDEO_DJ),
    VD_05(CapabilityFamily.VIDEO_DJ),

    QA_01(CapabilityFamily.QUALITY_ASSURANCE), QA_02(CapabilityFamily.QUALITY_ASSURANCE),
    QA_03(CapabilityFamily.QUALITY_ASSURANCE), QA_04(CapabilityFamily.QUALITY_ASSURANCE),
    QA_05(CapabilityFamily.QUALITY_ASSURANCE),

    // The 16 A–P families contain 96 capabilities; OR-01..03 add three cross-cutting capabilities, for 99 total.
    OR_01(CapabilityFamily.PLATFORM_ORCHESTRATION),
    OR_02(CapabilityFamily.PLATFORM_ORCHESTRATION),
    OR_03(CapabilityFamily.PLATFORM_ORCHESTRATION)
}

data class CapabilitySpec(
    val id: CapabilityId,
    val name: String,
    val purpose: String,
    val status: CapabilityStatus,
    val repositoryEvidence: List<String>,
    val dependencies: Set<CapabilityId> = emptySet()
)

data class CapabilityRequest(
    val capability: CapabilityId,
    val confidence: Float,
    val priority: Int,
    val requiresRealtime: Boolean = false,
    val requiresModel: Boolean = false,
    /** True only after the required model/device route has been verified on this device. */
    val dependencyAvailable: Boolean = false
)

data class CapabilityDecision(
    val request: CapabilityRequest,
    val allowed: Boolean,
    val reason: String
)

/** Stable typed input/output boundary. Implementations must not block the audio render thread. */
interface DjCapability<I : Any, O : Any> {
    val spec: CapabilitySpec
    suspend fun execute(input: I): O
}

/** Pure synchronous policy boundary; safe to call from orchestration, never from the audio callback. */
fun interface DjCapabilityPolicy {
    fun decide(request: CapabilityRequest, spec: CapabilitySpec): CapabilityDecision
}

/**
 * Family-level typed ports make existing engines injectable without creating competing engines.
 * Concrete adapters are added in the capability implementation workstreams.
 */
interface MusicIntelligencePort<I : Any, O : Any> : DjCapability<I, O>
interface StructureIntelligencePort<I : Any, O : Any> : DjCapability<I, O>
interface BeatSynchronizationPort<I : Any, O : Any> : DjCapability<I, O>
interface HarmonicMixingPort<I : Any, O : Any> : DjCapability<I, O>
interface PhraseTimingPort<I : Any, O : Any> : DjCapability<I, O>
interface EqMixingPort<I : Any, O : Any> : DjCapability<I, O>
interface TransitionDesignPort<I : Any, O : Any> : DjCapability<I, O>
interface StemIntelligencePort<I : Any, O : Any> : DjCapability<I, O>
interface CreativePerformancePort<I : Any, O : Any> : DjCapability<I, O>
interface EffectsIntelligencePort<I : Any, O : Any> : DjCapability<I, O>
interface AudioQualityPort<I : Any, O : Any> : DjCapability<I, O>
interface SetPlanningPort<I : Any, O : Any> : DjCapability<I, O>
interface LivePerformancePort<I : Any, O : Any> : DjCapability<I, O>
interface AdaptiveIntelligencePort<I : Any, O : Any> : DjCapability<I, O>
interface VideoDjPort<I : Any, O : Any> : DjCapability<I, O>
interface QualityAssurancePort<I : Any, O : Any> : DjCapability<I, O>
interface OrchestrationPort<I : Any, O : Any> : DjCapability<I, O>

/** Conservative default: no missing analysis, model, or real-time work is silently fabricated. */
class DefaultDjCapabilityPolicy : DjCapabilityPolicy {
    override fun decide(request: CapabilityRequest, spec: CapabilitySpec): CapabilityDecision {
        if (request.confidence !in 0f..1f || request.confidence.isNaN()) {
            return CapabilityDecision(request, false, "Invalid confidence; expected 0.0..1.0")
        }
        if (request.requiresRealtime) {
            return CapabilityDecision(request, false, "Realtime audio callbacks may only consume prepared, bounded data")
        }
        if ((request.requiresModel || spec.status == CapabilityStatus.MODEL_OR_DEVICE_DEPENDENCY) && !request.dependencyAvailable) {
            return CapabilityDecision(request, false, "Required model or device capability is unavailable")
        }
        if (spec.status == CapabilityStatus.IMPLEMENTATION_REQUIRED || spec.status == CapabilityStatus.CONTRACT_DEFINED) {
            return CapabilityDecision(request, false, "Capability contract exists; implementation is not yet available")
        }
        return CapabilityDecision(request, true, "Capability is eligible for orchestration")
    }
}

/**
 * Canonical registry. The 96 capabilities are grouped in the established A–P families.
 * OR-01..03 are the three newly explicit cross-cutting platform capabilities:
 * orchestration, resource governance, and graceful degradation.
 */
object DjCapabilityRegistry {
    private fun spec(
        id: CapabilityId, name: String, purpose: String, status: CapabilityStatus,
        vararg evidence: String
    ) = CapabilitySpec(id, name, purpose, status, evidence.toList())

    val all: List<CapabilitySpec> = listOf(
        spec(CapabilityId.MI_01, "Tempo and BPM intelligence", "Estimate, validate and track tempo over time.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "MixTempo.kt", "BeatTracker.kt"),
        spec(CapabilityId.MI_02, "Musical key detection", "Detect musical key with confidence and ambiguity.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "MusicKey.kt"),
        spec(CapabilityId.MI_03, "Energy estimation", "Estimate track and segment energy.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "DjSequencer.kt"),
        spec(CapabilityId.MI_04, "Loudness profile", "Measure perceived loudness for compatible transitions.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "DjSequencer.kt", "LevelMeter.kt"),
        spec(CapabilityId.MI_05, "Genre and style inference", "Infer broad musical style where metadata supports it.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "data/foryou/"),
        spec(CapabilityId.MI_06, "Track similarity", "Compare tracks using musical descriptors.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "MixTempo.kt"),
        spec(CapabilityId.MI_07, "Track metadata confidence", "Track provenance and confidence for every analysis field.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "MixTempo.kt"),
        spec(CapabilityId.MI_08, "Continuous track re-analysis", "Refresh analysis when better evidence becomes available.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "MixTempo.kt"),

        spec(CapabilityId.MS_01, "Beat grid extraction", "Produce a beat timeline that follows tempo changes.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "BeatTracker.kt", "BeatClock.kt"),
        spec(CapabilityId.MS_02, "Downbeat detection", "Identify bar starts and bar confidence.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "BeatClock.kt"),
        spec(CapabilityId.MS_03, "Bar and meter inference", "Infer meter and bar grouping.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "BeatClock.kt"),
        spec(CapabilityId.MS_04, "Intro detection", "Locate usable intros and their musical entry points.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "SongShape.kt"),
        spec(CapabilityId.MS_05, "Outro detection", "Locate endings and safe exit points.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "SongShape.kt"),
        spec(CapabilityId.MS_06, "Drop and peak detection", "Locate drops, peaks and high-impact sections.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "SongShape.kt", "Energy.kt"),
        spec(CapabilityId.MS_07, "Breakdown detection", "Identify breakdowns and low-density sections.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "SongShape.kt"),
        spec(CapabilityId.MS_08, "Section segmentation", "Represent a track as ordered musical sections.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "SongShape.kt"),

        spec(CapabilityId.BS_01, "Tempo matching", "Match deck playback rates within safe limits.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "BeatSynchronizer.kt"),
        spec(CapabilityId.BS_02, "Beat phase alignment", "Align incoming beats to the outgoing deck.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "BeatSynchronizer.kt"),
        spec(CapabilityId.BS_03, "Drift correction", "Correct phase drift gradually and stably.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "BeatSynchronizer.kt"),
        spec(CapabilityId.BS_04, "Tempo half/double-time resolution", "Resolve half-time and double-time relationships.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "BeatSynchronizer.kt"),
        spec(CapabilityId.BS_05, "Tempo-change tracking", "Follow tempo curves rather than a fixed BPM.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "BeatClock.kt"),
        spec(CapabilityId.BS_06, "Sync confidence gating", "Stop steering when beat confidence is inadequate.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "BeatSynchronizer.kt"),
        spec(CapabilityId.BS_07, "Safe beat re-anchoring", "Re-anchor an incoming deck when drift cannot be corrected smoothly.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "BeatSynchronizer.kt"),
        spec(CapabilityId.BS_08, "Deck sync telemetry", "Expose measured sync error and confidence for UI and tests.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "BeatSynchronizer.kt"),

        spec(CapabilityId.HM_01, "Camelot compatibility", "Score adjacent and compatible keys.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "MusicKey.kt"),
        spec(CapabilityId.HM_02, "Harmonic transition scoring", "Score key compatibility between candidate sections.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "DjSequencer.kt"),
        spec(CapabilityId.HM_03, "Key-shift planning", "Plan optional pitch/key shifts within quality limits.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "MixTempo.kt"),
        spec(CapabilityId.HM_04, "Key clash avoidance", "Reject or penalise dissonant combinations.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "DjSequencer.kt"),
        spec(CapabilityId.HM_05, "Harmonic uncertainty handling", "Avoid overconfident decisions when key estimates are weak.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "MusicKey.kt"),

        spec(CapabilityId.PT_01, "Phrase boundary detection", "Identify phrase boundaries for musical handovers.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "BeatClock.kt", "SongShape.kt"),
        spec(CapabilityId.PT_02, "Phrase-length matching", "Match compatible phrase lengths across decks.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "DjSegmentPlanner.kt"),
        spec(CapabilityId.PT_03, "Phrase-safe transition start", "Choose a transition start on a phrase boundary.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "DjMoves.kt"),
        spec(CapabilityId.PT_04, "Phrase-safe transition end", "End a handover without cutting a phrase awkwardly.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "DjSegmentPlanner.kt"),
        spec(CapabilityId.PT_05, "Phrase-aware recovery", "Recover phrase alignment after interruption or seek.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "BeatClock.kt"),

        spec(CapabilityId.EQ_01, "Low-frequency handover", "Prevent competing kick and bass energy.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "MixMoves.kt", "ParametricEq.kt"),
        spec(CapabilityId.EQ_02, "Midrange separation", "Manage vocal and melodic masking between decks.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "ParametricEq.kt"),
        spec(CapabilityId.EQ_03, "High-frequency blending", "Manage cymbals, hats and high-frequency buildup.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "ParametricEq.kt"),
        spec(CapabilityId.EQ_04, "Dynamic EQ automation", "Automate bounded EQ moves during transitions.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "AiEq.kt", "MixMoves.kt"),
        spec(CapabilityId.EQ_05, "Deck-aware EQ profiles", "Apply distinct transition EQ curves per deck.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "ParametricEq.kt"),
        spec(CapabilityId.EQ_06, "EQ masking analysis", "Detect frequency masking and recommend corrective moves.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "Fft.kt", "AiEq.kt"),

        spec(CapabilityId.TR_01, "Transition type selection", "Choose a transition style suited to both tracks.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "Transitions.kt"),
        spec(CapabilityId.TR_02, "Crossfade curve planning", "Select and parameterise a crossfade curve.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "Mix.kt", "MixMoves.kt"),
        spec(CapabilityId.TR_03, "Transition duration planning", "Set transition duration from musical context.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "Mix.kt", "DjSequencer.kt"),
        spec(CapabilityId.TR_04, "Transition timeline planning", "Plan the complete transition timeline.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "Transitions.kt"),
        spec(CapabilityId.TR_05, "Transition effect sequencing", "Sequence effects without clipping or abrupt discontinuities.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "TransitionFx.kt"),
        spec(CapabilityId.TR_06, "Transition parameter automation", "Automate transition parameters over time.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "MixMoves.kt"),
        spec(CapabilityId.TR_07, "Saved transition styles", "Persist and recall transition styles.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "Transitions.kt"),
        spec(CapabilityId.TR_08, "Transition preview and validation", "Preview and validate a planned handover.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "MixPreview.kt"),

        spec(CapabilityId.ST_01, "Vocal stem access", "Expose isolated vocal audio to the DJ pipeline.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "playback/sing/", "playback/stem/"),
        spec(CapabilityId.ST_02, "Drum stem access", "Expose separated drum audio where a model supplies it.", CapabilityStatus.MODEL_OR_DEVICE_DEPENDENCY, "playback/stem/"),
        spec(CapabilityId.ST_03, "Bass stem access", "Expose separated bass audio where a model supplies it.", CapabilityStatus.MODEL_OR_DEVICE_DEPENDENCY, "playback/stem/"),
        spec(CapabilityId.ST_04, "Instrumental stem access", "Expose instrumental audio where a model supplies it.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "playback/mashup/", "playback/stem/"),
        spec(CapabilityId.ST_05, "Stem alignment", "Keep stem buffers aligned to the source timeline.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "playback/stem/"),
        spec(CapabilityId.ST_06, "Stem gain and mute control", "Apply bounded per-stem gain and mute controls.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "StemMixerProcessor.kt"),
        spec(CapabilityId.ST_07, "Stem-aware transition planning", "Plan transitions using available stem activity.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "StemMixerProcessor.kt", "DjSegmentPlanner.kt"),
        spec(CapabilityId.ST_08, "Stem fallback and provenance", "Label approximate or unavailable stems honestly.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "playback/mashup/"),

        spec(CapabilityId.CR_01, "Live loop performance", "Trigger beat-aligned loops during a set.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "BeatLoop.kt", "LoopCore.kt"),
        spec(CapabilityId.CR_02, "Cue-point performance", "Store and trigger musically meaningful cue points.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "BeatClock.kt"),
        spec(CapabilityId.CR_03, "Hot-cue sequencing", "Sequence cue actions with quantised timing.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "BeatClock.kt"),
        spec(CapabilityId.CR_04, "Creative mashup performance", "Combine compatible musical parts into a render.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "playback/mashup/"),
        spec(CapabilityId.CR_05, "Live stem performance", "Manipulate available stems during performance.", CapabilityStatus.MODEL_OR_DEVICE_DEPENDENCY, "playback/stem/"),

        spec(CapabilityId.FX_01, "Filter automation", "Automate bounded high-pass and low-pass filter moves.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "TransitionFx.kt"),
        spec(CapabilityId.FX_02, "Echo and delay transitions", "Apply tempo-aware echo and delay tails.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "TransitionFx.kt"),
        spec(CapabilityId.FX_03, "Reverb transitions", "Apply bounded reverb for transition continuity.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "TransitionFx.kt"),
        spec(CapabilityId.FX_04, "Beat-repeat effects", "Trigger repeat effects on beat or bar boundaries.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "BeatLoop.kt", "TransitionFx.kt"),
        spec(CapabilityId.FX_05, "Effect safety limits", "Enforce gain, feedback and CPU safety ceilings.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "TransitionFx.kt"),

        spec(CapabilityId.AQ_01, "Loudness matching", "Match perceived loudness across decks.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "NormalizerProcessor.kt", "LevelMeter.kt"),
        spec(CapabilityId.AQ_02, "Peak and clipping prevention", "Prevent digital clipping during summed playback.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "AudioDiagnostics.kt"),
        spec(CapabilityId.AQ_03, "Headroom management", "Reserve headroom for simultaneous decks and effects.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "Mix.kt"),
        spec(CapabilityId.AQ_04, "Output quality monitoring", "Monitor output health and audio anomalies.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "AudioDiagnostics.kt"),
        spec(CapabilityId.AQ_05, "Audio dropout recovery", "Detect and recover from processing or buffer failures.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "PlayerBuffers.kt", "AudioDiagnostics.kt"),

        spec(CapabilityId.SP_01, "Set energy-curve planning", "Plan energy progression across a DJ set.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "DjSequencer.kt"),
        spec(CapabilityId.SP_02, "Track ordering", "Order tracks by key, tempo, energy and personality.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "DjSequencer.kt"),
        spec(CapabilityId.SP_03, "Personality-aware set planning", "Apply DJ personality weights to set choices.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "DjSequencer.kt"),
        spec(CapabilityId.SP_04, "Artist and style continuity", "Manage artist repetition and style flow.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "DjSequencer.kt"),
        spec(CapabilityId.SP_05, "Set diversity and repetition control", "Avoid unwanted repetition while preserving musical fit.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "DjSequencer.kt"),

        spec(CapabilityId.LP_01, "Two-deck live control", "Coordinate deck transport and mix controls.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "DjConsole.kt", "PlaybackService.kt"),
        spec(CapabilityId.LP_02, "Live meters and scopes", "Expose real-time levels and phase/scope data.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "LevelMeter.kt", "DjConsole.kt"),
        spec(CapabilityId.LP_03, "Waiting-deck waveform analysis", "Analyse and render waveform for the waiting deck.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "MixTempo.kt", "DjConsole.kt"),
        spec(CapabilityId.LP_04, "Cue and preview routing", "Route cue audio to a distinct output when supported.", CapabilityStatus.MODEL_OR_DEVICE_DEPENDENCY, "PlaybackService.kt"),
        spec(CapabilityId.LP_05, "Live control event quantisation", "Quantise user actions to musical boundaries.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "BeatClock.kt", "DjMoves.kt"),

        spec(CapabilityId.IA_01, "Preference learning", "Learn explicit and implicit mix preferences locally.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "SessionHeard.kt"),
        spec(CapabilityId.IA_02, "Skip and replay adaptation", "Adapt future choices from skips and replay behaviour.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "SessionHeard.kt"),
        spec(CapabilityId.IA_03, "Transition outcome learning", "Learn from successful and rejected transitions.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "MixPreview.kt"),
        spec(CapabilityId.IA_04, "Confidence-aware adaptation", "Scale automation to analysis confidence.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "BeatClock.kt", "MusicKey.kt"),
        spec(CapabilityId.IA_05, "Personalisation reset and controls", "Let users inspect, reset and disable learned preferences.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "SettingsRepository"),

        spec(CapabilityId.VD_01, "Beat-synchronised video cuts", "Cut user media on beat and bar boundaries.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "VideoDjMaker"),
        spec(CapabilityId.VD_02, "Audio-reactive visual generation", "Generate visual motion driven by audio features.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "Visualizer.kt", "VideoSync.kt"),
        spec(CapabilityId.VD_03, "Video transition planning", "Coordinate visual transitions with audio transitions.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "VideoSync.kt"),
        spec(CapabilityId.VD_04, "Visual energy adaptation", "Adapt visual intensity to musical energy.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "Energy.kt", "Visualizer.kt"),
        spec(CapabilityId.VD_05, "Video render quality control", "Validate frame timing, output dimensions and render completion.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "Media3 Transformer"),

        spec(CapabilityId.QA_01, "Capability contract tests", "Verify capability inputs, outputs and invariants.", CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, "DjCapabilityRegistryTest.kt", "DjSkillRuntimeTest.kt"),
        spec(CapabilityId.QA_02, "Audio regression tests", "Protect existing playback and mix output.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "playback tests"),
        spec(CapabilityId.QA_03, "Realtime performance tests", "Measure callback deadlines, allocations and underruns.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "AudioDiagnostics.kt"),
        spec(CapabilityId.QA_04, "Device compatibility tests", "Validate audio routing and performance across devices.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "androidTest"),
        spec(CapabilityId.QA_05, "Decision explainability", "Record why a DJ action was selected or rejected.", CapabilityStatus.IMPLEMENTATION_REQUIRED, "DjSequencer.kt"),

        spec(CapabilityId.OR_01, "Capability orchestration", "Resolve dependencies and coordinate capability execution.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "AppContainer.kt", "DjBrainFacade.kt"),
        spec(CapabilityId.OR_02, "Resource and realtime budget governance", "Bound CPU, memory and work scheduling; keep heavy work off audio callbacks.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "BackgroundBudget.kt", "playback/stem/"),
        spec(CapabilityId.OR_03, "Graceful degradation and fallback", "Expose unavailable, approximate and fallback states without fabricating results.", CapabilityStatus.PARTIALLY_IMPLEMENTED, "playback/mashup/", "BeatSynchronizer.kt")
    )

    private val byId = all.associateBy { it.id }

    fun get(id: CapabilityId): CapabilitySpec = requireNotNull(byId[id]) { "Missing capability spec: $id" }

    fun validate(): List<String> {
        val errors = mutableListOf<String>()
        if (all.size != 99) errors += "Expected 99 capability specs; found ${all.size}"
        if (byId.size != all.size) errors += "Capability IDs are not unique"
        CapabilityId.entries.filterNot(byId::containsKey).forEach { errors += "Missing spec: $it" }
        return errors
    }
}
