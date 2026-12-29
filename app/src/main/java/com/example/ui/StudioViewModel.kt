package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.AnimaxAiEngine
import com.example.ai.StoryGenerationRequest
import com.example.core.MediaStorageHelper
import com.example.data.CharacterProfile
import com.example.data.CinematicShot
import com.example.data.ExportRecord
import com.example.data.MovieProject
import com.example.data.StudioRepository
import com.example.data.flattenedShots
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "StudioViewModel"

sealed interface CloudListState<out T> {
    data object Loading : CloudListState<Nothing>
    data class Success<T>(val items: T) : CloudListState<T>
    data class Error(val message: String) : CloudListState<Nothing>
}

data class DirectorDraftState(
    val title: String = "",
    val script: String = "",
    val characterNotes: String = "",
    val backgroundNotes: String = "",
    val voiceLanguage: String = "English",
    val voiceGender: String = "Dual-Cast",
    val artStyle: String = "2.5D Anime Cinema",
    val musicMood: String = "Orchestral Epic",
    val targetDurationSec: Long = 60L,
    val resolution: String = "1080p",
    val characterRefUris: List<Uri> = emptyList(),
    val backgroundRefUris: List<Uri> = emptyList(),
)

sealed interface PipelineState {
    data object Idle : PipelineState
    data class Running(val stage: String, val progressHint: Float = 0.35f) : PipelineState
    data class Completed(val projectTitle: String) : PipelineState
    data class Failed(val message: String) : PipelineState
}

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Rendering(val progress: Float, val statusLabel: String) : ExportUiState
    data class Done(
        val fileName: String,
        val mediaStoreUri: String,
        val width: Int,
        val height: Int,
        val fps: Int,
        val fileSizeBytes: Long,
        val encoderNote: String,
    ) : ExportUiState
    data class Failed(val message: String) : ExportUiState
}

enum class StudioTab {
    DIRECTOR,
    CINEMA,
    CAST,
    EXPORT,
}

