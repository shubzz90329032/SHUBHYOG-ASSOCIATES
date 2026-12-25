package com.example.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.AttendanceRecord
import com.example.data.CompanyConstants
import com.example.data.LeaveRequest
import com.example.data.Payslip
import com.example.data.UserProfile
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun observeNetworkOnline(context: Context): Flow<Boolean> = callbackFlow {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun checkOnline(): Boolean {
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    trySend(checkOnline())

    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            trySend(true)
        }

        override fun onLost(network: Network) {
            trySend(checkOnline())
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            trySend(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
        }
    }

    val request = NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .build()

    val registered = try {
        cm.registerNetworkCallback(request, callback)
        true
    } catch (_: Exception) {
        trySend(true)
        false
    }

    awaitClose {
        if (registered) {
            try {
                cm.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
        }
    }
}

fun formatCurrency(amount: Double): String {
    val fmt = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
    fmt.maximumFractionDigits = 0
    return fmt.format(amount)
}

fun formatHours(hours: Double): String {
    val totalMins = (hours * 60).toInt()
    val h = totalMins / 60
    val m = totalMins % 60
    return "${h}h ${m}m"
}

fun todayDateKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

fun currentPeriodKey(): String = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

fun currentPeriodLabel(): String = SimpleDateFormat("MMMM yyyy", Locale.US).format(Date())

fun daysBetweenInclusive(startDate: String, endDate: String): Long {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val s = sdf.parse(startDate)?.time ?: return 1L
        val e = sdf.parse(endDate)?.time ?: return 1L
        if (e < s) return 1L
        ((e - s) / 86_400_000L) + 1L
    } catch (_: Exception) {
        1L
    }
}

fun isMondayWeeklyOff(date: Date = Date()): Boolean {
    val cal = Calendar.getInstance()
    cal.time = date
    return cal.get(Calendar.DAY_OF_WEEK) == Calendar.MONDAY
}

fun workingDaysBetweenInclusive(startDate: String, endDate: String): Long {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val s = sdf.parse(startDate) ?: return 1L
        val e = sdf.parse(endDate) ?: return 1L
        if (e.before(s)) return 0L
        val cal = Calendar.getInstance()
        cal.time = s
        var workingDays = 0L
        var safety = 0
        while (!cal.time.after(e) && safety < 366) {
            if (cal.get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY) {
                workingDays++
            }
            cal.add(Calendar.DAY_OF_YEAR, 1)
            safety++
        }
        workingDays
    } catch (_: Exception) {
        1L
    }
}

fun isWithinOfficialHours(date: Date = Date()): Boolean {
    val cal = Calendar.getInstance()
    cal.time = date
    val minutesOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val startMinutes = CompanyConstants.SHIFT_START_HOUR * 60 + CompanyConstants.SHIFT_START_MINUTE
    val endMinutes = CompanyConstants.SHIFT_END_HOUR * 60 + CompanyConstants.SHIFT_END_MINUTE
    return minutesOfDay in startMinutes..endMinutes
}

fun officialHoursStatusMessage(date: Date = Date()): String {
    val cal = Calendar.getInstance()
    cal.time = date
    val minutesOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val startMinutes = CompanyConstants.SHIFT_START_HOUR * 60 + CompanyConstants.SHIFT_START_MINUTE
    val endMinutes = CompanyConstants.SHIFT_END_HOUR * 60 + CompanyConstants.SHIFT_END_MINUTE
    return when {
        minutesOfDay < startMinutes ->
            "Login opens at 10:00 AM (Official hours: ${CompanyConstants.SHIFT_HOURS_LABEL})."
        minutesOfDay > endMinutes ->
            "Official hours (${CompanyConstants.SHIFT_HOURS_LABEL}) have ended. Submit a Regularisation request if you missed login."
        else ->
            "Within official login hours (${CompanyConstants.SHIFT_HOURS_LABEL})."
    }
}

fun parseDisplayTimeToDate(dateKey: String, displayTime: String): Date? {
    val cleanTime = displayTime.trim().uppercase(Locale.US)
    if (cleanTime.isEmpty() || !dateKey.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) return null
    val patterns = listOf("yyyy-MM-dd hh:mm a", "yyyy-MM-dd h:mm a", "yyyy-MM-dd HH:mm")
    for (pattern in patterns) {
        try {
            val fmt = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
            val parsed = fmt.parse("$dateKey $cleanTime")
            if (parsed != null) return parsed
        } catch (_: Exception) {
        }
    }
    return null
}

