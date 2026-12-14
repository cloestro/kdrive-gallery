package com.cloestro.kdrivegallery.ui.map

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cloestro.kdrivegallery.KDriveGalleryApp
import com.cloestro.kdrivegallery.data.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.tan

private data class GeoPoint(val lat: Double, val lon: Double)
private data class Cluster(
    val lat: Double,
    val lon: Double,
    val items: List<MediaItem>,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    factory: androidx.lifecycle.ViewModelProvider.Factory,
    onItemClick: (String) -> Unit,
    albumId: String? = null,
) {
    val vm: MapViewModel = viewModel(factory = factory)
    androidx.compose.runtime.LaunchedEffect(albumId) { vm.setAlbumScope(albumId) }
    val context = LocalContext.current
    val notificationPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { vm.indexLocations() }
    val notificationPermissionLauncherRescan = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { vm.rescanLocations() }

    fun startScan(rescan: Boolean = false) {
        val needsPermission = android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            if (rescan) notificationPermissionLauncherRescan.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            else notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            if (rescan) vm.rescanLocations() else vm.indexLocations()
        }
    }
    val items by vm.locatedItems.collectAsStateWithLifecycle()
    val locatedCount by vm.locatedCount.collectAsStateWithLifecycle()
    val pendingCount by vm.pendingCount.collectAsStateWithLifecycle()
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val authState by vm.authState.collectAsStateWithLifecycle()
    val isBackgroundIndexing by vm.isBackgroundIndexing.collectAsStateWithLifecycle()

    var zoom by remember { mutableIntStateOf(2) }
    var centerLat by remember { mutableDoubleStateOf(20.0) }
    var centerLon by remember { mutableDoubleStateOf(0.0) }
    var hasCentered by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(items, hasCentered) {
        if (!hasCentered && items.isNotEmpty()) {
            centerLat = items.map { it.latitude!! }.average()
            centerLon = items.map { it.longitude!! }.average()
            zoom = if (items.size == 1) 10 else 3
            hasCentered = true
        }
    }

    val clusters = remember(items, zoom, centerLat, centerLon) {
        clusterItems(items, zoom)
    }

    val compact = com.cloestro.kdrivegallery.ui.isCompactScreen()
    Scaffold(
        containerColor = Color.Transparent,
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())) {
            Box(modifier = Modifier.fillMaxSize().background(Color(0xFFDCEFEA))) {
                MapCanvas(
                    centerLat = centerLat,
                    centerLon = centerLon,
                    zoom = zoom,
                    clusters = clusters,
                    onSize = { size = it },
                    onPan = { dx, dy, tilePxArg ->
                        val (lat, lon) = panCenter(centerLat, centerLon, zoom, dx, dy, tilePxArg)
                        centerLat = lat
                        centerLon = lon
                    },
                    onZoom = { delta, focusX, focusY ->
                        val newZoom = (zoom + delta).coerceIn(2, 18)
                        if (newZoom != zoom) {
                            // zoom around center for simplicity
                            zoom = newZoom
                        }
                    },
                    onTap = { x, y, tilePxArg ->
                        val tapped = findTappedCluster(x, y, clusters, centerLat, centerLon, zoom, size, tilePxArg)
                        if (tapped != null) {
                            if (tapped.items.size == 1 || zoom >= 14) {
                                onItemClick(tapped.items.first().id)
                            } else {
                                centerLat = tapped.lat
                                centerLon = tapped.lon
                                zoom = (zoom + 2).coerceAtMost(16)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                Column(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledIconButton(onClick = { zoom = (zoom + 1).coerceAtMost(18) }, shape = CircleShape) {
                        Icon(Icons.Default.Add, contentDescription = "Zoom in")
                    }
                    FilledIconButton(onClick = { zoom = (zoom - 1).coerceAtLeast(2) }, shape = CircleShape) {
                        Icon(Icons.Default.Remove, contentDescription = "Zoom out")
                    }
                    FilledIconButton(
                        onClick = {
                            if (items.isNotEmpty()) {
                                centerLat = items.map { it.latitude!! }.average()
                                centerLon = items.map { it.longitude!! }.average()
                                zoom = 3
                            }
                        },
                        shape = CircleShape,
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = "Center")
                    }
                }

                if (items.isEmpty() && !uiState.isIndexing && !isBackgroundIndexing) {
                    Surface(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    ) {
                        Text(
                            text = if (pendingCount > 0) "Scan your photos to read EXIF date and GPS location." else "No photos with GPS location were found.",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            // Compact status overlay (stacked to avoid overlap on small screens)
            Column(
                modifier = Modifier.align(Alignment.TopStart).padding(horizontal = if (compact) 10.dp else 20.dp, vertical = if (compact) 8.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    tonalElevation = 2.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "$locatedCount photo${if (locatedCount == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (uiState.isIndexing || isBackgroundIndexing) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        }
                        if (pendingCount > 0 || locatedCount == 0) {
                            TextButton(
                                onClick = { startScan(false) },
                                enabled = !(uiState.isIndexing || isBackgroundIndexing),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            ) {
                                Text(
                                    when {
                                        isBackgroundIndexing -> "Scanning…"
                                        locatedCount == 0 -> "Scan EXIF"
                                        else -> "Scan more"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        } else {
                            TextButton(
                                onClick = { startScan(true) },
                                enabled = !(uiState.isIndexing || isBackgroundIndexing),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            ) {
                                Text("Rescan", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                uiState.message?.let {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    ) {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            Text(
                text = "© OpenStreetMap contributors",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = if (compact) 14.dp else 20.dp, bottom = if (compact) 84.dp else 92.dp),
            )
            }
        }
    }

@Composable
private fun MapCanvas(
    centerLat: Double,
    centerLon: Double,
    zoom: Int,
    clusters: List<Cluster>,
    onSize: (IntSize) -> Unit,
    onPan: (Float, Float, Float) -> Unit,
    onZoom: (Int, Float, Float) -> Unit,
    onTap: (Float, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val app = LocalContext.current.applicationContext as KDriveGalleryApp
    val density = LocalDensity.current
    val tilePx = with(density) { 256.dp.toPx() }
    var tiles by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    var thumbs by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(centerLat, centerLon, zoom, canvasSize) {
        if (canvasSize.width == 0) return@LaunchedEffect
        val needed = visibleTileKeys(centerLat, centerLon, zoom, canvasSize, tilePx)
        val loaded = tiles.toMutableMap()
        for (key in needed) {
            if (loaded.containsKey(key.key)) continue
            val bmp = MapTiles.load(app.container.okHttpClient, key.z, key.x, key.y)
            if (bmp != null) loaded[key.key] = bmp
        }
        // keep cache bounded
        if (loaded.size > 120) {
            val keep = needed.map { it.key }.toSet()
            val it = loaded.keys.iterator()
            while (it.hasNext() && loaded.size > 120) {
                val k = it.next()
                if (k !in keep) it.remove()
            }
        }
        tiles = loaded
    }

    // Load thumbnails for visible clusters (representative item).
    LaunchedEffect(clusters, centerLat, centerLon, zoom, canvasSize) {
        if (canvasSize.width == 0) return@LaunchedEffect
        val centerPx = project(centerLat, centerLon, zoom, tilePx)
        val topLeft = Offset(centerPx.x - canvasSize.width / 2f, centerPx.y - canvasSize.height / 2f)
        val visible = clusters.mapNotNull { c ->
            val p = project(c.lat, c.lon, zoom, tilePx)
            val x = p.x - topLeft.x
            val y = p.y - topLeft.y
            if (x < -120f || y < -120f || x > canvasSize.width + 120f || y > canvasSize.height + 120f) null
            else c
        }
        val wanted = visible.take(80).mapNotNull { c ->
            val item = c.items.firstOrNull() ?: return@mapNotNull null
            val url = item.thumbnailUrl ?: item.previewUrl ?: return@mapNotNull null
            item.id to url
        }
        val loaded = thumbs.toMutableMap()
        for ((id, url) in wanted) {
            if (loaded.containsKey(id)) continue
            val bmp = MapTiles.loadThumb(app.container.okHttpClient, url)
            if (bmp != null) loaded[id] = bmp
        }
        if (loaded.size > 200) {
            val keep = wanted.map { it.first }.toSet()
            val it = loaded.keys.iterator()
            while (it.hasNext() && loaded.size > 200) {
                val k = it.next()
                if (k !in keep) it.remove()
            }
        }
        thumbs = loaded
    }

    val currentOnPan by rememberUpdatedState(onPan)
    val currentOnZoom by rememberUpdatedState(onZoom)
    val currentOnTap by rememberUpdatedState(onTap)
    val lastTap = remember { longArrayOf(0L) }
    val lastTapPos = remember { arrayOf(Offset.Zero) }

    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = it; onSize(it) }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var totalPan = Offset.Zero
                        var wasMulti = false
                        var lastZoom = 1f
                        var lastPos = down.position
                        do {
                            val event = awaitPointerEvent()
                            val pointers = event.changes.count { it.pressed }
                            if (pointers >= 2) {
                                wasMulti = true
                                val z = event.calculateZoom()
                                val pan = event.calculatePan()
                                if (z != 1f) {
                                    lastZoom *= z
                                    if (lastZoom > 1.25f) { currentOnZoom(1, lastPos.x, lastPos.y); lastZoom = 1f }
                                    else if (lastZoom < 0.8f) { currentOnZoom(-1, lastPos.x, lastPos.y); lastZoom = 1f }
                                }
                                if (pan != Offset.Zero) { currentOnPan(-pan.x, -pan.y, tilePx); totalPan += pan }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (pointers == 1) {
                                val pos = event.changes.first().position
                                val pan = pos - lastPos
                                lastPos = pos
                                if (pan != Offset.Zero) {
                                    currentOnPan(-pan.x, -pan.y, tilePx)
                                    totalPan += pan
                                    event.changes.first().consume()
                                }
                            }
                        } while (event.changes.any { it.pressed })
                        if (!wasMulti && totalPan.getDistance() < 20f) {
                            val now = System.currentTimeMillis()
                            val dt = now - lastTap[0]
                            val dp = (lastTapPos[0] - lastPos).getDistance()
                            if (dt < 350 && dp < 80f) {
                                currentOnZoom(1, lastPos.x, lastPos.y)
                                lastTap[0] = 0L
                            } else {
                                lastTap[0] = now
                                lastTapPos[0] = lastPos
                                currentOnTap(lastPos.x, lastPos.y, tilePx)
                            }
                        }
                    }
                }
        ) {
            val w = size.width.toFloat()
            val h = size.height.toFloat()
            if (w == 0f || h == 0f) return@Canvas
            val centerPx = project(centerLat, centerLon, zoom, tilePx)
            val topLeft = Offset(centerPx.x - w / 2f, centerPx.y - h / 2f)

            val needed = visibleTileKeys(centerLat, centerLon, zoom, canvasSize, tilePx)
            val tileSize = IntSize(tilePx.roundToInt(), tilePx.roundToInt())
            needed.forEach { tile ->
                val bmp = tiles[tile.key] ?: return@forEach
                val left = tile.x * tilePx - topLeft.x
                val top = tile.y * tilePx - topLeft.y
                withTransform({ translate(left = left, top = top) }) {
                    drawImage(bmp.asImageBitmap(), dstSize = tileSize)
                }
            }

            // markers
            clusters.forEach { cluster ->
                val p = project(cluster.lat, cluster.lon, zoom, tilePx)
                val x = p.x - topLeft.x
                val y = p.y - topLeft.y
                if (x < -120f || y < -120f || x > w + 120f || y > h + 120f) return@forEach
                val count = cluster.items.size
                val markerSize = if (count == 1) 44.dp.toPx() else 52.dp.toPx()
                val half = markerSize / 2f
                val bmp = cluster.items.firstOrNull()?.id?.let { thumbs[it] }
                if (bmp != null) {
                    // white frame
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(x - half - 2.dp.toPx(), y - half - 2.dp.toPx()),
                        size = Size(markerSize + 4.dp.toPx(), markerSize + 4.dp.toPx()),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                    )
                    val imgSize = IntSize(markerSize.roundToInt(), markerSize.roundToInt())
                    val srcSize = minOf(bmp.width, bmp.height)
                    val srcOffset = androidx.compose.ui.unit.IntOffset((bmp.width - srcSize) / 2, (bmp.height - srcSize) / 2)
                    val dstOffset = androidx.compose.ui.unit.IntOffset((x - half).roundToInt(), (y - half).roundToInt())
                    drawImage(
                        image = bmp.asImageBitmap(),
                        srcOffset = srcOffset,
                        srcSize = IntSize(srcSize, srcSize),
                        dstOffset = dstOffset,
                        dstSize = imgSize,
                    )
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(x - half, y - half),
                        size = Size(markerSize, markerSize),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                } else {
                    val radius = if (count == 1) 18.dp.toPx() else 22.dp.toPx()
                    drawCircle(color = if (count == 1) Color(0xFF0A84FF) else Color(0xFF0F766E), radius = radius, center = Offset(x, y))
                    drawCircle(color = Color.White, radius = radius, center = Offset(x, y), style = Stroke(width = 3.dp.toPx()))
                    if (count == 1) {
                        drawCircle(color = Color.White, radius = 5.dp.toPx(), center = Offset(x, y))
                    }
                }
                if (count > 1) {
                    val badgeRadius = 11.dp.toPx()
                    val bx = x + half - 2.dp.toPx()
                    val by = y - half + 2.dp.toPx()
                    drawCircle(color = Color(0xFF0F766E), radius = badgeRadius, center = Offset(bx, by))
                    drawCircle(color = Color.White, radius = badgeRadius, center = Offset(bx, by), style = Stroke(width = 1.5.dp.toPx()))
                    drawContext.canvas.nativeCanvas.drawText(
                        count.toString(),
                        bx,
                        by + 4.dp.toPx(),
                        android.graphics.Paint().apply {
                            color = android.graphics.Color.WHITE
                            textSize = 10.dp.toPx()
                            textAlign = android.graphics.Paint.Align.CENTER
                            isFakeBoldText = true
                            isAntiAlias = true
                        },
                    )
                }
            }

            // attribution
            drawContext.canvas.nativeCanvas.drawText(
                "© OpenStreetMap",
                10.dp.toPx(),
                h - 10.dp.toPx(),
                android.graphics.Paint().apply {
                    color = android.graphics.Color.DKGRAY
                    textSize = 10.dp.toPx()
                    isAntiAlias = true
                },
            )
        }
    }
}

private data class TileKey(val z: Int, val x: Int, val y: Int) { val key = "$z/$x/$y" }

private fun visibleTileKeys(centerLat: Double, centerLon: Double, zoom: Int, size: IntSize, tilePx: Float): List<TileKey> {
    if (size.width == 0 || size.height == 0) return emptyList()
    val centerPx = project(centerLat, centerLon, zoom, tilePx)
    val left = centerPx.x - size.width / 2f
    val top = centerPx.y - size.height / 2f
    val right = centerPx.x + size.width / 2f
    val bottom = centerPx.y + size.height / 2f
    val n = 1 shl zoom
    val x0 = floor(left / tilePx).toInt() - 1
    val x1 = floor(right / tilePx).toInt() + 1
    val y0 = floor(top / tilePx).toInt() - 1
    val y1 = floor(bottom / tilePx).toInt() + 1
    val out = ArrayList<TileKey>()
    for (x in x0..x1) {
        for (y in y0..y1) {
            if (y < 0 || y >= n) continue
            val wx = ((x % n) + n) % n
            out += TileKey(zoom, wx, y)
        }
    }
    return out
}

private fun project(lat: Double, lon: Double, zoom: Int, tilePx: Float): Offset {
    val n = 1 shl zoom
    val latClamped = lat.coerceIn(-85.05112878, 85.05112878)
    val x = (lon + 180.0) / 360.0 * n * tilePx
    val latRad = Math.toRadians(latClamped)
    val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n * tilePx
    return Offset(x.toFloat(), y.toFloat())
}

private fun unproject(x: Float, y: Float, zoom: Int, tilePx: Float): GeoPoint {
    val n = 1 shl zoom
    val lon = x / (n * tilePx) * 360.0 - 180.0
    val latRad = Math.atan(sinh(PI * (1 - 2 * y / (n * tilePx))))
    val lat = Math.toDegrees(latRad)
    return GeoPoint(lat.coerceIn(-85.05112878, 85.05112878), ((lon + 540) % 360) - 180)
}

private fun sinh(v: Double): Double = (Math.exp(v) - Math.exp(-v)) / 2.0

private fun panCenter(centerLat: Double, centerLon: Double, zoom: Int, dx: Float, dy: Float, tilePx: Float): Pair<Double, Double> {
    val centerPx = project(centerLat, centerLon, zoom, tilePx)
    val newCenter = unproject(centerPx.x + dx, centerPx.y + dy, zoom, tilePx)
    return newCenter.lat to newCenter.lon
}

private fun clusterItems(items: List<MediaItem>, zoom: Int): List<Cluster> {
    if (items.isEmpty()) return emptyList()
    // Grid clustering: cell size depends on zoom.
    val cell = when {
        zoom <= 2 -> 20.0
        zoom <= 3 -> 10.0
        zoom <= 4 -> 5.0
        zoom <= 5 -> 2.5
        zoom <= 6 -> 1.2
        zoom <= 7 -> 0.6
        zoom <= 8 -> 0.3
        zoom <= 9 -> 0.15
        zoom <= 10 -> 0.08
        zoom <= 11 -> 0.04
        zoom <= 12 -> 0.02
        zoom <= 13 -> 0.01
        else -> 0.0 // no clustering
    }
    if (cell == 0.0) {
        return items.mapNotNull {
            val lat = it.latitude ?: return@mapNotNull null
            val lon = it.longitude ?: return@mapNotNull null
            Cluster(lat, lon, listOf(it))
        }
    }
    val buckets = linkedMapOf<Pair<Int, Int>, MutableList<MediaItem>>()
    for (item in items) {
        val lat = item.latitude ?: continue
        val lon = item.longitude ?: continue
        val key = floor(lat / cell).toInt() to floor(lon / cell).toInt()
        buckets.getOrPut(key) { mutableListOf() }.add(item)
    }
    return buckets.values.map { group ->
        Cluster(
            lat = group.mapNotNull { it.latitude }.average(),
            lon = group.mapNotNull { it.longitude }.average(),
            items = group,
        )
    }
}

private fun findTappedCluster(
    x: Float,
    y: Float,
    clusters: List<Cluster>,
    centerLat: Double,
    centerLon: Double,
    zoom: Int,
    size: IntSize,
    tilePx: Float,
): Cluster? {
    if (size.width == 0) return null
    val centerPx = project(centerLat, centerLon, zoom, tilePx)
    val topLeft = Offset(centerPx.x - size.width / 2f, centerPx.y - size.height / 2f)
    var best: Cluster? = null
    var bestDist = Float.MAX_VALUE
    for (c in clusters) {
        val p = project(c.lat, c.lon, zoom, tilePx)
        val dx = (p.x - topLeft.x) - x
        val dy = (p.y - topLeft.y) - y
        val d = dx * dx + dy * dy
        val radius = if (c.items.size == 1) tilePx * 0.12f else tilePx * 0.15f
        if (d < radius * radius && d < bestDist) {
            bestDist = d
            best = c
        }
    }
    return best
}

private object MapTiles {
    private val cache = object : LruCache<String, Bitmap>(96) {}
    private val thumbCache = object : LruCache<String, Bitmap>(256) {}

    suspend fun load(client: OkHttpClient, z: Int, x: Int, y: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = "$z/$x/$y"
        cache.get(key)?.let { return@withContext it }
        runCatching {
            val request = Request.Builder()
                .url("https://tile.openstreetmap.org/$key.png")
                .header("User-Agent", "KDriveGallery/0.3 (Android photo gallery)")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val bytes = response.body?.bytes() ?: return@use null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        }.getOrNull()?.also { cache.put(key, it) }
    }

    suspend fun loadThumb(client: OkHttpClient, url: String): Bitmap? = withContext(Dispatchers.IO) {
        thumbCache.get(url)?.let { return@withContext it }
        runCatching {
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val bytes = response.body?.bytes() ?: return@use null
                val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }
        }.getOrNull()?.also { thumbCache.put(url, it) }
    }
}


