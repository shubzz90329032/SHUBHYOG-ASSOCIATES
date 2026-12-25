package com.example.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.SupervisorAccount
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CompanyConstants
import com.example.data.RegularisationRequest
import com.example.data.RegularisationStatus
import com.example.data.UserProfile
import com.example.data.WorkLocation
import com.example.ui.components.StatusChip
import com.example.ui.components.StatusTone
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.util.calculateHoursBetweenTimes
import com.example.util.parseDisplayTimeToDate
import com.example.util.todayDateKey
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun ReportingManagerPicker(
    candidates: List<UserProfile>,
    selectedManagerId: String?,
    onSelect: (id: String?, name: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val sortedCandidates = remember(candidates) {
        candidates.sortedWith(
            compareByDescending<UserProfile> { !it.isPreRegistered }
                .thenByDescending { it.hasAdminAccess }
                .thenBy { it.fullName.lowercase(Locale.ROOT) }
        )
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Reporting Manager (Approves Regularisation)",
            style = MaterialTheme.typography.labelMedium
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                FilterChip(
                    selected = selectedManagerId.isNullOrBlank(),
                    onClick = { onSelect(null, null) },
                    label = { Text("HR Admin (Default)") }
                )
            }
            items(sortedCandidates, key = { it.userId.ifBlank { it.id } }) { candidate ->
                val badge = when {
                    candidate.isPreRegistered -> " (Pre-added)"
                    candidate.hasAdminAccess -> " (Admin)"
                    else -> ""
                }
                FilterChip(
                    selected = selectedManagerId == candidate.userId,
                    onClick = { onSelect(candidate.userId, candidate.fullName) },
                    label = { Text("${candidate.fullName}$badge") }
                )
            }
        }
        val selected = sortedCandidates.firstOrNull { it.userId == selectedManagerId }
        if (selected != null && selected.isPreRegistered) {
            Text(
                text = "Note: This manager hasn't signed in yet. Once they sign in & merge, their direct reports link automatically.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
fun RegularisationRequestCard(
    request: RegularisationRequest,
    showEmployeeName: Boolean = false,
    canCancel: Boolean = false,
    onCancel: () -> Unit = {},
    reviewerActions: (@Composable () -> Unit)? = null
) {
    val tone = when (request.parsedStatus) {
        RegularisationStatus.APPROVED -> StatusTone.EMERALD
        RegularisationStatus.PENDING -> StatusTone.AMBER
        RegularisationStatus.REJECTED -> StatusTone.CRIMSON
        RegularisationStatus.CANCELLED -> StatusTone.SLATE
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (showEmployeeName) request.employeeName else "Regularisation • ${request.dateKey}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (showEmployeeName) {
                            "${request.dateKey} • ${request.department} • ${request.parsedLocation.label}"
                        } else {
                            request.parsedLocation.label
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusChip(text = request.parsedStatus.label.uppercase(Locale.US), tone = tone)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("REQUESTED IN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(request.requestedClockIn, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("REQUESTED OUT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(request.requestedClockOut ?: "Not set", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("APPROVER", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        request.reportingManagerName?.takeIf { it.isNotBlank() } ?: "HR Admin",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Text(
                text = request.reason,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (!request.managerComment.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    val reviewerLabel = request.reviewedByName?.takeIf { it.isNotBlank() } ?: "Manager"
                    Text(
                        text = "$reviewerLabel note: ${request.managerComment}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                    )
                }
            }

            if (canCancel) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onCancel) {
                        Icon(Icons.Outlined.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Withdraw")
                    }
                }
            }

            reviewerActions?.invoke()
        }
    }
}

@Composable
fun RegularisationApproveDeclineRow(
    isBusy: Boolean,
    onDecline: () -> Unit,
    onApprove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onDecline,
            enabled = !isBusy,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusCrimson),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
        ) {
            Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Decline")
        }
        Button(
            onClick = onApprove,
            enabled = !isBusy,
            colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
        ) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Approve")
        }
    }
}

