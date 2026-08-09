package com.edson.metaglassesnotes.audio

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import com.edson.metaglassesnotes.MainActivity
import com.edson.metaglassesnotes.R
import com.edson.metaglassesnotes.notes.LocalNoteRepository
import com.edson.metaglassesnotes.speech.OfflineModelInstaller
import com.edson.metaglassesnotes.speech.SpeechLanguage
import com.edson.metaglassesnotes.speech.SpeechLanguagePreferences
import com.edson.metaglassesnotes.speech.WhisperModelManager
import com.whispercpp.whisper.WhisperContext
import java.io.File
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

class GlassesAudioService : Service() {
  companion object {
    const val ACTION_START_PROBE = "com.edson.metaglassesnotes.action.START_PROBE"
    const val ACTION_START_HANDS_FREE = "com.edson.metaglassesnotes.action.START_HANDS_FREE"
    const val ACTION_STOP = "com.edson.metaglassesnotes.action.STOP"
    private const val CHANNEL_ID = "glasses_audio_capture"
    private const val NOTIFICATION_ID = 1001
    private const val SAMPLE_RATE = 16_000
    private const val MAX_PROBE_MS = 60_000L
    private const val NOTE_SILENCE_MS = 4_000L
    private const val WHISPER_IDLE_TIMEOUT_MS = 5 * 60_000L
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var audioJob: Job? = null
  private lateinit var audioManager: AudioManager
  private lateinit var notes: LocalNoteRepository
  private var selectedDevice: AudioDeviceInfo? = null

  override fun onCreate() {
    super.onCreate()
    audioManager = getSystemService(AudioManager::class.java)
    notes = LocalNoteRepository(this)
    createNotificationChannel()
    AudioCaptureController.update { it.copy(notes = notes.list()) }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> stopAudio("Modo de anotações desativado")
      ACTION_START_PROBE -> startAudio(AudioMode.PROBE)
      ACTION_START_HANDS_FREE -> startAudio(AudioMode.HANDS_FREE)
    }
    return if (AudioCaptureController.state.value.mode == AudioMode.HANDS_FREE) START_STICKY
    else START_NOT_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun startAudio(mode: AudioMode) {
    if (audioJob != null) return
    startForeground(NOTIFICATION_ID, buildNotification("Preparando áudio local"))
    if (!hasAudioPermissions()) {
      finishWithError("Permissões de microfone e Bluetooth não concedidas")
      return
    }

    selectedDevice =
        audioManager.availableCommunicationDevices.firstOrNull {
          it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
              it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }
    val device = selectedDevice
    if (device == null || !audioManager.setCommunicationDevice(device)) {
      finishWithError("Nenhum microfone Bluetooth de comunicação disponível")
      return
    }

    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
    val routeName = device.productName.toString()
    val initialMessage =
        if (mode == AudioMode.HANDS_FREE) "Carregando reconhecimento offline…"
        else "Escutando pelos óculos…"
    AudioCaptureController.update {
      it.copy(
          isRecording = true,
          mode = mode,
          routeName = routeName,
          message = initialMessage,
          partialText = "",
      )
    }
    updateNotification(initialMessage)
    audioJob = scope.launch { captureAudio(mode, routeName) }
  }

  private suspend fun captureAudio(mode: AudioMode, routeName: String) {
    if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED ||
        ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED) {
      finishWithError("Permissão de microfone foi revogada")
      return
    }
    val minimum =
        AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
    if (minimum <= 0) {
      finishWithError("Configuração de áudio não suportada")
      return
    }

    val language = SpeechLanguagePreferences.get(this)
    val whisperModel =
        if (mode == AudioMode.HANDS_FREE) {
          try {
            updateNotification("Baixando modelo de transcrição")
            WhisperModelManager.ensureInstalled(this) { progress ->
              val message = "Preparando Whisper: $progress%"
              AudioCaptureController.update { it.copy(message = message) }
              updateNotification(message)
            }
          } catch (error: Exception) {
            finishWithError("Falha ao preparar Whisper: ${error.message}")
            return
          }
        } else {
          null
        }

    val recorder =
        try {
          AudioRecord.Builder()
              .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
              .setAudioFormat(
                  AudioFormat.Builder()
                      .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                      .setSampleRate(SAMPLE_RATE)
                      .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                      .build()
              )
              .setBufferSizeInBytes(minimum * 2)
              .build()
        } catch (error: Exception) {
          finishWithError("Não foi possível abrir o microfone: ${error.message}")
          return
        }
    recorder.preferredDevice = selectedDevice

    try {
      recorder.startRecording()
      when (mode) {
        AudioMode.PROBE -> captureProbe(recorder, minimum, routeName)
        AudioMode.HANDS_FREE ->
            captureHandsFree(recorder, minimum, routeName, whisperModel!!, language)
        AudioMode.IDLE -> Unit
      }
    } catch (error: Exception) {
      AudioCaptureController.update {
        it.copy(message = "Falha de áudio: ${error.message}", partialText = "")
      }
    } finally {
      runCatching { recorder.stop() }
      recorder.release()
      releaseRoute()
      audioJob = null
      AudioCaptureController.update {
        it.copy(isRecording = false, mode = AudioMode.IDLE, level = 0f, partialText = "")
      }
      stopForeground(STOP_FOREGROUND_REMOVE)
      stopSelf()
    }
  }

