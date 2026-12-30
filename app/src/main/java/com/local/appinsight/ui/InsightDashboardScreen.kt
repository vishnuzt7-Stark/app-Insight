package com.local.appinsight.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.local.appinsight.R
import com.local.appinsight.model.AppUsageInfo
import com.local.appinsight.model.DashboardSummary
import com.local.appinsight.model.InsightTab
import com.local.appinsight.model.TimeRange
import com.local.appinsight.model.UsageCategory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightDashboardScreen(
    hasPermission: Boolean,
    isLoading: Boolean,
    summary: DashboardSummary?,
    selectedRange: TimeRange,
    includeSystemApps: Boolean,
    onSelectRange: (TimeRange) -> Unit,
    onToggleSystemApps: () -> Unit,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(InsightTab.MOST_USED) }
    var searchQuery by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.offline_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    if (hasPermission) {
                        IconButton(onClick = onRefresh) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.refresh)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        if (!hasPermission) {
            PermissionPromptView(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                onGrantClick = onRequestPermission
            )
            return@Scaffold
        }

        if (isLoading || summary == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        val displayedApps = remember(summary, selectedTab, searchQuery) {
            val baseList = when (selectedTab) {
                InsightTab.ALL -> summary.apps
                InsightTab.MOST_USED -> summary.apps
                    .filter { it.usageTimeMillis > 0L }
                    .sortedByDescending { it.usageTimeMillis }
                InsightTab.RARELY_USED -> summary.apps
                    .filter { it.category == UsageCategory.RARELY_USED }
                    .sortedBy { it.usageTimeMillis }
                InsightTab.UNUSED -> summary.apps
                    .filter { it.category == UsageCategory.UNUSED }
                    .sortedBy { it.appName.lowercase(Locale.getDefault()) }
                InsightTab.HIGH_DATA -> summary.apps
                    .filter { it.totalDataBytes > 0L }
                    .sortedByDescending { it.totalDataBytes }
                InsightTab.LOW_DATA -> summary.apps
                    .sortedBy { it.totalDataBytes }
            }

            if (searchQuery.isBlank()) {
                baseList
            } else {
                val q = searchQuery.trim().lowercase(Locale.getDefault())
                baseList.filter {
                    it.appName.lowercase(Locale.getDefault()).contains(q) ||
                        it.packageName.lowercase(Locale.getDefault()).contains(q)
                }
            }
        }

        val maxMetricValue = remember(displayedApps, selectedTab) {
            when (selectedTab) {
                InsightTab.HIGH_DATA, InsightTab.LOW_DATA ->
                    displayedApps.maxOfOrNull { it.totalDataBytes }?.coerceAtLeast(1L) ?: 1L
                else ->
                    displayedApps.maxOfOrNull { it.usageTimeMillis }?.coerceAtLeast(1L) ?: 1L
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Time Range & System Filter Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedRange == TimeRange.TODAY,
                        onClick = { onSelectRange(TimeRange.TODAY) },
                        label = { Text(stringResource(R.string.range_today)) }
                    )
                    FilterChip(
                        selected = selectedRange == TimeRange.LAST_7_DAYS,
                        onClick = { onSelectRange(TimeRange.LAST_7_DAYS) },
                        label = { Text(stringResource(R.string.range_7d)) }
                    )
                    FilterChip(
                        selected = selectedRange == TimeRange.LAST_30_DAYS,
                        onClick = { onSelectRange(TimeRange.LAST_30_DAYS) },
                        label = { Text(stringResource(R.string.range_30d)) }
                    )
                    FilterChip(
                        selected = includeSystemApps,
                        onClick = onToggleSystemApps,
                        label = {
                            Text(
                                if (includeSystemApps) stringResource(R.string.filter_include_system)
                                else stringResource(R.string.filter_user_only)
                            )
                        }
                    )
                }
            }

            // KPI Summary Cards
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Default.Apps,
                            title = stringResource(R.string.total_apps),
                            value = summary.totalInstalled.toString(),
                            subtitle = stringResource(
                                R.string.user_system_fmt,
                                summary.userAppsCount,
                                summary.systemAppsCount
                            ),
                            accent = Color(0xFF0F766E)
                        )
                        KpiCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Default.DataUsage,
                            title = stringResource(R.string.total_data),
                            value = formatBytes(summary.totalDataBytes),
                            subtitle = stringResource(
                                R.string.data_wifi_mobile_fmt,
                                formatBytes(summary.totalWifiBytes),
                                formatBytes(summary.totalMobileBytes)
                            ),
                            accent = Color(0xFF2563EB)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Default.Timer,
                            title = stringResource(R.string.most_used),
                            value = formatDuration(summary.totalUsageMillis),
                            subtitle = "${summary.activeAppsCount} active",
                            accent = Color(0xFF7C3AED)
                        )
                        KpiCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Default.TrendingDown,
                            title = stringResource(R.string.rarely_used),
                            value = summary.rarelyUsedCount.toString(),
                            subtitle = "${stringResource(R.string.unused_apps)}: ${summary.unusedCount}",
                            accent = Color(0xFFD97706)
                        )
                    }
                }
            }

            if (summary.dataAccessLimited) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.data_unavailable_note),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Category Tabs
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val tabs = listOf(
                        InsightTab.MOST_USED to stringResource(R.string.most_used),
                        InsightTab.RARELY_USED to stringResource(R.string.rarely_used),
                        InsightTab.UNUSED to stringResource(R.string.unused_apps),
                        InsightTab.HIGH_DATA to stringResource(R.string.high_data),
                        InsightTab.LOW_DATA to stringResource(R.string.low_data),
                        InsightTab.ALL to stringResource(R.string.all_apps)
                    )
                    tabs.forEach { (tab, label) ->
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            label = { Text(label) }
                        )
                    }
                }
            }

            // Search Bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
            }

            // Empty State or App Rows
            if (displayedApps.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.no_apps_found),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(displayedApps, key = { it.packageName }) { app ->
                    val progress = when (selectedTab) {
                        InsightTab.HIGH_DATA, InsightTab.LOW_DATA ->
                            (app.totalDataBytes.toFloat() / maxMetricValue.toFloat()).coerceIn(0f, 1f)
                        else ->
                            (app.usageTimeMillis.toFloat() / maxMetricValue.toFloat()).coerceIn(0f, 1f)
                    }
                    AppInsightRow(
                        app = app,
                        progress = progress,
                        emphasizeData = selectedTab == InsightTab.HIGH_DATA || selectedTab == InsightTab.LOW_DATA,
                        onClick = { openAppInfo(context, app.packageName) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionPromptView(
    modifier: Modifier = Modifier,
    onGrantClick: () -> Unit
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.permission_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.permission_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onGrantClick,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text(stringResource(R.string.grant_permission))
        }
    }
}

@Composable
private fun KpiCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    value: String,
    subtitle: String,
    accent: Color
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AppInsightRow(
    app: AppUsageInfo,
    progress: Float,
    emphasizeData: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconView(drawable = app.icon)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (emphasizeData) formatBytes(app.totalDataBytes)
                        else formatDuration(app.usageTimeMillis),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (emphasizeData) Color(0xFF2563EB) else MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (emphasizeData) Color(0xFF2563EB) else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (emphasizeData) {
                            "${formatDuration(app.usageTimeMillis)} • ${stringResource(
                                R.string.data_wifi_mobile_fmt,
                                formatBytes(app.wifiBytes),
                                formatBytes(app.mobileBytes)
                            )}"
                        } else {
                            "${formatBytes(app.totalDataBytes)} • ${formatLastUsed(app.lastTimeUsedMillis)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    CategoryBadge(category = app.category)
                }
            }
        }
    }
}