@Composable
fun RegularisationReviewDialog(
    request: RegularisationRequest,
    decision: RegularisationStatus,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val approving = decision == RegularisationStatus.APPROVED
    var commentText by remember(request.id, decision) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (approving) "Approve Regularisation" else "Decline Regularisation") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val timeRange = if (!request.requestedClockOut.isNullOrBlank()) {
                    "${request.requestedClockIn} – ${request.requestedClockOut}"
                } else {
                    request.requestedClockIn
                }
                Text(
                    text = "${request.employeeName} • ${request.dateKey} ($timeRange, ${request.parsedLocation.label}).",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (approving) {
                    Text(
                        text = "Approving automatically marks attendance as Present with the requested times.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusEmerald
                    )
                }
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it.take(500) },
                    label = { Text("Manager comment (optional)") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = { onConfirm(commentText) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (approving) StatusEmerald else StatusCrimson
                )
            ) {
                Text(if (approving) "Confirm Approve" else "Confirm Decline")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegularisationRequestFormSheet(
    profile: UserProfile,
    initialDateKey: String = todayDateKey(),
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (dateKey: String, clockIn: String, clockOut: String?, location: WorkLocation, reason: String) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val today = remember { todayDateKey() }

    var dateKey by remember { mutableStateOf(initialDateKey.ifBlank { today }) }
    var clockIn by remember { mutableStateOf("10:00 AM") }
    var clockOut by remember { mutableStateOf("07:00 PM") }
    var selectedLocation by remember { mutableStateOf(WorkLocation.HEAD_OFFICE) }
    var reason by remember { mutableStateOf("") }
    var pickingDate by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val approverName = profile.reportingManagerName?.takeIf { it.isNotBlank() } ?: "HR Admin"

    fun showTimePicker(defaultHour: Int, defaultMin: Int, onPicked: (String) -> Unit) {
        TimePickerDialog(
            context,
            { _, hourOfDay, minute ->
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, hourOfDay)
                    set(Calendar.MINUTE, minute)
                }
                val fmt = SimpleDateFormat("hh:mm a", Locale.US)
                onPicked(fmt.format(cal.time))
            },
            defaultHour,
            defaultMin,
            false
        ).show()
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Attendance Regularisation",
                style = MaterialTheme.typography.headlineSmall
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SupervisorAccount,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Column {
                        Text(
                            text = "Approver: $approverName",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "Official shift: ${CompanyConstants.SHIFT_HOURS_LABEL} • Off: ${CompanyConstants.WEEKLY_OFF_LABEL}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { pickingDate = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("reg_date_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Date: $dateKey")
            }

            Text("Requested Login Time *", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showTimePicker(10, 0) { clockIn = it; validationError = null } },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(clockIn)
                }
                listOf("10:00 AM", "10:30 AM").forEach { preset ->
                    FilterChip(
                        selected = clockIn == preset,
                        onClick = { clockIn = preset; validationError = null },
                        label = { Text(preset) }
                    )
                }
            }

            Text("Requested Logout Time (Optional)", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showTimePicker(19, 0) { clockOut = it; validationError = null } },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(clockOut.ifBlank { "Set time" })
                }
                FilterChip(
                    selected = clockOut == "07:00 PM",
                    onClick = { clockOut = "07:00 PM"; validationError = null },
                    label = { Text("07:00 PM") }
                )
                FilterChip(
                    selected = clockOut.isBlank(),
                    onClick = { clockOut = ""; validationError = null },
                    label = { Text("Skip") }
                )
            }

            Text("Work Mode", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(WorkLocation.entries) { loc ->
                    FilterChip(
                        selected = selectedLocation == loc,
                        onClick = { selectedLocation = loc },
                        label = { Text(loc.label) }
                    )
                }
            }

            OutlinedTextField(
                value = reason,
                onValueChange = {
                    reason = it.take(500)
                    validationError = null
                },
                label = { Text("Reason for missed login / regularisation *") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reg_reason_input")
            )

            if (validationError != null) {
                Text(
                    text = validationError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    val cleanOut = clockOut.trim().takeIf { it.isNotEmpty() }
                    when {
                        dateKey > today -> validationError = "You cannot regularise a future date."
                        parseDisplayTimeToDate(dateKey, clockIn) == null -> validationError = "Pick a valid login time."
                        cleanOut != null && calculateHoursBetweenTimes(dateKey, clockIn, cleanOut) <= 0.0 ->
                            validationError = "Logout time must be later than login time."
                        reason.trim().length < 2 -> validationError = "Please explain why you missed login."
                        else -> onSubmit(dateKey, clockIn, cleanOut, selectedLocation, reason.trim())
                    }
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("submit_regularisation_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Submit for Approval")
            }
        }
    }

    if (pickingDate) {
        val initialMillis = remember(dateKey) {
            try {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(dateKey)?.time
            } catch (_: Exception) {
                null
            }
        }
        val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                        }
                        dateKey = fmt.format(Date(millis))
                        validationError = null
                    }
                    pickingDate = false
                }) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { pickingDate = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}
