package com.netpulse.lan.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.netpulse.lan.model.Device

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetPulseScreen(viewModel: NetPulseViewModel) {
    val state by viewModel.uiState.collectAsState()
    val clipboard = LocalClipboardManager.current
    val filteredDevices = state.devices.filter { device ->
        val query = state.searchQuery.trim()
        query.isEmpty() ||
            device.ipAddress.contains(query, ignoreCase = true) ||
            device.hostname.contains(query, ignoreCase = true) ||
            (state.customDeviceNames[device.ipAddress]?.contains(query, ignoreCase = true) == true) ||
            device.deviceType.displayName.contains(query, ignoreCase = true) ||
            "online".contains(query, ignoreCase = true) ||
            "ออนไลน์".contains(query, ignoreCase = true)
    }.let { devices ->
        if (state.sortAscending) devices.sortedBy { it.ipAddress.toIpv4Number() }
        else devices.sortedByDescending { it.ipAddress.toIpv4Number() }
    }
    val filteredUnresponsiveIps = state.unresponsiveIps.filter {
        it.contains(state.searchQuery.trim(), ignoreCase = true)
    }.let { ips ->
        if (state.sortAscending) ips.sortedBy { it.toIpv4Number() }
        else ips.sortedByDescending { it.toIpv4Number() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("NetPulse LAN", fontWeight = FontWeight.Bold)
                        Text("สำรวจอุปกรณ์ในเครือข่ายของคุณ", style = MaterialTheme.typography.labelMedium)
                    }
                },
                navigationIcon = {
                    Icon(
                        Icons.Default.Wifi,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, end = 12.dp).size(28.dp)
                    )
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ElevatedCard(colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.NetworkCheck, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            "ช่วง IPv4 ${state.cidr.takeIf { it.isNotBlank() }?.let { "· $it" } ?: ""}",
                            modifier = Modifier.padding(start = 8.dp),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = state.startIp,
                            onValueChange = { viewModel.updateRange(it, state.endIp) },
                            modifier = Modifier.weight(1f),
                            label = { Text("IP เริ่มต้น") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        OutlinedTextField(
                            value = state.endIp,
                            onValueChange = { viewModel.updateRange(state.startIp, it) },
                            modifier = Modifier.weight(1f),
                            label = { Text("IP สิ้นสุด") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                    Button(
                        onClick = { if (state.isScanning) viewModel.stopScan() else viewModel.scan() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (state.isScanning) {
                            Text("หยุดสแกน")
                        } else {
                            Icon(Icons.Default.NetworkCheck, contentDescription = null)
                            Text("  สแกน / สแกนอีกครั้ง")
                        }
                    }
                }
            }

            state.error?.let { error ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Text(
                        error,
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearch,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("ค้นหา IP, ชื่อเครื่อง หรือสถานะ") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = viewModel::saveCurrentSearch) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = "บันทึกคำค้น")
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(onSearch = { viewModel.saveCurrentSearch() })
            )
            if (state.searchHistory.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("คำค้นที่บันทึกไว้ · แตะเพื่อค้นหาทันที", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.searchHistory, key = { it }) { query ->
                            AssistChip(
                                onClick = { viewModel.useSearch(query) },
                                label = { Text(query) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
                            )
                        }
                    }
                }
            }
            if (state.rangeHistory.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("ช่วง IP ที่เคยสแกน · แตะเพื่อสแกนซ้ำ", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(
                            state.rangeHistory,
                            key = { "${it.startIp}-${it.endIp}" }
                        ) { range ->
                            AssistChip(
                                onClick = { viewModel.scanSavedRange(range) },
                                label = { Text("${range.startIp} – ${range.endIp}") },
                                leadingIcon = { Icon(Icons.Default.Wifi, contentDescription = null) }
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (state.showingUnresponsiveIps) "IP ที่ไม่พบการตอบกลับ" else "อุปกรณ์ออนไลน์",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (state.showingUnresponsiveIps) {
                            "${filteredUnresponsiveIps.size} IP"
                        } else {
                            "${filteredDevices.size} เครื่อง"
                        },
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(
                        onClick = viewModel::toggleSortOrder,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Sort,
                            contentDescription = if (state.sortAscending) {
                                "เรียง IP จากน้อยไปมาก"
                            } else {
                                "เรียง IP จากมากไปน้อย"
                            }
                        )
                    }
                    Text(
                        if (state.sortAscending) "IP ↑" else "IP ↓",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            if (state.isScanning) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        "  กำลังตรวจสอบ ${state.scanned}/${state.total}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else if (state.total > 0) {
                Text("สแกนเสร็จแล้ว ${state.scanned}/${state.total} IP", style = MaterialTheme.typography.bodySmall)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !state.showingUnresponsiveIps,
                    onClick = { viewModel.showUnresponsiveIps(false) },
                    label = { Text("ออนไลน์ ${state.devices.size}") }
                )
                FilterChip(
                    selected = state.showingUnresponsiveIps,
                    onClick = { viewModel.showUnresponsiveIps(true) },
                    label = { Text("อาจว่าง ${state.unresponsiveIps.size}") }
                )
            }

            if (state.showingUnresponsiveIps) {
                Text(
                    "รายการนี้คือ IP ที่ไม่ตอบกลับการตรวจสอบ อุปกรณ์ที่บล็อกการตรวจสอบอาจแสดงเป็น IP ที่อาจว่าง",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (state.showingUnresponsiveIps && filteredUnresponsiveIps.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.Devices, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (state.isScanning) "กำลังตรวจสอบ IP ที่เหลือ…" else "ไม่พบ IP ที่ไม่มีการตอบกลับ",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (state.showingUnresponsiveIps) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredUnresponsiveIps, key = { it }) { ipAddress ->
                        UnresponsiveIpRow(ipAddress)
                    }
                }
            } else if (filteredDevices.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.Devices, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (state.isScanning) "กำลังค้นหาอุปกรณ์…" else "ยังไม่พบอุปกรณ์ออนไลน์",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredDevices, key = { it.ipAddress }) { device ->
                        DeviceRow(
                            device = device,
                            displayName = state.customDeviceNames[device.ipAddress]
                                ?: device.defaultDisplayName(),
                            onClick = { viewModel.selectDevice(device) }
                        )
                    }
                }
            }
        }
    }

    state.selectedDevice?.let { device ->
        ModalBottomSheet(onDismissRequest = { viewModel.selectDevice(null) }) {
            DeviceDetails(
                device = device,
                displayName = state.customDeviceNames[device.ipAddress] ?: device.defaultDisplayName(),
                hasCustomName = state.customDeviceNames.containsKey(device.ipAddress),
                portResult = state.portResult,
                onCopy = { clipboard.setText(AnnotatedString(it)) },
                onTestPort = viewModel::testPort,
                onSaveName = { viewModel.saveDeviceName(device.ipAddress, it) },
                onResetName = { viewModel.resetDeviceName(device.ipAddress) }
            )
        }
    }
}

