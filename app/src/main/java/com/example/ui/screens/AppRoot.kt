package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AppNotification
import com.example.data.AttendanceRecord
import com.example.data.CompanyConstants
import com.example.data.EmployeeDocument
import com.example.data.Holiday
import com.example.data.LeaveRequest
import com.example.data.LeaveStatus
import com.example.data.OfficeLocationConfig
import com.example.data.Payslip
import com.example.data.RegularisationRequest
import com.example.data.RegularisationStatus
import com.example.data.ResignationRequest
import com.example.data.ResignationStatus
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.signOutUser
import com.example.util.saveAndOpenEmployeeDocument
import com.example.util.shareEmployeeDocumentFile
import com.example.util.todayDateKey
import com.example.ui.FeedbackEvent
import com.example.ui.ShubhyogViewModel
import com.example.ui.components.BrandLogoBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.NotificationsSheet
import com.example.ui.components.SyncStatusPill
import com.example.util.observeNetworkOnline
import com.example.util.showLocalHrNotification
import kotlinx.coroutines.flow.collectLatest

private data class NavDestination(
    val id: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int = 0
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(
    viewModel: ShubhyogViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val bootstrapped by viewModel.profileBootstrapped.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val syncInfo by viewModel.syncInfo.collectAsStateWithLifecycle()
    val isOnline by observeNetworkOnline(context).collectAsStateWithLifecycle(initialValue = true)

    val myAttendanceState by viewModel.myAttendanceState.collectAsStateWithLifecycle()
    val officeLocationState by viewModel.officeLocationState.collectAsStateWithLifecycle()
    val holidaysState by viewModel.holidaysState.collectAsStateWithLifecycle()
    val myRegularisationsState by viewModel.myRegularisationsState.collectAsStateWithLifecycle()
    val managedRegularisationsState by viewModel.managedRegularisationsState.collectAsStateWithLifecycle()
    val myLeavesState by viewModel.myLeaveRequestsState.collectAsStateWithLifecycle()
    val myPayslipsState by viewModel.myPayslipsState.collectAsStateWithLifecycle()
    val myDocumentsState by viewModel.myDocumentsState.collectAsStateWithLifecycle()
    val myResignationsState by viewModel.myResignationsState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()

    val allEmployeesState by viewModel.allEmployeesState.collectAsStateWithLifecycle()
    val allAttendanceState by viewModel.allAttendanceState.collectAsStateWithLifecycle()
    val allRegularisationsState by viewModel.allRegularisationsState.collectAsStateWithLifecycle()
    val allLeavesState by viewModel.allLeaveRequestsState.collectAsStateWithLifecycle()
    val allPayslipsState by viewModel.allPayslipsState.collectAsStateWithLifecycle()
    val allDocumentsState by viewModel.allDocumentsState.collectAsStateWithLifecycle()
    val allResignationsState by viewModel.allResignationsState.collectAsStateWithLifecycle()

    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
    val unreadCount = notifications.count { it.unread }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showPrivacyPolicy by remember { mutableStateOf(false) }
    var showHolidaysScreen by remember { mutableStateOf(false) }
    var showHrPoliciesScreen by remember { mutableStateOf(false) }
    var showDeletionDialogFromPolicy by remember { mutableStateOf(false) }
    var showOfficeSettingsDialog by remember { mutableStateOf(false) }
    var regularisationInitialDate by remember { mutableStateOf<String?>(null) }

    // Feedback snackbars & real-time local notification trigger
    LaunchedEffect(viewModel) {
        viewModel.feedback.collectLatest { event ->
            when (event) {
                is FeedbackEvent.Success -> snackbarHostState.showSnackbar(event.message)
                is FeedbackEvent.Error -> snackbarHostState.showSnackbar(event.message)
                is FeedbackEvent.NewNotificationAlert -> {
                    val n = event.notification
                    showLocalHrNotification(context, n.title, n.message, n.id.hashCode())
                    snackbarHostState.showSnackbar("${n.title}: ${n.message}")
                }
            }
        }
    }

    val profile = (profileState as? UiState.Success)?.data
    val officeLocation = (officeLocationState as? UiState.Success)?.data ?: OfficeLocationConfig.defaultOffice()
    val holidays = (holidaysState as? UiState.Success)?.data.orEmpty()
    val todayKey = remember { todayDateKey() }
    val upcomingHolidayCount = remember(holidays, todayKey) { holidays.count { it.dateKey >= todayKey } }
    val myAttendance = (myAttendanceState as? UiState.Success)?.data.orEmpty()
    val myRegularisations = (myRegularisationsState as? UiState.Success)?.data.orEmpty()
    val managedRegularisations = (managedRegularisationsState as? UiState.Success)?.data.orEmpty()
    val myLeaves = (myLeavesState as? UiState.Success)?.data.orEmpty()
    val myPayslips = (myPayslipsState as? UiState.Success)?.data.orEmpty()
    val myDocuments = (myDocumentsState as? UiState.Success)?.data.orEmpty()
    val myResignations = (myResignationsState as? UiState.Success)?.data.orEmpty()

    val employees = (allEmployeesState as? UiState.Success)?.data.orEmpty()
    val allAttendance = (allAttendanceState as? UiState.Success)?.data.orEmpty()
    val allRegularisations = (allRegularisationsState as? UiState.Success)?.data.orEmpty()
    val allLeaves = (allLeavesState as? UiState.Success)?.data.orEmpty()
    val allPayslips = (allPayslipsState as? UiState.Success)?.data.orEmpty()
    val allDocuments = (allDocumentsState as? UiState.Success)?.data.orEmpty()
    val allResignations = (allResignationsState as? UiState.Success)?.data.orEmpty()

    val isAdmin = profile?.hasAdminAccess == true
    val pendingApprovalCount = allLeaves.count { it.parsedStatus == LeaveStatus.PENDING } +
        allRegularisations.count { it.parsedStatus == RegularisationStatus.PENDING } +
        allResignations.count { it.parsedStatus == ResignationStatus.PENDING }
    val pendingManagedRegCount = managedRegularisations.count { it.parsedStatus == RegularisationStatus.PENDING }
    val hasPendingDeletionRequest = remember(notifications, profile?.userId) {
        profile != null && notifications.any {
            it.recipientUid == profile.userId && it.title == "Deletion Request Received"
        }
    }

    val employeeTabs = remember(pendingManagedRegCount) {
        listOf(
            NavDestination("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
            NavDestination("attendance", "Attendance", Icons.Filled.Schedule, Icons.Outlined.Schedule, pendingManagedRegCount),
            NavDestination("leaves", "Time Off", Icons.Filled.EventAvailable, Icons.Outlined.EventAvailable),
            NavDestination("payslips", "Docs", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
            NavDestination("profile", "Profile", Icons.Filled.Person, Icons.Outlined.Person)
        )
    }

    val adminTabs = remember(pendingApprovalCount) {
        listOf(
            NavDestination("analytics", "Analytics", Icons.Filled.Analytics, Icons.Outlined.Analytics),
            NavDestination("approvals", "Approvals", Icons.Filled.PendingActions, Icons.Outlined.PendingActions, pendingApprovalCount),
            NavDestination("team", "Team", Icons.Filled.Groups, Icons.Outlined.Groups),
            NavDestination("my_work", "My Work", Icons.Filled.Home, Icons.Outlined.Home),
            NavDestination("profile", "Profile", Icons.Filled.Person, Icons.Outlined.Person)
        )
    }

    val activeTabs = if (isAdmin) adminTabs else employeeTabs
    var currentTabId by remember(isAdmin) {
        mutableStateOf(if (isAdmin) "analytics" else "home")
    }
    var adminPersonalSubTab by remember { mutableIntStateOf(0) }

    // Return to primary tab on system back press from secondary screens
    if (currentTabId != activeTabs.first().id && !showPrivacyPolicy && !showHolidaysScreen && !showHrPoliciesScreen) {
        BackHandler {
            currentTabId = activeTabs.first().id
        }
    }

    if (showHolidaysScreen && profile != null) {
        HolidaysScreen(
            holidays = holidays,
            isAdmin = isAdmin,
            isBusy = isBusy,
            onSaveHoliday = { existing, name, dateKey, type, desc ->
                viewModel.saveHoliday(existing, name, dateKey, type, desc)
            },
            onDeleteHoliday = { holiday -> viewModel.deleteHoliday(holiday) },
            onBack = { showHolidaysScreen = false }
        )
        return
    }

    if (showHrPoliciesScreen && profile != null) {
        HrPoliciesScreen(
            myAttendance = myAttendance,
            upcomingHolidayCount = upcomingHolidayCount,
            onOpenHolidays = {
                showHrPoliciesScreen = false
                showHolidaysScreen = true
            },
            onBack = { showHrPoliciesScreen = false }
        )
        return
    }

    if (showPrivacyPolicy) {
        PrivacyPolicyScreen(
            onBack = { showPrivacyPolicy = false },
            onRequestDeletionClick = if (profile != null) {
                { showDeletionDialogFromPolicy = true }
            } else null
        )
        if (showDeletionDialogFromPolicy && profile != null) {
            val isBootstrappedAdmin = profile.email.equals(
                CompanyConstants.BOOTSTRAPPED_ADMIN_EMAIL,
                ignoreCase = true
            )
            AccountDeletionDialog(
                userEmail = profile.email.ifBlank { "your account" },
                isBootstrappedAdmin = isBootstrappedAdmin,
                alreadyRequested = hasPendingDeletionRequest,
                isBusy = isBusy,
                onDismiss = { showDeletionDialogFromPolicy = false },
                onSubmitRequest = { reason ->
                    showPrivacyPolicy = false
                    viewModel.requestAccountDeletion(reason)
                }
            )
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail && profile != null) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surface,
                    header = {
                        BrandLogoBadge(
                            compact = true,
                            modifier = Modifier
                                .padding(top = 12.dp, bottom = 12.dp)
                                .size(52.dp)
                        )
                    }
                ) {
                    activeTabs.forEach { dest ->
                        NavigationRailItem(
                            selected = currentTabId == dest.id,
                            onClick = { currentTabId = dest.id },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (dest.badgeCount > 0) {
                                            Badge { Text(dest.badgeCount.toString()) }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (currentTabId == dest.id) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                }
                            },
                            label = { Text(dest.label, maxLines = 1) }
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    Column {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (!useRail) {
                                        BrandLogoBadge(
                                            compact = true,
                                            modifier = Modifier.size(38.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = stringResource(R.string.app_name),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (isAdmin) "HR Admin Console" else "Employee Portal",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                            },
                            actions = {
                                SyncStatusPill(isOnline = isOnline, syncInfo = syncInfo)
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(
                                    onClick = { showNotificationsSheet = true },
                                    modifier = Modifier.testTag("notifications_bell_button")
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (unreadCount > 0) {
                                                Badge {
                                                    Text(if (unreadCount > 9) "9+" else unreadCount.toString())
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Notifications,
                                            contentDescription = "Notifications"
                                        )
                                    }
                                }
                            }
                        )
                        AnimatedVisibility(visible = isBusy) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                },
                bottomBar = {
                    if (!useRail && profile != null) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            activeTabs.forEach { dest ->
                                NavigationBarItem(
                                    selected = currentTabId == dest.id,
                                    onClick = { currentTabId = dest.id },
                                    icon = {
                                        BadgedBox(
                                            badge = {
                                                if (dest.badgeCount > 0) {
                                                    Badge { Text(dest.badgeCount.toString()) }
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (currentTabId == dest.id) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        }
                                    },
                                    label = { Text(dest.label, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = if (useRail) 980.dp else 640.dp)

                    when {
                        profile == null && (profileState is UiState.Loading || !bootstrapped) -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator()
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Syncing Shubhyog workspace…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        profile == null && profileState is UiState.Error -> {
                            Box(modifier = Modifier.padding(20.dp)) {
                                EmptyStatePanel(
                                    icon = Icons.Outlined.Schedule,
                                    title = "Unable to load profile",
                                    message = (profileState as UiState.Error).message,
                                    action = {
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            OutlinedButton(
                                                onClick = { signOutUser(credentialManager, scope) }
                                            ) {
                                                Text("Sign Out")
                                            }
                                            Button(onClick = { viewModel.retryProfileBootstrap() }) {
                                                Text("Retry")
                                            }
                                        }
                                    }
                                )
                            }
                        }
                        profile != null -> {
                            ScreenContentSwitch(
                                currentTabId = currentTabId,
                                profile = profile,
                                isAdmin = isAdmin,
                                isBusy = isBusy,
                                officeLocation = officeLocation,
                                holidays = holidays,
                                upcomingHolidayCount = upcomingHolidayCount,
                                myAttendance = myAttendance,
                                myRegularisations = myRegularisations,
                                managedRegularisations = managedRegularisations,
                                myLeaves = myLeaves,
                                myPayslips = myPayslips,
                                myDocuments = myDocuments,
                                myResignations = myResignations,
                                employees = employees,
                                allAttendance = allAttendance,
                                allRegularisations = allRegularisations,
                                allLeaves = allLeaves,
                                allPayslips = allPayslips,
                                allDocuments = allDocuments,
                                allResignations = allResignations,
                                hasPendingDeletionRequest = hasPendingDeletionRequest,
                                adminPersonalSubTab = adminPersonalSubTab,
                                onAdminPersonalSubTabChange = { adminPersonalSubTab = it },
                                viewModel = viewModel,
                                onNavigateTab = { currentTabId = it },
                                onRequestRegularisation = { dateKey -> regularisationInitialDate = dateKey.ifBlank { todayDateKey() } },
                                onOpenOfficeSettings = { showOfficeSettingsDialog = true },
                                onOpenHolidays = { showHolidaysScreen = true },
                                onOpenHrPolicies = { showHrPoliciesScreen = true },
                                onOpenPrivacyPolicy = { showPrivacyPolicy = true },
                                onSignOut = {
                                    signOutUser(credentialManager, scope)
                                },
                                modifier = contentModifier
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNotificationsSheet) {
        NotificationsSheet(
            notifications = notifications,
            onMarkRead = { viewModel.markNotificationRead(it) },
            onMarkAllRead = { viewModel.markAllNotificationsRead(notifications) },
            onDismiss = { showNotificationsSheet = false }
        )
    }

    if (regularisationInitialDate != null && profile != null) {
        RegularisationRequestFormSheet(
            profile = profile,
            initialDateKey = regularisationInitialDate ?: todayDateKey(),
            isBusy = isBusy,
            onDismiss = { regularisationInitialDate = null },
            onSubmit = { dateKey, clockIn, clockOut, location, reason ->
                regularisationInitialDate = null
                viewModel.submitRegularisationRequest(dateKey, clockIn, clockOut, location, reason)
            }
        )
    }

    if (showOfficeSettingsDialog && isAdmin) {
        OfficeLocationDialog(
            currentConfig = officeLocation,
            isBusy = isBusy,
            onDismiss = { showOfficeSettingsDialog = false },
            onSave = { name, addr, lat, lng, radius, enforce ->
                showOfficeSettingsDialog = false
                viewModel.saveOfficeLocation(name, addr, lat, lng, radius, enforce)
            }
        )
    }
}

@Composable
private fun ScreenContentSwitch(
    currentTabId: String,
    profile: UserProfile,
    isAdmin: Boolean,
    isBusy: Boolean,
    officeLocation: OfficeLocationConfig?,
    holidays: List<Holiday>,
    upcomingHolidayCount: Int,
    myAttendance: List<AttendanceRecord>,
    myRegularisations: List<RegularisationRequest>,
    managedRegularisations: List<RegularisationRequest>,
    myLeaves: List<LeaveRequest>,
    myPayslips: List<Payslip>,
    myDocuments: List<EmployeeDocument>,
    myResignations: List<ResignationRequest>,
    employees: List<UserProfile>,
    allAttendance: List<AttendanceRecord>,
    allRegularisations: List<RegularisationRequest>,
    allLeaves: List<LeaveRequest>,
    allPayslips: List<Payslip>,
    allDocuments: List<EmployeeDocument>,
    allResignations: List<ResignationRequest>,
    hasPendingDeletionRequest: Boolean,
    adminPersonalSubTab: Int,
    onAdminPersonalSubTabChange: (Int) -> Unit,
    viewModel: ShubhyogViewModel,
    onNavigateTab: (String) -> Unit,
    onRequestRegularisation: (String) -> Unit,
    onOpenOfficeSettings: () -> Unit,
    onOpenHolidays: () -> Unit,
    onOpenHrPolicies: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val handleDownloadDoc: (EmployeeDocument) -> Unit = { doc ->
        viewModel.downloadEmployeeDocument(doc) { bytes ->
            saveAndOpenEmployeeDocument(context, doc, bytes)
                .onSuccess { viewModel.showMessage("Opened \"${doc.title}\"") }
                .onFailure { e -> viewModel.showMessage(e.localizedMessage ?: "Could not open file", true) }
        }
    }
    val handleShareDoc: (EmployeeDocument) -> Unit = { doc ->
        viewModel.downloadEmployeeDocument(doc) { bytes ->
            shareEmployeeDocumentFile(context, doc, bytes)
                .onSuccess { viewModel.showMessage("Ready to save or share \"${doc.title}\"") }
                .onFailure { e -> viewModel.showMessage(e.localizedMessage ?: "Could not share file", true) }
        }
    }
    when (currentTabId) {
        "analytics" -> {
            val summary = remember(employees, allAttendance, allLeaves) {
                viewModel.computeAnalytics(employees, allAttendance, allLeaves)
            }
            AdminAnalyticsScreen(
                summary = summary,
                employees = employees,
                attendance = allAttendance,
                leaves = allLeaves,
                officeLocation = officeLocation,
                upcomingHolidayCount = upcomingHolidayCount,
                onOpenApprovals = { onNavigateTab("approvals") },
                onOpenTeam = { onNavigateTab("team") },
                onOpenOfficeSettings = onOpenOfficeSettings,
                onOpenHolidays = onOpenHolidays,
                onOpenHrPolicies = onOpenHrPolicies,
                onExportFeedback = { msg, err -> viewModel.showMessage(msg, err) },
                modifier = modifier
            )
        }
        "approvals" -> {
            AdminApprovalsScreen(
                requests = allLeaves,
                regularisations = allRegularisations,
                resignations = allResignations,
                employees = employees,
                isBusy = isBusy,
                onReview = { req, decision, comment, empProfile ->
                    viewModel.reviewLeaveRequest(req, decision, comment, empProfile)
                },
                onReviewRegularisation = { req, decision, comment ->
                    viewModel.reviewRegularisationRequest(req, decision, comment)
                },
                onReviewResignation = { req, decision, approvedLwd, comment ->
                    viewModel.reviewResignationRequest(req, decision, approvedLwd, comment)
                },
                modifier = modifier
            )
        }
        "team" -> {
            AdminTeamAndPayrollScreen(
                currentAdminUid = profile.userId,
                employees = employees,
                allAttendance = allAttendance,
                allPayslips = allPayslips,
                allDocuments = allDocuments,
                holidays = holidays,
                isBusy = isBusy,
                onCreateEmployee = { fullName, email, code, role, dept, desig, phone, addr, emg, joinDate, sal, ann, sick, status, mgrId, mgrName ->
                    viewModel.adminCreateEmployee(fullName, email, code, role, dept, desig, phone, addr, emg, joinDate, sal, ann, sick, status, mgrId, mgrName)
                },
                onUpdateEmployee = { emp, fullName, phone, addr, emg, joinDate, role, dept, desig, code, sal, ann, sick, status, mgrId, mgrName ->
                    viewModel.adminUpdateEmployee(emp, fullName, phone, addr, emg, joinDate, role, dept, desig, code, sal, ann, sick, status, mgrId, mgrName)
                },
                onDeletePreAddedEmployee = { emp ->
                    viewModel.adminDeletePreAddedEmployee(emp)
                },
                onLinkPreAddedEmployee = { preAdded, realUser ->
                    viewModel.adminLinkPreAddedToSignedInUser(preAdded, realUser, employees)
                },
                onPublishPayslip = { emp, monthLabel, key, basic, hra, allow, ded, pres, abs, status, notes, existingSlip ->
                    viewModel.publishPayslip(emp, monthLabel, key, basic, hra, allow, ded, pres, abs, status, notes, existingSlip)
                },
                onUploadDocument = { targetUid, targetName, category, title, fileName, mimeType, bytes, notes ->
                    viewModel.uploadEmployeeDocument(targetUid, targetName, category, title, fileName, mimeType, bytes, notes)
                },
                onDeleteDocument = { doc -> viewModel.deleteEmployeeDocument(doc) },
                onDownloadDocument = handleDownloadDoc,
                onShareDocument = handleShareDoc,
                onExportFeedback = { msg, err -> viewModel.showMessage(msg, err) },
                modifier = modifier
            )
        }
        "my_work" -> {
            Column(modifier = modifier) {
                SecondaryTabRow(selectedTabIndex = adminPersonalSubTab) {
                    Tab(selected = adminPersonalSubTab == 0, onClick = { onAdminPersonalSubTabChange(0) }, text = { Text("Clock In") })
                    Tab(selected = adminPersonalSubTab == 1, onClick = { onAdminPersonalSubTabChange(1) }, text = { Text("Logs") })
                    Tab(selected = adminPersonalSubTab == 2, onClick = { onAdminPersonalSubTabChange(2) }, text = { Text("Leaves") })
                    Tab(selected = adminPersonalSubTab == 3, onClick = { onAdminPersonalSubTabChange(3) }, text = { Text("Docs") })
                }
                when (adminPersonalSubTab) {
                    0 -> EmployeeHomeScreen(
                        profile = profile,
                        attendance = myAttendance,
                        leaves = myLeaves,
                        payslips = myPayslips,
                        officeLocation = officeLocation,
                        isBusy = isBusy,
                        onClockIn = { loc, note, fix -> viewModel.clockIn(loc, note, fix) },
                        onClockOut = { rec, note -> viewModel.clockOut(rec, note) },
                        onOpenLeaves = { onAdminPersonalSubTabChange(2) },
                        onOpenPayslips = { onAdminPersonalSubTabChange(3) },
                        onOpenAttendance = { onAdminPersonalSubTabChange(1) },
                        onRequestRegularisation = onRequestRegularisation,
                        onOpenOfficeSettings = if (isAdmin) onOpenOfficeSettings else null
                    )
                    1 -> AttendanceRecordsScreen(
                        records = myAttendance,
                        myRegularisations = myRegularisations,
                        managedRegularisations = managedRegularisations,
                        showRegularisationTabs = true,
                        isBusy = isBusy,
                        onRequestRegularisation = onRequestRegularisation,
                        onCancelRegularisation = { id -> viewModel.cancelRegularisationRequest(id) },
                        onReviewRegularisation = { req, decision, comment ->
                            viewModel.reviewRegularisationRequest(req, decision, comment)
                        }
                    )
                    2 -> LeaveRequestsScreen(
                        profile = profile,
                        requests = myLeaves,
                        isBusy = isBusy,
                        onSubmit = { t, s, e, d, r -> viewModel.submitLeaveRequest(t, s, e, d, r) },
                        onCancel = { id -> viewModel.cancelLeaveRequest(id) }
                    )
                    3 -> PayslipsScreen(
                        payslips = myPayslips,
                        documents = myDocuments,
                        showDocumentsTab = true,
                        isBusy = isBusy,
                        onDownloadDocument = handleDownloadDoc,
                        onShareDocument = handleShareDoc,
                        onExportFeedback = { msg, err -> viewModel.showMessage(msg, err) }
                    )
                }
            }
        }
        "home" -> EmployeeHomeScreen(
            profile = profile,
            attendance = myAttendance,
            leaves = myLeaves,
            payslips = myPayslips,
            officeLocation = officeLocation,
            isBusy = isBusy,
            onClockIn = { loc, note, fix -> viewModel.clockIn(loc, note, fix) },
            onClockOut = { rec, note -> viewModel.clockOut(rec, note) },
            onOpenLeaves = { onNavigateTab("leaves") },
            onOpenPayslips = { onNavigateTab("payslips") },
            onOpenAttendance = { onNavigateTab("attendance") },
            onRequestRegularisation = onRequestRegularisation,
            onOpenOfficeSettings = if (isAdmin) onOpenOfficeSettings else null,
            modifier = modifier
        )
        "attendance" -> AttendanceRecordsScreen(
            records = myAttendance,
            myRegularisations = myRegularisations,
            managedRegularisations = managedRegularisations,
            showRegularisationTabs = true,
            isBusy = isBusy,
            onRequestRegularisation = onRequestRegularisation,
            onCancelRegularisation = { id -> viewModel.cancelRegularisationRequest(id) },
            onReviewRegularisation = { req, decision, comment ->
                viewModel.reviewRegularisationRequest(req, decision, comment)
            },
            modifier = modifier
        )
        "leaves" -> LeaveRequestsScreen(
            profile = profile,
            requests = myLeaves,
            isBusy = isBusy,
            onSubmit = { t, s, e, d, r -> viewModel.submitLeaveRequest(t, s, e, d, r) },
            onCancel = { id -> viewModel.cancelLeaveRequest(id) },
            modifier = modifier
        )
        "payslips" -> PayslipsScreen(
            payslips = myPayslips,
            documents = myDocuments,
            showDocumentsTab = true,
            isBusy = isBusy,
            onDownloadDocument = handleDownloadDoc,
            onShareDocument = handleShareDoc,
            onExportFeedback = { msg, err -> viewModel.showMessage(msg, err) },
            modifier = modifier
        )
        "profile" -> ProfileScreen(
            profile = profile,
            officeLocation = officeLocation,
            holidays = holidays,
            myResignations = myResignations,
            isBusy = isBusy,
            hasPendingDeletionRequest = hasPendingDeletionRequest,
            onUpdateProfile = { name, phone, addr, emg ->
                viewModel.updateMyProfile(name, phone, addr, emg)
            },
            onOpenOfficeSettings = if (isAdmin) onOpenOfficeSettings else null,
            onOpenHolidays = onOpenHolidays,
            onOpenHrPolicies = onOpenHrPolicies,
            onSubmitResignation = { lwd, reason, handover ->
                viewModel.submitResignationRequest(lwd, reason, handover)
            },
            onWithdrawResignation = { id ->
                viewModel.withdrawResignationRequest(id)
            },
            onOpenPrivacyPolicy = onOpenPrivacyPolicy,
            onRequestAccountDeletion = { reason ->
                viewModel.requestAccountDeletion(reason)
            },
            onFeedback = { msg, err -> viewModel.showMessage(msg, err) },
            onSignOut = onSignOut,
            modifier = modifier
        )
        else -> {
            if (isAdmin) onNavigateTab("analytics") else onNavigateTab("home")
        }
    }
}
