package com.cloestro.kdrivegallery.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderPickerScreen(
    factory: ViewModelProvider.Factory,
    onBack: () -> Unit,
    onFolderSelected: () -> Unit,
) {
    val vm: FolderPickerViewModel = viewModel(factory = factory)
    val state by vm.uiState.collectAsStateWithLifecycle()
    val auth by vm.authState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Choose drive & folders") },
                navigationIcon = {
                    IconButton(onClick = { if (state.canGoUp) vm.goUp() else onBack() }) {
                        Icon(
                            if (state.canGoUp) Icons.Filled.ArrowUpward else Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (state.canGoUp) "Go up one folder" else "Back",
                        )
                    }
                },
                actions = {
                    if (state.canGoUp) {
                        androidx.compose.material3.TextButton(onClick = onBack) { Text("Close") }
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.drives.isNotEmpty()) {
                var expanded by remember { mutableStateOf(false) }
                val selectedDriveName = auth.driveName ?: state.drives.firstOrNull { it.id == auth.driveId }?.name ?: "Select drive"
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                    OutlinedTextField(
                        value = selectedDriveName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Drive") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        state.drives.forEach { drive ->
                            DropdownMenuItem(
                                text = { Text("${drive.name} (${drive.id})") },
                                onClick = {
                                    expanded = false
                                    vm.selectDrive(drive)
                                },
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "Drive: ${auth.driveName ?: "—"} (${auth.driveId})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Current folder", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(state.currentFolder.name, style = MaterialTheme.typography.titleMedium)
                }
            }

            if (state.canGoUp) {
                OutlinedButton(
                    onClick = vm::goUp,
                    enabled = !state.isLoading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = null)
                    Text("  Go up one folder", modifier = Modifier.padding(start = 4.dp))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        vm.selectCurrent()
                        onFolderSelected()
                    },
                    modifier = Modifier.weight(1f),
                    enabled = auth.driveId != 0 && !state.isLoading,
                ) {
                    Text("Use this folder")
                }
                Button(
                    onClick = {
                        vm.saveSelection()
                        onFolderSelected()
                    },
                    modifier = Modifier.weight(1f),
                    enabled = auth.driveId != 0 && !state.isLoading,
                ) {
                    val n = state.selected.size
                    Text(if (n > 0) "Use selected ($n)" else "Use selected")
                }
            }

            if (state.selected.isNotEmpty()) {
                Text(
                    text = "Selected: " + state.selected.joinToString { it.name },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (state.isLoading || state.drivesLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            state.error?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Text("Subfolders", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(state.folders, key = { it.id }) { folder ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !state.isLoading) { vm.open(folder) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = state.selected.any { it.id == folder.id },
                            onCheckedChange = { vm.toggleSelection(folder) },
                        )
                        Icon(Icons.Filled.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = folder.name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f).padding(start = 10.dp),
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Open",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider()
                }

                if (!state.isLoading && state.error == null && state.folders.isEmpty()) {
                    item {
                        Text(
                            text = "No sub-folders here. This folder may still contain photos — use “Use this folder” if it’s the right one.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
            }
        }
    }
}
