package com.raycut.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.annotation.OptIn as AndroidOptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.raycut.app.ai.AiModelSpec
import com.raycut.app.effects.EffectPipelineBuilder
import com.raycut.app.ai.ModelInstallState
import com.raycut.app.editor.ColorPreset
import com.raycut.app.editor.EditorProject
import com.raycut.app.editor.ExportFps
import com.raycut.app.editor.ExportResolution
import com.raycut.app.editor.ExportSettings
import com.raycut.app.editor.ExportState
import com.raycut.app.editor.RealisticMode
import com.raycut.app.editor.RetextureStyle
import com.raycut.app.editor.TimelineOperations
import com.raycut.app.editor.UpscaleMode
import com.raycut.app.ui.theme.AccentCyan
import com.raycut.app.ui.theme.BgDark
import com.raycut.app.ui.theme.StatusAmber
import com.raycut.app.ui.theme.StatusGreen
import com.raycut.app.ui.theme.StatusRed
import com.raycut.app.ui.theme.SurfaceDark
import com.raycut.app.ui.theme.SurfaceElevated
import com.raycut.app.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RayCutApp(viewModel: RayCutViewModel) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showExportDialog by remember { mutableStateOf(false) }

    val project by viewModel.project.collectAsState()
    val exportState by viewModel.exportState.collectAsState()
    val modelStates by viewModel.modelStates.collectAsState()
    val notice by viewModel.noticeMessage.collectAsState()
    val pendingCellular by viewModel.pendingCellularModel.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(notice) {
        notice?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearNotice()
        }
    }

    Scaffold(
        containerColor = BgDark,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "RayCut",
                            fontWeight = FontWeight.Bold,
                            color = AccentCyan,
                            fontSize = 20.sp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Editor Video Game",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                },
                actions = {
                    if (selectedTab == 0) {
                        Button(
                            onClick = { showExportDialog = true },
                            enabled = project.clips.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Text("Ekspor MP4", fontSize = 12.sp)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceDark)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.VideoFile, contentDescription = null) },
                    label = { Text("Editor") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("Model AI") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Info, contentDescription = null) },
                    label = { Text("Tentang") }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> EditorTab(
                    project = project,
                    isExporting = exportState is ExportState.Exporting,
                    viewModel = viewModel
                )
                1 -> ModelsSettingsTab(
                    specs = viewModel.modelSpecs,
                    states = modelStates,
                    viewModel = viewModel
                )
                2 -> AboutTab()
            }
        }
    }

    if (showExportDialog) {
        ExportDialog(
            exportState = exportState,
            onDismiss = {
                showExportDialog = false
                if (exportState is ExportState.Completed || exportState is ExportState.Failed || exportState is ExportState.Cancelled) {
                    viewModel.resetExportState()
                }
            },
            onStartExport = { settings -> viewModel.startExport(settings) },
            onCancelExport = { viewModel.cancelExport() }
        )
    }

    pendingCellular?.let { spec ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissCellularWarning() },
            title = { Text("Peringatan Data Seluler") },
            text = {
                Text(
                    "Anda sedang menggunakan data seluler. Mengunduh ${spec.name} (~${spec.approxSizeMb} MB) dapat menggunakan kuota data Anda. Lanjutkan?"
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmCellularDownload() }) {
                    Text("Unduh Sekarang")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissCellularWarning() }) {
                    Text("Batal")
                }
            }
        )
    }
}

