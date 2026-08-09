package com.edson.metaglassesnotes

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.edson.metaglassesnotes.audio.AudioCaptureController
import com.edson.metaglassesnotes.audio.AudioMode
import com.edson.metaglassesnotes.audio.GlassesAudioService
import com.edson.metaglassesnotes.notes.LocalNote
import com.edson.metaglassesnotes.notes.LocalNoteRepository
import com.edson.metaglassesnotes.speech.SpeechLanguage
import com.edson.metaglassesnotes.speech.SpeechLanguagePreferences
import java.text.DateFormat
import java.util.Date

class MainActivity : ComponentActivity() {
  private var mediaPlayer: MediaPlayer? = null
  private var pendingAction = GlassesAudioService.ACTION_START_HANDS_FREE
  private val permissionLauncher =
      registerForActivityResult(RequestMultiplePermissions()) { permissions ->
        if (permissions[Manifest.permission.RECORD_AUDIO] == true &&
            permissions[Manifest.permission.BLUETOOTH_CONNECT] == true) {
          startAudio(pendingAction)
        }
      }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    AudioCaptureController.update { it.copy(notes = LocalNoteRepository(this).list()) }
    var selectedLanguage by mutableStateOf(SpeechLanguagePreferences.get(this))
    setContent {
      MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
          NotesScreen(
              startHandsFree = {
                requestPermissionsAndStart(GlassesAudioService.ACTION_START_HANDS_FREE)
              },
              startProbe = { requestPermissionsAndStart(GlassesAudioService.ACTION_START_PROBE) },
              stop = ::stopAudio,
              play = ::playLastRecording,
              deleteNotes = ::deleteNotes,
              shareNotes = ::shareNotes,
              selectedLanguage = selectedLanguage,
              selectLanguage = { language ->
                SpeechLanguagePreferences.set(this, language)
                selectedLanguage = language
              },
          )
        }
      }
    }
  }

  private fun requestPermissionsAndStart(action: String) {
    pendingAction = action
    val permissions =
        buildList {
          add(Manifest.permission.RECORD_AUDIO)
          add(Manifest.permission.BLUETOOTH_CONNECT)
          if (android.os.Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
    if (permissions.take(2).all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
      startAudio(action)
    } else {
      permissionLauncher.launch(permissions.toTypedArray())
    }
  }

  private fun startAudio(action: String) {
    ContextCompat.startForegroundService(
        this,
        Intent(this, GlassesAudioService::class.java).setAction(action),
    )
  }

  private fun stopAudio() {
    startService(
        Intent(this, GlassesAudioService::class.java).setAction(GlassesAudioService.ACTION_STOP)
    )
  }

  private fun playLastRecording() {
    val path = AudioCaptureController.state.value.lastRecordingPath ?: return
    mediaPlayer?.release()
    mediaPlayer = MediaPlayer().apply { setDataSource(path); prepare(); start() }
  }

  private fun deleteNotes(selected: List<LocalNote>) {
    val repository = LocalNoteRepository(this)
    repository.delete(selected.mapTo(mutableSetOf()) { it.id })
    AudioCaptureController.update { it.copy(notes = repository.list()) }
  }

  private fun shareNotes(selected: List<LocalNote>) {
    if (selected.isEmpty()) return
    val text = selected.joinToString(separator = "\n\n") { it.text.trim() }
    val intent =
        Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "Anotações dos Meta Glasses")
            .putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(intent, "Compartilhar anotações com…"))
  }

  override fun onDestroy() {
    mediaPlayer?.release()
    mediaPlayer = null
    super.onDestroy()
  }
}

