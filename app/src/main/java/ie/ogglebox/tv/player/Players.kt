package ie.ogglebox.tv.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink

/**
 * Builds the video player.
 *
 * By default every sound format (Dolby Digital, Dolby Digital Plus, DTS, MP2, AAC...) is decoded
 * in software by FFmpeg into plain stereo/multichannel PCM, so the Shield's volume always works and
 * nothing depends on the box or TV understanding Dolby. With [passthrough] on, Dolby goes untouched
 * to an amplifier instead.
 */
/**
 * Mixes every programme down to plain stereo inside OTB, at a fixed level, with the dialogue kept forward.
 * Without this, 5.1 sound is handed to Android/the TV as surround and mixed down there, and how loud that comes
 * out can change after the Shield's HDMI reconnects (switching to Sky and back), which made OTB jump in volume.
 */
@androidx.annotation.OptIn(UnstableApi::class)
private fun stereoMixer(): androidx.media3.common.audio.ChannelMixingAudioProcessor {
    val m = androidx.media3.common.audio.ChannelMixingAudioProcessor()
    // Rows are input channels (in Android order: L, R, C, LFE, back/side L, back/side R, side L, side R); columns are L, R.
    val k = 0.62f // headroom: the volume boost's limiter brings the level back up without clipping
    fun put(rows: List<Pair<Float, Float>>) {
        val c = FloatArray(rows.size * 2)
        rows.forEachIndexed { i, (l, r) -> c[i * 2] = l * k; c[i * 2 + 1] = r * k }
        m.putChannelMixingMatrix(androidx.media3.common.audio.ChannelMixingMatrix(rows.size, 2, c))
    }
    val L = 1f to 0f; val R = 0f to 1f; val C = 0.85f to 0.85f; val LFE = 0.3f to 0.3f; val SL = 0.6f to 0f; val SR = 0f to 0.6f
    m.putChannelMixingMatrix(androidx.media3.common.audio.ChannelMixingMatrix(1, 2, floatArrayOf(0.9f, 0.9f)))
    m.putChannelMixingMatrix(androidx.media3.common.audio.ChannelMixingMatrix(2, 2, floatArrayOf(1f, 0f, 0f, 1f)))
    put(listOf(L, R, C))
    put(listOf(L, R, SL, SR))
    put(listOf(L, R, C, SL, SR))
    put(listOf(L, R, C, LFE, SL, SR))
    put(listOf(L, R, C, LFE, SL, SR, C))
    put(listOf(L, R, C, LFE, SL, SR, SL, SR))
    return m
}

@androidx.annotation.OptIn(UnstableApi::class)
fun buildPlayer(context: Context, passthrough: Boolean, handleFocus: Boolean = true): ExoPlayer {
    val renderers = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink? =
            if (passthrough) super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)
            else @Suppress("DEPRECATION") DefaultAudioSink.Builder(context)
                .setAudioCapabilities(AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
                .setAudioProcessors(arrayOf(stereoMixer()))
                .setEnableFloatOutput(false)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .build()
    }
        .setEnableDecoderFallback(true)
        .setExtensionRendererMode(
            if (passthrough) DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            else DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER,
        )
    return ExoPlayer.Builder(context, renderers)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), handleFocus)
        .build()
        .apply { volume = 1f }
}


/**
 * Makes OTB's sound louder without distortion (Android's loudness enhancer: gain plus a limiter), so it sits at
 * the same level as Sky or the TV's own channels. Decoded TV sound, Dolby especially, comes out much quieter
 * than a set-top box's. Follows the player's audio session; call [release] when the player goes.
 */
class VolumeBoost(private val player: ExoPlayer, millibels: Int) : androidx.media3.common.Player.Listener {
    private var effect: android.media.audiofx.LoudnessEnhancer? = null
    var gain = millibels
        set(v) { field = v; apply() }
    init { player.addListener(this); attach(player.audioSessionId) }
    override fun onAudioSessionIdChanged(audioSessionId: Int) = attach(audioSessionId)
    private fun attach(session: Int) {
        runCatching { effect?.release() }; effect = null
        if (session == androidx.media3.common.C.AUDIO_SESSION_ID_UNSET || session == 0) return
        effect = runCatching { android.media.audiofx.LoudnessEnhancer(session) }.getOrNull()
        apply()
    }
    private fun apply() {
        val e = effect ?: return
        runCatching { e.setTargetGain(gain.coerceAtLeast(0)); e.enabled = gain > 0 }
    }
    fun release() { player.removeListener(this); runCatching { effect?.release() }; effect = null }
}
