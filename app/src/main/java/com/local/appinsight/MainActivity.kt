package com.local.appinsight

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.local.appinsight.data.AppStatsRepository
import com.local.appinsight.model.DashboardSummary
import com.local.appinsight.model.TimeRange
import com.local.appinsight.ui.InsightDashboardScreen
import com.local.appinsight.ui.theme.AppInsightTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var repository: AppStatsRepository

    private var hasPermission by mutableStateOf(false)
    private var isLoading by mutableStateOf(false)
    private var summary by mutableStateOf<DashboardSummary?>(null)
    private var selectedRange by mutableStateOf(TimeRange.LAST_7_DAYS)
    private var includeSystemApps by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = AppStatsRepository(applicationContext)

        setContent {
            AppInsightTheme {
                InsightDashboardScreen(
                    hasPermission = hasPermission,
                    isLoading = isLoading,
                    summary = summary,
                    selectedRange = selectedRange,
                    includeSystemApps = includeSystemApps,
                    onSelectRange = { newRange ->
                        selectedRange = newRange
                        refreshData()
                    },
                    onToggleSystemApps = {
                        includeSystemApps = !includeSystemApps
                        refreshData()
                    },
                    onRequestPermission = { openUsageAccessSettings() },
                    onRefresh = { refreshData() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val granted = repository.hasUsageStatsPermission()
        hasPermission = granted
        if (granted) {
            refreshData()
        }
    }

    private fun refreshData() {
        if (!repository.hasUsageStatsPermission()) {
            hasPermission = false
            return
        }
        isLoading = true
        val rangeSnapshot = selectedRange
        val includeSysSnapshot = includeSystemApps

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                repository.loadDashboardData(rangeSnapshot, includeSysSnapshot)
            }
            summary = result
            isLoading = false
        }
    }

    private fun openUsageAccessSettings() {
        try {
            val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            startActivity(intent)
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
    }
}
