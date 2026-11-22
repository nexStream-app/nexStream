package app.nexstream.player.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.nexstream.player.ui.screens.picks.PickItem

/**
 * Classic home screen — shows sports events and recently-added content.
 * Replaces ModernHomeScreen after Glass/Modern theme removal.
 */
@Composable
fun ClassicHomeScreen(
    firstItemFocusRequester: FocusRequester,
    homeRestoreTick: Int,
    onPickSelected: (PickItem) -> Unit,
    onPlayerLaunch: (String, String?, String?, String?, Long, String?, String?, String?) -> Unit,
    onChannelPlay: (String, String) -> Unit,
    onGoToEpg: (String) -> Unit,
    sportsEditTick: Int,
    viewModel: HomePageViewModel = hiltViewModel(),
) {
    val sportsEvents   by viewModel.filteredSportsEvents.collectAsState()
    val isLoading      by viewModel.isLoadingSports.collectAsState()
    val sportsCategories by viewModel.sportsCategories.collectAsState()
    val selectedCat    by viewModel.selectedSportCategory.collectAsState()

    LaunchedEffect(homeRestoreTick) {
        if (homeRestoreTick > 0) {
            try { firstItemFocusRequester.requestFocus() } catch (_: Exception) {}
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when {
            isLoading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
            sportsEvents.isEmpty() -> {
                Text(
                    text = "No sports events available",
                    modifier = Modifier.align(Alignment.Center),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(sportsEvents) { event ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = event.eventName,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "${event.sportCategory} · ${event.timeUk}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
