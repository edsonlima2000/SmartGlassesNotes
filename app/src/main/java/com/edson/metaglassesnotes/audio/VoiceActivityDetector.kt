package com.edson.metaglassesnotes.audio

import kotlin.math.sqrt

class VoiceActivityDetector(
    private val silenceTimeoutMs: Long = 1_800,
    private val speechThreshold: Double = 700.0,
) {
  private var speechDetected = false
  private var silenceDurationMs = 0L

  fun process(samples: ShortArray, durationMs: Long): Boolean {
    if (samples.isEmpty()) return false
    val sumSquares = samples.fold(0.0) { total, sample -> total + sample.toDouble() * sample }
    val rms = sqrt(sumSquares / samples.size)
    if (rms >= speechThreshold) {
      speechDetected = true
      silenceDurationMs = 0
    } else if (speechDetected) {
      silenceDurationMs += durationMs
    }
    return speechDetected && silenceDurationMs >= silenceTimeoutMs
  }
}

