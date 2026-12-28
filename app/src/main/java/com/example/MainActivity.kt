package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.FaruAiService
import com.example.data.FaruRepository
import com.example.data.GuestLocalStore
import com.example.data.GuestSession
import com.example.data.LocalImageStore
import com.example.data.UiState
import com.example.data.configureAppCheck
import com.example.state.FaruViewModel
import com.example.state.attemptAutoSignIn
import com.example.ui.components.BottomNavTab
import com.example.ui.components.FaruAmbientBackground
import com.example.ui.components.FaruBottomBar
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DocumentReaderScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ImageGeneratorScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.theme.FaruAiTheme
import com.example.voice.FaruVoiceManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

enum class FaruScreen {
    HOME,
    CHAT,
    VOICE,
    IMAGE_GEN,
    DOC_READER,
    MEMORY,
    HISTORY,
    SETTINGS
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // CRITICAL: Configure App Check with launch intent BEFORE Compose UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            FaruAiTheme {
                FaruAppRoot()
            }
        }
    }
}

@Composable
private fun FaruAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val guestStore = remember(context) { GuestLocalStore(context.applicationContext) }

    var showSplash by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var guestSession by remember { mutableStateOf(guestStore.getActiveSession()) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser != null) {
                guestStore.clearActiveSession()
                guestSession = null
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null && guestSession == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    guestStore.clearActiveSession()
                    guestSession = null
                    currentUser = Firebase.auth.currentUser
                },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    when {
        showSplash -> SplashScreen(onFinished = { showSplash = false })
        currentUser == null && guestSession == null -> AuthScreen(
            guestStore = guestStore,
            onAuthSuccess = {
                guestStore.clearActiveSession()
                guestSession = null
                currentUser = Firebase.auth.currentUser
            },
            onGuestSignIn = { rawId, rawName ->
                guestSession = guestStore.startSession(rawId, rawName)
            }
        )
        else -> {
            val isGuest = currentUser == null
            val activeUserId = if (isGuest) guestSession!!.guestId else currentUser!!.uid
            val activeDisplayName = if (isGuest) guestSession!!.displayName else (currentUser!!.displayName ?: "Friend")
            val activeEmail = if (isGuest) null else currentUser!!.email
            val activePhotoUrl = if (isGuest) null else currentUser!!.photoUrl?.toString()

            key(activeUserId, isGuest) {
                AuthenticatedFaruApp(
                    currentUserId = activeUserId,
                    displayName = activeDisplayName,
                    email = activeEmail,
                    photoUrl = activePhotoUrl,
                    isGuestMode = isGuest,
                    guestStore = if (isGuest) guestStore else null,
                    onSignedOut = {
                        if (isGuest) {
                            guestStore.clearActiveSession()
                            guestSession = null
                        } else {
                            currentUser = Firebase.auth.currentUser
                        }
                    },
                    onLinkedWithGoogle = {
                        guestStore.clearActiveSession()
                        guestSession = null
                        currentUser = Firebase.auth.currentUser
                    }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedFaruApp(
    currentUserId: String,
    displayName: String,
    email: String?,
    photoUrl: String?,
    isGuestMode: Boolean,
    guestStore: GuestLocalStore?,
    onSignedOut: () -> Unit,
    onLinkedWithGoogle: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext

    val voiceManager = remember(currentUserId) { FaruVoiceManager(appContext) }
    DisposableEffect(voiceManager) {
        onDispose { voiceManager.release() }
    }

    val viewModel: FaruViewModel = viewModel(
        key = "${currentUserId}_$isGuestMode",
        factory = remember(currentUserId, isGuestMode, voiceManager) {
            val repo = if (isGuestMode && guestStore != null) {
                FaruRepository(db = null, guestStore = guestStore)
            } else {
                val dbId = appContext.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                FaruRepository(db = db)
            }
            val aiService = FaruAiService()
            val imageStore = LocalImageStore(appContext)
            FaruViewModel.provideFactory(
                repository = repo,
                aiService = aiService,
                imageStore = imageStore,
                voiceManager = voiceManager,
                currentUserId = currentUserId,
                displayName = displayName,
                email = email,
                photoUrl = photoUrl
            )
        }
    )

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var currentScreen by remember { mutableStateOf(FaruScreen.HOME) }
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val memoryCount = (memoriesState as? UiState.Success)?.data?.size ?: 0
    val conversationCount = (conversationsState as? UiState.Success)?.data?.size ?: 0

    val showBottomBar = currentScreen in setOf(
        FaruScreen.HOME, FaruScreen.HISTORY, FaruScreen.MEMORY, FaruScreen.SETTINGS
    )

    val activeTab = when (currentScreen) {
        FaruScreen.HOME -> BottomNavTab.HOME
        FaruScreen.HISTORY -> BottomNavTab.HISTORY
        FaruScreen.MEMORY -> BottomNavTab.MEMORY
        FaruScreen.SETTINGS -> BottomNavTab.SETTINGS
        else -> BottomNavTab.HOME
    }

    FaruAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .statusBarsPadding()
            ) {
                Crossfade(targetState = currentScreen, label = "screen_crossfade") { screen ->
                    when (screen) {
                        FaruScreen.HOME -> DashboardScreen(
                            userDisplayName = displayName,
                            profile = profile,
                            memoryCount = memoryCount,
                            conversationCount = conversationCount,
                            onOpenChat = { currentScreen = FaruScreen.CHAT },
                            onOpenVoice = { currentScreen = FaruScreen.VOICE },
                            onOpenImageGen = { currentScreen = FaruScreen.IMAGE_GEN },
                            onOpenDocReader = { currentScreen = FaruScreen.DOC_READER },
                            onOpenMemory = { currentScreen = FaruScreen.MEMORY },
                            onOpenHistory = { currentScreen = FaruScreen.HISTORY },
                            onOpenSettings = { currentScreen = FaruScreen.SETTINGS }
                        )
                        FaruScreen.CHAT -> ChatScreen(
                            viewModel = viewModel,
                            onBack = { currentScreen = FaruScreen.HOME }
                        )
                        FaruScreen.VOICE -> VoiceAssistantScreen(
                            viewModel = viewModel,
                            onBack = { currentScreen = FaruScreen.HOME }
                        )
                        FaruScreen.IMAGE_GEN -> ImageGeneratorScreen(
                            viewModel = viewModel,
                            onBack = { currentScreen = FaruScreen.HOME }
                        )
                        FaruScreen.DOC_READER -> DocumentReaderScreen(
                            viewModel = viewModel,
                            onBack = { currentScreen = FaruScreen.HOME }
                        )
                        FaruScreen.MEMORY -> MemoryScreen(
                            viewModel = viewModel,
                            onBack = { currentScreen = FaruScreen.HOME }
                        )
                        FaruScreen.HISTORY -> HistoryScreen(
                            viewModel = viewModel,
                            onBack = { currentScreen = FaruScreen.HOME },
                            onOpenConversation = { conv ->
                                viewModel.openConversation(conv)
                                currentScreen = FaruScreen.CHAT
                            },
                            onStartNewChat = {
                                viewModel.startNewChat()
                                currentScreen = FaruScreen.CHAT
                            }
                        )
                        FaruScreen.SETTINGS -> SettingsScreen(
                            viewModel = viewModel,
                            userEmail = email,
                            isGuestMode = isGuestMode,
                            guestId = if (isGuestMode) currentUserId else null,
                            onBack = { currentScreen = FaruScreen.HOME },
                            onSignedOut = onSignedOut,
                            onLinkedWithGoogle = onLinkedWithGoogle
                        )
                    }
                }

                if (showBottomBar) {
                    FaruBottomBar(
                        activeTab = activeTab,
                        onSelectTab = { tab ->
                            currentScreen = when (tab) {
                                BottomNavTab.HOME -> FaruScreen.HOME
                                BottomNavTab.HISTORY -> FaruScreen.HISTORY
                                BottomNavTab.MEMORY -> FaruScreen.MEMORY
                                BottomNavTab.SETTINGS -> FaruScreen.SETTINGS
                            }
                        },
                        onMicClick = { currentScreen = FaruScreen.VOICE },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }
}
