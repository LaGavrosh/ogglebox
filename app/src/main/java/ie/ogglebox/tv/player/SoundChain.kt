package ie.ogglebox.tv.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * OTB's sound settings, read live by every player.
 * mode: 0 = Original (no levelling), 1 = Smart (levelled, gentle), 2 = Night (levelled, quiet bits lifted, loud bits held back).
 */
object Sound {
    @Volatile var mode = 1
    @Volatile var targetLufs = -18f
    @Volatile var clearDialogue = true
    /** 0 TV speakers, 1 soundbar, 2 headphones, 3 surround system (5.1 out). */
    @Volatile var speaker = 0
    /** Night mode switches itself on between these hours (24h), when [autoNight]. */
    @Volatile var autoNight = false
    @Volatile var nightFrom = 23
    @Volatile var nightTo = 7
    /** Holds the sound back this long to match the picture (lip-sync). */
    @Volatile var lipSyncMs = 0
    /** What's playing now, so its loudness can be remembered for next time. */
    @Volatile var currentKey: String? = null
    val memory = java.util.concurrent.ConcurrentHashMap<String, Float>()

    fun effectiveMode(): Int {
        if (mode != 1 || !autoNight) return mode
        val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val night = if (nightFrom <= nightTo) h in nightFrom until nightTo else h >= nightFrom || h < nightTo
        return if (night) 2 else 1
    }
}

/** One second-order filter (RBJ cookbook), transposed direct form II, per channel. */
private class Biquad(private val b0: Double, private val b1: Double, private val b2: Double, private val a1: Double, private val a2: Double, channels: Int) {
    private val z1 = DoubleArray(channels); private val z2 = DoubleArray(channels)
    fun run(x: Double, ch: Int): Double {
        val y = b0 * x + z1[ch]
        z1[ch] = b1 * x - a1 * y + z2[ch]
        z2[ch] = b2 * x - a2 * y
        return y
    }
    companion object {
        fun highPass(fs: Double, f: Double, q: Double, ch: Int): Biquad {
            val w = 2 * PI * f / fs; val al = sin(w) / (2 * q); val c = cos(w); val a0 = 1 + al
            return Biquad((1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0, -2 * c / a0, (1 - al) / a0, ch)
        }
        fun lowPass(fs: Double, f: Double, q: Double, ch: Int): Biquad {
            val w = 2 * PI * f / fs; val al = sin(w) / (2 * q); val c = cos(w); val a0 = 1 + al
            return Biquad((1 - c) / 2 / a0, (1 - c) / a0, (1 - c) / 2 / a0, -2 * c / a0, (1 - al) / a0, ch)
        }
        fun peak(fs: Double, f: Double, q: Double, db: Double, ch: Int): Biquad {
            val a = 10.0.pow(db / 40); val w = 2 * PI * f / fs; val al = sin(w) / (2 * q); val c = cos(w); val a0 = 1 + al / a
            return Biquad((1 + al * a) / a0, -2 * c / a0, (1 - al * a) / a0, -2 * c / a0, (1 - al / a) / a0, ch)
        }
        fun highShelf(fs: Double, f: Double, q: Double, db: Double, ch: Int): Biquad {
            val a = 10.0.pow(db / 40); val w = 2 * PI * f / fs; val al = sin(w) / (2 * q); val c = cos(w); val sa = 2 * sqrt(a) * al
            val a0 = (a + 1) - (a - 1) * c + sa
            return Biquad(
                a * ((a + 1) + (a - 1) * c + sa) / a0, -2 * a * ((a - 1) + (a + 1) * c) / a0, a * ((a + 1) + (a - 1) * c - sa) / a0,
                2 * ((a - 1) - (a + 1) * c) / a0, ((a + 1) - (a - 1) * c - sa) / a0, ch,
            )
        }
    }
}

/**
 * The sound chain every programme goes through, whatever it arrives as (mono, stereo, 5.1, 7.1):
 *  1. mix down to stereo with the dialogue kept forward,
 *  2. take out sub-bass rumble and (optionally) lift speech presence a touch,
 *  3. measure loudness the way broadcasters do (ITU BS.1770 K-weighting) and slowly steer it to one target,
 *     so every channel, film and show comes out at the same level, and loud adverts are held down,
 *  4. a gentle compressor (stronger in Night mode),
 *  5. a look-ahead limiter so nothing ever clips.
 * Works in floating point; takes interleaved samples in, gives interleaved stereo out.
 */
class SoundChain(private val sampleRate: Int, private val inChannels: Int, val outChannels: Int = 2, private val key: String? = null) {
    private val fs = sampleRate.toDouble()
    private val surround = outChannels > 2
    private val oc = outChannels
    private val mix: FloatArray = downmix(inChannels)
    private val speaker = Sound.speaker
    private val rumble = Biquad.highPass(fs, 28.0, 0.707, oc)
    private val body = Biquad.peak(fs, 160.0, 0.8, 2.5, 2)          // TV speakers: a little more warmth
    private val presence = Biquad.peak(fs, 2800.0, 0.9, if (speaker == 0) 2.5 else 2.0, 2)
    private val crossLow = Biquad.lowPass(fs, 700.0, 0.707, 2)       // headphones: crossfeed
    private val kShelf = Biquad.highShelf(fs, 1681.97, 0.7072, 4.0, oc)
    private val kHigh = Biquad.highPass(fs, 38.13, 0.5003, oc)
    /** BS.1770 channel weights: surrounds count a little more, LFE not at all. */
    private val weight = DoubleArray(oc) { c -> if (!surround) 1.0 else when (c) { 3 -> 0.0; 4, 5 -> 1.41; else -> 1.0 } }