  private fun captureProbe(recorder: AudioRecord, minimum: Int, routeName: String) {
    val directory = File(filesDir, "diagnostics").apply { mkdirs() }
    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
    val outputFile = File(directory, "glasses-$stamp.wav")
    val writer = WavWriter(outputFile, SAMPLE_RATE)
    val samples = ShortArray(minimum / 2)
    val detector = VoiceActivityDetector()
    val startedAt = System.currentTimeMillis()
    try {
      while (audioJob != null && System.currentTimeMillis() - startedAt < MAX_PROBE_MS) {
        val count = recorder.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
        if (count <= 0) continue
        writer.write(samples, count)
        updateLevel(samples, count)
        if (detector.process(samples.copyOf(count), count * 1_000L / SAMPLE_RATE)) break
      }
      AudioCaptureController.update {
        it.copy(
            routeName = routeName,
            lastRecordingPath = outputFile.absolutePath,
            message = "Áudio de diagnóstico salvo localmente",
        )
      }
    } finally {
      writer.close()
    }
  }

  private suspend fun captureHandsFree(
      recorder: AudioRecord,
      minimum: Int,
      routeName: String,
      whisperModel: File,
      language: SpeechLanguage,
  ) {
    val modelDirectory =
        OfflineModelInstaller.install(this, language) { progress ->
          val message = "Preparando Vosk (${language.displayName}): $progress%"
          AudioCaptureController.update { it.copy(message = message) }
          updateNotification(message)
        }
    var whisper: WhisperContext? = null
    var lastWhisperUseAt = 0L
    try {
      Model(modelDirectory.absolutePath).use { model ->
        Recognizer(model, SAMPLE_RATE.toFloat(), language.commandGrammar).use { commandRecognizer ->
          Recognizer(model, SAMPLE_RATE.toFloat()).use { noteRecognizer ->
        val samples = ShortArray(minimum / 2)
        var waitingForWake = true
        var noteDetector = VoiceActivityDetector(silenceTimeoutMs = NOTE_SILENCE_MS)
        var noteAudio = ShortAudioBuffer()
        var latestText = ""
        var lastWakeDiagnostic = ""
        setWaitingState(routeName, language)

        while (audioJob != null) {
          val count = recorder.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
          if (count <= 0) continue
          updateLevel(samples, count)
          val activeRecognizer = if (waitingForWake) commandRecognizer else noteRecognizer
          val complete = activeRecognizer.acceptWaveForm(samples, count)
          val recognized =
              extractText(if (complete) activeRecognizer.result else activeRecognizer.partialResult)
          if (recognized.isNotBlank()) latestText = recognized

          if (waitingForWake) {
            if (whisper != null &&
                SystemClock.elapsedRealtime() - lastWhisperUseAt >= WHISPER_IDLE_TIMEOUT_MS) {
              whisper?.release()
              whisper = null
              Log.d("LibWhisper", "Modelo liberado após cinco minutos sem uso")
            }
            val normalized = normalize(latestText)
            if (recognized.isNotBlank() && recognized != lastWakeDiagnostic) {
              Log.i("WakeRecognizer", "Candidato: $recognized")
              lastWakeDiagnostic = recognized
            }
            when {
              matchesPhrase(normalized, language.stopServicePhrases) -> {
                AudioCaptureController.update { it.copy(message = "Encerrando modo de anotações") }
                break
              }
              matchesPhrase(normalized, language.wakePhrases) -> {
                waitingForWake = false
                latestText = ""
                lastWakeDiagnostic = ""
                noteDetector = VoiceActivityDetector(silenceTimeoutMs = NOTE_SILENCE_MS)
                noteAudio = ShortAudioBuffer()
                commandRecognizer.reset()
                noteRecognizer.reset()
                playBluetoothTone(success = true)
                AudioCaptureController.update {
                  it.copy(message = language.speakMessage, partialText = "")
                }
                updateNotification("Ouvindo a nova anotação")
              }
              complete -> {
                latestText = ""
                lastWakeDiagnostic = ""
                commandRecognizer.reset()
              }
            }
          } else {
            noteAudio.append(samples, count)
            AudioCaptureController.update { it.copy(partialText = latestText) }
            val endPhraseDetected = endsWithPhrase(latestText, language.endPhrases)
            val shouldFinish =
                noteDetector.process(samples.copyOf(count), count * 1_000L / SAMPLE_RATE)
            if (endPhraseDetected || shouldFinish) {
              AudioCaptureController.update {
                it.copy(message = "Transcrevendo localmente com Whisper…", partialText = "")
              }
              updateNotification("Transcrevendo a anotação")
              val activeWhisper =
                  whisper
                      ?: WhisperContext.createContextFromFile(whisperModel.absolutePath).also {
                        whisper = it
                      }
              val finalText =
                  removeNoteEndPhrase(
                      activeWhisper.transcribeData(
                          noteAudio.toFloatArray(),
                          language.whisperCode,
                          false,
                      ),
                      language,
                  )
              lastWhisperUseAt = SystemClock.elapsedRealtime()
              handleNote(finalText, language)
              noteRecognizer.reset()
              commandRecognizer.reset()
              latestText = ""
              waitingForWake = true
              setWaitingState(routeName, language)
            }
          }
        }
      }
      }
      }
    } finally {
      whisper?.release()
    }
  }

