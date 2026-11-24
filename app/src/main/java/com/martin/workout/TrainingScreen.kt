package com.martin.workout

import android.content.Context
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TrainingScreen(dao: WorkoutDao, sessionId: Long, back: () -> Unit) {
    val session by remember { dao.session(sessionId) }.collectAsState(initial = null)
    val plan = rememberPlan(dao)
    val logged by remember { dao.setsFor(sessionId) }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var rest by remember { mutableStateOf<Pair<Long, Long>?>(null) } // endsAt to total millis
    var confirmDiscard by remember { mutableStateOf(false) }
    var summary by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }

    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val current = session ?: return
    if (plan == null) return
    val slots = plan.workoutNamed(current.workout)?.let { plan.exercisesOf(it.id) }.orEmpty()
    val totalSets = slots.sumOf { it.sets }

    AppScaffold(
        title = "Workout ${current.workout}",
        subtitle = "${formatDuration(now - current.startedAt)} · ${logged.size}/$totalSets sets",
        onBack = back,
        actions = {
            TextButton(onClick = { summary = true }) { Text("Finish", fontWeight = FontWeight.Bold) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Menu") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("Discard workout") }, leadingIcon = { Icon(Icons.Default.Delete, null) },
                        onClick = { menu = false; confirmDiscard = true })
                }
            }
        },
        bottomBar = { RestTimerBar(rest) { rest = it } },
    ) { pad ->
        Column(Modifier.padding(pad)) {
            LinearProgressIndicator(
                progress = { if (totalSets == 0) 0f else logged.size / totalSets.toFloat() },
                modifier = Modifier.fillMaxWidth().height(4.dp), color = Done, trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(slots, key = { _, s -> s.key }) { index, slot ->
                    val inSuperset = slot.supersetWithNext || slots.getOrNull(index - 1)?.supersetWithNext == true
                    ExerciseCard(
                        dao = dao,
                        sessionId = sessionId,
                        number = index + 1,
                        slot = slot,
                        inSuperset = inSuperset,
                        logged = logged.filter { it.slot == slot.key },
                        // In a superset, the first exercise flows straight into the second without rest.
                        onSetLogged = { if (!slot.supersetWithNext) rest = System.currentTimeMillis() + REST_SECONDS * 1000L to REST_SECONDS * 1000L },
                    )
                }
                item {
                    Button(
                        onClick = { summary = true },
                        modifier = Modifier.fillMaxWidth().height(52.dp).padding(top = 4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Done),
                    ) { Icon(Icons.Default.Flag, null); Text("  Finish workout", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }

    if (summary) {
        val unfinished = totalSets - logged.size
        AlertDialog(
            onDismissRequest = { summary = false },
            icon = { Icon(Icons.Default.EmojiEvents, null, tint = Brand) },
            title = { Text(if (unfinished == 0) "Great work!" else "Finish workout?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SummaryLine("Duration", formatDuration(now - current.startedAt))
                    SummaryLine("Sets", "${logged.size} of $totalSets")
                    SummaryLine("Volume", "${formatWeight(Math.round(volumeKg(logged)).toDouble())} kg")
                    if (unfinished > 0) Text("$unfinished sets not logged - they will be skipped.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = { scope.launch { dao.finish(sessionId, System.currentTimeMillis()); back() } }, colors = ButtonDefaults.buttonColors(containerColor = Done)) { Text("Save workout") }
            },
            dismissButton = { TextButton(onClick = { summary = false }) { Text("Keep training") } },
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard this workout?") },
            text = { Text("All ${logged.size} logged sets of this session will be deleted.") },
            confirmButton = { TextButton(onClick = { scope.launch { dao.deleteSession(sessionId); back() } }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ExerciseCard(
    dao: WorkoutDao,
    sessionId: Long,
    number: Int,
    slot: PlanExercise,
    inSuperset: Boolean,
    logged: List<SetLog>,
    onSetLogged: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var previous by remember(slot.exercise) { mutableStateOf<List<SetLog>>(emptyList()) }
    LaunchedEffect(slot.exercise) { previous = dao.previousSets(slot.exercise, sessionId) }
    var showTips by remember { mutableStateOf(false) }
    val entry = rememberLibrary()?.get(slot.libraryId)
    val complete = logged.size >= slot.sets

    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(if (complete) Done else MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    if (complete) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    else Text("$number", fontWeight = FontWeight.Bold, color = Brand)
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(slot.exercise, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "${slot.sets} sets × ${slot.repMin}-${slot.repMax} reps",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExercisePicture(slot.libraryId, Modifier.padding(start = 8.dp).size(44.dp).clickable { showTips = !showTips }, animate = false)
                if (slot.tipList.isNotEmpty() || entry != null) {
                    IconButton(onClick = { showTips = !showTips }) {
                        Icon(if (showTips) Icons.Default.Lightbulb else LightbulbOutlined, "Tips", tint = Brand)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (inSuperset) Chip("Superset", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                if (previous.isNotEmpty() && shouldAddWeight(previous.map { it.reps }, slot.sets, slot.repMax)) {
                    Chip("↑ Add weight", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            if (showTips) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (entry != null) ExercisePicture(slot.libraryId, Modifier.fillMaxWidth().height(200.dp))
                        slot.tipList.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                        if (entry != null) {
                            Text("How to", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                            entry.steps.forEachIndexed { i, s -> Text("${i + 1}. $s", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                HeaderCell("SET", Modifier.width(32.dp))
                HeaderCell("PREVIOUS", Modifier.weight(1f))
                HeaderCell("KG", Modifier.width(84.dp))
                HeaderCell("REPS", Modifier.width(68.dp))
                Spacer(Modifier.width(48.dp))
            }
            for (i in 0 until slot.sets) {
                val prev = previous.getOrNull(i) ?: previous.lastOrNull()
                SetRow(
                    index = i,
                    repRange = "${slot.repMin}-${slot.repMax}",
                    logged = logged.firstOrNull { it.setIndex == i },
                    previous = prev,
                    onLog = { weight, reps ->
                        scope.launch {
                            dao.insertSet(SetLog(sessionId = sessionId, slot = slot.key, exercise = slot.exercise, setIndex = i, weightKg = weight, reps = reps))
                            onSetLogged()
                        }
                    },
                    onUnlog = { id -> scope.launch { dao.deleteSet(id) } },
                )
            }
        }
    }
}

private val LightbulbOutlined get() = androidx.compose.material.icons.Icons.Outlined.Lightbulb

@Composable
private fun Chip(text: String, bg: Color, fg: Color) {
    Surface(color = bg, shape = CircleShape) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 3.dp), color = fg, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HeaderCell(text: String, modifier: Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
}

@Composable
private fun SetRow(
    index: Int,
    repRange: String,
    logged: SetLog?,
    previous: SetLog?,
    onLog: (Double, Int) -> Unit,
    onUnlog: (Long) -> Unit,
) {
    val prefillWeight = previous?.let { formatWeight(it.weightKg) } ?: ""
    val prefillReps = previous?.reps?.toString() ?: ""
    var weight by remember(logged, prefillWeight) { mutableStateOf(logged?.let { formatWeight(it.weightKg) } ?: prefillWeight) }
    var reps by remember(logged, prefillReps) { mutableStateOf(logged?.reps?.toString() ?: prefillReps) }
    var showErrors by remember { mutableStateOf(false) }
    val weightValue = parseWeight(weight)
    val repsValue = parseReps(reps)
    val done = logged != null

    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
            .background(if (done) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${index + 1}", Modifier.width(32.dp), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(
            previous?.let { "${formatWeight(it.weightKg)} × ${it.reps}" } ?: "—",
            Modifier.weight(1f).clickable(enabled = previous != null && !done) { weight = prefillWeight; reps = prefillReps },
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
        )
        CompactField(weight, { weight = it }, "kg", !done, showErrors && weightValue == null, KeyboardType.Decimal, Modifier.width(80.dp))
        Spacer(Modifier.width(4.dp))
        CompactField(reps, { reps = it }, repRange, !done, showErrors && repsValue == null, KeyboardType.Number, Modifier.width(64.dp))
        Spacer(Modifier.width(4.dp))
        FilledIconButton(
            onClick = {
                when {
                    logged != null -> onUnlog(logged.id)
                    weightValue != null && repsValue != null -> { showErrors = false; onLog(weightValue, repsValue) }
                    else -> showErrors = true
                }
            },
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = if (done) Done else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (done) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            modifier = Modifier.size(44.dp),
        ) { Icon(Icons.Default.Check, if (done) "Undo set" else "Log set") }
    }
}

@Composable
private fun CompactField(
    value: String, onChange: (String) -> Unit, placeholder: String, enabled: Boolean, error: Boolean,
    keyboard: KeyboardType, modifier: Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        enabled = enabled,
        isError = error,
        singleLine = true,
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodySmall) },
        textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        shape = MaterialTheme.shapes.small,
        colors = OutlinedTextFieldDefaults.colors(
            disabledTextColor = MaterialTheme.colorScheme.onSecondaryContainer,
            disabledBorderColor = Color.Transparent,
        ),
        modifier = modifier,
    )
}

@Composable
private fun RestTimerBar(rest: Pair<Long, Long>?, onChange: (Pair<Long, Long>?) -> Unit) {
    if (rest == null) return
    val (endsAt, total) = rest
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
    val leftMs = (endsAt - now).coerceAtLeast(0)
    val left = (leftMs + 999) / 1000
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shadowElevation = 8.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { (leftMs.toFloat() / total).coerceIn(0f, 1f) },
                    modifier = Modifier.size(52.dp), color = Brand, strokeWidth = 5.dp,
                    trackColor = MaterialTheme.colorScheme.surface,
                )
                Icon(Icons.Default.Timer, null, tint = Brand, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Rest", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("%d:%02d".format(left / 60, left % 60), style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            TextButton(onClick = { onChange(endsAt - 15_000 to total) }) { Text("-15") }
            TextButton(onClick = { onChange(endsAt + 15_000 to total + 15_000) }) { Text("+15") }
            FilledTonalButton(onClick = { onChange(null) }) { Text("Skip") }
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
