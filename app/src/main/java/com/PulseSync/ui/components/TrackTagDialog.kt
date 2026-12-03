package com.PulseSync.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.PulseSync.ui.viewmodel.TrackMetadata

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrackTagDialog(
    initial: TrackMetadata,
    onSave: (TrackMetadata) -> Unit,
    onDismiss: () -> Unit
) {
    var sourceApp by remember(initial) { mutableStateOf(initial.sourceApp) }
    var trackTitle by remember(initial) { mutableStateOf(initial.trackTitle) }
    var trackArtist by remember(initial) { mutableStateOf(initial.trackArtist) }
    var moodTag by remember(initial) { mutableStateOf(initial.moodOrGenreTag) }

    val sourceOptions = listOf("Pandora", "YouTube", "YT Music", "Spotify", "Other")
    val moodOptions = listOf("Focus", "Deep Calm", "Upbeat", "Classical", "Ambient", "Recovery")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Tag Active Track & Context", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Source App",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    sourceOptions.forEach { option ->
                        FilterChip(
                            selected = sourceApp == option,
                            onClick = { sourceApp = option },
                            label = { Text(option) },
                            modifier = Modifier.testTag("source_chip_$option")
                        )
                    }
                }

                OutlinedTextField(
                    value = trackTitle,
                    onValueChange = { trackTitle = it },
                    label = { Text("Track Title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("track_title_input")
                )

                OutlinedTextField(
                    value = trackArtist,
                    onValueChange = { trackArtist = it },
                    label = { Text("Artist / Channel") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("track_artist_input")
                )

                Text(
                    text = "Mood / Genre Tag (for CSV labeling)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    moodOptions.forEach { tag ->
                        FilterChip(
                            selected = moodTag == tag,
                            onClick = { moodTag = tag },
                            label = { Text(tag) },
                            modifier = Modifier.testTag("mood_chip_$tag")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        TrackMetadata(
                            sourceApp = sourceApp.trim(),
                            trackTitle = trackTitle.trim(),
                            trackArtist = trackArtist.trim(),
                            moodOrGenreTag = moodTag.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("save_track_tag_button")
            ) {
                Text("Apply Tag")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