class StudioViewModel(
    private val repository: StudioRepository,
    private val aiEngine: AnimaxAiEngine,
) : ViewModel() {

    val projectsState: StateFlow<CloudListState<List<MovieProject>>> =
        repository.observeProjects()
            .map<List<MovieProject>, CloudListState<List<MovieProject>>> { list ->
                if (_activeProjectId.value.isBlank() && list.isNotEmpty()) {
                    _activeProjectId.value = list.first().id
                }
                CloudListState.Success(list)
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                emit(CloudListState.Error(root.message ?: "Failed to load movie projects."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = CloudListState.Loading,
            )

    val exportsState: StateFlow<CloudListState<List<ExportRecord>>> =
        repository.observeExports()
            .map<List<ExportRecord>, CloudListState<List<ExportRecord>>> { CloudListState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                emit(CloudListState.Error(root.message ?: "Failed to load export history."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = CloudListState.Loading,
            )

    private val _selectedTab = MutableStateFlow(StudioTab.DIRECTOR)
    val selectedTab: StateFlow<StudioTab> = _selectedTab.asStateFlow()

    private val _activeProjectId = MutableStateFlow("")
    val activeProjectId: StateFlow<String> = _activeProjectId.asStateFlow()

    private val _draft = MutableStateFlow(DirectorDraftState())
    val draft: StateFlow<DirectorDraftState> = _draft.asStateFlow()

    private val _pipelineState = MutableStateFlow<PipelineState>(PipelineState.Idle)
    val pipelineState: StateFlow<PipelineState> = _pipelineState.asStateFlow()

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _generatingShotIds = MutableStateFlow<Set<String>>(emptySet())
    val generatingShotIds: StateFlow<Set<String>> = _generatingShotIds.asStateFlow()

    private val _generatingCharIds = MutableStateFlow<Set<String>>(emptySet())
    val generatingCharIds: StateFlow<Set<String>> = _generatingCharIds.asStateFlow()

    private val _mediaVersion = MutableStateFlow(0)
    val mediaVersion: StateFlow<Int> = _mediaVersion.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    fun selectTab(tab: StudioTab) {
        _selectedTab.value = tab
    }

    fun selectProject(projectId: String, navigateToCinema: Boolean = true) {
        _activeProjectId.value = projectId
        if (navigateToCinema) {
            _selectedTab.value = StudioTab.CINEMA
        }
    }

    fun updateDraft(transform: (DirectorDraftState) -> DirectorDraftState) {
        _draft.update(transform)
    }

    fun dismissBanner() {
        _bannerMessage.value = null
    }

    fun resetPipelineState() {
        _pipelineState.value = PipelineState.Idle
    }

    fun resetExportState() {
        _exportState.value = ExportUiState.Idle
    }

    fun generateMovie(context: Context) {
        val current = _draft.value
        if (current.script.isBlank()) {
            _pipelineState.value = PipelineState.Failed("Enter a story script or tap a genre starter above.")
            return
        }
        viewModelScope.launch {
            _pipelineState.value = PipelineState.Running("Analyzing story & character continuity...", 0.18f)
            try {
                val charBitmaps = withContext(Dispatchers.IO) {
                    current.characterRefUris.mapNotNull { MediaStorageHelper.decodeScaledBitmapFromUri(context, it, 768) }
                }
                val bgBitmaps = withContext(Dispatchers.IO) {
                    current.backgroundRefUris.mapNotNull { MediaStorageHelper.decodeScaledBitmapFromUri(context, it, 768) }
                }
                val generated = aiEngine.generateMovieBlueprint(
                    request = StoryGenerationRequest(
                        title = current.title.trim(),
                        script = current.script.trim(),
                        characterNotes = current.characterNotes.trim(),
                        backgroundNotes = current.backgroundNotes.trim(),
                        voiceLanguage = current.voiceLanguage,
                        voiceGender = current.voiceGender,
                        artStyle = current.artStyle,
                        musicMood = current.musicMood,
                        targetDurationSec = current.targetDurationSec,
                        resolution = current.resolution,
                        characterRefBitmaps = charBitmaps,
                        backgroundRefBitmaps = bgBitmaps,
                    ),
                    onStageUpdate = { stage ->
                        val p = when {
                            "Directing" in stage -> 0.48f
                            "Synchronizing" in stage -> 0.72f
                            "Assembling" in stage -> 0.88f
                            else -> 0.25f
                        }
                        _pipelineState.value = PipelineState.Running(stage, p)
                    }
                )
                _pipelineState.value = PipelineState.Running("Saving movie to your cloud studio...", 0.94f)
                val saveRes = repository.createProject(generated)
                saveRes.fold(
                    onSuccess = { newId ->
                        _activeProjectId.value = newId
                        _pipelineState.value = PipelineState.Completed(generated.title)
                        _bannerMessage.value = "Generated \"${generated.title}\" with ${generated.flattenedShots().size} cinematic shots."
                        _selectedTab.value = StudioTab.CINEMA
                    },
                    onFailure = { e ->
                        _pipelineState.value = PipelineState.Failed(
                            e.localizedMessage ?: "Failed to save movie project to Firestore."
                        )
                    }
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Movie generation timed out", e)
                _pipelineState.value = PipelineState.Failed("AI Director timed out. Please retry with a slightly shorter script.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Movie generation failed", e)
                _pipelineState.value = PipelineState.Failed(e.localizedMessage ?: "Movie generation failed.")
            }
        }
    }

    fun generateShotFrame(context: Context, project: MovieProject, shot: CinematicShot) {
        if (shot.id in _generatingShotIds.value) return
        viewModelScope.launch {
            _generatingShotIds.update { it + shot.id }
            try {
                val charRefs = withContext(Dispatchers.IO) {
                    project.characters
                        .filter { shot.characterIds.contains(it.id) && it.localPortraitKey.isNotBlank() }
                        .mapNotNull { MediaStorageHelper.loadBitmap(context, project.id, it.localPortraitKey) }
                }
                val bmp: Bitmap = aiEngine.generateShotKeyframe(project, shot, charRefs)
                val savedKey = withContext(Dispatchers.IO) {
                    MediaStorageHelper.saveBitmap(context, project.id, "shot_${shot.shotNumber}_${shot.id}.jpg", bmp)
                }
                val updatedScenes = project.scenes.map { scene ->
                    scene.copy(
                        shots = scene.shots.map { s ->
                            if (s.id == shot.id) s.copy(localFrameKey = savedKey) else s
                        }
                    )
                }
                repository.updateProject(project.copy(scenes = updatedScenes))
                _mediaVersion.update { it + 1 }
                _bannerMessage.value = "Generated 2.5D frame for Shot ${shot.shotNumber}."
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Keyframe generation timed out", e)
                _bannerMessage.value = "Frame generation timed out after 60s. Try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Keyframe generation failed", e)
                _bannerMessage.value = e.localizedMessage ?: "Failed to generate keyframe image."
            } finally {
                _generatingShotIds.update { it - shot.id }
            }
        }
    }

    fun generateCharacterPortrait(context: Context, project: MovieProject, character: CharacterProfile) {
        if (character.id in _generatingCharIds.value) return
        viewModelScope.launch {
            _generatingCharIds.update { it + character.id }
            try {
                val bmp = aiEngine.generateCharacterPortrait(project, character)
                val savedKey = withContext(Dispatchers.IO) {
                    MediaStorageHelper.saveBitmap(context, project.id, "char_${character.id}.jpg", bmp)
                }
                val updatedChars = project.characters.map { c ->
                    if (c.id == character.id) c.copy(localPortraitKey = savedKey) else c
                }
                repository.updateProject(project.copy(characters = updatedChars))
                _mediaVersion.update { it + 1 }
                _bannerMessage.value = "Locked model portrait for ${character.name}."
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Portrait generation timed out", e)
                _bannerMessage.value = "Portrait generation timed out after 60s."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Portrait generation failed", e)
                _bannerMessage.value = e.localizedMessage ?: "Failed to generate character portrait."
            } finally {
                _generatingCharIds.update { it - character.id }
            }
        }
    }

    fun updateCharacter(project: MovieProject, updated: CharacterProfile) {
        viewModelScope.launch {
            val updatedChars = project.characters.map { if (it.id == updated.id) updated else it }
            val result = repository.updateProject(project.copy(characters = updatedChars))
            if (result.isFailure) {
                _bannerMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to update character."
            } else {
                _bannerMessage.value = "Saved locked profile for ${updated.name}."
            }
        }
    }

    fun addCharacter(project: MovieProject, character: CharacterProfile) {
        if (project.characters.size >= 16) {
            _bannerMessage.value = "Maximum of 16 locked characters per film."
            return
        }
        viewModelScope.launch {
            val next = project.characters + character.copy(id = "char_${System.currentTimeMillis() % 100000}")
            val result = repository.updateProject(project.copy(characters = next))
            if (result.isFailure) {
                _bannerMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to add character."
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            val res = repository.deleteProject(projectId)
            if (res.isSuccess) {
                if (_activeProjectId.value == projectId) _activeProjectId.value = ""
                _bannerMessage.value = "Project deleted."
            } else {
                _bannerMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to delete project."
            }
        }
    }

    fun exportProjectMp4(
        context: Context,
        project: MovieProject,
        resolution: String,
        fps: Int,
    ) {
        viewModelScope.launch {
            _exportState.value = ExportUiState.Rendering(0.02f, "Initializing H.264 MediaCodec encoder...")
            try {
                val res = com.example.export.Mp4MovieExporter.exportProjectToMp4(
                    context = context,
                    project = project,
                    requestedResolution = resolution,
                    requestedFps = fps,
                    onProgress = { pct, label ->
                        _exportState.value = ExportUiState.Rendering(pct, label)
                    }
                )
                repository.createExportRecord(
                    ExportRecord(
                        projectId = project.id,
                        projectTitle = project.title,
                        fileName = res.outputFile.name,
                        mediaStoreUri = res.mediaStoreUri,
                        resolution = if (resolution == "4k") "4k" else "1080p",
                        width = res.width.toLong(),
                        height = res.height.toLong(),
                        fps = res.fps.toLong(),
                        durationSec = res.durationSec.toLong(),
                        fileSizeBytes = res.fileSizeBytes,
                    )
                )
                repository.updateProject(project.copy(status = "exported", resolution = if (resolution == "4k") "4k" else "1080p"))
                _exportState.value = ExportUiState.Done(
                    fileName = res.outputFile.name,
                    mediaStoreUri = res.mediaStoreUri,
                    width = res.width,
                    height = res.height,
                    fps = res.fps,
                    fileSizeBytes = res.fileSizeBytes,
                    encoderNote = res.encoderNote,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "MP4 export failed", e)
                _exportState.value = ExportUiState.Failed(
                    e.localizedMessage ?: "Failed to render MP4 movie."
                )
            }
        }
    }

    fun deleteExport(exportId: String) {
        viewModelScope.launch {
            repository.deleteExportRecord(exportId)
        }
    }

    companion object {
        fun provideFactory(context: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appContext = context.applicationContext
                StudioViewModel(
                    repository = StudioRepository(appContext),
                    aiEngine = AnimaxAiEngine(),
                )
            }
        }
    }
}