  private fun handleNote(text: String, language: SpeechLanguage) {
    val normalized = normalize(text)
    if (text.isBlank()) {
      playBluetoothTone(success = false)
      AudioCaptureController.update { it.copy(message = "Não entendi a anotação", partialText = "") }
      return
    }
    if (endsWithPhrase(normalized, language.cancelPhrases)) {
      playBluetoothTone(success = false)
      AudioCaptureController.update { it.copy(message = "Anotação cancelada", partialText = "") }
      return
    }
    val note = notes.save(text)
    playBluetoothTone(success = true)
    AudioCaptureController.update {
      it.copy(
          message = "Anotação salva: ${note.text}",
          partialText = "",
          notes = notes.list(),
      )
    }
  }

  private fun removeNoteEndPhrase(text: String, language: SpeechLanguage): String {
    val normalized = normalize(text)
    val ending = language.endPhrases.map(::normalize).firstOrNull(normalized::endsWith)
        ?: return text.trim()
    val wordsToRemove = ending.split(' ').size
    return text.trim().split(Regex("\\s+")).dropLast(wordsToRemove).joinToString(" ").trim()
  }

  private fun setWaitingState(routeName: String, language: SpeechLanguage) {
    val message = language.waitingMessage
    AudioCaptureController.update {
      it.copy(routeName = routeName, message = message, partialText = "")
    }
    updateNotification(message)
  }

  private fun extractText(json: String): String =
      runCatching {
            val value = JSONObject(json)
            value.optString("text").ifBlank { value.optString("partial") }
          }
          .getOrDefault("")

  private fun matchesPhrase(normalizedText: String, phrases: List<String>): Boolean =
      phrases.map(::normalize).any(normalizedText::contains)

  private fun endsWithPhrase(text: String, phrases: List<String>): Boolean {
    val normalizedText = normalize(text)
    return phrases.map(::normalize).any(normalizedText::endsWith)
  }

  private fun normalize(text: String): String =
      Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
          .replace("\\p{Mn}+".toRegex(), "")
          .replace("[^\\p{L}\\p{N} ]".toRegex(), " ")
          .replace("\\s+".toRegex(), " ")
          .trim()

  private fun updateLevel(samples: ShortArray, count: Int) {
    val rms =
        sqrt(samples.take(count).fold(0.0) { total, value -> total + value.toDouble() * value } / count)
    AudioCaptureController.update {
      it.copy(level = (rms / 5_000.0).coerceIn(0.0, 1.0).toFloat())
    }
  }

  private fun playBluetoothTone(success: Boolean) {
    val durationMs = if (success) 180 else 280
    val tone =
        if (success) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_NACK
    val generator = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80)
    try {
      generator.startTone(tone, durationMs)
      Thread.sleep(durationMs.toLong() + 40L)
      generator.stopTone()
    } finally {
      generator.release()
    }
  }

  private fun hasAudioPermissions(): Boolean =
      ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
          PackageManager.PERMISSION_GRANTED &&
          ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) ==
              PackageManager.PERMISSION_GRANTED

  private fun stopAudio(message: String) {
    audioJob?.cancel()
    audioJob = null
    AudioCaptureController.update {
      it.copy(isRecording = false, mode = AudioMode.IDLE, level = 0f, message = message)
    }
    releaseRoute()
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun finishWithError(message: String) {
    AudioCaptureController.update {
      it.copy(isRecording = false, mode = AudioMode.IDLE, level = 0f, message = message)
    }
    releaseRoute()
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun releaseRoute() {
    selectedDevice?.let { device ->
      if (audioManager.communicationDevice?.id == device.id) audioManager.clearCommunicationDevice()
    }
    selectedDevice = null
    audioManager.mode = AudioManager.MODE_NORMAL
  }

  private fun createNotificationChannel() {
    getSystemService(NotificationManager::class.java)
        .createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Modo de anotações",
                NotificationManager.IMPORTANCE_LOW,
            )
        )
  }

  private fun updateNotification(text: String) {
    getSystemService(NotificationManager::class.java)
        .notify(NOTIFICATION_ID, buildNotification(text))
  }

  private fun buildNotification(text: String) =
      NotificationCompat.Builder(this, CHANNEL_ID)
          .setSmallIcon(android.R.drawable.ic_btn_speak_now)
          .setContentTitle(getString(R.string.app_name))
          .setContentText(text)
          .setOngoing(true)
          .setContentIntent(
              PendingIntent.getActivity(
                  this,
                  0,
                  Intent(this, MainActivity::class.java),
                  PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
              )
          )
          .build()

  override fun onDestroy() {
    audioJob?.cancel()
    releaseRoute()
    scope.cancel()
    super.onDestroy()
  }
}
