package com.pendantmom.app.ui.screens

import android.Manifest
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Card
import androidx.compose.material.Checkbox
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.ExtendedFloatingActionButton
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.ModalBottomSheetLayout
import androidx.compose.material.ModalBottomSheetValue
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pendantmom.app.data.local.entity.MeetingStatus
import com.pendantmom.app.ui.theme.EvaTheme
import com.pendantmom.app.ui.theme.ModalSheetShape
import com.pendantmom.app.ui.theme.evaCheckboxColors
import com.pendantmom.app.ui.theme.evaOutlinedTextFieldColors
import com.pendantmom.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterialApi::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onOpenMeeting: (Long) -> Unit,
    onOpenMeetingTasks: (Long) -> Unit,
    onNavigateToMeetings: () -> Unit,
    onNavigateToReminders: () -> Unit
) {
    val colors = EvaTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val meetings by viewModel.filteredMeetings.collectAsState()
    val upcomingReminders by viewModel.upcomingReminders.collectAsState()
    val isRecording by viewModel.isRecordingPhoneClip.collectAsState()
    val isUploading by viewModel.isUploadingAudio.collectAsState()
    val statusBanner by viewModel.syncStatusBanner.collectAsState()

    val featuredMeeting = meetings.firstOrNull { it.status == MeetingStatus.PROCESSED }
        ?: meetings.firstOrNull()
    val featuredPendingReminders = if (featuredMeeting != null) {
        upcomingReminders.filter { it.meetingId == featuredMeeting.id }
    } else emptyList()
    val featuredUnscheduledCount = if (featuredMeeting != null) {
        featuredMeeting.actionItems.count { item ->
            featuredPendingReminders.none { it.text.trim().equals(item.trim(), ignoreCase = true) }
        }
    } else 0
    val featuredTaskCount = featuredPendingReminders.size + featuredUnscheduledCount

    val trimmedQuery = searchQuery.trim().lowercase()
    val visibleHomeReminders = if (trimmedQuery.isEmpty()) {
        upcomingReminders
    } else {
        upcomingReminders.filter {
            it.text.lowercase().contains(trimmedQuery) ||
                it.meetingTitle.lowercase().contains(trimmedQuery)
        }
    }

    val sheetState = rememberModalBottomSheetState(initialValue = ModalBottomSheetValue.Hidden)

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.togglePhoneRecording()
            scope.launch { sheetState.hide() }
        } else {
            viewModel.syncStatusBanner.value = "Microphone permission is required to record audio."
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            val fileName = context.contentResolver.query(it, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (c.moveToFirst() && idx >= 0) c.getString(idx) else "imported_audio.wav"
            } ?: "imported_audio.wav"
            val dest = File(context.filesDir, fileName)
            context.contentResolver.openInputStream(it)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            }
            viewModel.processAudioFile(dest)
            scope.launch { sheetState.hide() }
        }
    }

    ModalBottomSheetLayout(
        sheetState = sheetState,
        sheetShape = ModalSheetShape,
        sheetBackgroundColor = colors.cardSurface,
        sheetContentColor = colors.primaryInk,
        scrimColor = Color.Black.copy(alpha = 0.5f),
        sheetContent = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("New Audio Capture", style = MaterialTheme.typography.h6)
                Text(
                    "Record a quick test clip from the phone microphone or import a local .wav / .mp3 file to send to your Flask MoM server.",
                    style = MaterialTheme.typography.body2
                )
                Button(
                    onClick = {
                        if (isRecording) {
                            viewModel.togglePhoneRecording()
                            scope.launch { sheetState.hide() }
                        } else {
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = colors.primaryInk,
                        contentColor = colors.onPrimaryInk
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isRecording) "Stop & Process Recording" else "Record Phone Mic Clip",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = { filePickerLauncher.launch("audio/*") },
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = colors.selectorControl,
                        contentColor = colors.primaryInk
                    ),
                    shape = CircleShape,
                    elevation = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.AudioFile, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Import Local .WAV / .MP3",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.mainBackground)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .padding(bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Top Search Bar (circular pill)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = viewModel::updateSearchQuery,
                    placeholder = {
                        Text(
                            text = "Search MoMs, transcripts, or tasks",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = "Search", tint = colors.secondaryText)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = colors.secondaryText)
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = evaOutlinedTextFieldColors(backgroundColor = colors.cardSurface),
                    modifier = Modifier.fillMaxWidth()
                )

                if (isRecording) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.overdueCrimson.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = null,
                                    tint = colors.overdueCrimson,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Recording phone mic...",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.primaryInk
                                )
                            }
                            Button(
                                onClick = { viewModel.togglePhoneRecording() },
                                shape = CircleShape,
                                elevation = null,
                                colors = ButtonDefaults.buttonColors(
                                    backgroundColor = colors.overdueCrimson,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 36.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop & Process", fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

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

                // Compact Current Meeting MoM Highlight Bar (Neutral Slate)
                Card(
                    backgroundColor = colors.deviceStatusCard,
                    shape = RoundedCornerShape(22.dp),
                    elevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (featuredMeeting != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Schedule,
                                        contentDescription = null,
                                        tint = colors.primaryInk,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${featuredMeeting.dateLabel} · ${featuredMeeting.durationSeconds / 60}m",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.primaryInk
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = colors.cardSurface.copy(alpha = 0.85f)
                                ) {
                                    Text(
                                        text = "Latest MoM",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.primaryInk,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Text(
                                text = featuredMeeting.title,
                                style = MaterialTheme.typography.subtitle1,
                                color = colors.primaryInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Text(
                                text = featuredMeeting.summary,
                                style = MaterialTheme.typography.body2,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = colors.primaryInk
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onOpenMeeting(featuredMeeting.id) },
                                    colors = ButtonDefaults.buttonColors(
                                        backgroundColor = colors.primaryInk,
                                        contentColor = colors.onPrimaryInk
                                    ),
                                    shape = CircleShape,
                                    elevation = null,
                                    modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 36.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Description,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "View MoM",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Button(
                                    onClick = { onOpenMeetingTasks(featuredMeeting.id) },
                                    colors = ButtonDefaults.buttonColors(
                                        backgroundColor = colors.cardSurface,
                                        contentColor = colors.primaryInk
                                    ),
                                    shape = CircleShape,
                                    elevation = ButtonDefaults.elevation(1.dp),
                                    modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 36.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Tasks ($featuredTaskCount)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        } else {
                            Text("No Meeting Minutes Found", style = MaterialTheme.typography.subtitle1)
                            Text(
                                "Tap + New to capture or import audio.",
                                style = MaterialTheme.typography.body2
                            )
                        }
                    }
                }

                if (isUploading) {
                    LinearProgressIndicator(
                        color = colors.primaryInk,
                        backgroundColor = colors.selectorControl,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Past Meetings Flashcards (HorizontalPager - Kept intact)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Past Meetings", style = MaterialTheme.typography.h6)
                    Text(
                        text = "All (${meetings.size})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.wifiLinkBlue,
                        modifier = Modifier.clickable(onClick = onNavigateToMeetings)
                    )
                }
                if (meetings.isEmpty()) {
                    Card(
                        backgroundColor = colors.cardSurface,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "No meetings match \"$searchQuery\".",
                            modifier = Modifier.padding(16.dp),
                            color = colors.secondaryText
                        )
                    }
                } else {
                    val pagerState = rememberPagerState(pageCount = { meetings.size })
                    HorizontalPager(
                        state = pagerState,
                        pageSpacing = 12.dp,
                        contentPadding = PaddingValues(end = 28.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { page ->
                        val meeting = meetings[page]
                        Card(
                            backgroundColor = colors.cardSurface,
                            shape = RoundedCornerShape(24.dp),
                            elevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenMeeting(meeting.id) }
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = meeting.dateLabel,
                                    style = MaterialTheme.typography.caption
                                )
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
                                        text = "${meeting.durationSeconds / 60}m · ${meeting.actionItems.size} action items",
                                        style = MaterialTheme.typography.caption,
                                        color = colors.primaryInk
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(colors.navArrowCircle),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowForward,
                                            contentDescription = "Open meeting",
                                            tint = colors.onNavArrowCircle,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Tasks & Upcoming Deadlines Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Tasks & Upcoming Deadlines", style = MaterialTheme.typography.h6)
                    Text(
                        text = "View all",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.wifiLinkBlue,
                        modifier = Modifier.clickable(onClick = onNavigateToReminders)
                    )
                }

                Card(
                    backgroundColor = colors.cardSurface,
                    shape = RoundedCornerShape(24.dp),
                    elevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        if (visibleHomeReminders.isEmpty()) {
                            Text(
                                text = if (trimmedQuery.isEmpty()) {
                                    "All meeting tasks and reminders completed."
                                } else {
                                    "No tasks match \"$searchQuery\"."
                                },
                                style = MaterialTheme.typography.body2,
                                modifier = Modifier.padding(12.dp)
                            )
                        } else {
                            visibleHomeReminders.take(5).forEach { reminder ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenMeeting(reminder.meetingId) }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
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
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = reminder.text,
                                                style = MaterialTheme.typography.body1,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (reminder.isAutoDeadline) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = colors.quickTileBg
                                                ) {
                                                    Text(
                                                        text = "Auto",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.primaryInk,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = "${reminder.dueLabel} · ${reminder.meetingTitle}",
                                            style = MaterialTheme.typography.caption,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Docked "+ New" Button (circular pill)
            ExtendedFloatingActionButton(
                onClick = { scope.launch { sheetState.show() } },
                backgroundColor = colors.primaryInk,
                contentColor = colors.onPrimaryInk,
                shape = CircleShape,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("New", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            )
        }
    }
}
