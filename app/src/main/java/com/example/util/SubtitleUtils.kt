package com.example.util

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.util.TypedValue
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.example.data.local.SubtitleColorPreset
import com.example.data.local.SubtitleStyleConfig
import java.io.File
import java.io.IOException
import java.util.Locale

enum class SubtitleFormat {
    SRT,
    VTT,
    UNKNOWN
}

data class SubtitleValidationResult(
    val isValid: Boolean,
    val format: SubtitleFormat,
    val cueCount: Int,
    val firstCueMs: Long?,
    val lastCueMs: Long?,
    val normalizedContent: String,
    val errorMessage: String? = null
) {
    fun summaryText(): String {
        if (!isValid) return errorMessage ?: "Invalid subtitle file"
        val fmtLabel = when (format) {
            SubtitleFormat.VTT -> "WebVTT"
            SubtitleFormat.SRT -> "SRT"
            SubtitleFormat.UNKNOWN -> "Subtitle"
        }
        val first = firstCueMs?.let { SubtitleUtils.formatShortTimestamp(it) } ?: "0:00"
        val last = lastCueMs?.let { SubtitleUtils.formatShortTimestamp(it) } ?: "0:00"
        return "$fmtLabel • $cueCount lines ($first – $last)"
    }
}

/**
 * Core subtitle engine for MovieRoom:
 * - Validates and normalizes .srt / .vtt files (UTF-8 BOM stripping, line endings)
 * - Shifts subtitle timestamps safely (>= 0) when admin nudges timing
 * - Builds Media3 [MediaItem.SubtitleConfiguration] with English auto-select enabled
 * - Configures crisp white + translucent black box styling on [PlayerView.subtitleView]
 */
object SubtitleUtils {

    const val EXTERNAL_SUBTITLE_TRACK_ID = "movieroom_external_sub"
    private const val MAX_SUBTITLE_BYTES = 5L * 1024L * 1024L

    private val TIME_RANGE_REGEX = Regex(
        """^\s*((?:\d{1,2}:)?\d{2}:\d{2}[,.]\d{3})\s*-->\s*((?:\d{1,2}:)?\d{2}:\d{2}[,.]\d{3})(.*)$"""
    )

    fun stripBomAndNormalizeLineEndings(raw: String): String {
        return raw
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
    }

    fun detectFormat(rawContent: String, fileNameOrUri: String = ""): SubtitleFormat {
        val cleaned = stripBomAndNormalizeLineEndings(rawContent).trimStart()
        val lowerName = fileNameOrUri.lowercase(Locale.US)
        return when {
            cleaned.startsWith("WEBVTT", ignoreCase = true) || lowerName.contains(".vtt") -> SubtitleFormat.VTT
            TIME_RANGE_REGEX.containsMatchIn(cleaned) || lowerName.contains(".srt") -> SubtitleFormat.SRT
            else -> SubtitleFormat.UNKNOWN
        }
    }

    fun validateAndInspect(rawContent: String, fileNameOrUri: String = ""): SubtitleValidationResult {
        val normalized = stripBomAndNormalizeLineEndings(rawContent)
        if (normalized.isBlank()) {
            return SubtitleValidationResult(
                isValid = false,
                format = SubtitleFormat.UNKNOWN,
                cueCount = 0,
                firstCueMs = null,
                lastCueMs = null,
                normalizedContent = "",
                errorMessage = "Subtitle file is empty."
            )
        }

        val format = detectFormat(normalized, fileNameOrUri)
        if (format == SubtitleFormat.UNKNOWN) {
            return SubtitleValidationResult(
                isValid = false,
                format = SubtitleFormat.UNKNOWN,
                cueCount = 0,
                firstCueMs = null,
                lastCueMs = null,
                normalizedContent = normalized,
                errorMessage = "Unsupported format. Select a valid .srt or .vtt subtitle file."
            )
        }

        var cueCount = 0
        var firstCueMs: Long? = null
        var lastCueMs: Long? = null

        val lines = normalized.split('\n')
        for (line in lines) {
            val match = TIME_RANGE_REGEX.matchEntire(line) ?: continue
            val startMs = parseTimestampMs(match.groupValues[1]) ?: continue
            val endMs = parseTimestampMs(match.groupValues[2]) ?: continue
            cueCount++
            if (firstCueMs == null || startMs < firstCueMs) firstCueMs = startMs
            if (lastCueMs == null || endMs > lastCueMs) lastCueMs = endMs
        }

        if (cueCount == 0) {
            return SubtitleValidationResult(
                isValid = false,
                format = format,
                cueCount = 0,
                firstCueMs = null,
                lastCueMs = null,
                normalizedContent = normalized,
                errorMessage = "No timed dialogue cues (-->) found in subtitle file."
            )
        }

        val canonicalText = if (format == SubtitleFormat.VTT && !normalized.trimStart().startsWith("WEBVTT", ignoreCase = true)) {
            "WEBVTT\n\n$normalized"
        } else {
            normalized
        }

        return SubtitleValidationResult(
            isValid = true,
            format = format,
            cueCount = cueCount,
            firstCueMs = firstCueMs,
            lastCueMs = lastCueMs,
            normalizedContent = canonicalText
        )
    }

