package com.martin.workout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun ProgramScreen(dao: WorkoutDao, back: () -> Unit) {
    val overrides by remember { dao.overrides() }.collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<Slot?>(null) }
    val edited = overrides.map { it.slot }.toSet()

    AppScaffold("Program", onBack = back) { pad ->
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = 24.dp)) {
            item { Text("Tap an exercise to swap it or change sets and reps.", color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp)) }
            PROGRAM.forEach { w ->
                item {
                    Text("Workout ${w.key}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        color = Brand, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
                }
                item {
                    AppCard(Modifier.fillMaxWidth()) {
                        Column {
                            effectiveSlots(w.key, overrides).forEachIndexed { i, slot ->
                                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                                Row(Modifier.fillMaxWidth().clickable { editing = slot }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                    Column(Modifier.weight(1f)) {
                                        Text(slot.exercise, fontWeight = FontWeight.SemiBold)
                                        if (slot.id in edited) Text("edited", style = MaterialTheme.typography.labelSmall, color = Brand)
                                    }
                                    Text("${slot.sets} × ${slot.repMin}-${slot.repMax}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { slot -> EditSlotDialog(dao, slot, isEdited = slot.id in edited, close = { editing = null }) }
}

@Composable
private fun EditSlotDialog(dao: WorkoutDao, slot: Slot, isEdited: Boolean, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(slot.exercise) }
    var sets by remember { mutableStateOf(slot.sets.toString()) }
    var repMin by remember { mutableStateOf(slot.repMin.toString()) }
    var repMax by remember { mutableStateOf(slot.repMax.toString()) }
    val setsValue = sets.toIntOrNull()?.takeIf { it in 1..10 }
    val minValue = parseReps(repMin)
    val maxValue = parseReps(repMax)?.takeIf { minValue != null && it >= minValue }
    val valid = name.isNotBlank() && setsValue != null && minValue != null && maxValue != null

    AlertDialog(
        onDismissRequest = close,
        title = { Text("Edit exercise") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Swapping the name starts a separate history for the new exercise.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(name, { name = it }, label = { Text("Exercise") }, isError = name.isBlank(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val number = KeyboardOptions(keyboardType = KeyboardType.Number)
                    OutlinedTextField(sets, { sets = it }, Modifier.weight(1f), label = { Text("Sets") }, isError = setsValue == null, singleLine = true, keyboardOptions = number)
                    OutlinedTextField(repMin, { repMin = it }, Modifier.weight(1f), label = { Text("Min") }, isError = minValue == null, singleLine = true, keyboardOptions = number)
                    OutlinedTextField(repMax, { repMax = it }, Modifier.weight(1f), label = { Text("Max") }, isError = maxValue == null, singleLine = true, keyboardOptions = number)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                scope.launch {
                    dao.upsertOverride(SlotOverride(slot.id, name.trim(), setsValue!!, minValue!!, maxValue!!))
                    close()
                }
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (isEdited) TextButton(onClick = { scope.launch { dao.deleteOverride(slot.id); close() } }) { Text("Reset") }
                TextButton(onClick = close) { Text("Cancel") }
            }
        },
    )
}