@Composable
private fun DeviceRow(device: Device, displayName: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(device.ipAddress, fontWeight = FontWeight.SemiBold)
                Text(
                    "ชื่ออุปกรณ์: $displayName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    device.deviceType.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${device.latencyMs} ms", style = MaterialTheme.typography.labelLarge)
                Text("ออนไลน์", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun UnresponsiveIpRow(ipAddress: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(ipAddress, fontWeight = FontWeight.SemiBold)
                Text(
                    "ไม่พบอุปกรณ์ตอบกลับ · อาจว่าง",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DeviceDetails(
    device: Device,
    displayName: String,
    hasCustomName: Boolean,
    portResult: String?,
    onCopy: (String) -> Unit,
    onTestPort: (Int) -> Unit,
    onSaveName: (String) -> Unit,
    onResetName: () -> Unit
) {
    var showNameDialog by remember(device.ipAddress) { mutableStateOf(false) }
    var nameDraft by remember(device.ipAddress, displayName) { mutableStateOf(displayName) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("รายละเอียดอุปกรณ์", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("ระบบโดยประมาณ: ${device.deviceType.displayName}", style = MaterialTheme.typography.bodyMedium)
        DetailLine("IP Address", device.ipAddress, onCopy)
        DetailLine("ชื่อที่แสดง", displayName, onCopy)
        DetailLine("Hostname", device.hostname, onCopy)
        DetailLine("Latency", "${device.latencyMs} ms", onCopy)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { showNameDialog = true }) {
                Text("แก้ไขชื่ออุปกรณ์")
            }
            if (hasCustomName) {
                TextButton(onClick = {
                    onResetName()
                    nameDraft = device.defaultDisplayName()
                }) {
                    Text("คืนชื่อเดิม")
                }
            }
        }
        Text(
            if (device.openPorts.isEmpty()) "ไม่พบพอร์ตที่เปิดจากชุดตรวจสอบเบื้องต้น"
            else "พอร์ตที่ตรวจพบ: ${device.openPorts.sorted().joinToString()}",
            style = MaterialTheme.typography.bodyMedium
        )
        HorizontalDivider()
        Text("ทดสอบพอร์ตพื้นฐาน", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(80, 443, 445, 3389).forEach { port ->
                OutlinedButton(onClick = { onTestPort(port) }) {
                    Text("$port")
                }
            }
        }
        portResult?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        Text(
            "การทดสอบพอร์ตเป็นการเชื่อมต่อ TCP จากอุปกรณ์นี้ และผลลัพธ์อาจถูกกรองโดยไฟร์วอลล์",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (showNameDialog) {
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            title = { Text("ตั้งชื่ออุปกรณ์") },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it.take(40) },
                    label = { Text("ชื่อที่ต้องการแสดง") },
                    supportingText = { Text("${nameDraft.length}/40") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    enabled = nameDraft.isNotBlank(),
                    onClick = {
                        onSaveName(nameDraft)
                        showNameDialog = false
                    }
                ) {
                    Text("บันทึก")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNameDialog = false }) {
                    Text("ยกเลิก")
                }
            }
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String, onCopy: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
        IconButton(onClick = { onCopy(value) }) {
            Icon(Icons.Default.ContentCopy, contentDescription = "คัดลอก $label")
        }
    }
}

private fun String.toIpv4Number(): Long =
    split('.').fold(0L) { result, octet -> (result shl 8) + octet.toLong() }

private fun Device.defaultDisplayName(): String =
    hostname.takeUnless { it == "ไม่ทราบชื่อ" } ?: "อุปกรณ์ $ipAddress"
