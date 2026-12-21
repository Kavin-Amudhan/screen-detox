package com.bepresent.local.engine

import android.view.accessibility.AccessibilityNodeInfo
import com.bepresent.local.data.usage.UsageStatsRepository

enum class DetectedShortForm {
    NONE,
    INSTAGRAM_REELS,
    YOUTUBE_SHORTS
}

/**
 * Lightweight, bounded AccessibilityNodeInfo tree inspector for Instagram Reels & YouTube Shorts.
 * Designed to block ONLY the vertical short-form video feeds while keeping Instagram DMs/Feed
 * and regular YouTube videos/subscriptions working smoothly.
 */
object ShortsDetector {

    private const val MAX_NODES_SCANNED = 90
    private const val MAX_DEPTH = 9

    private val IG_REELS_VIEW_IDS = listOf(
        "clips_viewer_view_pager",
        "clips_viewer_root",
        "clips_video_container",
        "clips_swipe_refresh_container",
        "clips_ufi_component",
        "clips_author_info"
    )

    private val IG_SAFE_EXCLUSION_IDS = listOf(
        "direct_thread",
        "direct_inbox",
        "row_thread_composer",
        "inbox_refreshable_thread_list"
    )

    private val YT_SHORTS_VIEW_IDS = listOf(
        "reel_recycler",
        "reel_player_page_container",
        "reel_watch_fragment_root",
        "reel_player_overlay_container",
        "shorts_player_view",
        "reel_progress_bar",
        "reel_dyn_remix"
    )

    fun detect(
        packageName: String,
        root: AccessibilityNodeInfo?,
        reelsEnabled: Boolean,
        shortsEnabled: Boolean
    ): DetectedShortForm {
        if (root == null) return DetectedShortForm.NONE

        return when (packageName) {
            UsageStatsRepository.PKG_INSTAGRAM -> {
                if (!reelsEnabled) DetectedShortForm.NONE
                else if (isInstagramReelsActive(root)) DetectedShortForm.INSTAGRAM_REELS
                else DetectedShortForm.NONE
            }

            UsageStatsRepository.PKG_YOUTUBE -> {
                if (!shortsEnabled) DetectedShortForm.NONE
                else if (isYouTubeShortsActive(root)) DetectedShortForm.YOUTUBE_SHORTS
                else DetectedShortForm.NONE
            }

            else -> DetectedShortForm.NONE
        }
    }

    private fun isInstagramReelsActive(root: AccessibilityNodeInfo): Boolean {
        var foundReelsSignal = false
        var inDirectMessages = false
        var selectedReelsTab = false
        var scanned = 0

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > MAX_DEPTH || scanned >= MAX_NODES_SCANNED || inDirectMessages) return
            scanned++

            val resId = node.viewIdResourceName?.lowercase() ?: ""
            val desc = node.contentDescription?.toString()?.lowercase() ?: ""

            if (IG_SAFE_EXCLUSION_IDS.any { resId.contains(it) }) {
                inDirectMessages = true
                return
            }

            if (IG_REELS_VIEW_IDS.any { resId.contains(it) }) {
                foundReelsSignal = true
            }

            if ((resId.contains("clips_tab") || desc == "reels" || desc == "reels tab") && node.isSelected) {
                selectedReelsTab = true
            }

            if (desc.startsWith("reel by ") || desc.contains("double tap to like reel")) {
                foundReelsSignal = true
            }

            if (foundReelsSignal || selectedReelsTab) return

            val childCount = node.childCount
            for (i in 0 until childCount) {
                val child = node.getChild(i) ?: continue
                walk(child, depth + 1)
                if (foundReelsSignal || selectedReelsTab || inDirectMessages) return
            }
        }

        walk(root, 0)
        return !inDirectMessages && (foundReelsSignal || selectedReelsTab)
    }

    private fun isYouTubeShortsActive(root: AccessibilityNodeInfo): Boolean {
        var foundShortsPlayer = false
        var selectedShortsTab = false
        var scanned = 0

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > MAX_DEPTH || scanned >= MAX_NODES_SCANNED) return
            scanned++

            val resId = node.viewIdResourceName?.lowercase() ?: ""
            val desc = node.contentDescription?.toString()?.lowercase() ?: ""

            if (YT_SHORTS_VIEW_IDS.any { resId.contains(it) }) {
                foundShortsPlayer = true
                return
            }

            // Only match the Shorts tab when explicitly SELECTED (never when sitting unselected on Home)
            if ((desc == "shorts" || desc.startsWith("shorts, tab")) && node.isSelected) {
                selectedShortsTab = true
                return
            }

            if (desc.contains("remix this short") || desc.contains("dislike this short")) {
                foundShortsPlayer = true
                return
            }

            val childCount = node.childCount
            for (i in 0 until childCount) {
                val child = node.getChild(i) ?: continue
                walk(child, depth + 1)
                if (foundShortsPlayer || selectedShortsTab) return
            }
        }

        walk(root, 0)
        return foundShortsPlayer || selectedShortsTab
    }

    /**
     * Collects lightweight lowercased text tokens from Settings / PackageInstaller screens
     * during active Strict Mode so we only guard BePresent's own settings pages.
     */
    fun extractWindowTextSummary(root: AccessibilityNodeInfo?): String {
        if (root == null) return ""
        val sb = StringBuilder(256)
        var scanned = 0

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 8 || scanned >= 70 || sb.length > 900) return
            scanned++
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let {
                sb.append(it.lowercase()).append(' ')
            }
            node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let {
                sb.append(it.lowercase()).append(' ')
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                walk(child, depth + 1)
            }
        }

        walk(root, 0)
        return sb.toString()
    }
}
