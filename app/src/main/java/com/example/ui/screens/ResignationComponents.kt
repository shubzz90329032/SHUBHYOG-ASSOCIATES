package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExitToApp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CompanyConstants
import com.example.data.ResignationRequest
import com.example.data.ResignationStatus
import com.example.ui.components.StatusChip
import com.example.ui.components.StatusTone
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.util.addOneCalendarMonth
import com.example.util.daysBetweenDates
import com.example.util.formatNoticeDateReadable
import com.example.util.isNoticePeriodSatisfied
import com.example.util.isValidDateKey
import com.example.util.todayDateKey
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private fun resignationStatusTone(status: ResignationStatus): StatusTone = when (status) {
    ResignationStatus.PENDING -> StatusTone.AMBER
    ResignationStatus.APPROVED -> StatusTone.EMERALD
    ResignationStatus.REJECTED -> StatusTone.CRIMSON
    ResignationStatus.WITHDRAWN -> StatusTone.SLATE
}

private fun millisToUtcDateKey(millis: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return sdf.format(Date(millis))
}

@Composable
fun ResignationProfileSectionCard(
    myResignations: List<ResignationRequest>,
    isBusy: Boolean,
    onSubmitResignation: (proposedLwd: String, reason: String, handoverNotes: String) -> Unit,
    onWithdrawResignation: (requestId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSubmitDialog by remember { mutableStateOf(false) }
    var withdrawCandidate by remember { mutableStateOf<ResignationRequest?>(null) }

    val activeResignation = remember(myResignations) {
        myResignations.firstOrNull {
            it.parsedStatus == ResignationStatus.PENDING || it.parsedStatus == ResignationStatus.APPROVED
        }
    }
    val latestResignation = myResignations.firstOrNull()
    val today = remember { todayDateKey() }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ExitToApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Resignation & Notice Period", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = CompanyConstants.NOTICE_PERIOD_LABEL,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Policy: A mandatory 1-month notice period applies from the date you submit your resignation. You can withdraw a pending request before HR accepts it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (activeResignation != null) {
                val effectiveLwd = activeResignation.effectiveLastWorkingDay
                val remainingDays = daysBetweenDates(today, effectiveLwd)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Current Status", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        StatusChip(
                            text = activeResignation.parsedStatus.label,
                            tone = resignationStatusTone(activeResignation.parsedStatus)
                        )
                    }
                    Text(
                        text = "Submitted: ${formatNoticeDateReadable(activeResignation.resignationDate)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "1-Month Notice Min LWD: ${formatNoticeDateReadable(activeResignation.minLastWorkingDay)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = if (activeResignation.parsedStatus == ResignationStatus.APPROVED) {
                            "Confirmed Last Working Day: ${formatNoticeDateReadable(effectiveLwd)}"
                        } else {
                            "Proposed Last Working Day: ${formatNoticeDateReadable(effectiveLwd)}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when {
                            remainingDays > 1L -> "$remainingDays days remaining in notice period"
                            remainingDays == 1L -> "1 day remaining in notice period"
                            remainingDays == 0L -> "Last working day is today"
                            else -> "Notice period completed"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    if (!activeResignation.managerComment.isNullOrBlank()) {
                        Text(
                            text = "HR Comment: ${activeResignation.managerComment}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (activeResignation.parsedStatus == ResignationStatus.PENDING) {
                        OutlinedButton(
                            onClick = { withdrawCandidate = activeResignation },
                            enabled = !isBusy,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusCrimson),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("withdraw_resignation_button")
                        ) {
                            Text("Withdraw Resignation")
                        }
                    }
                }
            } else {
                if (latestResignation != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Last request (${formatNoticeDateReadable(latestResignation.resignationDate)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        StatusChip(
                            text = latestResignation.parsedStatus.label,
                            tone = resignationStatusTone(latestResignation.parsedStatus)
                        )
                    }
                    if (!latestResignation.managerComment.isNullOrBlank()) {
                        Text(
                            text = "HR Note: ${latestResignation.managerComment}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedButton(
                    onClick = { showSubmitDialog = true },
                    enabled = !isBusy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusCrimson),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("submit_resignation_button")
                ) {
                    Icon(Icons.Outlined.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Submit Resignation", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showSubmitDialog) {
        SubmitResignationDialog(
            isBusy = isBusy,
            onDismiss = { showSubmitDialog = false },
            onSubmit = { lwd, reason, handover ->
                showSubmitDialog = false
                onSubmitResignation(lwd, reason, handover)
            }
        )
    }

    withdrawCandidate?.let { req ->
        AlertDialog(
            onDismissRequest = { withdrawCandidate = null },
            title = { Text("Withdraw Resignation?") },
            text = { Text("Are you sure you want to withdraw your resignation submitted on ${formatNoticeDateReadable(req.resignationDate)}?") },
            confirmButton = {
                Button(
                    onClick = {
                        withdrawCandidate = null
                        onWithdrawResignation(req.id)
                    }
                ) { Text("Confirm Withdraw") }
            },
            dismissButton = {
                TextButton(onClick = { withdrawCandidate = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubmitResignationDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (proposedLwd: String, reason: String, handoverNotes: String) -> Unit
) {
    val resignationDate = remember { todayDateKey() }
    val minLwd = remember(resignationDate) { addOneCalendarMonth(resignationDate) }
    val noticeDays = remember(resignationDate, minLwd) { daysBetweenDates(resignationDate, minLwd) }

    var proposedLwd by remember { mutableStateOf(minLwd) }
    var reason by remember { mutableStateOf("") }
    var handoverNotes by remember { mutableStateOf("") }
    var acknowledgedPolicy by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("Submit Resignation") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Mandatory 1-Month Notice Period",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Resignation Date: ${formatNoticeDateReadable(resignationDate)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Earliest Last Working Day: ${formatNoticeDateReadable(minLwd)} ($noticeDays days)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                OutlinedTextField(
                    value = proposedLwd,
                    onValueChange = {
                        proposedLwd = it.trim().take(10)
                        errorMessage = null
                    },
                    label = { Text("Proposed Last Working Day (YYYY-MM-DD) *") },
                    singleLine = true,
                    supportingText = { Text("Must be on or after $minLwd") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("resignation_lwd_input")
                )

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pick Last Working Day")
                }

                OutlinedTextField(
                    value = reason,
                    onValueChange = {
                        reason = it.take(500)
                        errorMessage = null
                    },
                    label = { Text("Reason for Resignation *") },
                    placeholder = { Text("Briefly explain your reason (min 5 characters)") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("resignation_reason_input")
                )

                OutlinedTextField(
                    value = handoverNotes,
                    onValueChange = { handoverNotes = it.take(500) },
                    label = { Text("Handover Plan (optional)") },
                    placeholder = { Text("Ongoing projects, files, or key contacts") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = acknowledgedPolicy,
                        onCheckedChange = {
                            acknowledgedPolicy = it
                            errorMessage = null
                        },
                        modifier = Modifier.testTag("resignation_policy_checkbox")
                    )
                    Text(
                        text = "I acknowledge the mandatory 1-month notice period policy.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = StatusCrimson),
                onClick = {
                    when {
                        !isValidDateKey(proposedLwd) ->
                            errorMessage = "Enter a valid date in YYYY-MM-DD format."
                        !isNoticePeriodSatisfied(resignationDate, proposedLwd) ->
                            errorMessage = "Last working day must be on or after $minLwd (1-month notice period)."
                        reason.trim().length < 5 ->
                            errorMessage = "Please enter a brief reason (at least 5 characters)."
                        !acknowledgedPolicy ->
                            errorMessage = "Please acknowledge the 1-month notice period policy."
                        else -> onSubmit(proposedLwd, reason.trim(), handoverNotes.trim())
                    }
                },
                modifier = Modifier.testTag("confirm_submit_resignation_button")
            ) { Text("Submit") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = millisToUtcDateKey(millis)
                            proposedLwd = picked
                            errorMessage = if (picked < minLwd) {
                                "Selected date is before the 1-month notice period end ($minLwd)."
                            } else null
                        }
                        showDatePicker = false
                    }
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
fun ResignationRequestCard(
    request: ResignationRequest,
    isBusy: Boolean,
    onApprove: () -> Unit,
    onDecline: () -> Unit
) {
    val today = remember { todayDateKey() }
    val effectiveLwd = request.effectiveLastWorkingDay
    val remainingDays = daysBetweenDates(today, effectiveLwd)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("resignation_card_${request.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${request.employeeName} (${request.employeeCode})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${request.designation} • ${request.department}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusChip(
                    text = request.parsedStatus.label,
                    tone = resignationStatusTone(request.parsedStatus)
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Submitted: ${formatNoticeDateReadable(request.resignationDate)} • Min LWD (1 mo): ${formatNoticeDateReadable(request.minLastWorkingDay)}",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        text = if (request.approvedLastWorkingDay.isNullOrBlank()) {
                            "Proposed LWD: ${formatNoticeDateReadable(effectiveLwd)}"
                        } else {
                            "Approved LWD: ${formatNoticeDateReadable(effectiveLwd)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (request.parsedStatus == ResignationStatus.PENDING || request.parsedStatus == ResignationStatus.APPROVED) {
                        Text(
                            text = if (remainingDays >= 0) "$remainingDays day(s) left in notice" else "Notice period ended",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            Text(text = request.reason, style = MaterialTheme.typography.bodyMedium)

            if (!request.handoverNotes.isNullOrBlank()) {
                Text(
                    text = "Handover: ${request.handoverNotes}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!request.managerComment.isNullOrBlank()) {
                Text(
                    text = "HR Comment: ${request.managerComment}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (request.parsedStatus == ResignationStatus.PENDING) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDecline,
                        enabled = !isBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusCrimson),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Decline")
                    }
                    Button(
                        onClick = onApprove,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Accept")
                    }
                }
            }
        }
    }
}

@Composable
fun ResignationReviewDialog(
    request: ResignationRequest,
    decision: ResignationStatus,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (approvedLastWorkingDay: String?, comment: String) -> Unit
) {
    val accepting = decision == ResignationStatus.APPROVED
    var approvedLwd by remember { mutableStateOf(request.proposedLastWorkingDay) }
    var comment by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (accepting) "Accept Resignation" else "Decline Resignation") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${request.employeeName} (${request.employeeCode}) • Submitted ${formatNoticeDateReadable(request.resignationDate)}",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (accepting) {
                    OutlinedTextField(
                        value = approvedLwd,
                        onValueChange = {
                            approvedLwd = it.trim().take(10)
                            errorMessage = null
                        },
                        label = { Text("Confirmed Last Working Day (YYYY-MM-DD)") },
                        supportingText = { Text("Min 1-month notice date: ${request.minLastWorkingDay}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it.take(500) },
                    label = { Text("HR comment (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (accepting) StatusEmerald else StatusCrimson
                ),
                onClick = {
                    if (accepting) {
                        when {
                            !isValidDateKey(approvedLwd) -> errorMessage = "Enter a valid YYYY-MM-DD date."
                            approvedLwd < request.minLastWorkingDay ->
                                errorMessage = "Date must be on or after ${request.minLastWorkingDay} (1-month notice rule)."
                            else -> onConfirm(approvedLwd, comment.trim())
                        }
                    } else {
                        onConfirm(null, comment.trim())
                    }
                }
            ) {
                Text(if (accepting) "Confirm Accept" else "Confirm Decline")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
