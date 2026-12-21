package com.bepresent.local.ui.screens

import android.Manifest
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.bepresent.local.data.usage.InstalledAppInfo
import com.bepresent.local.data.usage.UsageStatsRepository
import com.bepresent.local.ui.components.SectionCard
import com.bepresent.local.ui.components.formatMinutes
import com.bepresent.local.ui.theme.OledColors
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

    LaunchedEffect(uiState.installedApps) {
        if (!hasAutoSelectedStarters && uiState.installedApps.isNotEmpty()) {
            val suggested = uiState.installedApps
                .filter { it.isMihon || it.isSuggestedDistracting }
                .map { it.packageName }
                .toSet()
            selectedPackages = suggested
            hasAutoSelectedStarters = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Top Navigation & Step Indicator
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (currentStep > 0) {
                IconButton(onClick = { currentStep -= 1 }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(48.dp))
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(3) { step ->
                    val active = step == currentStep
                    val completed = step < currentStep
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (active) 28.dp else 10.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    active -> OledColors.AuraCyan
                                    completed -> OledColors.AuraBlue.copy(alpha = 0.75f)
                                    else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                }
                            )
                    )
                }
            }

            Text(
                text = "${currentStep + 1} / 3",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Main Step Content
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

        Spacer(modifier = Modifier.height(12.dp))

        // Bottom Primary CTA
        if (currentStep < 2) {
            Button(
                onClick = { currentStep += 1 },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = OledColors.AuraCyan,
                    contentColor = Color(0xFF041016)
                )
            ) {
                Text(
                    text = if (currentStep == 0) "Choose Apps to Shield" else "Set Up Permissions",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            val allCriticalGranted = uiState.hasUsageAccess &&
                uiState.hasOverlayPermission &&
                uiState.isAccessibilityEnabled

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Button(
                    onClick = { onCompleteOnboarding(dailyGoalMinutes, selectedPackages) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OledColors.AuraCyan,
                        contentColor = Color(0xFF041016)
                    )
                ) {
                    Text(
                        text = if (allCriticalGranted) "Start Being Present" else "Continue to BePresent",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (!allCriticalGranted) {
                    TextButton(
                        onClick = { onCompleteOnboarding(dailyGoalMinutes, selectedPackages) }
                    ) {
                        Text(
                            text = "You can finish any skipped permissions later in Settings",
                            style = MaterialTheme.typography.labelSmall,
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // Luminous Calm Header Badge
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            OledColors.AuraCyan.copy(alpha = 0.35f),
                            OledColors.AuraBlue.copy(alpha = 0.16f),
                            Color.Transparent
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Spa,
                contentDescription = null,
                tint = OledColors.AuraCyan,
                modifier = Modifier.size(36.dp)
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Welcome to\nBePresent Local",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Reclaim calm, intentional phone habits. 100% private and local on your phone — no accounts, no cloud, no subscriptions.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SectionCard {
            Text(
                text = "Daily Screen-Time Goal",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Your Present Score and daily streaks calibrate around this target.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = formatMinutes(dailyGoalMinutes),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = OledColors.AuraCyan
                )
                Text(
                    text = "per day",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Slider(
                value = dailyGoalMinutes.toFloat(),
                onValueChange = { raw ->
                    val snapped = ((raw / 15f).roundToInt() * 15).coerceIn(30, 480)
                    onGoalChanged(snapped)
                },
                valueRange = 30f..480f,
                colors = SliderDefaults.colors(
                    thumbColor = OledColors.AuraCyan,
                    activeTrackColor = OledColors.AuraCyan,
                    inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "30m",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "8h",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { preset ->
                    val selected = dailyGoalMinutes == preset
                    FilterChip(
                        selected = selected,
                        onClick = { onGoalChanged(preset) },
                        label = { Text(formatMinutes(preset)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OledColors.AuraCyan.copy(alpha = 0.2f),
                            selectedLabelColor = OledColors.AuraCyan
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun OnboardingStarterAppsStep(
    installedApps: List<InstalledAppInfo>,
    selectedPackages: Set<String>,
    onTogglePackage: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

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
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Pick Starter Apps",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Selected apps get a gentle 5-second Fast Awareness Pause and pause automatically during Focus Sessions. Mihon, Instagram, and YouTube are highlighted first.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search installed apps...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = OledColors.AuraCyan,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${selectedPackages.size} selected",
                style = MaterialTheme.typography.labelMedium,
                color = OledColors.AuraCyan,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "You can customize per-app limits anytime",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (filteredApps.isEmpty()) {
            SectionCard {
                Text(
                    text = if (installedApps.isEmpty()) {
                        "Loading installed apps..."
                    } else {
                        "No apps match \"$searchQuery\"."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(filteredApps, key = { it.packageName }) { app ->
                    val isSelected = app.packageName in selectedPackages
                    val highlightTag = when {
                        app.isMihon -> "Mihon • Quick Shield Ready"
                        app.packageName == UsageStatsRepository.PKG_INSTAGRAM -> "Suggested • Reels Blocker"
                        app.packageName == UsageStatsRepository.PKG_YOUTUBE -> "Suggested • Shorts Blocker"
                        app.isSuggestedDistracting -> "Suggested"
                        else -> null
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) {
                            OledColors.AuraCyan.copy(alpha = 0.10f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) {
                                OledColors.AuraCyan.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onTogglePackage(app.packageName) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AppIconBadge(
                                icon = app.icon,
                                displayName = app.displayName,
                                packageKey = app.packageName,
                                size = 40.dp
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.displayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (highlightTag != null) {
                                    Text(
                                        text = highlightTag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (app.isMihon) OledColors.AuraViolet else OledColors.AuraCyan
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) OledColors.AuraCyan else Color.Transparent
                                    )
                                    .let { mod ->
                                        if (!isSelected) {
                                            mod.background(MaterialTheme.colorScheme.surfaceVariant)
                                        } else mod
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = Color(0xFF041016),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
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
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Enable Local Shield",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Tap each permission once so BePresent works seamlessly on Samsung One UI.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (grantedCount == 5) {
                    OledColors.AuraCyan.copy(alpha = 0.16f)
                } else {
                    OledColors.AuraAmber.copy(alpha = 0.14f)
                }
            ) {
                Text(
                    text = "$grantedCount / 5",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (grantedCount == 5) OledColors.AuraCyan else OledColors.AuraAmber,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        OnboardingPermissionRow(
            icon = Icons.Rounded.QueryStats,
            title = "Usage Access",
            subtitle = "Reads exact screen time, daily limits, and app opens locally.",
            isGranted = uiState.hasUsageAccess,
            onClick = { openUsageAccessSettings(context) }
        )

        OnboardingPermissionRow(
            icon = Icons.Rounded.Layers,
            title = "Display Over Other Apps",
            subtitle = "Shows the calm 5-second breathing pause and focus shield.",
            isGranted = uiState.hasOverlayPermission,
            onClick = { openOverlaySettings(context) }
        )

        OnboardingPermissionRow(
            icon = Icons.Rounded.AccessibilityNew,
            title = "Accessibility Shield",
            subtitle = "On Samsung One UI: tap Installed apps → BePresent Local Shield → On.",
            isGranted = uiState.isAccessibilityEnabled,
            onClick = { openAccessibilitySettings(context) }
        )

        OnboardingPermissionRow(
            icon = Icons.Rounded.BatteryChargingFull,
            title = "Unrestricted Battery (One UI)",
            subtitle = "Prevents Galaxy Device Care from putting your Focus shield to sleep.",
            isGranted = uiState.isBatteryOptimizationIgnored,
            onClick = { openBatteryOptimizationSettings(context) }
        )

        OnboardingPermissionRow(
            icon = Icons.Rounded.Notifications,
            title = "Evening Recap Notifications",
            subtitle = "Optional calm daily check-in with your Present Score and streak.",
            isGranted = uiState.hasNotificationPermission,
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !uiState.hasNotificationPermission) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openNotificationSettings(context)
                }
            }
        )

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = OledColors.AuraBlue,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Strict Mode Uninstall Guard can also be enabled later in Settings → Security.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun OnboardingPermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isGranted: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isGranted) {
                OledColors.AuraCyan.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isGranted) {
                            OledColors.AuraCyan.copy(alpha = 0.16f)
                        } else {
                            OledColors.AuraAmber.copy(alpha = 0.14f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isGranted) OledColors.AuraCyan else OledColors.AuraAmber,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isGranted) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Granted",
                    tint = OledColors.AuraCyan,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = OledColors.AuraAmber.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "Enable",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = OledColors.AuraAmber,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun AppIconBadge(
    icon: Drawable?,
    displayName: String,
    packageKey: String,
    size: Dp = 40.dp
) {
    val bitmap = remember(packageKey, icon) {
        icon?.let {
            runCatching { it.toBitmap(width = 96, height = 96).asImageBitmap() }.getOrNull()
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = displayName,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
                .background(OledColors.AuraBlue.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = displayName.firstOrNull()?.uppercase() ?: "?",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = OledColors.AuraCyan
            )
        }
    }
}
