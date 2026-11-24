package com.martin.workout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** The plan from the database; null until the first load, so screens don't flash an empty plan. */
@Composable
fun rememberPlan(dao: WorkoutDao): Plan? {
    val flow = remember { combine(dao.planWorkouts(), dao.planExercises()) { w, e -> Plan(w, e) } }
    return flow.collectAsState(initial = null).value
}

@Composable
fun ProgramScreen(dao: WorkoutDao, go: (Screen) -> Unit, back: () -> Unit) {
    val plan = rememberPlan(dao)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var naming by remember { mutableStateOf<PlanWorkout?>(null) }
    var deleting by remember { mutableStateOf<PlanWorkout?>(null) }

    AppScaffold("Program", onBack = back) { pad ->
        if (plan == null) return@AppScaffold
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text("Tap an exercise for its pictures, tips and settings.", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
            items(plan.workouts, key = { it.id }) { w ->
                Column {
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Workout ${w.name}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold, color = Brand)
                        IconButton(onClick = { naming = w }) { Icon(Icons.Default.Edit, "Rename workout ${w.name}") }
                        IconButton(onClick = { deleting = w }) { Icon(Icons.Default.Delete, "Delete workout ${w.name}") }
                    }
                    AppCard(Modifier.fillMaxWidth()) {
                        Column {
                            plan.exercisesOf(w.id).forEach { e ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { go(Screen.EditExercise(e.key)) }.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ExercisePicture(e.libraryId, Modifier.size(52.dp), animate = false)
                                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                        Text(e.exercise, fontWeight = FontWeight.SemiBold)
                                        if (e.supersetWithNext) Text("Superset with next", style = MaterialTheme.typography.labelSmall, color = Brand)
                                    }
                                    Text("${e.sets} × ${e.repMin}-${e.repMax}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                            }
                            TextButton(onClick = { go(Screen.PickExercise(w.id, replaceKey = null)) }, Modifier.padding(horizontal = 4.dp)) {
                                Icon(Icons.Default.Add, null); Text(" Add exercise")
                            }
                        }
                    }
                }
            }
            item {
                OutlinedButton(onClick = { naming = PlanWorkout(name = "", position = -1) }, Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Icon(Icons.Default.Add, null); Text("  Add workout")
                }
            }
        }
    }

    naming?.let { w ->
        val taken = plan?.workouts.orEmpty().filter { it.id != w.id }.map { it.name }.toSet()
        WorkoutNameDialog(w.name, taken, close = { naming = null }) { name ->
            naming = null
            scope.launch {
                runCatching {
                    if (w.id == 0L) dao.insertWorkout(PlanWorkout(name = name, position = dao.nextWorkoutPosition()))
                    else dao.renameWorkout(w, name)
                }.onFailure { toast(context, "Could not save workout '$name': ${it.message}") }
            }
        }
    }
    deleting?.let { w ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete workout ${w.name}?") },
            text = { Text("Its exercises are removed from the plan. Logged history stays.") },
            confirmButton = { TextButton(onClick = { deleting = null; scope.launch { dao.deleteWorkout(w.id) } }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun WorkoutNameDialog(initial: String, taken: Set<String>, close: () -> Unit, save: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    val trimmed = name.trim()
    val error = when {
        trimmed.isEmpty() -> "Enter a name"
        trimmed in taken -> "Another workout already has this name"
        else -> null
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (initial.isEmpty()) "New workout" else "Rename workout") },
        text = {
            OutlinedTextField(name, { name = it }, label = { Text("Name, e.g. D or Legs") }, singleLine = true,
                isError = error != null && name.isNotEmpty(), supportingText = { error?.let { Text(it) } })
        },
        confirmButton = { TextButton(enabled = error == null, onClick = { save(trimmed) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
    )
}

@Composable
fun EditExerciseScreen(dao: WorkoutDao, key: String, go: (Screen) -> Unit, back: () -> Unit) {
    val loaded by remember { dao.planExercise(key) }.collectAsState(initial = null)
    val plan = rememberPlan(dao)
    val ex = loaded ?: return
    val scope = rememberCoroutineScope()
    val lib = rememberLibrary()
    val entry = lib?.get(ex.libraryId)

    // Picking a different library exercise rewrites the row, so the name follows it.
    var name by remember(ex.libraryId) { mutableStateOf(ex.exercise) }
    var sets by remember { mutableStateOf(ex.sets.toString()) }
    var repMin by remember { mutableStateOf(ex.repMin.toString()) }
    var repMax by remember { mutableStateOf(ex.repMax.toString()) }
    var superset by remember { mutableStateOf(ex.supersetWithNext) }
    var tips by remember { mutableStateOf(ex.tips) }
    var confirmDelete by remember { mutableStateOf(false) }
    val setsValue = sets.toIntOrNull()?.takeIf { it in 1..10 }
    val minValue = parseReps(repMin)
    val maxValue = parseReps(repMax)?.takeIf { minValue != null && it >= minValue }
    val valid = name.isNotBlank() && setsValue != null && minValue != null && maxValue != null
    val siblings = plan?.exercisesOf(ex.workoutId).orEmpty()
    val index = siblings.indexOfFirst { it.key == key }

    fun current() = ex.copy(exercise = name.trim(), sets = setsValue!!, repMin = minValue!!, repMax = maxValue!!,
        supersetWithNext = superset, tips = tips.trim())

    AppScaffold("Exercise", onBack = back, actions = {
        TextButton(enabled = valid, onClick = { scope.launch { dao.upsertExercise(current()); back() } }) {
            Text("Save", fontWeight = FontWeight.Bold)
        }
    }) { pad ->
        Column(
            Modifier.padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ExercisePicture(ex.libraryId, Modifier.fillMaxWidth().height(240.dp))
            OutlinedButton(onClick = { go(Screen.PickExercise(ex.workoutId, replaceKey = key)) }, Modifier.fillMaxWidth()) {
                Icon(Icons.Default.SwapHoriz, null); Text("  Change exercise")
            }
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, isError = name.isBlank(), singleLine = true,
                supportingText = { Text("History and the previous-weights column follow this name.") })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val number = KeyboardOptions(keyboardType = KeyboardType.Number)
                OutlinedTextField(sets, { sets = it }, Modifier.weight(1f), label = { Text("Sets") }, isError = setsValue == null, singleLine = true, keyboardOptions = number)
                OutlinedTextField(repMin, { repMin = it }, Modifier.weight(1f), label = { Text("Min reps") }, isError = minValue == null, singleLine = true, keyboardOptions = number)
                OutlinedTextField(repMax, { repMax = it }, Modifier.weight(1f), label = { Text("Max reps") }, isError = maxValue == null, singleLine = true, keyboardOptions = number)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Superset with the next exercise")
                    Text("No rest timer between the two", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(superset, { superset = it })
            }
            OutlinedTextField(tips, { tips = it }, Modifier.fillMaxWidth(), label = { Text("Your tips (one per line)") }, minLines = 3)

            if (entry != null) {
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("How to do it", fontWeight = FontWeight.Bold)
                        Text((entry.muscles + entry.equipment).joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = Brand)
                        entry.steps.forEachIndexed { i, s -> Text("${i + 1}. $s", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = index > 0, onClick = { scope.launch { dao.upsertExercises(moved(siblings, index, -1)) } }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.ArrowUpward, null); Text(" Move up")
                }
                OutlinedButton(enabled = index in 0 until siblings.lastIndex, onClick = { scope.launch { dao.upsertExercises(moved(siblings, index, 1)) } }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.ArrowDownward, null); Text(" Move down")
                }
            }
            TextButton(onClick = { confirmDelete = true }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Icon(Icons.Default.Delete, null); Text(" Remove from workout")
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Remove ${ex.exercise}?") },
            text = { Text("Logged history of this exercise stays.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; scope.launch { dao.deleteExercise(key); back() } }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun PickExerciseScreen(dao: WorkoutDao, workoutId: Long, replaceKey: String?, replace: (Screen) -> Unit, back: () -> Unit) {
    val lib = rememberLibrary()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var muscle by remember { mutableStateOf<String?>(null) }

    fun pick(name: String, libraryId: String?) = scope.launch {
        if (replaceKey != null) {
            val old = dao.allPlanExercises().first { it.key == replaceKey }
            dao.upsertExercise(old.copy(exercise = name, libraryId = libraryId))
            back()
        } else {
            val e = PlanExercise(workoutId = workoutId, position = dao.nextExercisePosition(workoutId), exercise = name, libraryId = libraryId)
            dao.upsertExercise(e)
            replace(Screen.EditExercise(e.key))
        }
    }

    AppScaffold(if (replaceKey == null) "Add exercise" else "Change exercise", onBack = back) { pad ->
        Column(Modifier.padding(pad)) {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                placeholder = { Text("Search, e.g. dumbbell press") }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
                FilterChip(muscle == null, { muscle = null }, { Text("All") }, Modifier.padding(horizontal = 4.dp))
                lib?.muscles?.forEach { m -> FilterChip(muscle == m, { muscle = if (muscle == m) null else m }, { Text(m) }, Modifier.padding(horizontal = 4.dp)) }
            }
            if (lib == null) { LinearProgressIndicator(Modifier.fillMaxWidth()); return@Column }
            val results = remember(query, muscle) { lib.search(query, muscle) }
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                if (query.isNotBlank()) item {
                    ListItem(
                        headlineContent = { Text("Use \"${query.trim()}\" as a custom exercise") },
                        supportingContent = { Text("No picture or how-to steps") },
                        leadingContent = { Icon(Icons.Default.Add, null, tint = Brand) },
                        modifier = Modifier.clickable { pick(query.trim(), null) },
                    )
                }
                items(results, key = { it.id }) { e ->
                    ListItem(
                        headlineContent = { Text(e.name, fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text((e.muscles + e.equipment).joinToString(" · ")) },
                        leadingContent = { ExercisePicture(e.id, Modifier.size(56.dp), animate = false) },
                        modifier = Modifier.clickable { pick(e.name, e.id) },
                    )
                }
                if (results.isEmpty()) item { Text("No library exercise matches.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}
