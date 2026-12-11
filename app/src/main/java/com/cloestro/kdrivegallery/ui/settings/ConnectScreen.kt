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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.cloestro.kdrivegallery.data.auth.AuthState

private fun defaultFolderName(folderId: Long): String =
    if (folderId == 1L) "Root" else "Folder $folderId"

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
    onWifiOnlyMetadataScanChange: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    onDone: () -> Unit,
) {
    var token by rememberSaveable { mutableStateOf("") }

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = { Text("kDrive settings") },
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Paste an Infomaniak API token. The app will find your drive and the top-level " +
                    "\"Photos\" folder automatically, so you don't need to enter any drive or folder ID.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("API token") },
                placeholder = { Text("Paste your Infomaniak token") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
            )

            Button(
                onClick = { onConnect(token.trim()) },
                modifier = Modifier.fillMaxWidth(),
                enabled = token.isNotBlank() && !isConnecting,
            ) {
                Text(if (isConnecting) "Connecting…" else "Connect and find my Photos folder")
            }

            if (isConnecting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (error != null) {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            if (info != null) {
                Text(
                    text = info,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            if (authState.isSignedIn) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("Current selection", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Drive: ${authState.driveName ?: "Drive ${authState.driveId}"} (${authState.driveId})",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "Folder: ${authState.folderName ?: defaultFolderName(authState.folderId)} (${authState.folderId})",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                OutlinedButton(
                    onClick = onRediscover,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isConnecting,
                ) {
                    Text("Rediscover drive & Photos folder")
                }

                Button(
                    onClick = onChangeFolder,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = authState.driveId != 0,
                ) {
                    Text("Choose another folder")
                }

                OutlinedButton(
                    onClick = onFullSync,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = authState.isSignedIn && authState.driveId != 0,
                ) {
                    Text("Full sync (background)")
                }
                Text(
                    text = "Full sync scans all folders and also cleans up deleted/moved photos. It runs as a background job with a notification and can continue when the screen is off. If you force-close the app, Android may delay it.",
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
                            "EXIF scan downloads photo bytes to read date/GPS and can use a lot of mobile data. Syncs only fetch file lists/metadata.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = authState.wifiOnlyMetadataScan,
                        onCheckedChange = onWifiOnlyMetadataScanChange,
                    )
                }

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Sign out")
                }
            }

            Spacer(Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Where to get a token", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Infomaniak Manager → Users & profiles → My profile → Developer → " +
                            "API tokens → Create a token. Choose the \"drive\" scope.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text("About OAuth2", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Infomaniak currently grants the kDrive API scope (\"drive\") to personal " +
                            "API tokens and manually authorised OAuth clients only. A standard third-party " +
                            "OAuth2 app receives login scopes only, so a normal \"Sign in with Infomaniak\" " +
                            "button cannot read your photos. The token is stored encrypted on this device " +
                            "and is only sent to api.infomaniak.com.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
