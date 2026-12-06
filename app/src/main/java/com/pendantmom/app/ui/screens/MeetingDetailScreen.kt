package com.pendantmom.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.AppBarDefaults
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Card
import androidx.compose.material.Checkbox
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Scaffold
import androidx.compose.material.ScaffoldDefaults
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Surface
import androidx.compose.material.Tab
import androidx.compose.material.TabRow
import androidx.compose.material.TabRowDefaults
import androidx.compose.material.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pendantmom.app.data.local.entity.MeetingStatus
import com.pendantmom.app.ui.theme.EvaTheme
import com.pendantmom.app.ui.theme.evaCheckboxColors
import com.pendantmom.app.ui.theme.evaOutlinedTextFieldColors
import com.pendantmom.app.ui.viewmodel.MeetingDetailViewModel
import kotlinx.coroutines.launch

@Composable
fun MeetingDetailScreen(
    viewModel: MeetingDetailViewModel,
    initialTabIndex: Int = 0,
    onBack: () -> Unit
) {
    val colors = EvaTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val meeting by viewModel.meeting.collectAsState()
    val meetingReminders by viewModel.meetingReminders.collectAsState()
    val playerState by viewModel.playerState.collectAsState()
    val isReprocessing by viewModel.isReprocessing.collectAsState()
    val detailStatusMessage by viewModel.detailStatusMessage.collectAsState()

    var selectedTab by remember(initialTabIndex) { mutableIntStateOf(initialTabIndex.coerceIn(0, 2)) }
    var isEditing by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var newTaskInput by remember { mutableStateOf("") }

    val current = meeting

    var editTitle by remember(current?.id, current?.title) { mutableStateOf(current?.title.orEmpty()) }
    var editSummary by remember(current?.id, current?.summary) { mutableStateOf(current?.summary.orEmpty()) }
    var editTranscript by remember(current?.id, current?.transcript) { mutableStateOf(current?.transcript.orEmpty()) }

    val unscheduledActions = remember(current?.actionItems, meetingReminders) {
        current?.actionItems.orEmpty().filter { item ->
            meetingReminders.none { it.text.trim().equals(item.trim(), ignoreCase = true) }
        }
    }
    val pendingTaskCount = meetingReminders.count { !it.isCompleted } + unscheduledActions.size

    LaunchedEffect(current?.id) {
        current?.let { viewModel.initAudio(it) }
    }

    if (showDeleteDialog && current != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            backgroundColor = colors.cardSurface,
            contentColor = colors.primaryInk,
            title = { Text("Delete Meeting?", color = colors.primaryInk) },
            text = {
                Text(
                    "Delete \"${current.title}\"? This also removes its tasks, reminders, and local audio clip.",
                    color = colors.secondaryText
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteMeeting(onBack)
                    }
                ) {
                    Text("Delete", color = colors.overdueCrimson, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel", color = colors.primaryInk)
                }
            }
        )
    }

    Scaffold(
        backgroundColor = colors.mainBackground,
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
        topBar = {
            TopAppBar(
                windowInsets = AppBarDefaults.topAppBarWindowInsets,
                backgroundColor = colors.cardSurface,
                contentColor = colors.primaryInk,
                elevation = 2.dp,
                title = { Text("Meeting Detail", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (current != null) {
                        IconButton(onClick = {
                            if (isEditing) {
                                viewModel.saveEditedMeeting(editTitle, editSummary, editTranscript)
                            }
                            isEditing = !isEditing
                        }) {
                            Icon(
                                if (isEditing) Icons.Default.Check else Icons.Default.Edit,
                                contentDescription = if (isEditing) "Save edits" else "Inline edit"
                            )
                        }
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete meeting",
                                tint = colors.overdueCrimson
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (current == null) return@Scaffold

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (detailStatusMessage != null) {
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
                            text = detailStatusMessage.orEmpty(),
                            style = MaterialTheme.typography.body2,
                            color = colors.primaryInk,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.clearStatusMessage() },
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

            if (isEditing) {
                OutlinedTextField(
                    value = editTitle,
                    onValueChange = { editTitle = it },
                    label = { Text("Meeting Title") },
                    colors = evaOutlinedTextFieldColors(backgroundColor = colors.cardSurface),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(current.title, style = MaterialTheme.typography.h5)
                Text("${current.dateLabel} · ${current.durationSeconds / 60}m", style = MaterialTheme.typography.caption)
            }

            // Audio Player (soft 24.dp corners)
            Card(
                backgroundColor = colors.syncedAudioTint,
                shape = RoundedCornerShape(24.dp),
                elevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { viewModel.togglePlayPause() },
                            shape = CircleShape,
                            elevation = null,
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = colors.primaryInk,
                                contentColor = colors.onPrimaryInk
                            ),
                            modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 40.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play or pause"
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (playerState.isPlaying) "Pause" else "Play", maxLines = 1, softWrap = false)
                        }

                        Button(
                            onClick = { viewModel.cycleSpeed() },
                            shape = CircleShape,
                            elevation = null,
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = colors.cardSurface,
                                contentColor = colors.primaryInk
                            ),
                            modifier = Modifier.defaultMinSize(minWidth = 52.dp, minHeight = 40.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text("${playerState.speed}x", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                    }

                    Slider(
                        value = playerState.currentPositionMs.toFloat(),
                        onValueChange = { viewModel.seekTo(it.toInt()) },
                        valueRange = 0f..(playerState.durationMs.coerceAtLeast(1000)).toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = colors.primaryInk,
                            activeTrackColor = colors.primaryInk,
                            inactiveTrackColor = colors.primaryInk.copy(alpha = 0.24f)
                        )
                    )

                    Button(
                        onClick = { viewModel.reprocessWithServer() },
                        enabled = !isReprocessing,
                        shape = CircleShape,
                        elevation = null,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = colors.cardSurface,
                            contentColor = colors.primaryInk,
                            disabledBackgroundColor = colors.cardSurface.copy(alpha = 0.6f),
                            disabledContentColor = colors.secondaryText
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 40.dp)
                    ) {
                        if (isReprocessing) {
                            CircularProgressIndicator(
                                color = colors.primaryInk,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Generating MoM...", fontSize = 12.sp, maxLines = 1, softWrap = false)
                        } else {
                            Icon(
                                imageVector = Icons.Default.CloudUpload,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Generate MoM",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            TabRow(
                selectedTabIndex = selectedTab,
                backgroundColor = colors.cardSurface,
                contentColor = colors.primaryInk,
                indicator = { tabPositions ->
                    TabRowDefaults.Indicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = colors.primaryInk
                    )
                },
                divider = {
                    TabRowDefaults.Divider(color = colors.dividerHairline)
                }
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    selectedContentColor = colors.primaryInk,
                    unselectedContentColor = colors.secondaryText,
                    text = { Text("Minutes (MoM)", fontSize = 12.sp) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    selectedContentColor = colors.primaryInk,
                    unselectedContentColor = colors.secondaryText,
                    text = { Text("Tasks ($pendingTaskCount)", fontSize = 12.sp) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    selectedContentColor = colors.primaryInk,
                    unselectedContentColor = colors.secondaryText,
                    text = { Text("Transcript", fontSize = 12.sp) }
                )
            }

            when (selectedTab) {
                0 -> {
                    Card(
                        backgroundColor = colors.cardSurface,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text("Summary", style = MaterialTheme.typography.subtitle1)
                            if (isEditing) {
                                OutlinedTextField(
                                    value = editSummary,
                                    onValueChange = { editSummary = it },
                                    colors = evaOutlinedTextFieldColors(),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                Text(current.summary, style = MaterialTheme.typography.body1)
                            }

                            PointSection(
                                title = "Key Discussion Points",
                                items = current.keyDiscussionPoints
                            )
                            PointSection(
                                title = "Decisions Made",
                                items = current.decisionsMade
                            )
                            PointSection(
                                title = "Action Items",
                                items = current.actionItems
                            )
                        }
                    }
                }
                1 -> {
                    Card(
                        backgroundColor = colors.cardSurface,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Tasks for This Meeting", style = MaterialTheme.typography.subtitle1)
                            Text(
                                "Showing tasks and reminders only for \"${current.title}\"",
                                style = MaterialTheme.typography.caption
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = newTaskInput,
                                    onValueChange = { newTaskInput = it },
                                    placeholder = { Text("Add a task for this meeting", fontSize = 12.sp) },
                                    singleLine = true,
                                    shape = CircleShape,
                                    colors = evaOutlinedTextFieldColors(backgroundColor = colors.mainBackground),
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        if (newTaskInput.isNotBlank()) {
                                            viewModel.addMeetingTask(newTaskInput)
                                            newTaskInput = ""
                                        }
                                    },
                                    shape = CircleShape,
                                    elevation = null,
                                    colors = ButtonDefaults.buttonColors(
                                        backgroundColor = colors.primaryInk,
                                        contentColor = colors.onPrimaryInk
                                    ),
                                    modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 44.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add", fontSize = 12.sp, maxLines = 1, softWrap = false)
                                }
                            }

                            if (meetingReminders.isEmpty() && unscheduledActions.isEmpty()) {
                                Text(
                                    text = "No tasks recorded for this meeting yet.",
                                    style = MaterialTheme.typography.body2
                                )
                            } else {
                                meetingReminders.forEach { reminder ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = colors.mainBackground,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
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
                                                        append(reminder.dueLabel)
                                                    },
                                                    style = MaterialTheme.typography.caption
                                                )
                                            }
                                            IconButton(onClick = {
                                                viewModel.convertPointToReminder(reminder.text, delayMinutes = 15L)
                                            }) {
                                                Icon(
                                                    imageVector = Icons.Default.NotificationsActive,
                                                    contentDescription = "Notify in 15m",
                                                    tint = colors.wifiLinkBlue
                                                )
                                            }
                                            IconButton(onClick = { viewModel.deleteMeetingTask(reminder.text) }) {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteOutline,
                                                    contentDescription = "Delete task",
                                                    tint = colors.overdueCrimson
                                                )
                                            }
                                        }
                                    }
                                }

                                if (unscheduledActions.isNotEmpty()) {
                                    Text("Action Items", style = MaterialTheme.typography.caption, fontWeight = FontWeight.SemiBold)
                                    unscheduledActions.forEach { actionText ->
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = colors.mainBackground,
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
                                                    text = actionText,
                                                    style = MaterialTheme.typography.body2,
                                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                                )
                                                Button(
                                                    onClick = { viewModel.convertPointToReminder(actionText, 60L) },
                                                    shape = CircleShape,
                                                    elevation = null,
                                                    colors = ButtonDefaults.buttonColors(
                                                        backgroundColor = colors.quickTileBg,
                                                        contentColor = colors.primaryInk
                                                    ),
                                                    modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 34.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Icon(Icons.Default.NotificationsNone, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Schedule", fontSize = 11.sp, maxLines = 1, softWrap = false)
                                                }
                                                IconButton(onClick = { viewModel.deleteMeetingTask(actionText) }) {
                                                    Icon(
                                                        imageVector = Icons.Default.DeleteOutline,
                                                        contentDescription = "Delete task",
                                                        tint = colors.overdueCrimson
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
                else -> {
                    Card(
                        backgroundColor = colors.cardSurface,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            if (isEditing) {
                                OutlinedTextField(
                                    value = editTranscript,
                                    onValueChange = { editTranscript = it },
                                    colors = evaOutlinedTextFieldColors(),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                Text(current.transcript, style = MaterialTheme.typography.body1)
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    scope.launch {
                        val intent = viewModel.buildShareMomIntent(current)
                        context.startActivity(Intent.createChooser(intent, "Share Minutes of Meeting"))
                    }
                },
                shape = CircleShape,
                elevation = null,
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = colors.primaryInk,
                    contentColor = colors.onPrimaryInk
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 46.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Share MoM", maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun PointSection(
    title: String,
    items: List<String>
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.subtitle1)
        items.forEach { point ->
            Text(
                text = "• $point",
                style = MaterialTheme.typography.body1,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
