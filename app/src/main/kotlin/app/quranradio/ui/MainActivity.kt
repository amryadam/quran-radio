// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.quranradio.AppGraph
import app.quranradio.BuildConfig
import app.quranradio.graph
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private enum class Page { HOME, TODAY, SETTINGS, ABOUT }

/** The one window. It takes a change between day and night itself, so the page stays open. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Window() }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                graph.load()
                graph.screenOpen.value = true
                graph.position.refreshIfOld()
                try {
                    awaitCancellation()
                } finally {
                    graph.position.stopSearch()
                    graph.screenOpen.value = false
                }
            }
        }
    }

    @Composable
    private fun Window(model: MainViewModel = viewModel {
        MainViewModel(graph::load, graph.settings.values, graph.clockChanges)
    }) {
        val state = model.uiState.collectAsStateWithLifecycle().value ?: return
        val configuration = LocalConfiguration.current // the car's language, and day or night
        val texts = remember(state.settings.language, state.clockChanges, configuration) { graph.texts() }
        val palette = remember(state.settings.appearance, configuration) {
            Palette(inAppearance(state.settings.appearance))
        }
        DisposableEffect(palette) {
            enableEdgeToEdge(SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { palette.dark })
            window.setBackgroundDrawable(ColorDrawable(palette.ground.toArgb()))
            onDispose {}
        }
        RadioTheme(texts, palette) {
            Surface(Modifier.fillMaxSize(), color = palette.ground) {
                Box(Modifier.safeDrawingPadding()) { Pages() }
            }
        }
    }

    /** Nothing moves on the screen while somebody drives, so one page simply takes the place of the other. */
    @Composable
    private fun Pages() {
        var page by rememberSaveable { mutableStateOf(Page.HOME) }
        val home = { page = Page.HOME }
        NavDisplay(
            backStack = when (page) {
                Page.HOME -> listOf(Page.HOME)
                Page.ABOUT -> listOf(Page.HOME, Page.SETTINGS, Page.ABOUT)
                else -> listOf(Page.HOME, page)
            },
            onBack = { page = if (page == Page.ABOUT) Page.SETTINGS else Page.HOME },
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            transitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
            popTransitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
            predictivePopTransitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
            entryProvider = entryProvider {
                entry(Page.HOME) { Home(openToday = { page = Page.TODAY }, openSettings = { page = Page.SETTINGS }) }
                entry(Page.TODAY) { Today(home) }
                entry(Page.SETTINGS) { SettingsPage(home, openAbout = { page = Page.ABOUT }) }
                entry(Page.ABOUT) { About(back = { page = Page.SETTINGS }) }
            },
        )
    }

    @Composable
    private fun Home(
        openToday: () -> Unit,
        openSettings: () -> Unit,
        parts: AppGraph = graph, // a model lives longer than the activity, so it may hold only the graph
        model: HomeViewModel = viewModel {
            HomeViewModel(
                details = parts.detailsNow,
                radio = parts.controller.state,
                usage = parts.usage.usage,
                searching = parts.position.searching,
                positionAllowed = parts.position::allowed,
                loadPicture = { address, width, height ->
                    parts.pictures.load(address, width, height).also { parts.usage.update() }
                },
                play = parts::playForTheDriver,
                stop = parts.controller::stop,
            )
        },
    ) {
        var refusedBefore by rememberSaveable { mutableStateOf(false) }
        val askPosition = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            graph.position.refreshIfOld()
            model.askedForPosition()
            // An empty answer means that the question was broken off.
            if (it.isNotEmpty() && !graph.position.allowed() && !refusedBefore && !refusedOnce()) openAppPage()
        }
        val state = model.uiState.collectAsStateWithLifecycle().value ?: return
        val texts = LocalTexts.current
        val home = remember(state, texts) { homeModel(state, texts) }
        val actions = remember(model) { // the same object each time, so the buttons are not made again every 30 s
            HomeActions(
                play = model.play,
                stop = model.stop,
                showPrayerTimes = {
                    refusedBefore = refusedOnce()
                    askPosition.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                    )
                },
                openToday = openToday,
                openSettings = openSettings,
            )
        }
        HomeScreen(home, actions, picture(home.pictureUrl, model))
    }

    /** False before the first refusal, and again after "Don't ask again". Then Android refuses without a question. */
    private fun refusedOnce() = shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun openAppPage() = open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())) {
        graph.log.add("This car has no page for the settings of an app")
    }

    /** In memory only while the main screen can be seen. When the driver comes back it is read from the disk. */
    @Composable
    private fun picture(address: String?, model: HomeViewModel): ImageBitmap? {
        var picture by remember(address) { mutableStateOf<ImageBitmap?>(null) }
        val (width, height) = with(LocalDensity.current) { 320.dp.roundToPx() to 180.dp.roundToPx() }
        val lifecycle = LocalLifecycleOwner.current
        LaunchedEffect(address) {
            if (address == null) return@LaunchedEffect
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                picture = model.picture(address, width, height)?.asImageBitmap()
                try {
                    awaitCancellation()
                } finally {
                    picture = null
                }
            }
        }
        return picture
    }

    @Composable
    private fun Today(back: () -> Unit, model: TodayViewModel = viewModel { TodayViewModel(graph.detailsNow) }) {
        val state = model.uiState.collectAsStateWithLifecycle().value ?: return
        val texts = LocalTexts.current
        TodayScreen(remember(state, texts) { todayModel(state, texts) }, back)
    }

    @Composable
    private fun SettingsPage(
        back: () -> Unit,
        openAbout: () -> Unit,
        model: SettingsViewModel = viewModel {
            SettingsViewModel(
                details = graph.detailsNow,
                settings = graph.settings,
                updateAvailable = graph.updates?.state?.map { it.found != null } ?: flowOf(false),
                accessIsGranted = graph::accessGranted,
                log = graph.log,
            )
        },
    ) {
        LifecycleResumeEffect(model) {
            model.lookAtAccess()
            onPauseOrDispose {}
        }
        val state = model.uiState.collectAsStateWithLifecycle().value ?: return
        val actions = SettingsActions(
            update = model::update,
            openAccessPage = { open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), model::noAccessPage) },
            openAbout = openAbout,
            back = back,
        )
        SettingsScreen(state, actions)
    }

    @Composable
    private fun About(
        back: () -> Unit,
        model: AboutViewModel = viewModel { AboutViewModel(graph.position.position, graph.log, graph::openLicence) },
        update: UpdateViewModel = viewModel { UpdateViewModel(graph.updates) },
    ) {
        val lastPosition = model.position.collectAsStateWithLifecycle().value?.at
        val state = update.uiState.collectAsStateWithLifecycle().value
        val texts = LocalTexts.current
        val card = remember(state, texts) { updateCard(state, BuildConfig.VERSION_NAME, texts) }
        val actions = AboutActions(
            tapUpdate = update::onTap,
            openInstallPage = {
                val page = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:$packageName".toUri())
                open(page, model::noInstallPage)
            },
            readLog = model::readLog,
            clearLog = model::clearLog,
            sourceAddress = BuildConfig.SOURCE_ADDRESS,
            readLicence = model::readLicence,
            back = back,
        )
        AboutScreen(BuildConfig.VERSION_NAME, card, lastPosition, actions)
    }

    /** Some cars leave out pages that Android should have. */
    private fun open(page: Intent, missing: () -> Unit) {
        try {
            startActivity(page)
        } catch (_: ActivityNotFoundException) {
            missing()
        }
    }
}
