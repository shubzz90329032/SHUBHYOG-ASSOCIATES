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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.AttendanceRecord
import com.example.data.CompanyConstants
import com.example.data.LeaveRequest
import com.example.data.LeaveStatus
import com.example.data.PaymentStatus
import com.example.data.Payslip
import com.example.data.UserProfile
import com.example.data.UserRole
import com.example.ui.HrAnalyticsSummary
import com.example.ui.components.DepartmentDonutChart
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusChip
import com.example.ui.components.StatusTone
import com.example.ui.components.WeeklyAttendanceBarChart
import com.example.ui.theme.BronzePrimary
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.util.currentPeriodKey
import com.example.util.currentPeriodLabel
import com.example.util.exportAndShareHrCsvReport
import com.example.util.formatCurrency
import java.util.Locale

@Composable
fun AdminAnalyticsScreen(
    summary: HrAnalyticsSummary,
    employees: List<UserProfile>,
    attendance: List<AttendanceRecord>,
    leaves: List<LeaveRequest>,
    onOpenApprovals: () -> Unit,
    onOpenTeam: () -> Unit,
    onExportFeedback: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "HR Analytics",
                        style = MaterialTheme.typography.headlineLarge
                    )
                    Text(
                        text = "Live productivity, attendance & approvals",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = {
                        exportAndShareHrCsvReport(context, employees, attendance, leaves)
                            .onSuccess { onExportFeedback("HR analytics CSV ready to share", false) }
                            .onFailure { e -> onExportFeedback(e.localizedMessage ?: "Failed to export CSV report", true) }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp).testTag("export_csv_report_button")
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("CSV")
                }
            }
        }

        // Top KPI Grid
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KpiMetricCard(
                    title = "Active Staff",
                    value = "${summary.activeEmployees}",
                    subtitle = "${summary.totalEmployees} total profiles",
                    icon = Icons.Outlined.Groups,
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricCard(
                    title = "Present Today",
                    value = "${summary.presentToday}",
                    subtitle = "${summary.attendanceRatePercent}% rate • ${summary.lateToday} late",
                    icon = Icons.Outlined.VerifiedUser,
                    accentColor = StatusEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KpiMetricCard(
                    title = "Productivity",
                    value = "${summary.productivityScore}%",
                    subtitle = String.format(Locale.US, "Avg %.1f hrs/shift", summary.avgHoursWorked),
                    icon = Icons.Outlined.TrendingUp,
                    accentColor = BronzePrimary,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricCard(
                    title = "Pending Leaves",
                    value = "${summary.pendingLeaves}",
                    subtitle = "${summary.approvedLeaves} approved",
                    icon = Icons.Outlined.PendingActions,
                    accentColor = Color(0xFF9E6211),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Weekly Attendance Bar Chart
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(
                        title = "7-Day Attendance Trend",
                        subtitle = "Unique daily check-ins across all sites"
                    )
                    WeeklyAttendanceBarChart(data = summary.weeklyPresentCounts)
                }
            }
        }

        // Department Breakdown Donut Chart
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        title = "Department Headcount",
                        subtitle = "Active workforce distribution"
                    )
                    DepartmentDonutChart(items = summary.departmentHeadcount)
                }
            }
        }

        // Quick Admin Actions
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onOpenApprovals,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Approvals (${summary.pendingLeaves})")
                }
                OutlinedButton(
                    onClick = onOpenTeam,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Manage Team")
                }
            }
        }
    }
}

