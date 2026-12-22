# Changelog

## v2.1.0

- **Confirmed-entry open counting**: an open is counted only after the breathing pause finishes and you tap "Open <App>". Backing out with "Stay Present" never uses up a daily open.
- **Circle-only breathing screen**: removed all visible countdowns and counters. Only the breathing circle and the inhale/exhale prompt remain. The 2-minute temporary-access wait is now a ring with no ticking clock.
- **Uncapped breathing settings**: removed the upper limit of 12 on breaths and seconds per breath. Settings now has -5 / - / + / +5 steppers and a live total duration.

## v2.0.0

- **GPay/UPI-safe engine**: removed `AccessibilityService` and `DeviceAdmin`. A silent `UsageStatsManager` foreground service (`AppGuardService`) replaces them.
- **`BankingSafetyFilter`**: banking, UPI, payment, wallet and essential system apps are never monitored or shown in the app picker.
- **Simplified product**: removed Focus Sessions, Schedules, Strict Mode and Settings blocking. Kept the 8 × 8s mindful breathing pause and daily time/open limits.
- **Preset defaults**: Instagram 45m/10 opens, YouTube 45m/10 opens, Mihon 60m/10 opens, Reddit 45m/10 opens.
- **Limit reached**: waiting 2 minutes grants a 5-minute temporary pass.
- **New UI**: bespoke BePresent logo, 3-tab floating dock (Home, Apps, Stats), 4-card Settings, and a minimalist Glance widget.

## v1.0.0

- Initial BePresent Local scaffold: Room data layer, detox engine, Compose screens, overlays and widget.
- Warm Obsidian design overhaul and 8 × 8s breathing pause.
