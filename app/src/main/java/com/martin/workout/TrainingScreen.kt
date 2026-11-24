package com.martin.workout

import android.content.Context
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TrainingScreen(dao: WorkoutDao, sessionId: Long, back: () -> Unit) {
    val session by remember { dao.session(sessionId) }.collectAsState(initial = null)
    val overrides by remember { dao.overrides() }.collectAsState(initial = emptyList())
    val logged by remember { dao.setsFor(sessionId) }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var restEndsAt by remember { mutableStateOf<Long?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }

    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val current = session ?: return
    val slots = effectiveSlots(current.workout, overrides)

    AppScaffold(
        title = "Workout ${current.workout}",
        onBack = back,
        bottomBar = { RestTimerBar(restEndsAt) { restEndsAt = it } },
    ) { pad ->
        LazyColumn(
            contentPadding = pad,
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(slots, key = { it.id }) { slot ->
                val index = slots.indexOf(slot)
                val inSuperset = slot.supersetWithNext || slots.getOrNull(index - 1)?.supersetWithNext == true
                ExerciseCard(
                    dao = dao,
                    sessionId = sessionId,
                    slot = slot,
                    inSuperset = inSuperset,
                    logged = logged.filter { it.slot == slot.id },
                    onSetLogged = { restEndsAt = System.currentTimeMillis() + REST_SECONDS * 1000L },
                )
            }
            item {
                Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { scope.launch { dao.finish(sessionId, System.currentTimeMillis()); back() } },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Finish workout (${logged.size} sets)") }
                    OutlinedButton(onClick = { confirmDiscard = true }, Modifier.fillMaxWidth()) { Text("Discard workout") }
                }
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard this workout?") },
            text = { Text("All ${logged.size} logged sets of this session will be deleted.") },
            confirmButton = {
                TextButton(onClick = { scope.launch { dao.deleteSession(sessionId); back() } }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ExerciseCard(
    dao: WorkoutDao,
    sessionId: Long,
    slot: Slot,
    inSuperset: Boolean,
    logged: List<SetLog>,
    onSetLogged: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var previous by remember(slot.exercise) { mutableStateOf<List<SetLog>>(emptyList()) }
    LaunchedEffect(slot.exercise) { previous = dao.previousSets(slot.exercise, sessionId) }
    var showTips by remember { mutableStateOf(false) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(slot.exercise, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "${slot.sets} × ${slot.repMin}-${slot.repMax}" + if (inSuperset) "  ·  SUPERSET" else "",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (previous.isNotEmpty()) {
                Text("Last time: ${formatSets(previous)}", style = MaterialTheme.typography.bodySmall)
                if (shouldAddWeight(previous.map { it.reps }, slot.sets, slot.repMax)) {
                    Text(
                        "You hit ${slot.repMax} reps on every set last time - add weight.",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (slot.tips.isNotEmpty()) {
                TextButton(onClick = { showTips = !showTips }) { Text(if (showTips) "Hide tips" else "Tips") }
                if (showTips) slot.tips.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            }
            for (i in 0 until slot.sets) {
                val prev = previous.getOrNull(i) ?: previous.lastOrNull()
                SetRow(
                    index = i,
                    repRange = "${slot.repMin}-${slot.repMax}",
                    logged = logged.firstOrNull { it.setIndex == i },
                    prefillWeight = prev?.let { formatWeight(it.weightKg) } ?: "",
                    prefillReps = prev?.reps?.toString() ?: "",
                    onLog = { weight, reps ->
                        scope.launch {
                            dao.insertSet(SetLog(sessionId = sessionId, slot = slot.id, exercise = slot.exercise, setIndex = i, weightKg = weight, reps = reps))
                            onSetLogged()
                        }
                    },
                    onUnlog = { id -> scope.launch { dao.deleteSet(id) } },
                )
            }
        }
    }
}

@Composable
private fun SetRow(
    index: Int,
    repRange: String,
    logged: SetLog?,
    prefillWeight: String,
    prefillReps: String,
    onLog: (Double, Int) -> Unit,
    onUnlog: (Long) -> Unit,
) {
    var weight by remember(logged, prefillWeight) { mutableStateOf(logged?.let { formatWeight(it.weightKg) } ?: prefillWeight) }
    var reps by remember(logged, prefillReps) { mutableStateOf(logged?.reps?.toString() ?: prefillReps) }
    var showErrors by remember { mutableStateOf(false) }
    val weightValue = parseWeight(weight)
    val repsValue = parseReps(reps)

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${index + 1}", Modifier.width(20.dp), fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = weight,
            onValueChange = { weight = it },
            label = { Text("kg") },
            enabled = logged == null,
            isError = showErrors && weightValue == null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.width(100.dp),
        )
        OutlinedTextField(
            value = reps,
            onValueChange = { reps = it },
            label = { Text("reps") },
            placeholder = { Text(repRange) },
            enabled = logged == null,
            isError = showErrors && repsValue == null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(90.dp),
        )
        Checkbox(
            checked = logged != null,
            onCheckedChange = { checked ->
                if (!checked) {
                    logged?.let { onUnlog(it.id) }
                } else if (weightValue != null && repsValue != null) {
                    showErrors = false
                    onLog(weightValue, repsValue)
                } else {
                    showErrors = true
                }
            },
        )
    }
}

@Composable
private fun RestTimerBar(endsAt: Long?, onChange: (Long?) -> Unit) {
    if (endsAt == null) return
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endsAt) {
        while (true) {
            now = System.currentTimeMillis()
            if (now >= endsAt) {
                restOverAlert(context)
                onChange(null)
                break
            }
            delay(200)
        }
    }
    val left = ((endsAt - now).coerceAtLeast(0) + 999) / 1000
    Surface(tonalElevation = 6.dp, color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Rest %d:%02d".format(left / 60, left % 60), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { onChange(endsAt - 15_000) }) { Text("-15s") }
            TextButton(onClick = { onChange(endsAt + 15_000) }) { Text("+15s") }
            TextButton(onClick = { onChange(null) }) { Text("Skip") }
        }
    }
}

private fun restOverAlert(context: Context) {
    val vibrator = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }
    vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), -1))
    RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
}
