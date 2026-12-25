package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.JoinedSavedItem
import com.example.data.ListingPurpose
import com.example.data.PropertyListing
import com.example.data.UiState
import com.example.data.formatEtbPrice
import com.example.ui.components.EmptyStateView
import com.example.ui.components.PropertyCard

@Composable
fun SavedScreen(
    savedState: UiState<List<JoinedSavedItem>>,
    onPropertyClick: (PropertyListing) -> Unit,
    onRemoveSaved: (String) -> Unit,
    onExploreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 14.dp, bottom = 10.dp)
        ) {
            Text(
                text = stringResource(R.string.nav_saved),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            val savedCount = (savedState as? UiState.Success)?.data?.size
            Text(
                text = when {
                    savedCount == null || savedCount == 0 -> "Your shortlisted Addis Ababa homes"
                    savedCount == 1 -> "1 shortlisted home in Addis Ababa"
                    else -> "$savedCount shortlisted homes in Addis Ababa"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        when (savedState) {
            is UiState.Loading -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            is UiState.Error -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    EmptyStateView(
                        title = "Couldn’t load saved homes",
                        body = savedState.message,
                        primaryActionLabel = "Browse Property",
                        onPrimaryAction = onExploreClick
                    )
                }
            }

            is UiState.Success -> {
                val items = savedState.data
                if (items.isEmpty()) {
                    EmptyStateView(
                        title = stringResource(R.string.empty_saved_title),
                        body = stringResource(R.string.empty_saved_body),
                        primaryActionLabel = "Browse Property",
                        onPrimaryAction = onExploreClick,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 6.dp,
                            bottom = 100.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(items, key = { it.ref.propertyId }) { entry ->
                            val live = entry.liveProperty
                            if (live != null) {
                                PropertyCard(
                                    property = live,
                                    isSaved = true,
                                    onCardClick = { onPropertyClick(live) },
                                    onToggleSave = { onRemoveSaved(live.id) }
                                )
                            } else {
                                UnavailableSavedCard(
                                    entry = entry,
                                    onRemove = { onRemoveSaved(entry.ref.propertyId) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnavailableSavedCard(
    entry: JoinedSavedItem,
    onRemove: () -> Unit
) {
    val purpose = ListingPurpose.fromRaw(entry.ref.purposeSnapshot)
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkRemove,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.ref.titleSnapshot.ifBlank { "Saved Property" },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${entry.ref.subCitySnapshot.ifBlank { "Addis Ababa" }} · ${formatEtbPrice(entry.ref.priceEtbSnapshot, purpose)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "No longer active (rented, sold, or removed)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("remove_unavailable_${entry.ref.propertyId}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.action_unsave),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
