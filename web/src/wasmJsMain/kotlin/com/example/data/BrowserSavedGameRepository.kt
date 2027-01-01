package com.example.data

import com.example.game.GameState
import com.example.platform.SaveTime
import com.example.platform.saveTimeNow
import kotlinx.browser.localStorage
import kotlinx.browser.window
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

data class SavedGameSlot(
    val id: String = "",
    val title: String = "",
    val summaryLine: String = "",
    val mode: String = "",
    val scenario: String = "",
    val day: Long = 1L,
    val cycleIndex: Long = 0L,
    val phase: String = "",
    val gameOver: Boolean = false,
    val createdAt: SaveTime? = null,
    val updatedAt: SaveTime? = null
)

/** Keeps saved battles in this browser's local storage, one entry per battle. */
class SavedGameRepository {
    private val saves = MutableStateFlow(readSlots())

    init {
        // Another tab changed the saves.
        window.addEventListener("storage") { saves.value = readSlots() }
    }

    @Suppress("UNUSED_PARAMETER")
    fun observeSavedGames(userId: String): Flow<List<SavedGameSlot>> = saves

    @Suppress("UNUSED_PARAMETER")
    suspend fun saveGame(
        userId: String,
        state: GameState,
        rawTitle: String,
        existingSaveId: String? = null
    ): Result<String> = runCatching {
        val title = rawTitle.trim().take(80).ifEmpty {
            "Day ${state.day} · ${state.currentCycleSlot.fullLabel}"
        }
        val now = saveTimeNow()
        val id = existingSaveId?.ifBlank { null } ?: now.toLong().toString(36)
        val createdAt = saves.value.firstOrNull { it.id == id }?.createdAt ?: now
        val fields = SavedGameCodec.encode(state, title) + mapOf("createdAt" to createdAt, "updatedAt" to now)
        try {
            localStorage.setItem(KEY_PREFIX + id, fields.toJson().toString())
        } catch (_: Throwable) {
            error("this browser's storage is full or turned off")
        }
        // Some private windows drop writes without an error.
        check(localStorage.getItem(KEY_PREFIX + id) != null) { "this browser did not keep the save" }
        saves.value = readSlots()
        id
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun loadGame(userId: String, saveId: String): Result<GameState> = runCatching {
        SavedGameCodec.decode(readFields(KEY_PREFIX + saveId) ?: error("Saved battle no longer exists."))
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun deleteSavedGame(userId: String, saveId: String): Result<Unit> = runCatching {
        localStorage.removeItem(KEY_PREFIX + saveId)
        saves.value = readSlots()
    }

    private fun readSlots(): List<SavedGameSlot> = runCatching {
        (0 until localStorage.length)
            .mapNotNull { localStorage.key(it) }
            .filter { it.startsWith(KEY_PREFIX) }
            .mapNotNull { key -> readFields(key)?.let { toSlot(key.removePrefix(KEY_PREFIX), it) } }
            .sortedByDescending { it.updatedAt ?: 0.0 }
    }.getOrDefault(emptyList())

    private fun readFields(key: String): Map<String, Any>? = runCatching {
        val json = localStorage.getItem(key)?.let(Json::parseToJsonElement) as? JsonObject
        @Suppress("UNCHECKED_CAST")
        json?.toPlain() as Map<String, Any>?
    }.getOrNull()

    private fun toSlot(id: String, fields: Map<String, Any>) = SavedGameSlot(
        id = id,
        title = fields["title"] as? String ?: "",
        summaryLine = fields["summaryLine"] as? String ?: "",
        mode = fields["mode"] as? String ?: "",
        scenario = fields["scenario"] as? String ?: "",
        day = (fields["day"] as? Number)?.toLong() ?: 1L,
        cycleIndex = (fields["cycleIndex"] as? Number)?.toLong() ?: 0L,
        phase = fields["phase"] as? String ?: "",
        gameOver = fields["gameOver"] as? Boolean ?: false,
        createdAt = (fields["createdAt"] as? Number)?.toDouble(),
        updatedAt = (fields["updatedAt"] as? Number)?.toDouble()
    )

    private companion object {
        const val KEY_PREFIX = "spade-and-wire.save."
    }
}

private fun Any?.toJson(): JsonElement = when (this) {
    null -> JsonNull
    is String -> JsonPrimitive(this)
    is Number -> JsonPrimitive(this)
    is Boolean -> JsonPrimitive(this)
    is Map<*, *> -> JsonObject(entries.associate { (k, v) -> k.toString() to v.toJson() })
    is Iterable<*> -> JsonArray(map { it.toJson() })
    else -> error("Cannot store ${this::class.simpleName}")
}

private fun JsonElement.toPlain(): Any? = when (this) {
    is JsonObject -> entries.mapNotNull { (k, v) -> v.toPlain()?.let { k to it } }.toMap()
    is JsonArray -> map { it.toPlain() }
    is JsonNull -> null
    is JsonPrimitive -> if (isString) content else booleanOrNull ?: longOrNull ?: doubleOrNull
}
