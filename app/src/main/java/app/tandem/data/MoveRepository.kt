package app.tandem.data

import android.content.Context
import app.tandem.core.moves.ExerciseEntry
import app.tandem.core.moves.ExerciseMapper
import app.tandem.core.moves.Move
import app.tandem.core.moves.RehabSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** The Tandem rehab set first, then the bundled free-exercise-db moves. */
class MoveRepository(private val context: Context) {

    @Volatile
    private var cached: List<Move>? = null

    suspend fun all(): List<Move> = cached ?: withContext(Dispatchers.IO) {
        val text = context.assets.open("exercises.json").bufferedReader().use { it.readText() }
        val entries = Json { ignoreUnknownKeys = true }
            .decodeFromString(ListSerializer(ExerciseEntry.serializer()), text)
        (RehabSet.all + entries.map(ExerciseMapper::toMove)).also { cached = it }
    }

    fun rehabById(id: String): Move? = RehabSet.all.firstOrNull { it.id == id }

    suspend fun byId(id: String): Move? = rehabById(id) ?: all().firstOrNull { it.id == id }
}
