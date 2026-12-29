package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.configureAppCheck
import com.example.core.signOutUser
import com.example.ui.CloudListState
import com.example.ui.StudioTab
import com.example.ui.StudioViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CastScreen
import com.example.ui.screens.CinemaScreen
import com.example.ui.screens.DirectorScreen
import com.example.ui.screens.ProjectsExportScreen
import com.example.ui.theme.AnimaxTheme
import com.example.ui.theme.CinemaAmber
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check with launch intent before Compose UI or Firebase operations.
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            AnimaxTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    AppContent()
                }
            }
        }
    }
}

@Composable
private fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (currentUser == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = currentUser!!.uid
        val email = currentUser!!.email.orEmpty()
        key(uid) {
            AnimaxStudioShell(currentUserId = uid, userEmail = email)
        }
    }
}

@Composable
private fun AnimaxStudioShell(
    currentUserId: String,
    userEmail: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val studioViewModel: StudioViewModel = viewModel(
        key = currentUserId,
        factory = StudioViewModel.provideFactory(context),
    )

    val selectedTab by studioViewModel.selectedTab.collectAsStateWithLifecycle()
    val draft by studioViewModel.draft.collectAsStateWithLifecycle()
    val pipelineState by studioViewModel.pipelineState.collectAsStateWithLifecycle()
    val projectsState by studioViewModel.projectsState.collectAsStateWithLifecycle()
    val exportsState by studioViewModel.exportsState.collectAsStateWithLifecycle()
    val exportUiState by studioViewModel.exportState.collectAsStateWithLifecycle()
    val activeProjectId by studioViewModel.activeProjectId.collectAsStateWithLifecycle()
    val generatingShotIds by studioViewModel.generatingShotIds.collectAsStateWithLifecycle()
    val generatingCharIds by studioViewModel.generatingCharIds.collectAsStateWithLifecycle()
    val mediaVersion by studioViewModel.mediaVersion.collectAsStateWithLifecycle()
    val bannerMessage by studioViewModel.bannerMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(bannerMessage) {
        bannerMessage?.let {
            snackbarHostState.showSnackbar(it)
            studioViewModel.dismissBanner()
        }
    }

    val activeProject = remember(projectsState, activeProjectId) {
        val list = (projectsState as? CloudListState.Success)?.items.orEmpty()
        list.firstOrNull { it.id == activeProjectId } ?: list.firstOrNull()
    }

    // Back gesture returns secondary tabs to Director
    BackHandler(enabled = selectedTab != StudioTab.DIRECTOR) {
        studioViewModel.selectTab(StudioTab.DIRECTOR)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    navItems().forEach { item ->
                        val selected = selectedTab == item.tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { studioViewModel.selectTab(item.tab) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.activeIcon else item.inactiveIcon,
                                    contentDescription = stringResource(item.labelRes),
                                )
                            },
                            label = { Text(stringResource(item.labelRes)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = CinemaAmber,
                                selectedTextColor = CinemaAmber,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                            modifier = Modifier.testTag(item.tag),
                        )
                    }
                }
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    containerColor = MaterialTheme.colorScheme.background,
                    modifier = Modifier.weight(1f),
                ) { innerPadding ->
                    StudioTabContent(
                        selectedTab = selectedTab,
                        userEmail = userEmail,
                        draft = draft,
                        pipelineState = pipelineState,
                        activeProject = activeProject,
                        projectsState = projectsState,
                        exportsState = exportsState,
                        exportUiState = exportUiState,
                        generatingShotIds = generatingShotIds,
                        generatingCharIds = generatingCharIds,
                        mediaVersion = mediaVersion,
                        studioViewModel = studioViewModel,
                        onSignOut = {
                            signOutUser(credentialManager, scope)
                        },
                        innerPadding = innerPadding,
                    )
                }
            }
        } else {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        navItems().forEach { item ->
                            val selected = selectedTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { studioViewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.activeIcon else item.inactiveIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CinemaAmber,
                                    selectedTextColor = CinemaAmber,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag(item.tag),
                            )
                        }
                    }
                }
            ) { innerPadding ->
                StudioTabContent(
                    selectedTab = selectedTab,
                    userEmail = userEmail,
                    draft = draft,
                    pipelineState = pipelineState,
                    activeProject = activeProject,
                    projectsState = projectsState,
                    exportsState = exportsState,
                    exportUiState = exportUiState,
                    generatingShotIds = generatingShotIds,
                    generatingCharIds = generatingCharIds,
                    mediaVersion = mediaVersion,
                    studioViewModel = studioViewModel,
                    onSignOut = {
                        signOutUser(credentialManager, scope)
                    },
                    innerPadding = innerPadding,
                )
            }
        }
    }
}

