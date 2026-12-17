package com.labib.apexamp.feature.library.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SubdirectoryArrowLeft
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.fillMaxSize
import coil3.compose.AsyncImage

@Composable
fun LibraryBackPill(
  label: String = "Library",
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(50),
    color = Color(0x6612141A),
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
    modifier = modifier.clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Rounded.SubdirectoryArrowLeft,
        contentDescription = "Back to $label",
        tint = Color.White,
        modifier = Modifier.size(17.dp).rotate(90f),
      )
      Spacer(Modifier.width(6.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        color = Color.White,
      )
    }
  }
}

@Composable
fun CategoryHeroHeader(
  title: String,
  badgeIcon: ImageVector,
  badgeColor: Color,
  onShuffle: () -> Unit,
  onPlay: () -> Unit,
  onToggleFilter: () -> Unit,
  onOpenFolders: () -> Unit,
  onRescan: () -> Unit,
  onOpenListOptions: () -> Unit,
  backLabel: String? = null,
  onBack: (() -> Unit)? = null,
  artUri: String? = null,
  coverKey: String? = null,
  roundArt: Boolean = false,
  modifier: Modifier = Modifier,
) {
  var menuOpen by remember { mutableStateOf(false) }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 10.dp),
  ) {
    if (backLabel != null && onBack != null) {
      LibraryBackPill(
        label = backLabel,
        onClick = onBack,
        modifier = Modifier.padding(bottom = 14.dp),
      )
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (artUri != null && coverKey != null) {
        // Same key as the card that was tapped, so its cover flies here and back.
        AsyncImage(
          model = artUri,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .routeCover(coverKey)
            .size(96.dp)
            .clip(if (roundArt) CircleShape else RoundedCornerShape(14.dp)),
        )
      } else {
        Box(
          modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(badgeColor.copy(alpha = 0.26f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = badgeIcon,
            contentDescription = null,
            tint = badgeColor,
            modifier = Modifier.size(28.dp),
          )
        }
      }
      Spacer(Modifier.width(14.dp))
      Text(
        text = title,
        fontSize = 27.sp,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    Spacer(Modifier.height(14.dp))

    CategoryActionPillsRow(
      floating = false,
      menuOpen = menuOpen,
      onMenuOpenChange = { menuOpen = it },
      onShuffle = onShuffle,
      onPlay = onPlay,
      onToggleFilter = onToggleFilter,
      onOpenFolders = onOpenFolders,
      onRescan = onRescan,
      onOpenListOptions = onOpenListOptions,
    )
  }
}

@Composable
fun FloatingCategoryActionsBar(
  onShuffle: () -> Unit,
  onPlay: () -> Unit,
  onToggleFilter: () -> Unit,
  onOpenFolders: () -> Unit,
  onRescan: () -> Unit,
  onOpenListOptions: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var menuOpen by remember { mutableStateOf(false) }
  CategoryActionPillsRow(
    floating = true,
    menuOpen = menuOpen,
    onMenuOpenChange = { menuOpen = it },
    onShuffle = onShuffle,
    onPlay = onPlay,
    onToggleFilter = onToggleFilter,
    onOpenFolders = onOpenFolders,
    onRescan = onRescan,
    onOpenListOptions = onOpenListOptions,
    modifier = modifier,
  )
}

@Composable
private fun CategoryActionPillsRow(
  floating: Boolean,
  menuOpen: Boolean,
  onMenuOpenChange: (Boolean) -> Unit,
  onShuffle: () -> Unit,
  onPlay: () -> Unit,
  onToggleFilter: () -> Unit,
  onOpenFolders: () -> Unit,
  onRescan: () -> Unit,
  onOpenListOptions: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val bg = if (floating) Color(0xF7191B20) else Color(0x4D12141A)
  val stroke = if (floating) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
  val elev = if (floating) 8.dp else 0.dp

  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = if (floating) Arrangement.spacedBy(8.dp, Alignment.End) else Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      OutlinedIconPill(Icons.Rounded.Shuffle, "Shuffle", bg, stroke, elev, onShuffle)
      OutlinedIconPill(Icons.Rounded.PlayArrow, "Play", bg, stroke, elev, onPlay)
      OutlinedIconPill(Icons.Rounded.Search, "Filter", bg, stroke, elev, onToggleFilter)
      Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        border = stroke,
        shadowElevation = elev,
        modifier = Modifier.height(38.dp).clickable(onClick = onOpenListOptions),
      ) {
        Box(modifier = Modifier.padding(horizontal = 15.dp), contentAlignment = Alignment.Center) {
          Text("Select", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Color.White)
        }
      }
    }

    Box {
      Surface(
        shape = CircleShape,
        color = bg,
        border = stroke,
        shadowElevation = elev,
        modifier = Modifier.size(38.dp).clickable { onMenuOpenChange(true) },
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(Icons.Rounded.MoreVert, contentDescription = "More Options", tint = Color.White, modifier = Modifier.size(20.dp))
        }
      }
      DropdownMenu(
        expanded = menuOpen,
        onDismissRequest = { onMenuOpenChange(false) },
        containerColor = Color(0xFF181B24),
      ) {
        DropdownMenuItem(
          text = { Text("Select Folders", color = Color.White) },
          leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = Color.White) },
          onClick = { onMenuOpenChange(false); onOpenFolders() },
        )
        DropdownMenuItem(
          text = { Text("Rescan", color = Color.White) },
          leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White) },
          onClick = { onMenuOpenChange(false); onRescan() },
        )
        DropdownMenuItem(
          text = { Text("List Options", color = Color.White) },
          leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null, tint = Color.White) },
          onClick = { onMenuOpenChange(false); onOpenListOptions() },
        )
      }
    }
  }
}

@Composable
private fun OutlinedIconPill(
  icon: ImageVector,
  contentDescription: String,
  bg: Color,
  border: BorderStroke?,
  elevation: androidx.compose.ui.unit.Dp,
  onClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(50),
    color = bg,
    border = border,
    shadowElevation = elevation,
    modifier = Modifier.width(50.dp).height(38.dp).clickable(onClick = onClick),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(icon, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(20.dp))
    }
  }
}
