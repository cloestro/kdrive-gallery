package com.cloestro.kdrivegallery.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.cloestro.kdrivegallery.data.auth.AuthState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectScreen(
    authState: AuthState,
    isConnecting: Boolean,
    error: String?,
    info: String?,
    onConnect: (token: String) -> Unit,
    onRediscover: () -> Unit,
    onChangeFolder: () -> Unit,
    onFullSync: () -> Unit,
    onExportExif: suspend () -> Result<String>,
    onImportExifJson: (String) -> Unit,
    onShowInfo: (String) -> Unit,
    onShowError: (String) -> Unit,
    onWifiOnlyMetadataScanChange: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    onDone: () -> Unit,
) {
    var token by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            onExportExif().fold(
                onSuccess = { json ->
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                            ?: error("Could not open destination file")
                    }.fold(
                        onSuccess = { onShowInfo("EXIF backup exported.") },
                        onFailure = { onShowError(it.message ?: "Export failed") },
                    )
                },
                onFailure = { onShowError(it.message ?: "Export failed") },
            )
        }
    }
    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: error("Could not read file")
            }.fold(
                onSuccess = { json -> onImportExifJson(json) },
                onFailure = { onShowError(it.message ?: "Import failed") },
            )
        }
    }

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard(title = "kDrive connection") {
                Text(
                    text = if (authState.isSignedIn) "Connected. You can update the token or change the selected drive/folder."
                    else "Connect with an Infomaniak personal API token (scope: drive).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Personal API token") },
                    placeholder = { Text("Paste token here") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
                Button(
                    onClick = { onConnect(token.trim()) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = token.isNotBlank() && !isConnecting,
                ) {
                    Text(if (isConnecting) "Connecting…" else "Connect / update token")
                }
                if (isConnecting) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (error != null) {
                    Text(text = error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (info != null) {
                    Text(text = info, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                }
            }

            if (authState.isSignedIn) {
                SectionCard(title = "Library location") {
                    Text(
                        text = "Drive: ${authState.driveName ?: "Drive ${authState.driveId}"} (${authState.driveId})",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "Folder: ${authState.folderName ?: defaultFolderName(authState.folderId)} (${authState.folderId})",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = onChangeFolder, modifier = Modifier.fillMaxWidth(), enabled = authState.driveId != 0) {
                        Text("Choose drive & folders")
                    }
                    OutlinedButton(onClick = onRediscover, modifier = Modifier.fillMaxWidth(), enabled = !isConnecting) {
                        Text("Rediscover Photos folder")
                    }
                }

                SectionCard(title = "Sync & data") {
                    OutlinedButton(
                        onClick = onFullSync,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = authState.isSignedIn && authState.driveId != 0,
                    ) {
                        Text("Full sync (background)")
                    }
                    Text(
                        text = "Full sync scans all selected folders and cleans up removed photos. Quick refresh from the photo grid is faster for new photos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Wi-Fi only for EXIF scan", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "EXIF scan downloads photo bytes (date/GPS) and can use a lot of mobile data.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = authState.wifiOnlyMetadataScan,
                            onCheckedChange = onWifiOnlyMetadataScanChange,
                        )
                    }
                }

                SectionCard(title = "EXIF backup") {
                    Text(
                        text = "Export scanned EXIF dates/locations as a file, then save it to kDrive (or anywhere). Import it after reinstall or on another phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = { exportLauncher.launch("KDriveGallery-exif-backup.json") },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isConnecting,
                    ) {
                        Text("Export EXIF backup file")
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isConnecting,
                    ) {
                        Text("Import EXIF backup file")
                    }
                    Text(
                        text = "Tip: when exporting, choose the kDrive app/location to save the file. Restore applies to photos already synced locally.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                SectionCard(title = "Account") {
                    OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                        Text("Sign out")
                    }
                }
            }

            SectionCard(title = "Help") {
                Text("Where to get a token", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Infomaniak Manager → Profile → Developer → API tokens → Create token (scope: drive).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Why not OAuth login?", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "kDrive API scope is not available to normal third-party OAuth apps. The token is stored encrypted on this device and only sent to api.infomaniak.com.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

private fun defaultFolderName(folderId: Long): String =
    if (folderId == 1L) "Root" else "Folder $folderId"
