package com.edson.metaglassesnotes.speech

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object WhisperModelManager {
  private const val FILE_NAME = "ggml-small-q5_1.bin"
  private const val MODEL_URL =
      "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/$FILE_NAME"
  private const val SHA1 = "6fe57ddcfdd1c6b07cdcc73aaf620810ce5fc771"

  fun ensureInstalled(context: Context, onProgress: (Int) -> Unit): File {
    val directory = File(context.filesDir, "whisper").apply { mkdirs() }
    val model = File(directory, FILE_NAME)
    if (model.isFile && sha1(model) == SHA1) return model

    val temporary = File(directory, "$FILE_NAME.download")
    temporary.delete()
    val connection = URL(MODEL_URL).openConnection() as HttpURLConnection
    connection.instanceFollowRedirects = true
    connection.connectTimeout = 20_000
    connection.readTimeout = 60_000
    connection.connect()
    check(connection.responseCode in 200..299) {
      "Falha ao baixar modelo Whisper: HTTP ${connection.responseCode}"
    }
    val total = connection.contentLengthLong
    try {
      connection.inputStream.buffered().use { input ->
        temporary.outputStream().buffered().use { output ->
          val buffer = ByteArray(1024 * 1024)
          var downloaded = 0L
          while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            output.write(buffer, 0, count)
            downloaded += count
            if (total > 0) onProgress((downloaded * 100 / total).toInt().coerceIn(0, 100))
          }
        }
      }
      check(sha1(temporary) == SHA1) { "O modelo Whisper baixado falhou na validação" }
      check(temporary.renameTo(model)) { "Não foi possível instalar o modelo Whisper" }
      return model
    } finally {
      connection.disconnect()
      if (!model.exists()) temporary.delete()
    }
  }

  private fun sha1(file: File): String {
    val digest = MessageDigest.getInstance("SHA-1")
    file.inputStream().buffered().use { input ->
      val buffer = ByteArray(1024 * 1024)
      while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        digest.update(buffer, 0, count)
      }
    }
    val bytes = digest.digest()
    val hex = "0123456789abcdef"
    return CharArray(bytes.size * 2) { index ->
          val value = bytes[index / 2].toInt() and 0xff
          if (index % 2 == 0) hex[value ushr 4] else hex[value and 0x0f]
        }
        .concatToString()
  }
}
