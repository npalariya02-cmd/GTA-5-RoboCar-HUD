package com.example.hardware

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Dual-tone 420Hz + 520Hz sawtooth car horn synthesizer over Android AudioTrack,
 * equipped with a strict 2.5s auto-shutoff safety timer.
 */
class CarHornSynth {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var playbackJob: Job? = null
  private var safetyJob: Job? = null

  @Volatile private var isPlaying = false

  fun start(onAutoShutoff: (() -> Unit)? = null) {
    if (isPlaying) return
    isPlaying = true

    safetyJob?.cancel()
    safetyJob =
      scope.launch {
        delay(2500L)
        stop()
        onAutoShutoff?.invoke()
      }

    playbackJob?.cancel()
    playbackJob =
      scope.launch {
        val sampleRate = 44100
        val minBufBytes =
          AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
          ).coerceAtLeast(2048)

        val track =
          runCatching {
            AudioTrack.Builder()
              .setAudioAttributes(
                AudioAttributes.Builder()
                  .setUsage(AudioAttributes.USAGE_MEDIA)
                  .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                  .build()
              )
              .setAudioFormat(
                AudioFormat.Builder()
                  .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                  .setSampleRate(sampleRate)
                  .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                  .build()
              )
              .setBufferSizeInBytes(minBufBytes)
              .setTransferMode(AudioTrack.MODE_STREAM)
              .build()
          }.getOrNull() ?: return@launch

        val chunkSamples = minBufBytes / 2
        val pcm = ShortArray(chunkSamples)
        var phase1 = 0.0
        var phase2 = 0.0
        val step1 = 420.0 / sampleRate
        val step2 = 520.0 / sampleRate
        var lowpassState = 0.0
        val alpha = 0.24 // Low-pass smoothing around ~1800Hz

        try {
          track.setVolume(1.0f)
          track.play()
          while (isActive && isPlaying) {
            for (i in 0 until chunkSamples) {
              val saw1 = 2.0 * phase1 - 1.0
              val saw2 = 2.0 * phase2 - 1.0
              val mixed = 0.5 * (saw1 + saw2)
              lowpassState += alpha * (mixed - lowpassState)

              val sample = (lowpassState * 0.92 * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
              pcm[i] = sample.toShort()

              phase1 += step1
              if (phase1 >= 1.0) phase1 -= 1.0
              phase2 += step2
              if (phase2 >= 1.0) phase2 -= 1.0
            }
            if (isPlaying) {
              track.write(pcm, 0, chunkSamples)
            }
          }
        } catch (_: Throwable) {
          // Safe cleanup on audio interrupt
        } finally {
          runCatching {
            track.pause()
            track.flush()
            track.release()
          }
        }
      }
  }

  fun stop() {
    isPlaying = false
    safetyJob?.cancel()
    safetyJob = null
    playbackJob?.cancel()
    playbackJob = null
  }
}
