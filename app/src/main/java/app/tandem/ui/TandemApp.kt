package app.tandem.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandem.ui.components.LineIcons
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.tandem.BuildConfig
import app.tandem.core.checkin.ProtectEnergy
import app.tandem.core.game.Game
import app.tandem.ui.debug.CueTourScreen
import app.tandem.core.game.GameFormatter
import app.tandem.core.game.Position
import app.tandem.core.game.Slots
import app.tandem.core.game.isJustColor
import app.tandem.core.program.ProgramLimits
import app.tandem.core.progress.CheckUp
import app.tandem.ui.progress.CheckUpScreen
import app.tandem.ui.progress.CheckUpViewModel
import app.tandem.core.session.SessionGoal
import app.tandem.core.session.Suggestion
import app.tandem.data.CountBy
import app.tandem.data.GentleSteps
import app.tandem.data.Settings
import app.tandem.ui.screens.AdjustedScreen
import app.tandem.ui.screens.BeforeStartScreen
import app.tandem.ui.screens.BringBackScreen
import app.tandem.ui.screens.SaveCopyScreen
import app.tandem.ui.screens.CheckInScreen
import app.tandem.ui.screens.ClearPathScreen
import app.tandem.ui.screens.GameSetupScreen
import app.tandem.ui.screens.PickGameScreen
import app.tandem.ui.screens.CreditsScreen
import app.tandem.ui.screens.HomeScreen
import app.tandem.ui.screens.LibraryScreen
import app.tandem.data.GameLink
import app.tandem.ui.screens.LoadedGameScreen
import app.tandem.ui.screens.LoadedTitleScreen
import app.tandem.ui.screens.ActivityScreen
import app.tandem.ui.screens.LogScreen
import app.tandem.ui.screens.SettingsScreen
import app.tandem.ui.screens.SetupColorsScreen
import app.tandem.ui.screens.SetupFontScreen
import app.tandem.ui.screens.SetupEnergyScreen
import app.tandem.ui.screens.SetupLevelScreen
import app.tandem.ui.screens.SetupMoveScreen
import app.tandem.ui.screens.PrivacyScreen
import app.tandem.ui.clinic.ClinicScreen
import app.tandem.ui.clinic.LocalLimits
import app.tandem.ui.components.fittedStyle
import app.tandem.ui.screens.WelcomeScreen
import app.tandem.ui.screens.greetingLine
import app.tandem.ui.session.SessionScreen
import app.tandem.ui.session.SessionViewModel
import app.tandem.ui.session.SummaryScreen
import app.tandem.ui.theme.StageColors
import app.tandem.ui.theme.TandemTheme

private object Routes {
    const val WELCOME = "welcome"
    const val SETUP_FONT = "setup_font"
    const val SETUP_LEVEL = "setup_level"
    const val SETUP_ENERGY = "setup_energy"
    const val SETUP_MOVE = "setup_move"
    const val SETUP_COLORS = "setup_colors"
    const val PRIVACY = "privacy"
    const val PRIVACY_AGAIN = "privacy_again"
    const val HOME = "home"
    const val BEFORE_START = "before_start"
    const val MOVES = "moves"
    const val LOG = "log"
    const val ACTIVITY = "activity/{id}"
    const val SETTINGS = "settings"
    const val CREDITS = "credits"
    const val CUE_TOUR = "cue_tour"
    const val CLINIC = "clinic"
    const val CHECK_UP = "check_up"
    const val SAVE_COPY = "save_copy"
    const val BRING_BACK = "bring_back"
    const val GAMES = "games"
    const val GAME_SETUP = "game_setup"
    const val LOADED_TITLE = "loaded_title"
    const val LOADED_GAME = "loaded_game"
    const val CLEAR_PATH = "clear_path"
    const val PICK = "pick/{slot}"
    const val CHECK_IN = "check_in"
    const val ADJUSTED = "adjusted"
    const val SESSION = "session"
    const val SUMMARY = "summary"

    /** Screens a loaded game never interrupts. */
    val NOT_NOW = setOf(
        WELCOME, SETUP_FONT, SETUP_LEVEL, SETUP_ENERGY, SETUP_MOVE, SETUP_COLORS, PRIVACY, SAVE_COPY, BRING_BACK,
        CLINIC, CHECK_UP, SESSION, SUMMARY, ACTIVITY,
    )
}

