package com.cloestro.kdrivegallery.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Search
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.cloestro.kdrivegallery.KDriveGalleryApp
import com.cloestro.kdrivegallery.R
import android.net.Uri
import com.cloestro.kdrivegallery.ui.albums.AlbumDetailScreen
import com.cloestro.kdrivegallery.ui.albums.AlbumsScreen
import com.cloestro.kdrivegallery.ui.appViewModelFactory
import com.cloestro.kdrivegallery.ui.photos.PhotosScreen
import com.cloestro.kdrivegallery.ui.photos.PhotosViewModel
import com.cloestro.kdrivegallery.ui.search.SearchScreen
import com.cloestro.kdrivegallery.ui.settings.ConnectScreen
import com.cloestro.kdrivegallery.ui.settings.ConnectViewModel
import com.cloestro.kdrivegallery.ui.settings.FolderPickerScreen
import com.cloestro.kdrivegallery.ui.viewer.ViewerScreen

private data class TopDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val destinations = listOf(
    TopDestination("photos", R.string.tab_photos, Icons.Filled.Photo, Icons.Outlined.Photo),
    TopDestination("albums", R.string.tab_albums, Icons.Filled.Collections, Icons.Outlined.Collections),
    TopDestination("map", R.string.tab_map, Icons.Filled.Map, Icons.Outlined.Map),
    TopDestination("search", R.string.tab_search, Icons.Filled.Search, Icons.Outlined.Search),
)

