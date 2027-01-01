package com.example

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.BornoViewModel
import com.example.ui.screens.DictionaryScreen
import com.example.ui.screens.PhoneticGuideScreen
import com.example.ui.screens.PlaygroundScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.BornoKeyTheme

object AppRoutes {
    const val ROUTE_PLAYGROUND = "playground"
    const val ROUTE_DICTIONARY = "dictionary"
    const val ROUTE_GUIDE = "guide"
    const val ROUTE_SETTINGS = "settings"
}

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val appTabs = listOf(
    NavTab(
        route = AppRoutes.ROUTE_PLAYGROUND,
        labelRes = R.string.nav_playground,
        selectedIcon = Icons.Filled.Keyboard,
        unselectedIcon = Icons.Outlined.Keyboard,
        testTag = "nav_playground",
    ),
    NavTab(
        route = AppRoutes.ROUTE_DICTIONARY,
        labelRes = R.string.nav_dictionary,
        selectedIcon = Icons.Filled.Book,
        unselectedIcon = Icons.Outlined.Book,
        testTag = "nav_dictionary",
    ),
    NavTab(
        route = AppRoutes.ROUTE_GUIDE,
        labelRes = R.string.nav_guide,
        selectedIcon = Icons.Filled.MenuBook,
        unselectedIcon = Icons.Outlined.MenuBook,
        testTag = "nav_guide",
    ),
    NavTab(
        route = AppRoutes.ROUTE_SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings",
    ),
)

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_REQUEST_MIC_PERMISSION = "extra_request_mic_permission"
    }

    private val viewModel: BornoViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val micLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { granted ->
                viewModel.onMicPermissionResult(granted)
            }

            LaunchedEffect(Unit) {
                if (intent?.getBooleanExtra(EXTRA_REQUEST_MIC_PERMISSION, false) == true) {
                    intent.removeExtra(EXTRA_REQUEST_MIC_PERMISSION)
                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
                viewModel.micPermissionRequests.collect {
                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }

            BornoKeyTheme(themeMode = settings.themeMode) {
                BornoKeyAppShell(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_REQUEST_MIC_PERMISSION, false)) {
            intent.removeExtra(EXTRA_REQUEST_MIC_PERMISSION)
            // Trigger via ViewModel event flow so active Compose launcher prompts immediately
            viewModel.playgroundController.requestMicPermission()
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshImeStatus()
        viewModel.refreshClipboard()
        viewModel.onMicPermissionResult(
            androidx.core.content.ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
}

@Composable
private fun BornoKeyAppShell(viewModel: BornoViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val phrases by viewModel.customPhrases.collectAsStateWithLifecycle()
    val learnedWords by viewModel.learnedWords.collectAsStateWithLifecycle()
    val learnedItemCount by viewModel.learnedItemCount.collectAsStateWithLifecycle()
    val imeStatus by viewModel.imeStatus.collectAsStateWithLifecycle()
    val editorState by viewModel.playgroundEditor.collectAsStateWithLifecycle()
    val playgroundProofread by viewModel.playgroundProofread.collectAsStateWithLifecycle()
    val keyboardState by viewModel.playgroundController.state.collectAsStateWithLifecycle()

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        appTabs.forEach { tab ->
                            val selected = currentDest?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        appTabs.forEach { tab ->
                            val selected = currentDest?.hierarchy?.any { it.route == tab.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = AppRoutes.ROUTE_PLAYGROUND,
                    ) {
                        composable(AppRoutes.ROUTE_PLAYGROUND) {
                            PlaygroundScreen(
                                imeStatus = imeStatus,
                                editorState = editorState,
                                playgroundProofread = playgroundProofread,
                                keyboardState = keyboardState,
                                controller = viewModel.playgroundController,
                                inputTarget = viewModel.playgroundInputTarget,
                                onSendMessage = viewModel::sendPlaygroundMessage,
                                onSaveDraftPhrase = viewModel::savePlaygroundDraftToDictionary,
                                onClearDraft = viewModel::clearPlaygroundDraft,
                                onApplyGrammarFix = viewModel::applyPlaygroundProofreadFix,
                                onSampleClick = viewModel::simulateSampleTyping,
                                onToggleThemeQuick = viewModel::toggleThemeQuick,
                                onOpenSettingsTab = { navigateToTab(AppRoutes.ROUTE_SETTINGS) },
                            )
                        }
                        composable(AppRoutes.ROUTE_DICTIONARY) {
                            DictionaryScreen(
                                phrases = phrases,
                                learnedWords = learnedWords,
                                onAddPhrase = viewModel::addPhrase,
                                onUpdatePhrase = viewModel::updatePhrase,
                                onDeletePhrase = viewModel::deletePhrase,
                                onDeleteLearnedWord = viewModel::deleteLearnedWord,
                            )
                        }
                        composable(AppRoutes.ROUTE_GUIDE) {
                            PhoneticGuideScreen()
                        }
                        composable(AppRoutes.ROUTE_SETTINGS) {
                            SettingsScreen(
                                settings = settings,
                                learnedItemCount = learnedItemCount,
                                onSetThemeMode = viewModel::setThemeMode,
                                onSetLanguage = viewModel::setActiveLanguage,
                                onSetBanglaAutoCorrect = viewModel::setBanglaAutoCorrect,
                                onSetEnglishAutoCorrect = viewModel::setEnglishAutoCorrect,
                                onSetBanglaSpellingGrammarCheck = viewModel::setBanglaSpellingGrammarCheck,
                                onSetDoubleSpaceDari = viewModel::setDoubleSpaceDari,
                                onSetShowNumberRow = viewModel::setShowNumberRow,
                                onSetShowBanglaHints = viewModel::setShowBanglaHints,
                                onSetShowKeyPopup = viewModel::setShowKeyPopup,
                                onSetHapticFeedback = viewModel::setHapticFeedback,
                                onSetClipboardEnabled = viewModel::setClipboardEnabled,
                                onSetVoiceSoftBoost = viewModel::setVoiceSoftBoost,
                                onClearLearnedDictionary = viewModel::clearLearnedDictionary,
                            )
                        }
                    }
                }
            }
        }
    }
}