    fun applyTimingShift(rawContent: String, offsetMs: Long, forceVtt: Boolean = false): String {
        val normalized = stripBomAndNormalizeLineEndings(rawContent)
        val detected = detectFormat(normalized)
        val useVttSyntax = forceVtt || detected == SubtitleFormat.VTT

        val shiftedLines = normalized.split('\n').map { line ->
            val match = TIME_RANGE_REGEX.matchEntire(line)
            if (match == null) {
                line
            } else {
                val startMs = parseTimestampMs(match.groupValues[1])
                val endMs = parseTimestampMs(match.groupValues[2])
                val trailingSettings = match.groupValues[3]
                if (startMs == null || endMs == null) {
                    line
                } else {
                    val shiftedStart = (startMs + offsetMs).coerceAtLeast(0L)
                    val shiftedEnd = (endMs + offsetMs).coerceAtLeast(shiftedStart + 200L)
                    val startFormatted = formatSubtitleTimestamp(shiftedStart, isVtt = useVttSyntax)
                    val endFormatted = formatSubtitleTimestamp(shiftedEnd, isVtt = useVttSyntax)
                    "$startFormatted --> $endFormatted$trailingSettings"
                }
            }
        }

        val joined = shiftedLines.joinToString("\n")
        return if (useVttSyntax && !joined.trimStart().startsWith("WEBVTT", ignoreCase = true)) {
            "WEBVTT\n\n$joined"
        } else {
            joined
        }
    }

    fun parseTimestampMs(token: String): Long? {
        val clean = token.trim().replace(',', '.')
        val dotIdx = clean.lastIndexOf('.')
        if (dotIdx <= 0 || dotIdx + 1 >= clean.length) return null
        val millisPart = clean.substring(dotIdx + 1).take(3).padEnd(3, '0').toLongOrNull() ?: return null
        val hmsParts = clean.substring(0, dotIdx).split(':')
        return when (hmsParts.size) {
            3 -> {
                val h = hmsParts[0].toLongOrNull() ?: return null
                val m = hmsParts[1].toLongOrNull() ?: return null
                val s = hmsParts[2].toLongOrNull() ?: return null
                ((h * 3600L) + (m * 60L) + s) * 1000L + millisPart
            }
            2 -> {
                val m = hmsParts[0].toLongOrNull() ?: return null
                val s = hmsParts[1].toLongOrNull() ?: return null
                ((m * 60L) + s) * 1000L + millisPart
            }
            else -> null
        }
    }

    fun formatSubtitleTimestamp(ms: Long, isVtt: Boolean): String {
        val safeMs = ms.coerceAtLeast(0L)
        val hours = safeMs / 3_600_000L
        val minutes = (safeMs % 3_600_000L) / 60_000L
        val seconds = (safeMs % 60_000L) / 1_000L
        val millis = safeMs % 1_000L
        val sep = if (isVtt) '.' else ','
        return String.format(Locale.US, "%02d:%02d:%02d%c%03d", hours, minutes, seconds, sep, millis)
    }

