package com.example.ui.touch

import android.os.Handler
import android.os.Looper
import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Central policy for a short, non-intrusive screen-control acknowledgement.
 *
 * This is deliberately independent of media transport, navigation speech and vehicle alerts.
 * It never requests audio focus and never changes any Android stream volume.
 */
internal object TouchFeedbackPolicy {
    const val MIN_INTERVAL_MS = 60L

    fun shouldPlay(
        enabled: Boolean,
        volumePercent: Int,
        suppressedByUi: Boolean,
        priorityAudioActive: Boolean,
        nowMs: Long,
        lastPlaybackAtMs: Long
    ): Boolean {
        if (!enabled || volumePercent !in 1..100 || suppressedByUi || priorityAudioActive) return false
        return lastPlaybackAtMs <= 0L || nowMs - lastPlaybackAtMs >= MIN_INTERVAL_MS
    }
}

/**
 * One application-scoped SoundPool. A tiny PCM waveform is generated into the cache so the
 * feature does not add a binary asset or a runtime dependency to the legacy head-unit build.
 */
class CockpitTouchFeedbackController(
    context: Context,
    scope: CoroutineScope,
    private val isPriorityAudioActive: () -> Boolean,
    private val onFailure: (String) -> Unit = {}
) {
    private val appContext = context.applicationContext
    // Touch audio is optional: a missing/broken system audio service must never prevent
    // the launcher itself from starting or responding to user input.
    private val soundPool: SoundPool? = runCatching {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        SoundPool.Builder()
            .setMaxStreams(1)
            .setAudioAttributes(audioAttributes)
            .build()
    }.onFailure {
        reportFailure("Unable to initialize touch feedback audio: ${it.message}")
    }.getOrNull()

    @Volatile private var soundId: Int = 0
    @Volatile private var loadedSoundId: Int = 0
    @Volatile private var enabled: Boolean = true
    @Volatile private var volumePercent: Int = 35
    @Volatile private var suppressedByUi: Boolean = false
    @Volatile private var lastPlaybackAtMs: Long = 0L

    // Sound playback must never run inline with PressInteraction.Release: Compose may still
    // need to dispatch the control's onClick callback after that interaction is emitted.
    private val playbackHandler = Handler(Looper.getMainLooper())

    init {
        val pool = soundPool
        if (pool != null) {
            runCatching {
                pool.setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0) {
                        loadedSoundId = sampleId
                    } else {
                        reportFailure("Unable to load the touch feedback sound (status=$status)")
                    }
                }
            }.onFailure {
                reportFailure("Unable to prepare the touch feedback audio listener: ${it.message}")
            }

            scope.launch(Dispatchers.IO) {
                val waveform = runCatching { createWaveformFile(appContext.cacheDir) }
                    .onFailure { reportFailure("Unable to prepare the touch feedback sound: ${it.message}") }
                    .getOrNull()
                if (waveform != null) {
                    withContext(Dispatchers.Main.immediate) {
                        val loadedId = runCatching { pool.load(waveform.absolutePath, 1) }
                            .onFailure { reportFailure("Unable to load the touch feedback sound: ${it.message}") }
                            .getOrDefault(0)
                        soundId = loadedId
                        if (loadedId == 0) {
                            reportFailure("Touch feedback sound loading returned no sample ID")
                        }
                    }
                }
            }
        }
    }

    /** Refreshes the live UI policy without reconstructing or reloading the SoundPool. */
    fun updatePolicy(
        enabled: Boolean,
        volumePercent: Int,
        suppressedByUi: Boolean
    ) {
        this.enabled = enabled
        this.volumePercent = volumePercent.coerceIn(0, 100)
        this.suppressedByUi = suppressedByUi
    }

    /**
     * Called only by a completed Compose press interaction, or an explicitly handled tap.
     * Policy checks and throttling are synchronous, but the actual SoundPool call is posted
     * after the input callback returns so audio cannot delay or prevent the button action.
     */
    @Synchronized
    fun playClick() {
        val now = SystemClock.elapsedRealtime()
        val priorityAudio = runCatching { isPriorityAudioActive() }.getOrDefault(true)
        if (!TouchFeedbackPolicy.shouldPlay(
                enabled = enabled,
                volumePercent = volumePercent,
                suppressedByUi = suppressedByUi,
                priorityAudioActive = priorityAudio,
                nowMs = now,
                lastPlaybackAtMs = lastPlaybackAtMs
            )
        ) return

        val pool = soundPool ?: return
        val currentSoundId = soundId
        if (currentSoundId == 0 || loadedSoundId != currentSoundId) return

        // Reserve this click now to prevent rapid interactions from queuing overlapping sounds.
        lastPlaybackAtMs = now
        playbackHandler.post {
            // Recheck dynamic suppression after the press dispatch has completed. Reverse, a
            // call or priority navigation/alert speech may have started in the meantime.
            val priorityStillActive = runCatching { isPriorityAudioActive() }.getOrDefault(true)
            if (!enabled || volumePercent !in 1..100 || suppressedByUi || priorityStillActive) {
                return@post
            }
            val volume = volumePercent.coerceIn(0, 100) / 100f
            runCatching {
                pool.play(currentSoundId, volume, volume, 1, 0, 1f)
            }.onFailure {
                reportFailure("Unable to play the touch feedback sound: ${it.message}")
            }
        }
    }

    private fun reportFailure(message: String) {
        runCatching { onFailure(message) }
    }

    private fun createWaveformFile(cacheDir: File): File {
        val sampleRate = 24_000
        val durationMs = 58
        val sampleCount = sampleRate * durationMs / 1_000
        val dataSize = sampleCount * 2
        val target = File(cacheDir, "cockpit_touch_click_v1.wav")
        if (target.isFile && target.length() == 44L + dataSize) return target

        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(36 + dataSize)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16)
        buffer.putShort(1)
        buffer.putShort(1)
        buffer.putInt(sampleRate)
        buffer.putInt(sampleRate * 2)
        buffer.putShort(2)
        buffer.putShort(16)
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(dataSize)

        val durationSeconds = durationMs / 1_000.0
        for (index in 0 until sampleCount) {
            val time = index.toDouble() / sampleRate
            val attack = 1.0 - exp(-time * 1_300.0)
            val decay = exp(-time * 72.0)
            val mainPhase = 2.0 * PI * (1_850.0 * time - 310.0 * time * time)
            val bodyPhase = 2.0 * PI * 690.0 * time + 0.45
            val edgePhase = 2.0 * PI * 3_500.0 * time
            val edgeDecay = exp(-time * 155.0)
            val progress = (time / durationSeconds).coerceIn(0.0, 1.0)
            val envelope = attack * decay * (1.0 - 0.12 * progress)
            val sample = (
                sin(mainPhase) * 0.68 +
                    sin(bodyPhase) * 0.19 +
                    sin(edgePhase) * 0.10 * edgeDecay
                ) * envelope * 0.60
            val pcm = (sample * Short.MAX_VALUE)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buffer.putShort(pcm.toShort())
        }

        target.parentFile?.mkdirs()
        target.writeBytes(buffer.array())
        return target
    }
}

