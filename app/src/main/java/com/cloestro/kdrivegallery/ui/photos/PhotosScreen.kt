package com.cloestro.kdrivegallery.ui.photos

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import com.cloestro.kdrivegallery.data.auth.AuthState
import com.cloestro.kdrivegallery.data.model.MediaItem
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class LibraryMode(val label: String) {
    Years("Years"),
    Months("Months"),
    All("All"),
}

private enum class MediaFilter(val label: String) {
    All("All"),
    Photos("Photos"),
    Videos("Videos"),
    Favorites("Favorites"),
}

private val DAY_HEADER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.getDefault())
private val MONTH_NAME: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMMM", Locale.getDefault())
private val MONTH_YEAR: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotosScreen(
    items: List<MediaItem>,
    authState: AuthState,
    isLoading: Boolean,
    error: String?,
    progressMessage: String? = null,
    modeName: String = LibraryMode.All.name,
    onModeNameChange: (String) -> Unit = {},
    showModeBar: Boolean = true,
    onRefresh: () -> Unit,
    onAutoRefresh: () -> Unit,
    onConnectClick: () -> Unit,
    onItemClick: (MediaItem) -> Unit,
    bottomControls: @Composable (@Composable () -> Unit) -> Unit = { it() },
) {
    val compact = com.cloestro.kdrivegallery.ui.isCompactScreen()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    // No automatic sync on app start: user can pull-to-refresh or tap refresh.
    // This avoids unnecessary network/battery use and makes sync state predictable.

    var filterName by rememberSaveable { mutableStateOf(MediaFilter.All.name) }
    var filterYear by rememberSaveable { mutableStateOf(0) }
    var filterMonth by rememberSaveable { mutableStateOf(0) }

    val mode = LibraryMode.valueOf(modeName)
    val mediaFilter = MediaFilter.valueOf(filterName)

    val filtered = remember(items, mediaFilter, filterYear, filterMonth) {
        items.filter { item ->
            val typeMatches = when (mediaFilter) {
                MediaFilter.All -> true
                MediaFilter.Photos -> !item.isVideo
                MediaFilter.Videos -> item.isVideo
                MediaFilter.Favorites -> item.isFavorite
            }
            val yearMatches = filterYear == 0 || item.takenAt.year == filterYear
            val monthMatches = filterMonth == 0 || item.takenAt.monthValue == filterMonth
            typeMatches && yearMatches && monthMatches
        }
    }

    val hasDateFilter = filterYear != 0 || filterMonth != 0

    fun clearDateFilter() {
        filterYear = 0
        filterMonth = 0
    }

    var showHeader by rememberSaveable { mutableStateOf(true) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AnimatedVisibility(
                visible = showHeader,
                enter = expandVertically(animationSpec = tween(220), expandFrom = Alignment.Top) + fadeIn(tween(180)),
                exit = shrinkVertically(animationSpec = tween(220), shrinkTowards = Alignment.Top) + fadeOut(tween(150)),
            ) {
            TopAppBar(
                title = {
                    Column {
                        Text("Library", fontWeight = FontWeight.Bold)
                        if (authState.isSignedIn) {
                            val count = if (items.isNotEmpty()) countLabel(items.size) else null
                            val sync = syncLabel(authState.lastSyncEpochMs, isLoading)
                            val subtitle = listOfNotNull(count, sync).joinToString(" · ")
                            if (subtitle.isNotEmpty()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (authState.isSignedIn) {
                        IconButton(onClick = onRefresh, enabled = !isLoading) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                        }
                    }
                    IconButton(onClick = onConnectClick) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(),
            )
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (isLoading) {
                SyncStatusRow(message = progressMessage)
            }
            if (error != null) {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            androidx.compose.material3.pulltorefresh.PullToRefreshBox(
                isRefreshing = isLoading,
                onRefresh = { if (authState.isSignedIn) onRefresh() },
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    !authState.isSignedIn -> EmptyState(
                    title = "Connect kDrive",
                    body = "Add your Infomaniak API token once. The app finds your drive and Photos folder automatically.",
                    action = "Connect",
                    onAction = onConnectClick,
                )

                items.isEmpty() && !isLoading -> EmptyState(
                    title = "No photos yet",
                    body = "Refresh to scan \"${authState.folderName ?: "Root"}\" and all of its sub-folders, or choose another folder in settings.",
                    action = "Refresh",
                    onAction = onRefresh,
                )

                else -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        AnimatedVisibility(
                            visible = showHeader,
                            enter = expandVertically(animationSpec = tween(220), expandFrom = Alignment.Top) + fadeIn(tween(180)),
                            exit = shrinkVertically(animationSpec = tween(220), shrinkTowards = Alignment.Top) + fadeOut(tween(150)),
                        ) {
                        FilterRow(
                            mediaFilter = mediaFilter,
                            onMediaFilter = { filterName = it.name },
                            filterYear = filterYear,
                            filterMonth = filterMonth,
                            onClearYear = {
                                filterYear = 0
                                filterMonth = 0
                            },
                            onClearMonth = { filterMonth = 0 },
                            onClearAll = {
                                filterName = MediaFilter.All.name
                                clearDateFilter()
                            },
                        )
                        }

                        if (filtered.isEmpty()) {
                            EmptyState(
                                title = "No matching photos",
                                body = "Nothing matches the current filters.",
                                action = "Clear filters",
                                onAction = {
                                    filterName = MediaFilter.All.name
                                    clearDateFilter()
                                },
                            )
                        } else {
                            when (mode) {
                                LibraryMode.All -> AllPhotosGrid(
                                    items = filtered,
                                    onItemClick = onItemClick,
                                    onHeaderVisible = { showHeader = it },
                                )

                                LibraryMode.Months -> CollectionGrid(
                                    entries = remember(filtered, filterYear) {
                                        filtered.groupBy { YearMonth.from(it.takenAt) }
                                            .entries
                                            .sortedByDescending { it.key }
                                    },
                                    cardAspect = 1f,
                                    title = { key -> key.format(MONTH_NAME) },
                                    subtitle = { key, count -> "${key.year}  ·  ${countLabel(count)}" },
                                    onSelect = { key ->
                                        filterYear = key.year
                                        filterMonth = key.monthValue
                                        onModeNameChange(LibraryMode.All.name)
                                    },
                                    onHeaderVisible = { showHeader = it },
                                )

                                LibraryMode.Years -> CollectionGrid(
                                    entries = remember(filtered) {
                                        filtered.groupBy { it.takenAt.year }
                                            .entries
                                            .sortedByDescending { it.key }
                                    },
                                    cardAspect = 0.82f,
                                    title = { year -> year.toString() },
                                    subtitle = { _, count -> countLabel(count) },
                                    onSelect = { year ->
                                        filterYear = year
                                        filterMonth = 0
                                        onModeNameChange(LibraryMode.Months.name)
                                    },
                                    onHeaderVisible = { showHeader = it },
                                )
                            }
                        }
                    }
                }
                }
            }
        }


        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 12.dp, end = 12.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            bottomControls {
                if (showModeBar && authState.isSignedIn && items.isNotEmpty()) {
                    LibraryModeBar(
                        mode = mode,
                        onModeChange = { next ->
                            onModeNameChange(next.name)
                            when (next) {
                                LibraryMode.Years -> clearDateFilter()
                                LibraryMode.Months -> filterMonth = 0
                                LibraryMode.All -> clearDateFilter()
                            }
                        },
                    )
                }
            }
        }
        }
    }
}

