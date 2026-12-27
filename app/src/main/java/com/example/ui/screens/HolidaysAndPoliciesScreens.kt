package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.ExitToApp
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.FreeBreakfast
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AttendanceRecord
import com.example.data.CompanyConstants
import com.example.data.Holiday
import com.example.data.HolidayType
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusChip
import com.example.ui.components.StatusTone
import com.example.ui.theme.BronzeLight
import com.example.ui.theme.BronzePrimary
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.util.formatNoticeDateReadable
import com.example.util.isValidDateKey
import com.example.util.todayDateKey
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HolidaysScreen(
    holidays: List<Holiday>,
    isAdmin: Boolean,
    isBusy: Boolean,
    onSaveHoliday: (Holiday?, String, String, HolidayType, String) -> Unit,
    onDeleteHoliday: (Holiday) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val todayKey = remember { todayDateKey() }
    val upcoming = remember(holidays, todayKey) { holidays.filter { it.dateKey >= todayKey } }
    val past = remember(holidays, todayKey) { holidays.filter { it.dateKey < todayKey }.sortedByDescending { it.dateKey } }

    var showEditor by remember { mutableStateOf(false) }
    var editingHoliday by remember { mutableStateOf<Holiday?>(null) }
    var deleteCandidate by remember { mutableStateOf<Holiday?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("holidays_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text("Festival & Holidays", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (isAdmin) "Tap + to add or edit holidays anytime" else "Official Shubhyog Associates calendar",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (isAdmin) {
                ExtendedFloatingActionButton(
                    onClick = {
                        editingHoliday = null
                        showEditor = true
                    },
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text("Add Holiday") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_holiday_fab")
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Weekly off notice banner
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(BronzePrimary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.EventAvailable, contentDescription = null, tint = BronzePrimary)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Weekly Off: ${CompanyConstants.WEEKLY_OFF_LABEL}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Office Hours: ${CompanyConstants.SHIFT_HOURS_LABEL} • ${upcoming.size} upcoming holiday${if (upcoming.size == 1) "" else "s"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (holidays.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Celebration,
                        title = "No holidays added yet",
                        message = if (isAdmin) {
                            "Tap \"Add Holiday\" to publish festival or company holidays (e.g., Diwali, Gudi Padwa, Independence Day). Employees see them instantly."
                        } else {
                            "HR Admin hasn't published festival holidays yet. Check back soon."
                        }
                    )
                }
            } else {
                if (upcoming.isNotEmpty()) {
                    item {
                        Text(
                            text = "Upcoming Holidays (${upcoming.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(upcoming, key = { it.id }) { holiday ->
                        HolidayItemCard(
                            holiday = holiday,
                            isUpcoming = true,
                            isToday = holiday.dateKey == todayKey,
                            isAdmin = isAdmin,
                            onEdit = {
                                editingHoliday = holiday
                                showEditor = true
                            },
                            onDelete = { deleteCandidate = holiday }
                        )
                    }
                }
                if (past.isNotEmpty()) {
                    item {
                        Text(
                            text = "Past Holidays (${past.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    items(past, key = { it.id }) { holiday ->
                        HolidayItemCard(
                            holiday = holiday,
                            isUpcoming = false,
                            isToday = false,
                            isAdmin = isAdmin,
                            onEdit = {
                                editingHoliday = holiday
                                showEditor = true
                            },
                            onDelete = { deleteCandidate = holiday }
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        HolidayEditorDialog(
            existing = editingHoliday,
            isBusy = isBusy,
            onDismiss = { showEditor = false },
            onSave = { name, dateKey, type, desc ->
                showEditor = false
                onSaveHoliday(editingHoliday, name, dateKey, type, desc)
            }
        )
    }

    deleteCandidate?.let { candidate ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Remove Holiday?") },
            text = { Text("Delete \"${candidate.name}\" (${formatNoticeDateReadable(candidate.dateKey)}) from the company holiday calendar?") },
            confirmButton = {
                Button(
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusCrimson),
                    onClick = {
                        deleteCandidate = null
                        onDeleteHoliday(candidate)
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun HolidayItemCard(
    holiday: Holiday,
    isUpcoming: Boolean,
    isToday: Boolean,
    isAdmin: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val (monthLabel, dayLabel, weekdayLabel) = remember(holiday.dateKey) {
        extractDateBadgeParts(holiday.dateKey)
    }
    val typeTone = when (holiday.parsedType) {
        HolidayType.FESTIVAL -> StatusTone.BRONZE
        HolidayType.NATIONAL -> StatusTone.NAVY
        HolidayType.COMPANY -> StatusTone.EMERALD
        HolidayType.RESTRICTED -> StatusTone.SLATE
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("holiday_card_${holiday.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isToday) {
                StatusEmerald.copy(alpha = 0.08f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (isToday) 1.5.dp else 1.dp,
            color = if (isToday) StatusEmerald else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isUpcoming) NavyDeep else MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = monthLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUpcoming) BronzeLight else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = dayLabel,
                        style = MaterialTheme.typography.titleLarge,
                        color = if (isUpcoming) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = holiday.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isUpcoming) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isToday) {
                        StatusChip(text = "TODAY", tone = StatusTone.EMERALD)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "$weekdayLabel • ${formatNoticeDateReadable(holiday.dateKey)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StatusChip(text = holiday.parsedType.label.uppercase(Locale.US), tone = typeTone)
                }
                if (!holiday.description.isNullOrBlank()) {
                    Text(
                        text = holiday.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isAdmin) {
                Row {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("edit_holiday_${holiday.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit holiday",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_holiday_${holiday.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete holiday",
                            tint = StatusCrimson,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HolidayEditorDialog(
    existing: Holiday?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, HolidayType, String) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var dateKey by remember { mutableStateOf(existing?.dateKey?.ifBlank { todayDateKey() } ?: todayDateKey()) }
    var selectedType by remember { mutableStateOf(existing?.parsedType ?: HolidayType.FESTIVAL) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Festival / Holiday" else "Edit Holiday") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80); errorMsg = null },
                    label = { Text("Festival / Holiday Name *") },
                    placeholder = { Text("e.g., Diwali, Gudi Padwa, Holi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("holiday_name_input")
                )

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("holiday_date_picker_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Date: ${formatNoticeDateReadable(dateKey)}")
                }

                Text("Holiday Type", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(HolidayType.entries) { hType ->
                        FilterChip(
                            selected = selectedType == hType,
                            onClick = { selectedType = hType },
                            label = { Text(hType.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(300) },
                    label = { Text("Note / Greeting (Optional)") },
                    placeholder = { Text("e.g., Office closed on account of Diwali") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                modifier = Modifier.testTag("save_holiday_button"),
                onClick = {
                    val cleanName = name.trim()
                    when {
                        cleanName.length < 2 -> errorMsg = "Enter a valid holiday name (at least 2 characters)."
                        !isValidDateKey(dateKey) -> errorMsg = "Select a valid date."
                        else -> onSave(cleanName, dateKey, selectedType, description.trim())
                    }
                }
            ) {
                Text(if (existing == null) "Publish Holiday" else "Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val initialMillis = remember(dateKey) {
            runCatching {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(dateKey)?.time
            }.getOrNull() ?: System.currentTimeMillis()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }.format(Date(millis))
                        }
                        showDatePicker = false
                    }
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HrPoliciesScreen(
    myAttendance: List<AttendanceRecord>,
    upcomingHolidayCount: Int,
    onOpenHolidays: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val monthPrefix = remember { todayDateKey().take(7) }
    val lateThisMonth = remember(myAttendance, monthPrefix) {
        myAttendance.count { it.dateKey.startsWith(monthPrefix) && it.status == "LATE" }
    }
    val lateLimit = CompanyConstants.MAX_LATE_DAYS_PER_MONTH
    val lateTone = when {
        lateThisMonth >= lateLimit -> StatusTone.CRIMSON
        lateThisMonth == lateLimit - 1 -> StatusTone.AMBER
        else -> StatusTone.EMERALD
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("hr_policies_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text("HR Policies", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Shubhyog Associates official workplace guidelines",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Header Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(listOf(NavyDeep, NavyElevated)))
                            .padding(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "SHUBHYOG ASSOCIATES",
                                style = MaterialTheme.typography.labelSmall,
                                color = BronzeLight,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Employee Handbook & Rules",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Shift: ${CompanyConstants.SHIFT_HOURS_LABEL} • Weekly Off: ${CompanyConstants.WEEKLY_OFF_LABEL}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            // 1. Late Coming Policy (with live monthly counter)
            item {
                PolicySectionCard(
                    icon = Icons.Outlined.WarningAmber,
                    accent = if (lateThisMonth >= lateLimit) StatusCrimson else BronzePrimary,
                    title = "Late Coming Policy",
                    badgeText = "$lateThisMonth / $lateLimit THIS MONTH",
                    badgeTone = lateTone,
                    bullets = listOf(
                        "Official reporting time is 10:00 AM sharp (shift: ${CompanyConstants.SHIFT_HOURS_LABEL}).",
                        "Any clock-in after 10:00 AM is recorded as a Late Arrival.",
                        "Maximum $lateLimit late arrivals are permitted in a calendar month.",
                        "Exceeding $lateLimit late arrivals in a month may result in a half-day / leave deduction as per HR policy."
                    )
                )
            }

            // 2. Break Policy (Tea Breaks + Lunch Break)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(BronzePrimary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.Coffee, contentDescription = null, tint = BronzePrimary)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Daily Break Policy", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Total 60 minutes daily (2 Tea + 1 Lunch)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        BreakScheduleRow(
                            icon = Icons.Outlined.FreeBreakfast,
                            title = "1st Tea Break",
                            time = CompanyConstants.TEA_BREAK_1_TIME,
                            duration = "${CompanyConstants.TEA_BREAK_DURATION_MIN} mins"
                        )
                        BreakScheduleRow(
                            icon = Icons.Outlined.Restaurant,
                            title = "Lunch Break",
                            time = CompanyConstants.LUNCH_BREAK_TIME,
                            duration = "${CompanyConstants.LUNCH_BREAK_DURATION_MIN} mins"
                        )
                        BreakScheduleRow(
                            icon = Icons.Outlined.Coffee,
                            title = "2nd Tea Break",
                            time = CompanyConstants.TEA_BREAK_2_TIME,
                            duration = "${CompanyConstants.TEA_BREAK_DURATION_MIN} mins"
                        )
                    }
                }
            }

            // 3. Attendance Regularisation Policy
            item {
                PolicySectionCard(
                    icon = Icons.Outlined.FactCheck,
                    accent = MaterialTheme.colorScheme.primary,
                    title = "Attendance Regularisation Deadline",
                    badgeText = "BEFORE 1:00 PM",
                    badgeTone = StatusTone.NAVY,
                    bullets = listOf(
                        "Regularisation requests for missed clock-in, clock-out, or site visits must be submitted ${CompanyConstants.REGULARISATION_CUTOFF_LABEL.lowercase(Locale.US)}.",
                        "Requests must be approved by your assigned Reporting Manager or HR Admin.",
                        "Requests raised after 1:00 PM on the last working day may be held over or excluded from that month's payroll processing."
                    )
                )
            }

            // 4. Resignation & 1-Month Notice Period Policy
            item {
                PolicySectionCard(
                    icon = Icons.Outlined.ExitToApp,
                    accent = StatusCrimson,
                    title = "Resignation & Notice Period",
                    badgeText = "1 MONTH MANDATORY",
                    badgeTone = StatusTone.CRIMSON,
                    bullets = listOf(
                        "Employees resigning from Shubhyog Associates must serve a mandatory 1 calendar month notice period from the resignation submission date.",
                        "The app and database enforce this automatically — a last working day earlier than 1 month cannot be selected.",
                        "During the notice period, regular attendance, break rules, and proper project handover must be completed.",
                        "You may withdraw a resignation request only while it is still Pending HR Review."
                    )
                )
            }

            // 5. Office Hours & Weekly Off
            item {
                PolicySectionCard(
                    icon = Icons.Outlined.AccessTime,
                    accent = StatusEmerald,
                    title = "Working Hours & Weekly Off",
                    badgeText = "9 HRS SHIFT",
                    badgeTone = StatusTone.EMERALD,
                    bullets = listOf(
                        "Standard office working hours are ${CompanyConstants.SHIFT_HOURS_LABEL} (${CompanyConstants.SHIFT_DURATION_HOURS.toInt()} hours including scheduled breaks).",
                        "Weekly off is observed on ${CompanyConstants.WEEKLY_OFF_LABEL}.",
                        "Daily attendance clock-in requires being inside the configured 200 m office geofence radius (unless on approved Site Visit)."
                    )
                )
            }

            // 6. Jump to Festival & Company Holidays
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Outlined.Celebration, contentDescription = null, tint = BronzePrimary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Festival & Company Holidays", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "$upcomingHolidayCount upcoming holiday${if (upcomingHolidayCount == 1) "" else "s"} published by HR",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenHolidays,
                            modifier = Modifier.height(48.dp).testTag("policy_open_holidays_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("View")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PolicySectionCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    badgeText: String,
    badgeTone: StatusTone,
    bullets: List<String>
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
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
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent)
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
            }
            StatusChip(text = badgeText, tone = badgeTone)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            bullets.forEach { line ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 7.dp)
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun BreakScheduleRow(
    icon: ImageVector,
    title: String,
    time: String,
    duration: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = BronzePrimary, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    Text(time, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            StatusChip(text = duration.uppercase(Locale.US), tone = StatusTone.BRONZE)
        }
    }
}

private fun extractDateBadgeParts(dateKey: String): Triple<String, String, String> {
    return runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val parsed = parser.parse(dateKey) ?: return Triple("—", "—", "")
        val tz = TimeZone.getTimeZone("UTC")
        val mon = SimpleDateFormat("MMM", Locale.US).apply { timeZone = tz }.format(parsed).uppercase(Locale.US)
        val day = SimpleDateFormat("dd", Locale.US).apply { timeZone = tz }.format(parsed)
        val wk = SimpleDateFormat("EEEE", Locale.US).apply { timeZone = tz }.format(parsed)
        Triple(mon, day, wk)
    }.getOrDefault(Triple("—", "—", ""))
}
