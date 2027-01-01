package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.game.GameMode
import com.example.game.GameState
import com.example.game.ScenarioType
import com.example.game.TurnPhase
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class SavedGameSlot(
    @DocumentId val id: String = "",
    val title: String = "",
    val summaryLine: String = "",
    val mode: String = GameMode.SOLO_VS_AI.name,
    val scenario: String = ScenarioType.STANDARD_ATTRITION.name,
    val day: Long = 1L,
    val cycleIndex: Long = 0L,
    val phase: String = TurnPhase.OCCUPATION.name,
    val gameOver: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class SavedGameRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Commander must sign in with Google before accessing cloud saves.")
        check(uid == expectedUserId) { "Signed-in commander changed; refusing cross-user access." }
        return uid
    }

    fun observeSavedGames(userId: String): Flow<List<SavedGameSlot>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/savedGames"
        emitAll(
            db.collection("users").document(uid).collection("savedGames")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedGameSlot::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveGame(
        userId: String,
        state: GameState,
        rawTitle: String,
        existingSaveId: String? = null
    ): Result<String> {
        var docPath = "users/$userId/savedGames"
        return try {
            val uid = requireUserId(userId)
            val cleanTitle = rawTitle.trim().take(80).ifEmpty {
                "Day ${state.day} · ${state.currentCycleSlot.fullLabel}"
            }
            val collection = db.collection("users").document(uid).collection("savedGames")
            val docRef = if (!existingSaveId.isNullOrBlank()) {
                collection.document(existingSaveId)
            } else {
                collection.document()
            }
            docPath = docRef.path

            val baseFields = SavedGameCodec.encode(state, cleanTitle)

            if (!existingSaveId.isNullOrBlank()) {
                val updatePayload = baseFields + ("updatedAt" to FieldValue.serverTimestamp())
                docRef.update(updatePayload).await()
            } else {
                val createPayload = baseFields + mapOf(
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (existingSaveId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun loadGame(userId: String, saveId: String): Result<GameState> {
        val docPath = "users/$userId/savedGames/$saveId"
        return try {
            val uid = requireUserId(userId)
            require(saveId.isNotBlank()) { "Save ID must not be blank" }
            val snapshot = db.collection("users").document(uid)
                .collection("savedGames").document(saveId)
                .get()
                .await()
            val data = snapshot.data
                ?: return Result.failure(IllegalStateException("Saved battle no longer exists."))
            Result.success(SavedGameCodec.decode(data))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSavedGame(userId: String, saveId: String): Result<Unit> {
        val docPath = "users/$userId/savedGames/$saveId"
        return try {
            val uid = requireUserId(userId)
            require(saveId.isNotBlank()) { "Save ID must not be blank" }
            db.collection("users").document(uid)
                .collection("savedGames").document(saveId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