    // Loudness: 100 ms hops, 400 ms blocks.
    private val hop = max(1, sampleRate / 10)
    private var hopN = 0
    private var hopE = 0.0
    private val blocks = DoubleArray(4)
    private var blockI = 0
    private var hops = 0
    private var estE = -1.0          // running "programme loudness" (mean square)
    private var quietHops = 0
    private var gainDb = 0.0         // levelling gain now
    private var gainFrom = 1.0; private var gainTo = 1.0
    private var mode = Sound.effectiveMode()

    // Compressor
    private var env = 0.0
    private val envAtk = exp(-1.0 / (0.010 * fs)); private val envRel = exp(-1.0 / (0.200 * fs))
    private var compGain = 1.0
    private val cgAtk = exp(-1.0 / (0.005 * fs)); private val cgRel = exp(-1.0 / (0.150 * fs))

    // Look-ahead limiter
    private val look = max(1, (0.004 * fs).toInt())
    private val dly = FloatArray(look * 2 * oc)
    private var dPos = 0
    private val need = DoubleArray(look); private var nPos = 0
    private var limGain = 1.0
    private val limRel = exp(-1.0 / (0.080 * fs))
    private val ceiling = 0.89  // -1 dBFS

    // Lip-sync delay (up to 500 ms)
    private val lipMax = (0.5 * fs).toInt() + 1
    private val lip = FloatArray(lipMax * oc)
    private var lipPos = 0

    private val v = DoubleArray(oc)

    init {
        // Seen this channel or film before? Start at its remembered level instead of settling from scratch.
        val remembered = key?.let { Sound.memory[it] }
        if (remembered != null) {
            estE = 10.0.pow((remembered + 0.691) / 10)
            hops = 40
            if (mode != 0) {
                gainDb = (Sound.targetLufs - remembered).toDouble().coerceIn(-15.0, 24.0)
                gainFrom = 10.0.pow(gainDb / 20); gainTo = gainFrom
            }
        }
    }

    /** Loudness right now (LUFS) and the gain being applied (dB): for the info panel. */
    val loudness: Double get() = if (estE <= 0) -70.0 else -0.691 + 10 * log10(estE)
    val levelling: Double get() = gainDb