/* ------------------------------------------------------------------------- */
/*  Top filter row                                                           */
/* ------------------------------------------------------------------------- */

@Composable
private fun FilterRow(
    mediaFilter: MediaFilter,
    onMediaFilter: (MediaFilter) -> Unit,
    filterYear: Int,
    filterMonth: Int,
    onClearYear: () -> Unit,
    onClearMonth: () -> Unit,
    onClearAll: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaFilter.entries.forEach { filter ->
            FilterChip(
                selected = filter == mediaFilter,
                onClick = { onMediaFilter(filter) },
                label = { Text(filter.label) },
            )
        }

        if (filterYear != 0) {
            FilterChip(
                selected = true,
                onClick = onClearYear,
                label = { Text(filterYear.toString()) },
                trailingIcon = {
                    Icon(Icons.Filled.Close, contentDescription = "Clear year", modifier = Modifier.size(16.dp))
                },
            )
        }

        if (filterMonth != 0 && filterYear != 0) {
            val key = YearMonth.of(filterYear, filterMonth)
            FilterChip(
                selected = true,
                onClick = onClearMonth,
                label = { Text(key.format(MONTH_YEAR)) },
                trailingIcon = {
                    Icon(Icons.Filled.Close, contentDescription = "Clear month", modifier = Modifier.size(16.dp))
                },
            )
        }

        if (mediaFilter != MediaFilter.All || filterYear != 0 || filterMonth != 0) {
            FilterChip(
                selected = false,
                onClick = onClearAll,
                label = { Text("Clear") },
            )
        }
    }
}

/* ------------------------------------------------------------------------- */
/*  All photos: exactly three square columns per row                         */
/* ------------------------------------------------------------------------- */

