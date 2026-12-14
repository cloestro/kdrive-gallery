package com.cloestro.kdrivegallery.ui.viewer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.cloestro.kdrivegallery.KDriveGalleryApp
import com.cloestro.kdrivegallery.data.api.KDriveApi
import com.cloestro.kdrivegallery.data.metadata.PhotoMetadata
import com.cloestro.kdrivegallery.data.model.MediaItem
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TOP_DATE: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault())
private val TOP_TIME: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
private val EXACT_DATE: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE d MMMM yyyy 'at' HH:mm:ss", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(
    itemId: String,
    albumId: String? = null,
    factory: androidx.lifecycle.ViewModelProvider.Factory,
    onBack: () -> Unit,
) {
    val vm: ViewerViewModel = viewModel(factory = factory)
    val items by vm.itemsForAlbum(albumId).collectAsStateWithLifecycle(initialValue = emptyList())
    val fallback by produceState<MediaItem?>(initialValue = null, itemId) {
        value = vm.load(itemId)
    }
    val context = LocalContext.current

    if (items.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            if (fallback == null) {
                CircularProgressIndicator(color = Color.White)
            } else {
                SingleItem(item = fallback!!, onBack = onBack)
            }
        }
        return
    }

    val startIndex = items.indexOfFirst { it.id == itemId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = startIndex, pageCount = { items.size })
    val current = items.getOrNull(pagerState.currentPage) ?: items.first()
    var showInfo by rememberSaveable { mutableStateOf(false) }
    var metadata by remember { mutableStateOf<PhotoMetadata?>(null) }
    var metadataLoading by remember { mutableStateOf(false) }
    var isZoomed by remember { mutableStateOf(false) }

    LaunchedEffect(showInfo, current.id) {
        if (!showInfo) return@LaunchedEffect
        metadataLoading = true
        metadata = vm.metadataFor(current)
        metadataLoading = false
    }

    val stripState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(pagerState.currentPage) {
        isZoomed = false
        stripState.animateScrollToItem(pagerState.currentPage)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .observeSwipeUp(enabled = !isZoomed) { showInfo = true },
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            key = { items[it].id },
            userScrollEnabled = !isZoomed,
        ) { page ->
            val item = items[page]
            if (item.isVideo) {
                InlineVideo(item = item, active = pagerState.currentPage == page)
            } else {
                ZoomableImage(
                    item = item,
                    onZoomChanged = { zoomed ->
                        if (page == pagerState.currentPage) isZoomed = zoomed
                    },
                )
            }
        }

        // Top: back button, date/time, info.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                    ),
                )
                .statusBarsPadding()
                .padding(top = 4.dp, bottom = 22.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 6.dp)
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.28f)),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.Center),
            ) {
                Text(
                    text = current.takenAt.format(TOP_DATE),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = current.takenAt.format(TOP_TIME),
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.sp,
                )
            }

            Row(
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = { openInKDrive(context, current.driveId, current.fileId) },
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.28f)),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Open in kDrive",
                        tint = Color.White,
                    )
                }
                IconButton(
                    onClick = { showInfo = true },
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.28f)),
                ) {
                    Icon(Icons.Outlined.Info, contentDescription = "Info", tint = Color.White)
                }
            }
        }

        // Bottom: filmstrip of neighbouring shots.
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)),
                    ),
                )
                .navigationBarsPadding()
                .padding(top = 26.dp, bottom = 10.dp),
        ) {
            LazyRow(
                state = stripState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                    val selected = index == pagerState.currentPage
                    Box(
                        modifier = Modifier
                            .size(if (selected) 58.dp else 44.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(7.dp),
                            )
                            .clickable {
                                scope.launch { pagerState.animateScrollToPage(index) }
                            },
                    ) {
                        AsyncImage(
                            model = item.thumbnailUrl ?: item.previewUrl,
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (item.isVideo) {
                            Text(
                                text = "▶",
                                color = Color.White,
                                fontSize = 10.sp,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .padding(horizontal = 3.dp),
                            )
                        }
                    }
                }
            }
            Text(
                text = "${pagerState.currentPage + 1} of ${items.size}",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 6.dp),
            )
        }
    }

    if (showInfo) {
        ModalBottomSheet(
            onDismissRequest = { showInfo = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            MetadataContent(
                item = current,
                metadata = metadata,
                loading = metadataLoading,
                onOpenMap = { lat, lon -> openInMaps(context, lat, lon) },
                onOpenInKDrive = { openInKDrive(context, current.driveId, current.fileId) },
            )
        }
    }
}

