package com.cloestro.kdrivegallery.ui.albums

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.cloestro.kdrivegallery.data.model.MediaItem

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AlbumDetailScreen(
    albumId: String,
    factory: androidx.lifecycle.ViewModelProvider.Factory,
    onBack: () -> Unit,
    onItemClick: (albumId: String, itemId: String) -> Unit,
    onOpenMap: (albumId: String) -> Unit = {},
) {
    val vm: AlbumDetailViewModel = viewModel(factory = factory)
    LaunchedEffect(albumId) { vm.setAlbumId(albumId) }

    val state by vm.state.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val allPhotos by vm.allPhotos.collectAsStateWithLifecycle()

    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showAddPicker by rememberSaveable { mutableStateOf(false) }
    var showRename by rememberSaveable { mutableStateOf(false) }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    fun toggleSelection(id: String) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
        if (selectedIds.isEmpty()) selectionMode = false
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.title, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(
                            buildString {
                                append("${items.size} item${if (items.size == 1) "" else "s"}")
                                if (state.isConfidential) append(" · Confidential")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (selectionMode) { selectionMode = false; selectedIds = emptySet() } else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (!selectionMode) {
                        TextButton(onClick = { onOpenMap(albumId) }) { Text("Map") }
                    }
                    if (state.isCustom) {
                        if (selectionMode && selectedIds.isNotEmpty()) {
                            IconButton(onClick = {
                                vm.removeMedia(selectedIds.toList())
                                selectedIds = emptySet()
                                selectionMode = false
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove from album")
                            }
                        } else {
                            IconButton(onClick = { showAddPicker = true }) {
                                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "Add photos")
                            }
                            Box {
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = "More")
                                }
                                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                    DropdownMenuItem(text = { Text("Rename album") }, onClick = { menuExpanded = false; showRename = true })
                                    DropdownMenuItem(
                                        text = { Text(if (state.isConfidential) "Make non-confidential" else "Make confidential") },
                                        onClick = { menuExpanded = false; vm.setConfidential(!state.isConfidential) },
                                    )
                                    DropdownMenuItem(text = { Text("Delete album") }, onClick = { menuExpanded = false; showDeleteConfirm = true })
                                }
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { innerPadding ->
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text(
                    text = if (state.isCustom) "This album is empty.\nTap + to add photos." else "No items in this album.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(start = 1.dp, end = 1.dp, bottom = 100.dp),
                horizontalArrangement = Arrangement.spacedBy(1.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    val selected = item.id in selectedIds
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .combinedClickable(
                                onClick = {
                                    if (selectionMode) toggleSelection(item.id)
                                    else onItemClick(albumId, item.id)
                                },
                                onLongClick = {
                                    if (state.isCustom) {
                                        selectionMode = true
                                        toggleSelection(item.id)
                                    }
                                },
                            ),
                    ) {
                        AsyncImage(
                            model = item.thumbnailUrl ?: item.previewUrl,
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (item.isVideo) {
                            Text(
                                text = "VIDEO",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                                    .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                        if (selectionMode) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(if (selected) Color.White.copy(alpha = 0.25f) else Color.Transparent),
                            )
                            if (selected) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(22.dp)
                                        .background(Color.White, CircleShape),
                                )
                            } else {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(22.dp)
                                        .border(2.dp, Color.White.copy(alpha = 0.9f), CircleShape),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddPicker && state.isCustom) {
        AddPhotosSheet(
            allPhotos = allPhotos,
            alreadyInAlbum = items.map { it.id }.toSet(),
            onDismiss = { showAddPicker = false },
            onAdd = { ids ->
                vm.addMedia(ids)
                showAddPicker = false
            },
        )
    }

    if (showRename && state.isCustom) {
        var name by remember { mutableStateOf(state.title) }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Rename album") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Name") }) },
            confirmButton = { TextButton(onClick = { vm.rename(name); showRename = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { showRename = false }) { Text("Cancel") } },
        )
    }

    if (showDeleteConfirm && state.isCustom) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete album?") },
            text = { Text("The photos will not be deleted from your library.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    vm.delete(onDeleted = onBack)
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun AddPhotosSheet(
    allPhotos: List<MediaItem>,
    alreadyInAlbum: Set<String>,
    onDismiss: () -> Unit,
    onAdd: (List<String>) -> Unit,
) {
    val candidates = remember(allPhotos, alreadyInAlbum) { allPhotos.filter { it.id !in alreadyInAlbum } }
    var selected by remember { mutableStateOf(setOf<String>()) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Add photos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { onAdd(selected.toList()) }, enabled = selected.isNotEmpty()) {
                    Text("Add (${selected.size})")
                }
            }
            if (candidates.isEmpty()) {
                Text(
                    "All photos are already in this album.",
                    modifier = Modifier.padding(vertical = 24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(candidates, key = { it.id }) { item ->
                        val isSelected = item.id in selected
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .combinedClickable(
                                    onClick = { selected = if (isSelected) selected - item.id else selected + item.id },
                                    onLongClick = { selected = if (isSelected) selected - item.id else selected + item.id },
                                )
                        ) {
                            AsyncImage(
                                model = item.thumbnailUrl ?: item.previewUrl,
                                contentDescription = item.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (isSelected) {
                                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)))
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(18.dp).background(Color.White, CircleShape),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