fun calculateHoursBetweenTimes(
    dateKey: String,
    clockInDisplay: String,
    clockOutDisplay: String?
): Double {
    if (clockOutDisplay.isNullOrBlank()) return 0.0
    val inDate = parseDisplayTimeToDate(dateKey, clockInDisplay) ?: return 0.0
    val outDate = parseDisplayTimeToDate(dateKey, clockOutDisplay) ?: return 0.0
    val diffMs = outDate.time - inDate.time
    if (diffMs <= 0L) return 0.0
    val hours = (diffMs / 3_600_000.0).coerceIn(0.0, 24.0)
    return Math.round(hours * 100.0) / 100.0
}

fun exportAndSharePayslipPdf(context: Context, payslip: Payslip): Result<Unit> {
    return try {
        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 portrait
        val page = pdf.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val navy = Color.parseColor("#14213D")
        val bronze = Color.parseColor("#C18651")
        val lightBg = Color.parseColor("#F7F7F4")
        val border = Color.parseColor("#E2DDD3")
        val textDark = Color.parseColor("#141C2B")
        val textMuted = Color.parseColor("#566074")
        val emerald = Color.parseColor("#1E6F50")

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Header banner
        paint.color = navy
        canvas.drawRect(0f, 0f, 595f, 128f, paint)
        paint.color = bronze
        canvas.drawRect(0f, 124f, 595f, 130f, paint)

        paint.color = Color.WHITE
        paint.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        paint.textSize = 26f
        canvas.drawText("SHUBHYOG ASSOCIATES", 40f, 58f, paint)

        paint.color = Color.parseColor("#E3B98D")
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.textSize = 11f
        canvas.drawText("REAL ESTATE DEVELOPMENT  •  OFFICIAL SALARY SLIP", 40f, 82f, paint)

        paint.color = Color.WHITE
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        paint.textSize = 13f
        canvas.drawText("Pay Period: ${payslip.periodMonth}", 40f, 108f, paint)

        // Employee info card
        paint.color = lightBg
        canvas.drawRoundRect(RectF(40f, 156f, 555f, 268f), 10f, 10f, paint)
        paint.color = border
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        canvas.drawRoundRect(RectF(40f, 156f, 555f, 268f), 10f, 10f, paint)
        paint.style = Paint.Style.FILL

        fun drawField(label: String, value: String, x: Float, y: Float) {
            paint.color = textMuted
            paint.textSize = 10f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(label.uppercase(Locale.US), x, y, paint)
            paint.color = textDark
            paint.textSize = 13f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(value, x, y + 18f, paint)
        }

        drawField("Employee Name", payslip.employeeName, 60f, 182f)
        drawField("Employee Code", payslip.employeeCode, 320f, 182f)
        drawField("Department", payslip.department, 60f, 228f)
        drawField("Designation", payslip.designation, 320f, 228f)

        // Attendance summary strip
        drawField("Days Present", "${payslip.daysPresent} days", 60f, 300f)
        drawField("Days Absent", "${payslip.daysAbsent} days", 220f, 300f)
        drawField("Payment Status", payslip.paymentStatus, 380f, 300f)

        // Earnings & Deductions table
        var y = 365f
        paint.color = navy
        canvas.drawRect(40f, y, 555f, y + 32f, paint)
        paint.color = Color.WHITE
        paint.textSize = 11f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("COMPONENT", 58f, y + 20f, paint)
        canvas.drawText("AMOUNT", 470f, y + 20f, paint)
        y += 32f

        fun drawRow(label: String, amount: String, isDeduction: Boolean = false) {
            paint.color = if (isDeduction) Color.parseColor("#FDF7F7") else Color.WHITE
            canvas.drawRect(40f, y, 555f, y + 38f, paint)
            paint.color = border
            canvas.drawLine(40f, y + 38f, 555f, y + 38f, paint)
            paint.color = textDark
            paint.textSize = 12.5f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(label, 58f, y + 24f, paint)
            paint.color = if (isDeduction) Color.parseColor("#A32D35") else textDark
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(amount, 455f, y + 24f, paint)
            y += 38f
        }

        val gross = payslip.basicPay + payslip.hra + payslip.allowances
        drawRow("Basic Salary", formatCurrency(payslip.basicPay))
        drawRow("House Rent Allowance (HRA)", formatCurrency(payslip.hra))
        drawRow("Special / Site Allowances", formatCurrency(payslip.allowances))
        drawRow("Gross Earnings", formatCurrency(gross))
        drawRow("Less: Deductions (PF / Tax / Leave)", "- ${formatCurrency(payslip.deductions)}", isDeduction = true)

        // Net Pay Callout
        y += 28f
        paint.color = Color.parseColor("#E6F4EE")
        canvas.drawRoundRect(RectF(40f, y, 555f, y + 72f), 10f, 10f, paint)
        paint.color = emerald
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        canvas.drawRoundRect(RectF(40f, y, 555f, y + 72f), 10f, 10f, paint)
        paint.style = Paint.Style.FILL

        paint.color = emerald
        paint.textSize = 12f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("NET PAYABLE AMOUNT", 60f, y + 28f, paint)
        paint.textSize = 26f
        canvas.drawText(formatCurrency(payslip.netPay), 60f, y + 56f, paint)

        // Notes & Footer
        if (!payslip.notes.isNullOrBlank()) {
            paint.color = textMuted
            paint.textSize = 11f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
            canvas.drawText("Remarks: ${payslip.notes}", 40f, y + 110f, paint)
        }

        paint.color = textMuted
        paint.textSize = 10f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        canvas.drawText("This is a computer-generated payslip from Shubhyog Associates HR Portal.", 40f, 790f, paint)
        canvas.drawText("Generated on ${SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date())}", 40f, 808f, paint)

        pdf.finishPage(page)

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = "Shubhyog_Payslip_${payslip.employeeCode}_${payslip.periodKey}.pdf"
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(exportDir, safeName)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Shubhyog Associates Payslip - ${payslip.periodMonth}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Download or Share Payslip PDF").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }
}

fun exportAndShareHrCsvReport(
    context: Context,
    employees: List<UserProfile>,
    attendance: List<AttendanceRecord>,
    leaves: List<LeaveRequest>
): Result<Unit> {
    return try {
        val sb = StringBuilder()
        sb.appendLine("SHUBHYOG ASSOCIATES - HR ANALYTICS REPORT")
        sb.appendLine("Generated,${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())}")
        sb.appendLine()
        sb.appendLine("TEAM ROSTER")
        sb.appendLine("EmployeeCode,Name,Email,Role,Department,Designation,Status,MonthlySalary,AnnualLeaveLeft,SickLeaveLeft")
        employees.forEach { emp ->
            sb.appendLine(
                "${csvEsc(emp.employeeCode)},${csvEsc(emp.fullName)},${csvEsc(emp.email)},${emp.role}," +
                    "${csvEsc(emp.department)},${csvEsc(emp.designation)},${emp.activeStatus}," +
                    "${emp.monthlySalary},${emp.annualLeaveBalance},${emp.sickLeaveBalance}"
            )
        }
        sb.appendLine()
        sb.appendLine("ATTENDANCE RECORDS")
        sb.appendLine("Date,Employee,Department,Status,Location,ClockIn,ClockOut,HoursWorked")
        attendance.forEach { rec ->
            sb.appendLine(
                "${rec.dateKey},${csvEsc(rec.employeeName)},${csvEsc(rec.department)},${rec.status}," +
                    "${rec.workLocation},${csvEsc(rec.clockInDisplay)},${csvEsc(rec.clockOutDisplay ?: "-")},${rec.hoursWorked}"
            )
        }
        sb.appendLine()
        sb.appendLine("LEAVE REQUESTS")
        sb.appendLine("Employee,Department,Type,StartDate,EndDate,Days,Status,Reason,ManagerComment")
        leaves.forEach { lr ->
            sb.appendLine(
                "${csvEsc(lr.employeeName)},${csvEsc(lr.department)},${lr.leaveType},${lr.startDate}," +
                    "${lr.endDate},${lr.daysCount},${lr.status},${csvEsc(lr.reason)},${csvEsc(lr.managerComment ?: "")}"
            )
        }

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, "Shubhyog_HR_Report_${todayDateKey()}.csv")
        file.writeText(sb.toString())

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Shubhyog Associates HR Report - ${todayDateKey()}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Export HR Analytics Report (CSV)").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }
}

private fun csvEsc(value: String): String {
    val clean = value.replace("\"", "\"\"")
    return if (clean.contains(",") || clean.contains("\n") || clean.contains("\"")) "\"$clean\"" else clean
}

fun showLocalHrNotification(context: Context, title: String, message: String, id: Int) {
    try {
        val channelId = "shubhyog_hr_alerts"
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Shubhyog HR Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Real-time notifications for time-off approvals, payslips, and attendance."
            }
            manager.createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_shubhyog)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        manager.notify(id, notification)
    } catch (_: SecurityException) {
        // Notification permission not granted on Android 13+; silently handled by in-app center
    } catch (_: Exception) {
    }
}
