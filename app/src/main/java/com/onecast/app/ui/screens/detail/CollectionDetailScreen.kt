package com.onecast.app.ui.screens.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.CollectionDetail
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.ui.components.ArtworkImage
import com.onecast.app.ui.components.LiveEqualizerBars
import com.onecast.app.ui.components.formatDuration
import com.onecast.app.ui.theme.CrimsonPrimary
import com.onecast.app.ui.theme.MonoTabularStyle

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CollectionDetailScreen(
    detail: CollectionDetail?,
    isLoading: Boolean,
    activeItemId: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onPlayAll: (List<AudioItem>) -> Unit,
    onTrackTap: (AudioItem, List<AudioItem>) -> Unit,
    onOpenMenu: (AudioItem) -> Unit,
    onOpenArtist: ((String) -> Unit)? = null,
    onDownloadAll: (CollectionDetail) -> Unit,
    onDownloadItem: (AudioItem) -> Unit,
    onToggleSubscribe: (CollectionItem) -> Unit,
) {
    val col = detail?.collection
    val items = detail?.items.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
            }
            Text(
                text = col?.title ?: "Collection",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (col != null) {
                IconButton(onClick = { onToggleSubscribe(col) }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = if (col.isSubscribed) Icons.Rounded.Check else Icons.Rounded.Add,
                        contentDescription = "Subscribe or Save",
                        tint = if (col.isSubscribed) CrimsonPrimary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (col != null) {
                item(key = "hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ArtworkImage(
                            url = col.artworkUrl,
                            mediaType = col.mediaType,
                            contentDescription = col.title,
                            modifier = Modifier.size(188.dp),
                            cornerRadius = 14.dp,
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = col.title,
                            style = MaterialTheme.typography.headlineMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        if (col.author.isNotBlank()) {
                            val canOpenOwner = col.mediaType == com.onecast.app.core.model.MediaType.MUSIC && onOpenArtist != null
                            Text(
                                text = col.author,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (canOpenOwner) CrimsonPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = if (canOpenOwner) {
                                    Modifier.clickable { onOpenArtist?.invoke(col.author) }
                                } else {
                                    Modifier
                                },
                            )
                        }
                        if (col.subtitle.isNotBlank() && !col.subtitle.equals(col.author, ignoreCase = true)) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = col.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (col.description.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = col.description.replace(Regex("<[^>]+>"), "").trim(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.size(48.dp),
                                onClick = { if (detail != null) onDownloadAll(detail) },
                            ) {
                                Icon(Icons.Rounded.Download, "Download all", modifier = Modifier.padding(12.dp))
                            }
                            Button(
                                onClick = { if (items.isNotEmpty()) onPlayAll(items) },
                                enabled = items.isNotEmpty(),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary,
                                ),
                                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null)
                                Spacer(Modifier.width(6.dp))
                                Text("Play", style = MaterialTheme.typography.labelLarge)
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.size(48.dp),
                                onClick = { onToggleSubscribe(col) },
                            ) {
                                Icon(
                                    imageVector = if (col.isSubscribed) Icons.Rounded.Check else Icons.Rounded.Add,
                                    contentDescription = "Save",
                                    tint = if (col.isSubscribed) CrimsonPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (isLoading && items.isEmpty()) {
                item(key = "loader") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = CrimsonPrimary)
                    }
                }
            } else {
                item(key = "tracks_h") {
                    Text(
                        "Tracks & Chapters (${items.size})",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
                itemsIndexed(items, key = { idx, it -> "${idx}_${it.id}" }) { idx, item ->
                    val isActive = item.id == activeItemId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .combinedClickable(
                                onClick = { onTrackTap(item, items) },
                                onLongClick = { onOpenMenu(item) },
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "%02d".format(idx + 1),
                            style = MonoTabularStyle,
                            color = if (isActive) CrimsonPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(32.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isActive) CrimsonPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val meta = buildString {
                                if (item.artistOrAuthor.isNotBlank() && !item.artistOrAuthor.equals(item.title, ignoreCase = true)) {
                                    append(item.artistOrAuthor)
                                }
                                if (item.durationMs > 0L) {
                                    if (isNotEmpty()) append(" · ")
                                    append(formatDuration(item.durationMs))
                                }
                                if (item.isDownloaded) {
                                    if (isNotEmpty()) append(" · ")
                                    append("Offline")
                                } else if (isActive) {
                                    if (isNotEmpty()) append(" · ")
                                    append("Playing")
                                }
                            }
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    style = MonoTabularStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (isActive) {
                            LiveEqualizerBars(isPlaying = isPlaying)
                        } else if (item.isDownloaded) {
                            Icon(Icons.Rounded.OfflinePin, "Offline", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                        } else {
                            IconButton(onClick = { onDownloadItem(item) }, modifier = Modifier.size(44.dp)) {
                                Icon(Icons.Rounded.Download, "Download", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
