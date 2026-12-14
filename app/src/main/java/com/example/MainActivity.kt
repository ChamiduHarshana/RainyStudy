package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.models.UiState
import com.example.services.AuthService
import com.example.services.AuthSession
import com.example.services.CalmAudioService
import com.example.services.FirebaseGuestAuthService
import com.example.services.FirestoreStudyRoomService
import com.example.services.LocalInsightsStore
import com.example.services.LocalPreferencesService
import com.example.services.LocalSimulatedRoomService
import com.example.services.LocalStudyStore
import com.example.services.NetworkConnectivityObserver
import com.example.services.OfflineSyncQueue
import com.example.services.StudyRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.components.DistractionCheckInDialog
import com.example.ui.components.GlassCard
import com.example.ui.components.MiniTimerHud
import com.example.ui.components.RainyFocusBackground
import com.example.ui.components.ThemeSwitcherSheet
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.FocusTimerScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SoundscapeScreen
import com.example.ui.screens.StudyAnalyticsScreen
import com.example.ui.screens.StudyHubScreen
import com.example.ui.screens.StudyRoomsScreen
import com.example.ui.theme.AppThemeOption
import com.example.ui.theme.AtmosphereConfiguration
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.RainyFocusTheme
import com.example.viewmodel.AiAssistantViewModel
import com.example.viewmodel.RainyFocusViewModel
import com.example.viewmodel.SoundscapeViewModel
import com.example.viewmodel.StudyRoomsViewModel
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

const val ROUTE_FOCUS = "focus_timer"
const val ROUTE_STUDY = "study_hub"
const val ROUTE_FILES = "files"
const val ROUTE_ROOMS = "study_rooms"
const val ROUTE_PROFILE = "profile"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_ANALYTICS = "study_analytics"
const val ROUTE_SOUNDS = "soundscape"

private data class NavDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val PRIMARY_BOTTOM_DESTINATIONS = listOf(
    NavDestination(ROUTE_FOCUS, "Focus", Icons.Rounded.Timer),
    NavDestination(ROUTE_STUDY, "Study", Icons.Rounded.Style),
    NavDestination(ROUTE_FILES, "Files", Icons.Rounded.FolderCopy),
    NavDestination(ROUTE_ROOMS, "Rooms", Icons.Rounded.Groups),
    NavDestination(ROUTE_PROFILE, "Profile", Icons.Rounded.Person),
)

private val ALL_DESTINATIONS = listOf(
    NavDestination(ROUTE_FOCUS, "Focus", Icons.Rounded.Timer),
    NavDestination(ROUTE_STUDY, "Study", Icons.Rounded.Style),
    NavDestination(ROUTE_FILES, "Files", Icons.Rounded.FolderCopy),
    NavDestination(ROUTE_ROOMS, "Rooms", Icons.Rounded.Groups),
    NavDestination(ROUTE_SOUNDS, "Sounds", Icons.Rounded.Headphones),
    NavDestination(ROUTE_ANALYTICS, "Insights", Icons.Rounded.BarChart),
    NavDestination(ROUTE_PROFILE, "Profile", Icons.Rounded.Person),
)

class MainActivity : ComponentActivity() {
    private val audioEngine by lazy { CalmAudioService(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RainyFocusAppRoot(audioEngine = audioEngine)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            audioEngine.release()
        }
    }
}

