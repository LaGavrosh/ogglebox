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
@androidx.annotation.OptIn(UnstableApi::class)
fun buildPlayer(context: Context, passthrough: Boolean, handleFocus: Boolean = true): ExoPlayer {
    val renderers = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink? =
            if (passthrough) super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)
            else @Suppress("DEPRECATION") DefaultAudioSink.Builder(context)
                .setAudioCapabilities(AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
                .setAudioProcessors(arrayOf(OtbSoundProcessor()))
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
