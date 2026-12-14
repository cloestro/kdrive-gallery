package com.cloestro.kdrivegallery.ui.albums

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.cloestro.kdrivegallery.data.db.AlbumEntity
import com.cloestro.kdrivegallery.data.model.MediaItem
import com.cloestro.kdrivegallery.ui.security.authenticateForConfidential
import com.cloestro.kdrivegallery.ui.security.canAuthenticate
import com.cloestro.kdrivegallery.ui.security.findFragmentActivity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumsScreen(factory: androidx.lifecycle.ViewModelProvider.Factory, onAlbumClick: (String) -> Unit) {
    val vm: AlbumsViewModel = viewModel(factory = factory)
    val all by vm.all.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val videos by vm.videos.collectAsStateWithLifecycle()
    val customAlbums by vm.customAlbums.collectAsStateWithLifecycle()
    var showCreate by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    val builtIns = listOf(
        AlbumUi("builtin:recents", "Recents", all.size, all.firstOrNull()),
        AlbumUi("builtin:favorites", "Favorites", favorites.size, favorites.firstOrNull()),
        AlbumUi("builtin:videos", "Videos", videos.size, videos.firstOrNull()),
    )

    fun openAlbum(albumId: String, confidential: Boolean) {
        if (!confidential) {
            onAlbumClick(albumId)
            return
        }
        val activity = context.findFragmentActivity()
        if (activity == null) {
            Toast.makeText(context, "Cannot authenticate on this device.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!canAuthenticate(context)) {
            Toast.makeText(context, "Set up a screen lock or biometric to open confidential albums.", Toast.LENGTH_LONG).show()
            return
        }
        authenticateForConfidential(
            activity = activity,
            onSuccess = { onAlbumClick(albumId) },
            onFailure = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
        )
    }

    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(title = { Text("Albums", fontWeight = FontWeight.Bold) }, scrollBehavior = scrollBehavior)
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreate = true }) {
                Icon(Icons.Filled.Add, contentDescription = "New album")
            }
        },
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(builtIns, key = { it.id }) { album ->
                AlbumCard(title = album.title, count = album.count, cover = album.cover, locked = false, onClick = { openAlbum(album.id, false) })
            }

            if (customAlbums.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = "My albums",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(customAlbums, key = { "custom:${it.id}" }) { album ->
                    CustomAlbumCard(album = album, vm = vm, onClick = { openAlbum("custom:${album.id}", album.isConfidential) })
                }
            }
        }
    }

    if (showCreate) {
        CreateAlbumDialog(
            onDismiss = { showCreate = false },
            onCreate = { name, confidential ->
                vm.createAlbum(name, confidential)
                showCreate = false
            },
        )
    }
}

@Composable
private fun CustomAlbumCard(album: AlbumEntity, vm: AlbumsViewModel, onClick: () -> Unit) {
    val cover by vm.coverFor(album.id).collectAsStateWithLifecycle(initialValue = null)
    val count by vm.countFor(album.id).collectAsStateWithLifecycle(initialValue = 0)
    AlbumCard(title = album.name, count = count, cover = cover, locked = album.isConfidential, onClick = onClick)
}

@Composable
private fun AlbumCard(title: String, count: Int, cover: MediaItem?, locked: Boolean, onClick: () -> Unit) {
    Column(modifier = Modifier.clickable(onClick = onClick)) {
        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Box(Modifier.fillMaxSize()) {
                AsyncImage(
                    model = cover?.thumbnailUrl ?: cover?.previewUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (locked) {
                    Surface(
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                        color = Color.Black.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = "Confidential",
                            tint = Color.White,
                            modifier = Modifier.padding(6.dp).size(16.dp),
                        )
                    }
                }
            }
        }
        Text(text = title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp), maxLines = 1)
        Text(
            text = if (locked) "$count · Confidential" else "$count",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CreateAlbumDialog(onDismiss: () -> Unit, onCreate: (String, Boolean) -> Unit) {
    var name by remember { mutableStateOf("") }
    var confidential by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New album") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Album name") },
                    singleLine = true,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Confidential album", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Requires biometric/device unlock. Photos added here are hidden from the main gallery and map.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = confidential, onCheckedChange = { confidential = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name, confidential) }) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private data class AlbumUi(val id: String, val title: String, val count: Int, val cover: MediaItem?)