/* ------------------------------------------------------------------------- */
/*  Single fallback (e.g. deep link to an item not in the current index)      */
/* ------------------------------------------------------------------------- */

@Composable
private fun SingleItem(
    item: MediaItem,
    onBack: () -> Unit,
) {
    // Simply reuse the main viewer with a one-item list via the fallback path.
    Box(modifier = Modifier.fillMaxSize()) {
        if (item.isVideo) {
            InlineVideo(item = item, active = true)
        } else {
            ZoomableImage(item = item)
        }
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .statusBarsPadding()
                .padding(8.dp)
                .size(42.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.35f)),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
        }
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = item.takenAt.format(TOP_DATE),
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = item.takenAt.format(TOP_TIME),
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 12.sp,
            )
        }
    }
}

/* ------------------------------------------------------------------------- */
/*  Media                                                                     */
/* ------------------------------------------------------------------------- */

@Composable
private fun ZoomableImage(
    item: MediaItem,
    onZoomChanged: (Boolean) -> Unit = {},
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(item.id) {
        scale = 1f
        offset = Offset.Zero
        onZoomChanged(false)
    }

    LaunchedEffect(scale) {
        onZoomChanged(scale > 1.01f)
    }

    val context = LocalContext.current
    val fullModel = remember(item.id) {
        ImageRequest.Builder(context)
            .data(KDriveApi.downloadUrl(item.driveId, item.fileId))
            .crossfade(true)
            .build()
    }
    val previewModel = remember(item.id) { item.previewUrl ?: item.thumbnailUrl }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.id) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.01f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.8f
                        }
                    },
                )
            }
            .pointerInput(item.id) {
                awaitEachGesture {
                    // Don't interfere when not zoomed: let HorizontalPager handle swipes.
                    // But do handle pinch-to-zoom (2+ pointers).
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val zoomed = scale > 1.01f
                        val pointerCount = event.changes.count { it.pressed }
                        if (pointerCount >= 2) {
                            // Pinch zoom / two-finger pan.
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                val newScale = (scale * zoomChange).coerceIn(1f, 6f)
                                scale = newScale
                                offset = if (newScale <= 1.01f) Offset.Zero else offset + panChange
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } else if (zoomed && pointerCount == 1) {
                            // Pan while zoomed.
                            val panChange = event.calculatePan()
                            if (panChange != Offset.Zero) {
                                offset += panChange
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                        // If not zoomed and 1 pointer: do NOT consume, pager swipes.
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
    ) {
        if (previewModel != null) {
            AsyncImage(
                model = previewModel,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        AsyncImage(
            model = fullModel,
            contentDescription = item.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun InlineVideo(item: MediaItem, active: Boolean) {
    val context = LocalContext.current
    val app = context.applicationContext as KDriveGalleryApp
    val exoPlayer = remember(item.id) {
        val factory = OkHttpDataSource.Factory(app.container.okHttpClient)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(factory))
            .build()
            .apply {
                setMediaItem(ExoMediaItem.fromUri(KDriveApi.downloadUrl(item.driveId, item.fileId)))
                prepare()
            }
    }

    LaunchedEffect(active) {
        exoPlayer.playWhenReady = active
        if (active) exoPlayer.play() else exoPlayer.pause()
    }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    AndroidView(
        factory = {
            PlayerView(it).apply {
                player = exoPlayer
                useController = true
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

/* ------------------------------------------------------------------------- */
/*  Metadata sheet                                                            */
/* ------------------------------------------------------------------------- */

@Composable
private fun MetadataContent(
    item: MediaItem,
    metadata: PhotoMetadata?,
    loading: Boolean,
    onOpenMap: (Double, Double) -> Unit,
    onOpenInKDrive: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (loading && metadata == null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 10.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Reading photo details…", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item {
            SectionTitle("Date & time")
            DetailRow("Captured", (metadata?.takenAt ?: item.takenAt).format(EXACT_DATE))
        }

        val info = metadata
        if (info != null) {
            if (info.device != null || info.lens != null) {
                item {
                    SectionTitle("Camera")
                    val device = info.device
                    if (device != null) DetailRow("Device", device)
                    if (info.lens != null) DetailRow("Lens", info.lens)
                }
            }

            val settings = listOfNotNull(
                info.aperture?.let { "Aperture" to it },
                info.shutterSpeed?.let { "Shutter" to it },
                info.iso?.let { "ISO" to it },
                info.focalLength?.let { "Focal length" to it },
            )
            if (settings.isNotEmpty()) {
                item {
                    settings.forEach { (label, value) -> DetailRow(label, value) }
                }
            }

            if (info.hasLocation) {
                item { SectionTitle("Location") }
                item {
                    OsmMap(
                        latitude = info.latitude!!,
                        longitude = info.longitude!!,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clickable { onOpenMap(info.latitude, info.longitude) },
                    )
                }
                item {
                    OutlinedButton(onClick = { onOpenMap(info.latitude!!, info.longitude!!) }) {
                        Icon(
                            Icons.Filled.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Open in Maps")
                    }
                }
            } else {
                item {
                    SectionTitle("Location")
                    Text(
                        text = "No location stored in this photo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            SectionTitle("File")
            DetailRow("Resolution", metadata?.resolutionLabel() ?: "—")
            DetailRow("Size", formatBytes(item.sizeBytes))
            DetailRow("Stored in", "Infomaniak kDrive")
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onOpenInKDrive) {
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Open in kDrive")
            }
        }

        if (metadata != null && !metadata.hasExif) {
            item {
                Text(
                    text = "No EXIF information was found in this file. kDrive does not index camera " +
                        "metadata itself, so only the file data is shown.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            HorizontalDivider(modifier = Modifier.padding(top = 6.dp))
            Text(
                text = "Swipe down to close",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text.uppercase(Locale.getDefault()),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(112.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "—"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format(Locale.getDefault(), "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.getDefault(), "%.0f KB", kb)
        else -> "$bytes B"
    }
}

private fun openInKDrive(context: Context, driveId: Int, fileId: Long) {
    val url = "https://kdrive.infomaniak.com/app/drive/$driveId/redirect/$fileId"
    val kdriveIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        setPackage("com.infomaniak.drive")
    }
    val opened = runCatching { context.startActivity(kdriveIntent) }.isSuccess
    if (!opened) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
}

private fun Modifier.observeSwipeUp(enabled: Boolean = true, onSwipeUp: () -> Unit): Modifier =
    pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitPointerEventScope {
            var start: Offset? = null
            var fired = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val changes = event.changes
                if (changes.size != 1) {
                    start = null
                    fired = false
                    continue
                }
                val change = changes.first()
                if (!change.pressed) {
                    start = null
                    fired = false
                    continue
                }
                val current = change.position
                if (start == null) {
                    start = current
                    fired = false
                }
                val s = start ?: continue
                val dx = current.x - s.x
                val dy = current.y - s.y
                if (!fired && dy < -120f && kotlin.math.abs(dy) > kotlin.math.abs(dx) * 1.8f) {
                    fired = true
                    onSwipeUp()
                }
            }
        }
    }

private fun openInMaps(context: Context, latitude: Double, longitude: Double) {
    val geo = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude"),
    )
    runCatching { context.startActivity(geo) }.onFailure {
        val web = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.openstreetmap.org/?mlat=$latitude&mlon=$longitude#map=15/$latitude/$longitude"),
        )
        runCatching { context.startActivity(web) }
    }
}

/**
 * Watches single-finger drags without consuming them, so the pager can still
 * swipe horizontally and the photo can still be zoomed/panned. When the finger
 * travels far enough upwards, the metadata sheet is requested.
 */
private fun Modifier.observeSwipeUp(onSwipeUp: () -> Unit): Modifier = pointerInput(onSwipeUp) {
    awaitPointerEventScope {
        var startY = 0f
        var tracking = false
        var fired = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            val changes = event.changes
            if (changes.size != 1) {
                tracking = false
                continue
            }
            val change = changes.first()
            if (!change.pressed) {
                tracking = false
                continue
            }
            if (!tracking) {
                tracking = true
                startY = change.position.y
                fired = false
            } else if (!fired && change.position.y - startY < -90f) {
                fired = true
                onSwipeUp()
            }
        }
    }
}
