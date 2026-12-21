package com.bepresent.local.ui.screens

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bepresent.local.R
import com.bepresent.local.data.usage.UsageStatsRepository
import com.bepresent.local.ui.components.AppIconBadge
import com.bepresent.local.ui.components.PrimaryPillButton
import com.bepresent.local.ui.components.SectionCard
import com.bepresent.local.ui.components.formatMinutes
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.ui.theme.tabular
import com.bepresent.local.viewmodel.MainUiState

@Composable
fun OnboardingScreen(
    uiState: MainUiState,
    onRefreshPermissions: () -> Unit,
    onCompleteOnboarding: () -> Unit
) {
    var currentStep by rememberSaveable { mutableIntStateOf(0) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        // Minimal 2-step top progress bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (currentStep > 0) {
                IconButton(
                    onClick = { currentStep = 0 },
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
                repeat(2) { step ->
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

        Spacer(modifier = Modifier.height(22.dp))

        AnimatedContent(
            targetState = currentStep,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "onboarding_v2_step",
            modifier = Modifier.weight(1f)
        ) { step ->
            if (step == 0) {
                OnboardingWelcomeStep(uiState = uiState)
            } else {
                OnboardingPermissionsStep(
                    uiState = uiState,
                    onRefreshPermissions = onRefreshPermissions
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (currentStep == 0) {
            PrimaryPillButton(
                text = "Continue",
                onClick = { currentStep = 1 }
            )
        } else {
            PrimaryPillButton(
                text = "Start Using BePresent",
                onClick = onCompleteOnboarding
            )
        }
    }
}

private data class StarterPreviewRow(
    val name: String,
    val summary: String,
    val icon: android.graphics.drawable.Drawable?
)

@Composable
private fun OnboardingWelcomeStep(uiState: MainUiState) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hairline = if (isDark) OledColors.BorderSubtle else OledColors.HairlineLight
    val sageColor = if (isDark) OledColors.AuraCyan else Color(0xFF2A7A5F)

    val installedByPkg = remember(uiState.installedApps) {
        uiState.installedApps.associateBy { it.packageName }
    }

    val starterRows = remember(uiState.perAppLiveLimits, installedByPkg) {
        if (uiState.perAppLiveLimits.isNotEmpty()) {
            uiState.perAppLiveLimits.take(4).map { live ->
                val parts = buildList {
                    if (live.entity.dailyTimeLimitMinutes > 0) add(formatMinutes(live.entity.dailyTimeLimitMinutes))
                    if (live.entity.dailyOpenLimit > 0) add("${live.entity.dailyOpenLimit} opens")
                }
                StarterPreviewRow(
                    name = live.entity.displayName,
                    summary = parts.joinToString(" · ").ifEmpty { "Breathing wait" },
                    icon = live.icon ?: installedByPkg[live.entity.packageName]?.icon
                )
            }
        } else {
            val mihonInfo = uiState.installedApps.firstOrNull {
                it.isMihon || UsageStatsRepository.isMihonPackage(it.packageName, it.displayName)
            }
            val redditInfo = uiState.installedApps.firstOrNull {
                UsageStatsRepository.isRedditPackage(it.packageName, it.displayName)
            }
            listOf(
                StarterPreviewRow(
                    name = "Instagram",
                    summary = "45m · 10 opens",
                    icon = installedByPkg[UsageStatsRepository.PKG_INSTAGRAM]?.icon
                ),
                StarterPreviewRow(
                    name = "YouTube",
                    summary = "45m · 10 opens",
                    icon = installedByPkg[UsageStatsRepository.PKG_YOUTUBE]?.icon
                ),
                StarterPreviewRow(
                    name = mihonInfo?.displayName ?: "Mihon",
                    summary = "1h · 10 opens",
                    icon = mihonInfo?.icon
                ),
                StarterPreviewRow(
                    name = redditInfo?.displayName ?: "Reddit",
                    summary = "45m · 10 opens",
                    icon = redditInfo?.icon
                )
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Bespoke BePresent Emblem + Headline
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Surface(
                modifier = Modifier.size(64.dp),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF090B0E),
                border = BorderStroke(0.5.dp, hairline)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_foreground),
                    contentDescription = "BePresent",
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Pause before\nyou scroll",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 34.sp,
                        lineHeight = 40.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = (-1.1).sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${uiState.settings.pauseBreathCycles} calm breaths before distracting apps, plus gentle daily limits.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Ready-to-go Guarded Apps Card
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            EditorialKicker("READY OUT OF THE BOX")

            SectionCard {
                starterRows.forEachIndexed { index, row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AppIconBadge(
                            icon = row.icon,
                            appName = row.name,
                            size = 34.dp
                        )
                        Text(
                            text = row.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = row.summary,
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (index < starterRows.lastIndex) {
                        EditorialHairline(modifier = Modifier.padding(start = 46.dp, top = 11.dp, bottom = 11.dp))
                    }
                }
            }
        }

        // Banking-safe Reassurance
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = sageColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Banking & payment apps (like GPay) are never touched.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun OnboardingPermissionsStep(
    uiState: MainUiState,
    onRefreshPermissions: () -> Unit
) {
    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sageColor = if (isDark) OledColors.AuraCyan else Color(0xFF2A7A5F)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EditorialKicker("QUICK SETUP")
            Text(
                text = "Allow BePresent\nto guard apps",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 30.sp,
                    lineHeight = 36.sp,
                    letterSpacing = (-0.8).sp
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Tap the two toggles below. No Accessibility permission is ever needed.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SectionCard {
            PermissionStatusRow(
                title = "1. See app usage",
                subtitle = "Knows when you open a guarded app",
                isGranted = uiState.hasUsageAccess,
                onClick = {
                    openUsageAccessSettings(context)
                    onRefreshPermissions()
                }
            )
            EditorialHairline(modifier = Modifier.padding(vertical = 14.dp))

            PermissionStatusRow(
                title = "2. Show breathing screen",
                subtitle = "Opens the pause before distracting apps",
                isGranted = uiState.hasOverlayPermission,
                onClick = {
                    openOverlaySettings(context)
                    onRefreshPermissions()
                }
            )
            EditorialHairline(modifier = Modifier.padding(vertical = 14.dp))

            PermissionStatusRow(
                title = "Keep running smoothly",
                subtitle = "Optional · prevents Samsung battery sleep",
                isGranted = uiState.isBatteryOptimizationIgnored,
                isOptional = true,
                onClick = {
                    openBatteryOptimizationSettings(context)
                    onRefreshPermissions()
                }
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = sageColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "100% private on your phone. GPay & UPI always stay untouched.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun PermissionStatusRow(
    title: String,
    subtitle: String,
    isGranted: Boolean,
    isOptional: Boolean = false,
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "On",
                    tint = sageColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "On",
                    style = MaterialTheme.typography.labelMedium,
                    color = sageColor,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            Surface(
                shape = CircleShape,
                color = (if (isOptional) MaterialTheme.colorScheme.onSurfaceVariant else amberColor)
                    .copy(alpha = 0.14f)
            ) {
                Text(
                    text = "Fix",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isOptional) MaterialTheme.colorScheme.onSurfaceVariant else amberColor,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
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
    enabled: Boolean = true
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val bg = when {
        selected && isDark -> OledColors.IvoryButton
        selected -> Color(0xFF121417)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = when {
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
    enabled: Boolean = true
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val checkedTrack = if (isDark) OledColors.AuraCyan else Color(0xFF2A7A5F)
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