@Composable
fun RainyFocusAppRoot(audioEngine: CalmAudioService) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember(context) { LocalPreferencesService(context.applicationContext) }
    val localStore = remember(context) { LocalStudyStore(context.applicationContext) }
    val authService: AuthService = remember(preferences) {
        FirebaseGuestAuthService(preferences = preferences)
    }

    val localTheme by preferences.selectedThemeFlow.collectAsStateWithLifecycle(initialValue = AppThemeOption.RAINY)
    val localAtmosphere by preferences.atmosphereConfigFlow.collectAsStateWithLifecycle(initialValue = AtmosphereConfiguration())
    val session by authService.sessionState.collectAsStateWithLifecycle()
    var activeShellAtmosphere by remember { mutableStateOf<AtmosphereConfiguration?>(null) }
    var isSoundPlayingRoot by remember { mutableStateOf(false) }

    LaunchedEffect(session) {
        if (session is AuthSession.SignedOut) {
            audioEngine.pauseAll()
            activeShellAtmosphere = null
            isSoundPlayingRoot = false
        }
    }

    val effectiveRootAtmosphere = activeShellAtmosphere ?: localAtmosphere

    RainyFocusTheme(atmosphere = effectiveRootAtmosphere) {
        RainyFocusBackground(
            atmosphere = effectiveRootAtmosphere,
            soundBoost = if (isSoundPlayingRoot) 0.25f else 0f,
        ) {
            when (val activeSession = session) {
                AuthSession.Loading -> {
                    val palette = LocalGlassPalette.current
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accentPrimary)
                    }
                }

                AuthSession.SignedOut -> {
                    AuthScreen(
                        authService = authService,
                        selectedTheme = localTheme,
                        onSelectTheme = { opt -> scope.launch { preferences.saveTheme(opt, resetMix = true) } },
                    )
                }

                is AuthSession.Guest, is AuthSession.Google -> {
                    key(activeSession.sessionKey) {
                        AuthenticatedRainyFocusShell(
                            session = activeSession,
                            authService = authService,
                            preferences = preferences,
                            localStore = localStore,
                            audioEngine = audioEngine,
                            onAtmosphereResolved = { activeShellAtmosphere = it },
                            onSoundPlayingChanged = { isSoundPlayingRoot = it },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedRainyFocusShell(
    session: AuthSession,
    authService: AuthService,
    preferences: LocalPreferencesService,
    localStore: LocalStudyStore,
    audioEngine: CalmAudioService,
    onAtmosphereResolved: (AtmosphereConfiguration) -> Unit,
    onSoundPlayingChanged: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUserId = session.sessionKey
    val isGuestMode = session.isGuest

    val insightsStore = remember(context, currentUserId) {
        LocalInsightsStore(context.applicationContext, currentUserId)
    }
    val offlineSyncQueue = remember(context, currentUserId) {
        OfflineSyncQueue(context.applicationContext, currentUserId)
    }
    val connectivityObserver = remember(context) {
        NetworkConnectivityObserver(context.applicationContext)
    }
    DisposableEffect(connectivityObserver) {
        onDispose { connectivityObserver.unregister() }
    }

    val mainViewModel: RainyFocusViewModel = viewModel(
        key = "main_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                RainyFocusViewModel(
                    repository = StudyRepository(
                        dbProvider = {
                            FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                        },
                        localStore = localStore,
                        isGuestMode = isGuestMode,
                    ),
                    preferences = preferences,
                    insightsStore = insightsStore,
                    audioEngine = audioEngine,
                    currentUserId = currentUserId,
                    offlineSyncQueue = offlineSyncQueue,
                    connectivityObserver = connectivityObserver,
                    isGuestMode = isGuestMode,
                )
            }
        },
    )

    val initialRoomUserName = when (session) {
        is AuthSession.Guest -> session.displayName
        is AuthSession.Google -> session.displayName
        else -> "Rainy Scholar"
    }

    val roomsViewModel: StudyRoomsViewModel = viewModel(
        key = "rooms_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val liveService = if (isGuestMode) {
                    null
                } else {
                    FirestoreStudyRoomService(
                        dbProvider = {
                            FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                        },
                        currentUserId = currentUserId,
                    )
                }
                val localService = LocalSimulatedRoomService(
                    currentUserId = currentUserId,
                    defaultUserName = initialRoomUserName,
                )
                StudyRoomsViewModel(
                    liveService = liveService,
                    localService = localService,
                    currentUserId = currentUserId,
                    isGuestMode = isGuestMode,
                    offlineSyncQueue = offlineSyncQueue,
                    connectivityObserver = connectivityObserver,
                )
            }
        },
    )

    val aiViewModel: AiAssistantViewModel = viewModel(
        key = "ai_$currentUserId",
        factory = viewModelFactory {
            initializer { AiAssistantViewModel(preferences = preferences) }
        },
    )

    val soundscapeViewModel: SoundscapeViewModel = viewModel(
        key = "sound_$currentUserId",
        factory = viewModelFactory {
            initializer { SoundscapeViewModel(audioEngine = audioEngine, preferences = preferences) }
        },
    )

    val profileState by mainViewModel.userProfile.collectAsStateWithLifecycle()
    val atmosphereConfig by mainViewModel.atmosphereConfig.collectAsStateWithLifecycle()
    val timerState by mainViewModel.timerState.collectAsStateWithLifecycle()
    val distractionCheckIn by mainViewModel.distractionCheckIn.collectAsStateWithLifecycle()
    val isSoundPlaying by soundscapeViewModel.isPlaying.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, mainViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> mainViewModel.onAppMovedToBackground()
                Lifecycle.Event.ON_START -> mainViewModel.onAppReturnedToForeground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val profile = (profileState as? UiState.Success)?.data
    val displayTheme = atmosphereConfig.primaryTheme

    LaunchedEffect(atmosphereConfig) {
        onAtmosphereResolved(atmosphereConfig)
    }
    LaunchedEffect(isSoundPlaying) {
        onSoundPlayingChanged(isSoundPlaying)
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_FOCUS
    var showThemeSheet by remember { mutableStateOf(false) }

    val showMiniHud = currentRoute != ROUTE_FOCUS &&
        !timerState.distractionFree &&
        (timerState.isRunning || timerState.remainingSeconds in 1 until timerState.totalSeconds)
    val hudBottomPadding = if (showMiniHud) 80.dp else 0.dp
    val isTopLevelPhoneTab = PRIMARY_BOTTOM_DESTINATIONS.any { it.route == currentRoute }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    RainyFocusTheme(atmosphere = atmosphereConfig) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp
            val showBottomBar = !useRail && !timerState.distractionFree && isTopLevelPhoneTab

            Row(modifier = Modifier.fillMaxSize()) {
                    if (useRail && !timerState.distractionFree) {
                        GlassNavigationRail(
                            currentRoute = currentRoute,
                            onNavigate = ::navigateTo,
                            onOpenThemeSheet = { showThemeSheet = true },
                        )
                    }

                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        bottomBar = {
                            if (showBottomBar) {
                                GlassBottomNavigationBar(
                                    currentRoute = currentRoute,
                                    onNavigate = ::navigateTo,
                                )
                            } else if (!timerState.distractionFree) {
                                Spacer(Modifier.navigationBarsPadding())
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .then(if (timerState.distractionFree) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier),
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = ROUTE_FOCUS,
                                enterTransition = { fadeIn(tween(200)) },
                                exitTransition = { fadeOut(tween(160)) },
                                popEnterTransition = { fadeIn(tween(200)) },
                                popExitTransition = { fadeOut(tween(160)) },
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                composable(ROUTE_FOCUS) {
                                    FocusTimerScreen(
                                        viewModel = mainViewModel,
                                        soundscapeViewModel = soundscapeViewModel,
                                        isSoundPlaying = isSoundPlaying,
                                        onToggleSound = { soundscapeViewModel.toggleMaster() },
                                        onOpenSoundscape = { navController.navigate(ROUTE_SOUNDS) },
                                        onOpenAnalytics = { navController.navigate(ROUTE_ANALYTICS) },
                                        onOpenThemeSheet = { showThemeSheet = true },
                                    )
                                }
                                composable(ROUTE_STUDY) {
                                    StudyHubScreen(
                                        viewModel = mainViewModel,
                                        aiViewModel = aiViewModel,
                                        studyStream = profile?.studyStream ?: "A/L Combined Maths, Physics, ICT",
                                        bottomExtraPadding = hudBottomPadding,
                                    )
                                }
                                composable(ROUTE_FILES) {
                                    FilesScreen(
                                        viewModel = mainViewModel,
                                        bottomExtraPadding = hudBottomPadding,
                                    )
                                }
                                composable(ROUTE_ROOMS) {
                                    StudyRoomsScreen(
                                        viewModel = roomsViewModel,
                                        userDisplayName = profile?.displayName ?: "Rainy Scholar",
                                        activeSubject = timerState.activeSubject,
                                        isGuestMode = isGuestMode,
                                        onSignInWithGoogle = {
                                            scope.launch {
                                                val credentialManager = CredentialManager.create(context)
                                                authService.signInWithGoogle(context, credentialManager)
                                            }
                                        },
                                        bottomExtraPadding = hudBottomPadding,
                                    )
                                }
                                composable(ROUTE_PROFILE) {
                                    ProfileScreen(
                                        authService = authService,
                                        isGuestMode = isGuestMode,
                                        viewModel = mainViewModel,
                                        selectedTheme = displayTheme,
                                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                                        onOpenAnalytics = { navController.navigate(ROUTE_ANALYTICS) },
                                        onOpenThemeSheet = { showThemeSheet = true },
                                        bottomExtraPadding = hudBottomPadding,
                                    )
                                }
                                composable(
                                    route = ROUTE_SETTINGS,
                                    enterTransition = {
                                        slideIntoContainer(
                                            towards = AnimatedContentTransitionScope.SlideDirection.Start,
                                            animationSpec = tween(280),
                                        ) + fadeIn(tween(200))
                                    },
                                    exitTransition = { fadeOut(tween(180)) },
                                    popEnterTransition = { fadeIn(tween(200)) },
                                    popExitTransition = {
                                        slideOutOfContainer(
                                            towards = AnimatedContentTransitionScope.SlideDirection.End,
                                            animationSpec = tween(260),
                                        ) + fadeOut(tween(180))
                                    },
                                ) {
                                    SettingsScreen(
                                        authService = authService,
                                        viewModel = mainViewModel,
                                        aiViewModel = aiViewModel,
                                        selectedTheme = displayTheme,
                                        onOpenThemeSheet = { showThemeSheet = true },
                                        onBack = { navController.popBackStack() },
                                        bottomExtraPadding = hudBottomPadding,
                                    )
                                }
                                composable(
                                    route = ROUTE_ANALYTICS,
                                    enterTransition = {
                                        slideIntoContainer(
                                            towards = AnimatedContentTransitionScope.SlideDirection.Start,
                                            animationSpec = tween(280),
                                        ) + fadeIn(tween(200))
                                    },
                                    exitTransition = { fadeOut(tween(180)) },
                                    popEnterTransition = { fadeIn(tween(200)) },
                                    popExitTransition = {
                                        slideOutOfContainer(
                                            towards = AnimatedContentTransitionScope.SlideDirection.End,
                                            animationSpec = tween(260),
                                        ) + fadeOut(tween(180))
                                    },
                                ) {
                                    StudyAnalyticsScreen(
                                        viewModel = mainViewModel,
                                        onBack = { navController.popBackStack() },
                                        bottomExtraPadding = hudBottomPadding,
                                    )
                                }
                                composable(
                                    route = ROUTE_SOUNDS,
                                    enterTransition = {
                                        slideIntoContainer(
                                            towards = AnimatedContentTransitionScope.SlideDirection.Start,
                                            animationSpec = tween(280),
                                        ) + fadeIn(tween(200))
                                    },
                                    exitTransition = { fadeOut(tween(180)) },
                                    popEnterTransition = { fadeIn(tween(200)) },
                                    popExitTransition = {
                                        slideOutOfContainer(
                                            towards = AnimatedContentTransitionScope.SlideDirection.End,
                                            animationSpec = tween(260),
                                        ) + fadeOut(tween(180))
                                    },
                                ) {
                                    SoundscapeScreen(
                                        viewModel = soundscapeViewModel,
                                        onBack = { navController.popBackStack() },
                                        bottomExtraPadding = hudBottomPadding,
                                    )
                                }
                            }

                            MiniTimerHud(
                                timerState = timerState,
                                visible = showMiniHud,
                                onOpenTimer = { navigateTo(ROUTE_FOCUS) },
                                onTogglePlayPause = {
                                    if (timerState.isRunning) mainViewModel.pauseTimer()
                                    else mainViewModel.startOrResumeTimer()
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }

            if (showThemeSheet) {
                ThemeSwitcherSheet(
                    atmosphere = atmosphereConfig,
                    onSelectSingleTheme = { option -> mainViewModel.selectTheme(option) },
                    onToggleMixTheme = { option -> mainViewModel.toggleMixTheme(option) },
                    onSetPrimaryTheme = { option -> mainViewModel.setPrimaryAtmosphere(option) },
                    onClearMix = { mainViewModel.clearAtmosphereMix() },
                    onSelectIntensity = { level -> mainViewModel.setAtmosphereIntensity(level) },
                    onDismiss = { showThemeSheet = false },
                )
            }

            distractionCheckIn?.let { checkInState ->
                DistractionCheckInDialog(
                    state = checkInState,
                    onResume = { mainViewModel.resumeFromDistractionCheckIn() },
                    onTwoMinuteReset = { mainViewModel.startTwoMinuteReset() },
                    onLogAndFinish = { note -> mainViewModel.logAndFinishFromCheckIn(note) },
                    onDismissKeepPaused = { mainViewModel.dismissDistractionCheckIn() },
                )
            }
        }
    }

@Composable
private fun GlassBottomNavigationBar(
    currentRoute: String,
    onNavigate: (String) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    GlassCard(
        cornerRadius = 32.dp,
        strong = true,
        glowColor = palette.accentPrimary,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PRIMARY_BOTTOM_DESTINATIONS.forEach { dest ->
                val selected = currentRoute == dest.route
                val pillBg by animateColorAsState(
                    targetValue = if (selected) palette.accentPrimary.copy(alpha = 0.24f) else Color.Transparent,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "nav_pill_bg_${dest.route}",
                )
                val iconTint by animateColorAsState(
                    targetValue = if (selected) palette.accentPrimary else palette.textSecondary,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "nav_pill_tint_${dest.route}",
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(22.dp))
                        .background(pillBg)
                        .then(
                            if (selected) Modifier.border(
                                width = 1.dp,
                                color = palette.accentPrimary.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(22.dp),
                            ) else Modifier
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNavigate(dest.route)
                        }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                        .testTag("bottom_nav_${dest.route}"),
                ) {
                    Icon(
                        imageVector = dest.icon,
                        contentDescription = dest.label,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = dest.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) palette.textPrimary else palette.textSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassNavigationRail(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    onOpenThemeSheet: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    GlassCard(
        cornerRadius = 26.dp,
        strong = true,
        contentPadding = PaddingValues(vertical = 10.dp),
        modifier = Modifier
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(10.dp),
    ) {
        NavigationRail(
            containerColor = Color.Transparent,
            header = {
                IconButton(
                    onClick = onOpenThemeSheet,
                    modifier = Modifier.testTag("rail_theme_switcher"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = "Switch glass theme",
                        tint = palette.accentPrimary,
                    )
                }
            },
            modifier = Modifier.verticalScroll(rememberScrollState()),
        ) {
            ALL_DESTINATIONS.forEach { dest ->
                val selected = currentRoute == dest.route
                NavigationRailItem(
                    selected = selected,
                    onClick = { onNavigate(dest.route) },
                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                    label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = palette.bgTop,
                        selectedTextColor = palette.accentPrimary,
                        indicatorColor = palette.accentPrimary,
                        unselectedIconColor = palette.textSecondary,
                        unselectedTextColor = palette.textSecondary,
                    ),
                )
            }
        }
    }
}