@AndroidOptIn(UnstableApi::class)
@Composable
private fun EditorTab(
    project: EditorProject,
    isExporting: Boolean,
    viewModel: RayCutViewModel
) {
    val context = LocalContext.current
    var showAddTextDialog by remember { mutableStateOf(false) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { viewModel.importVideo(it) }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { viewModel.setAudioTrack(it) }
    }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = false
        }
    }

    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }

    val selectedClip = project.clips.firstOrNull { it.id == project.selectedClipId }
        ?: project.clips.firstOrNull()
    val firstClipUri = selectedClip?.uriString

    LaunchedEffect(firstClipUri) {
        if (firstClipUri != null) {
            exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(firstClipUri)))
            exoPlayer.prepare()
        } else {
            exoPlayer.clearMediaItems()
        }
    }

    LaunchedEffect(project.effects) {
        try {
            exoPlayer.setVideoEffects(
                EffectPipelineBuilder.buildVideoEffects(project.effects, forExport = false)
            )
        } catch (_: Throwable) {
            // Keep preview running even if a device GPU rejects a shader effect
        }
    }

    LaunchedEffect(selectedClip?.speed) {
        selectedClip?.speed?.let { speed ->
            exoPlayer.setPlaybackSpeed(speed.coerceIn(0.25f, 4.0f))
        }
    }

    LaunchedEffect(isExporting) {
        if (isExporting) {
            exoPlayer.pause()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Preview with Before/After split slider
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black)
                    .border(1.dp, SurfaceElevated, RoundedCornerShape(12.dp))
                    .pointerInput(project.effects.splitPreviewEnabled) {
                        if (project.effects.splitPreviewEnabled) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val frac = (change.position.x / size.width.toFloat()).coerceIn(0.05f, 0.95f)
                                viewModel.setSplitPosition(frac)
                            }
                        }
                    }
            ) {
                if (firstClipUri != null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = true
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.VideoFile,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("Impor rekaman game untuk mulai mengedit", color = TextSecondary, fontSize = 13.sp)
                    }
                }

                // Split preview visual indicator line
                if (project.effects.splitPreviewEnabled && firstClipUri != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(2.dp)
                            .align(Alignment.CenterStart)
                            .padding(start = 0.dp)
                            .fillMaxWidth(project.effects.splitPosition)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(2.dp)
                                .align(Alignment.CenterEnd)
                                .background(AccentCyan)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Sebelum",
                            color = Color.White,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                        Text(
                            "Sesudah",
                            color = AccentCyan,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        // Split Preview toggle + Quick actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { videoPicker.launch(arrayOf("video/*")) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Video", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { showAddTextDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Teks", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { audioPicker.launch(arrayOf("audio/*")) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Musik", fontSize = 12.sp)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Geser", fontSize = 11.sp, color = TextSecondary)
                    Spacer(Modifier.width(4.dp))
                    Switch(
                        checked = project.effects.splitPreviewEnabled,
                        onCheckedChange = { viewModel.setSplitPreview(it) }
                    )
                }
            }
        }

        // Timeline Clips
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Timeline (${TimelineOperations.formatTimeMs(project.totalDurationMs)})",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        if (project.selectedClipId != null) {
                            TextButton(
                                onClick = { viewModel.splitSelectedClipAtMidpoint() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Potong", fontSize = 12.sp)
                            }
                        }
                    }

                    if (project.clips.isEmpty()) {
                        Text(
                            "Belum ada klip. Ketuk + Video untuk menambahkan.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(project.clips, key = { it.id }) { clip ->
                                val selected = clip.id == project.selectedClipId
                                Column(
                                    modifier = Modifier
                                        .width(136.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) SurfaceElevated else BgDark)
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) AccentCyan else SurfaceElevated,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .clickable { viewModel.selectClip(clip.id) }
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        clip.displayName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        "${TimelineOperations.formatTimeMs(clip.effectiveDurationMs)} • ${"%.1f".format(clip.speed)}x",
                                        fontSize = 10.sp,
                                        color = TextSecondary
                                    )
                                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                        IconButton(
                                            onClick = { viewModel.removeClip(clip.id) },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Hapus",
                                                tint = StatusRed,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        project.clips.find { it.id == project.selectedClipId }?.let { selected ->
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Kecepatan klip terpilih: ${"%.2f".format(selected.speed)}x",
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                            Slider(
                                value = selected.speed,
                                onValueChange = { viewModel.setSelectedClipSpeed(it) },
                                valueRange = 0.25f..3.0f
                            )
                        }
                    }

                    project.audioTrack?.let { audio ->
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(BgDark, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Musik: ${audio.displayName}",
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { viewModel.clearAudioTrack() },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        }
                    }

                    if (project.textOverlays.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        project.textOverlays.forEach { overlay ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Teks: \"${overlay.text}\"", fontSize = 11.sp, color = TextSecondary)
                                IconButton(
                                    onClick = { viewModel.removeTextOverlay(overlay.id) },
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Effects Panel
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Efek Visual", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }

                    // 1. Upscale
                    Text("1. Upscale", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UpscaleMode.entries.forEach { mode ->
                            FilterChip(
                                selected = project.effects.upscaleMode == mode,
                                onClick = { viewModel.setUpscaleMode(mode) },
                                label = { Text(mode.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    if (project.effects.upscaleMode != UpscaleMode.NONE) {
                        EffectSlider("Intensitas Upscale", project.effects.upscaleIntensity) {
                            viewModel.setUpscaleIntensity(it)
                        }
                    }

                    // 2. RT Look
                    Text("2. RT Look (Bloom + AO & Pantulan Tiruan)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    EffectSlider("Bloom (Shader)", project.effects.bloomIntensity) {
                        viewModel.setBloomIntensity(it)
                    }
                    EffectSlider("Ambient Occlusion Tiruan", project.effects.rtLookAoIntensity) {
                        viewModel.setAoIntensity(it)
                    }
                    EffectSlider("Pantulan Tiruan", project.effects.rtLookReflectionIntensity) {
                        viewModel.setReflectionIntensity(it)
                    }

                    // 3. Color Preset
                    Text("3. Preset Warna", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ColorPreset.entries) { preset ->
                            FilterChip(
                                selected = project.effects.colorPreset == preset,
                                onClick = { viewModel.setColorPreset(preset) },
                                label = { Text(preset.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    if (project.effects.colorPreset != ColorPreset.NONE) {
                        EffectSlider("Intensitas Preset", project.effects.colorPresetIntensity) {
                            viewModel.setColorPresetIntensity(it)
                        }
                    }

                    // 4. MSAA 4x4 Anti-Aliasing
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("4. MSAA 4x4", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text(
                                "Haluskan tepi bergerigi & noise partikel",
                                fontSize = 10.sp,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = project.effects.msaa4x4Enabled,
                            onCheckedChange = { viewModel.setMsaa4x4Enabled(it) }
                        )
                    }
                    if (project.effects.msaa4x4Enabled) {
                        EffectSlider("Kekuatan MSAA 4x4", project.effects.msaa4x4Intensity) {
                            viewModel.setMsaa4x4Intensity(it)
                        }
                    }

                    // 5. Retexture (Gaya)
                    Text("5. Retexture (Gaya)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(RetextureStyle.entries) { style ->
                            FilterChip(
                                selected = project.effects.retextureStyle == style,
                                onClick = { viewModel.setRetextureStyle(style) },
                                label = { Text(style.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    if (project.effects.retextureStyle != RetextureStyle.NONE) {
                        EffectSlider("Intensitas Retexture", project.effects.retextureIntensity) {
                            viewModel.setRetextureIntensity(it)
                        }
                    }

                    // 6. Preset Realistis
                    val rp = project.effects.realisticPreset
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("6. Preset Realistis", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text(
                                "AO tipis, kabut, blur latar, filmic, bloom, grain, vignette, motion blur",
                                fontSize = 10.sp,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = rp.enabled,
                            onCheckedChange = { on -> viewModel.updateRealisticPreset { it.copy(enabled = on) } }
                        )
                    }
                    if (rp.enabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RealisticMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = rp.mode == mode,
                                    onClick = { viewModel.updateRealisticPreset { it.copy(mode = mode) } },
                                    label = { Text(mode.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        EffectSlider("Intensitas Realistis", rp.intensity) { v ->
                            viewModel.updateRealisticPreset { it.copy(intensity = v) }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = rp.aoEnabled,
                                    onClick = { viewModel.updateRealisticPreset { it.copy(aoEnabled = !it.aoEnabled) } },
                                    label = { Text("AO", fontSize = 11.sp) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = rp.fogEnabled,
                                    onClick = { viewModel.updateRealisticPreset { it.copy(fogEnabled = !it.fogEnabled) } },
                                    label = { Text("Kabut", fontSize = 11.sp) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = rp.bgBlurEnabled,
                                    onClick = { viewModel.updateRealisticPreset { it.copy(bgBlurEnabled = !it.bgBlurEnabled) } },
                                    label = { Text("Blur Latar", fontSize = 11.sp) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = rp.filmicToneEnabled,
                                    onClick = { viewModel.updateRealisticPreset { it.copy(filmicToneEnabled = !it.filmicToneEnabled) } },
                                    label = { Text("Filmic", fontSize = 11.sp) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = rp.bloomEnabled,
                                    onClick = { viewModel.updateRealisticPreset { it.copy(bloomEnabled = !it.bloomEnabled) } },
                                    label = { Text("Bloom", fontSize = 11.sp) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = rp.grainEnabled,
                                    onClick = { viewModel.updateRealisticPreset { it.copy(grainEnabled = !it.grainEnabled) } },
                                    label = { Text("Grain", fontSize = 11.sp) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = rp.vignetteEnabled,
                                    onClick = { viewModel.updateRealisticPreset { it.copy(vignetteEnabled = !it.vignetteEnabled) } },
                                    label = { Text("Vignette", fontSize = 11.sp) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = rp.motionBlurEnabled,
                                    onClick = { viewModel.updateRealisticPreset { it.copy(motionBlurEnabled = !it.motionBlurEnabled) } },
                                    label = { Text("Motion Blur", fontSize = 11.sp) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Tandai Area HUD (tidak diblur)",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                            Switch(
                                checked = rp.hudExclusionEnabled,
                                onCheckedChange = { on ->
                                    viewModel.updateRealisticPreset { it.copy(hudExclusionEnabled = on) }
                                }
                            )
                        }
                    }

                    // 7. Smooth FPS (optional last)
                    Text(
                        "7. Smooth FPS (Opsional): menunggu model interpolasi frame TFLite yang kompatibel.",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
            }
        }
    }

    if (showAddTextDialog) {
        var input by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddTextDialog = false },
            title = { Text("Tambah Teks Overlay") },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Teks") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addTextOverlay(input)
                    showAddTextDialog = false
                }) {
                    Text("Tambahkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddTextDialog = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun EffectSlider(label: String, value: Float, onValueChange: (Float) -> Unit) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, fontSize = 11.sp, color = TextSecondary)
            Text("${(value * 100).toInt()}%", fontSize = 11.sp, color = AccentCyan)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = 0f..1f)
    }
}

@Composable
private fun ModelsSettingsTab(
    specs: List<AiModelSpec>,
    states: Map<String, ModelInstallState>,
    viewModel: RayCutViewModel
) {
    var manualImportTarget by remember { mutableStateOf<AiModelSpec?>(null) }

    val tflitePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val spec = manualImportTarget
        if (uri != null && spec != null) {
            viewModel.importManualModel(spec, uri)
        }
        manualImportTarget = null
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                "Pengaturan > Model AI",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Text(
                "APK tidak menyertakan model AI. Unduh model di bawah atau impor file .tflite secara manual. Semua inferensi berjalan di perangkat (GPU dengan cadangan CPU).",
                color = TextSecondary,
                fontSize = 12.sp
            )
        }

        items(specs, key = { it.id }) { spec ->
            val state = states[spec.id] ?: ModelInstallState.NotInstalled
            ModelCard(
                spec = spec,
                state = state,
                onDownloadOrResume = { viewModel.requestDownloadModel(spec) },
                onPause = { viewModel.pauseDownload(spec.id) },
                onDelete = { viewModel.deleteModel(spec) },
                onManualImport = {
                    manualImportTarget = spec
                    tflitePicker.launch(arrayOf("*/*"))
                }
            )
        }
    }
}

@Composable
private fun ModelCard(
    spec: AiModelSpec,
    state: ModelInstallState,
    onDownloadOrResume: () -> Unit,
    onPause: () -> Unit,
    onDelete: () -> Unit,
    onManualImport: () -> Unit
) {
    val (statusText, statusColor) = when (state) {
        is ModelInstallState.NotInstalled -> "Belum dipasang" to TextSecondary
        is ModelInstallState.Downloading -> if (state.isPaused) "Dijeda (${state.progressPercent}%)" to StatusAmber else "Mengunduh (${state.progressPercent}%)" to AccentCyan
        is ModelInstallState.Processing -> state.message to AccentCyan
        is ModelInstallState.Ready -> "Siap (${state.backendLabel})" to StatusGreen
        is ModelInstallState.Failed -> "Gagal" to StatusRed
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(spec.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(
                    statusText,
                    color = statusColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .background(statusColor.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            Text(spec.description, fontSize = 12.sp, color = TextSecondary)
            Text(
                "${spec.format} • ${spec.precision} • ~${spec.approxSizeMb} MB • Lisensi ${spec.license}",
                fontSize = 11.sp,
                color = TextSecondary
            )

            if (state is ModelInstallState.Downloading) {
                LinearProgressIndicator(
                    progress = { state.progressPercent / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            } else if (state is ModelInstallState.Processing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else if (state is ModelInstallState.Failed) {
                Text(state.reason, color = StatusRed, fontSize = 11.sp)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (state) {
                    is ModelInstallState.NotInstalled -> {
                        Button(onClick = onDownloadOrResume) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Unduh & Pasang", fontSize = 12.sp)
                        }
                    }
                    is ModelInstallState.Downloading -> {
                        if (state.isPaused) {
                            Button(onClick = onDownloadOrResume) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Lanjutkan", fontSize = 12.sp)
                            }
                        } else {
                            OutlinedButton(onClick = onPause) {
                                Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Jeda", fontSize = 12.sp)
                            }
                        }
                    }
                    is ModelInstallState.Failed -> {
                        Button(onClick = onDownloadOrResume) {
                            Text("Coba lagi", fontSize = 12.sp)
                        }
                    }
                    is ModelInstallState.Ready -> {
                        OutlinedButton(
                            onClick = onDelete,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusRed)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Hapus", fontSize = 12.sp)
                        }
                    }
                    is ModelInstallState.Processing -> {}
                }

                if (state !is ModelInstallState.Processing) {
                    OutlinedButton(onClick = onManualImport) {
                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Impor .tflite", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportDialog(
    exportState: ExportState,
    onDismiss: () -> Unit,
    onStartExport: (ExportSettings) -> Unit,
    onCancelExport: () -> Unit
) {
    var resolution by remember { mutableStateOf(ExportResolution.P1080) }
    var fps by remember { mutableStateOf(ExportFps.FPS_60) }

    AlertDialog(
        onDismissRequest = {
            if (exportState !is ExportState.Exporting) onDismiss()
        },
        title = { Text("Ekspor MP4") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (exportState) {
                    is ExportState.Idle -> {
                        Text("Resolusi", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExportResolution.entries.forEach { res ->
                                FilterChip(
                                    selected = resolution == res,
                                    onClick = { resolution = res },
                                    label = { Text(res.label) }
                                )
                            }
                        }
                        Text("Frame rate", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExportFps.entries.forEach { f ->
                                FilterChip(
                                    selected = fps == f,
                                    onClick = { fps = f },
                                    label = { Text(f.label) }
                                )
                            }
                        }
                    }
                    is ExportState.Exporting -> {
                        Text("${exportState.message} (${exportState.progressPercent}%)", fontSize = 13.sp)
                        LinearProgressIndicator(
                            progress = { exportState.progressPercent / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    is ExportState.Completed -> {
                        Text("Ekspor selesai!", color = StatusGreen, fontWeight = FontWeight.Bold)
                        Text(exportState.outputPath, fontSize = 11.sp, color = TextSecondary)
                    }
                    is ExportState.Cancelled -> {
                        Text(exportState.message, color = StatusAmber)
                    }
                    is ExportState.Failed -> {
                        Text(exportState.errorMessage, color = StatusRed, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            when (exportState) {
                is ExportState.Idle -> Button(onClick = { onStartExport(ExportSettings(resolution, fps)) }) {
                    Text("Mulai Ekspor")
                }
                is ExportState.Exporting -> OutlinedButton(onClick = onCancelExport) {
                    Text("Batal Ekspor")
                }
                else -> Button(onClick = onDismiss) {
                    Text("Tutup")
                }
            }
        },
        dismissButton = {
            if (exportState is ExportState.Idle) {
                TextButton(onClick = onDismiss) { Text("Batal") }
            }
        }
    )
}

@Composable
private fun AboutTab() {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("RayCut v1.0.0", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = AccentCyan)
            Text(
                "Aplikasi edit video rekaman game yang seluruh pemrosesannya berjalan di perangkat menggunakan Kotlin, Jetpack Compose, Media3, OpenGL ES, dan LiteRT.",
                fontSize = 13.sp,
                color = TextSecondary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Catatan: Efek RT Look adalah pendekatan visual berbasis shader dan estimasi kedalaman (bukan ray tracing perangkat keras). Upscale shader menggunakan penajaman adaptif gaya FSR 1.",
                fontSize = 11.sp,
                color = TextSecondary
            )
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = SurfaceDark)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Lisensi Model & Pustaka Open-Source", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("• Real-ESRGAN General x4v3 — BSD-3-Clause (Qualcomm AI Hub / Hugging Face)", fontSize = 12.sp)
                    Text("• Depth Anything V2 Small — Apache License 2.0 (LiteRT Community / Hugging Face)", fontSize = 12.sp)
                    Text("• Fast-Neural-Style-LiteRT (Candy, Mosaic, Rain Princess, Udnie) — BSD-3-Clause", fontSize = 12.sp)
                    Text("• AndroidX Media3 (ExoPlayer & Transformer) — Apache License 2.0", fontSize = 12.sp)
                    Text("• LiteRT (TensorFlow Lite) — Apache License 2.0", fontSize = 12.sp)
                    Text("• Jetpack Compose & Material 3 — Apache License 2.0", fontSize = 12.sp)
                }
            }
        }
    }
}
