package com.netpulse.lan.ui

import android.app.Application
import android.content.SharedPreferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.netpulse.lan.model.Device
import com.netpulse.lan.model.NetworkRange
import com.netpulse.lan.network.NetworkScanner
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class NetPulseUiState(
    val startIp: String = "",
    val endIp: String = "",
    val cidr: String = "",
    val searchQuery: String = "",
    val searchHistory: List<String> = emptyList(),
    val rangeHistory: List<NetworkRange> = emptyList(),
    val sortAscending: Boolean = true,
    val devices: List<Device> = emptyList(),
    val customDeviceNames: Map<String, String> = emptyMap(),
    val unresponsiveIps: List<String> = emptyList(),
    val showingUnresponsiveIps: Boolean = false,
    val scanned: Int = 0,
    val total: Int = 0,
    val isScanning: Boolean = false,
    val error: String? = null,
    val selectedDevice: Device? = null,
    val portResult: String? = null
)

class NetPulseViewModel(application: Application) : AndroidViewModel(application) {
    private val scanner = NetworkScanner(application)
    private val preferences: SharedPreferences =
        application.getSharedPreferences(PREFERENCES_NAME, Application.MODE_PRIVATE)
    private val _uiState = MutableStateFlow(
        NetPulseUiState(
            searchHistory = readSearchHistory(),
            rangeHistory = readRangeHistory(),
            customDeviceNames = readDeviceNames()
        )
    )
    val uiState: StateFlow<NetPulseUiState> = _uiState.asStateFlow()
    private var scanJob: Job? = null

    init {
        viewModelScope.launch {
            try {
                val range = scanner.detectWifiRange()
                if (range == null) {
                    _uiState.value = _uiState.value.copy(
                        error = "ไม่พบเครือข่าย Wi-Fi ที่ใช้งานอยู่ กรุณาเชื่อมต่อ Wi-Fi"
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        startIp = range.startIp,
                        endIp = range.endIp,
                        cidr = range.cidr,
                        error = null
                    )
                }
            } catch (exception: SecurityException) {
                _uiState.value = _uiState.value.copy(error = "ไม่สามารถอ่านข้อมูลเครือข่ายได้")
            }
        }
    }

    fun updateRange(startIp: String, endIp: String) {
        _uiState.value = _uiState.value.copy(startIp = startIp, endIp = endIp)
    }

