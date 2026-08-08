package com.edson.metaglassesnotes.audio

import com.edson.metaglassesnotes.notes.LocalNote

enum class AudioMode { IDLE, PROBE, HANDS_FREE }

data class AudioCaptureState(
    val isRecording: Boolean = false,
    val mode: AudioMode = AudioMode.IDLE,
    val routeName: String = "Nenhuma entrada Bluetooth selecionada",
    val level: Float = 0f,
    val lastRecordingPath: String? = null,
    val message: String = "Pronto para verificar o microfone dos óculos",
    val partialText: String = "",
    val notes: List<LocalNote> = emptyList(),
)
