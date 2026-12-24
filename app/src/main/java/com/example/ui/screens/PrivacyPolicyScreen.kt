package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.ui.theme.BronzeLight
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.StatusCrimson

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyPolicyScreen(
    onBack: () -> Unit,
    onRequestDeletionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("privacy_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.privacy_policy_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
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
                                .padding(20.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Policy,
                                        contentDescription = null,
                                        tint = BronzeLight,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.company_name),
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "Shubhyog HR Workforce & Payroll Portal",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = BronzeLight
                                )
                                Text(
                                    text = stringResource(R.string.privacy_last_updated),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }
                }

                item {
                    PolicySectionCard(
                        icon = Icons.Outlined.PersonOutline,
                        title = "1. Information We Collect",
                        body = "When you sign in with Google, Shubhyog HR receives your name, email address, unique user ID, and optional profile photo. Inside the app, you or your HR administrator may record phone number, residential address, emergency contact, employee code, department, designation, attendance clock-in/out logs, work location mode (Head Office, Site Visit, or Remote — without GPS tracking), time-off requests, and payroll payslips."
                    )
                }

                item {
                    PolicySectionCard(
                        icon = Icons.Outlined.Description,
                        title = "2. How We Use Your Data",
                        body = "Your information is used strictly for internal workforce management at Shubhyog Associates: authenticating authorized staff, tracking attendance and shift hours, processing leave approvals, generating payslips and HR analytics reports, and sending real-time status notifications."
                    )
                }

                item {
                    PolicySectionCard(
                        icon = Icons.Outlined.Lock,
                        title = "3. Security & Role-Based Access",
                        body = "Data is transmitted over encrypted HTTPS connections and stored in Google Cloud Firestore with strict role-based security rules. Employees can access only their own profile, attendance, leave requests, payslips, and notifications. Company-wide records are accessible exclusively to verified HR Administrators. We never sell, rent, or share employee data with advertisers or third-party data brokers."
                    )
                }

                item {
                    PolicySectionCard(
                        icon = Icons.Outlined.Storage,
                        title = "4. Offline Sync & Exports",
                        body = "To support site visits with limited connectivity, the app maintains an encrypted-by-OS local cache on your device that automatically syncs when back online. Payslip PDFs and HR CSV reports are generated locally and shared through Android's secure FileProvider without requesting broad storage permissions."
                    )
                }

                item {
                    PolicySectionCard(
                        icon = Icons.Outlined.NotificationsActive,
                        title = "5. Device Permissions",
                        body = "Shubhyog HR requests only minimal permissions: Internet and network state for cloud sync, and an optional Notifications permission (Android 13+) for leave approval and payslip alerts. The app does not access your camera, microphone, contacts, GPS location, or photo library."
                    )
                }

                item {
                    PolicySectionCard(
                        icon = Icons.Outlined.GppGood,
                        title = "6. Retention & Account Deletion",
                        body = "Personal profile data is retained while your employment account remains active. You may edit your contact details anytime or submit an account and data deletion request from inside the Profile screen. Once processed by HR Admin, your login profile and non-statutory personal data are removed. Certain payroll or tax records may be retained briefly where required by applicable employment and accounting laws."
                    )
                }

                item {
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
                            Text(
                                text = "7. Contact & Privacy Requests",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "For privacy questions, data correction, or external deletion requests, contact our HR Administrator at ${CompanyConstants.BOOTSTRAPPED_ADMIN_EMAIL}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            OutlinedButton(
                                onClick = {
                                    openEmailSupport(
                                        context = context,
                                        subject = "Shubhyog HR — Privacy Inquiry",
                                        body = "Hello Shubhyog Associates HR Team,\n\nI have a privacy or data request regarding my Shubhyog HR account.\n"
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("privacy_email_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Email HR Privacy Desk")
                            }

                            if (onRequestDeletionClick != null) {
                                Button(
                                    onClick = onRequestDeletionClick,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("privacy_request_deletion_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = StatusCrimson.copy(alpha = 0.12f),
                                        contentColor = StatusCrimson
                                    )
                                ) {
                                    Icon(Icons.Outlined.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.request_account_deletion), fontWeight = FontWeight.SemiBold)
                                }
                            }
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
    title: String,
    body: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun AccountDeletionDialog(
    userEmail: String,
    isBootstrappedAdmin: Boolean,
    alreadyRequested: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmitRequest: (String) -> Unit
) {
    val context = LocalContext.current
    var reason by remember { mutableStateOf("") }
    var confirmed by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.DeleteForever,
                contentDescription = null,
                tint = StatusCrimson
            )
        },
        title = { Text("Request Account Deletion") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when {
                    isBootstrappedAdmin -> {
                        Text(
                            text = "This is the primary HR Administrator account ($userEmail). For security and continuity, it cannot be deleted directly inside the app.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "To transfer admin ownership or decommission this workspace, please email support.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    alreadyRequested -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "Your deletion request has already been logged and sent to HR Admin. You can check updates in your Notifications bell or follow up by email.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = "Submitting this request notifies the Shubhyog Associates HR Admin to permanently delete your app profile and personal data for $userEmail.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Note: Certain statutory payroll or attendance records may be retained briefly where required by law.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it.take(250) },
                            label = { Text("Reason (optional)") },
                            placeholder = { Text("e.g., Leaving company, no longer using app") },
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("deletion_reason_input")
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = confirmed,
                                onCheckedChange = {
                                    confirmed = it
                                    errorText = null
                                },
                                modifier = Modifier.testTag("deletion_confirm_checkbox")
                            )
                            Text(
                                text = "I understand this submits a request to delete my account and associated data.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (errorText != null) {
                            Text(
                                text = errorText!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!isBootstrappedAdmin && !alreadyRequested) {
                Button(
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusCrimson,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("submit_deletion_request_button"),
                    onClick = {
                        if (!confirmed) {
                            errorText = "Please confirm the checkbox before submitting."
                        } else {
                            onDismiss()
                            onSubmitRequest(reason)
                        }
                    }
                ) {
                    Text("Submit Request")
                }
            } else {
                TextButton(
                    onClick = {
                        openEmailSupport(
                            context = context,
                            subject = "Shubhyog HR — Account Deletion Follow-Up ($userEmail)",
                            body = "Hello Shubhyog Associates HR Team,\n\nI am writing regarding account & data deletion for: $userEmail\n"
                        )
                        onDismiss()
                    }
                ) {
                    Text("Email HR")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isBootstrappedAdmin || alreadyRequested) "Close" else "Cancel")
            }
        }
    )
}

fun openEmailSupport(
    context: Context,
    subject: String,
    body: String
) {
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:${CompanyConstants.BOOTSTRAPPED_ADMIN_EMAIL}")
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(
            context,
            "No email app found. Contact ${CompanyConstants.BOOTSTRAPPED_ADMIN_EMAIL}",
            Toast.LENGTH_LONG
        ).show()
    }
}
