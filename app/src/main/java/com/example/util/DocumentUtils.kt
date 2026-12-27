package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.CompanyConstants
import com.example.data.EmployeeDocument
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

val ALLOWED_DOCUMENT_MIME_TYPES = arrayOf(
    "application/pdf",
    "image/jpeg",
    "image/png"
)

data class PickedDocumentPayload(
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray
)

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format(Locale.US, "%.1f MB", bytes.toDouble() / (1024.0 * 1024.0))
    }
}

fun sanitizeDocumentFileName(raw: String, mimeType: String): String {
    val extFallback = when (mimeType) {
        "application/pdf" -> ".pdf"
        "image/jpeg" -> ".jpg"
        "image/png" -> ".png"
        else -> ".bin"
    }
    val cleaned = raw.trim()
        .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
        .replace(Regex("\\s+"), "_")
        .replace(Regex("_+"), "_")
        .trim('_', '.')
        .ifBlank { "document$extFallback" }

    val lower = cleaned.lowercase(Locale.ROOT)
    val hasValidExt = when (mimeType) {
        "application/pdf" -> lower.endsWith(".pdf")
        "image/jpeg" -> lower.endsWith(".jpg") || lower.endsWith(".jpeg")
        "image/png" -> lower.endsWith(".png")
        else -> true
    }
    val withExt = if (hasValidExt) cleaned else "$cleaned$extFallback"
    return if (withExt.length <= 150) {
        withExt
    } else {
        val ext = withExt.substringAfterLast('.', "")
        val suffix = if (ext.isNotEmpty() && ext.length <= 6) ".$ext" else extFallback
        withExt.take(150 - suffix.length) + suffix
    }
}

fun normalizeDocumentMimeType(rawMime: String?, fileName: String): String? {
    val candidate = rawMime?.trim()?.lowercase(Locale.ROOT).orEmpty()
    when (candidate) {
        "application/pdf" -> return "application/pdf"
        "image/jpeg", "image/jpg" -> return "image/jpeg"
        "image/png" -> return "image/png"
    }
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when (ext) {
        "pdf" -> "application/pdf"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        else -> null
    }
}

fun splitBase64IntoChunks(
    encoded: String,
    chunkSize: Int = CompanyConstants.DOCUMENT_CHUNK_CHARS
): List<String> {
    require(encoded.isNotEmpty()) { "Encoded document cannot be empty." }
    require(chunkSize > 0) { "Chunk size must be positive." }
    val chunks = ArrayList<String>((encoded.length + chunkSize - 1) / chunkSize)
    var offset = 0
    while (offset < encoded.length) {
        val end = minOf(offset + chunkSize, encoded.length)
        chunks.add(encoded.substring(offset, end))
        offset = end
    }
    return chunks
}

fun readPickedDocument(context: Context, uri: Uri): Result<PickedDocumentPayload> {
    return try {
        val resolver = context.contentResolver
        var displayName = "document"
        var reportedSize = -1L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0) {
                    cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                }
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    reportedSize = cursor.getLong(sizeIdx)
                }
            }
        }

        if (reportedSize > CompanyConstants.MAX_DOCUMENT_BYTES) {
            return Result.failure(
                IllegalArgumentException(
                    "File is too large (${formatFileSize(reportedSize)}). Maximum allowed size is 4 MB."
                )
            )
        }

        val mimeType = normalizeDocumentMimeType(resolver.getType(uri), displayName)
            ?: return Result.failure(
                IllegalArgumentException("Only PDF, JPG, and PNG files are supported.")
            )

        val bytes = resolver.openInputStream(uri)?.use { input ->
            val maxBytes = CompanyConstants.MAX_DOCUMENT_BYTES
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    return Result.failure(
                        IllegalArgumentException("File exceeds the 4 MB limit. Please compress or pick a smaller file.")
                    )
                }
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        } ?: return Result.failure(IllegalStateException("Could not open the selected file."))

        if (bytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("The selected file is empty."))
        }

        Result.success(
            PickedDocumentPayload(
                fileName = sanitizeDocumentFileName(displayName, mimeType),
                mimeType = mimeType,
                bytes = bytes
            )
        )
    } catch (e: Exception) {
        Result.failure(e)
    }
}

fun encodeDocumentBytesToChunks(bytes: ByteArray): List<String> {
    require(bytes.isNotEmpty() && bytes.size <= CompanyConstants.MAX_DOCUMENT_BYTES) {
        "Document must be between 1 byte and 4 MB."
    }
    val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
    return splitBase64IntoChunks(encoded, CompanyConstants.DOCUMENT_CHUNK_CHARS)
}

fun decodeDocumentChunksToBytes(chunks: List<Pair<Int, String>>): ByteArray {
    require(chunks.isNotEmpty()) { "Document content is missing." }
    val joined = chunks.sortedBy { it.first }.joinToString(separator = "") { it.second }
    return Base64.decode(joined, Base64.NO_WRAP)
}

fun saveAndOpenEmployeeDocument(
    context: Context,
    doc: EmployeeDocument,
    bytes: ByteArray
): Result<Unit> {
    return try {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = sanitizeDocumentFileName(doc.fileName, doc.mimeType)
        val outputFile = File(exportDir, safeName)
        FileOutputStream(outputFile).use { it.write(bytes) }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outputFile
        )

        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, doc.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(viewIntent)
        } catch (_: ActivityNotFoundException) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = doc.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, doc.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Open or save ${doc.title}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }
}

fun shareEmployeeDocumentFile(
    context: Context,
    doc: EmployeeDocument,
    bytes: ByteArray
): Result<Unit> {
    return try {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = sanitizeDocumentFileName(doc.fileName, doc.mimeType)
        val outputFile = File(exportDir, safeName)
        FileOutputStream(outputFile).use { it.write(bytes) }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outputFile
        )

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = doc.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, doc.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Save or share ${doc.title}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }
}
