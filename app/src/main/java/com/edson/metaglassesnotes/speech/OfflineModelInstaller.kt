package com.edson.metaglassesnotes.speech

import android.content.Context
import java.io.File
import java.util.zip.ZipInputStream

object OfflineModelInstaller {
  private const val ASSET_NAME = "vosk-model-small-pt-0.3.zip"
  private const val MODEL_FOLDER = "vosk-model-small-pt-0.3"
  private const val READY_MARKER = ".ready"

  fun install(context: Context): File {
    val modelsRoot = File(context.filesDir, "models").apply { mkdirs() }
    val modelDirectory = File(modelsRoot, MODEL_FOLDER)
    if (File(modelDirectory, READY_MARKER).isFile) return modelDirectory

    val staging = File(modelsRoot, "$MODEL_FOLDER-staging")
    staging.deleteRecursively()
    staging.mkdirs()
    context.assets.open(ASSET_NAME).use { source ->
      ZipInputStream(source.buffered()).use { zip ->
        while (true) {
          val entry = zip.nextEntry ?: break
          val relative = entry.name.removePrefix("$MODEL_FOLDER/")
          if (relative.isBlank()) continue
          val destination = File(staging, relative).canonicalFile
          require(destination.path.startsWith(staging.canonicalPath + File.separator)) {
            "Entrada inválida no modelo offline"
          }
          if (entry.isDirectory) destination.mkdirs()
          else {
            destination.parentFile?.mkdirs()
            destination.outputStream().buffered().use { output -> zip.copyTo(output) }
          }
          zip.closeEntry()
        }
      }
    }
    modelDirectory.deleteRecursively()
    check(staging.renameTo(modelDirectory)) { "Não foi possível instalar o modelo offline" }
    File(modelDirectory, READY_MARKER).writeText("vosk-model-small-pt-0.3")
    return modelDirectory
  }
}

