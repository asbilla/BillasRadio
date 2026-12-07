package com.billasradio.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.billasradio.app.R
import com.billasradio.app.podcast.EpisodeState
import com.billasradio.app.podcast.PodcastApi
import com.billasradio.app.podcast.PodcastEpisode
import com.billasradio.app.podcast.PodcastRepository
import com.billasradio.app.podcast.PodcastShow
import com.billasradio.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

/** Full-screen Podcasts: search and follow shows, browse episodes, and see Continue Listening and Downloads. */
@Composable
fun PodcastsScreen(viewModel: MainViewModel, onClose: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var selectedShow by remember { mutableStateOf<PodcastShow?>(null) }
    val show = selectedShow

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (show != null) {
            PodcastEpisodesView(
                show = show,
                onBack = { selectedShow = null },
                onPlay = { viewModel.playPodcastEpisode(it) }
            )
        } else {
            PhoneScreenHeader(title = stringResource(R.string.nav_podcasts), onBack = onClose)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    label = { Text(stringResource(R.string.podcast_tab_search)) }
                )
                FilterChip(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    label = { Text(stringResource(R.string.podcast_tab_library)) }
                )
            }
            Spacer(Modifier.height(8.dp))
            if (tab == 0) {
                PodcastSearchTab(onOpenShow = { selectedShow = it })
            } else {
                PodcastLibraryTab(
                    onOpenShow = { selectedShow = it },
                    onPlay = { viewModel.playPodcastEpisode(it) }
                )
            }
        }
    }
}

@Composable
private fun PodcastArtwork(url: String, sizeDp: Int) {
    AsyncImage(
        model = url.ifBlank { null },
        contentDescription = null,
        contentScale = ContentScale.Crop,
        error = painterResource(R.drawable.ic_radio_logo),
        placeholder = painterResource(R.drawable.ic_radio_logo),
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(10.dp))
    )
}

