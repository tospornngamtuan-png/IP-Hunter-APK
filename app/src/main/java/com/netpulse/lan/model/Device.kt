package com.netpulse.lan.model

data class Device(
    val ipAddress: String,
    val hostname: String,
    val latencyMs: Long,
    val openPorts: Set<Int> = emptySet(),
    val deviceType: DeviceType = DeviceType.UNKNOWN
)

enum class DeviceType(val displayName: String) {
    ANDROID("Android (คาดเดา)"),
    IOS("iOS (คาดเดา)"),
    WINDOWS("Windows (คาดเดา)"),
    MACOS("macOS (คาดเดา)"),
    LINUX("Linux (คาดเดา)"),
    UNKNOWN("อื่นๆ / ไม่ทราบ")
}

data class ScanProgress(
    val scanned: Int,
    val total: Int,
    val ipAddress: String,
    val device: Device? = null
)

data class NetworkRange(
    val startIp: String,
    val endIp: String,
    val cidr: String
)
