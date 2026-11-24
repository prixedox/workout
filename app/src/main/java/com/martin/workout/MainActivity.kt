@file:OptIn(ExperimentalMaterial3Api::class)

package com.martin.workout

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = AppDb.get(this).dao()
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) { App(dao) }
            }
        }
    }
}

sealed interface Screen {
    data object Home : Screen
    data class Training(val sessionId: Long) : Screen
    data object History : Screen
    data class SessionDetail(val sessionId: Long) : Screen
    data object Progress : Screen
    data class ExerciseChart(val exercise: String) : Screen
    data object Program : Screen
}

@Composable
fun App(dao: WorkoutDao) {
    var stack by remember { mutableStateOf(listOf<Screen>(Screen.Home)) }
    val go: (Screen) -> Unit = { stack = stack + it }
    val back: () -> Unit = { stack = stack.dropLast(1) }
    BackHandler(enabled = stack.size > 1) { back() }

    when (val screen = stack.last()) {
        Screen.Home -> HomeScreen(dao, go)
        is Screen.Training -> TrainingScreen(dao, screen.sessionId, back)
        Screen.History -> HistoryScreen(dao, go, back)
        is Screen.SessionDetail -> SessionDetailScreen(dao, screen.sessionId, back)
        Screen.Progress -> ProgressScreen(dao, go, back)
        is Screen.ExerciseChart -> ExerciseChartScreen(dao, screen.exercise, back)
        Screen.Program -> ProgramScreen(dao, back)
    }
}

@Composable
fun AppScaffold(
    title: String,
    onBack: (() -> Unit)?,
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { if (onBack != null) TextButton(onClick = onBack) { Text("← Back") } },
            )
        },
        bottomBar = bottomBar,
        content = content,
    )
}

@Composable
private fun HomeScreen(dao: WorkoutDao, go: (Screen) -> Unit) {
    val open by remember { dao.openSession() }.collectAsState(initial = null)
    val last by remember { dao.lastFinished() }.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    val next = nextWorkoutKey(last?.workout)

    fun start(key: String) = scope.launch {
        val id = dao.insertSession(Session(workout = key, startedAt = System.currentTimeMillis()))
        go(Screen.Training(id))
    }

    AppScaffold("Workout", onBack = null) { pad ->
        Column(
            Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val current = open
            if (current != null) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Workout ${current.workout} in progress", style = MaterialTheme.typography.titleLarge)
                        Text("Started ${formatDate(current.startedAt)}")
                        Button(onClick = { go(Screen.Training(current.id)) }, Modifier.fillMaxWidth()) { Text("Resume") }
                    }
                }
            } else {
                Text("Next: Workout $next", style = MaterialTheme.typography.headlineMedium)
                Text(workout(next).slots.joinToString(" · ") { it.exercise }, style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { start(next) }, Modifier.fillMaxWidth()) { Text("Start Workout $next") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PROGRAM.map { it.key }.filter { it != next }.forEach { key ->
                        OutlinedButton(onClick = { start(key) }) { Text("Start $key instead") }
                    }
                }
            }
            last?.let {
                val days = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - it.startedAt)
                Text("Last: Workout ${it.workout}, ${formatDate(it.startedAt)} ($days days ago)")
            }
            HorizontalDivider()
            OutlinedButton(onClick = { go(Screen.History) }, Modifier.fillMaxWidth()) { Text("History") }
            OutlinedButton(onClick = { go(Screen.Progress) }, Modifier.fillMaxWidth()) { Text("Progress charts") }
            OutlinedButton(onClick = { go(Screen.Program) }, Modifier.fillMaxWidth()) { Text("Edit program") }
            HorizontalDivider()
            BackupSection(dao)
        }
    }
}

@Composable
private fun BackupSection(dao: WorkoutDao) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingImport by remember { mutableStateOf<Backup?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val backup = Backup(dao.allSessions(), dao.allSets(), dao.allOverrides())
                    writeText(context, uri, backup.toJson())
                    backup.sessions.size
                }
            }
            toast(context, result.fold({ "Exported $it workouts" }, { "Export failed: ${it.message}" }))
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { withContext(Dispatchers.IO) { parseBackup(readText(context, uri)) } }
                .onSuccess { pendingImport = it }
                .onFailure { toast(context, "Import failed: ${it.message}") }
        }
    }

    Text("Backup", style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { exportLauncher.launch("workout-backup-${LocalDate.now()}.json") }) { Text("Export") }
        OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) { Text("Import") }
    }

    pendingImport?.let { backup ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Replace all data?") },
            text = { Text("This deletes everything in the app and loads ${backup.sessions.size} workouts and ${backup.sets.size} sets from the backup.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    scope.launch {
                        runCatching { dao.replaceAll(backup) }
                            .onSuccess { toast(context, "Imported ${backup.sessions.size} workouts") }
                            .onFailure { toast(context, "Import failed, old data kept: ${it.message}") }
                    }
                }) { Text("Replace") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancel") } },
        )
    }
}

private fun writeText(context: Context, uri: Uri, text: String) {
    val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Cannot open $uri for writing")
    out.use { it.write(text.toByteArray()) }
}

private fun readText(context: Context, uri: Uri): String {
    val input = context.contentResolver.openInputStream(uri) ?: error("Cannot open $uri for reading")
    return input.use { it.readBytes().decodeToString() }
}

fun toast(context: Context, message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()
