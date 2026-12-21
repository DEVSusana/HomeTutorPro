package com.devsusana.hometutorpro.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.devsusana.hometutorpro.R
import com.devsusana.hometutorpro.domain.entities.SueModelStatus
import com.devsusana.hometutorpro.navigation.graphs.authGraph
import com.devsusana.hometutorpro.navigation.graphs.mainGraph
import com.devsusana.hometutorpro.navigation.graphs.scheduleGraph
import com.devsusana.hometutorpro.navigation.graphs.studentGraph
import com.devsusana.hometutorpro.presentation.components.BottomNavigationBar
import com.devsusana.hometutorpro.presentation.components.rememberNavigationItems
import com.devsusana.hometutorpro.presentation.sue.SueOverlay
import com.devsusana.hometutorpro.presentation.sue.components.SueFab
import com.devsusana.hometutorpro.presentation.sue.components.SueOnboardingDialog
import com.devsusana.hometutorpro.presentation.viewmodels.SueViewModel
import kotlinx.coroutines.launch

@Composable
fun NavigationHost() {
    val navController = rememberNavController()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val navigationItems = rememberNavigationItems()
    
    var forceHideBottomBar by remember { mutableStateOf(false) }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    fun isRoute(route: Route): Boolean {
        return currentDestination?.hierarchy?.any { 
           it.hasRoute(route::class)
        } == true
    }

    val showNavigation = 
        isRoute(Route.Dashboard) ||
        isRoute(Route.WeeklySchedule) ||
        isRoute(Route.StudentList) ||
        isRoute(Route.Settings())

    val navigationControl = remember(scope, drawerState) {
        NavigationControl(
            setHideBottomBar = { forceHideBottomBar = it },
            openDrawer = { scope.launch { drawerState.open() } }
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = (isLandscape || forceHideBottomBar) && showNavigation,
        drawerContent = {
            ModalDrawerSheet {
                Spacer(Modifier.height(16.dp))
                navigationItems.forEach { item ->
                    val isSelected = currentDestination?.hierarchy?.any { it.hasRoute(item.route::class) } == true
                    NavigationDrawerItem(
                        label = { Text(item.label) },
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        selected = isSelected,
                        onClick = {
                            scope.launch { drawerState.close() }
                            if (!isSelected) {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.startDestinationId) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                    )
                }
            }
        }
    ) {
        CompositionLocalProvider(LocalNavigationControl provides navigationControl) {
            // Sue ViewModel — scoped at the navigation host level for global persistence
            val sueViewModel: SueViewModel = hiltViewModel()
            val sueUiState by sueViewModel.uiState.collectAsState()
            val snackbarHostState = remember { SnackbarHostState() }
            
            val context = LocalContext.current
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { isGranted ->
                if (isGranted) {
                    sueViewModel.onFabClick()
                }
            }

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showNavigation && !isLandscape && !forceHideBottomBar) {
                        BottomNavigationBar(navController)
                    }
                },
                floatingActionButton = {
                    if (showNavigation) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            if (isLandscape) {
                                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                    Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.cd_menu))
                                }
                            }
                            
                            if (isRoute(Route.StudentList)) {
                                FloatingActionButton(
                                    onClick = {
                                        navController.navigate(Route.StudentDetail("new"))
                                    },
                                    modifier = Modifier.testTag("add_student_button"),
                                    elevation = FloatingActionButtonDefaults.elevation(
                                        defaultElevation = 6.dp,
                                        pressedElevation = 12.dp
                                    )
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = stringResource(id = R.string.student_list_add_student))
                                }
                            }
                            
                            if (sueUiState.isDeviceCompatible && 
                                sueUiState.isSueEnabled && 
                                sueUiState.isSueFabVisible && 
                                sueUiState.modelStatus is SueModelStatus.Downloaded
                            ) {
                                SueFab(
                                    speechState = sueUiState.speechState,
                                    onClick = { 
                                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                            sueViewModel.onFabClick()
                                        } else {
                                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            ) { paddingValues ->
                val containerModifier = if (showNavigation) {
                    Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                } else {
                    Modifier.fillMaxSize()
                }

                Box(
                    modifier = containerModifier
                ) {
                    NavHost(
                        navController = navController, 
                        startDestination = Route.Splash,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        mainGraph(navController)
                        authGraph(navController)
                        studentGraph(navController)
                        scheduleGraph(navController)
                    }

                    if (sueUiState.isDeviceCompatible && sueUiState.isSueEnabled) {
                        SueOverlay(
                            uiState = sueUiState,
                            onDismiss = { sueViewModel.onDismiss() },
                            onConfirmAction = { sueViewModel.onConfirmAction() },
                            onCancelAction = { sueViewModel.onCancelAction() },
                            onDownloadModel = { sueViewModel.downloadModel() },
                            onCancelModelDownload = { sueViewModel.cancelModelDownload() },
                            onSuggestionClick = { suggestion -> sueViewModel.onSuggestionClick(suggestion) }
                        )
                    }

                    if (showNavigation && sueUiState.isDeviceCompatible && !sueUiState.isSueOnboardingCompleted) {
                        val downloadNotice = stringResource(R.string.sue_download_background_notice)
                        val downloadAction = stringResource(R.string.sue_download_background_action)
                        SueOnboardingDialog(
                            onEnableSue = { 
                                sueViewModel.enableSueFromOnboarding()
                                scope.launch {
                                    val result = snackbarHostState.showSnackbar(
                                        message = downloadNotice,
                                        actionLabel = downloadAction,
                                        duration = SnackbarDuration.Long
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        navController.navigate(Route.Settings(scrollToSue = true))
                                    }
                                }
                            },
                            onClassicMode = { sueViewModel.disableSueFromOnboarding() }
                        )
                    }
                }
            }
        }
    }
}