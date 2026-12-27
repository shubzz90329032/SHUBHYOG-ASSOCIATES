package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CompanyConstants
import com.example.data.DocumentCategory
import com.example.data.EmployeeDocument
import com.example.data.UserProfile
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusChip
import com.example.ui.components.StatusTone
import com.example.util.ALLOWED_DOCUMENT_MIME_TYPES
import com.example.util.PickedDocumentPayload
import com.example.util.formatFileSize
import com.example.util.readPickedDocument
import java.text.SimpleDateFormat
import java.util.Locale

private fun categoryIcon(category: DocumentCategory, mimeType: String): ImageVector {
    return when {
        mimeType == "application/pdf" && category == DocumentCategory.SALARY_SLIP -> Icons.Outlined.ReceiptLong
        mimeType == "application/pdf" -> Icons.Outlined.PictureAsPdf
        mimeType.startsWith("image/") -> Icons.Outlined.Image
        category == DocumentCategory.OFFER_LETTER || category == DocumentCategory.APPOINTMENT_LETTER -> Icons.Outlined.WorkOutline
        category == DocumentCategory.ID_PROOF -> Icons.Outlined.Badge
        category == DocumentCategory.POLICY -> Icons.Outlined.Policy
        else -> Icons.Outlined.Description
    }
}

private fun formatUploadDate(doc: EmployeeDocument): String {
    val date = doc.createdAt?.toDate() ?: return "Recently uploaded"
    return SimpleDateFormat("dd MMM yyyy", Locale.US).format(date)
}

@Composable
fun DocumentsListContent(
    documents: List<EmployeeDocument>,
    title: String,
    subtitle: String,
    isAdminView: Boolean,
    isBusy: Boolean,
    onDownload: (EmployeeDocument) -> Unit,
    onShare: (EmployeeDocument) -> Unit,
    onUploadClick: (() -> Unit)? = null,
    onDeleteClick: ((EmployeeDocument) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<DocumentCategory?>(null) }

    val filteredDocs = remember(documents, selectedCategory) {
        if (selectedCategory == null) documents
        else documents.filter { it.parsedCategory == selectedCategory }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(title = title, subtitle = subtitle)
        }

        if (isAdminView && onUploadClick != null) {
            item {
                Button(
                    onClick = onUploadClick,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("upload_document_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Upload Document (PDF / Image)", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All (${documents.size})") },
                        modifier = Modifier.height(48.dp)
                    )
                }
                items(DocumentCategory.entries) { cat ->
                    val count = documents.count { it.parsedCategory == cat }
                    if (count > 0 || isAdminView) {
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            label = { Text(if (count > 0) "${cat.label} ($count)" else cat.label) },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
            }
        }

        if (filteredDocs.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.FolderOpen,
                    title = if (isAdminView) "No documents uploaded yet" else "No documents available yet",
                    message = if (isAdminView) {
                        "Upload salary slips, offer letters, appointment letters, or company policies for any employee or the entire team."
                    } else {
                        "Documents shared by HR Admin (salary slips, offer letters, policies, and ID records) will appear here for download."
                    }
                )
            }
        } else {
            items(filteredDocs, key = { it.id.ifBlank { "${it.userId}_${it.title}_${it.fileName}" } }) { doc ->
                EmployeeDocumentCard(
                    doc = doc,
                    isAdminView = isAdminView,
                    isBusy = isBusy,
                    onDownload = { onDownload(doc) },
                    onShare = { onShare(doc) },
                    onDelete = onDeleteClick?.let { handler -> { handler(doc) } }
                )
            }
        }
    }
}

