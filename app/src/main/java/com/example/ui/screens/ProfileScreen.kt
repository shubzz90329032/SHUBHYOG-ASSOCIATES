package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.ContactPhone
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.SupervisorAccount
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CompanyConstants
import com.example.data.Holiday
import com.example.data.OfficeLocationConfig
import com.example.data.ResignationRequest
import com.example.data.UserProfile
import com.example.ui.components.AdminShareAppCard
import com.example.ui.components.StatusChip
import com.example.ui.components.StatusTone
import com.example.ui.theme.BronzeLight
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.StatusCrimson
import com.example.util.formatCurrency
import com.example.util.formatNoticeDateReadable
import com.example.util.todayDateKey
import java.util.Locale

@Composable
fun ProfileScreen(
    profile: UserProfile,
    officeLocation: OfficeLocationConfig? = null,
    holidays: List<Holiday> = emptyList(),
    myResignations: List<ResignationRequest> = emptyList(),
    isBusy: Boolean,
    hasPendingDeletionRequest: Boolean,
    onUpdateProfile: (String, String, String, String) -> Unit,
    onOpenOfficeSettings: (() -> Unit)? = null,
    onOpenHolidays: () -> Unit = {},
    onOpenHrPolicies: () -> Unit = {},
    onSubmitResignation: (String, String, String) -> Unit = { _, _, _ -> },
    onWithdrawResignation: (String) -> Unit = {},
    onOpenPrivacyPolicy: () -> Unit,
    onRequestAccountDeletion: (String) -> Unit,
    onFeedback: (String, Boolean) -> Unit = { _, _ -> },
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeletionDialog by remember { mutableStateOf(false) }
    var notifStatusText by remember { mutableStateOf<String?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifStatusText = if (granted) {
            "Push alerts enabled for leave updates & payslips."
        } else {
            "Alerts remain available inside the in-app notification bell."
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Profile Header Banner
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(NavyDeep, NavyElevated)))
                        .padding(20.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(BronzeLight),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = profile.fullName.take(2).uppercase(Locale.US),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = NavyDeep
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = profile.fullName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${profile.designation} • ${profile.department}",
                                style = MaterialTheme.typography.bodySmall,
                                color = BronzeLight
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusChip(
                                    text = profile.parsedRole.label.uppercase(Locale.US),
                                    tone = if (profile.hasAdminAccess) StatusTone.BRONZE else StatusTone.NAVY
                                )
                                StatusChip(
                                    text = profile.employeeCode,
                                    tone = StatusTone.SLATE
                                )
                            }
                        }
                    }
                }
            }
        }

        // Personal Details Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Personal Details", style = MaterialTheme.typography.titleLarge)
                        TextButton(
                            onClick = { showEditDialog = true },
                            modifier = Modifier.testTag("edit_profile_button")
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Edit")
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileDetailRow(Icons.Outlined.Email, "Work Email", profile.email.ifBlank { "Not set" })
                    ProfileDetailRow(Icons.Outlined.Phone, "Phone", profile.phone.ifBlank { "Add phone number" })
                    ProfileDetailRow(Icons.Outlined.Home, "Address", profile.address.ifBlank { "Add address" })
                    ProfileDetailRow(
                        Icons.Outlined.ContactPhone,
                        "Emergency Contact",
                        profile.emergencyContact.ifBlank { "Add emergency contact" }
                    )
                }
            }
        }

        // Employment Details Card (Read-only for Employees; managed by HR Admin)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Employment & Balances", style = MaterialTheme.typography.titleLarge)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileDetailRow(Icons.Outlined.Badge, "Employee Code", profile.employeeCode)
                    ProfileDetailRow(Icons.Outlined.Business, "Department", profile.department)
                    ProfileDetailRow(Icons.Outlined.WorkOutline, "Designation", profile.designation)
                    ProfileDetailRow(
                        Icons.Outlined.SupervisorAccount,
                        "Reporting Manager",
                        profile.reportingManagerName?.takeIf { it.isNotBlank() } ?: "HR Admin (Default)"
                    )
                    ProfileDetailRow(Icons.Outlined.CalendarToday, "Joining Date", profile.joinDate.ifBlank { "—" })
                    ProfileDetailRow(
                        Icons.Outlined.CalendarToday,
                        "Working Hours & Off",
                        "${CompanyConstants.SHIFT_HOURS_LABEL} • Off: ${CompanyConstants.WEEKLY_OFF_LABEL}"
                    )
                    ProfileDetailRow(
                        Icons.Outlined.LocationOn,
                        "Office Attendance Area",
                        when {
                            officeLocation == null || !officeLocation.isConfigured ->
                                "Not configured yet (200 m default)"
                            !officeLocation.enforceGeofence ->
                                "${officeLocation.officeName} (Geofence paused)"
                            else ->
                                "${officeLocation.officeName} • ${officeLocation.radiusMeters.toInt()} m radius" +
                                    if (officeLocation.officeAddress.isNotBlank()) "\n${officeLocation.officeAddress}" else ""
                        }
                    )
                    if (onOpenOfficeSettings != null) {
                        OutlinedButton(
                            onClick = onOpenOfficeSettings,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("profile_office_geofence_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (officeLocation?.isConfigured == true) "Edit Office 200 m Circle" else "Set Office 200 m Circle")
                        }
                    }
                    ProfileDetailRow(
                        Icons.Outlined.CalendarToday,
                        "Leave Balances",
                        "${profile.annualLeaveBalance} Annual/Casual • ${profile.sickLeaveBalance} Sick days"
                    )
                    if (profile.monthlySalary > 0.0) {
                        ProfileDetailRow(
                            Icons.Outlined.Badge,
                            "Monthly Gross Compensation",
                            formatCurrency(profile.monthlySalary)
                        )
                    }
                }
            }
        }

        // Notifications permission trigger (Android 13+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                OutlinedButton(
                    onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Enable Real-Time Device Alerts")
                }
                if (notifStatusText != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = notifStatusText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Company Holidays & Official HR Policies Card
        item {
            val todayKey = remember { todayDateKey() }
            val nextHoliday = remember(holidays, todayKey) {
                holidays.firstOrNull { it.dateKey >= todayKey }
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Holidays & HR Policies",
                        style = MaterialTheme.typography.titleLarge
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    ProfileActionRow(
                        icon = Icons.Outlined.Celebration,
                        title = "Festival & Company Holidays",
                        subtitle = if (nextHoliday != null) {
                            "Next: ${nextHoliday.name} (${formatNoticeDateReadable(nextHoliday.dateKey)})"
                        } else if (profile.hasAdminAccess) {
                            "Add or edit festival holidays anytime"
                        } else {
                            "View upcoming festival & company holidays"
                        },
                        trailingBadge = if (profile.hasAdminAccess) "MANAGE" else null,
                        testTag = "open_holidays_row",
                        onClick = onOpenHolidays
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileActionRow(
                        icon = Icons.Outlined.Gavel,
                        title = "Official HR Policies",
                        subtitle = "1-mo notice • Max 4 late/mo • Tea & lunch breaks • Regularisation",
                        testTag = "open_hr_policies_row",
                        onClick = onOpenHrPolicies
                    )
                }
            }
        }

        // Admin-only Direct App Sharing Card
        if (profile.hasAdminAccess) {
            item {
                AdminShareAppCard(onFeedback = onFeedback)
            }
        }

        // Resignation & 1-Month Notice Period Card
        item {
            ResignationProfileSectionCard(
                myResignations = myResignations,
                isBusy = isBusy,
                onSubmitResignation = onSubmitResignation,
                onWithdrawResignation = onWithdrawResignation
            )
        }

        // Privacy & Account Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.privacy_and_account_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    ProfileActionRow(
                        icon = Icons.Outlined.Policy,
                        title = stringResource(R.string.privacy_policy_title),
                        subtitle = "How your data is collected, protected & stored",
                        testTag = "open_privacy_policy_row",
                        onClick = onOpenPrivacyPolicy
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileActionRow(
                        icon = Icons.Outlined.Email,
                        title = stringResource(R.string.contact_hr_support),
                        subtitle = CompanyConstants.BOOTSTRAPPED_ADMIN_EMAIL,
                        testTag = "contact_hr_support_row",
                        onClick = {
                            openEmailSupport(
                                context = context,
                                subject = "Shubhyog HR — Support Request (${profile.employeeCode})",
                                body = "Hello Shubhyog Associates HR Team,\n\nI need assistance with my Shubhyog HR account (${profile.email}).\n"
                            )
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileActionRow(
                        icon = Icons.Outlined.DeleteForever,
                        iconTint = StatusCrimson,
                        title = stringResource(R.string.request_account_deletion),
                        titleColor = StatusCrimson,
                        subtitle = if (hasPendingDeletionRequest) {
                            "Request submitted — awaiting HR review"
                        } else {
                            "Submit a permanent account & data deletion request"
                        },
                        trailingBadge = if (hasPendingDeletionRequest) "PENDING" else null,
                        testTag = "request_account_deletion_row",
                        onClick = { showDeletionDialog = true }
                    )
                }
            }
        }

        // Sign Out
        item {
            Button(
                onClick = onSignOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sign_out_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StatusCrimson.copy(alpha = 0.12f),
                    contentColor = StatusCrimson
                )
            ) {
                Icon(Icons.Outlined.Logout, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.sign_out), fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (showEditDialog) {
        var name by remember { mutableStateOf(profile.fullName) }
        var phone by remember { mutableStateOf(profile.phone) }
        var address by remember { mutableStateOf(profile.address) }
        var emergency by remember { mutableStateOf(profile.emergencyContact) }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit Personal Details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it.take(100); err = null }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it.take(30) }, label = { Text("Phone Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it.take(300) }, label = { Text("Residential Address") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = emergency, onValueChange = { emergency = it.take(120) }, label = { Text("Emergency Contact") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (err != null) {
                        Text(err!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isBusy,
                    onClick = {
                        if (name.trim().isEmpty()) {
                            err = "Name cannot be empty."
                        } else {
                            showEditDialog = false
                            onUpdateProfile(name, phone, address, emergency)
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            }
        )
    }
    if (showDeletionDialog) {
        val isBootstrappedAdmin = profile.email.equals(
            CompanyConstants.BOOTSTRAPPED_ADMIN_EMAIL,
            ignoreCase = true
        )
        AccountDeletionDialog(
            userEmail = profile.email.ifBlank { "your account" },
            isBootstrappedAdmin = isBootstrappedAdmin,
            alreadyRequested = hasPendingDeletionRequest,
            isBusy = isBusy,
            onDismiss = { showDeletionDialog = false },
            onSubmitRequest = onRequestAccountDeletion
        )
    }
}

@Composable
private fun ProfileActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    iconTint: Color = MaterialTheme.colorScheme.secondary,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    trailingBadge: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = titleColor
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (trailingBadge != null) {
            StatusChip(text = trailingBadge, tone = StatusTone.BRONZE)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ProfileDetailRow(icon: ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