@Composable
private fun StudioTabContent(
    selectedTab: StudioTab,
    userEmail: String,
    draft: com.example.ui.DirectorDraftState,
    pipelineState: com.example.ui.PipelineState,
    activeProject: com.example.data.MovieProject?,
    projectsState: CloudListState<List<com.example.data.MovieProject>>,
    exportsState: CloudListState<List<com.example.data.ExportRecord>>,
    exportUiState: com.example.ui.ExportUiState,
    generatingShotIds: Set<String>,
    generatingCharIds: Set<String>,
    mediaVersion: Int,
    studioViewModel: StudioViewModel,
    onSignOut: () -> Unit,
    innerPadding: androidx.compose.foundation.layout.PaddingValues,
) {
    val context = LocalContext.current
    Crossfade(targetState = selectedTab, label = "tab_crossfade") { tab ->
        when (tab) {
            StudioTab.DIRECTOR -> DirectorScreen(
                draft = draft,
                pipelineState = pipelineState,
                onUpdateDraft = studioViewModel::updateDraft,
                onGenerateClick = { studioViewModel.generateMovie(context) },
                onDismissPipelineError = studioViewModel::resetPipelineState,
                contentPadding = innerPadding,
            )
            StudioTab.CINEMA -> CinemaScreen(
                project = activeProject,
                generatingShotIds = generatingShotIds,
                mediaVersion = mediaVersion,
                onGenerateShotFrame = { p, s -> studioViewModel.generateShotFrame(context, p, s) },
                onGoToDirector = { studioViewModel.selectTab(StudioTab.DIRECTOR) },
                onGoToExport = { studioViewModel.selectTab(StudioTab.EXPORT) },
                contentPadding = innerPadding,
            )
            StudioTab.CAST -> CastScreen(
                project = activeProject,
                generatingCharIds = generatingCharIds,
                mediaVersion = mediaVersion,
                onGeneratePortrait = { p, c -> studioViewModel.generateCharacterPortrait(context, p, c) },
                onAddCharacter = { p, c -> studioViewModel.addCharacter(p, c) },
                onGoToDirector = { studioViewModel.selectTab(StudioTab.DIRECTOR) },
                contentPadding = innerPadding,
            )
            StudioTab.EXPORT -> ProjectsExportScreen(
                userEmail = userEmail,
                activeProject = activeProject,
                projectsState = projectsState,
                exportsState = exportsState,
                exportUiState = exportUiState,
                onSelectProject = { studioViewModel.selectProject(it) },
                onDeleteProject = studioViewModel::deleteProject,
                onExportMp4 = { p, res, fps -> studioViewModel.exportProjectMp4(context, p, res, fps) },
                onDeleteExport = studioViewModel::deleteExport,
                onSignOut = onSignOut,
                contentPadding = innerPadding,
            )
        }
    }
}

private data class NavItem(
    val tab: StudioTab,
    val labelRes: Int,
    val activeIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val inactiveIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val tag: String,
)

private fun navItems() = listOf(
    NavItem(StudioTab.DIRECTOR, R.string.nav_director, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_director"),
    NavItem(StudioTab.CINEMA, R.string.nav_cinema, Icons.Rounded.PlayCircle, Icons.Outlined.PlayCircle, "nav_cinema"),
    NavItem(StudioTab.CAST, R.string.nav_cast, Icons.Rounded.Groups, Icons.Outlined.Groups, "nav_cast"),
    NavItem(StudioTab.EXPORT, R.string.nav_library, Icons.Rounded.FolderCopy, Icons.Outlined.FolderCopy, "nav_export"),
)
