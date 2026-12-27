package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.CompanyConstants
import com.example.data.OfficeLocationConfig
import com.example.util.fetchCurrentDeviceLocation
import com.example.util.geocodeAddressToCoordinates
import com.example.util.hasPreciseLocationPermission
import com.example.util.parseCoordinatesInput
import com.example.util.reverseGeocodeCoordinates
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun OfficeLocationDialog(
    currentConfig: OfficeLocationConfig?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        officeName: String,
        officeAddress: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Double,
        enforceGeofence: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var officeName by remember(currentConfig) {
        mutableStateOf(currentConfig?.officeName?.ifBlank { "Shubhyog Associates Head Office" } ?: "Shubhyog Associates Head Office")
    }
    var officeAddress by remember(currentConfig) {
        mutableStateOf(currentConfig?.officeAddress.orEmpty())
    }
    var latText by remember(currentConfig) {
        mutableStateOf(
            if (currentConfig?.isConfigured == true) {
                String.format(Locale.US, "%.6f", currentConfig.latitude)
            } else ""
        )
    }
    var lngText by remember(currentConfig) {
        mutableStateOf(
            if (currentConfig?.isConfigured == true) {
                String.format(Locale.US, "%.6f", currentConfig.longitude)
            } else ""
        )
    }
    var radiusText by remember(currentConfig) {
        val r = currentConfig?.radiusMeters ?: CompanyConstants.DEFAULT_GEOFENCE_RADIUS_METERS
        mutableStateOf(r.toInt().toString())
    }
    var enforceGeofence by remember(currentConfig) {
        mutableStateOf(currentConfig?.enforceGeofence ?: true)
    }

    var isResolving by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun captureCurrentGps() {
        scope.launch {
            isResolving = true
            errorMessage = null
            statusMessage = "Reading precise GPS location…"
            val res = fetchCurrentDeviceLocation(context)
            res.onSuccess { fix ->
                latText = String.format(Locale.US, "%.6f", fix.latitude)
                lngText = String.format(Locale.US, "%.6f", fix.longitude)
                val resolvedAddr = reverseGeocodeCoordinates(context, fix.latitude, fix.longitude)
                if (!resolvedAddr.isNullOrBlank()) {
                    officeAddress = resolvedAddr
                }
                statusMessage = "Captured GPS (±${fix.accuracyMeters.toInt()} m)."
            }.onFailure { e ->
                statusMessage = null
                errorMessage = e.message ?: "Unable to read GPS location."
            }
            isResolving = false
        }
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val fineGranted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (fineGranted) {
            captureCurrentGps()
        } else {
            errorMessage = "Allow Precise Location to capture your office coordinates."
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isBusy && !isResolving) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Text("Office Geofence Setup")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Attendance clock-in will only be allowed inside this circle around your office.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = officeName,
                    onValueChange = { officeName = it.take(120); errorMessage = null },
                    label = { Text("Office Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("office_name_input")
                )

                OutlinedTextField(
                    value = officeAddress,
                    onValueChange = { raw ->
                        officeAddress = raw.take(300)
                        errorMessage = null
                        parseCoordinatesInput(raw)?.let { (lat, lng) ->
                            latText = String.format(Locale.US, "%.6f", lat)
                            lngText = String.format(Locale.US, "%.6f", lng)
                            statusMessage = "Coordinates detected from input."
                        }
                    },
                    label = { Text("Office Address or Google Maps Link") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("office_address_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isResolving = true
                                errorMessage = null
                                statusMessage = "Looking up address…"
                                val res = geocodeAddressToCoordinates(context, officeAddress)
                                res.onSuccess { (lat, lng) ->
                                    latText = String.format(Locale.US, "%.6f", lat)
                                    lngText = String.format(Locale.US, "%.6f", lng)
                                    statusMessage = "Coordinates found for address."
                                }.onFailure { e ->
                                    statusMessage = null
                                    errorMessage = e.message ?: "Address not found."
                                }
                                isResolving = false
                            }
                        },
                        enabled = !isResolving && !isBusy,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("find_office_address_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Find", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = {
                            if (hasPreciseLocationPermission(context)) {
                                captureCurrentGps()
                            } else {
                                locationPermLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        enabled = !isResolving && !isBusy,
                        modifier = Modifier.weight(1.3f).height(48.dp).testTag("use_current_gps_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Use My GPS", maxLines = 1)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it.take(20); errorMessage = null },
                        label = { Text("Latitude") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("office_lat_input")
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it.take(20); errorMessage = null },
                        label = { Text("Longitude") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("office_lng_input")
                    )
                }

                OutlinedTextField(
                    value = radiusText,
                    onValueChange = { radiusText = it.filter { ch -> ch.isDigit() }.take(4); errorMessage = null },
                    label = { Text("Allowed Radius (meters)") },
                    supportingText = { Text("Recommended: 200 m (range 25 – 5000 m)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("office_radius_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Enforce Office Circle",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Block clock-in outside the radius",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = enforceGeofence,
                        onCheckedChange = { enforceGeofence = it },
                        modifier = Modifier.testTag("office_geofence_switch")
                    )
                }

                if (isResolving) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(statusMessage ?: "Working…", style = MaterialTheme.typography.bodySmall)
                    }
                } else if (statusMessage != null) {
                    Text(
                        text = statusMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy && !isResolving,
                onClick = {
                    val lat = latText.trim().toDoubleOrNull()
                    val lng = lngText.trim().toDoubleOrNull()
                    val rad = radiusText.trim().toDoubleOrNull()
                    when {
                        officeName.trim().isEmpty() -> errorMessage = "Enter an office name."
                        lat == null || lng == null -> errorMessage = "Tap Find or Use My GPS to set valid coordinates."
                        lat !in -90.0..90.0 || lng !in -180.0..180.0 || (lat == 0.0 && lng == 0.0) ->
                            errorMessage = "Enter valid latitude and longitude values."
                        rad == null || rad < 25.0 || rad > 5000.0 ->
                            errorMessage = "Radius must be between 25 and 5000 meters."
                        else -> onSave(
                            officeName.trim(),
                            officeAddress.trim(),
                            lat,
                            lng,
                            rad,
                            enforceGeofence
                        )
                    }
                },
                modifier = Modifier.testTag("save_office_location_button")
            ) {
                Text("Save Office")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isBusy && !isResolving,
                onClick = onDismiss
            ) { Text("Cancel") }
        }
    )
}
