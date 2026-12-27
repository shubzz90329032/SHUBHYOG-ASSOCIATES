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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.PersonAdd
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
import androidx.compose.material3.Surface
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
import com.example.data.DocumentCategory
import com.example.data.EmployeeDocument
import com.example.data.Holiday
import com.example.data.LeaveRequest
import com.example.data.LeaveStatus
import com.example.data.OfficeLocationConfig
import com.example.data.PaymentStatus
import com.example.data.Payslip
import com.example.data.RegularisationRequest
import com.example.data.RegularisationStatus
import com.example.data.ResignationRequest
import com.example.data.ResignationStatus
import com.example.data.UserProfile
import com.example.data.UserRole
import com.example.ui.HrAnalyticsSummary
import com.example.ui.components.AdminShareAppCard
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
import com.example.util.calculateMonthlyPayrollSync
import com.example.util.exportAndShareHrCsvReport
import com.example.util.formatCurrency
import java.util.Locale

@Composable
fun AdminAnalyticsScreen(
    summary: HrAnalyticsSummary,
    employees: List<UserProfile>,
    attendance: List<AttendanceRecord>,
    leaves: List<LeaveRequest>,
    officeLocation: OfficeLocationConfig? = null,
    upcomingHolidayCount: Int = 0,
    onOpenApprovals: () -> Unit,
    onOpenTeam: () -> Unit,
    onOpenOfficeSettings: () -> Unit = {},
    onOpenHolidays: () -> Unit = {},
    onOpenHrPolicies: () -> Unit = {},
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

        // Office 200m Geofence Setup Card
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
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = if (officeLocation?.isConfigured == true && officeLocation.enforceGeofence) {
                            StatusEmerald
                        } else BronzePrimary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (officeLocation?.isConfigured == true) {
                                "${officeLocation.officeName} (${officeLocation.radiusMeters.toInt()} m)"
                            } else {
                                "Office Attendance Circle (200 m)"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = when {
                                officeLocation == null || !officeLocation.isConfigured ->
                                    "Tap Set Up to pin your office address so staff can only clock in within 200 m."
                                !officeLocation.enforceGeofence ->
                                    "Geofence currently paused • ${officeLocation.officeAddress.ifBlank { "Coordinates saved" }}"
                                else ->
                                    officeLocation.officeAddress.ifBlank {
                                        String.format(Locale.US, "%.5f, %.5f", officeLocation.latitude, officeLocation.longitude)
                                    }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenOfficeSettings,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp).testTag("admin_office_geofence_button")
                    ) {
                        Text(if (officeLocation?.isConfigured == true) "Edit" else "Set Up")
                    }
                }
            }
        }

        // Quick Admin Actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onOpenHrPolicies,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("admin_hr_policies_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("HR Policies")
                    }
                    OutlinedButton(
                        onClick = onOpenHolidays,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("admin_manage_holidays_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Holidays ($upcomingHolidayCount)")
                    }
                }
            }
        }

        // Direct APK & Invite Link Sharing Card (Bluetooth, Quick Share, WhatsApp, etc.)
        item {
            AdminShareAppCard(onFeedback = onExportFeedback)
        }
    }
}

