package com.example.firebase

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AiStoryBibleRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("Please sign in with Google before accessing AI Story Bibles.")
  }

  fun observeBibles(userId: String): Flow<List<AiStoryBible>> = flow {
    val uid = auth.currentUser?.uid
    if (uid.isNullOrBlank() || uid != userId) {
      emit(emptyList())
      return@flow
    }
    val path = "users/$userId/aiStoryBibles"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("aiStoryBibles")
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(AiStoryBible::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun saveBible(bible: AiStoryBible): Result<String> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/aiStoryBibles"
    return try {
      val uid = requireUserId()
      val cleanTitle = bible.title.trim().take(120).ifBlank { "Untitled Anime Story" }
      val cleanScript = bible.scriptText.trim().take(5000)
      require(cleanScript.isNotEmpty()) { "Story script must not be empty." }
      val cleanStyle = bible.animeStyle.trim().take(500).ifBlank { "Modern Anime" }
      val cleanHero = bible.heroDescription.trim().take(1000)
      val cleanVillain = bible.villainDescription.trim().take(1000)
      val cleanSetting = bible.settingDescription.trim().take(1000)
      val safeFps = bible.fps.coerceIn(1, 60)
      val safeTotal = bible.targetTotalFrames.coerceIn(1, 1000)
      val safeKeyframes = bible.keyframeCount.coerceIn(1, 24)

      val colRef = db.collection("users").document(uid).collection("aiStoryBibles")
      if (bible.id.isBlank()) {
        val docRef = colRef.document()
        docPath = docRef.path
        val payload =
          mapOf(
            "userId" to uid,
            "title" to cleanTitle,
            "scriptText" to cleanScript,
            "animeStyle" to cleanStyle,
            "heroDescription" to cleanHero,
            "villainDescription" to cleanVillain,
            "settingDescription" to cleanSetting,
            "fps" to safeFps,
            "targetTotalFrames" to safeTotal,
            "keyframeCount" to safeKeyframes,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        docRef.set(payload).await()
        Result.success(docRef.id)
      } else {
        val docRef = colRef.document(bible.id)
        docPath = docRef.path
        docRef
          .update(
            mapOf(
              "title" to cleanTitle,
              "scriptText" to cleanScript,
              "animeStyle" to cleanStyle,
              "heroDescription" to cleanHero,
              "villainDescription" to cleanVillain,
              "settingDescription" to cleanSetting,
              "fps" to safeFps,
              "targetTotalFrames" to safeTotal,
              "keyframeCount" to safeKeyframes,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
        Result.success(docRef.id)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, if (bible.id.isBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteBible(bibleId: String): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/aiStoryBibles/$bibleId"
    return try {
      val uid = requireUserId()
      require(bibleId.isNotBlank()) { "Bible ID is required" }
      val docRef = db.collection("users").document(uid).collection("aiStoryBibles").document(bibleId)
      docPath = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }
}
