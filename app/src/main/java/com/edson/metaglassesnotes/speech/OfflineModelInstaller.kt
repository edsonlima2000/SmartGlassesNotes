package com.edson.metaglassesnotes.speech

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

object OfflineModelInstaller {
  private const val READY_MARKER = ".ready"

  fun install(
      context: Context,
      language: SpeechLanguage,
      onProgress: (Int) -> Unit = {},
  ): File {
    val modelsRoot = File(context.filesDir, "models").apply { mkdirs() }
    val modelDirectory = File(modelsRoot, language.voskModelFolder)
    if (File(modelDirectory, READY_MARKER).readTextOrNull() == language.code) return modelDirectory

    val archive =
        language.bundledAsset?.let { assetName ->
          File(modelsRoot, "${language.voskModelFolder}.asset.zip").also { destination ->
            destination.delete()
            context.assets.open(assetName).use { input ->
              destination.outputStream().buffered().use(input::copyTo)
            }
            onProgress(100)
          }
        } ?: downloadModel(modelsRoot, language, onProgress)

    val staging = File(modelsRoot, "${language.voskModelFolder}-staging")
    staging.deleteRecursively()
    staging.mkdirs()
    try {
      extractArchive(archive, staging, language.voskModelFolder)
      modelDirectory.deleteRecursively()
      check(staging.renameTo(modelDirectory)) { "Não foi possível instalar o modelo Vosk" }
      File(modelDirectory, READY_MARKER).writeText(language.code)
      return modelDirectory
    } finally {
      staging.deleteRecursively()
      archive.delete()
    }
  }

  private fun downloadModel(
      modelsRoot: File,
      language: SpeechLanguage,
      onProgress: (Int) -> Unit,
  ): File {
    val modelUrl = checkNotNull(language.modelUrl)
    val expectedSha256 = checkNotNull(language.modelSha256)
    val temporary = File(modelsRoot, "${language.voskModelFolder}.download")
    temporary.delete()
    val connection = URL(modelUrl).openConnection() as HttpURLConnection
    connection.instanceFollowRedirects = true
    connection.connectTimeout = 20_000
    connection.readTimeout = 60_000
    connection.connect()
    check(connection.responseCode in 200..299) {
      "Falha ao baixar modelo Vosk: HTTP ${connection.responseCode}"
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
      check(sha256(temporary) == expectedSha256) {
        "O modelo Vosk baixado falhou na validação"
      }
      return temporary
    } catch (error: Exception) {
      temporary.delete()
      throw error
    } finally {
      connection.disconnect()
    }
  }

  private fun extractArchive(archive: File, staging: File, modelFolder: String) {
    val stagingRoot = staging.canonicalPath + File.separator
    ZipInputStream(archive.inputStream().buffered()).use { zip ->
      while (true) {
        val entry = zip.nextEntry ?: break
        val relative = entry.name.removePrefix("$modelFolder/")
        if (relative.isBlank()) continue
        val destination = File(staging, relative).canonicalFile
        require(destination.path.startsWith(stagingRoot)) { "Entrada inválida no modelo offline" }
        if (entry.isDirectory) destination.mkdirs()
        else {
          destination.parentFile?.mkdirs()
          destination.outputStream().buffered().use { output -> zip.copyTo(output) }
        }
        zip.closeEntry()
      }
    }
  }

  private fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
      val buffer = ByteArray(1024 * 1024)
      while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        digest.update(buffer, 0, count)
      }
    }
    return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
  }

  private fun File.readTextOrNull(): String? = runCatching { readText() }.getOrNull()
}