@Composable
private fun CategoryBadge(category: UsageCategory) {
    val (bg, fg, label) = when (category) {
        UsageCategory.MOST_USED -> Triple(Color(0xFFDCFCE7), Color(0xFF166534), "Top")
        UsageCategory.REGULAR -> Triple(Color(0xFFE0F2FE), Color(0xFF075985), "Active")
        UsageCategory.RARELY_USED -> Triple(Color(0xFFFEF3C7), Color(0xFF92400E), "Rare")
        UsageCategory.UNUSED -> Triple(Color(0xFFFEE2E2), Color(0xFF991B1B), "Unused")
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun AppIconView(drawable: Drawable?) {
    val bitmap = remember(drawable) { drawable?.toSafeBitmap() }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.HourglassEmpty,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun Drawable.toSafeBitmap(): Bitmap {
    if (this is BitmapDrawable && bitmap != null) {
        return bitmap
    }
    val w = intrinsicWidth.takeIf { it > 0 } ?: 96
    val h = intrinsicHeight.takeIf { it > 0 } ?: 96
    val bmp = Bitmap.createBitmap(w.coerceAtMost(144), h.coerceAtMost(144), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    setBounds(0, 0, canvas.width, canvas.height)
    draw(canvas)
    return bmp
}

private fun openAppInfo(context: Context, packageName: String) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}

private fun formatDuration(millis: Long): String {
    if (millis <= 0L) return "0m"
    val totalMinutes = millis / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L -> "${hours}h ${minutes}m"
        totalMinutes > 0L -> "${totalMinutes}m"
        else -> "<1m"
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}

private fun formatLastUsed(lastTimeMs: Long): String {
    if (lastTimeMs <= 0L) return "Never"
    val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
    return sdf.format(Date(lastTimeMs))
}
