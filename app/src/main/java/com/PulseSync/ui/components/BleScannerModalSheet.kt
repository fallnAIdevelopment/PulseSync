package com.PulseSync.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.PulseSync.ble.BleConnectionState
import com.PulseSync.ble.BleDeviceUi
import com.PulseSync.ui.theme.AcousticCyan
import com.PulseSync.ui.theme.CardiacCoral
import com.PulseSync.ui.theme.HairlineBorder
import com.PulseSync.ui.theme.StudioSurface
import com.PulseSync.ui.theme.StudioSurfaceElevated
import com.PulseSync.ui.theme.TelemetryAmber
import com.PulseSync.ui.theme.VagalEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BleScannerModalSheet(
    bleAvailable: Boolean,
    bluetoothEnabled: Boolean,
    hasPermissions: Boolean,
    connectionState: BleConnectionState,
    discoveredDevices: List<BleDeviceUi>,
    onRequestPermissions: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onSelectDevice: (BleDeviceUi) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bluetooth,
                        contentDescription = "Bluetooth LE Heart Rate Scanner",
                        tint = AcousticCyan
                    )
                    Column {
                        Text(
                            text = "BLE Heart Rate Monitors",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Standard GATT Service 0x180D with RR-Intervals",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (connectionState is BleConnectionState.Connected) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = VagalEmerald.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, VagalEmerald.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BluetoothConnected,
                                contentDescription = "Connected sensor",
                                tint = VagalEmerald
                            )
                            Column {
                                Text(
                                    text = connectionState.deviceName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = buildString {
                                        append(connectionState.address)
                                        connectionState.batteryPercent?.let { append(" • $it% battery") }
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VagalEmerald
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onDisconnect,
                            modifier = Modifier.testTag("ble_disconnect_button")
                        ) {
                            Text("Disconnect")
                        }
                    }
                }
            }

            when {
                !bleAvailable -> {
                    StatusBannerCard(
                        icon = Icons.Rounded.BluetoothDisabled,
                        tint = TelemetryAmber,
                        title = "Bluetooth LE Hardware Unavailable",
                        body = "This device or emulator does not report Bluetooth Low Energy hardware support. Connect a physical Android device with BLE to pair a chest strap or armband."
                    )
                }
                !bluetoothEnabled -> {
                    StatusBannerCard(
                        icon = Icons.Rounded.BluetoothDisabled,
                        tint = TelemetryAmber,
                        title = "Bluetooth Radio Is Off",
                        body = "Turn on Bluetooth in Android system settings, then tap Scan for Sensors."
                    )
                }
                !hasPermissions -> {
                    StatusBannerCard(
                        icon = Icons.Rounded.Bluetooth,
                        tint = AcousticCyan,
                        title = "Nearby Bluetooth Permission Needed",
                        body = "PulseSync requires Bluetooth scan and connect access solely to discover and read your heart rate monitor."
                    )
                    Button(
                        onClick = onRequestPermissions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("ble_grant_permission_button")
                    ) {
                        Text("Grant Bluetooth Access")
                    }
                }
            }

            if (connectionState is BleConnectionState.Error) {
                Text(
                    text = connectionState.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CardiacCoral
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isScanning = connectionState is BleConnectionState.Scanning
                Button(
                    onClick = { if (isScanning) onStopScan() else onStartScan() },
                    enabled = bleAvailable && bluetoothEnabled,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isScanning) StudioSurfaceElevated else AcousticCyan,
                        contentColor = if (isScanning) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("ble_scan_toggle_button")
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = AcousticCyan
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Stop Scanning")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Scan for Sensors")
                    }
                }
            }

            if (discoveredDevices.isEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = StudioSurfaceElevated,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (connectionState is BleConnectionState.Scanning) {
                                "Listening for BLE Heart Rate advertisements…"
                            } else {
                                "No sensors listed yet"
                            },
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Put on your chest strap or optical armband so it begins broadcasting 0x180D packets, then scan.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(discoveredDevices, key = { it.address }) { device ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = StudioSurfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (device.advertisesHeartRate) CardiacCoral.copy(alpha = 0.5f) else HairlineBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectDevice(device) }
                                .testTag("ble_device_${device.address}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (device.advertisesHeartRate) {
                                            Icons.Rounded.Favorite
                                        } else {
                                            Icons.Rounded.Bluetooth
                                        },
                                        contentDescription = null,
                                        tint = if (device.advertisesHeartRate) CardiacCoral else AcousticCyan
                                    )
                                    Column {
                                        Text(
                                            text = device.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${device.address} • ${device.rssi} dBm" +
                                                if (device.advertisesHeartRate) " • HR 0x180D" else "",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = "Connect",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AcousticCyan
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBannerCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    title: String,
    body: String
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = tint.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = tint)
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
