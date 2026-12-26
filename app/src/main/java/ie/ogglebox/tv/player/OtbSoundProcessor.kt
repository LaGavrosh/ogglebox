package ie.ogglebox.tv.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/** Runs every programme's decoded sound through OTB's [SoundChain] and hands stereo to the speakers. */
@UnstableApi
class OtbSoundProcessor : BaseAudioProcessor() {
    private var chain: SoundChain? = null
    private var channels = 2
    private var float = false
    private var inBuf = FloatArray(0)
    private var outBuf = FloatArray(0)

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) throw UnhandledAudioFormatException(inputAudioFormat)
        channels = inputAudioFormat.channelCount
        float = enc == C.ENCODING_PCM_FLOAT
        chain = SoundChain(inputAudioFormat.sampleRate, channels)
        return AudioFormat(inputAudioFormat.sampleRate, 2, C.ENCODING_PCM_16BIT)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val c = chain ?: return
        val frames = inputBuffer.remaining() / ((if (float) 4 else 2) * channels)
        if (frames == 0) return
        val n = frames * channels
        if (inBuf.size < n) inBuf = FloatArray(n)
        if (outBuf.size < frames * 2) outBuf = FloatArray(frames * 2)
        if (float) for (i in 0 until n) inBuf[i] = inputBuffer.float
        else for (i in 0 until n) inBuf[i] = inputBuffer.short / 32768f
        c.process(inBuf, frames, outBuf)
        val out = replaceOutputBuffer(frames * 4)
        for (i in 0 until frames * 2) out.putShort((outBuf[i] * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
        out.flip()
    }

    override fun onReset() { chain = null }
}
