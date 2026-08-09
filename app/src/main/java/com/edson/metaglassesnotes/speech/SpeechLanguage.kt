package com.edson.metaglassesnotes.speech

import android.content.Context

enum class SpeechLanguage(
    val code: String,
    val displayName: String,
    val whisperCode: String,
    val voskModelFolder: String,
    val bundledAsset: String?,
    val modelUrl: String?,
    val modelSha256: String?,
    val wakePhrases: List<String>,
    val endPhrases: List<String>,
    val stopServicePhrases: List<String>,
    val cancelPhrases: List<String>,
    val waitingMessage: String,
    val speakMessage: String,
) {
  PORTUGUESE(
      code = "pt-BR",
      displayName = "Português (Brasil)",
      whisperCode = "pt",
      voskModelFolder = "vosk-model-small-pt-0.3",
      bundledAsset = "vosk-model-small-pt-0.3.zip",
      modelUrl = null,
      modelSha256 = null,
      wakePhrases =
          listOf(
              "nova anotação",
              "nova notação",
              "nova nota",
              "ova anotação",
              "ova notação",
              "ova nota",
              "anote para mim",
              "criar anotação",
              "fazer anotação",
          ),
      endPhrases = listOf("fim da anotação", "fim da nota", "encerrar anotação"),
      stopServicePhrases = listOf("encerrar anotações"),
      cancelPhrases = listOf("cancelar"),
      waitingMessage = "Aguardando “Nova anotação”",
      speakMessage = "Fale a anotação",
  ),
  ENGLISH(
      code = "en-US",
      displayName = "English (US)",
      whisperCode = "en",
      voskModelFolder = "vosk-model-small-en-us-0.15",
      bundledAsset = null,
      modelUrl =
          "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
      modelSha256 = "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498",
      wakePhrases = listOf("new note", "take a note", "create a note", "make a note"),
      endPhrases = listOf("end note", "finish note", "save note"),
      stopServicePhrases = listOf("stop notes", "stop note mode"),
      cancelPhrases = listOf("cancel"),
      waitingMessage = "Waiting for “New note”",
      speakMessage = "Speak your note",
  ),
  SPANISH(
      code = "es-ES",
      displayName = "Español",
      whisperCode = "es",
      voskModelFolder = "vosk-model-small-es-0.42",
      bundledAsset = null,
      modelUrl = "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip",
      modelSha256 = "09b239888f633ef2f0b4e09736e3d9936acfd810bc65d53fad45261762c6511f",
      wakePhrases = listOf("nueva nota", "anota para mí", "crear una nota", "hacer una nota"),
      endPhrases = listOf("fin de la nota", "terminar nota", "guardar nota"),
      stopServicePhrases = listOf("cerrar notas", "detener notas"),
      cancelPhrases = listOf("cancelar"),
      waitingMessage = "Esperando “Nueva nota”",
      speakMessage = "Di tu nota",
  );

  val commandGrammar: String
    get() =
        (wakePhrases + endPhrases + stopServicePhrases + cancelPhrases + "[unk]")
            .joinToString(prefix = "[", postfix = "]") { phrase ->
              "\"${phrase.replace("\\", "\\\\").replace("\"", "\\\"")}\""
            }

  val primaryWakePhrase: String
    get() = wakePhrases.first()

  companion object {
    fun fromCode(code: String?): SpeechLanguage = entries.firstOrNull { it.code == code } ?: PORTUGUESE
  }
}

object SpeechLanguagePreferences {
  private const val PREFERENCES = "speech_language"
  private const val KEY_LANGUAGE = "selected_language"

  fun get(context: Context): SpeechLanguage =
      SpeechLanguage.fromCode(
          context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
              .getString(KEY_LANGUAGE, SpeechLanguage.PORTUGUESE.code)
      )

  fun set(context: Context, language: SpeechLanguage) {
    context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_LANGUAGE, language.code)
        .apply()
  }
}
