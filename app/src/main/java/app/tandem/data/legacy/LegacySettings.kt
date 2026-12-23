package app.tandem.data.legacy

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.tandem.core.game.GameOptions
import app.tandem.core.game.Slots
import app.tandem.core.moves.LevelDefaults
import app.tandem.core.moves.LevelOptions
import app.tandem.core.moves.MoveLevel
import app.tandem.core.session.Pace
import app.tandem.data.Settings
import kotlinx.coroutines.flow.first
import java.io.File
/** Spot names are saved as one string; this character never appears in a typed name. */
private const val SPOT_SEPARATOR = "\u001F"

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * Version 1 kept settings in a DataStore file. Read once, to move them into the
 * profile in the database, then cleared and deleted.
 */
class LegacySettingsStore(private val context: Context) {

    private val file get() = File(context.filesDir, "datastore/settings.preferences_pb")

    fun exists(): Boolean = file.exists()

    private object Keys {
        val onboarded = booleanPreferencesKey("onboarded")
        val theme = stringPreferencesKey("theme")
        val customAccent = stringPreferencesKey("custom_accent")
        val customDark = booleanPreferencesKey("custom_dark")
        val font = stringPreferencesKey("font")
        val textSize = stringPreferencesKey("text_size")
        val chime = booleanPreferencesKey("chime")
        val affirmation = booleanPreferencesKey("affirmation")
        val moveLevel = stringPreferencesKey("move_level")
        val game = stringPreferencesKey("game")
        val pairs = intPreferencesKey("pairs")
        val pairKind = stringPreferencesKey("pair_kind")
        val pairDirection = stringPreferencesKey("pair_direction")
        val sequenceLength = intPreferencesKey("sequence_length")
        val flipEvery = intPreferencesKey("flip_every")
        val spots = stringPreferencesKey("spots")
        fun slot(i: Int) = stringPreferencesKey("slot_$i")
        val pairHints = booleanPreferencesKey("pair_hints")
        val shufflePairs = booleanPreferencesKey("shuffle_pairs")
        val cueVoice = stringPreferencesKey("cue_voice")
        val colorBlindPalette = booleanPreferencesKey("color_blind_palette")
        /** From the floor-box course; removed on the next save. */
        val oldCueLevel = stringPreferencesKey("cue_level")
        fun oldBox(letter: String) = stringPreferencesKey("box_$letter")
        val repsChallenge = booleanPreferencesKey("reps_challenge")
        val position = stringPreferencesKey("position")
        val countBy = stringPreferencesKey("count_by")
        val name = stringPreferencesKey("name")
        val pronouns = stringPreferencesKey("pronouns")
        val companion = stringPreferencesKey("companion")
        val pace = intPreferencesKey("pace_sec")
        /** Read once, to carry over a pace saved when it still lived inside a level. */
        fun oldLevelPace(l: MoveLevel) = intPreferencesKey("lvl_${l.name}_pace")
        fun stance(l: MoveLevel) = stringPreferencesKey("lvl_${l.name}_stance")
        fun jumping(l: MoveLevel) = booleanPreferencesKey("lvl_${l.name}_jumping")
        fun library(l: MoveLevel) = stringPreferencesKey("lvl_${l.name}_library")
        fun equipment(l: MoveLevel) = stringPreferencesKey("lvl_${l.name}_equipment")
    }

    private fun Preferences.levelOptions(level: MoveLevel): LevelOptions {
        val d = LevelDefaults.forLevel(level)
        return LevelOptions(
            stance = enum(Keys.stance(level), d.stance),
            jumping = this[Keys.jumping(level)] ?: d.jumping,
            library = enum(Keys.library(level), d.library),
            equipment = enum(Keys.equipment(level), d.equipment),
        )
    }

    private inline fun <reified E : Enum<E>> Preferences.enum(key: Preferences.Key<String>, default: E): E =
        this[key]?.let { v -> enumValues<E>().firstOrNull { it.name == v } } ?: default

    suspend fun read(): Settings = context.dataStore.data.first().let { p ->
        val d = Settings()
        Settings(
            onboarded = p[Keys.onboarded] ?: d.onboarded,
            theme = p.enum(Keys.theme, d.theme),
            customAccent = p.enum(Keys.customAccent, d.customAccent),
            customDark = p[Keys.customDark] ?: d.customDark,
            font = p.enum(Keys.font, d.font),
            textSize = p.enum(Keys.textSize, d.textSize),
            chime = p[Keys.chime] ?: d.chime,
            affirmation = p[Keys.affirmation] ?: d.affirmation,
            moveLevel = p.enum(Keys.moveLevel, d.moveLevel),
            game = p.enum(Keys.game, d.game),
            gameOptions = GameOptions(
                pairs = (p[Keys.pairs] ?: d.gameOptions.pairs).coerceIn(Slots.MIN_PAIRS, Slots.MAX_PAIRS),
                pairKind = p.enum(Keys.pairKind, d.gameOptions.pairKind),
                direction = p.enum(Keys.pairDirection, d.gameOptions.direction),
                sequenceLength = (p[Keys.sequenceLength] ?: d.gameOptions.sequenceLength).coerceIn(GameOptions.SEQUENCE_LENGTHS),
                flipEvery = (p[Keys.flipEvery] ?: d.gameOptions.flipEvery).coerceIn(GameOptions.FLIP_EVERY),
                spots = p[Keys.spots]?.takeIf { it.isNotEmpty() }?.split(SPOT_SEPARATOR)?.take(GameOptions.SPOTS.last) ?: d.gameOptions.spots,
            ),
            slotMoves = d.slotMoves.indices.map { i -> p[Keys.slot(i)] ?: d.slotMoves[i] },
            pairHints = p[Keys.pairHints] ?: d.pairHints,
            shufflePairs = p[Keys.shufflePairs] ?: d.shufflePairs,
            cueVoice = p.enum(Keys.cueVoice, d.cueVoice),
            colorBlindPalette = p[Keys.colorBlindPalette] ?: d.colorBlindPalette,
            repsChallenge = p[Keys.repsChallenge] ?: d.repsChallenge,
            position = p.enum(Keys.position, d.position),
            countBy = p.enum(Keys.countBy, d.countBy),
            paceSec = Pace.clamp(
                p[Keys.pace]
                    ?: p[Keys.oldLevelPace(p.enum(Keys.moveLevel, d.moveLevel))]
                    ?: d.paceSec,
            ),
            name = p[Keys.name] ?: d.name,
            pronouns = p[Keys.pronouns] ?: d.pronouns,
            levelOptions = MoveLevel.entries.associateWith { p.levelOptions(it) },
        )
    }

    suspend fun clear() {
        context.dataStore.edit { it.clear() }
        file.delete()
    }
}
