package com.martin.workout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

@Composable
fun HistoryScreen(dao: WorkoutDao, go: (Screen) -> Unit, back: () -> Unit) {
    val sessions by remember { dao.history() }.collectAsState(initial = emptyList())
    AppScaffold("History", onBack = back) { pad ->
        LazyColumn(contentPadding = pad) {
            if (sessions.isEmpty()) item { Text("No finished workouts yet.", Modifier.padding(16.dp)) }
            items(sessions, key = { it.id }) { s ->
                val minutes = s.finishedAt?.let { TimeUnit.MILLISECONDS.toMinutes(it - s.startedAt) }
                Column(Modifier.fillMaxWidth().clickable { go(Screen.SessionDetail(s.id)) }.padding(16.dp)) {
                    Text("Workout ${s.workout} · ${formatDate(s.startedAt)}", fontWeight = FontWeight.Bold)
                    Text("${s.setCount} sets" + (minutes?.let { " · $it min" } ?: ""), style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun SessionDetailScreen(dao: WorkoutDao, sessionId: Long, back: () -> Unit) {
    val session by remember { dao.session(sessionId) }.collectAsState(initial = null)
    val sets by remember { dao.setsFor(sessionId) }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    val s = session ?: return

    AppScaffold("Workout ${s.workout} · ${formatDate(s.startedAt)}", onBack = back) { pad ->
        LazyColumn(contentPadding = pad, modifier = Modifier.padding(horizontal = 16.dp)) {
            items(sets.groupBy { it.slot }.toList()) { (_, slotSets) ->
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(slotSets.first().exercise, fontWeight = FontWeight.Bold)
                    Text(formatSets(slotSets))
                }
            }
            item {
                OutlinedButton(onClick = { confirmDelete = true }, Modifier.padding(vertical = 16.dp)) { Text("Delete this workout") }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this workout?") },
            text = { Text("${sets.size} sets will be deleted permanently.") },
            confirmButton = { TextButton(onClick = { scope.launch { dao.deleteSession(sessionId); back() } }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun ProgressScreen(dao: WorkoutDao, go: (Screen) -> Unit, back: () -> Unit) {
    val exercises by remember { dao.loggedExercises() }.collectAsState(initial = emptyList())
    AppScaffold("Progress", onBack = back) { pad ->
        LazyColumn(contentPadding = pad) {
            if (exercises.isEmpty()) item { Text("Log some sets first.", Modifier.padding(16.dp)) }
            items(exercises) { name ->
                Text(name, Modifier.fillMaxWidth().clickable { go(Screen.ExerciseChart(name)) }.padding(16.dp))
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun ExerciseChartScreen(dao: WorkoutDao, exercise: String, back: () -> Unit) {
    val points by remember { dao.weightHistory(exercise) }.collectAsState(initial = emptyList())
    val lineColor = MaterialTheme.colorScheme.primary
    AppScaffold(exercise, onBack = back) { pad ->
        LazyColumn(contentPadding = pad, modifier = Modifier.padding(horizontal = 16.dp)) {
            item {
                Text("Heaviest set per workout (kg)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(vertical = 8.dp))
                if (points.size < 2) {
                    Text("Chart appears after 2 workouts.")
                } else {
                    val min = points.minOf { it.weight }
                    val max = points.maxOf { it.weight }
                    Text("max ${formatWeight(max)}", style = MaterialTheme.typography.bodySmall)
                    Canvas(Modifier.fillMaxWidth().height(200.dp).padding(vertical = 8.dp)) {
                        val span = (max - min).takeIf { it > 0 } ?: 1.0
                        val xs = points.indices.map { size.width * it / (points.size - 1) }
                        val ys = points.map { (size.height * (1 - (it.weight - min) / span)).toFloat() }
                        val path = Path().apply {
                            moveTo(xs[0], ys[0])
                            for (i in 1 until xs.size) lineTo(xs[i], ys[i])
                        }
                        drawPath(path, lineColor, style = Stroke(width = 3.dp.toPx()))
                        xs.indices.forEach { drawCircle(lineColor, 4.dp.toPx(), Offset(xs[it], ys[it])) }
                    }
                    Text("min ${formatWeight(min)}", style = MaterialTheme.typography.bodySmall)
                }
            }
            items(points.reversed()) { p ->
                Text("${formatDate(p.date)}: ${formatWeight(p.weight)} kg", Modifier.padding(vertical = 4.dp))
            }
        }
    }
}
