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
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val dao = AppDb.get(this).dao()
        setContent { AppTheme { Surface(Modifier.fillMaxSize().imePadding(), color = MaterialTheme.colorScheme.background) { App(dao) } } }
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
    data class EditExercise(val key: String) : Screen
    data class PickExercise(val workoutId: Long, val replaceKey: String?) : Screen
}

@Composable
fun App(dao: WorkoutDao) {
    var stack by remember { mutableStateOf(listOf<Screen>(Screen.Home)) }
    val go: (Screen) -> Unit = { stack = stack + it }
    val back: () -> Unit = { stack = stack.dropLast(1) }
    val replace: (Screen) -> Unit = { stack = stack.dropLast(1) + it }
    BackHandler(enabled = stack.size > 1) { back() }

    when (val screen = stack.last()) {
        Screen.Home -> HomeScreen(dao, go)
        is Screen.Training -> TrainingScreen(dao, screen.sessionId, back)
        Screen.History -> HistoryScreen(dao, go, back)
        is Screen.SessionDetail -> SessionDetailScreen(dao, screen.sessionId, back)
        Screen.Progress -> ProgressScreen(dao, go, back)
        is Screen.ExerciseChart -> ExerciseChartScreen(dao, screen.exercise, back)
        Screen.Program -> ProgramScreen(dao, go, back)
        is Screen.EditExercise -> EditExerciseScreen(dao, screen.key, go, back)
        is Screen.PickExercise -> PickExerciseScreen(dao, screen.workoutId, screen.replaceKey, replace, back)
    }
}

@Composable
fun AppScaffold(
    title: String,
    onBack: (() -> Unit)?,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(title, fontWeight = FontWeight.Bold)
                        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = bottomBar,
        content = content,
    )
}

@Composable
private fun HomeScreen(dao: WorkoutDao, go: (Screen) -> Unit) {
    val open by remember { dao.openSession() }.collectAsState(initial = null)
    val history by remember { dao.history() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val plan = rememberPlan(dao) ?: return
    val last = history.firstOrNull()
    val next = nextWorkoutName(plan.workouts, last?.workout)
    var menu by remember { mutableStateOf(false) }
    var pickOther by remember { mutableStateOf(false) }
    val weekCount = sessionsThisWeek(history.map { it.startedAt }, LocalDate.now())

    fun start(key: String) = scope.launch {
        val id = dao.insertSession(Session(workout = key, startedAt = System.currentTimeMillis()))
        go(Screen.Training(id))
    }

    AppScaffold("Workout", onBack = null, actions = {
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Menu") }
            BackupMenu(dao, menu) { menu = false }
        }
    }) { pad ->
        Column(
            Modifier.padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val current = open
            val key = current?.workout ?: next
            if (key == null) {
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Your plan has no workouts yet.", style = MaterialTheme.typography.titleMedium)
                        Button(onClick = { go(Screen.Program) }) { Text("Set up your program") }
                    }
                }
            } else GradientCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (current != null) "IN PROGRESS" else "NEXT UP", color = Color.White.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text("Workout $key", color = Color.White, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                    plan.workoutNamed(key)?.let { plan.exercisesOf(it.id) }.orEmpty().forEach { s ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.FitnessCenter, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                            Text("  ${s.exercise}", color = Color.White, modifier = Modifier.weight(1f))
                            Text("${s.sets}×${s.repMin}-${s.repMax}", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Button(
                        onClick = { if (current != null) go(Screen.Training(current.id)) else start(key) },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Brand),
                    ) {
                        Icon(Icons.Default.PlayArrow, null)
                        Text(if (current != null) "  Resume" else "  Start workout", fontWeight = FontWeight.Bold)
                    }
                    if (current == null) {
                        TextButton(onClick = { pickOther = true }, Modifier.align(Alignment.CenterHorizontally)) {
                            Text("Do a different workout", color = Color.White)
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("This week", "$weekCount / ${plan.workouts.size}", Icons.Default.CalendarMonth, Modifier.weight(1f))
                StatTile(
                    "Last workout",
                    last?.let { val d = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - it.startedAt); if (d == 0L) "Today" else "$d d ago" } ?: "—",
                    Icons.Default.History, Modifier.weight(1f),
                )
            }

            NavTile("History", "${history.size} workouts", Icons.Default.EventNote) { go(Screen.History) }
            NavTile("Progress", "Weight charts per exercise", Icons.Default.ShowChart) { go(Screen.Progress) }
            NavTile("Program", "Workouts, exercises, tips & pictures", Icons.Default.Tune) { go(Screen.Program) }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (pickOther) {
        AlertDialog(
            onDismissRequest = { pickOther = false },
            title = { Text("Start which workout?") },
            text = {
                Column {
                    plan.workouts.forEach { w ->
                        Text(
                            "Workout ${w.name}" + if (w.name == next) "  (next)" else "",
                            Modifier.fillMaxWidth().clickable { pickOther = false; start(w.name) }.padding(vertical = 14.dp),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickOther = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, icon: ImageVector, modifier: Modifier) {
    AppCard(modifier) {
        Column(Modifier.padding(16.dp)) {
            Icon(icon, null, tint = Brand)
            Spacer(Modifier.height(8.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun NavTile(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(icon, null, Modifier.padding(10.dp), tint = Brand)
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BackupMenu(dao: WorkoutDao, expanded: Boolean, dismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingImport by remember { mutableStateOf<Backup?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val backup = Backup(dao.allSessions(), dao.allSets(), Plan(dao.allPlanWorkouts(), dao.allPlanExercises()))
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

    DropdownMenu(expanded = expanded, onDismissRequest = dismiss) {
        DropdownMenuItem(text = { Text("Export backup") }, leadingIcon = { Icon(Icons.Default.Upload, null) },
            onClick = { dismiss(); exportLauncher.launch("workout-backup-${LocalDate.now()}.json") })
        DropdownMenuItem(text = { Text("Import backup") }, leadingIcon = { Icon(Icons.Default.Download, null) },
            onClick = { dismiss(); importLauncher.launch(arrayOf("*/*")) })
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
