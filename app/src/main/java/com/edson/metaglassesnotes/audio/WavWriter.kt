package com.edson.metaglassesnotes.audio

import java.io.File
import java.io.RandomAccessFile

class WavWriter(private val file: File, private val sampleRate: Int, private val channels: Int = 1) {
  private val output = RandomAccessFile(file, "rw")
  private var dataSize = 0L

  init {
    output.setLength(0)
    output.write(ByteArray(44))
  }

  fun write(samples: ShortArray, count: Int) {
    val bytes = ByteArray(count * 2)
    repeat(count) { index ->
      val value = samples[index].toInt()
      bytes[index * 2] = (value and 0xff).toByte()
      bytes[index * 2 + 1] = ((value ushr 8) and 0xff).toByte()
    }
    output.write(bytes)
    dataSize += bytes.size
  }

  fun close() {
    output.seek(0)
    output.writeBytes("RIFF")
    writeIntLittleEndian((36 + dataSize).toInt())
    output.writeBytes("WAVEfmt ")
    writeIntLittleEndian(16)
    writeShortLittleEndian(1)
    writeShortLittleEndian(channels)
    writeIntLittleEndian(sampleRate)
    writeIntLittleEndian(sampleRate * channels * 2)
    writeShortLittleEndian(channels * 2)
    writeShortLittleEndian(16)
    output.writeBytes("data")
    writeIntLittleEndian(dataSize.toInt())
    output.close()
  }

  private fun writeIntLittleEndian(value: Int) {
    output.write(value and 0xff)
    output.write((value ushr 8) and 0xff)
    output.write((value ushr 16) and 0xff)
    output.write((value ushr 24) and 0xff)
  }

  private fun writeShortLittleEndian(value: Int) {
    output.write(value and 0xff)
    output.write((value ushr 8) and 0xff)
  }
}

