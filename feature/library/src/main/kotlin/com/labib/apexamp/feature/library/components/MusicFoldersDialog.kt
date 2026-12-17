package com.labib.apexamp.feature.library.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labib.apexamp.library.db.MusicFolderEntity

@Composable
fun MusicFoldersDialog(
  folders: List<MusicFolderEntity>,
  onToggleFolder: (treeUri: String, enabled: Boolean) -> Unit,
  onRemoveFolder: (treeUri: String) -> Unit,
  onAddFolderClick: () -> Unit,
  onScanNow: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Music Folders") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (folders.isEmpty()) {
          Text("No SAF folders added yet.", style = MaterialTheme.typography.bodySmall)
        }
        folders.forEach { folder ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(folder.displayName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text("${folder.trackCount} tracks", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
              checked = folder.enabled,
              onCheckedChange = { enabled -> onToggleFolder(folder.treeUri, enabled) },
            )
            IconButton(onClick = { onRemoveFolder(folder.treeUri) }) {
              Icon(Icons.Rounded.Delete, contentDescription = "Remove")
            }
          }
        }
        Button(onClick = onAddFolderClick, modifier = Modifier.fillMaxWidth()) {
          Text("Add Music Folder")
        }
      }
    },
    confirmButton = { TextButton(onClick = onScanNow) { Text("Scan Now") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
  )
}
