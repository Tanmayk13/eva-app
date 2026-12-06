package com.pendantmom.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.AlertDialog
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Card
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pendantmom.app.data.local.entity.MeetingEntity
import com.pendantmom.app.data.local.entity.MeetingStatus
import com.pendantmom.app.ui.theme.EvaTheme
import com.pendantmom.app.ui.theme.evaOutlinedTextFieldColors
import com.pendantmom.app.ui.viewmodel.MainViewModel
import com.pendantmom.app.ui.viewmodel.MeetingFilter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeetingsScreen(
    viewModel: MainViewModel,
    onOpenMeeting: (Long) -> Unit,
    onOpenMeetingTasks: (Long) -> Unit
) {
    val colors = EvaTheme.colors
    val searchQuery by viewModel.searchQuery.collectAsState()
    val filter by viewModel.meetingFilter.collectAsState()
    val meetings by viewModel.filteredMeetings.collectAsState()
    val allReminders by viewModel.allReminders.collectAsState()
    val statusBanner by viewModel.syncStatusBanner.collectAsState()
    var meetingToDelete by remember { mutableStateOf<MeetingEntity?>(null) }

    meetingToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { meetingToDelete = null },
            backgroundColor = colors.cardSurface,
            contentColor = colors.primaryInk,
            title = { Text("Delete Meeting?", color = colors.primaryInk) },
            text = {
                Text(
                    "Delete \"${target.title}\"? Associated reminders and local audio will also be removed.",
                    color = colors.secondaryText
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteMeeting(target.id)
                        meetingToDelete = null
                    }
                ) {
                    Text("Delete", color = colors.overdueCrimson, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { meetingToDelete = null }) {
                    Text("Cancel", color = colors.primaryInk)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.mainBackground)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Meetings", style = MaterialTheme.typography.h5)

        if (statusBanner != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.syncedAudioTint,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = statusBanner.orEmpty(),
                        style = MaterialTheme.typography.body2,
                        color = colors.primaryInk,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { viewModel.dismissStatusBanner() },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss",
                            tint = colors.primaryInk,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = viewModel::updateSearchQuery,
            placeholder = {
                Text(
                    text = "Filter by title, transcript, or action",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.secondaryText) },
            singleLine = true,
            shape = CircleShape,
            colors = evaOutlinedTextFieldColors(backgroundColor = colors.cardSurface),
            modifier = Modifier.fillMaxWidth()
        )

        // Filter Selector (circular pills)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MeetingFilter.entries.forEach { option ->
                val selected = filter == option
                Button(
                    onClick = { viewModel.setMeetingFilter(option) },
                    shape = CircleShape,
                    elevation = null,
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = if (selected) colors.primaryInk else colors.selectorControl,
                        contentColor = if (selected) colors.onPrimaryInk else colors.primaryInk
                    ),
                    modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 36.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = option.label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            items(meetings, key = { it.id }) { meeting ->
                val pendingReminders = allReminders.filter { it.meetingId == meeting.id && !it.isCompleted }
                val unscheduledCount = meeting.actionItems.count { item ->
                    pendingReminders.none { it.text.trim().equals(item.trim(), ignoreCase = true) }
                }
                val taskCount = pendingReminders.size + unscheduledCount

                Card(
                    backgroundColor = colors.cardSurface,
                    shape = RoundedCornerShape(24.dp),
                    elevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenMeeting(meeting.id) }
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(meeting.dateLabel, style = MaterialTheme.typography.caption)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            if (meeting.status == MeetingStatus.PROCESSED)
                                                colors.syncedAudioTint
                                            else colors.selectorControl
                                        )
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = if (meeting.status == MeetingStatus.PROCESSED) "Processed" else "Synced",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.primaryInk
                                    )
                                }
                                IconButton(
                                    onClick = { meetingToDelete = meeting },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Delete meeting",
                                        tint = colors.secondaryText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = meeting.title,
                            style = MaterialTheme.typography.subtitle1,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = meeting.summary,
                            style = MaterialTheme.typography.body2,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${meeting.durationSeconds / 60}m · ${meeting.recordingMode.label}",
                                style = MaterialTheme.typography.caption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onOpenMeetingTasks(meeting.id) },
                                    shape = CircleShape,
                                    elevation = null,
                                    colors = ButtonDefaults.buttonColors(
                                        backgroundColor = colors.quickTileBg,
                                        contentColor = colors.primaryInk
                                    ),
                                    modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 34.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Tasks ($taskCount)",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(colors.navArrowCircle),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowForward,
                                        contentDescription = "Open",
                                        tint = colors.onNavArrowCircle,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