@Composable
private fun AllPhotosGrid(
    items: List<MediaItem>,
    onItemClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    onHeaderVisible: (Boolean) -> Unit = {},
) {
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val firstVisibleDate = if (items.isEmpty()) null else {
        val index = gridState.firstVisibleItemIndex.coerceIn(0, items.lastIndex)
        items[index].takenAt.toLocalDate()
    }
    val showJumpToTop = gridState.firstVisibleItemIndex > 12
    var prevIndex by remember { mutableIntStateOf(0) }
    var prevOffset by remember { mutableIntStateOf(0) }
    LaunchedEffect(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset) {
        val index = gridState.firstVisibleItemIndex
        val offset = gridState.firstVisibleItemScrollOffset
        val scrollingDown = index > prevIndex || (index == prevIndex && offset > prevOffset + 8)
        val scrollingUp = index < prevIndex || (index == prevIndex && offset < prevOffset - 8)
        when {
            index == 0 && offset < 10 -> onHeaderVisible(true)
            scrollingDown && index > 1 -> onHeaderVisible(false)
            scrollingUp -> onHeaderVisible(true)
        }
        prevIndex = index
        prevOffset = offset
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 2.dp, bottom = 100.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(items, key = { it.id }) { item ->
                SquareThumbnail(item = item, onClick = { onItemClick(item) })
            }
        }

        if (firstVisibleDate != null) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(10.dp),
                shadowElevation = 0.dp,
                modifier = Modifier.padding(start = 12.dp, top = 8.dp),
            ) {
                Text(
                    text = firstVisibleDate.format(DAY_HEADER),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = showJumpToTop,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 96.dp),
        ) {
            SmallFloatingActionButton(
                onClick = {
                    scope.launch { gridState.animateScrollToItem(0) }
                },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Icon(Icons.Filled.ArrowUpward, contentDescription = "Back to top")
            }
        }
    }
}

@Composable
private fun SquareThumbnail(item: MediaItem, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = item.thumbnailUrl ?: item.previewUrl,
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (item.isVideo) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
                Text(text = "Video", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            }
        }
        if (item.isFavorite) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.9f)),
            )
        }
    }
}

/* ------------------------------------------------------------------------- */
/*  Years / months overview                                                  */
/* ------------------------------------------------------------------------- */

@Composable
private fun <K> CollectionGrid(
    entries: List<Map.Entry<K, List<MediaItem>>>,
    cardAspect: Float,
    title: (K) -> String,
    subtitle: (K, Int) -> String,
    onSelect: (K) -> Unit,
    modifier: Modifier = Modifier,
    onHeaderVisible: (Boolean) -> Unit = {},
) {
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    var prevIndex by remember { mutableIntStateOf(0) }
    var prevOffset by remember { mutableIntStateOf(0) }
    LaunchedEffect(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset) {
        val index = gridState.firstVisibleItemIndex
        val offset = gridState.firstVisibleItemScrollOffset
        val scrollingDown = index > prevIndex || (index == prevIndex && offset > prevOffset + 8)
        val scrollingUp = index < prevIndex || (index == prevIndex && offset < prevOffset - 8)
        when {
            index == 0 && offset < 10 -> onHeaderVisible(true)
            scrollingDown && index > 1 -> onHeaderVisible(false)
            scrollingUp -> onHeaderVisible(true)
        }
        prevIndex = index
        prevOffset = offset
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        state = gridState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 100.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(entries, key = { it.key.toString() }) { entry ->
            CollectionCard(
                title = title(entry.key),
                subtitle = subtitle(entry.key, entry.value.size),
                cover = entry.value.firstOrNull(),
                aspect = cardAspect,
                onClick = { onSelect(entry.key) },
            )
        }
    }
}

@Composable
private fun CollectionCard(
    title: String,
    subtitle: String,
    cover: MediaItem?,
    aspect: Float,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
    ) {
        if (cover != null) {
            AsyncImage(
                model = cover.thumbnailUrl ?: cover.previewUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.55f to Color.Black.copy(alpha = 0.15f),
                        1f to Color.Black.copy(alpha = 0.72f),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp),
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/* ------------------------------------------------------------------------- */
/*  Bottom Years / Months / All bar                                          */
/* ------------------------------------------------------------------------- */

@Composable
private fun LibraryModeBar(mode: LibraryMode, onModeChange: (LibraryMode) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.58f),
        tonalElevation = 3.dp,
        shadowElevation = 1.dp,
        shape = RoundedCornerShape(50),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LibraryMode.entries.forEach { entry ->
                val selected = entry == mode
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Transparent
                    },
                    contentColor = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onModeChange(entry) },
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = entry.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------------- */
/*  Helpers                                                                  */
/* ------------------------------------------------------------------------- */

@Composable
private fun SyncStatusRow(message: String?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = message ?: "Syncing…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun countLabel(count: Int): String =
    when (count) {
        1 -> "1 photo"
        else -> "${NumberFormat.getIntegerInstance(Locale.getDefault()).format(count)} photos"
    }

private fun syncLabel(lastSyncEpochMs: Long, isLoading: Boolean): String? {
    if (isLoading) return "Syncing…"
    if (lastSyncEpochMs <= 0L) return "Not synced yet"
    val diff = (System.currentTimeMillis() - lastSyncEpochMs).coerceAtLeast(0L)
    val minutes = diff / 60_000L
    val hours = minutes / 60
    val days = hours / 24
    val relative = when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        hours < 24 -> "$hours h ago"
        days == 1L -> "yesterday"
        days < 7 -> "$days days ago"
        else -> {
            val fmt = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
            java.time.Instant.ofEpochMilli(lastSyncEpochMs)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDate()
                .format(fmt)
        }
    }
    return "Synced $relative"
}

@Composable
private fun EmptyState(title: String, body: String, action: String, onAction: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
            )
            Button(onClick = onAction) { Text(action) }
        }
    }
}
