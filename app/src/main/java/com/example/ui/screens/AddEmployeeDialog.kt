package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.CompanyConstants
import com.example.data.UserProfile
import com.example.data.UserRole
import com.example.util.todayDateKey

@Composable
fun AddEmployeeDialog(
    suggestedEmployeeCode: String,
    managerCandidates: List<UserProfile>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onCreate: (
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
    ) -> Unit
) {
    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var employeeCode by remember { mutableStateOf(suggestedEmployeeCode) }
    var role by remember { mutableStateOf(UserRole.EMPLOYEE) }
    var department by remember { mutableStateOf(CompanyConstants.DEPARTMENTS.firstOrNull() ?: "Operations") }
    var designation by remember { mutableStateOf("Associate") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var emergencyContact by remember { mutableStateOf("") }
    var joinDate by remember { mutableStateOf(todayDateKey()) }
    var salary by remember { mutableStateOf("45000") }
    var annualBal by remember { mutableStateOf("18") }
    var sickBal by remember { mutableStateOf("12") }
    var activeStatus by remember { mutableStateOf("ACTIVE") }
    var reportingManagerId by remember { mutableStateOf<String?>(null) }
    var reportingManagerName by remember { mutableStateOf<String?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Add Employee")
                Text(
                    text = "Pre-fill employee details now. Merge with their account once they sign in with the same email.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it.take(100); validationError = null },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_emp_name_input")
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it.take(150); validationError = null },
                    label = { Text("Google Email Address *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_emp_email_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = employeeCode,
                        onValueChange = { employeeCode = it.take(32); validationError = null },
                        label = { Text("Emp Code *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("add_emp_code_input")
                    )
                    OutlinedTextField(
                        value = joinDate,
                        onValueChange = { joinDate = it.take(10); validationError = null },
                        label = { Text("Join Date") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Role", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UserRole.entries.forEach { r ->
                        FilterChip(
                            selected = role == r,
                            onClick = { role = r },
                            label = { Text(r.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = designation,
                    onValueChange = { designation = it.take(80); validationError = null },
                    label = { Text("Designation *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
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
                    modifier = Modifier.fillMaxWidth().testTag("add_emp_salary_input")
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
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(30) },
                    label = { Text("Phone Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.take(300) },
                    label = { Text("Residential Address") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = emergencyContact,
                    onValueChange = { emergencyContact = it.take(120) },
                    label = { Text("Emergency Contact") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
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
                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                modifier = Modifier.testTag("confirm_add_employee_button"),
                onClick = {
                    val cleanEmail = email.trim()
                    val parsedSalary = salary.toDoubleOrNull()
                    when {
                        fullName.trim().isEmpty() -> validationError = "Full name is required."
                        cleanEmail.length < 3 || !cleanEmail.contains("@") -> validationError = "Enter a valid Google email address."
                        employeeCode.trim().length < 2 -> validationError = "Employee code must be at least 2 characters."
                        designation.trim().isEmpty() -> validationError = "Designation is required."
                        parsedSalary == null || parsedSalary < 0.0 -> validationError = "Enter a valid salary amount."
                        else -> onCreate(
                            fullName.trim(),
                            cleanEmail,
                            employeeCode.trim(),
                            role,
                            department,
                            designation.trim(),
                            phone.trim(),
                            address.trim(),
                            emergencyContact.trim(),
                            joinDate.trim(),
                            parsedSalary,
                            (annualBal.toLongOrNull() ?: 18L).coerceIn(0L, 365L),
                            (sickBal.toLongOrNull() ?: 12L).coerceIn(0L, 365L),
                            activeStatus,
                            reportingManagerId,
                            reportingManagerName
                        )
                    }
                }
            ) {
                Text("Add Employee")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