@Composable
private fun NotesScreen(
    startHandsFree: () -> Unit,
    startProbe: () -> Unit,
    stop: () -> Unit,
    play: () -> Unit,
    deleteNotes: (List<LocalNote>) -> Unit,
    shareNotes: (List<LocalNote>) -> Unit,
    selectedLanguage: SpeechLanguage,
    selectLanguage: (SpeechLanguage) -> Unit,
) {
  val state by AudioCaptureController.state.collectAsStateWithLifecycle()
  var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
  var confirmDelete by remember { mutableStateOf(false) }
  val availableIds = state.notes.mapTo(mutableSetOf()) { it.id }
  val selectedNotes = state.notes.filter { it.id in selectedIds }
  val allSelected = state.notes.isNotEmpty() && availableIds.all(selectedIds::contains)

  if (confirmDelete) {
    AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Excluir anotações?") },
        text = { Text("${selectedNotes.size} anotação(ões) será(ão) excluída(s) permanentemente.") },
        confirmButton = {
          Button(
              onClick = {
                deleteNotes(selectedNotes)
                selectedIds = emptySet()
                confirmDelete = false
              }
          ) {
            Text("Excluir")
          }
        },
        dismissButton = {
          OutlinedButton(onClick = { confirmDelete = false }) { Text("Cancelar") }
        },
    )
  }

  LazyColumn(
      modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Spacer(Modifier.height(32.dp))
      Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
      Text("Anotações privadas pelos seus óculos", style = MaterialTheme.typography.titleMedium)
    }
    item {
      Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Idioma da fala", style = MaterialTheme.typography.titleMedium)
          Text(
              "O idioma selecionado define o modelo do gatilho e da transcrição.",
              style = MaterialTheme.typography.bodySmall,
          )
          SpeechLanguage.entries.forEach { language ->
            OutlinedButton(
                onClick = { selectLanguage(language) },
                enabled = state.mode == AudioMode.IDLE,
                modifier = Modifier.fillMaxWidth(),
            ) {
              val marker = if (language == selectedLanguage) "✓ " else ""
              Text("$marker${language.displayName}")
            }
          }
        }
      }
    }
    item {
      Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Entrada: ${state.routeName}", style = MaterialTheme.typography.labelLarge)
          Text(state.message)
          if (state.partialText.isNotBlank()) {
            Text("Entendido: ${state.partialText}", style = MaterialTheme.typography.bodyMedium)
          }
          LinearProgressIndicator(progress = { state.level }, modifier = Modifier.fillMaxWidth())
        }
      }
    }
    item {
      if (state.mode == AudioMode.IDLE) {
        Button(onClick = startHandsFree, modifier = Modifier.fillMaxWidth()) {
          Text("Ativar modo de anotações")
        }
      } else {
        Button(onClick = stop, modifier = Modifier.fillMaxWidth()) {
          Text("Desativar modo de anotações")
        }
      }
    }
    item {
      Text(
          "Com o modo ativo, diga “${selectedLanguage.primaryWakePhrase}”, aguarde o sinal e fale. O áudio é processado localmente e descartado.",
          style = MaterialTheme.typography.bodySmall,
      )
    }
    item {
      Text("Diagnóstico", style = MaterialTheme.typography.titleMedium)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = startProbe,
            enabled = state.mode == AudioMode.IDLE,
            modifier = Modifier.weight(1f),
        ) {
          Text("Gravar teste")
        }
        OutlinedButton(
            onClick = play,
            enabled = state.mode == AudioMode.IDLE && state.lastRecordingPath != null,
            modifier = Modifier.weight(1f),
        ) {
          Text("Reproduzir")
        }
      }
    }
    item { Text("Anotações", style = MaterialTheme.typography.titleLarge) }
    if (state.notes.isEmpty()) {
      item { Text("Nenhuma anotação criada ainda.") }
    } else {
      item {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Checkbox(
              checked = allSelected,
              onCheckedChange = { checked ->
                selectedIds = if (checked) availableIds else emptySet()
              },
          )
          Text("Selecionar todas", modifier = Modifier.weight(1f))
        }
      }
      if (selectedNotes.isNotEmpty()) {
        item {
          Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.weight(1f)) {
              Text("Excluir (${selectedNotes.size})")
            }
            Button(onClick = { shareNotes(selectedNotes) }, modifier = Modifier.weight(1f)) {
              Text("Compartilhar")
            }
          }
        }
      }
      items(state.notes, key = { it.id }) { note ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Checkbox(
              checked = note.id in selectedIds,
              onCheckedChange = { checked ->
                selectedIds = if (checked) selectedIds + note.id else selectedIds - note.id
              },
          )
          Card(modifier = Modifier.weight(1f)) {
            Column(Modifier.padding(16.dp)) {
              Text(note.text, style = MaterialTheme.typography.bodyLarge)
              Text(
                  DateFormat.getDateTimeInstance().format(Date(note.id)),
                  style = MaterialTheme.typography.bodySmall,
              )
            }
          }
        }
      }
    }
    item { Spacer(Modifier.height(32.dp)) }
  }
}