@Composable
private fun PodcastSearchTab(onOpenShow: (PodcastShow) -> Unit) {
    val subscriptions by PodcastRepository.subscriptions.collectAsState()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("punjabi") }
    var results by remember { mutableStateOf<List<PodcastShow>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }

    val runSearch = {
        val term = query.trim()
        if (term.isNotEmpty() && !searching) {
            searching = true
            scope.launch {
                runCatching { PodcastApi.search(term) }
                    .onSuccess {
                        results = it
                        message = if (it.isEmpty()) "No podcasts found" else null
                    }
                    .onFailure { message = it.message ?: "Search failed" }
                searching = false
            }
        }
    }

    // Load a useful default so the search tab isn't empty on first open.
    LaunchedEffect(Unit) {
        runSearch()
    }

    PhoneSearchField(
        value = query,
        onValueChange = { query = it },
        placeholder = stringResource(R.string.podcast_search_hint),
        modifier = Modifier.padding(horizontal = 16.dp),
        onSearch = runSearch
    )
    message?.let {
        Text(it, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(results, key = { it.id }) { show ->
            val following = subscriptions.any { it.id == show.id }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenShow(show) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PodcastArtwork(show.artworkUrl, 56)
                Column(modifier = Modifier.weight(1f)) {
                    Text(show.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                    Text(show.author, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
                TextButton(onClick = { PodcastRepository.toggleSubscription(show) }) {
                    Text(stringResource(if (following) R.string.podcast_following else R.string.podcast_follow))
                }
            }
        }
    }
}

@Composable
private fun PodcastLibraryTab(onOpenShow: (PodcastShow) -> Unit, onPlay: (PodcastEpisode) -> Unit) {
    val subscriptions by PodcastRepository.subscriptions.collectAsState()
    val states by PodcastRepository.states.collectAsState()
    val downloading by PodcastRepository.downloading.collectAsState()
    val continueList = remember(states) { PodcastRepository.continueListening() }
    val downloads = remember(states) { PodcastRepository.downloadedEpisodes() }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        if (continueList.isNotEmpty()) {
            item { SectionLabel(stringResource(R.string.podcast_continue_listening)) }
            items(continueList, key = { "c-${it.episode.id}" }) { state ->
                EpisodeRow(state.episode, state, downloading.contains(state.episode.id), onPlay, null, null)
            }
        }
        if (downloads.isNotEmpty()) {
            item { SectionLabel(stringResource(R.string.podcast_downloads)) }
            items(downloads, key = { "d-${it.episode.id}" }) { state ->
                EpisodeRow(state.episode, state, false, onPlay, null, null)
            }
        }
        item { SectionLabel(stringResource(R.string.podcast_following)) }
        if (subscriptions.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.podcast_none_following),
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(subscriptions, key = { "s-${it.id}" }) { show ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenShow(show) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PodcastArtwork(show.artworkUrl, 56)
                Column(modifier = Modifier.weight(1f)) {
                    Text(show.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                    Text(show.author, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun PodcastEpisodesView(show: PodcastShow, onBack: () -> Unit, onPlay: (PodcastEpisode) -> Unit) {
    val subscriptions by PodcastRepository.subscriptions.collectAsState()
    val states by PodcastRepository.states.collectAsState()
    val downloading by PodcastRepository.downloading.collectAsState()
    var episodes by remember(show.id) { mutableStateOf<List<PodcastEpisode>?>(null) }
    var error by remember(show.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(show.id) {
        runCatching { PodcastApi.fetchEpisodes(show) }
            .onSuccess { episodes = it }
            .onFailure { error = it.message ?: "Could not load episodes" }
    }

    val following = subscriptions.any { it.id == show.id }
    PhoneScreenHeader(title = show.title, subtitle = show.author, onBack = onBack)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PodcastArtwork(show.artworkUrl, 72)
        TextButton(onClick = { PodcastRepository.toggleSubscription(show) }) {
            Text(stringResource(if (following) R.string.podcast_following else R.string.podcast_follow))
        }
    }

    val list = episodes
    when {
        error != null -> Text(error!!, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
        list == null -> Text(stringResource(R.string.podcast_loading), modifier = Modifier.padding(16.dp))
        list.isEmpty() -> Text(stringResource(R.string.podcast_no_episodes), modifier = Modifier.padding(16.dp))
        else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(list, key = { it.id }) { episode ->
                EpisodeRow(
                    episode = episode,
                    state = states[episode.id],
                    isDownloading = downloading.contains(episode.id),
                    onPlay = onPlay,
                    onDownload = { PodcastRepository.download(episode) },
                    onDelete = { PodcastRepository.deleteDownload(episode.id) }
                )
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: PodcastEpisode,
    state: EpisodeState?,
    isDownloading: Boolean,
    onPlay: (PodcastEpisode) -> Unit,
    onDownload: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PodcastArtwork(episode.podcastArtwork, 56)
        Column(modifier = Modifier.weight(1f)) {
            Text(episode.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
            val meta = listOfNotNull(
                episode.pubDate.takeIf { it.isNotBlank() },
                episode.durationMs.takeIf { it > 0 }?.let { "${it / 60_000} min" },
                if (state?.isDownloaded == true) stringResource(R.string.podcast_offline) else null
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(meta, style = MaterialTheme.typography.bodySmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state != null && state.positionMs > 0 && !state.completed) {
                LinearProgressIndicator(
                    progress = { state.progressFraction },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                )
            }
        }
        IconButton(onClick = { onPlay(episode) }) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = stringResource(R.string.podcast_play),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        if (state?.isDownloaded == true && onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.podcast_delete_download))
            }
        } else if (state?.isDownloaded == true) {
            Icon(
                Icons.Default.DownloadDone,
                contentDescription = stringResource(R.string.podcast_offline),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(12.dp)
            )
        } else if (onDownload != null) {
            if (isDownloading) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp).padding(0.dp), strokeWidth = 2.dp)
            } else {
                IconButton(onClick = onDownload) {
                    Icon(Icons.Default.Download, contentDescription = stringResource(R.string.podcast_download))
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp)
    )
}