    fun formatShortTimestamp(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun guessExtension(pathOrUrl: String, rawContent: String? = null): String {
        val lower = pathOrUrl.lowercase(Locale.US)
        if (lower.contains(".vtt")) return "vtt"
        if (lower.contains(".srt")) return "srt"
        if (rawContent != null && stripBomAndNormalizeLineEndings(rawContent).trimStart().startsWith("WEBVTT", ignoreCase = true)) {
            return "vtt"
        }
        return "srt"
    }

    fun guessMimeType(pathOrUrl: String): String {
        return if (pathOrUrl.lowercase(Locale.US).contains(".vtt")) {
            MimeTypes.TEXT_VTT
        } else {
            MimeTypes.APPLICATION_SUBRIP
        }
    }

    fun readTextFromUri(context: Context, uri: Uri): String {
        val stream = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
            ?: uri.path?.let { File(it).takeIf { f -> f.exists() }?.inputStream() }
            ?: throw IOException("Unable to read selected subtitle file.")
        return stream.use { input ->
            val bytes = input.readBytes()
            if (bytes.size > MAX_SUBTITLE_BYTES) {
                throw IOException("Subtitle file exceeds 5 MB limit.")
            }
            bytes.toString(Charsets.UTF_8)
        }
    }

    fun writePreparedSubtitleFile(
        context: Context,
        rawContent: String,
        extension: String = "srt",
        offsetMs: Long = 0L,
        prefix: String = "subtitle"
    ): File {
        val ext = if (extension.equals("vtt", ignoreCase = true)) "vtt" else "srt"
        val finalContent = if (offsetMs != 0L) {
            applyTimingShift(rawContent, offsetMs, forceVtt = ext == "vtt")
        } else {
            stripBomAndNormalizeLineEndings(rawContent)
        }
        val safePrefix = prefix.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "subtitle" }
        val dir = File(context.filesDir, "prepared_subtitles").apply {
            if (!exists()) mkdirs()
        }
        val outFile = File(dir, "${safePrefix}_${System.currentTimeMillis()}.$ext")
        outFile.writeText(finalContent, Charsets.UTF_8)
        return outFile
    }

    fun isLocalSubtitleUri(raw: String): Boolean {
        val t = raw.trim()
        return t.startsWith("content://") || t.startsWith("file://") || t.startsWith("file:/") || t.startsWith("/")
    }

