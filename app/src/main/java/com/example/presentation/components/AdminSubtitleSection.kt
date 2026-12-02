package com.example.presentation.components

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.presentation.viewmodel.AdminViewModel
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinematicRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.util.SubtitleUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reusable Admin English Subtitle manager card used in both Movie Upload/Edit and Episode Add/Edit dialogs.
 *
 * Supports:
 * 1. Picking local .srt / .vtt files from device storage (validates format & cue timings).
 * 2. Pulling English subtitles from SubDL / OpenSubtitles APIs once keys are configured in AI Studio Secrets.
 * 3. Quick timing offset nudges (-2s, -0.5s, +0.5s, +2s, Reset) before uploading to Cloudflare R2.
 */
@Composable
fun AdminSubtitleSection(
    subtitleUrl: String,
    defaultSearchTitle: String,
    tmdbId: Int? = null,
    seasonNumber: Int? = null,
    episodeNumber: Int? = null,
    isOriginalLanguageHint: Boolean = true,
    adminViewModel: AdminViewModel?,
    onSubtitleChanged: (newUrlOrUri: String, preparedLocalUri: Uri?) -> Unit,
    modifier: Modifier = Modifier,
    sectionTitle: String? = null,
    helperSubtitle: String? = null
) {
    val context = LocalContext.current

    var rawOriginalText by remember(subtitleUrl) { mutableStateOf<String?>(null) }
    var preparedExt by remember(subtitleUrl) { mutableStateOf(SubtitleUtils.guessExtension(subtitleUrl)) }
    var offsetMs by remember(subtitleUrl) { mutableLongStateOf(0L) }
    var statusLabel by remember(subtitleUrl) { mutableStateOf<String?>(null) }
    var errorMessage by remember(subtitleUrl) { mutableStateOf<String?>(null) }
    var selectedFileName by remember(subtitleUrl) { mutableStateOf<String?>(null) }

    var showOnlinePullPanel by remember { mutableStateOf(false) }
    var onlineQuery by remember(defaultSearchTitle) { mutableStateOf(defaultSearchTitle) }

    val searchResults = adminViewModel?.subtitleSearchResults?.collectAsState()?.value ?: emptyList()
    val isSearching = adminViewModel?.isSearchingSubtitles?.collectAsState()?.value ?: false
    val isDownloading = adminViewModel?.isDownloadingSubtitle?.collectAsState()?.value ?: false
    val searchMessage = adminViewModel?.subtitleSearchMessage?.collectAsState()?.value

    // Inspect initial remote/local subtitle if one is already attached
    LaunchedEffect(subtitleUrl) {
        if (subtitleUrl.isBlank()) {
            statusLabel = null
            errorMessage = null
            selectedFileName = null
        } else if (rawOriginalText == null && SubtitleUtils.isLocalSubtitleUri(subtitleUrl)) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val uri = SubtitleUtils.normalizeUri(subtitleUrl)
                    val text = SubtitleUtils.readTextFromUri(context, uri)
                    val validation = SubtitleUtils.validateAndInspect(text, subtitleUrl)
                    text to validation
                }.getOrNull()
            }
            if (loaded != null && loaded.second.isValid) {
                rawOriginalText = loaded.second.normalizedContent
                preparedExt = SubtitleUtils.guessExtension(subtitleUrl, loaded.first)
                statusLabel = loaded.second.summaryText()
                errorMessage = null
            }
        }
    }

    fun applyRawSubtitleContent(
        rawText: String,
        sourceName: String,
        prefix: String
    ) {
        val inspection = SubtitleUtils.validateAndInspect(rawText, sourceName)
        if (!inspection.isValid) {
            errorMessage = inspection.errorMessage ?: "Invalid .srt or .vtt file"
            statusLabel = null
            return
        }
        val ext = SubtitleUtils.guessExtension(sourceName, inspection.normalizedContent)
        val outFile = SubtitleUtils.writePreparedSubtitleFile(
            context = context,
            rawContent = inspection.normalizedContent,
            extension = ext,
            offsetMs = 0L,
            prefix = prefix
        )
        val outUri = Uri.fromFile(outFile)
        rawOriginalText = inspection.normalizedContent
        preparedExt = ext
        offsetMs = 0L
        selectedFileName = sourceName
        statusLabel = inspection.summaryText()
        errorMessage = null
        onSubtitleChanged(outUri.toString(), outUri)
    }

    fun applyTimingAdjustment(newOffsetMs: Long) {
        val baseContent = rawOriginalText ?: return
        val shiftedText = SubtitleUtils.applyTimingShift(
            rawContent = baseContent,
            offsetMs = newOffsetMs,
            forceVtt = preparedExt == "vtt"
        )
        val inspection = SubtitleUtils.validateAndInspect(shiftedText, "shifted.$preparedExt")
        val outFile = SubtitleUtils.writePreparedSubtitleFile(
            context = context,
            rawContent = shiftedText,
            extension = preparedExt,
            offsetMs = 0L,
            prefix = "sub_sync"
        )
        val outUri = Uri.fromFile(outFile)
        offsetMs = newOffsetMs
        statusLabel = if (inspection.isValid) inspection.summaryText() else statusLabel
        errorMessage = null
        onSubtitleChanged(outUri.toString(), outUri)
    }

    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) { }

            var displayName = "subtitle.srt"
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (cursor.moveToFirst() && idx != -1) {
                        displayName = cursor.getString(idx)?.takeIf { it.isNotBlank() } ?: displayName
                    }
                }
            } catch (_: Exception) { }

            try {
                val rawText = SubtitleUtils.readTextFromUri(context, uri)
                applyRawSubtitleContent(
                    rawText = rawText,
                    sourceName = displayName,
                    prefix = "device_sub"
                )
            } catch (e: Exception) {
                errorMessage = e.message ?: "Unable to open subtitle file"
                statusLabel = null
            }
        }
    }

    val hasAttachedSub = subtitleUrl.isNotBlank()

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                errorMessage != null -> CinematicRed.copy(alpha = 0.6f)
                hasAttachedSub -> Color(0xFF00C853).copy(alpha = 0.45f)
                else -> Color(0x28FFFFFF)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_subtitle_section")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.ClosedCaption,
                        contentDescription = null,
                        tint = if (hasAttachedSub) Color(0xFF69F0AE) else AmberGold,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = sectionTitle?.takeIf { it.isNotBlank() } ?: "English Subtitle (.SRT / .VTT)",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = helperSubtitle?.takeIf { it.isNotBlank() } ?: if (isOriginalLanguageHint) {
                                "Auto-shown on screen for Original movies & episodes"
                            } else {
                                "Optional English CC track (toggleable by viewers)"
                            },
                            color = TextSecondary,
                            fontSize = 10.sp
                        )
                    }
                }

                if (hasAttachedSub) {
                    Surface(
                        color = Color(0xFF1B3D2B),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "EN READY",
                            color = Color(0xFF69F0AE),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Primary Dual-Ingestion Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        subtitlePickerLauncher.launch(
                            arrayOf(
                                "application/x-subrip",
                                "text/vtt",
                                "text/plain",
                                "application/octet-stream",
                                "*/*"
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_upload_subtitle_device")
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Device .SRT/.VTT", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }

                if (adminViewModel != null) {
                    OutlinedButton(
                        onClick = {
                            val nextOpen = !showOnlinePullPanel
                            showOnlinePullPanel = nextOpen
                            if (nextOpen && onlineQuery.isBlank() && defaultSearchTitle.isNotBlank()) {
                                onlineQuery = defaultSearchTitle
                            }
                            if (nextOpen && onlineQuery.isNotBlank() && searchResults.isEmpty()) {
                                adminViewModel.searchOnlineSubtitles(
                                    title = onlineQuery,
                                    tmdbId = tmdbId,
                                    seasonNumber = seasonNumber,
                                    episodeNumber = episodeNumber
                                )
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (showOnlinePullPanel) AmberGold else Color(0x44FFFFFF)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("btn_pull_subtitle_online")
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, tint = AmberGold, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pull Online", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            // Attached subtitle summary + timing sync nudge controls
            if (hasAttachedSub) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = SurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF69F0AE),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = selectedFileName ?: subtitleUrl.substringAfterLast('/').ifBlank { "English Subtitle Attached" },
                                        color = TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = statusLabel ?: if (SubtitleUtils.isLocalSubtitleUri(subtitleUrl)) {
                                            "Ready to upload to Cloudflare R2 on Save"
                                        } else {
                                            "Synced on Cloudflare R2 • English CC"
                                        },
                                        color = Color(0xFF69F0AE),
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    rawOriginalText = null
                                    offsetMs = 0L
                                    statusLabel = null
                                    errorMessage = null
                                    selectedFileName = null
                                    onSubtitleChanged("", null)
                                },
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("btn_clear_subtitle")
                            ) {
                                Icon(Icons.Default.Clear, contentDescription = "Remove Subtitle", tint = CinematicRed, modifier = Modifier.size(16.dp))
                            }
                        }

                        // Timing offset nudge controls (available when local subtitle text is loaded)
                        if (rawOriginalText != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider(color = Color(0x1FFFFFFF))
                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Timer, contentDescription = null, tint = AmberGold, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    val offsetSec = offsetMs / 1000.0
                                    val sign = if (offsetMs > 0) "+" else ""
                                    Text(
                                        text = "Timing Sync: $sign${String.format(java.util.Locale.US, "%.1fs", offsetSec)}",
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                if (offsetMs != 0L) {
                                    Text(
                                        text = "Reset",
                                        color = ElectricBlue,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { applyTimingAdjustment(0L) }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    -2000L to "-2s",
                                    -500L to "-0.5s",
                                    500L to "+0.5s",
                                    2000L to "+2s"
                                ).forEach { (delta, label) ->
                                    Surface(
                                        color = SurfaceDark,
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { applyTimingAdjustment(offsetMs + delta) }
                                    ) {
                                        Text(
                                            text = label,
                                            color = TextPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(vertical = 6.dp),
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Validation / download error message
            errorMessage?.let { err ->
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CinematicRed.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = CinematicRed, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = err, color = CinematicRed, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }

            // Expandable Online Subtitle Resource Pull Panel (SubDL / OpenSubtitles)
            AnimatedVisibility(visible = showOnlinePullPanel && adminViewModel != null) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    HorizontalDivider(color = Color(0x1FFFFFFF))
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = onlineQuery,
                            onValueChange = { onlineQuery = it },
                            placeholder = { Text("Movie or series title...", color = TextTertiary, fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AmberGold, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AmberGold,
                                unfocusedBorderColor = Color(0x33FFFFFF),
                                focusedContainerColor = SurfaceElevated,
                                unfocusedContainerColor = SurfaceElevated,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                adminViewModel?.searchOnlineSubtitles(
                                    title = onlineQuery,
                                    tmdbId = tmdbId,
                                    seasonNumber = seasonNumber,
                                    episodeNumber = episodeNumber
                                )
                            },
                            enabled = !isSearching && onlineQuery.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = Color.Black),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp)
                        ) {
                            if (isSearching) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
                            } else {
                                Text("Search", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (isDownloading) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = ElectricBlue)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Downloading & validating English subtitle...", color = ElectricBlue, fontSize = 11.sp)
                        }
                    }

                    searchMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = SurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(10.dp)
                            ) {
                                Icon(Icons.Default.Subtitles, contentDescription = null, tint = AmberGold, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = msg, color = TextSecondary, fontSize = 11.sp, lineHeight = 15.sp)
                            }
                        }
                    }

                    if (searchResults.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                        ) {
                            searchResults.take(6).forEach { candidate ->
                                Surface(
                                    color = SurfaceElevated,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !isDownloading) {
                                            adminViewModel?.downloadOnlineSubtitle(
                                                context = context,
                                                candidate = candidate,
                                                episodeNumberHint = episodeNumber,
                                                onSuccess = { uri, label ->
                                                    val rawText = SubtitleUtils.readTextFromUri(context, uri)
                                                    applyRawSubtitleContent(
                                                        rawText = rawText,
                                                        sourceName = "${candidate.releaseName.take(36)}.${candidate.formatHint}",
                                                        prefix = candidate.provider.name.lowercase()
                                                    )
                                                    statusLabel = label
                                                    showOnlinePullPanel = false
                                                },
                                                onError = { err ->
                                                    errorMessage = err
                                                }
                                            )
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = candidate.releaseName,
                                                color = TextPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${candidate.provider.displayName} • EN${if (candidate.hearingImpaired) " (CC/HI)" else ""} • ${candidate.downloadCount} DLs",
                                                color = TextSecondary,
                                                fontSize = 10.sp
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Icon(
                                            imageVector = Icons.Default.CloudDownload,
                                            contentDescription = "Download subtitle",
                                            tint = ElectricBlue,
                                            modifier = Modifier.size(18.dp)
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
}