@Composable
fun AdminApprovalsScreen(
    requests: List<LeaveRequest>,
    regularisations: List<RegularisationRequest>,
    resignations: List<ResignationRequest> = emptyList(),
    employees: List<UserProfile>,
    isBusy: Boolean,
    onReview: (LeaveRequest, LeaveStatus, String, UserProfile?) -> Unit,
    onReviewRegularisation: (RegularisationRequest, RegularisationStatus, String) -> Unit,
    onReviewResignation: (ResignationRequest, ResignationStatus, String?, String) -> Unit = { _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var filterStatus by remember { mutableStateOf<LeaveStatus?>(LeaveStatus.PENDING) }
    var regFilterStatus by remember { mutableStateOf<RegularisationStatus?>(RegularisationStatus.PENDING) }
    var resignFilterStatus by remember { mutableStateOf<ResignationStatus?>(ResignationStatus.PENDING) }
    var activeReview by remember { mutableStateOf<Pair<LeaveRequest, LeaveStatus>?>(null) }
    var activeRegReview by remember { mutableStateOf<Pair<RegularisationRequest, RegularisationStatus>?>(null) }
    var activeResignReview by remember { mutableStateOf<Pair<ResignationRequest, ResignationStatus>?>(null) }
    var commentText by remember { mutableStateOf("") }

    val pendingLeavesCount = requests.count { it.parsedStatus == LeaveStatus.PENDING }
    val pendingRegCount = regularisations.count { it.parsedStatus == RegularisationStatus.PENDING }
    val pendingResignCount = resignations.count { it.parsedStatus == ResignationStatus.PENDING }

    val filtered = remember(requests, filterStatus) {
        if (filterStatus == null) requests else requests.filter { it.parsedStatus == filterStatus }
    }
    val filteredRegs = remember(regularisations, regFilterStatus) {
        if (regFilterStatus == null) regularisations else regularisations.filter { it.parsedStatus == regFilterStatus }
    }
    val filteredResigns = remember(resignations, resignFilterStatus) {
        if (resignFilterStatus == null) resignations else resignations.filter { it.parsedStatus == resignFilterStatus }
    }

    Column(modifier = modifier.fillMaxSize()) {
        SecondaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Leaves ($pendingLeavesCount)", maxLines = 1) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Regularise ($pendingRegCount)", maxLines = 1) }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Resign ($pendingResignCount)", maxLines = 1) },
                modifier = Modifier.testTag("admin_tab_resignations")
            )
        }

        if (selectedTab == 2) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SectionHeader(
                        title = "Resignation Requests",
                        subtitle = "$pendingResignCount pending • 1-month mandatory notice period"
                    )
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = resignFilterStatus == ResignationStatus.PENDING,
                                onClick = { resignFilterStatus = ResignationStatus.PENDING },
                                label = { Text("Pending ($pendingResignCount)") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = resignFilterStatus == ResignationStatus.APPROVED,
                                onClick = { resignFilterStatus = ResignationStatus.APPROVED },
                                label = { Text("Accepted") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = resignFilterStatus == ResignationStatus.REJECTED,
                                onClick = { resignFilterStatus = ResignationStatus.REJECTED },
                                label = { Text("Declined") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = resignFilterStatus == null,
                                onClick = { resignFilterStatus = null },
                                label = { Text("All (${resignations.size})") }
                            )
                        }
                    }
                }
                if (filteredResigns.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.PendingActions,
                            title = "No resignation requests",
                            message = "Employee resignation submissions with their 1-month notice period dates appear here for HR review."
                        )
                    }
                } else {
                    items(filteredResigns, key = { it.id.ifBlank { it.userId + it.resignationDate } }) { req ->
                        ResignationRequestCard(
                            request = req,
                            isBusy = isBusy,
                            onApprove = { activeResignReview = req to ResignationStatus.APPROVED },
                            onDecline = { activeResignReview = req to ResignationStatus.REJECTED }
                        )
                    }
                }
            }
        } else if (selectedTab == 1) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SectionHeader(
                        title = "Regularisation Approvals",
                        subtitle = "$pendingRegCount pending review"
                    )
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = regFilterStatus == RegularisationStatus.PENDING,
                                onClick = { regFilterStatus = RegularisationStatus.PENDING },
                                label = { Text("Pending ($pendingRegCount)") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = regFilterStatus == RegularisationStatus.APPROVED,
                                onClick = { regFilterStatus = RegularisationStatus.APPROVED },
                                label = { Text("Approved") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = regFilterStatus == RegularisationStatus.REJECTED,
                                onClick = { regFilterStatus = RegularisationStatus.REJECTED },
                                label = { Text("Declined") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = regFilterStatus == null,
                                onClick = { regFilterStatus = null },
                                label = { Text("All (${regularisations.size})") }
                            )
                        }
                    }
                }
                if (filteredRegs.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.PendingActions,
                            title = "No regularisation requests",
                            message = "When employees miss login and submit a regularisation request, it appears here for approval."
                        )
                    }
                } else {
                    items(filteredRegs, key = { it.id.ifBlank { it.userId + it.dateKey } }) { req ->
                        RegularisationRequestCard(
                            request = req,
                            showEmployeeName = true,
                            reviewerActions = {
                                if (req.parsedStatus == RegularisationStatus.PENDING) {
                                    RegularisationApproveDeclineRow(
                                        isBusy = isBusy,
                                        onDecline = { activeRegReview = req to RegularisationStatus.REJECTED },
                                        onApprove = { activeRegReview = req to RegularisationStatus.APPROVED }
                                    )
                                }
                            }
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SectionHeader(
                        title = "Manager Approvals",
                        subtitle = "$pendingLeavesCount pending review"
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

    activeRegReview?.let { (req, decision) ->
        RegularisationReviewDialog(
            request = req,
            decision = decision,
            isBusy = isBusy,
            onDismiss = { activeRegReview = null },
            onConfirm = { comment ->
                activeRegReview = null
                onReviewRegularisation(req, decision, comment)
            }
        )
    }

    activeResignReview?.let { (req, decision) ->
        ResignationReviewDialog(
            request = req,
            decision = decision,
            isBusy = isBusy,
            onDismiss = { activeResignReview = null },
            onConfirm = { approvedLwd, comment ->
                activeResignReview = null
                onReviewResignation(req, decision, approvedLwd, comment)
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
    allDocuments: List<EmployeeDocument> = emptyList(),
    holidays: List<Holiday> = emptyList(),
    isBusy: Boolean,
    onCreateEmployee: (
        fullName: String,
        email: String,
        employeeCode: String,
        role: UserRole,
        department: String,
        designation: String,
        phone: String,
        address: String,
        emergencyContact: String,
        joinDate: String,
        monthlySalary: Double,
        annualLeaveBalance: Long,
        sickLeaveBalance: Long,
        activeStatus: String,
        reportingManagerId: String?,
        reportingManagerName: String?
    ) -> Unit,
    onUpdateEmployee: (
        UserProfile,
        String,
        String,
        String,
        String,
        String,
        UserRole,
        String,
        String,
        String,
        Double,
        Long,
        Long,
        String,
        String?,
        String?
    ) -> Unit,
    onDeletePreAddedEmployee: (UserProfile) -> Unit,
    onLinkPreAddedEmployee: (UserProfile, UserProfile) -> Unit,
    onPublishPayslip: (UserProfile, String, String, Double, Double, Double, Double, Long, Long, PaymentStatus, String, Payslip?) -> Unit,
    onUploadDocument: (String, String, DocumentCategory, String, String, String, ByteArray, String) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onDeleteDocument: (EmployeeDocument) -> Unit = {},
    onDownloadDocument: (EmployeeDocument) -> Unit = {},
    onShareDocument: (EmployeeDocument) -> Unit = {},
    onExportFeedback: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showUploadDocDialog by remember { mutableStateOf(false) }
    var deleteDocCandidate by remember { mutableStateOf<EmployeeDocument?>(null) }
    var editingEmployee by remember { mutableStateOf<UserProfile?>(null) }
    var deleteCandidate by remember { mutableStateOf<UserProfile?>(null) }
    var payslipTarget by remember { mutableStateOf<UserProfile?>(null) }

    val realUsersByEmail = remember(employees) {
        employees.filter { !it.isPreRegistered && it.email.isNotBlank() }
            .associateBy { it.email.trim().lowercase(Locale.ROOT) }
    }

    Column(modifier = modifier.fillMaxSize()) {
        SecondaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Roster (${employees.size})", maxLines = 1) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Attendance", maxLines = 1) }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Payroll (${allPayslips.size})", maxLines = 1) }
            )
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                text = { Text("Docs (${allDocuments.size})", maxLines = 1) },
                modifier = Modifier.testTag("admin_tab_documents")
            )
        }

        when (selectedTab) {
            0 -> {
                val filtered = remember(employees, searchQuery) {
                    val q = searchQuery.trim().lowercase(Locale.ROOT)
                    if (q.isEmpty()) employees else employees.filter {
                        it.fullName.lowercase(Locale.ROOT).contains(q) ||
                            it.email.lowercase(Locale.ROOT).contains(q) ||
                            it.phone.lowercase(Locale.ROOT).contains(q) ||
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
                        Button(
                            onClick = { showAddDialog = true },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("add_employee_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Add Employee", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search name, email, phone, dept, or code…") },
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
                                message = "Tap Add Employee above to enter staff data yourself, or employees appear automatically after signing in."
                            )
                        }
                    } else {
                        items(filtered, key = { it.userId.ifBlank { it.id } }) { emp ->
                            val matchingSignedIn = if (emp.isPreRegistered) {
                                realUsersByEmail[emp.email.trim().lowercase(Locale.ROOT)]
                            } else null
                            EmployeeAdminCard(
                                employee = emp,
                                matchingSignedInUser = matchingSignedIn,
                                onEdit = { editingEmployee = emp },
                                onIssuePayslip = { payslipTarget = emp },
                                onLinkAccount = { real -> onLinkPreAddedEmployee(emp, real) },
                                onDeletePreAdded = { deleteCandidate = emp }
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
            3 -> DocumentsListContent(
                documents = allDocuments,
                title = "Employee Documents",
                subtitle = "Upload salary slips, offer letters, appointment letters & policies",
                isAdminView = true,
                isBusy = isBusy,
                onDownload = onDownloadDocument,
                onShare = onShareDocument,
                onUploadClick = { showUploadDocDialog = true },
                onDeleteClick = { doc -> deleteDocCandidate = doc }
            )
        }
    }

    if (showUploadDocDialog) {
        UploadDocumentDialog(
            employees = employees,
            isBusy = isBusy,
            onDismiss = { showUploadDocDialog = false },
            onUpload = { targetUid, targetName, category, title, fileName, mimeType, bytes, notes ->
                showUploadDocDialog = false
                onUploadDocument(targetUid, targetName, category, title, fileName, mimeType, bytes, notes)
            }
        )
    }

    deleteDocCandidate?.let { doc ->
        AlertDialog(
            onDismissRequest = { deleteDocCandidate = null },
            title = { Text("Delete Document?") },
            text = { Text("Remove \"${doc.title}\" (${doc.employeeName}) permanently? Employees will no longer be able to download it.") },
            confirmButton = {
                Button(
                    onClick = {
                        deleteDocCandidate = null
                        onDeleteDocument(doc)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteDocCandidate = null }) { Text("Cancel") }
            }
        )
    }

    if (showAddDialog) {
        val suggestedCode = remember(employees.size) {
            "SA-${1001 + employees.size}"
        }
        val activeCandidates = remember(employees) {
            employees.filter { it.activeStatus == "ACTIVE" }
        }
        AddEmployeeDialog(
            suggestedEmployeeCode = suggestedCode,
            managerCandidates = activeCandidates,
            isBusy = isBusy,
            onDismiss = { showAddDialog = false },
            onCreate = { fullName, email, code, role, dept, desig, phone, addr, emg, joinDate, salary, annBal, sickBal, status, mgrId, mgrName ->
                showAddDialog = false
                onCreateEmployee(fullName, email, code, role, dept, desig, phone, addr, emg, joinDate, salary, annBal, sickBal, status, mgrId, mgrName)
            }
        )
    }

    editingEmployee?.let { emp ->
        val lockRole = emp.userId == currentAdminUid ||
            emp.email.equals(CompanyConstants.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)
        val managerCandidates = remember(employees, emp.userId) {
            employees.filter { it.activeStatus == "ACTIVE" && it.userId != emp.userId }
        }
        EditEmployeeDialog(
            employee = emp,
            managerCandidates = managerCandidates,
            roleLocked = lockRole,
            isBusy = isBusy,
            onDismiss = { editingEmployee = null },
            onDeletePreAdded = if (emp.isPreRegistered) {
                {
                    editingEmployee = null
                    deleteCandidate = emp
                }
            } else null,
            onSave = { fullName, phone, addr, emg, joinDate, role, dept, desig, code, salary, annBal, sickBal, status, mgrId, mgrName ->
                editingEmployee = null
                onUpdateEmployee(emp, fullName, phone, addr, emg, joinDate, role, dept, desig, code, salary, annBal, sickBal, status, mgrId, mgrName)
            }
        )
    }

    deleteCandidate?.let { emp ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Remove Employee?") },
            text = {
                Text("Remove pre-added record for ${emp.fullName} (${emp.email}) from the roster?")
            },
            confirmButton = {
                Button(
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusCrimson),
                    onClick = {
                        deleteCandidate = null
                        onDeletePreAddedEmployee(emp)
                    }
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") }
            }
        )
    }

    payslipTarget?.let { emp ->
        PublishPayslipDialog(
            employee = emp,
            existingPayslips = allPayslips.filter { it.userId == emp.userId },
            allAttendance = allAttendance,
            holidays = holidays,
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
    matchingSignedInUser: UserProfile?,
    onEdit: () -> Unit,
    onIssuePayslip: () -> Unit,
    onLinkAccount: (UserProfile) -> Unit,
    onDeletePreAdded: () -> Unit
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
                    if (employee.email.isNotBlank() || employee.phone.isNotBlank()) {
                        Text(
                            listOfNotNull(
                                employee.email.takeIf { it.isNotBlank() },
                                employee.phone.takeIf { it.isNotBlank() }
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!employee.reportingManagerName.isNullOrBlank()) {
                        Text(
                            "Reports to: ${employee.reportingManagerName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusChip(
                        text = if (employee.hasAdminAccess) "ADMIN" else "STAFF",
                        tone = if (employee.hasAdminAccess) StatusTone.BRONZE else StatusTone.NAVY
                    )
                    if (employee.isPreRegistered) {
                        StatusChip(text = "PRE-ADDED", tone = StatusTone.SLATE)
                    }
                }
            }
            if (matchingSignedInUser != null) {
                OutlinedButton(
                    onClick = { onLinkAccount(matchingSignedInUser) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, StatusEmerald)
                ) {
                    Icon(Icons.Outlined.Link, contentDescription = null, tint = StatusEmerald, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Merge with Signed-In Account", color = StatusEmerald)
                }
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
                    Text("Edit Details")
                }
                if (employee.isPreRegistered) {
                    OutlinedButton(
                        onClick = onDeletePreAdded,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusCrimson)
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove pre-added employee", modifier = Modifier.size(18.dp))
                    }
                } else {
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
}

@Composable
private fun EditEmployeeDialog(
    employee: UserProfile,
    managerCandidates: List<UserProfile>,
    roleLocked: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onDeletePreAdded: (() -> Unit)? = null,
    onSave: (String, String, String, String, String, UserRole, String, String, String, Double, Long, Long, String, String?, String?) -> Unit
) {
    var fullName by remember { mutableStateOf(employee.fullName) }
    var phone by remember { mutableStateOf(employee.phone) }
    var address by remember { mutableStateOf(employee.address) }
    var emergencyContact by remember { mutableStateOf(employee.emergencyContact) }
    var joinDate by remember { mutableStateOf(employee.joinDate) }
    var role by remember { mutableStateOf(employee.parsedRole) }
    var department by remember { mutableStateOf(employee.department) }
    var designation by remember { mutableStateOf(employee.designation) }
    var code by remember { mutableStateOf(employee.employeeCode) }
    var salary by remember { mutableStateOf(employee.monthlySalary.toLong().toString()) }
    var annualBal by remember { mutableStateOf(employee.annualLeaveBalance.toString()) }
    var sickBal by remember { mutableStateOf(employee.sickLeaveBalance.toString()) }
    var activeStatus by remember { mutableStateOf(employee.activeStatus) }
    var reportingManagerId by remember { mutableStateOf(employee.reportingManagerId) }
    var reportingManagerName by remember { mutableStateOf(employee.reportingManagerName) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manage ${employee.fullName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(value = fullName, onValueChange = { fullName = it.take(100); validationError = null }, label = { Text("Full Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it.take(30) }, label = { Text("Phone Number") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it.take(300) }, label = { Text("Address") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = emergencyContact, onValueChange = { emergencyContact = it.take(120) }, label = { Text("Emergency Contact") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = code, onValueChange = { code = it.take(32); validationError = null }, label = { Text("Emp Code *") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = joinDate, onValueChange = { joinDate = it.take(10) }, label = { Text("Join Date") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true, modifier = Modifier.weight(1f))
                }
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
                OutlinedTextField(value = designation, onValueChange = { designation = it.take(80); validationError = null }, label = { Text("Designation *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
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
                ReportingManagerPicker(
                    candidates = managerCandidates,
                    selectedManagerId = reportingManagerId,
                    onSelect = { id, name ->
                        reportingManagerId = id
                        reportingManagerName = name
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = activeStatus == "ACTIVE", onClick = { activeStatus = "ACTIVE" }, label = { Text("Active") })
                    FilterChip(selected = activeStatus == "INACTIVE", onClick = { activeStatus = "INACTIVE" }, label = { Text("Inactive") })
                }
                if (onDeletePreAdded != null) {
                    TextButton(onClick = onDeletePreAdded) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = StatusCrimson, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Remove Pre-Added Record", color = StatusCrimson)
                    }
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
                        fullName.trim().isEmpty() -> validationError = "Full name is required."
                        code.trim().length < 2 -> validationError = "Employee code must be at least 2 characters."
                        designation.trim().isEmpty() -> validationError = "Designation is required."
                        parsedSalary == null || parsedSalary < 0.0 -> validationError = "Enter a valid non-negative salary."
                        else -> onSave(
                            fullName,
                            phone,
                            address,
                            emergencyContact,
                            joinDate,
                            role,
                            department,
                            designation,
                            code,
                            parsedSalary,
                            (annualBal.toLongOrNull() ?: 0L).coerceIn(0L, 365L),
                            (sickBal.toLongOrNull() ?: 0L).coerceIn(0L, 365L),
                            activeStatus,
                            reportingManagerId,
                            reportingManagerName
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
    allAttendance: List<AttendanceRecord>,
    holidays: List<Holiday>,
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
    val syncSummary = remember(periodKey, employee.userId, grossBase, holidays, allAttendance) {
        calculateMonthlyPayrollSync(
            periodKey = periodKey,
            userId = employee.userId,
            monthlySalary = grossBase,
            allHolidays = holidays,
            allAttendance = allAttendance
        )
    }
    val defaultDeductions = remember(grossBase, syncSummary?.suggestedLopDeduction) {
        ((grossBase * 0.08).toLong() + (syncSummary?.suggestedLopDeduction ?: 0L))
    }

    var basic by remember(matchingExisting, periodKey) {
        mutableStateOf((matchingExisting?.basicPay ?: (grossBase * 0.6)).toLong().toString())
    }
    var hra by remember(matchingExisting, periodKey) {
        mutableStateOf((matchingExisting?.hra ?: (grossBase * 0.25)).toLong().toString())
    }
    var allowances by remember(matchingExisting, periodKey) {
        mutableStateOf((matchingExisting?.allowances ?: (grossBase * 0.15)).toLong().toString())
    }
    var deductions by remember(matchingExisting, periodKey) {
        mutableStateOf((matchingExisting?.deductions?.toLong() ?: defaultDeductions).toString())
    }
    var daysPresent by remember(matchingExisting, periodKey) {
        val syncedPresent = syncSummary?.presentDays?.toLong() ?: 0L
        val syncedPaidHol = syncSummary?.paidHolidays?.size?.toLong() ?: 0L
        val initialPresent = matchingExisting?.daysPresent ?: (syncedPresent + syncedPaidHol).coerceAtLeast(0L)
        mutableStateOf(initialPresent.toString())
    }
    var daysAbsent by remember(matchingExisting, periodKey) {
        mutableStateOf((matchingExisting?.daysAbsent ?: syncSummary?.suggestedAbsentDays?.toLong() ?: 0L).toString())
    }
    var paymentStatus by remember(matchingExisting) {
        mutableStateOf(matchingExisting?.parsedPaymentStatus ?: PaymentStatus.PAID)
    }
    var notes by remember(matchingExisting, periodKey) {
        mutableStateOf(matchingExisting?.notes ?: syncSummary?.holidayNoteText.orEmpty())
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
                if (syncSummary != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Synced Calendar & Holidays (${syncSummary.periodKey})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Working days: ${syncSummary.scheduledWorkingDays} • Monday offs: ${syncSummary.mondayWeeklyOffs} • Paid holidays: ${syncSummary.paidHolidays.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (syncSummary.paidHolidays.isNotEmpty()) {
                                Text(
                                    text = "Paid: ${syncSummary.paidHolidays.joinToString(", ") { "${it.name} (${it.dateKey.takeLast(2)})" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusEmerald
                                )
                            }
                            Text(
                                text = "Present: ${syncSummary.presentDays} • Late: ${syncSummary.lateDays}/${CompanyConstants.MAX_LATE_DAYS_PER_MONTH} • Absent (excl. holidays): ${syncSummary.suggestedAbsentDays}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (syncSummary.exceedsLateLimit) {
                                Text(
                                    text = "Warning: Exceeds ${CompanyConstants.MAX_LATE_DAYS_PER_MONTH} late arrivals/month policy.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusCrimson,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (syncSummary.suggestedLopDeduction > 0L) {
                                Text(
                                    text = "Suggested LOP deduction: ${formatCurrency(syncSummary.suggestedLopDeduction.toDouble())}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BronzePrimary
                                )
                            }
                            TextButton(
                                onClick = {
                                    val paidCount = syncSummary.presentDays + syncSummary.paidHolidays.size
                                    daysPresent = paidCount.coerceIn(0, 31).toString()
                                    daysAbsent = syncSummary.suggestedAbsentDays.coerceIn(0, 31).toString()
                                    deductions = ((grossBase * 0.08).toLong() + syncSummary.suggestedLopDeduction).toString()
                                    if (syncSummary.holidayNoteText.isNotBlank()) {
                                        notes = syncSummary.holidayNoteText
                                    }
                                },
                                modifier = Modifier.testTag("apply_holiday_payroll_sync_button")
                            ) {
                                Text("Apply Synced Days & Holidays")
                            }
                        }
                    }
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
                    OutlinedTextField(value = daysPresent, onValueChange = { daysPresent = it.filter(Char::isDigit) }, label = { Text("Paid Days") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = daysAbsent, onValueChange = { daysAbsent = it.filter(Char::isDigit) }, label = { Text("Absent Days") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentStatus.entries.forEach { st ->
                        FilterChip(selected = paymentStatus == st, onClick = { paymentStatus = st }, label = { Text(st.label) })
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it.take(500) }, label = { Text("Payroll remarks (includes paid holidays)") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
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