    fun normalizeUri(raw: String): Uri {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("/") -> Uri.fromFile(File(trimmed))
            trimmed.startsWith("file://") -> Uri.fromFile(File(trimmed.removePrefix("file://")))
            else -> Uri.parse(trimmed)
        }
    }

    fun buildSubtitleConfiguration(
        subtitleUriString: String,
        language: String = "en"
    ): MediaItem.SubtitleConfiguration? {
        val clean = subtitleUriString.trim()
        if (clean.isBlank()) return null
        val uri = normalizeUri(clean)
        val mimeType = guessMimeType(clean)
        val langCode = language.ifBlank { "en" }
        return MediaItem.SubtitleConfiguration.Builder(uri)
            .setId(EXTERNAL_SUBTITLE_TRACK_ID)
            .setMimeType(mimeType)
            .setLanguage(langCode)
            .setLabel("English")
            .setRoleFlags(C.ROLE_FLAG_SUBTITLE)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT or C.SELECTION_FLAG_AUTOSELECT)
            .build()
    }

    fun buildMediaItem(
        videoUri: Uri,
        subtitleUriString: String?,
        subtitleLanguage: String = "en"
    ): MediaItem {
        val builder = MediaItem.Builder().setUri(videoUri)
        val subConfig = subtitleUriString?.takeIf { it.isNotBlank() }?.let {
            buildSubtitleConfiguration(it, subtitleLanguage)
        }
        if (subConfig != null) {
            builder.setSubtitleConfigurations(listOf(subConfig))
        }
        return builder.build()
    }

    fun isExternalUploadedTextFormat(format: androidx.media3.common.Format): Boolean {
        return format.id?.contains(EXTERNAL_SUBTITLE_TRACK_ID, ignoreCase = true) == true
    }

    /**
     * Pins ExoPlayer / Media3 text track selection exclusively to MovieRoom's uploaded external
     * sidecar subtitle (.srt/.vtt) when enabled, and disables embedded container subtitle tracks
     * (e.g., muxed Arabic/Korean tracks inside .mp4/.mkv) so unwanted subtitles never appear.
     */
    @OptIn(UnstableApi::class)
    fun applyUploadedSubtitleSelection(
        player: androidx.media3.common.Player,
        enabled: Boolean,
        hasUploadedSubtitle: Boolean,
        preferredLanguage: String = "en"
    ) {
        val tracks = player.currentTracks
        var matchedOverride: androidx.media3.common.TrackSelectionOverride? = null
        if (enabled && hasUploadedSubtitle) {
            for (group in tracks.groups) {
                if (group.type != C.TRACK_TYPE_TEXT) continue
                for (trackIndex in 0 until group.length) {
                    val format = group.getTrackFormat(trackIndex)
                    if (isExternalUploadedTextFormat(format)) {
                        matchedOverride = androidx.media3.common.TrackSelectionOverride(
                            group.mediaTrackGroup,
                            listOf(trackIndex)
                        )
                        break
                    }
                }
                if (matchedOverride != null) break
            }
        }

        val desiredDisabled = !enabled || !hasUploadedSubtitle || matchedOverride == null
        val currentParams = player.trackSelectionParameters
        val alreadyDisabled = C.TRACK_TYPE_TEXT in currentParams.disabledTrackTypes
        val hasMatchingOverride = if (desiredDisabled) {
            currentParams.overrides.values.none { it.type == C.TRACK_TYPE_TEXT }
        } else {
            val existing = currentParams.overrides[matchedOverride!!.mediaTrackGroup]
            existing == matchedOverride &&
                currentParams.overrides.values.count { it.type == C.TRACK_TYPE_TEXT } == 1
        }
        if (alreadyDisabled == desiredDisabled && hasMatchingOverride) {
            return
        }

        val builder = currentParams.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setSelectUndeterminedTextLanguage(false)

        if (desiredDisabled) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            builder
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(matchedOverride!!)
                .setPreferredTextLanguage(preferredLanguage.ifBlank { "en" })
        }

        player.trackSelectionParameters = builder.build()
    }

    @OptIn(UnstableApi::class)
    fun stylePlayerSubtitleView(
        playerView: PlayerView,
        style: SubtitleStyleConfig = SubtitleStyleConfig.DEFAULT
    ) {
        val subView = playerView.subtitleView ?: return
        subView.setApplyEmbeddedStyles(false)
        subView.setApplyEmbeddedFontSizes(false)
        val fgColor = style.colorPreset.androidColor
        val bgColor = if (style.backgroundEnabled) Color.argb(175, 0, 0, 0) else Color.TRANSPARENT
        val edgeType = if (style.shadowEnabled) {
            CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        } else {
            CaptionStyleCompat.EDGE_TYPE_NONE
        }
        val edgeColor = if (style.colorPreset == SubtitleColorPreset.BLACK) Color.WHITE else Color.BLACK
        subView.setStyle(
            CaptionStyleCompat(
                fgColor,
                bgColor,
                Color.TRANSPARENT,
                edgeType,
                edgeColor,
                Typeface.DEFAULT_BOLD
            )
        )
        subView.setFixedTextSize(
            TypedValue.COMPLEX_UNIT_SP,
            style.fontSizeSp.coerceIn(
                SubtitleStyleConfig.MIN_FONT_SIZE_SP,
                SubtitleStyleConfig.MAX_FONT_SIZE_SP
            )
        )
        subView.setBottomPaddingFraction(
            style.bottomPaddingFraction.coerceIn(
                SubtitleStyleConfig.MIN_BOTTOM_PADDING_FRACTION,
                SubtitleStyleConfig.MAX_BOTTOM_PADDING_FRACTION
            )
        )
    }
}
