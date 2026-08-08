package com.edson.metaglassesnotes.audio

class ShortAudioBuffer(initialCapacity: Int = 16_000 * 15) {
  private var samples = ShortArray(initialCapacity)
  private var size = 0

  fun append(source: ShortArray, count: Int) {
    ensureCapacity(size + count)
    source.copyInto(samples, size, 0, count)
    size += count
  }

  fun toFloatArray(): FloatArray = FloatArray(size) { samples[it] / 32768.0f }

  private fun ensureCapacity(required: Int) {
    if (required <= samples.size) return
    var capacity = samples.size
    while (capacity < required) capacity *= 2
    samples = samples.copyOf(capacity)
  }
}
