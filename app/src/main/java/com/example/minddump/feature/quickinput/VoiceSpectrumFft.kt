package com.example.minddump.feature.quickinput

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.pow

/**
 * Small radix-2 FFT + log-spaced band aggregation for voice spectrogram previews (16 kHz mono).
 */
object VoiceSpectrumFft {

    private val hanning512: FloatArray by lazy { hanningWindow(512) }

    fun hanningWindow(size: Int): FloatArray {
        val w = FloatArray(size)
        if (size <= 1) {
            w[0] = 1f
            return w
        }
        val denom = (size - 1).toFloat()
        for (i in w.indices) {
            w[i] = (0.5f * (1f - cos(2.0 * PI * i / denom))).toFloat()
        }
        return w
    }

    /**
     * Magnitudes for bins 0..[fftSize]/2 from real input (imaginary part zero before FFT).
     * [re] must have length [fftSize] (power of two); overwritten with FFT real output.
     */
    fun fftMagnitudesRealInput(re: FloatArray, im: FloatArray) {
        fftRadix2InPlace(re, im)
        val n = re.size
        val half = n / 2
        // Overwrite re[0..half] with magnitudes, zero im for caller simplicity
        for (k in 0..half) {
            val m = sqrt(re[k] * re[k] + im[k] * im[k])
            re[k] = m
            im[k] = 0f
        }
    }

    /**
     * Aggregates FFT magnitudes (from [fftMagnitudes]) into [bandCount] log-spaced bands between
     * [lowHz] and [highHz] (maps to FFT bin indices via [sampleRate] and [fftSize]).
     */
    fun magnitudesToLogBands(
        fftMagnitudes: FloatArray,
        sampleRate: Int,
        fftSize: Int,
        bandCount: Int,
        lowHz: Float = 80f,
        highHz: Float = 7600f,
    ): FloatArray {
        if (bandCount <= 0) return FloatArray(0)
        val out = FloatArray(bandCount)
        val half = fftSize / 2
        val edges = logSpacedHzEdges(bandCount, lowHz, highHz.coerceAtMost(sampleRate / 2f - 1f))
        val binHz = sampleRate.toFloat() / fftSize
        for (b in 0 until bandCount) {
            val f0 = edges[b]
            val f1 = edges[b + 1]
            var k0 = (f0 / binHz).toInt().coerceIn(1, half)
            var k1 = (f1 / binHz).toInt().coerceIn(1, half)
            if (k1 < k0) k1 = k0
            var acc = 0f
            var cnt = 0
            for (k in k0..k1) {
                acc += fftMagnitudes[k]
                cnt++
            }
            out[b] = if (cnt > 0) acc / cnt else 0f
        }
        return out
    }

    /**
     * Last [fftSize] samples from [pcm16] (indices [offset] until [offset]+[count]-1) → band energies in \[0,1\].
     */
    fun bandsFromPcm16Tail(
        pcm16: ShortArray,
        offset: Int,
        count: Int,
        sampleRate: Int,
        fftSize: Int,
        bandCount: Int,
    ): FloatArray {
        if (count <= 0 || bandCount <= 0 || fftSize < 4 || (fftSize and (fftSize - 1)) != 0) {
            return FloatArray(bandCount) { 0.04f }
        }
        val start = offset + count - fftSize
        val win = if (fftSize == 512) hanning512 else hanningWindow(fftSize)
        val re = FloatArray(fftSize)
        val im = FloatArray(fftSize) { 0f }
        for (i in 0 until fftSize) {
            val idx = start + i
            val s = if (idx < offset || idx >= pcm16.size) {
                0f
            } else {
                pcm16[idx].toFloat() / 32768f
            }
            re[i] = s * win[i]
        }
        fftMagnitudesRealInput(re, im)
        val bands = magnitudesToLogBands(re, sampleRate, fftSize, bandCount)
        normalizeBands01(bands)
        return bands
    }

    private fun normalizeBands01(bands: FloatArray) {
        var mx = 1e-6f
        for (v in bands) if (v > mx) mx = v
        val inv = 1f / mx
        for (i in bands.indices) {
            val x = (bands[i] * inv).coerceIn(0f, 1f)
            bands[i] = x.toDouble().pow(0.58).toFloat().coerceIn(0.04f, 1f)
        }
    }

    private fun logSpacedHzEdges(bandCount: Int, lowHz: Float, highHz: Float): FloatArray {
        val edges = FloatArray(bandCount + 1)
        val ln0 = ln(lowHz.toDouble()).toFloat()
        val ln1 = ln(highHz.toDouble()).toFloat()
        for (i in 0..bandCount) {
            val t = i / bandCount.toFloat()
            edges[i] = exp((ln0 + t * (ln1 - ln0)).toDouble()).toFloat()
        }
        return edges
    }

    private fun fftRadix2InPlace(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j >= bit) {
                j -= bit
                bit = bit shr 1
            }
            j += bit
            if (i < j) {
                val tr = re[i]
                re[i] = re[j]
                re[j] = tr
                val ti = im[i]
                im[i] = im[j]
                im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val halfLen = len / 2
            val angle = (-2.0 * PI / len).toFloat()
            val wmRe = cos(angle)
            val wmIm = sin(angle)
            for (i in 0 until n step len) {
                var wRe = 1f
                var wIm = 0f
                for (k in 0 until halfLen) {
                    val idx = i + k + halfLen
                    val tRe = wRe * re[idx] - wIm * im[idx]
                    val tIm = wRe * im[idx] + wIm * re[idx]
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    re[idx] = uRe - tRe
                    im[idx] = uIm - tIm
                    re[i + k] = uRe + tRe
                    im[i + k] = uIm + tIm
                    val nwRe = wRe * wmRe - wIm * wmIm
                    val nwIm = wRe * wmIm + wIm * wmRe
                    wRe = nwRe
                    wIm = nwIm
                }
            }
            len *= 2
        }
    }
}
