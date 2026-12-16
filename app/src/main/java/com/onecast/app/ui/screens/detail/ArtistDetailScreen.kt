package com.onecast.app.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.onecast.app.core.model.ArtistDetail
import com.onecast.app.core.model.ArtistSummary
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.core.model.MediaType
import com.onecast.app.ui.components.ArtworkImage
import com.onecast.app.ui.components.AudioItemRow
import com.onecast.app.ui.screens.home.CollectionSquareCard
import com.onecast.app.ui.theme.CrimsonContainer
import com.onecast.app.ui.theme.CrimsonPrimary

@Composable
fun ArtistDetailScreen(
    detail: ArtistDetail?,
    isLoading: Boolean,
    activeItemId: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onPlaySong: (AudioItem, List<AudioItem>) -> Unit,
    onShufflePlay: (List<AudioItem>) -> Unit,
    onOpenCollection: (CollectionItem) -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onOpenMenu: (AudioItem) -> Unit,
    onDownloadItem: (AudioItem) -> Unit,
) {
    val artist = detail ?: return
    var expandBio by remember(artist.id) { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item(key = "artist_topbar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                }
                Text(
                    "Artist",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item(key = "artist_hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ArtworkImage(
                    url = artist.artworkUrl,
                    mediaType = MediaType.MUSIC,
                    contentDescription = artist.name,
                    modifier = Modifier
                        .size(124.dp)
                        .clip(CircleShape),
                    cornerRadius = 62.dp,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                )
                if (artist.subtitle.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = artist.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                if (artist.description.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = artist.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (expandBio) 12 else 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { expandBio = !expandBio },
                    )
                }
                if (artist.topSongs.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { onPlaySong(artist.topSongs.first(), artist.topSongs) },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonContainer),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text("Play", color = Color.White)
                        }
                        OutlinedButton(
                            onClick = { onShufflePlay(artist.topSongs) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.Shuffle, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Shuffle")
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        if (isLoading) {
            item(key = "artist_loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = CrimsonPrimary)
                }
            }
        }

        if (artist.topSongs.isNotEmpty()) {
            item(key = "artist_songs_h") {
                Text(
                    "Top Songs",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            items(artist.topSongs, key = { "as_${it.id}" }) { song ->
                AudioItemRow(
                    item = song,
                    isPlayingNow = isPlaying,
                    isActiveItem = song.id == activeItemId,
                    onClick = { onPlaySong(song, artist.topSongs) },
                    onMenuClick = { onOpenMenu(song) },
                    onDownloadClick = { onDownloadItem(song) },
                )
            }
        }

        if (artist.albums.isNotEmpty()) {
            item(key = "artist_albums_h") {
                Spacer(Modifier.height(14.dp))
                Text(
                    "Albums",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            item(key = "artist_albums_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(artist.albums, key = { "aa_${it.id}" }) { album ->
                        CollectionSquareCard(album, onClick = { onOpenCollection(album) })
                    }
                }
            }
        }

        if (artist.singles.isNotEmpty()) {
            item(key = "artist_singles_h") {
                Spacer(Modifier.height(14.dp))
                Text(
                    "Singles & EPs",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            item(key = "artist_singles_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(artist.singles, key = { "asg_${it.id}" }) { single ->
                        CollectionSquareCard(single, onClick = { onOpenCollection(single) })
                    }
                }
            }
        }

        if (artist.relatedArtists.isNotEmpty()) {
            item(key = "artist_rel_h") {
                Spacer(Modifier.height(14.dp))
                Text(
                    "Similar Artists",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            item(key = "artist_rel_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(artist.relatedArtists, key = { "rel_${it.id}" }) { rel ->
                        ArtistChipCard(artist = rel, onClick = { onOpenArtist(rel) })
                    }
                }
            }
        }

        if (!isLoading && artist.topSongs.isEmpty() && artist.albums.isEmpty() && artist.singles.isEmpty()) {
            item(key = "artist_empty") {
                Text(
                    "No tracks or releases found for ${artist.name}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
            }
        }
    }
}

@Composable
fun ArtistChipCard(
    artist: ArtistSummary,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(96.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
    ) {
        ArtworkImage(
            url = artist.artworkUrl,
            mediaType = MediaType.MUSIC,
            contentDescription = artist.name,
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape),
            cornerRadius = 42.dp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = artist.name,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