private data class Tab(val route: String, val label: String, val icon: LineIcons.Pair)

private val tabs = listOf(
    Tab(Routes.HOME, "Home", LineIcons.Home),
    Tab(Routes.MOVES, "Moves", LineIcons.Moves),
    Tab(Routes.LOG, "Log", LineIcons.Log),
    Tab(Routes.SETTINGS, "Settings", LineIcons.Settings),
)
private val tabNames = tabs.map { it.label }

@Composable
fun TandemApp(app: AppViewModel = viewModel(), session: SessionViewModel = viewModel()) {
    // Each time the app comes to the front, the home character may say hello once.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) app.appOpened()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val settings by app.settings.collectAsStateWithLifecycle()
    val s = settings ?: return // first read from disk; the window background shows meanwhile
    val program by app.program.collectAsStateWithLifecycle()
    TandemTheme(s) {
        androidx.compose.runtime.CompositionLocalProvider(LocalLimits provides (program?.limits ?: ProgramLimits.NONE)) {
        // Surface sets the content color, so icons follow the theme's ink color.
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            AppNav(app, session, s)
        }
        }
    }
}

@Composable
private fun AppNav(app: AppViewModel, session: SessionViewModel, s: Settings) {
    val nav = rememberNavController()
    val moves by app.moves.collectAsStateWithLifecycle()
    val log by app.log.collectAsStateWithLifecycle()
    val moveMap = moves.associateBy { it.id }
    val context = LocalContext.current
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun micGranted() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val showTabs = tabs.any { it.route == current }

    val savedGames by app.savedGames.collectAsStateWithLifecycle()
    val nextDayDue by app.nextDayDue.collectAsStateWithLifecycle()

    fun afterCheckIn() {
        val today = app.today.value
        if (today != null && (today.changes.isNotEmpty() || today.offerMoreChallenge)) {
            nav.navigate(Routes.ADJUSTED)
        } else {
            startSession(app, session, s, moveMap, micGranted())
            nav.navigate(Routes.SESSION) { popUpTo(Routes.HOME) }
        }
    }

    // Set when someone comes through Before we begin, so a skipped check-in is not asked again.
    var askedBeforeStart by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }

    /** A check-in already given today is used as is, so nobody is asked twice. */
    fun afterClearPath() {
        val done = app.todayCheckIn()?.takeIf { it.energy != null || it.fog != null }
        if (done != null || askedBeforeStart) {
            app.checkIn(done?.energy, done?.fog, save = false)
            afterCheckIn()
        } else {
            nav.navigate(Routes.CHECK_IN)
        }
    }

    /** From the Games screen or a saved game: a quick look around for Game Room on the move, then the check-in. */
    fun startGame(game: Game, position: Position, countBy: CountBy) {
        if (countBy == CountBy.VOICE && !micGranted()) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        if (game == Game.GAME_ROOM && position != Position.SEATED) nav.navigate(Routes.CLEAR_PATH) else afterClearPath()
    }

    fun playSaved(g: app.tandem.data.SavedGame) {
        app.playSaved(g) { startGame(g.setup.game, s.position, s.countBy) }
    }

    // A game from a QR code or a link. It waits until setup, a session or a check-up is done, so nothing is cut short.
    var loadedLink by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var loadedWaits by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var playingLoaded by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val loaded = androidx.compose.runtime.remember(loadedLink) { loadedLink?.let(GameLink::open) }
    val linkWaiting by app.linkWaiting.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(linkWaiting) {
        linkWaiting?.let {
            loadedLink = it
            loadedWaits = true
            app.linkTaken()
        }
    }
    androidx.compose.runtime.LaunchedEffect(loadedWaits, loadedLink, current, s.onboarded, s.privacySeen) {
        when {
            !loadedWaits || !s.onboarded || !s.privacySeen || current == null || current in Routes.NOT_NOW -> Unit
            current == Routes.LOADED_TITLE -> loadedWaits = false
            else -> nav.navigate(Routes.LOADED_TITLE) { popUpTo(Routes.HOME); launchSingleTop = true }
        }
    }

    // Home stays blank until a loaded game's title page has taken over, so one page never flickers into another.
    val openingLink = linkWaiting != null || (loadedWaits && s.onboarded && s.privacySeen) || current == Routes.LOADED_TITLE

    AppIconFollowsColor(s, busy = backStack?.destination?.route in setOf(Routes.SESSION, Routes.SUMMARY, Routes.CHECK_UP))

    // Decided once, as the app opens. If it followed the settings, finishing setup or bringing back a
    // copy would throw away the page someone is on.
    val start = androidx.compose.runtime.saveable.rememberSaveable {
        when {
            !s.onboarded -> Routes.WELCOME
            !s.privacySeen -> Routes.PRIVACY // set up before the privacy page existed: shown once
            else -> Routes.HOME
        }
    }

    Column(Modifier.fillMaxSize()) {
        // No transitions between screens: nothing slides, fades or moves.
        NavHost(
            navController = nav,
            startDestination = start,
            modifier = Modifier.weight(1f),
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
        ) {
            composable(Routes.WELCOME) { WelcomeScreen(onSetUp = { nav.navigate(Routes.PRIVACY) }, onBringBack = { nav.navigate(Routes.BRING_BACK) }) }
            composable(Routes.PRIVACY) {
                PrivacyScreen(onContinue = {
                    app.updateSettings { it.copy(privacySeen = true) }
                    if (s.onboarded) nav.navigate(Routes.HOME) { popUpTo(0) } else nav.navigate(Routes.SETUP_FONT)
                })
            }
            composable(Routes.PRIVACY_AGAIN) { PrivacyScreen(onContinue = { nav.popBackStack() }) }
            composable(Routes.SETUP_FONT) {
                SetupFontScreen(s, app::updateSettings, onNext = { nav.navigate(Routes.SETUP_COLORS) }, onBack = { nav.popBackStack() })
            }
            composable(Routes.SETUP_COLORS) {
                SetupColorsScreen(s, app::updateSettings, onNext = { nav.navigate(Routes.SETUP_MOVE) }, onBack = { nav.popBackStack() })
            }
            composable(Routes.SETUP_MOVE) {
                SetupMoveScreen(s, app::updateSettings, onNext = { nav.navigate(Routes.SETUP_LEVEL) }, onBack = { nav.popBackStack() })
            }
            composable(Routes.SETUP_LEVEL) {
                SetupLevelScreen(
                    s, moves, app::updateSettings,
                    onNext = { nav.navigate(Routes.SETUP_ENERGY) },
                    onBack = { nav.popBackStack() },
                )
            }
            composable(Routes.SETUP_ENERGY) {
                SetupEnergyScreen(
                    s, app::updateSettings,
                    onFinish = {
                        // Going through it again from Settings ends back in Settings.
                        val again = s.onboarded && nav.popBackStack(Routes.SETTINGS, inclusive = false)
                        app.updateSettings { it.copy(onboarded = true) }
                        if (!again) nav.navigate(Routes.HOME) { popUpTo(0) }
                    },
                    onBack = { nav.popBackStack() },
                )
            }
            composable(Routes.HOME) {
                if (openingLink) androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) else HomeScreen(
                    s,
                    onStart = {
                        askedBeforeStart = false
                        playingLoaded = false
                        nav.navigate(Routes.BEFORE_START)
                    },
                    greet = app.greetPending.collectAsStateWithLifecycle().value,
                    onGreeted = { app.greeted(greetingLine(s.name), spoken = s.affirmation) },
                )
            }
            composable(Routes.BEFORE_START) {
                val minutes by app.todayMinutes.collectAsStateWithLifecycle()
                BeforeStartScreen(
                    log = log,
                    goal = minutes ?: SessionGoal.cues(s.cues),
                    onArriving = app::saveArriving,
                    onGoal = app::setTodayGoal,
                    onContinue = {
                        askedBeforeStart = true
                        nav.navigate(if (playingLoaded) Routes.LOADED_GAME else Routes.GAMES)
                    },
                    onBack = { nav.popBackStack() },
                    nextDayDue = nextDayDue,
                    onNextDay = app::answerNextDay,
                    onAcceptSuggestion = { sug -> applySuggestion(app, sug) },
                    protectMinutes = s.protectMinutes.takeIf { s.protectEnergy },
                    onSettings = app::updateSettings,
                )
            }
            composable(Routes.MOVES) {
                LibraryScreen(
                    moves, s.moveLevel, s.levelOptions, s.moveAbilities, pickFor = null, onPick = {}, onBack = null,
                    onAddMove = app::addCustomMove, onDeleteMove = app::deleteCustomMove,
                )
            }
            composable(Routes.LOG) {
                val limits = LocalLimits.current
                LogScreen(
                    log,
                    // A program that keeps rounds under a minute doesn't fit a check-up.
                    onCheckUp = if ((limits.maxRoundSec ?: CheckUp.PART_SEC) >= CheckUp.PART_SEC) ({ nav.navigate(Routes.CHECK_UP) }) else null,
                    plannedPerWeek = limits.sessionsPerWeek,
                    profileCode = app.reportCode.collectAsStateWithLifecycle().value,
                    moveNames = moves.associate { it.id to it.name },
                    protecting = s.protectEnergy,
                    onActivity = { id -> nav.navigate("activity/$id") { launchSingleTop = true } },
                )
            }
            composable(Routes.ACTIVITY) { entry ->
                val id = entry.arguments?.getString("id")?.toLongOrNull() ?: 0
                val existing = log.activities.firstOrNull { it.id == id }
                // When Android reopens the app here, the log takes a moment to arrive.
                if (id == 0L || existing != null) ActivityScreen(
                    existing, log.activities,
                    onSave = app::saveActivity, onDelete = app::deleteActivity, onBack = { nav.popBackStack() },
                ) else androidx.compose.foundation.layout.Box(Modifier.fillMaxSize())
            }
            composable(Routes.CHECK_UP) {
                val limits = LocalLimits.current
                val check: CheckUpViewModel = viewModel()
                androidx.compose.runtime.LaunchedEffect(moves.isNotEmpty()) { if (moves.isNotEmpty()) check.open(s, moveMap, limits.minRestSec) }
                CheckUpScreen(check, s.colorBlindPalette, onSave = app::saveCheckUp, onLeave = { nav.popBackStack() })
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    s, moves, app::updateSettings,
                    onCredits = { nav.navigate(Routes.CREDITS) },
                    onDeleteAll = {
                        app.deleteAllData()
                        nav.navigate(Routes.WELCOME) { popUpTo(0) }
                    },
                    log = log,
                    onClearLog = app::clearLog,
                    onPrivacy = { nav.navigate(Routes.PRIVACY_AGAIN) },
                    onSetUpAgain = { nav.navigate(Routes.SETUP_FONT) },
                    program = app.program.collectAsStateWithLifecycle().value,
                    onUseProgram = app::setOwnProgram,
                    onClinic = { nav.navigate(Routes.CLINIC) },
                    onSaveCopy = { nav.navigate(Routes.SAVE_COPY) },
                    onBringBack = { nav.navigate(Routes.BRING_BACK) },
                    protectNote = ProtectEnergy.moreNote(
                        log.afterDays, s.protectSince?.let { d -> runCatching { java.time.LocalDate.parse(d) }.getOrNull() }, java.time.LocalDate.now(),
                    ),
                    onCueTour = if (BuildConfig.DEBUG) ({ nav.navigate(Routes.CUE_TOUR) }) else null,
                )
            }
            composable(Routes.SAVE_COPY) { SaveCopyScreen(viewModel(), onBack = { nav.popBackStack() }) }
            composable(Routes.BRING_BACK) {
                BringBackScreen(
                    viewModel(),
                    onDone = {
                        app.broughtBack { nav.navigate(if (app.settings.value?.onboarded == true) Routes.HOME else Routes.WELCOME) { popUpTo(0) } }
                    },
                    onBack = { nav.popBackStack() },
                )
            }
            composable(Routes.CLINIC) {
                ClinicScreen(
                    vm = viewModel(),
                    moves = moves,
                    // The next person starts from their own Home, or their own setup if they are new.
                    onSwitch = { id ->
                        app.switchProfile(id) {
                            nav.navigate(if (app.settings.value?.onboarded == true) Routes.HOME else Routes.WELCOME) { popUpTo(0) }
                        }
                    },
                    onBack = { nav.popBackStack() },
                )
            }
            composable(Routes.CREDITS) { CreditsScreen(onBack = { nav.popBackStack() }) }
            if (BuildConfig.DEBUG) {
                composable(Routes.CUE_TOUR) {
                    CueTourScreen(s.colorBlindPalette, s.paceSec, onBack = { nav.popBackStack() })
                }
            }
            composable(Routes.GAMES) {
                PickGameScreen(
                    s, app::updateSettings,
                    onNext = { nav.navigate(Routes.GAME_SETUP) },
                    onBack = { nav.popBackStack() },
                    savedGames = savedGames,
                    onPlaySaved = ::playSaved,
                    onRenameSaved = app::renameGame,
                    onDeleteSaved = app::deleteGame,
                    moves = moveMap,
                    onAddGame = app::saveDesigned,
                )
            }
            composable(Routes.GAME_SETUP) {
                GameSetupScreen(
                    s, moveMap, app::updateSettings,
                    onPickMove = { slot -> nav.navigate("pick/$slot") },
                    onStart = { startGame(s.game, s.position, s.countBy) },
                    onBack = { nav.popBackStack() },
                    savedGames = savedGames,
                    onSaveGame = app::saveGame,
                )
            }
            composable(Routes.LOADED_TITLE) {
                loaded?.let { l ->
                    LoadedTitleScreen(
                        l,
                        onStart = {
                            l.game?.let { g ->
                                app.playLoaded(g) {
                                    askedBeforeStart = false
                                    playingLoaded = true
                                    nav.navigate(Routes.BEFORE_START)
                                }
                            }
                        },
                        onLeave = { nav.popBackStack(Routes.HOME, inclusive = false) },
                    )
                }
            }
            composable(Routes.LOADED_GAME) {
                loaded?.let { l ->
                    LoadedGameScreen(
                        l, s, moveMap, app::updateSettings,
                        onPickMove = { slot -> nav.navigate("pick/$slot") },
                        onStart = { startGame(s.game, s.position, s.countBy) },
                        onBack = { nav.popBackStack() },
                        savedGames = savedGames,
                        onSaveGame = app::saveGame,
                        byTime = app.todayMinutes.collectAsStateWithLifecycle().value != null || s.protectEnergy,
                    )
                }
            }
            composable(Routes.CLEAR_PATH) {
                ClearPathScreen(
                    onContinue = { afterClearPath() },
                    onSeated = {
                        app.updateSettings { it.copy(position = Position.SEATED) }
                        afterClearPath()
                    },
                    onBack = { nav.popBackStack() },
                )
            }
            composable(Routes.PICK) { entry ->
                val slot = entry.arguments?.getString("slot")?.toIntOrNull()?.coerceIn(0, Slots.MAX_PAIRS - 1) ?: 0
                val pair = Slots.build(Slots.MAX_PAIRS, colors = s.slotColors)[slot]
                val key = pair.let { GameFormatter.exerciseKeyWords(s.game, s.gameOptions, it, s.cueLook) }
                val limits = LocalLimits.current
                LibraryScreen(
                    moves.filter { limits.allowsMove(it.id) }, s.moveLevel, s.levelOptions, s.moveAbilities, pickFor = key,
                    pickFace = pair.let { GameFormatter.keyFace(s.game, s.gameOptions, it, s.game.isJustColor(s.gameOptions, s.cueLook)) }
                        .takeIf { s.game != Game.COUNT_RECALL },
                    colorBlind = s.colorBlindPalette,
                    onPick = { m ->
                        app.updateSettings { it.copy(slotMoves = it.slotMoves.toMutableList().also { list -> list[slot] = m.id }) }
                        nav.popBackStack()
                    },
                    onBack = { nav.popBackStack() },
                    onAddMove = if (limits.moves == null) app::addCustomMove else null,
                )
            }
            composable(Routes.CHECK_IN) {
                CheckInScreen(
                    onContinue = { energy, fog ->
                        app.checkIn(energy, fog)
                        afterCheckIn()
                    },
                    onBack = { nav.popBackStack() },
                )
            }
            composable(Routes.ADJUSTED) {
                val today = app.today.collectAsStateWithLifecycle().value
                if (today != null) {
                    AdjustedScreen(
                        today,
                        onStart = { useUsual, addReps, lighter ->
                            if (useUsual) app.useUsualPlan() else app.useAdjustedPlan()
                            if (addReps) app.addRepsChallengeToday()
                            if (lighter) app.playLighterGameToday()
                            startSession(app, session, s, moveMap, micGranted())
                            nav.navigate(Routes.SESSION) { popUpTo(Routes.HOME) }
                        },
                        onBack = { nav.popBackStack() },
                    )
                } else {
                    HomeInstead(nav)
                }
            }
            composable(Routes.SESSION) {
                if (session.ui.collectAsStateWithLifecycle().value == null) HomeInstead(nav)
                SessionScreen(session, onFinished = {
                    if (session.countsAsSession) nav.navigate(Routes.SUMMARY) { popUpTo(Routes.HOME) }
                    else nav.navigate(Routes.HOME) { popUpTo(Routes.HOME) { inclusive = true } }
                })
            }
            composable(Routes.SUMMARY) {
                if (session.ui.collectAsStateWithLifecycle().value == null) HomeInstead(nav)
                // The session ends where it happened: on the same dim stage, whatever the theme.
                StageColors {
                    SummaryScreen(
                        session, s,
                        onSave = app::saveSession,
                        onAcceptSuggestion = { sug -> applySuggestion(app, sug) },
                        onDone = { nav.navigate(Routes.HOME) { popUpTo(Routes.HOME) { inclusive = true } } },
                        played = app.playedGames(),
                        history = log.sessions,
                    )
                }
            }
        }
        if (showTabs && !(openingLink && current == Routes.HOME)) {
          androidx.compose.foundation.layout.BoxWithConstraints {
            // One size for all four, small enough that the widest keeps clear of the screen's edge.
            val room = with(androidx.compose.ui.platform.LocalDensity.current) { ((maxWidth - 24.dp) / tabs.size - 12.dp).roundToPx() }
            val label = fittedStyle(tabNames, MaterialTheme.typography.labelMedium, room)
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                tabs.forEach { t ->
                    NavigationBarItem(
                        selected = current == t.route,
                        onClick = { nav.switchTab(t.route) },
                        icon = { Icon(t.icon.forState(current == t.route), contentDescription = null) },
                        label = { Text(t.label, style = label, maxLines = 1, softWrap = false) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onSurface,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
          }
        }
    }
}

/**
 * Android can close the app while it is out of sight, then reopen it on the screen it was showing.
 * A session doesn't outlive that, so its screens would be empty: go Home instead.
 */
@Composable
private fun HomeInstead(nav: NavHostController) {
    androidx.compose.runtime.LaunchedEffect(Unit) {
        nav.navigate(Routes.HOME) { popUpTo(Routes.HOME) { inclusive = true } }
    }
}

private fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun startSession(
    app: AppViewModel,
    session: SessionViewModel,
    s: Settings,
    moves: Map<String, app.tandem.core.moves.Move>,
    micGranted: Boolean,
) {
    val now = app.settings.value ?: s
    val plan = (app.sessionPlan ?: app.usualPlan(now)).picked(app.goalForToday())
    session.start(plan, now, moves, micGranted)
}

/** Only runs after the person taps yes on the suggestion. */
private fun applySuggestion(app: AppViewModel, sug: Suggestion) {
    when (sug) {
        is Suggestion.TryNewGame -> app.updateSettings { it.copy(game = sug.game) }
        Suggestion.TryRepsChallenge -> app.updateSettings { it.copy(repsChallenge = true) }
        is Suggestion.LighterGame -> app.updateSettings { it.copy(game = sug.game) }
        Suggestion.RepsOff -> app.updateSettings { it.copy(repsChallenge = false) }
        is Suggestion.Step -> app.updateSettings { GentleSteps.apply(it, sug) }
        Suggestion.None -> Unit
    }
}
