package com.bepresent.local.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bepresent.local.data.usage.InstalledAppInfo
import com.bepresent.local.data.usage.UsageStatsRepository
import com.bepresent.local.ui.components.AppIconBadge
import com.bepresent.local.ui.components.PrimaryPillButton
import com.bepresent.local.ui.components.SectionCard
import com.bepresent.local.ui.components.formatMinutes
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.ui.theme.tabular
import com.bepresent.local.viewmodel.MainUiState
import kotlin.math.roundToInt

@Composable
fun OnboardingScreen(
    uiState: MainUiState,
    onRefreshPermissions: () -> Unit,
    onCompleteOnboarding: (dailyGoalMinutes: Int, selectedStarterPackages: Set<String>) -> Unit
) {
    var currentStep by rememberSaveable { mutableIntStateOf(0) }
    var dailyGoalMinutes by rememberSaveable { mutableIntStateOf(uiState.settings.dailyGoalMinutes) }
    var selectedPackages by remember { mutableStateOf<Set<String>>(emptySet()) }
    var hasAutoSelectedStarters by rememberSaveable { mutableStateOf(false) }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    LaunchedEffect(uiState.installedApps) {
        if (!hasAutoSelectedStarters && uiState.installedApps.isNotEmpty()) {
            selectedPackages = uiState.installedApps
                .filter { it.isMihon || it.isSuggestedDistracting }
                .map { it.packageName }
                .toSet()
            hasAutoSelectedStarters = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        // Minimal top progress bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (currentStep > 0) {
                IconButton(
                    onClick = { currentStep -= 1 },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(36.dp))
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                repeat(3) { step ->
                    val filled = step <= currentStep
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(
                                if (filled) {
                                    MaterialTheme.colorScheme.onBackground
                                } else {
                                    if (isDark) Color(0x1EFFFFFF) else Color(0x18000000)
                                }
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.size(36.dp))
        }

        Spacer(modifier = Modifier.height(20.dp))

        AnimatedContent(
            targetState = currentStep,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "onboarding_step",
            modifier = Modifier.weight(1f)
        ) { step ->
            when (step) {
                0 -> OnboardingGoalStep(
                    dailyGoalMinutes = dailyGoalMinutes,
                    onGoalChanged = { dailyGoalMinutes = it }
                )

                1 -> OnboardingStarterAppsStep(
                    installedApps = uiState.installedApps,
                    selectedPackages = selectedPackages,
                    onTogglePackage = { pkg ->
                        selectedPackages = if (pkg in selectedPackages) {
                            selectedPackages - pkg
                        } else {
                            selectedPackages + pkg
                        }
                    }
                )

                else -> OnboardingPermissionsStep(
                    uiState = uiState,
                    onRefreshPermissions = onRefreshPermissions
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (currentStep < 2) {
            PrimaryPillButton(
                text = "Continue",
                onClick = { currentStep += 1 }
            )
        } else {
            val allCoreGranted = uiState.hasUsageAccess &&
                uiState.hasOverlayPermission &&
                uiState.isAccessibilityEnabled

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PrimaryPillButton(
                    text = if (allCoreGranted) "Enter BePresent" else "Continue",
                    onClick = { onCompleteOnboarding(dailyGoalMinutes, selectedPackages) }
                )
                if (!allCoreGranted) {
                    TextButton(
                        onClick = { onCompleteOnboarding(dailyGoalMinutes, selectedPackages) }
                    ) {
                        Text(
                            text = "Finish permissions later in Settings",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnboardingGoalStep(
    dailyGoalMinutes: Int,
    onGoalChanged: (Int) -> Unit
) {
    val presets = listOf(90, 120, 150, 180, 240)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            EditorialKicker("BEPRESENT LOCAL")
            Text(
                text = "Reclaim quiet,\nintentional time.",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 34.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = (-1.1).sp
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "100% private and local on your phone. No accounts, no cloud.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SectionCard {
            EditorialKicker("DAILY SCREEN-TIME GOAL")
            Spacer(modifier = Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = formatMinutes(dailyGoalMinutes),
                    style = MaterialTheme.typography.displayMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "per day",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Slider(
                value = dailyGoalMinutes.toFloat(),
                onValueChange = { raw ->
                    onGoalChanged(((raw / 15f).roundToInt() * 15).coerceIn(30, 480))
                },
                valueRange = 30f..480f,
                colors = SliderDefaults.colors(
                    thumbColor = if (isDark) OledColors.IvoryButton else Color(0xFF121417),
                    activeTrackColor = if (isDark) OledColors.IvoryButton else Color(0xFF121417),
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "30m",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "8h",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { preset ->
                    EditorialChoicePill(
                        text = formatMinutes(preset),
                        selected = dailyGoalMinutes == preset,
                        onClick = { onGoalChanged(preset) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingStarterAppsStep(
    installedApps: List<InstalledAppInfo>,
    selectedPackages: Set<String>,
    onTogglePackage: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val cardBg = if (isDark) OledColors.CardSurface else Color.White
    val hairline = if (isDark) OledColors.BorderSubtle else OledColors.HairlineLight

    val filteredApps = remember(installedApps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        val base = if (q.isEmpty()) {
            installedApps
        } else {
            installedApps.filter {
                it.displayName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
        base.sortedWith(
            compareByDescending<InstalledAppInfo> { it.isMihon }
                .thenByDescending {
                    it.packageName == UsageStatsRepository.PKG_INSTAGRAM ||
                        it.packageName == UsageStatsRepository.PKG_YOUTUBE
                }
                .thenByDescending { it.isSuggestedDistracting }
                .thenBy { it.displayName.lowercase() }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            EditorialKicker("STARTER APPS")
            Text(
                text = "Choose apps to pause",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "${selectedPackages.size} selected · Mindful breathing before opening.",
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = "Search apps",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                unfocusedBorderColor = hairline,
                focusedContainerColor = cardBg,
                unfocusedContainerColor = cardBg
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(20.dp),
            color = cardBg,
            border = BorderStroke(0.5.dp, hairline)
        ) {
            if (filteredApps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (installedApps.isEmpty()) "Loading installed apps..." else "No matching apps",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    itemsIndexed(filteredApps, key = { _, app -> app.packageName }) { index, app ->
                        val isSelected = app.packageName in selectedPackages
                        val tag = when {
                            app.isMihon -> "Mihon"
                            app.packageName == UsageStatsRepository.PKG_INSTAGRAM -> "Suggested"
                            app.packageName == UsageStatsRepository.PKG_YOUTUBE -> "Suggested"
                            app.isSuggestedDistracting -> "Suggested"
                            else -> null
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTogglePackage(app.packageName) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AppIconBadge(
                                icon = app.icon,
                                appName = app.displayName,
                                size = 38.dp
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.displayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (tag != null) {
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (app.isMihon) {
                                            if (isDark) OledColors.AuraCyan else Color(0xFF2A7A5F)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isSelected && isDark -> OledColors.IvoryButton
                                            isSelected -> Color(0xFF121417)
                                            else -> Color.Transparent
                                        }
                                    )
                                    .let { mod ->
                                        if (!isSelected) {
                                            mod.background(
                                                if (isDark) Color(0x12FFFFFF) else Color(0x0E000000)
                                            )
                                        } else mod
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = if (isDark) OledColors.IvoryOnButton else Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }

                        if (index < filteredApps.lastIndex) {
                            EditorialHairline(modifier = Modifier.padding(start = 66.dp, end = 16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingPermissionsStep(
    uiState: MainUiState,
    onRefreshPermissions: () -> Unit
) {
    val context = LocalContext.current
    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRefreshPermissions()
    }

    val grantedCount = listOf(
        uiState.hasUsageAccess,
        uiState.hasOverlayPermission,
        uiState.isAccessibilityEnabled,
        uiState.isBatteryOptimizationIgnored,
        uiState.hasNotificationPermission
    ).count { it }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            EditorialKicker("PERMISSIONS · $grantedCount OF 5 READY")
            Text(
                text = "Local shield access",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Grant once so pauses and focus locks work reliably.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SectionCard {
            PermissionCheckRow(
                title = "Usage Access",
                subtitle = "Screen time & app limits",
                isGranted = uiState.hasUsageAccess,
                onClick = { openUsageAccessSettings(context) }
            )
            EditorialHairline(modifier = Modifier.padding(vertical = 12.dp))

            PermissionCheckRow(
                title = "Display Over Apps",
                subtitle = "Breathing pause & focus shield",
                isGranted = uiState.hasOverlayPermission,
                onClick = { openOverlaySettings(context) }
            )
            EditorialHairline(modifier = Modifier.padding(vertical = 12.dp))

            PermissionCheckRow(
                title = "Accessibility Shield",
                subtitle = "Installed apps → BePresent Local Shield",
                isGranted = uiState.isAccessibilityEnabled,
                onClick = { openAccessibilitySettings(context) }
            )
            EditorialHairline(modifier = Modifier.padding(vertical = 12.dp))

            PermissionCheckRow(
                title = "Unrestricted Battery",
                subtitle = "Keep shield active on Samsung One UI",
                isGranted = uiState.isBatteryOptimizationIgnored,
                onClick = { openBatteryOptimizationSettings(context) }
            )
            EditorialHairline(modifier = Modifier.padding(vertical = 12.dp))

            PermissionCheckRow(
                title = "Notifications",
                subtitle = "Optional evening recap",
                isGranted = uiState.hasNotificationPermission,
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !uiState.hasNotificationPermission) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openNotificationSettings(context)
                    }
                }
            )
        }
    }
}

@Composable
internal fun PermissionCheckRow(
    title: String,
    subtitle: String,
    isGranted: Boolean,
    onClick: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sageColor = if (isDark) OledColors.AuraCyan else Color(0xFF2A7A5F)
    val amberColor = if (isDark) OledColors.AuraAmber else Color(0xFFB57F2A)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (isGranted) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Enabled",
                tint = sageColor,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Text(
                text = "Enable",
                style = MaterialTheme.typography.labelMedium,
                color = amberColor,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
internal fun EditorialKicker(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 11.sp,
            letterSpacing = 1.25.sp,
            fontWeight = FontWeight.Medium
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

@Composable
internal fun EditorialHairline(modifier: Modifier = Modifier) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.5.dp,
        color = if (isDark) OledColors.BorderSubtle else OledColors.HairlineLight
    )
}

@Composable
internal fun EditorialChoicePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val bg = when {
        selected && destructive -> if (isDark) OledColors.AuraCoral else Color(0xFFC25252)
        selected && isDark -> OledColors.IvoryButton
        selected -> Color(0xFF121417)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = when {
        selected && destructive -> if (isDark) Color(0xFF170909) else Color.White
        selected && isDark -> OledColors.IvoryOnButton
        selected -> Color(0xFFF6F5F0)
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        shape = CircleShape,
        color = bg,
        tonalElevation = 0.dp
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = fg,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            maxLines = 1
        )
    }
}

@Composable
internal fun EditorialSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    destructive: Boolean = false
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val checkedTrack = when {
        destructive -> if (isDark) OledColors.AuraCoral else Color(0xFFC25252)
        else -> if (isDark) OledColors.AuraCyan else Color(0xFF2A7A5F)
    }
    val checkedThumb = if (isDark) Color(0xFF0A0B0E) else Color.White

    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = checkedThumb,
            checkedTrackColor = checkedTrack,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            uncheckedBorderColor = Color.Transparent
        )
    )
}

internal fun editorialSheetBackground(isDark: Boolean): Color =
    if (isDark) OledColors.MidnightBg else Color(0xFFFAF9F6)
