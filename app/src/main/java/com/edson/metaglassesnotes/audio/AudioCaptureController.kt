package com.edson.metaglassesnotes.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object AudioCaptureController {
  private val mutableState = MutableStateFlow(AudioCaptureState())
  val state = mutableState.asStateFlow()

  fun update(transform: (AudioCaptureState) -> AudioCaptureState) = mutableState.update(transform)
}

