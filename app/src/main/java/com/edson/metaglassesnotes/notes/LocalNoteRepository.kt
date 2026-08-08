package com.edson.metaglassesnotes.notes

import android.content.Context
import java.io.File

class LocalNoteRepository(context: Context) {
  private val directory = File(context.filesDir, "notes").apply { mkdirs() }

  fun save(text: String): LocalNote {
    val id = System.currentTimeMillis()
    File(directory, "$id.txt").writeText(text.trim())
    return LocalNote(id, text.trim())
  }

  fun list(): List<LocalNote> =
      directory
          .listFiles { file -> file.extension == "txt" }
          .orEmpty()
          .sortedByDescending { it.nameWithoutExtension.toLongOrNull() ?: 0L }
          .mapNotNull { file ->
            val id = file.nameWithoutExtension.toLongOrNull() ?: return@mapNotNull null
            LocalNote(id, file.readText())
          }

  fun delete(ids: Set<Long>) {
    ids.forEach { id -> File(directory, "$id.txt").delete() }
  }
}
