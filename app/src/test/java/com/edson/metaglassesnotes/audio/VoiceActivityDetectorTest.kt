package com.edson.metaglassesnotes.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceActivityDetectorTest {
  @Test
  fun silenceAfterSpeechStopsCapture() {
    val detector = VoiceActivityDetector(silenceTimeoutMs = 100, speechThreshold = 500.0)
    assertFalse(detector.process(shortArrayOf(1_000, -1_000), 20))
    repeat(4) { assertFalse(detector.process(shortArrayOf(0, 0), 20)) }
    assertTrue(detector.process(shortArrayOf(0, 0), 20))
  }

  @Test
  fun silenceBeforeSpeechDoesNotStopCapture() {
    val detector = VoiceActivityDetector(silenceTimeoutMs = 40, speechThreshold = 500.0)
    repeat(10) { assertFalse(detector.process(shortArrayOf(0, 0), 20)) }
  }
}

