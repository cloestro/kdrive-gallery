package com.cloestro.kdrivegallery.ui.viewer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloestro.kdrivegallery.KDriveGalleryApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan

private const val MAP_ZOOM = 15
private const val TILE_DP = 256

/**
 * A small, dependency-free OpenStreetMap view: it loads a 5×5 grid of raster
 * tiles around the coordinate and draws them on a Canvas with a pin at the
 * centre. Tiles are cached in memory and by OkHttp's disk cache.
 */
@Composable
fun OsmMap(
    latitude: Double,
    longitude: Double,
    modifier: Modifier = Modifier,
) {
    val app = LocalContext.current.applicationContext as KDriveGalleryApp
    val density = LocalDensity.current
    val center = remember(latitude, longitude) { centerTile(latitude, longitude, MAP_ZOOM) }
    var tiles by remember(latitude, longitude) { mutableStateOf<Map<Pair<Int, Int>, ImageBitmap>>(emptyMap()) }
    var failed by remember(latitude, longitude) { mutableStateOf(false) }

    LaunchedEffect(latitude, longitude) {
        val loaded = mutableMapOf<Pair<Int, Int>, ImageBitmap>()
        val count = 1 shl MAP_ZOOM
        for (dx in -2..2) {
            for (dy in -2..2) {
                val x = ((center.x + dx) % count + count) % count
                val y = center.y + dy
                if (y !in 0 until count) continue
                OsmTiles.load(app.container.okHttpClient, MAP_ZOOM, x, y)
                    ?.let { loaded[x to y] = it.asImageBitmap() }
            }
        }
        tiles = loaded
        failed = loaded.isEmpty()
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF20302A)),
    ) {
        val tilePx = with(density) { TILE_DP.dp.toPx() }
        Canvas(Modifier.fillMaxSize()) {
            val centerX = ((center.x + center.fx) * tilePx).toFloat()
            val centerY = ((center.y + center.fy) * tilePx).toFloat()
            val tileSize = IntSize(tilePx.roundToInt(), tilePx.roundToInt())
            tiles.forEach { (key, image) ->
                val left = key.first * tilePx - centerX + size.width / 2f
                val top = key.second * tilePx - centerY + size.height / 2f
                withTransform({ translate(left = left, top = top) }) {
                    drawImage(image = image, dstSize = tileSize)
                }
            }
        }

        Icon(
            imageVector = Icons.Filled.LocationOn,
            contentDescription = "Photo location",
            tint = Color(0xFFE4573D),
            modifier = Modifier.align(Alignment.Center).size(36.dp),
        )

        if (failed) {
            Text(
                text = "Map unavailable",
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.Center).padding(top = 52.dp),
            )
        }

        Text(
            text = "© OpenStreetMap contributors",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 9.sp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .background(Color.Black.copy(alpha = 0.35f))
                .padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

private data class TileCenter(val x: Int, val y: Int, val fx: Double, val fy: Double)

private fun centerTile(latitude: Double, longitude: Double, zoom: Int): TileCenter {
    val count = 1 shl zoom
    val lat = latitude.coerceIn(-85.05112878, 85.05112878)
    val x = (longitude + 180.0) / 360.0 * count
    val latRad = Math.toRadians(lat)
    val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * count
    return TileCenter(
        x = floor(x).toInt(),
        y = floor(y).toInt(),
        fx = x - floor(x),
        fy = y - floor(y),
    )
}

private object OsmTiles {
    private val cache = object : LruCache<String, Bitmap>(64) {}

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
}