    /** [input] holds [frames] frames of [inChannels] samples, -1..1. Writes [frames] frames of [outChannels] to [out]. */
    fun process(input: FloatArray, frames: Int, out: FloatArray) {
        val dialogue = Sound.clearDialogue
        val target = Sound.targetLufs.toDouble()
        val lipN = ((Sound.lipSyncMs.coerceIn(0, 500) / 1000.0) * fs).toInt().coerceAtMost(lipMax - 1)
        for (f in 0 until frames) {
            val base = f * inChannels
            if (surround) {
                // 1. surround system: keep every channel
                for (c in 0 until oc) v[c] = rumble.run(input[base + c].toDouble(), c).let { if (c == 3) input[base + c].toDouble() else it }
            } else {
                // 1. downmix
                var l = 0.0; var r = 0.0
                for (c in 0 until inChannels) {
                    val x = input[base + c].toDouble()
                    l += x * mix[c * 2]; r += x * mix[c * 2 + 1]
                }
                // 2. tone, tuned to the speakers
                l = rumble.run(l, 0); r = rumble.run(r, 1)
                if (speaker == 0) { l = body.run(l, 0); r = body.run(r, 1) }
                val pl = presence.run(l, 0); val pr = presence.run(r, 1)
                if (dialogue) { l = pl; r = pr }
                if (speaker == 2) {
                    // Headphones: let a little of each side reach the other ear, softened, like real speakers in a room.
                    val xl = crossLow.run(r, 0); val xr = crossLow.run(l, 1)
                    l = (l + 0.3 * xl) / 1.15; r = (r + 0.3 * xr) / 1.15
                }
                v[0] = l; v[1] = r
            }

            // 3. measure (K-weighted) and level
            for (c in 0 until oc) {
                if (weight[c] == 0.0) continue
                val k = kHigh.run(kShelf.run(v[c], c), c)
                hopE += weight[c] * k * k
            }
            if (++hopN >= hop) endHop(target)
            val t = hopN.toDouble() / hop
            val g = gainFrom + (gainTo - gainFrom) * t
            for (c in 0 until oc) v[c] *= g

            // 4. compressor (linked across channels)
            if (mode != 0) {
                var p = 0.0
                for (c in 0 until oc) if (c != 3 || !surround) p = max(p, v[c] * v[c])
                env = if (p > env) envAtk * env + (1 - envAtk) * p else envRel * env + (1 - envRel) * p
                val levelDb = 10 * log10(env + 1e-12)
                val thr = if (mode == 2) -26.0 else -16.0
                val ratio = if (mode == 2) 3.0 else 1.8
                val knee = 6.0
                val over = levelDb - thr
                val reduce = when {
                    over <= -knee / 2 -> 0.0
                    over >= knee / 2 -> over * (1 - 1 / ratio)
                    else -> (1 - 1 / ratio) * (over + knee / 2).pow(2) / (2 * knee)
                }
                val makeup = if (mode == 2) 3.0 else 0.0
                val want = 10.0.pow((makeup - reduce) / 20)
                compGain = if (want < compGain) cgAtk * compGain + (1 - cgAtk) * want else cgRel * compGain + (1 - cgRel) * want
                for (c in 0 until oc) v[c] *= compGain
            }

            // 5. look-ahead limiter
            var pk = 0.0
            for (c in 0 until oc) pk = max(pk, abs(v[c]))
            need[nPos] = if (pk > ceiling) ceiling / pk else 1.0
            nPos = (nPos + 1) % look
            var mn = 1.0
            for (x in need) if (x < mn) mn = x
            limGain = if (mn < limGain) mn else limRel * limGain + (1 - limRel) * min(1.0, mn)
            val slots = dly.size / oc
            for (c in 0 until oc) dly[dPos * oc + c] = v[c].toFloat()
            val rd = (dPos + slots - look) % slots
            dPos = (dPos + 1) % slots

            // 6. lip-sync delay, then out
            for (c in 0 until oc) {
                val y = (dly[rd * oc + c] * limGain).coerceIn(-ceiling, ceiling).toFloat()
                lip[lipPos * oc + c] = y
            }
            val lr = (lipPos + lipMax - lipN) % lipMax
            for (c in 0 until oc) out[f * oc + c] = lip[lr * oc + c]
            lipPos = (lipPos + 1) % lipMax
        }
    }

    private fun endHop(target: Double) {
        blocks[blockI] = hopE / hop; blockI = (blockI + 1) % 4
        hopE = 0.0; hopN = 0; hops++
        if (hops % 50 == 0) mode = Sound.effectiveMode()
        val blockE = blocks.sum() / 4
        val blockL = -0.691 + 10 * log10(blockE + 1e-12)
        if (hops >= 4 && blockL > -55) {
            val est = if (estE <= 0) -70.0 else -0.691 + 10 * log10(estE)
            // Quiet passages (well below the programme's own level) don't drag the estimate down.
            if (estE <= 0) estE = blockE
            else if (blockL > est - 12) {
                quietHops = 0
                val a = if (hops < 40) 0.25 else 0.03   // settle fast on a new programme, then follow slowly (~3 s)
                estE += a * (blockE - estE)
            } else if (++quietHops > 30) {
                // Quiet for over 3 seconds: not a pause, the programme itself is quieter (an advert ended). Follow it.
                estE += 0.08 * (blockE - estE)
            }
        }
        if (key != null && estE > 0 && hops % 50 == 0 && hops >= 60) Sound.memory[key] = loudness.toFloat()
        val wantDb = if (mode == 0 || estE <= 0) 0.0 else (target - loudness).coerceIn(-15.0, 24.0)
        // Turn down quickly (loud advert), turn up slowly (no pumping).
        val step = if (wantDb < gainDb) 1.0 else 0.2
        gainDb += (wantDb - gainDb).coerceIn(-step, step)
        gainFrom = gainTo
        gainTo = 10.0.pow(gainDb / 20)
    }

    companion object {
        /** Rows: input channels in Android order (L, R, C, LFE, back/side L, back/side R, side L, side R). Columns: out L, out R. */
        fun downmix(n: Int): FloatArray {
            val L = 1f to 0f; val R = 0f to 1f; val C = 0.71f to 0.71f; val LFE = 0.25f to 0.25f; val SL = 0.6f to 0f; val SR = 0f to 0.6f
            val rows = when (n) {
                1 -> listOf(0.71f to 0.71f)
                2 -> listOf(L, R)
                3 -> listOf(L, R, C)
                4 -> listOf(L, R, SL, SR)
                5 -> listOf(L, R, C, SL, SR)
                6 -> listOf(L, R, C, LFE, SL, SR)
                7 -> listOf(L, R, C, LFE, SL, SR, C)
                8 -> listOf(L, R, C, LFE, SL, SR, SL, SR)
                else -> List(n) { i -> if (i % 2 == 0) (0.7f to 0f) else (0f to 0.7f) }
            }
            return FloatArray(n * 2).also { m -> rows.forEachIndexed { i, (a, b) -> m[i * 2] = a; m[i * 2 + 1] = b } }
        }
    }
}