    fun updateSearch(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun saveCurrentSearch() {
        val query = _uiState.value.searchQuery.trim()
        if (query.isEmpty()) return

        val history = (listOf(query) + _uiState.value.searchHistory.filterNot {
            it.equals(query, ignoreCase = true)
        }).take(MAX_SEARCH_HISTORY)
        _uiState.value = _uiState.value.copy(searchHistory = history)
        preferences.edit().putString(SEARCH_HISTORY_KEY, history.joinToString("\n")).apply()
    }

    fun useSearch(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun toggleSortOrder() {
        _uiState.value = _uiState.value.copy(sortAscending = !_uiState.value.sortAscending)
    }

    fun showUnresponsiveIps(show: Boolean) {
        _uiState.value = _uiState.value.copy(showingUnresponsiveIps = show)
    }

    fun scan() {
        scanJob?.cancel()
        val current = _uiState.value
        val startIp = current.startIp.trim()
        val endIp = current.endIp.trim()
        val scanFlow = try {
            scanner.scan(startIp, endIp)
        } catch (exception: IllegalArgumentException) {
            _uiState.value = current.copy(isScanning = false, error = exception.message)
            return
        }
        saveRange(startIp, endIp)
        _uiState.value = current.copy(
            rangeHistory = _uiState.value.rangeHistory,
            devices = emptyList(),
            unresponsiveIps = emptyList(),
            showingUnresponsiveIps = false,
            scanned = 0,
            total = 0,
            isScanning = true,
            error = null,
            portResult = null
        )
        scanJob = viewModelScope.launch {
            try {
                scanFlow.collect { progress ->
                    val latestState = _uiState.value
                    val updatedDevices = progress.device?.let { device ->
                        (latestState.devices.filterNot { it.ipAddress == device.ipAddress } + device)
                            .sortedBy { it.ipAddress.toIpv4Number() }
                    } ?: latestState.devices
                    val updatedUnresponsiveIps = if (progress.device == null) {
                        (latestState.unresponsiveIps + progress.ipAddress)
                            .sortedBy { it.toIpv4Number() }
                    } else {
                        latestState.unresponsiveIps
                    }
                    _uiState.value = _uiState.value.copy(
                        devices = updatedDevices,
                        unresponsiveIps = updatedUnresponsiveIps,
                        scanned = progress.scanned,
                        total = progress.total
                    )
                }
                _uiState.value = _uiState.value.copy(isScanning = false)
            } catch (exception: IllegalArgumentException) {
                _uiState.value = _uiState.value.copy(isScanning = false, error = exception.message)
            } catch (exception: IOException) {
                _uiState.value = _uiState.value.copy(
                    isScanning = false,
                    error = "เกิดข้อผิดพลาดขณะสแกน: ${exception.localizedMessage ?: "I/O error"}"
                )
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        _uiState.value = _uiState.value.copy(isScanning = false)
    }

    fun scanSavedRange(range: NetworkRange) {
        updateRange(range.startIp, range.endIp)
        scan()
    }

    fun selectDevice(device: Device?) {
        _uiState.value = _uiState.value.copy(selectedDevice = device, portResult = null)
    }

    fun saveDeviceName(ipAddress: String, name: String) {
        val trimmedName = name.trim().take(MAX_DEVICE_NAME_LENGTH)
        if (trimmedName.isEmpty()) return

        val names = _uiState.value.customDeviceNames + (ipAddress to trimmedName)
        _uiState.value = _uiState.value.copy(customDeviceNames = names)
        persistDeviceNames(names)
    }

    fun resetDeviceName(ipAddress: String) {
        val names = _uiState.value.customDeviceNames - ipAddress
        _uiState.value = _uiState.value.copy(customDeviceNames = names)
        persistDeviceNames(names)
    }

    fun testPort(port: Int) {
        val device = _uiState.value.selectedDevice ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(portResult = "กำลังตรวจสอบพอร์ต $port…")
            try {
                val isOpen = scanner.checkPort(device.ipAddress, port)
                _uiState.value = _uiState.value.copy(
                    portResult = if (isOpen) "พอร์ต $port เปิดอยู่" else "พอร์ต $port ปิดหรือไม่ตอบสนอง"
                )
            } catch (exception: IllegalArgumentException) {
                _uiState.value = _uiState.value.copy(portResult = exception.message)
            }
        }
    }

    private fun readSearchHistory(): List<String> =
        preferences.getString(SEARCH_HISTORY_KEY, null)
            ?.lineSequence()
            ?.map(String::trim)
            ?.filter(String::isNotEmpty)
            ?.distinctBy(String::lowercase)
            ?.take(MAX_SEARCH_HISTORY)
            ?.toList()
            .orEmpty()

    private fun saveRange(startIp: String, endIp: String) {
        val rangeHistory = (
            listOf(NetworkRange(startIp, endIp, "")) +
                _uiState.value.rangeHistory.filterNot {
                    it.startIp == startIp && it.endIp == endIp
                }
            ).take(MAX_RANGE_HISTORY)
        _uiState.value = _uiState.value.copy(rangeHistory = rangeHistory)
        preferences.edit()
            .putString(
                RANGE_HISTORY_KEY,
                rangeHistory.joinToString("\n") { "${it.startIp},${it.endIp}" }
            )
            .apply()
    }

    private fun readRangeHistory(): List<NetworkRange> =
        preferences.getString(RANGE_HISTORY_KEY, null)
            ?.lineSequence()
            ?.mapNotNull { line ->
                val parts = line.split(',', limit = 2)
                if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                    NetworkRange(parts[0], parts[1], "")
                } else {
                    null
                }
            }
            ?.distinctBy { "${it.startIp},${it.endIp}" }
            ?.take(MAX_RANGE_HISTORY)
            ?.toList()
            .orEmpty()

    private fun readDeviceNames(): Map<String, String> =
        preferences.getStringSet(DEVICE_NAMES_KEY, emptySet())
            .orEmpty()
            .mapNotNull { entry ->
                val parts = entry.split('|', limit = 2)
                if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                    parts[0] to parts[1]
                } else {
                    null
                }
            }
            .toMap()

    private fun persistDeviceNames(names: Map<String, String>) {
        preferences.edit()
            .putStringSet(
                DEVICE_NAMES_KEY,
                names.map { (ipAddress, name) -> "$ipAddress|$name" }.toSet()
            )
            .apply()
    }

    private fun String.toIpv4Number(): Long =
        split('.').fold(0L) { result, octet -> (result shl 8) + octet.toLong() }

    private companion object {
        const val PREFERENCES_NAME = "netpulse_preferences"
        const val SEARCH_HISTORY_KEY = "search_history"
        const val RANGE_HISTORY_KEY = "range_history"
        const val DEVICE_NAMES_KEY = "custom_device_names"
        const val MAX_SEARCH_HISTORY = 8
        const val MAX_RANGE_HISTORY = 8
        const val MAX_DEVICE_NAME_LENGTH = 40
    }
}
