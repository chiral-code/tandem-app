package app.tandem.data

import app.tandem.core.moves.CustomMove
import app.tandem.core.moves.CustomMoves
import app.tandem.core.moves.Effort
import app.tandem.data.db.CustomMoveDao
import app.tandem.data.db.CustomMoveEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Someone's own moves, for one profile. */
class CustomMoveStore(private val dao: CustomMoveDao, private val profileId: Long, private val now: () -> Long = System::currentTimeMillis) {

    val moves: Flow<List<CustomMove>> = dao.observe(profileId).map { rows -> rows.map(::fromRow) }

    /** Adds the move; returns its move id, or null when the name or line is blank. */
    suspend fun add(move: CustomMove): String? {
        val c = CustomMoves.clean(move) ?: return null
        val id = dao.insert(CustomMoveEntity(0, profileId, c.name, c.line, c.seated, c.effort.name, c.seatedLine, now()))
        return CustomMoves.idFor(id)
    }

    suspend fun delete(id: Long) = dao.delete(profileId, id)

    private fun fromRow(r: CustomMoveEntity) = CustomMove(
        id = r.id,
        name = r.name,
        line = r.line,
        seated = r.seated,
        effort = Effort.entries.firstOrNull { it.name == r.effort } ?: Effort.LOWER,
        seatedLine = r.seatedLine,
    )
}
