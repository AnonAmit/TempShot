package dev.tempshot.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import dev.tempshot.R
import dev.tempshot.core.StorageType
import dev.tempshot.ui.common.*
import dev.tempshot.ui.details.DetailsScreen
import dev.tempshot.ui.home.HomeScreen
import dev.tempshot.ui.library.LibraryScreen
import dev.tempshot.ui.settings.SettingsScreen
import kotlinx.coroutines.launch

private enum class Tab(val route: String, val label: String, val icon: Int) {
    HOME("home", "Home", R.drawable.ic_home),
    TEMPORARY("temporary", "Temporary", R.drawable.ic_clock),
    PERMANENT("permanent", "Permanent", R.drawable.ic_bookmark),
    SETTINGS("settings", "Settings", R.drawable.ic_settings)
}

@Composable
fun TempShotUI(model: TempShotViewModel, launch: (Event) -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: Tab.HOME.route
    val tab = Tab.entries.firstOrNull { it.route == route }
    val wide = LocalConfiguration.current.screenWidthDp >= 700
    val snack = remember { SnackbarHostState() }
    val owner = LocalLifecycleOwner.current
    val settings = model.settings.collectAsStateWithLifecycle().value ?: return
    val library by model.library.collectAsStateWithLifecycle()
    val loadError by model.loadError.collectAsStateWithLifecycle()
    val totals by model.totals.collectAsStateWithLifecycle()
    val prompt by model.prompt.collectAsStateWithLifecycle()
    val progress by model.progress.collectAsStateWithLifecycle()
    val now by model.now.collectAsStateWithLifecycle()

    fun select(next: Tab) {
        if (route == next.route || entry == null) return
        nav.navigate(next.route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun open(id: String) {
        if (entry?.arguments?.getString("id") == id) return
        nav.navigate("shot/$id") { launchSingleTop = true }
    }

    LaunchedEffect(owner, model) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            model.events.collect { event ->
                if (event is Event.Message) {
                    snack.currentSnackbarData?.dismiss()
                    this.launch {
                        val result = snack.showSnackbar(
                            event.text, if (event.openId != null) "View" else null,
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) event.openId?.let(::open)
                    }
                } else launch(event)
            }
        }
    }

    CompositionLocalProvider(LocalFiles provides model.files) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                if (!wide && tab != null) NavigationBar(
                    containerColor = colors.surfaceContainerLowest, tonalElevation = 0.dp
                ) {
                    Tab.entries.forEach { destination ->
                        NavigationBarItem(
                            selected = tab == destination,
                            onClick = { select(destination) },
                            icon = { Glyph(destination.icon, size = 23.dp) },
                            label = { Text(destination.label, style = type.labelSmall, textAlign = TextAlign.Center) },
                            modifier = Modifier.testTag("nav-${destination.route}"),
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.onPrimaryContainer, indicatorColor = colors.primaryContainer,
                                selectedTextColor = colors.primary, unselectedTextColor = colors.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        ) { insets ->
            Row(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)) {
                if (wide && tab != null) NavigationRail(containerColor = colors.surfaceContainerLowest) {
                    Spacer(Modifier.height(16.dp))
                    Tab.entries.forEach { destination ->
                        NavigationRailItem(
                            tab == destination, { select(destination) }, { Glyph(destination.icon) },
                            label = { Text(destination.label, style = type.labelSmall) },
                            modifier = Modifier.testTag("nav-${destination.route}")
                        )
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    val shots = library
                    when {
                        loadError -> Text("Your library couldn’t be opened. Free up storage and reopen TempShot. Your files haven’t been reset.",
                            Modifier.align(Alignment.Center).padding(32.dp), textAlign = TextAlign.Center)
                        shots == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        else -> NavHost(
                            navController = nav, startDestination = Tab.HOME.route,
                            modifier = Modifier.widthIn(max = 900.dp).fillMaxSize(),
                            enterTransition = { fadeIn(tween(180)) }, exitTransition = { fadeOut(tween(130)) }
                        ) {
                            composable(Tab.HOME.route) {
                                HomeScreen(
                                    shots, now, { model.show(Prompt.Sources(null)) },
                                    { mode ->
                                        when (mode) {
                                            StorageType.TEMPORARY -> select(Tab.TEMPORARY)
                                            StorageType.PERMANENT -> select(Tab.PERMANENT)
                                            null -> nav.navigate("all")
                                        }
                                    },
                                    { model.show(Prompt.Preference(SettingsPage.HELP)) }, { open(it.id) },
                                    { model.action(it, Action.MORE) }
                                )
                            }
                            listOf(
                                Tab.TEMPORARY.route to StorageType.TEMPORARY,
                                Tab.PERMANENT.route to StorageType.PERMANENT,
                                "all" to null
                            ).forEach { (path, mode) ->
                                composable(path) {
                                    LibraryScreen(shots, mode, now, { open(it.id) }, { model.action(it, Action.MORE) },
                                        { model.show(Prompt.Sources(mode)) }, { nav.popBackStack() })
                                }
                            }
                            composable("shot/{id}") { backEntry ->
                                val shot = shots.firstOrNull { it.id == backEntry.arguments?.getString("id") }
                                if (shot == null) {
                                    LaunchedEffect(backEntry) {
                                        if (nav.currentBackStackEntry == backEntry) nav.popBackStack()
                                    }
                                } else DetailsScreen(shot, now, { nav.popBackStack() }) { model.action(shot, it) }
                            }
                            composable(Tab.SETTINGS.route) { SettingsScreen(settings, shots, totals, model) }
                        }
                    }
                }
            }
        }
        if (progress != null) BusyDialog(progress!!)
        else if (prompt != null) PromptUI(prompt!!, library.orEmpty(), settings, now, model, ::open)
    }
}
