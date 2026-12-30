package com.local.appinsight.data

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process
import com.local.appinsight.model.AppUsageInfo
import com.local.appinsight.model.DashboardSummary
import com.local.appinsight.model.TimeRange
import com.local.appinsight.model.UsageCategory
import java.util.Calendar

class AppStatsRepository(private val context: Context) {

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    fun loadDashboardData(timeRange: TimeRange, includeSystemApps: Boolean): DashboardSummary {
        val pm = context.packageManager
        val allInstalled = pm.getInstalledApplications(PackageManager.GET_META_DATA)

        val userAppsTotal = allInstalled.count { !isSystemPackage(it) }
        val systemAppsTotal = allInstalled.size - userAppsTotal

        val (startTime, endTime) = computeTimeWindow(timeRange)

        // 1. Collect Usage Stats
        val usageMap = queryUsageTimeMillis(startTime, endTime)

        // 2. Collect Network Data Stats (Wi-Fi + Mobile) keyed by UID
        val (wifiByUid, wifiLimited) = queryNetworkBytesByUid(
            ConnectivityManager.TYPE_WIFI,
            startTime,
            endTime
        )
        val (mobileByUid, mobileLimited) = queryNetworkBytesByUid(
            ConnectivityManager.TYPE_MOBILE,
            startTime,
            endTime
        )
        val dataAccessLimited = wifiLimited && mobileLimited

        // Avoid double-counting shared UIDs across multiple packages by counting UID totals once
        val seenWifiUids = mutableSetOf<Int>()
        val seenMobileUids = mutableSetOf<Int>()

        // Thresholds for "Rarely Used" based on selected time window
        val rarelyThresholdMillis = when (timeRange) {
            TimeRange.TODAY -> 2L * 60_000L         // < 2 minutes today
            TimeRange.LAST_7_DAYS -> 10L * 60_000L  // < 10 minutes in 7 days
            TimeRange.LAST_30_DAYS -> 30L * 60_000L // < 30 minutes in 30 days
        }

        val filteredPackages = allInstalled.filter { appInfo ->
            includeSystemApps || !isSystemPackage(appInfo)
        }

        // First pass: map raw usage data
        val rawItems = filteredPackages.map { appInfo ->
            val pkg = appInfo.packageName
            val stats = usageMap[pkg]
            val usageMs = stats?.first ?: 0L
            val lastUsedMs = stats?.second ?: 0L

            val wifiBytes = wifiByUid[appInfo.uid] ?: 0L
            val mobileBytes = mobileByUid[appInfo.uid] ?: 0L

            val label = try {
                pm.getApplicationLabel(appInfo).toString()
            } catch (_: Exception) {
                pkg
            }

            val icon = try {
                pm.getApplicationIcon(appInfo)
            } catch (_: Exception) {
                null
            }

            AppUsageInfo(
                packageName = pkg,
                appName = label,
                uid = appInfo.uid,
                isSystemApp = isSystemPackage(appInfo),
                icon = icon,
                usageTimeMillis = usageMs,
                lastTimeUsedMillis = lastUsedMs,
                wifiBytes = wifiBytes,
                mobileBytes = mobileBytes,
                category = UsageCategory.UNUSED
            )
        }

        // Determine "Most Used" cutoff (top 20% of active apps with > 0 usage, min 10 min for 7d)
        val activeTimesDesc = rawItems
            .map { it.usageTimeMillis }
            .filter { it > rarelyThresholdMillis }
            .sortedDescending()

        val mostUsedCutoff = if (activeTimesDesc.isNotEmpty()) {
            val idx = ((activeTimesDesc.size - 1) * 0.2).toInt()
            activeTimesDesc[idx]
        } else {
            Long.MAX_VALUE
        }

        val categorized = rawItems.map { item ->
            val cat = when {
                item.usageTimeMillis <= 0L -> UsageCategory.UNUSED
                item.usageTimeMillis <= rarelyThresholdMillis -> UsageCategory.RARELY_USED
                item.usageTimeMillis >= mostUsedCutoff -> UsageCategory.MOST_USED
                else -> UsageCategory.REGULAR
            }
            item.copy(category = cat)
        }.sortedByDescending { it.usageTimeMillis }

        var totalWifi = 0L
        var totalMobile = 0L
        for (item in categorized) {
            if (seenWifiUids.add(item.uid)) totalWifi += item.wifiBytes
            if (seenMobileUids.add(item.uid)) totalMobile += item.mobileBytes
        }

        return DashboardSummary(
            totalInstalled = allInstalled.size,
            userAppsCount = userAppsTotal,
            systemAppsCount = systemAppsTotal,
            activeAppsCount = categorized.count { it.usageTimeMillis > 0L },
            rarelyUsedCount = categorized.count { it.category == UsageCategory.RARELY_USED },
            unusedCount = categorized.count { it.category == UsageCategory.UNUSED },
            totalUsageMillis = categorized.sumOf { it.usageTimeMillis },
            totalWifiBytes = totalWifi,
            totalMobileBytes = totalMobile,
            dataAccessLimited = dataAccessLimited,
            apps = categorized
        )
    }

    private fun isSystemPackage(appInfo: ApplicationInfo): Boolean {
        return (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
            (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
    }

    private fun computeTimeWindow(range: TimeRange): Pair<Long, Long> {
        val end = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        when (range) {
            TimeRange.TODAY -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
            }
            TimeRange.LAST_7_DAYS -> cal.add(Calendar.DAY_OF_YEAR, -7)
            TimeRange.LAST_30_DAYS -> cal.add(Calendar.DAY_OF_YEAR, -30)
        }
        return cal.timeInMillis to end
    }

    private fun queryUsageTimeMillis(
        startTime: Long,
        endTime: Long
    ): Map<String, Pair<Long, Long>> {
        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val stats = usageStatsManager.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            startTime,
            endTime
        ) ?: emptyList()

        val result = mutableMapOf<String, Pair<Long, Long>>()
        for (item in stats) {
            if (item.totalTimeInForeground <= 0L && item.lastTimeUsed <= 0L) continue
            val existing = result[item.packageName]
            val totalTime = (existing?.first ?: 0L) + item.totalTimeInForeground
            val lastUsed = maxOf(existing?.second ?: 0L, item.lastTimeUsed)
            result[item.packageName] = totalTime to lastUsed
        }
        return result
    }

    @Suppress("DEPRECATION")
    private fun queryNetworkBytesByUid(
        networkType: Int,
        startTime: Long,
        endTime: Long
    ): Pair<Map<Int, Long>, Boolean> {
        val map = mutableMapOf<Int, Long>()
        return try {
            val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
            val stats = nsm.querySummary(networkType, null, startTime, endTime)
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val uid = bucket.uid
                if (uid >= 0) {
                    val bytes = bucket.rxBytes + bucket.txBytes
                    map[uid] = (map[uid] ?: 0L) + bytes
                }
            }
            stats.close()
            map to false
        } catch (_: SecurityException) {
            map to true
        } catch (_: Exception) {
            map to true
        }
    }
}
