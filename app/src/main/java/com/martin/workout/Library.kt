package com.martin.workout

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class LibraryExercise(
    val id: String,
    val name: String,
    val muscles: List<String>,
    val equipment: String,
    val steps: List<String>,
    val images: List<String>,
)

data class Library(val commit: String, val exercises: List<LibraryExercise>) {
    private val byId = exercises.associateBy { it.id }
    operator fun get(id: String?): LibraryExercise? = id?.let { byId[it] }
    val muscles: List<String> = exercises.flatMap { it.muscles }.distinct().sorted()

    fun search(query: String, muscle: String?): List<LibraryExercise> {
        val words = query.lowercase().split(' ').filter { it.isNotBlank() }
        return exercises.filter { e ->
            (muscle == null || muscle in e.muscles) && words.all { w -> e.name.lowercase().contains(w) || e.equipment.contains(w) }
        }
    }

    fun imageUrl(path: String) = "https://raw.githubusercontent.com/yuhonas/free-exercise-db/$commit/exercises/$path"
}

private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }

fun parseLibrary(json: String): Library {
    val root = JSONObject(json)
    val array = root.getJSONArray("exercises")
    val list = (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        LibraryExercise(
            id = o.getString("id"),
            name = o.getString("name"),
            muscles = o.getJSONArray("muscles").strings(),
            equipment = o.getString("equipment"),
            steps = o.getJSONArray("steps").strings(),
            images = o.getJSONArray("images").strings(),
        )
    }
    return Library(root.getString("commit"), list)
}

private var cachedLibrary: Library? = null

/** The bundled exercise library, parsed once per process (about 0.75 MB of JSON). */
suspend fun library(context: Context): Library = cachedLibrary ?: withContext(Dispatchers.IO) {
    parseLibrary(context.assets.open("exercises.json").use { it.readBytes().decodeToString() })
}.also { cachedLibrary = it }

@Composable
fun rememberLibrary(): Library? {
    val context = LocalContext.current
    var lib by remember { mutableStateOf(cachedLibrary) }
    LaunchedEffect(Unit) { if (lib == null) lib = library(context) }
    return lib
}

/** Downloads [path] once into app storage, so pictures keep working offline in the gym. */
private suspend fun exerciseImage(context: Context, library: Library, path: String): Bitmap = withContext(Dispatchers.IO) {
    val file = File(context.filesDir, "exercise-images/" + path.replace('/', '_'))
    if (!file.exists()) {
        file.parentFile!!.mkdirs()
        val url = library.imageUrl(path)
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 20_000
        try {
            check(conn.responseCode == 200) { "HTTP ${conn.responseCode} for $url" }
            val tmp = File(file.path + ".part")
            conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            check(tmp.renameTo(file)) { "Could not save $file" }
        } finally {
            conn.disconnect()
        }
    }
    BitmapFactory.decodeFile(file.path) ?: run { file.delete(); error("Corrupt image $path, deleted; it downloads again next time.") }
}

/**
 * The library pictures of an exercise (start and end position), alternated like a GIF when [animate].
 * Shows a dumbbell when there is no library match and a cloud when the download failed (usually offline).
 */
@Composable
fun ExercisePicture(libraryId: String?, modifier: Modifier, animate: Boolean = true) {
    val context = LocalContext.current
    val lib = rememberLibrary()
    val entry = lib?.get(libraryId)
    var frames by remember(libraryId) { mutableStateOf<List<ImageBitmap>?>(null) }
    var failed by remember(libraryId) { mutableStateOf(false) }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(entry, animate) {
        if (entry == null || lib == null) return@LaunchedEffect
        // Thumbnails need only the start position; that halves downloads while scrolling the library.
        runCatching { entry.images.take(if (animate) entry.images.size else 1).map { exerciseImage(context, lib, it).asImageBitmap() } }
            .onSuccess { frames = it }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; Log.w("ExercisePicture", "Pictures of ${entry.id} failed", it); failed = true }
    }
    LaunchedEffect(frames, animate) {
        val n = frames?.size ?: 0
        while (animate && n > 1) { delay(900); frame = (frame + 1) % n }
    }
    Box(modifier.clip(MaterialTheme.shapes.small).background(Color.White), contentAlignment = Alignment.Center) {
        val shown = frames
        when {
            shown != null && shown.isNotEmpty() ->
                Image(shown[frame % shown.size], entry?.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            libraryId == null || (lib != null && entry == null) || entry?.images?.isEmpty() == true ->
                Icon(Icons.Default.FitnessCenter, null, Modifier.padding(8.dp), tint = Brand)
            failed -> Icon(Icons.Default.CloudOff, "Picture not downloaded (offline?)", Modifier.padding(8.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        }
    }
}