@Composable
fun AppNavigation() {
    val app = LocalContext.current.applicationContext as KDriveGalleryApp
    val container = app.container
    val context = androidx.compose.ui.platform.LocalContext.current
    val factory = appViewModelFactory(container, context)
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showBottomBar = destinations.any { d -> currentDestination?.hierarchy?.any { it.route == d.route } == true }
    val isViewer = currentDestination?.route?.startsWith("viewer") == true
    val compact = com.cloestro.kdrivegallery.ui.isCompactScreen()

    var navExpanded by rememberSaveable { mutableStateOf(false) }
    var photosModeName by rememberSaveable { mutableStateOf(com.cloestro.kdrivegallery.ui.photos.LibraryMode.All.name) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())) {
            NavHost(
                navController = navController,
                startDestination = "photos",
                modifier = Modifier.fillMaxSize(),
            ) {
                composable("photos") {
                    val vm: PhotosViewModel = viewModel(factory = factory)
                    val items by vm.items.collectAsStateWithLifecycle()
                    val authState by vm.authState.collectAsStateWithLifecycle()
                    val uiState by vm.uiState.collectAsStateWithLifecycle()
                    PhotosScreen(
                        items = items,
                        authState = authState,
                        isLoading = uiState.isLoading,
                        error = uiState.error,
                        progressMessage = uiState.progressMessage,
                        modeName = photosModeName,
                        onModeNameChange = { photosModeName = it },
                        showModeBar = (navExpanded == false),
                        onRefresh = vm::refresh,
                        onAutoRefresh = vm::autoRefresh,
                        onConnectClick = { navController.navigate("connect") },
                        onItemClick = { item -> navController.navigate("viewer/${item.id}") },
                        bottomControls = { modePill ->
                            BottomControls(
                                currentRoute = currentDestination?.route,
                                navExpanded = navExpanded,
                                onToggleExpanded = { navExpanded = (navExpanded == false) },
                                onSearch = {
                                    navExpanded = false
                                    navController.navigate("search") {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onNavigate = { route ->
                                    navExpanded = false
                                    navController.navigate(route) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                centerContent = modePill,
                            )
                        },
                    )
                }
                composable("albums") {
                    AlbumsScreen(
                        factory = factory,
                        onAlbumClick = { albumId -> navController.navigate("album/${Uri.encode(albumId)}") },
                    )
                }
                composable(
                    route = "album/{albumId}",
                    arguments = listOf(navArgument("albumId") { type = NavType.StringType }),
                ) { backStackEntry ->
                    val albumId = Uri.decode(backStackEntry.arguments?.getString("albumId").orEmpty())
                    AlbumDetailScreen(
                        albumId = albumId,
                        factory = factory,
                        onBack = { navController.popBackStack() },
                        onItemClick = { aId, itemId ->
                            navController.navigate("viewer/$itemId?album=${Uri.encode(aId)}")
                        },
                        onOpenMap = { aId -> navController.navigate("album_map/${Uri.encode(aId)}") },
                    )
                }
                composable("map") {
                    com.cloestro.kdrivegallery.ui.map.MapScreen(factory = factory, onItemClick = { id -> navController.navigate("viewer/$id") })
                }
                composable(
                    route = "album_map/{albumId}",
                    arguments = listOf(navArgument("albumId") { type = NavType.StringType }),
                ) { backStackEntry ->
                    val albumId = Uri.decode(backStackEntry.arguments?.getString("albumId").orEmpty())
                    com.cloestro.kdrivegallery.ui.map.MapScreen(
                        factory = factory,
                        albumId = albumId,
                        onItemClick = { id -> navController.navigate("viewer/$id?album=${Uri.encode(albumId)}") },
                    )
                }
                composable("search") {
                    SearchScreen(factory = factory, onItemClick = { id -> navController.navigate("viewer/$id") })
                }
                composable("connect") {
                    val authState by container.authRepository.state.collectAsStateWithLifecycle()
                    val connectVm: ConnectViewModel = viewModel(factory = factory)
                    val connectState by connectVm.uiState.collectAsStateWithLifecycle()
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val fullSyncPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
                    ) { granted ->
                        com.cloestro.kdrivegallery.data.sync.SyncWorker.enqueue(context)
                        android.widget.Toast.makeText(
                            context,
                            if (granted) "Full sync started in background." else "Full sync started (notification permission denied).",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                    ConnectScreen(
                        authState = authState,
                        isConnecting = connectState.isConnecting,
                        error = connectState.error,
                        info = connectState.info,
                        onConnect = connectVm::connect,
                        onRediscover = connectVm::rediscover,
                        onChangeFolder = { navController.navigate("folder_picker") },
                        onFullSync = {
                            val needsPermission = android.os.Build.VERSION.SDK_INT >= 33 &&
                                androidx.core.content.ContextCompat.checkSelfPermission(
                                    context,
                                    android.Manifest.permission.POST_NOTIFICATIONS,
                                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                            if (needsPermission) {
                                fullSyncPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                com.cloestro.kdrivegallery.data.sync.SyncWorker.enqueue(context)
                                android.widget.Toast.makeText(context, "Full sync started in background.", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        onExportExif = { connectVm.exportExifJson() },
                        onImportExifJson = connectVm::restoreExifJson,
                        onShowInfo = connectVm::showInfo,
                        onShowError = connectVm::showError,
                        onWifiOnlyMetadataScanChange = { container.authRepository.setWifiOnlyMetadataScan(it) },
                        onSignOut = {
                            connectVm.clearMessages()
                            container.authRepository.signOut()
                        },
                        onDone = { navController.popBackStack() },
                    )
                }
                composable("folder_picker") {
                    FolderPickerScreen(
                        factory = factory,
                        onBack = { navController.popBackStack() },
                        onFolderSelected = {
                            navController.popBackStack(route = "connect", inclusive = true)
                        },
                    )
                }
                composable(
                    route = "viewer/{itemId}?album={album}",
                    arguments = listOf(
                        navArgument("itemId") { type = NavType.StringType },
                        navArgument("album") {
                            type = NavType.StringType
                            defaultValue = ""
                            nullable = true
                        },
                    ),
                ) { backStackEntry ->
                    val itemId = backStackEntry.arguments?.getString("itemId").orEmpty()
                    val albumArg = backStackEntry.arguments?.getString("album").orEmpty()
                    val albumId = if (albumArg.isBlank()) null else Uri.decode(albumArg)
                    ViewerScreen(
                        itemId = itemId,
                        albumId = albumId,
                        factory = factory,
                        onBack = { navController.popBackStack() },
                    )
                }
            }

            if (showBottomBar && isViewer == false && currentDestination?.route != "photos") {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 12.dp, end = 12.dp, bottom = 20.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BottomControls(
                        currentRoute = currentDestination?.route,
                        navExpanded = navExpanded,
                        onToggleExpanded = { navExpanded = (navExpanded == false) },
                        onSearch = {
                            navExpanded = false
                            navController.navigate("search") {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onNavigate = { route ->
                            navExpanded = false
                            navController.navigate(route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun BottomControls(
    currentRoute: String?,
    navExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSearch: () -> Unit,
    onNavigate: (String) -> Unit,
    centerContent: @Composable () -> Unit = {},
) {
    val selectedIsSearch = currentRoute == "search"

    // Left: nav/photo button
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
        shape = RoundedCornerShape(50),
    ) {
        FilledTonalIconButton(
            onClick = onToggleExpanded,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (navExpanded || (currentRoute in listOf("photos", "albums", "map") && selectedIsSearch == false)) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                contentColor = if (navExpanded || (currentRoute in listOf("photos", "albums", "map") && selectedIsSearch == false)) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Icon(
                when (currentRoute) {
                    "albums" -> Icons.Filled.Collections
                    "map" -> Icons.Filled.Map
                    else -> Icons.Filled.Photo
                },
                contentDescription = "Navigation"
            )
        }
    }

    // Expanded nav options (to the right of nav button)
    AnimatedVisibility(visible = navExpanded) {
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
            tonalElevation = 2.dp,
            shadowElevation = 2.dp,
            shape = RoundedCornerShape(50),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val items = listOf(
                    Triple("photos", Icons.Filled.Photo, Icons.Outlined.Photo),
                    Triple("albums", Icons.Filled.Collections, Icons.Outlined.Collections),
                    Triple("map", Icons.Filled.Map, Icons.Outlined.Map),
                )
                items.forEach { (route, selectedIcon, unselectedIcon) ->
                    val selected = currentRoute == route
                    FilledTonalIconButton(
                        onClick = { onNavigate(route) },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Icon(if (selected) selectedIcon else unselectedIcon, contentDescription = route)
                    }
                }
            }
        }
    }

    // Middle: mode pill (Photos screen)
    centerContent()

    // Right: search
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
        shape = RoundedCornerShape(50),
    ) {
        FilledTonalIconButton(
            onClick = onSearch,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (selectedIsSearch) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                contentColor = if (selectedIsSearch) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Icon(Icons.Filled.Search, contentDescription = "Search")
        }
    }
}