@Composable
private fun EmployeeDocumentCard(
    doc: EmployeeDocument,
    isAdminView: Boolean,
    isBusy: Boolean,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val fileTypeLabel = when (doc.mimeType) {
        "application/pdf" -> "PDF"
        "image/jpeg" -> "JPG"
        "image/png" -> "PNG"
        else -> "FILE"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("document_card_${doc.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon(doc.parsedCategory, doc.mimeType),
                        contentDescription = doc.parsedCategory.label,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = doc.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${doc.fileName} • ${formatFileSize(doc.sizeBytes)} • $fileTypeLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("delete_document_button_${doc.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete document",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusChip(
                    text = doc.parsedCategory.label,
                    tone = if (doc.parsedCategory == DocumentCategory.SALARY_SLIP) StatusTone.EMERALD else StatusTone.NAVY
                )
                if (doc.isCompanyWide) {
                    StatusChip(text = "All Team", tone = StatusTone.AMBER)
                } else if (isAdminView) {
                    StatusChip(text = doc.employeeName, tone = StatusTone.SLATE)
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = formatUploadDate(doc),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!doc.notes.isNullOrBlank()) {
                Text(
                    text = doc.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDownload,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("download_document_button_${doc.id}")
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Download & Open", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onShare,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("share_document_button_${doc.id}")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = "Save or share ${doc.title}", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadDocumentDialog(
    employees: List<UserProfile>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onUpload: (
        targetUserId: String,
        targetEmployeeName: String,
        category: DocumentCategory,
        title: String,
        fileName: String,
        mimeType: String,
        rawBytes: ByteArray,
        notes: String
    ) -> Unit
) {
    val context = LocalContext.current
    var recipientExpanded by remember { mutableStateOf(false) }
    var categoryExpanded by remember { mutableStateOf(false) }

    val recipientOptions = remember(employees) {
        val allOption = CompanyConstants.ALL_EMPLOYEES_DOC_TARGET to "All Employees (Company-Wide)"
        val staffOptions = employees
            .sortedBy { it.fullName.lowercase(Locale.ROOT) }
            .map { emp ->
                val suffix = if (emp.employeeCode.isNotBlank()) " (${emp.employeeCode})" else ""
                emp.userId to "${emp.fullName.ifBlank { emp.email }}$suffix"
            }
        listOf(allOption) + staffOptions
    }

    var selectedRecipient by remember { mutableStateOf(recipientOptions.first()) }
    var selectedCategory by remember { mutableStateOf(DocumentCategory.SALARY_SLIP) }
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var pickedFile by remember { mutableStateOf<PickedDocumentPayload?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val result = readPickedDocument(context, uri)
        result.onSuccess { payload ->
            pickedFile = payload
            errorMessage = null
            if (title.isBlank()) {
                title = payload.fileName
                    .substringBeforeLast('.')
                    .replace('_', ' ')
                    .trim()
                    .take(120)
            }
        }.onFailure { err ->
            pickedFile = null
            errorMessage = err.localizedMessage ?: "Could not read selected file."
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("Upload Employee Document") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = recipientExpanded,
                    onExpandedChange = { recipientExpanded = !recipientExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedRecipient.second,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Recipient") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = recipientExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = recipientExpanded,
                        onDismissRequest = { recipientExpanded = false }
                    ) {
                        recipientOptions.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.second, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                onClick = {
                                    selectedRecipient = option
                                    recipientExpanded = false
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = categoryExpanded,
                    onExpandedChange = { categoryExpanded = !categoryExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedCategory.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Document Type") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = categoryExpanded,
                        onDismissRequest = { categoryExpanded = false }
                    ) {
                        DocumentCategory.entries.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.label) },
                                onClick = {
                                    selectedCategory = cat
                                    categoryExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it.take(120)
                        errorMessage = null
                    },
                    label = { Text("Document Title *") },
                    placeholder = { Text("e.g., Dec 2026 Salary Slip or Offer Letter") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("doc_title_input")
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(300) },
                    label = { Text("Notes (optional)") },
                    placeholder = { Text("Any brief instructions for the employee") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (pickedFile == null) {
                            Text(
                                text = "Accepted: PDF, JPG, or PNG (Max 4 MB)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AttachFile,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pickedFile?.fileName.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatFileSize(pickedFile?.bytes?.size?.toLong() ?: 0L),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { pickedFile = null }) {
                                    Text("Clear")
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { pickerLauncher.launch(ALLOWED_DOCUMENT_MIME_TYPES) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("choose_document_file_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Outlined.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (pickedFile == null) "Choose File" else "Change File")
                        }
                    }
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
                onClick = {
                    val file = pickedFile
                    when {
                        title.trim().isEmpty() -> errorMessage = "Please enter a document title."
                        file == null -> errorMessage = "Please choose a PDF, JPG, or PNG file."
                        else -> {
                            val cleanEmpName = if (selectedRecipient.first == CompanyConstants.ALL_EMPLOYEES_DOC_TARGET) {
                                "All Employees"
                            } else {
                                employees.firstOrNull { it.userId == selectedRecipient.first }
                                    ?.fullName
                                    ?.ifBlank { selectedRecipient.second }
                                    ?: selectedRecipient.second
                            }
                            onUpload(
                                selectedRecipient.first,
                                cleanEmpName,
                                selectedCategory,
                                title.trim(),
                                file.fileName,
                                file.mimeType,
                                file.bytes,
                                notes.trim()
                            )
                        }
                    }
                },
                modifier = Modifier.testTag("confirm_upload_document_button")
            ) {
                Text("Upload")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) {
                Text("Cancel")
            }
        }
    )
}
