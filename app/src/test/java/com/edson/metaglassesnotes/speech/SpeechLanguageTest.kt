package com.edson.metaglassesnotes.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechLanguageTest {
  @Test
  fun supportedLanguagesHaveUniqueCodesAndModelFolders() {
    assertEquals(SpeechLanguage.entries.size, SpeechLanguage.entries.map { it.code }.toSet().size)
    assertEquals(
        SpeechLanguage.entries.size,
        SpeechLanguage.entries.map { it.voskModelFolder }.toSet().size,
    )
  }

  @Test
  fun everyLanguageProvidesConstrainedCommands() {
    SpeechLanguage.entries.forEach { language ->
      assertTrue(language.wakePhrases.isNotEmpty())
      assertTrue(language.endPhrases.isNotEmpty())
      assertTrue(language.stopServicePhrases.isNotEmpty())
      assertTrue(language.cancelPhrases.isNotEmpty())
      assertTrue(language.commandGrammar.startsWith("["))
      assertTrue(language.commandGrammar.endsWith("]"))
      assertTrue(language.commandGrammar.contains("\"[unk]\""))
      assertFalse(language.wakePhrases.any { it.isBlank() })
    }
  }

  @Test
  fun unknownPreferenceFallsBackToPortuguese() {
    assertEquals(SpeechLanguage.PORTUGUESE, SpeechLanguage.fromCode("unknown"))
  }
}
