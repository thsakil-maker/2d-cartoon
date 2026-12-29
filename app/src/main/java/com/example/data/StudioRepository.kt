package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class StudioRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access your cloud projects.")

    fun observeProjects(): Flow<List<MovieProject>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/projects"
        emitAll(
            db.collection("users").document(uid).collection("projects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MovieProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeExports(): Flow<List<ExportRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/exports"
        emitAll(
            db.collection("users").document(uid).collection("exports")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ExportRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createProject(project: MovieProject): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("projects")
            val docRef = if (project.id.isNotBlank() && project.id.matches(Regex("^[a-zA-Z0-9_-]{1,128}$"))) {
                col.document(project.id)
            } else {
                col.document()
            }
            docPath = docRef.path
            val payload = projectToMap(project, uid, includeCreatedAt = true)
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProject(project: MovieProject): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/${project.id}"
        return try {
            val uid = requireUserId()
            require(project.id.isNotBlank()) { "Project ID cannot be blank for update." }
            val docRef = db.collection("users").document(uid).collection("projects").document(project.id)
            docPath = docRef.path
            val payload = projectToMap(project, uid, includeCreatedAt = false)
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID cannot be blank." }
            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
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

    suspend fun createExportRecord(record: ExportRecord): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/exports"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("exports").document()
            docPath = docRef.path
            val resolutionNormalized = if (record.resolution == "4k") "4k" else "1080p"
            val payload = mapOf(
                "userId" to uid,
                "projectId" to record.projectId.take(128),
                "projectTitle" to record.projectTitle.take(140).ifBlank { "Untitled Movie" },
                "fileName" to record.fileName.take(180).ifBlank { "animax_export.mp4" },
                "mediaStoreUri" to record.mediaStoreUri.take(500),
                "resolution" to resolutionNormalized,
                "width" to record.width.coerceIn(320L, 4096L),
                "height" to record.height.coerceIn(240L, 4096L),
                "fps" to record.fps.coerceIn(24L, 60L),
                "durationSec" to record.durationSec.coerceIn(1L, 600L),
                "fileSizeBytes" to record.fileSizeBytes.coerceIn(0L, Int.MAX_VALUE.toLong()),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteExportRecord(exportId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/exports/$exportId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("exports").document(exportId)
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

    private fun projectToMap(
        project: MovieProject,
        uid: String,
        includeCreatedAt: Boolean,
    ): Map<String, Any> {
        val statusNorm = when (project.status) {
            "draft", "generating", "ready", "exported" -> project.status
            else -> "ready"
        }
        val resNorm = if (project.resolution == "4k") "4k" else "1080p"
        val map = mutableMapOf<String, Any>(
            "title" to project.title.trim().take(140).ifBlank { "Untitled Film" },
            "logline" to project.logline.trim().take(600),
            "script" to project.script.trim().take(20000).ifBlank { "A cinematic 2.5D animated tale." },
            "genre" to project.genre.trim().take(60),
            "artStyle" to project.artStyle.trim().take(80),
            "voiceLanguage" to project.voiceLanguage.trim().take(60),
            "voiceGender" to project.voiceGender.trim().take(40),
            "musicMood" to project.musicMood.trim().take(80),
            "targetDurationSec" to project.targetDurationSec.coerceIn(10L, 600L),
            "resolution" to resNorm,
            "fps" to project.fps.coerceIn(24L, 60L),
            "codec" to project.codec.trim().take(32).ifBlank { "H.264" },
            "status" to statusNorm,
            "characters" to project.characters.take(16).map { characterToMap(it) },
            "environments" to project.environments.take(16).map { environmentToMap(it) },
            "scenes" to project.scenes.take(30).map { sceneToMap(it) },
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (includeCreatedAt) {
            map["userId"] = uid
            map["createdAt"] = FieldValue.serverTimestamp()
        }
        return map
    }

    private fun characterToMap(c: CharacterProfile): Map<String, Any> = mapOf(
        "id" to c.id,
        "name" to c.name,
        "role" to c.role,
        "age" to c.age,
        "height" to c.height,
        "bodyShape" to c.bodyShape,
        "face" to c.face,
        "hair" to c.hair,
        "clothes" to c.clothes,
        "accessories" to c.accessories,
        "voiceTone" to c.voiceTone,
        "expressionProfile" to c.expressionProfile,
        "movementProfile" to c.movementProfile,
        "lipSyncStyle" to c.lipSyncStyle,
        "accentColorHex" to c.accentColorHex,
        "localPortraitKey" to c.localPortraitKey,
    )

    private fun environmentToMap(e: EnvironmentSpec): Map<String, Any> = mapOf(
        "id" to e.id,
        "name" to e.name,
        "description" to e.description,
        "lighting" to e.lighting,
        "weather" to e.weather,
        "paletteHex" to e.paletteHex,
        "localBgKey" to e.localBgKey,
    )

    private fun sceneToMap(s: MovieScene): Map<String, Any> = mapOf(
        "id" to s.id,
        "sceneNumber" to s.sceneNumber,
        "title" to s.title,
        "summary" to s.summary,
        "environmentId" to s.environmentId,
        "mood" to s.mood,
        "transitionOut" to s.transitionOut,
        "shots" to s.shots.map { shotToMap(it) },
    )

    private fun shotToMap(sh: CinematicShot): Map<String, Any> = mapOf(
        "id" to sh.id,
        "shotNumber" to sh.shotNumber,
        "sceneNumber" to sh.sceneNumber,
        "title" to sh.title,
        "durationSec" to sh.durationSec.coerceIn(2L, 30L),
        "cameraShotType" to sh.cameraShotType,
        "cameraMovement" to sh.cameraMovement,
        "parallaxDepth" to sh.parallaxDepth,
        "lighting" to sh.lighting,
        "weatherFx" to sh.weatherFx,
        "particles" to sh.particles,
        "clothHairPhysics" to sh.clothHairPhysics,
        "characterIds" to sh.characterIds,
        "actionDirection" to sh.actionDirection,
        "facialExpression" to sh.facialExpression,
        "eyeMovement" to sh.eyeMovement,
        "handGesture" to sh.handGesture,
        "locomotion" to sh.locomotion,
        "dialogueSpeaker" to sh.dialogueSpeaker,
        "dialogueText" to sh.dialogueText,
        "emotion" to sh.emotion,
        "subtitleText" to sh.subtitleText,
        "sfxTags" to sh.sfxTags,
        "musicCue" to sh.musicCue,
        "imagePrompt" to sh.imagePrompt,
        "transitionIn" to sh.transitionIn,
        "localFrameKey" to sh.localFrameKey,
    )
}