/**
 * A pass-through interaction source that adds a single click acknowledgement while retaining
 * the component's own ripple and pressed-state behavior. It is supplied to Material controls
 * that use their own internal ripple implementation instead of LocalIndication.
 */
private class TouchFeedbackMutableInteractionSource(
    private val controller: CockpitTouchFeedbackController?
) : MutableInteractionSource {
    private val delegate = MutableInteractionSource()

    override val interactions = delegate.interactions

    override suspend fun emit(interaction: Interaction) {
        delegate.emit(interaction)
        if (interaction is PressInteraction.Release) controller?.playClick()
    }

    override fun tryEmit(interaction: Interaction): Boolean {
        val emitted = delegate.tryEmit(interaction)
        if (emitted && interaction is PressInteraction.Release) controller?.playClick()
        return emitted
    }
}

/**
 * Adds a visible but restrained pressed-state tint without replacing the native ripple.
 * It is applied only to launcher-owned Foundation controls.
 */
private fun Modifier.touchFeedbackPressedOverlay(
    interactionSource: InteractionSource
): Modifier = composed {
    val pressed = interactionSource.collectIsPressedAsState()
    val overlayColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface
    drawWithContent {
        drawContent()
        if (pressed.value) {
            drawRect(color = overlayColor.copy(alpha = 0.065f))
        }
    }
}

/** Use this source for Material controls whose built-in ripple bypasses LocalIndication. */
@Composable
fun rememberTouchFeedbackInteractionSource(): MutableInteractionSource {
    val controller = LocalTouchFeedbackController.current
    return remember(controller) { TouchFeedbackMutableInteractionSource(controller) }
}

/**
 * Preserves Material's native Switch interaction source and invokes the setting callback
 * before scheduling its acknowledgement. This avoids wrapping the Switch's press/release
 * pipeline, which must remain responsible for its own toggle semantics.
 */
@Composable
fun rememberTouchFeedbackCheckedChange(
    onCheckedChange: (Boolean) -> Unit
): (Boolean) -> Unit {
    val controller = LocalTouchFeedbackController.current
    return remember(controller, onCheckedChange) {
        { checked: Boolean ->
            onCheckedChange(checked)
            controller?.playClick()
        }
    }
}

/**
 * A sound-enabled equivalent of Modifier.clickable. It preserves the default theme ripple,
 * and a cancelled press (for example, a scroll gesture) produces no sound.
 */
fun Modifier.touchFeedbackClickable(
    enabled: Boolean = true,
    role: Role? = null,
    onClick: () -> Unit
): Modifier = composed {
    val source = rememberTouchFeedbackInteractionSource()
    this.touchFeedbackPressedOverlay(source).clickable(
        enabled = enabled,
        role = role,
        interactionSource = source,
        indication = LocalIndication.current,
        onClick = onClick
    )
}

/**
 * Sound-enabled equivalent of combinedClickable for app rows that support both tap and
 * long-press actions. The shared interaction source acknowledges only completed tap releases.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.touchFeedbackCombinedClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    // A long-press also ends with PressInteraction.Release in Compose. Use a plain
    // interaction source for the pressed indication and acknowledge only callbacks
    // that actually represent a tap; long-press options must stay silent.
    val source = remember { MutableInteractionSource() }
    val controller = LocalTouchFeedbackController.current
    this.touchFeedbackPressedOverlay(source).combinedClickable(
        interactionSource = source,
        indication = LocalIndication.current,
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role,
        onLongClickLabel = onLongClickLabel,
        onLongClick = onLongClick,
        onDoubleClick = onDoubleClick?.let { action ->
            {
                controller?.playClick()
                action()
            }
        },
        onClick = {
            controller?.playClick()
            onClick()
        }
    )
}

/** Sound-enabled equivalent of selectable for custom segmented/filter controls. */
fun Modifier.touchFeedbackSelectable(
    selected: Boolean,
    enabled: Boolean = true,
    role: Role? = null,
    onClick: () -> Unit
): Modifier = composed {
    val source = rememberTouchFeedbackInteractionSource()
    this.touchFeedbackPressedOverlay(source).selectable(
        selected = selected,
        enabled = enabled,
        role = role,
        interactionSource = source,
        indication = LocalIndication.current,
        onClick = onClick
    )
}

val LocalTouchFeedbackController = staticCompositionLocalOf<CockpitTouchFeedbackController?> { null }