@Composable
fun AdminApprovalsScreen(
    requests: List<LeaveRequest>,
    employees: List<UserProfile>,
    isBusy: Boolean,
    onReview: (LeaveRequest, LeaveStatus, String, UserProfile?) -> Unit,
    modifier: Modifier = Modifier
) {
    var filterStatus by remember { mutableStateOf<LeaveStatus?>(LeaveStatus.PENDING) }
    var activeReview by remember { mutableStateOf<Pair<LeaveRequest, LeaveStatus>?>(null) }
    var commentText by remember { mutableStateOf("") }

    val filtered = remember(requests, filterStatus) {
        if (filterStatus == null) requests else requests.filter { it.parsedStatus == filterStatus }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Manager Approvals",
                subtitle = "${requests.count { it.parsedStatus == LeaveStatus.PENDING }} pending review"
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = filterStatus == LeaveStatus.PENDING,
                        onClick = { filterStatus = LeaveStatus.PENDING },
                        label = { Text("Pending (${requests.count { it.parsedStatus == LeaveStatus.PENDING }})") }
                    )
                }
                item {
                    FilterChip(
                        selected = filterStatus == LeaveStatus.APPROVED,
                        onClick = { filterStatus = LeaveStatus.APPROVED },
                        label = { Text("Approved") }
                    )
                }
                item {
                    FilterChip(
                        selected = filterStatus == LeaveStatus.REJECTED,
                        onClick = { filterStatus = LeaveStatus.REJECTED },
                        label = { Text("Declined") }
                    )
                }
                item {
                    FilterChip(
                        selected = filterStatus == null,
                        onClick = { filterStatus = null },
                        label = { Text("All (${requests.size})") }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.EventBusy,
                    title = "No requests in this queue",
                    message = "When employees submit time-off requests, they appear here in real time for approval."
                )
            }
        } else {
            items(filtered, key = { it.id.ifBlank { it.userId + it.startDate } }) { req ->
                LeaveRequestCard(
                    request = req,
                    showEmployeeName = true,
                    adminActions = {
                        if (req.parsedStatus == LeaveStatus.PENDING) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        commentText = ""
                                        activeReview = req to LeaveStatus.REJECTED
                                    },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusCrimson),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Decline")
                                }
                                Button(
                                    onClick = {
                                        commentText = ""
                                        activeReview = req to LeaveStatus.APPROVED
                                    },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Approve")
                                }
                            }
                        }
                    }
                )
            }
        }
    }

    activeReview?.let { (req, decision) ->
        val empProfile = employees.firstOrNull { it.userId == req.userId }
        val approving = decision == LeaveStatus.APPROVED
        AlertDialog(
            onDismissRequest = { activeReview = null },
            title = { Text(if (approving) "Approve Time Off" else "Decline Time Off") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${req.employeeName} • ${req.daysCount} day(s) ${req.parsedType.label} (${req.startDate} to ${req.endDate}).",
                        style = MaterialTheme.typography.bodyMedium
                    )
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
                    onClick = {
                        activeReview = null
                        onReview(req, decision, commentText, empProfile)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (approving) StatusEmerald else StatusCrimson
                    )
                ) {
                    Text(if (approving) "Confirm Approve" else "Confirm Decline")
                }
            },
            dismissButton = {
                TextButton(onClick = { activeReview = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun AdminTeamAndPayrollScreen(
    currentAdminUid: String,
    employees: List<UserProfile>,
    allAttendance: List<AttendanceRecord>,
    allPayslips: List<Payslip>,
    isBusy: Boolean,
    onUpdateEmployee: (UserProfile, UserRole, String, String, String, Double, Long, Long, String) -> Unit,
    onPublishPayslip: (UserProfile, String, String, Double, Double, Double, Double, Long, Long, PaymentStatus, String, Payslip?) -> Unit,
    onExportFeedback: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var editingEmployee by remember { mutableStateOf<UserProfile?>(null) }
    var payslipTarget by remember { mutableStateOf<UserProfile?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        SecondaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Roster (${employees.size})") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Attendance") }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Payroll (${allPayslips.size})") }
            )
        }

        when (selectedTab) {
            0 -> {
                val filtered = remember(employees, searchQuery) {
                    val q = searchQuery.trim().lowercase(Locale.ROOT)
                    if (q.isEmpty()) employees else employees.filter {
                        it.fullName.lowercase(Locale.ROOT).contains(q) ||
                            it.department.lowercase(Locale.ROOT).contains(q) ||
                            it.employeeCode.lowercase(Locale.ROOT).contains(q)
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search name, department, or code…") },
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (filtered.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Groups,
                                title = "No team members found",
                                message = "Employees appear automatically when they sign in with Google."
                            )
                        }
                    } else {
                        items(filtered, key = { it.userId.ifBlank { it.id } }) { emp ->
                            EmployeeAdminCard(
                                employee = emp,
                                onEdit = { editingEmployee = emp },
                                onIssuePayslip = { payslipTarget = emp }
                            )
                        }
                    }
                }
            }
            1 -> AttendanceRecordsScreen(records = allAttendance, showEmployeeName = true)
            2 -> PayslipsScreen(
                payslips = allPayslips,
                title = "Issued Payslips",
                headerNote = "All issued payslips across Shubhyog Associates",
                onExportFeedback = onExportFeedback
            )
        }
    }

    editingEmployee?.let { emp ->
        val lockRole = emp.userId == currentAdminUid ||
            emp.email.equals(CompanyConstants.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)
        EditEmployeeDialog(
            employee = emp,
            roleLocked = lockRole,
            isBusy = isBusy,
            onDismiss = { editingEmployee = null },
            onSave = { role, dept, desig, code, salary, annBal, sickBal, status ->
                editingEmployee = null
                onUpdateEmployee(emp, role, dept, desig, code, salary, annBal, sickBal, status)
            }
        )
    }

    payslipTarget?.let { emp ->
        val monthKey = currentPeriodKey()
        val presentDays = allAttendance.count {
            it.userId == emp.userId && it.dateKey.startsWith(monthKey) && it.status != "ABSENT"
        }.toLong()
        PublishPayslipDialog(
            employee = emp,
            existingPayslips = allPayslips.filter { it.userId == emp.userId },
            suggestedPresentDays = presentDays,
            isBusy = isBusy,
            onDismiss = { payslipTarget = null },
            onPublish = { monthLabel, periodKey, basic, hra, allow, deduct, present, absent, status, notes, existingSlip ->
                payslipTarget = null
                onPublishPayslip(emp, monthLabel, periodKey, basic, hra, allow, deduct, present, absent, status, notes, existingSlip)
            }
        )
    }
}

