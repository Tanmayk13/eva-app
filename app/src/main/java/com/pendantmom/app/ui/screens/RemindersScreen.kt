package com.pendantmom.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.Checkbox
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlarm
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pendantmom.app.ui.theme.EvaTheme
import com.pendantmom.app.ui.theme.evaCheckboxColors
import com.pendantmom.app.ui.theme.evaOutlinedTextFieldColors
import com.pendantmom.app.ui.viewmodel.MainViewModel
import com.pendantmom.app.ui.viewmodel.ReminderFilter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemindersScreen(
    viewModel: MainViewModel,
    onOpenMeeting: (Long) -> Unit
) {
    val colors = EvaTheme.colors
    val filter by viewModel.reminderFilter.collectAsState()
    val reminders by viewModel.filteredReminders.collectAsState()
    val meetings by viewModel.allMeetings.collectAsState()
    var showScheduleDialog by remember { mutableStateOf(false) }
    var customReminderText by remember { mutableStateOf("") }
    var delayMinutesText by remember { mutableStateOf("30") }
    var selectedMeetingId by remember { mutableStateOf<Long?>(null) }
    var meetingMenuExpanded by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    if (showScheduleDialog) {
        AlertDialog(
            onDismissRequest = { showScheduleDialog = false },
            backgroundColor = colors.cardSurface,
            contentColor = colors.primaryInk,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Schedule Local Push Reminder", color = colors.primaryInk) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = customReminderText,
                        onValueChange = { customReminderText = it },
                        label = { Text("Follow-up note") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = evaOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = delayMinutesText,
                        onValueChange = { delayMinutesText = it.filter(Char::isDigit) },
                        label = { Text("Trigger in (minutes)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = evaOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column {
                        TextButton(
                            onClick = { meetingMenuExpanded = true },
                            enabled = meetings.isNotEmpty()
                        ) {
                            Text(
                                meetings.firstOrNull { it.id == selectedMeetingId }?.title
                                    ?: "Select a meeting",
                                color = colors.primaryInk
                            )
                        }
                        DropdownMenu(
                            expanded = meetingMenuExpanded,
                            onDismissRequest = { meetingMenuExpanded = false }
                        ) {
                            meetings.forEach { meeting ->
                                DropdownMenuItem(
                                    onClick = {
                                        selectedMeetingId = meeting.id
                                        meetingMenuExpanded = false
                                    }
                                ) {
                                    Text(meeting.title)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        val mins = delayMinutesText.toLongOrNull()?.coerceAtLeast(1L) ?: 30L
                        val selectedMeeting = meetings.firstOrNull { it.id == selectedMeetingId }
                        if (customReminderText.isNotBlank() && selectedMeeting != null) {
                            viewModel.scheduleReminderNotification(
                                meetingId = selectedMeeting.id,
                                meetingTitle = selectedMeeting.title,
                                text = customReminderText.trim(),
                                delayMinutes = mins,
                                dueLabel = "In ${mins}m"
                            )
                        }
                        customReminderText = ""
                        showScheduleDialog = false
                    },
                    enabled = customReminderText.isNotBlank() && meetings.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = colors.primaryInk,
                        contentColor = colors.onPrimaryInk
                    ),
                    shape = CircleShape,
                    elevation = null
                ) {
                    Text("Schedule", maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(onClick = { showScheduleDialog = false }) {
                    Text("Cancel", color = colors.secondaryText, maxLines = 1, softWrap = false)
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Reminders",
                style = MaterialTheme.typography.h5,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    selectedMeetingId = meetings.firstOrNull()?.id
                    showScheduleDialog = true
                },
                enabled = meetings.isNotEmpty(),
                shape = CircleShape,
                elevation = null,
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = colors.primaryInk,
                    contentColor = colors.onPrimaryInk
                ),
                modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 36.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Default.AddAlarm, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Schedule", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReminderFilter.entries.forEach { option ->
                val selected = filter == option
                Button(
                    onClick = { viewModel.setReminderFilter(option) },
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (reminders.isEmpty()) {
                item {
                    Card(
                        backgroundColor = colors.cardSurface,
                        shape = RoundedCornerShape(22.dp),
                        elevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No ${filter.label.lowercase()} reminders.",
                            style = MaterialTheme.typography.body2,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            items(reminders, key = { it.id }) { reminder ->
                val isOverdue = !reminder.isCompleted && reminder.dueAtMillis < System.currentTimeMillis()
                Card(
                    backgroundColor = colors.cardSurface,
                    shape = RoundedCornerShape(22.dp),
                    elevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = reminder.isCompleted,
                            onCheckedChange = { checked ->
                                viewModel.toggleReminderCompleted(reminder.id, checked)
                            },
                            colors = evaCheckboxColors()
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = reminder.text,
                                style = MaterialTheme.typography.body1,
                                textDecoration = if (reminder.isCompleted) TextDecoration.LineThrough else null
                            )
                            Text(
                                text = buildString {
                                    if (reminder.isAutoDeadline) append("Auto-Deadline · ")
                                    if (isOverdue) append("Overdue · ")
                                    append(reminder.dueLabel)
                                },
                                fontSize = 12.sp,
                                color = if (isOverdue) colors.overdueCrimson else colors.secondaryText
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .clickable { onOpenMeeting(reminder.meetingId) }
                            ) {
                                Text(
                                    text = reminder.meetingTitle,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.wifiLinkBlue
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.Default.OpenInNew,
                                    contentDescription = "Open meeting",
                                    tint = colors.wifiLinkBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        IconButton(onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            viewModel.scheduleReminderNotification(
                                meetingId = reminder.meetingId,
                                meetingTitle = reminder.meetingTitle,
                                text = reminder.text,
                                delayMinutes = 15L,
                                dueLabel = "Snoozed 15m"
                            )
                        }) {
                            Icon(
                                Icons.Default.NotificationsActive,
                                contentDescription = "Notify in 15m",
                                tint = colors.secondaryText
                            )
                        }
                        IconButton(onClick = { viewModel.deleteReminder(reminder) }) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Delete reminder",
                                tint = colors.overdueCrimson
                            )
                        }
                    }
                }
            }
        }
    }
}
