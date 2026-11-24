package com.martin.workout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
private fun WorkoutBadge(key: String) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Text(key, fontWeight = FontWeight.Bold, color = Brand, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun Empty(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun HistoryScreen(dao: WorkoutDao, go: (Screen) -> Unit, back: () -> Unit) {
    val sessions by remember { dao.history() }.collectAsState(initial = emptyList())
    AppScaffold("History", onBack = back) { pad ->
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (sessions.isEmpty()) item { Empty("No finished workouts yet.") }
            items(sessions, key = { it.id }) { s ->
                AppCard(Modifier.fillMaxWidth().clickable { go(Screen.SessionDetail(s.id)) }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        WorkoutBadge(s.workout)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(formatDate(s.startedAt), fontWeight = FontWeight.SemiBold)
                            Text(
                                "${s.setCount} sets" + (s.finishedAt?.let { " · ${formatDuration(it - s.startedAt)}" } ?: ""),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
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

    AppScaffold(
        "Workout ${s.workout}",
        subtitle = formatDate(s.startedAt) + (s.finishedAt?.let { " · ${formatDuration(it - s.startedAt)}" } ?: "") +
            " · ${formatWeight(Math.round(volumeKg(sets)).toDouble())} kg volume",
        onBack = back,
        actions = { IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete workout") } },
    ) { pad ->
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(sets.groupBy { it.slot }.toList()) { (_, slotSets) ->
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(slotSets.first().exercise, fontWeight = FontWeight.Bold)
                        slotSets.forEach {
                            Row {
                                Text("Set ${it.setIndex + 1}", Modifier.width(64.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${formatWeight(it.weightKg)} kg × ${it.reps}", fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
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
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (exercises.isEmpty()) item { Empty("Log some sets first.") }
            items(exercises) { name ->
                val points by remember(name) { dao.weightHistory(name) }.collectAsState(initial = emptyList())
                AppCard(Modifier.fillMaxWidth().clickable { go(Screen.ExerciseChart(name)) }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(name, fontWeight = FontWeight.SemiBold)
                            points.lastOrNull()?.let {
                                Text("Best last time: ${formatWeight(it.weight)} kg", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Sparkline(points.map { it.weight }, Modifier.width(72.dp).height(28.dp))
                        Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun Sparkline(values: List<Double>, modifier: Modifier) {
    val color = Brand
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val min = values.min(); val span = (values.max() - min).takeIf { it > 0 } ?: 1.0
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1); val y = (size.height * (1 - (v - min) / span)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(2.dp.toPx()))
    }
}

@Composable
fun ExerciseChartScreen(dao: WorkoutDao, exercise: String, back: () -> Unit) {
    val points by remember { dao.weightHistory(exercise) }.collectAsState(initial = emptyList())
    val lineColor = Brand
    AppScaffold(exercise, subtitle = "Heaviest set per workout", onBack = back) { pad ->
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        if (points.size < 2) {
                            Text("The chart appears after 2 workouts.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            val min = points.minOf { it.weight }
                            val max = points.maxOf { it.weight }
                            val gain = points.last().weight - points.first().weight
                            Text("${if (gain >= 0) "+" else ""}${formatWeight(gain)} kg", style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold, color = if (gain >= 0) Done else MaterialTheme.colorScheme.error)
                            Text("since ${formatDate(points.first().date)}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(12.dp))
                            Text("${formatWeight(max)} kg", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Canvas(Modifier.fillMaxWidth().height(180.dp).padding(vertical = 8.dp)) {
                                val span = (max - min).takeIf { it > 0 } ?: 1.0
                                val xs = points.indices.map { size.width * it / (points.size - 1) }
                                val ys = points.map { (size.height * (1 - (it.weight - min) / span)).toFloat() }
                                val line = Path().apply { moveTo(xs[0], ys[0]); for (i in 1 until xs.size) lineTo(xs[i], ys[i]) }
                                val fill = Path().apply { addPath(line); lineTo(xs.last(), size.height); lineTo(xs[0], size.height); close() }
                                drawPath(fill, Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.25f), Color.Transparent)))
                                drawPath(line, lineColor, style = Stroke(width = 3.dp.toPx()))
                                xs.indices.forEach { drawCircle(lineColor, 4.dp.toPx(), Offset(xs[it], ys[it])) }
                            }
                            Text("${formatWeight(min)} kg", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            items(points.reversed()) { p ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
                    Text(formatDate(p.date), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${formatWeight(p.weight)} kg", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