@Composable
private fun EmployeeAdminCard(
    employee: UserProfile,
    onEdit: () -> Unit,
    onIssuePayslip: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = employee.fullName.take(2).uppercase(Locale.US),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(employee.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${employee.designation} • ${employee.department}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "${employee.employeeCode} • ${formatCurrency(employee.monthlySalary)}/mo",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                StatusChip(
                    text = if (employee.hasAdminAccess) "ADMIN" else "STAFF",
                    tone = if (employee.hasAdminAccess) StatusTone.BRONZE else StatusTone.NAVY
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit Role / Pay")
                }
                Button(
                    onClick = onIssuePayslip,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Outlined.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Payslip")
                }
            }
        }
    }
}

@Composable
private fun EditEmployeeDialog(
    employee: UserProfile,
    roleLocked: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (UserRole, String, String, String, Double, Long, Long, String) -> Unit
) {
    var role by remember { mutableStateOf(employee.parsedRole) }
    var department by remember { mutableStateOf(employee.department) }
    var designation by remember { mutableStateOf(employee.designation) }
    var code by remember { mutableStateOf(employee.employeeCode) }
    var salary by remember { mutableStateOf(employee.monthlySalary.toLong().toString()) }
    var annualBal by remember { mutableStateOf(employee.annualLeaveBalance.toString()) }
    var sickBal by remember { mutableStateOf(employee.sickLeaveBalance.toString()) }
    var activeStatus by remember { mutableStateOf(employee.activeStatus) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manage ${employee.fullName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (roleLocked) "Role (Protected Admin Account)" else "Role",
                    style = MaterialTheme.typography.labelMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UserRole.entries.forEach { r ->
                        FilterChip(
                            selected = role == r,
                            enabled = !roleLocked || r == UserRole.ADMIN,
                            onClick = { if (!roleLocked) role = r },
                            label = { Text(r.label) }
                        )
                    }
                }
                OutlinedTextField(value = code, onValueChange = { code = it.take(32); validationError = null }, label = { Text("Employee Code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = designation, onValueChange = { designation = it.take(80); validationError = null }, label = { Text("Designation") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Department", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(CompanyConstants.DEPARTMENTS) { dept ->
                        FilterChip(
                            selected = department == dept,
                            onClick = { department = dept },
                            label = { Text(dept) }
                        )
                    }
                }
                OutlinedTextField(
                    value = salary,
                    onValueChange = { salary = it.filter { c -> c.isDigit() || c == '.' }; validationError = null },
                    label = { Text("Monthly Gross Salary (INR)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = annualBal,
                        onValueChange = { annualBal = it.filter(Char::isDigit) },
                        label = { Text("Annual Leave") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sickBal,
                        onValueChange = { sickBal = it.filter(Char::isDigit) },
                        label = { Text("Sick Leave") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = activeStatus == "ACTIVE", onClick = { activeStatus = "ACTIVE" }, label = { Text("Active") })
                    FilterChip(selected = activeStatus == "INACTIVE", onClick = { activeStatus = "INACTIVE" }, label = { Text("Inactive") })
                }
                if (validationError != null) {
                    Text(validationError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = {
                    val parsedSalary = salary.toDoubleOrNull()
                    when {
                        code.trim().length < 2 -> validationError = "Employee code must be at least 2 characters."
                        designation.trim().isEmpty() -> validationError = "Designation is required."
                        parsedSalary == null || parsedSalary < 0.0 -> validationError = "Enter a valid non-negative salary."
                        else -> onSave(
                            role,
                            department,
                            designation,
                            code,
                            parsedSalary,
                            (annualBal.toLongOrNull() ?: 0L).coerceIn(0L, 365L),
                            (sickBal.toLongOrNull() ?: 0L).coerceIn(0L, 365L),
                            activeStatus
                        )
                    }
                }
            ) { Text("Save Changes") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun PublishPayslipDialog(
    employee: UserProfile,
    existingPayslips: List<Payslip>,
    suggestedPresentDays: Long,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onPublish: (String, String, Double, Double, Double, Double, Long, Long, PaymentStatus, String, Payslip?) -> Unit
) {
    val grossBase = employee.monthlySalary.coerceAtLeast(0.0)
    var periodMonth by remember { mutableStateOf(currentPeriodLabel()) }
    var periodKey by remember { mutableStateOf(currentPeriodKey()) }
    val matchingExisting = remember(existingPayslips, periodKey) {
        existingPayslips.firstOrNull { it.periodKey == periodKey }
    }
    var basic by remember(matchingExisting) {
        mutableStateOf((matchingExisting?.basicPay ?: (grossBase * 0.6)).toLong().toString())
    }
    var hra by remember(matchingExisting) {
        mutableStateOf((matchingExisting?.hra ?: (grossBase * 0.25)).toLong().toString())
    }
    var allowances by remember(matchingExisting) {
        mutableStateOf((matchingExisting?.allowances ?: (grossBase * 0.15)).toLong().toString())
    }
    var deductions by remember(matchingExisting) {
        mutableStateOf((matchingExisting?.deductions ?: (grossBase * 0.08)).toLong().toString())
    }
    var daysPresent by remember(matchingExisting) {
        mutableStateOf((matchingExisting?.daysPresent ?: suggestedPresentDays.coerceAtLeast(1L)).toString())
    }
    var daysAbsent by remember(matchingExisting) {
        mutableStateOf((matchingExisting?.daysAbsent ?: 0L).toString())
    }
    var paymentStatus by remember(matchingExisting) {
        mutableStateOf(matchingExisting?.parsedPaymentStatus ?: PaymentStatus.PAID)
    }
    var notes by remember(matchingExisting) {
        mutableStateOf(matchingExisting?.notes.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val netPreview = ((basic.toDoubleOrNull() ?: 0.0) +
        (hra.toDoubleOrNull() ?: 0.0) +
        (allowances.toDoubleOrNull() ?: 0.0) -
        (deductions.toDoubleOrNull() ?: 0.0)).coerceAtLeast(0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(if (matchingExisting != null) "Update Payslip" else "Publish Payslip")
                Text(employee.fullName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (matchingExisting != null) {
                    Text(
                        text = "Editing existing payslip for $periodKey.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = periodMonth, onValueChange = { periodMonth = it.take(40); validationError = null }, label = { Text("Month Label") }, singleLine = true, modifier = Modifier.weight(1.3f))
                    OutlinedTextField(value = periodKey, onValueChange = { periodKey = it.take(7); validationError = null }, label = { Text("YYYY-MM") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = basic, onValueChange = { basic = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Basic") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = hra, onValueChange = { hra = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("HRA") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = allowances, onValueChange = { allowances = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Allowances") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = deductions, onValueChange = { deductions = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Deductions") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = daysPresent, onValueChange = { daysPresent = it.filter(Char::isDigit) }, label = { Text("Present Days") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = daysAbsent, onValueChange = { daysAbsent = it.filter(Char::isDigit) }, label = { Text("Absent Days") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentStatus.entries.forEach { st ->
                        FilterChip(selected = paymentStatus == st, onClick = { paymentStatus = st }, label = { Text(st.label) })
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it.take(500) }, label = { Text("Payroll remarks (optional)") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                Text(
                    text = "Net Payable: ${formatCurrency(netPreview)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = StatusEmerald
                )
                if (validationError != null) {
                    Text(validationError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = {
                    val pres = daysPresent.toLongOrNull() ?: -1L
                    val abs = daysAbsent.toLongOrNull() ?: -1L
                    when {
                        periodMonth.trim().length < 3 -> validationError = "Enter a valid month label (e.g., December 2026)."
                        !periodKey.matches(Regex("^\\d{4}-\\d{2}$")) -> validationError = "Period key must match YYYY-MM (e.g., 2026-12)."
                        pres !in 0L..31L -> validationError = "Present days must be between 0 and 31."
                        abs !in 0L..31L -> validationError = "Absent days must be between 0 and 31."
                        else -> onPublish(
                            periodMonth.trim(),
                            periodKey,
                            (basic.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                            (hra.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                            (allowances.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                            (deductions.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                            pres,
                            abs,
                            paymentStatus,
                            notes,
                            matchingExisting
                        )
                    }
                }
            ) { Text(if (matchingExisting != null) "Update & Notify" else "Publish & Notify") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
