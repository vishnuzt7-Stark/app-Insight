package com.local.appinsight.model

import android.graphics.drawable.Drawable

enum class TimeRange(val days: Int) {
    TODAY(1),
    LAST_7_DAYS(7),
    LAST_30_DAYS(30)
}

enum class InsightTab {
    ALL,
    MOST_USED,
    RARELY_USED,
    UNUSED,
    HIGH_DATA,
    LOW_DATA
}

enum class UsageCategory {
    MOST_USED,
    REGULAR,
    RARELY_USED,
    UNUSED
}

data class AppUsageInfo(
    val packageName: String,
    val appName: String,
    val uid: Int,
    val isSystemApp: Boolean,
    val icon: Drawable?,
    val usageTimeMillis: Long,
    val lastTimeUsedMillis: Long,
    val wifiBytes: Long,
    val mobileBytes: Long,
    val category: UsageCategory
) {
    val totalDataBytes: Long
        get() = wifiBytes + mobileBytes
}

data class DashboardSummary(
    val totalInstalled: Int,
    val userAppsCount: Int,
    val systemAppsCount: Int,
    val activeAppsCount: Int,
    val rarelyUsedCount: Int,
    val unusedCount: Int,
    val totalUsageMillis: Long,
    val totalWifiBytes: Long,
    val totalMobileBytes: Long,
    val dataAccessLimited: Boolean,
    val apps: List<AppUsageInfo>
) {
    val totalDataBytes: Long
        get() = totalWifiBytes + totalMobileBytes
}
