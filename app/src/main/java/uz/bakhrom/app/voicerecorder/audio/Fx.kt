package uz.bakhrom.app.voicerecorder.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** Sound presets: an EQ curve (dB at bass / mids / treble) plus an amount of compression. */
enum class Style(val label: String, val hint: String, val bass: Float, val mids: Float, val treble: Float, val compression: Float) {
    STANDARD("Standard", "Balanced, a little brighter and tighter", 1.5f, 0f, 2f, 0.5f),
    NATURAL("Natural", "Smooth and mellow, light touch", 0.5f, 0f, 0.5f, 0.2f),
    PUNCH("Punch", "Strong lows and crisp highs", 5f, -1.5f, 3f, 0.7f),
    ROCK("Rock", "Loud, forward and exaggerated", 3f, 2f, 4f, 0.9f),
    VOCAL("Vocal", "Voice pushed to the front", -2f, 3.5f, 2f, 0.6f),
    DEEP("Deep", "Powerful bass", 7f, -1f, -1f, 0.5f),
    FLAT("Off", "No style", 0f, 0f, 0f, 0f),
}

/** Non-destructive edit settings of a track. They are applied on playback and on export. */
data class Fx(
    val enabled: Boolean = true,
    val style: Style = Style.STANDARD,
    val noise: Int = 5,          // 0..10
    val treble: Int = 0,         // -10..10
    val mids: Int = 0,           // -10..10
    val bass: Int = 0,           // -10..10
    val boost: Int = 0,          // 0..10
    val trimStartMs: Long = 0,
    val trimEndMs: Long = -1,    // -1 = end of track
)

/** Second-order IIR filter (RBJ audio EQ cookbook), transposed direct form II. */
class Biquad {
    private var b0 = 1f; private var b1 = 0f; private var b2 = 0f
    private var a1 = 0f; private var a2 = 0f
    private var z1 = 0f; private var z2 = 0f

    private fun set(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) {
        this.b0 = (b0 / a0).toFloat(); this.b1 = (b1 / a0).toFloat(); this.b2 = (b2 / a0).toFloat()
        this.a1 = (a1 / a0).toFloat(); this.a2 = (a2 / a0).toFloat()
    }

    fun highPass(freq: Float, rate: Int, q: Double = 0.707) {
        val w = 2 * PI * freq / rate; val c = cos(w); val alpha = sin(w) / (2 * q)
        set((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha)
    }

    fun peaking(freq: Float, rate: Int, gainDb: Float, q: Double = 0.8) {
        val a = 10.0.pow(gainDb / 40.0); val w = 2 * PI * freq / rate; val c = cos(w); val alpha = sin(w) / (2 * q)
        set(1 + alpha * a, -2 * c, 1 - alpha * a, 1 + alpha / a, -2 * c, 1 - alpha / a)
    }

    fun lowShelf(freq: Float, rate: Int, gainDb: Float) {
        val a = 10.0.pow(gainDb / 40.0); val w = 2 * PI * freq / rate; val c = cos(w)
        val beta = 2 * sqrt(a) * (sin(w) / 2 * sqrt(2.0))
        set(
            a * ((a + 1) - (a - 1) * c + beta), 2 * a * ((a - 1) - (a + 1) * c), a * ((a + 1) - (a - 1) * c - beta),
            (a + 1) + (a - 1) * c + beta, -2 * ((a - 1) + (a + 1) * c), (a + 1) + (a - 1) * c - beta
        )
    }

    fun highShelf(freq: Float, rate: Int, gainDb: Float) {
        val a = 10.0.pow(gainDb / 40.0); val w = 2 * PI * freq / rate; val c = cos(w)
        val beta = 2 * sqrt(a) * (sin(w) / 2 * sqrt(2.0))
        set(
            a * ((a + 1) + (a - 1) * c + beta), -2 * a * ((a - 1) + (a + 1) * c), a * ((a + 1) + (a - 1) * c - beta),
            (a + 1) - (a - 1) * c + beta, 2 * ((a - 1) - (a + 1) * c), (a + 1) - (a - 1) * c - beta
        )
    }

    fun process(x: Float): Float {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }
}

/**
 * The enhancement chain: rumble filter → noise gate → 3-band EQ (style + tone) →
 * compressor → boost → soft limiter. Processes 16-bit samples in place.
 */
class FxChain(private val rate: Int) {
    private val rumble = Biquad()
    private val low = Biquad()
    private val mid = Biquad()
    private val high = Biquad()

    private var active = false
    private var gateOn = false
    private var gateThreshold = 0f
    private var gateFloor = 1f
    private var compAmount = 0f
    private var outGain = 1f

    private var gateEnv = 0f
    private var gateGain = 1f
    private var compEnv = 0f

    private val envAttack = coef(0.005f)
    private val envRelease = coef(0.120f)
    private val gainSmooth = coef(0.030f)

    private fun coef(seconds: Float) = exp(-1f / (rate * seconds))
    private fun db(v: Float) = 10f.pow(v / 20f)

    fun configure(fx: Fx) {
        active = fx.enabled
        if (!active) return
        gateOn = fx.noise > 0
        rumble.highPass(60f + fx.noise * 6f, rate)
        // Threshold rises from -62 dBFS (gentle) to -35 dBFS (strong); quiet parts are turned down, not muted.
        gateThreshold = db(-65f + fx.noise * 3f)
        gateFloor = db(-2.4f * fx.noise)
        low.lowShelf(160f, rate, fx.style.bass + fx.bass * 1.2f)
        mid.peaking(1200f, rate, fx.style.mids + fx.mids * 1.2f)
        high.highShelf(5000f, rate, fx.style.treble + fx.treble * 1.2f)
        compAmount = fx.style.compression
        outGain = db(compAmount * 4f + fx.boost * 1.5f)
    }

    fun process(buf: ShortArray, count: Int) {
        if (!active) return
        for (i in 0 until count) {
            var x = buf[i] / 32768f
            if (gateOn) {
                x = rumble.process(x)
                val a = abs(x)
                gateEnv = if (a > gateEnv) envAttack * gateEnv + (1 - envAttack) * a else envRelease * gateEnv + (1 - envRelease) * a
                val target = if (gateEnv >= gateThreshold) 1f else gateFloor + (1f - gateFloor) * (gateEnv / gateThreshold)
                gateGain = gainSmooth * gateGain + (1 - gainSmooth) * target
                x *= gateGain
            }
            x = high.process(mid.process(low.process(x)))
            if (compAmount > 0f) {
                val a = abs(x)
                compEnv = if (a > compEnv) envAttack * compEnv + (1 - envAttack) * a else envRelease * compEnv + (1 - envRelease) * a
                if (compEnv > COMP_THRESHOLD) {
                    // Ratio grows with the amount: 1:1 at 0 up to about 4:1 at 1.
                    val over = compEnv / COMP_THRESHOLD
                    x *= over.pow(-0.75f * compAmount)
                }
            }
            x *= outGain
            // Soft limiter: untouched below the knee, peaks are rounded off instead of clipping.
            val a = abs(x)
            if (a > KNEE) x = (if (x < 0) -1f else 1f) * (KNEE + (1f - KNEE) * tanh((a - KNEE) / (1f - KNEE)))
            buf[i] = (x * 32767f).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    companion object {
        private const val COMP_THRESHOLD = 0.18f // about -15 dBFS
        private const val KNEE = 0.8f
    }
}
