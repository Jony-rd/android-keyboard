package org.futo.inputmethod.latin.uix.studio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import org.futo.inputmethod.latin.uix.settings.ScreenTitle
import org.futo.inputmethod.latin.uix.getSettingBlocking
import org.futo.inputmethod.latin.uix.setSetting
import org.futo.inputmethod.latin.uix.theme.CrystalKeyDrawable
import org.futo.inputmethod.latin.uix.theme.SculptedKeycapDrawable
import org.futo.inputmethod.v2keyboard.KeyboardSettings
import org.futo.inputmethod.v2keyboard.KeyboardSizeSettingKind
import java.util.UUID
import kotlin.math.roundToInt

private enum class StudioTab(val label: String) {
    Workspace("Workspace"),
    Presets("Presets"),
    Spacing("Spacing"),
    Glass("Keycaps"),
    Effects("Effects"),
    Arrows("Arrows"),
    Divider("Divider"),
    Photos("Photos"),
    Coding("Coding"),
    Sounds("Sounds")
}

@Composable
fun StudioDesignerScreen(
    navController: NavHostController = rememberNavController(),
    initialTab: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var config by remember { mutableStateOf(StudioConfigStore.get(context)) }
    val mediaVersion by StudioMediaStore.version.collectAsState()
    var activeTab by remember(initialTab) {
        val resolved = StudioTab.entries.firstOrNull {
            it.name.equals(initialTab, ignoreCase = true) || it.label.equals(initialTab, ignoreCase = true)
        } ?: StudioTab.Workspace
        mutableStateOf(resolved)
    }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    // Track which key the user is picking a custom photo for (survives activity recreation)
    var pendingPhotoKeyId by rememberSaveable { mutableStateOf<String?>(null) }
    var customKeyInput by remember { mutableStateOf("") }

    // Saved user presets & muscle-memory sizing snapshot
    var customPresets by remember { mutableStateOf(StudioConfigStore.getCustomPresets(context)) }
    var hasSavedSizing by remember {
        mutableStateOf(StudioConfigStore.getSavedSizingSnapshot(context).isNotBlank())
    }

    // Confirmation dialogs so nothing ever resets by accident
    var pendingPresetConfirm by remember { mutableStateOf<Triple<String, StudioDesignConfig, Boolean>?>(null) } // (name, cfg, isCustom)
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var newPresetName by remember { mutableStateOf("") }
    var showResetConfirm by remember { mutableStateOf(false) }
    var liveTestValue by remember { mutableStateOf(TextFieldValue("")) }
    val liveTestFocus = remember { FocusRequester() }
    var collapseMockPreview by remember { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current

    val keyPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val targetId = pendingPhotoKeyId
        if (uri == null) {
            statusMessage = "Photo selection cancelled"
        } else if (targetId == null) {
            statusMessage = "Could not tell which key was chosen — please tap Pick again."
        } else {
            val (ok, msg) = StudioMediaStore.saveKeyPhoto(context, targetId, uri)
            statusMessage = if (ok) {
                "Added photo to ${StudioMediaStore.displayNameForKeyId(targetId)}"
            } else {
                msg
            }
        }
        pendingPhotoKeyId = null
    }

    val dividerPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            statusMessage = "Photo selection cancelled"
        } else {
            val (ok, msg) = StudioMediaStore.saveDividerPhoto(context, uri)
            if (ok) {
                val updated = config.copy(splitDividerStyle = "photo")
                config = updated
                scope.launch { StudioConfigStore.save(context, updated) }
                statusMessage = "Divider graphic applied!"
            } else {
                statusMessage = msg
            }
        }
    }

    val liveBgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            statusMessage = "Background selection cancelled"
        } else {
            val (ok, msg) = StudioMediaStore.saveLiveBackground(context, uri)
            if (ok) {
                val updated = config.copy(
                    liveBgEnabled = true,
                    liveBgScale = 1.0f,
                    liveBgOffsetX = 0.0f,
                    liveBgOffsetY = 0.0f
                )
                config = updated
                scope.launch { StudioConfigStore.save(context, updated) }
            }
            statusMessage = msg
        }
    }
    val exportLiveBgLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        val src = StudioMediaStore.getLiveBackgroundFile(context)
        if (uri == null) {
            statusMessage = "Export cancelled"
        } else if (src == null || !src.exists()) {
            statusMessage = "No background GIF/photo saved yet"
        } else {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            src.inputStream().use { inp -> inp.copyTo(out) }
                        } ?: return@withContext false to "Could not open destination file"
                        true to "Saved ${src.name}! You can attach it in chat with your setup JSON."
                    } catch (e: Exception) {
                        false to "Save failed: ${e.message ?: "storage error"}"
                    }
                }
                statusMessage = res.second
            }
        }
    }
    val onExportLiveBg: () -> Unit = {
        val src = StudioMediaStore.getLiveBackgroundFile(context)
        if (src == null || !src.exists()) {
            statusMessage = "No background GIF/photo saved yet"
        } else {
            val ext = src.extension.lowercase().ifBlank { "gif" }
            exportLiveBgLauncher.launch("studio_setup_bg.$ext")
        }
    }
    val onCopySetupJson: () -> Unit = {
        try {
            val encoded = StudioConfigStore.encode(config)
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Studio Setup JSON", encoded))
            statusMessage = "Copied setup JSON! Paste it in chat (zero typing data included)."
        } catch (e: Exception) {
            statusMessage = "Could not copy setup: ${e.message ?: "clipboard error"}"
        }
    }

    val splitLeftPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            statusMessage = "Left split photo cancelled"
        } else {
            val (ok, msg) = StudioMediaStore.saveSplitHalfPhoto(context, isLeft = true, uri = uri)
            if (ok) {
                val updated = config.copy(splitHalfBgEnabled = true)
                config = updated
                scope.launch { StudioConfigStore.save(context, updated) }
            }
            statusMessage = msg
        }
    }

    val splitRightPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            statusMessage = "Right split photo cancelled"
        } else {
            val (ok, msg) = StudioMediaStore.saveSplitHalfPhoto(context, isLeft = false, uri = uri)
            if (ok) {
                val updated = config.copy(splitHalfBgEnabled = true)
                config = updated
                scope.launch { StudioConfigStore.save(context, updated) }
            }
            statusMessage = msg
        }
    }

    val cablePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            statusMessage = "Cable photo cancelled"
        } else {
            val (ok, msg) = StudioMediaStore.saveCablePhoto(context, uri)
            if (ok) {
                val updated = config.copy(bridgeCableEnabled = true, bridgeCableUsePhoto = true)
                config = updated
                scope.launch { StudioConfigStore.save(context, updated) }
            }
            statusMessage = msg
        }
    }

    val trackpadPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            statusMessage = "Trackpad photo cancelled"
        } else {
            val (ok, msg) = StudioMediaStore.saveTrackpadPhoto(context, uri)
            if (ok) {
                val updated = config.copy(trackpadEnabled = true, trackpadUsePhoto = true)
                config = updated
                scope.launch { StudioConfigStore.save(context, updated) }
            }
            statusMessage = msg
        }
    }

    var soundRefreshKey by remember { mutableStateOf(0) }
    var isImportingZip by remember { mutableStateOf(false) }
    val zipSoundPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            statusMessage = "ZIP import cancelled"
        } else {
            isImportingZip = true
            statusMessage = "Decoding Mechvibes sound pack..."
            scope.launch {
                val (ok, msg) = withContext(Dispatchers.IO) {
                    StudioSoundPackImporter.importZip(context, uri)
                }
                isImportingZip = false
                if (ok) {
                    StudioSoundManager.clearLoadedCache()
                    soundRefreshKey++
                    val updated = config.copy(soundPack = "imported_zip")
                    config = updated
                    StudioConfigStore.save(context, updated)
                    StudioSoundManager.preview(context, "imported_zip", 'a'.code)
                }
                statusMessage = msg
            }
        }
    }
    val customSoundPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            statusMessage = "Sound file cancelled"
        } else {
            val (ok, msg) = StudioSoundManager.saveCustomSound(context, uri, "letter")
            if (ok) {
                soundRefreshKey++
                val updated = config.copy(soundPack = "user_custom")
                config = updated
                scope.launch { StudioConfigStore.save(context, updated) }
            }
            statusMessage = msg
        }
    }

    var pendingSaveJob by remember { mutableStateOf<Job?>(null) }
    fun update(newConfig: StudioDesignConfig) {
        val clean = newConfig.clamped()
        config = clean
        pendingSaveJob?.cancel()
        pendingSaveJob = scope.launch {
            kotlinx.coroutines.delay(140)
            StudioConfigStore.save(context, clean)
        }
    }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            kotlinx.coroutines.delay(3800)
            statusMessage = null
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScreenTitle("Studio Designer", showBack = true, navController = navController)

        if (!collapseMockPreview && activeTab != StudioTab.Workspace) {
            // Sticky live spaceship/console top bar preview
            StudioTopBarConsole.PreviewBar(
                cfg = config,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            )
            if (config.suggestionBarStyle != "classic") {
                Spacer(Modifier.height(2.dp))
                StudioSuggestionBar.PreviewBar(
                    cfg = config,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                )
            }
            Spacer(Modifier.height(config.suggestionBarBottomGapDp.coerceIn(0f, 16f).dp))
            // Sticky live split-keyboard preview card
            StudioLivePreviewCard(
                config = config,
                mediaVersion = mediaVersion,
                onKeyTap = { soundCode ->
                    if (config.soundPack != "off" && config.soundPack != "system") {
                        StudioSoundManager.preview(context, config.soundPack, soundCode)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            )
        }

        statusMessage?.let { msg ->
            Text(
                text = msg,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(6.dp))

        // Clean scrollable tab chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StudioTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { activeTab = tab },
                    label = { Text(tab.label, fontSize = 13.sp) }
                )
            }
        }

        val renderExtraTab: @Composable (StudioTab) -> Unit = { tab ->
            when (tab) {
                StudioTab.Workspace -> Unit
                StudioTab.Presets -> PresetsTab(
                    current = config,
                    customPresets = customPresets,
                    onToggleKeepSpacing = { keep -> update(config.copy(keepSpacingOnPreset = keep)) },
                    onRequestApplyBuiltIn = { preset -> pendingPresetConfirm = Triple(preset.name, preset.config, false) },
                    onRequestApplyCustom = { saved -> pendingPresetConfirm = Triple(saved.name, saved.config, true) },
                    onDeleteCustom = { saved ->
                        val updated = customPresets.filterNot { it.id == saved.id }
                        customPresets = updated
                        scope.launch { StudioConfigStore.saveCustomPresets(context, updated) }
                        statusMessage = "Deleted preset \"${saved.name}\""
                    },
                    onOpenSaveDialog = {
                        newPresetName = "My Setup ${customPresets.size + 1}"
                        showSavePresetDialog = true
                    },
                    onCopySetupJson = onCopySetupJson,
                    onExportLiveBg = onExportLiveBg,
                    hasLiveBg = StudioMediaStore.hasLiveBackground(context)
                )
                StudioTab.Spacing -> SpacingTab(
                    config = config,
                    hasSavedSizing = hasSavedSizing,
                    onUpdate = ::update,
                    onSaveCurrentSize = {
                        val portraitKey = KeyboardSettings[KeyboardSizeSettingKind.Portrait]
                        val raw = portraitKey?.let { context.applicationContext.getSettingBlocking(it) } ?: ""
                        if (raw.isBlank()) {
                            statusMessage = "Open the keyboard once and resize it first, then save."
                        } else {
                            scope.launch { StudioConfigStore.saveSizingSnapshot(context, raw) }
                            hasSavedSizing = true
                            update(config.copy(sizeLocked = true))
                            statusMessage = "Saved & locked your current keyboard size!"
                        }
                    },
                    onRestoreSavedSize = {
                        val snap = StudioConfigStore.getSavedSizingSnapshot(context)
                        val portraitKey = KeyboardSettings[KeyboardSizeSettingKind.Portrait]
                        if (snap.isBlank() || portraitKey == null) {
                            statusMessage = "No saved keyboard size yet."
                        } else {
                            scope.launch { context.applicationContext.setSetting(portraitKey, snap) }
                            statusMessage = "Restored saved size! Switch to keyboard to see it."
                        }
                    }
                )
                StudioTab.Glass -> GlassTab(config, ::update)
                StudioTab.Effects -> EffectsTab(config, ::update)
                StudioTab.Arrows -> ArrowsTab(config, ::update)
                StudioTab.Divider -> DividerTab(
                    config = config,
                    mediaVersion = mediaVersion,
                    onUpdate = ::update,
                    onPickDividerPhoto = { dividerPhotoPicker.launch(arrayOf("image/*")) },
                    onRemoveDividerPhoto = {
                        StudioMediaStore.removeDividerPhoto(context)
                        statusMessage = "Removed divider graphic"
                    }
                )
                StudioTab.Photos -> PhotosTab(
                    config = config,
                    mediaVersion = mediaVersion,
                    customKeyInput = customKeyInput,
                    onCustomKeyInputChange = { customKeyInput = it },
                    onUpdate = ::update,
                    onPickKeyPhoto = { keyId ->
                        pendingPhotoKeyId = keyId
                        keyPhotoPicker.launch(arrayOf("image/*"))
                    },
                    onRemoveKeyPhoto = { keyId ->
                        StudioMediaStore.removeKeyPhoto(context, keyId)
                        statusMessage = "Removed photo from ${StudioMediaStore.displayNameForKeyId(keyId)}"
                    },
                    onPickLiveBg = { liveBgPicker.launch(arrayOf("image/*")) },
                    onRemoveLiveBg = {
                        StudioMediaStore.removeLiveBackground(context)
                        statusMessage = "Removed live GIF/photo background"
                    },
                    onExportLiveBg = onExportLiveBg,
                    onPickSplitLeft = { splitLeftPicker.launch(arrayOf("image/*")) },
                    onRemoveSplitLeft = {
                        StudioMediaStore.removeSplitHalfPhoto(context, isLeft = true)
                        statusMessage = "Removed left split photo"
                    },
                    onPickSplitRight = { splitRightPicker.launch(arrayOf("image/*")) },
                    onRemoveSplitRight = {
                        StudioMediaStore.removeSplitHalfPhoto(context, isLeft = false)
                        statusMessage = "Removed right split photo"
                    }
                )
                StudioTab.Coding -> CodingTab(config, ::update)
                StudioTab.Sounds -> SoundsTab(
                    config = config,
                    soundRefreshKey = soundRefreshKey,
                    isImportingZip = isImportingZip,
                    onUpdate = ::update,
                    onTestPack = { packId, code -> StudioSoundManager.preview(context, packId, code) },
                    onImportZipPack = {
                        zipSoundPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream", "*/*"))
                    },
                    onRemoveZipPack = {
                        StudioSoundPackImporter.removePack(context)
                        StudioSoundManager.clearLoadedCache()
                        soundRefreshKey++
                        if (config.soundPack == "imported_zip") {
                            update(config.copy(soundPack = "creamy_thock"))
                        }
                        statusMessage = "Removed imported Mechvibes pack"
                    },
                    onImportCustomSound = { customSoundPicker.launch(arrayOf("audio/*")) },
                    onRemoveCustomSound = {
                        StudioSoundManager.removeCustomSound(context, "letter")
                        soundRefreshKey++
                        if (config.soundPack == "user_custom") {
                            update(config.copy(soundPack = "off"))
                        }
                        statusMessage = "Removed custom sound clip"
                    }
                )
            }
        }

        if (activeTab == StudioTab.Workspace) {
            StudioWorkspaceScreen(
                config = config,
                mediaVersion = mediaVersion,
                onUpdate = ::update,
                onPickCablePhoto = { cablePhotoPicker.launch(arrayOf("image/*")) },
                onRemoveCablePhoto = {
                    StudioMediaStore.removeCablePhoto(context)
                    statusMessage = "Removed custom cable graphic"
                },
                onPickTrackpadPhoto = { trackpadPhotoPicker.launch(arrayOf("image/*")) },
                onRemoveTrackpadPhoto = {
                    StudioMediaStore.removeTrackpadPhoto(context)
                    statusMessage = "Removed custom trackpad graphic"
                },
                extraTabContent = { dockName ->
                    val mapped = StudioTab.entries.firstOrNull {
                        it.name.equals(dockName, ignoreCase = true) || it.label.equals(dockName, ignoreCase = true)
                    }
                    if (mapped != null) renderExtraTab(mapped)
                },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        } else {
        // Scrollable controls for active tab
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            renderExtraTab(activeTab)

            Spacer(Modifier.height(10.dp))

            OutlinedButton(
                onClick = { showResetConfirm = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Reset Settings to Default")
            }

            Text(
                text = "All changes save instantly and apply live to your keyboard — no APK rebuild needed.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            )
        }
        }

        // Pinned real keyboard test dock so your actual phone keyboard stays open while editing sliders!
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.94f),
            tonalElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = liveTestValue,
                    onValueChange = { liveTestValue = it },
                    placeholder = { Text("Tap to open REAL keyboard…", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(liveTestFocus)
                        .onFocusChanged { if (it.isFocused) collapseMockPreview = true }
                )
                OutlinedButton(
                    onClick = {
                        val sample = "or "
                        liveTestValue = TextFieldValue(sample, selection = TextRange(sample.length))
                        collapseMockPreview = true
                        try { liveTestFocus.requestFocus() } catch (_: Exception) {}
                        keyboardController?.show()
                    }
                ) {
                    Text("or '", fontSize = 12.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { collapseMockPreview = !collapseMockPreview }
                ) {
                    Text(if (collapseMockPreview) "Preview" else "Hide", fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }

    // Confirmation dialog before applying any preset
    pendingPresetConfirm?.let { (presetName, presetCfg, isCustom) ->
        val keepSpacing = config.keepSpacingOnPreset && !isCustom
        AlertDialog(
            onDismissRequest = { pendingPresetConfirm = null },
            title = { Text("Apply \"$presetName\"?") },
            text = {
                Text(
                    if (keepSpacing) {
                        "Your key spacing, gaps, size lock, and sound settings will STAY safe. Only the look (glass, divider, arrows, top bar) will change."
                    } else if (isCustom) {
                        "Load your full saved preset including its spacing and sounds?"
                    } else {
                        "\"Keep my spacing\" is OFF, so this will replace both your look AND your spacing/sound settings."
                    }
                )
            },
            confirmButton = {
                Button(onClick = {
                    val next = if (isCustom) presetCfg else config.mergePreset(presetCfg, config.keepSpacingOnPreset)
                    update(next)
                    if (next.soundPack != "off" && next.soundPack != "system") {
                        StudioSoundManager.preview(context, next.soundPack, 'a'.code)
                    }
                    statusMessage = if (keepSpacing) {
                        "Applied \"$presetName\" (spacing kept!)"
                    } else {
                        "Applied \"$presetName\""
                    }
                    pendingPresetConfirm = null
                }) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPresetConfirm = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Save Current Setup as a Custom Preset dialog
    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("Save Current Setup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Saves your exact spacing, glass, divider, top bar, arrows & sound settings so you can jump back anytime.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newPresetName,
                        onValueChange = { newPresetName = it },
                        label = { Text("Preset name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = newPresetName.trim().ifEmpty { "My Setup ${customPresets.size + 1}" }
                    val item = CustomStudioPreset(
                        id = UUID.randomUUID().toString(),
                        name = trimmed,
                        config = config.clamped()
                    )
                    val updated = listOf(item) + customPresets
                    customPresets = updated
                    scope.launch { StudioConfigStore.saveCustomPresets(context, updated) }
                    statusMessage = "Saved preset \"$trimmed\""
                    showSavePresetDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Reset confirmation dialog
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset all Studio settings?") },
            text = {
                Text("This resets your spacing, colors, divider, top bar, and sound back to defaults. Your saved custom presets and photos stay safe.")
            },
            confirmButton = {
                Button(onClick = {
                    update(StudioDesignConfig())
                    statusMessage = "Reset Studio Designer to defaults"
                    showResetConfirm = false
                }) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StudioLivePreviewCard(
    config: StudioDesignConfig,
    mediaVersion: Int,
    onKeyTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    // Re-read divider bitmap / live GIF whenever media changes
    val dividerKey = mediaVersion
    val liveBgFile = remember(mediaVersion, config.liveBgEnabled) {
        if (config.liveBgEnabled) StudioMediaStore.getLiveBackgroundFile(context) else null
    }
    val hasSplitBg = remember(mediaVersion, config.splitHalfBgEnabled) {
        config.splitHalfBgEnabled && StudioMediaStore.hasAnySplitHalfPhoto(context)
    }

    Box(
        modifier = modifier
            .height(178.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0F172A),
                        Color(0xFF1E1B4B),
                        Color(0xFF311042),
                        Color(0xFF0B3B4F)
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
    ) {
        if (liveBgFile != null) {
            StudioLiveBackgroundView(
                file = liveBgFile,
                dimAlpha = config.liveBgDimAlpha,
                reloadKey = mediaVersion,
                scale = config.liveBgScale,
                offsetX = config.liveBgOffsetX,
                offsetY = config.liveBgOffsetY,
                modifier = Modifier.fillMaxSize()
            )
        } else if (!hasSplitBg) {
            // Subtle colorful bokeh backdrop blobs to show glass transparency clearly
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(Color(0xFF00F0FF).copy(alpha = 0.20f), radius = size.minDimension * 0.48f, center = androidx.compose.ui.geometry.Offset(size.width * 0.22f, size.height * 0.30f))
                drawCircle(Color(0xFFFF2A85).copy(alpha = 0.20f), radius = size.minDimension * 0.44f, center = androidx.compose.ui.geometry.Offset(size.width * 0.78f, size.height * 0.65f))
                drawCircle(Color(0xFF8B5CF6).copy(alpha = 0.18f), radius = size.minDimension * 0.40f, center = androidx.compose.ui.geometry.Offset(size.width * 0.52f, size.height * 0.20f))
            }
        }
        if (hasSplitBg) {
            StudioSplitHalfBgView(
                cfg = config,
                mediaVersion = mediaVersion,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (config.splitShellEnabled && config.splitShellStyle != "off") {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val leftCol = Color(config.splitShellLeftColor)
                val rightCol = Color(if (config.splitShellSyncColors) config.splitShellLeftColor else config.splitShellRightColor)
                val glow = config.splitShellUnderglow.coerceIn(0f, 1f)
                val midW = size.width * 0.43f
                val gapHalf = size.width * 0.06f
                // Left 3D stepped shell preview silhouette
                val lRect = androidx.compose.ui.geometry.Rect(6f * density, 6f * density, midW, size.height - 6f * density)
                val rRect = androidx.compose.ui.geometry.Rect(size.width * 0.5f + gapHalf, 6f * density, size.width - 6f * density, size.height - 6f * density)
                if (glow > 0.05f) {
                    drawRoundRect(
                        color = leftCol.copy(alpha = 0.22f * glow),
                        topLeft = lRect.topLeft,
                        size = lRect.size,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f * density),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 8f * density)
                    )
                    drawRoundRect(
                        color = rightCol.copy(alpha = 0.22f * glow),
                        topLeft = rRect.topLeft,
                        size = rRect.size,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f * density),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 8f * density)
                    )
                }
                drawRoundRect(
                    color = leftCol.copy(alpha = 0.72f),
                    topLeft = lRect.topLeft,
                    size = lRect.size,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f * density),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.4f * density)
                )
                drawRoundRect(
                    color = rightCol.copy(alpha = 0.72f),
                    topLeft = rRect.topLeft,
                    size = rRect.size,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f * density),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.4f * density)
                )
            }
        }
        Box(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp)) {

        // Split divider live render right down the center gap
        if (config.splitDividerStyle != "none") {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val unused = dividerKey
                val gapW = size.width * 0.17f
                val drawW = (gapW * config.splitDividerWidthFraction).coerceAtLeast(6f * density)
                val cx = size.width * 0.5f
                drawIntoCanvas { canvas ->
                    StudioSplitDividerRenderer.drawStyledDivider(
                        canvas.nativeCanvas,
                        context,
                        config,
                        cx - drawW * 0.5f,
                        4f * density,
                        cx + drawW * 0.5f,
                        size.height * 0.76f,
                        density
                    )
                }
            }
        }

        val hGap = (3f * config.horizontalGapScale).coerceIn(1.5f, 7f).dp
        val vGap = (3f * config.verticalGapScale).coerceIn(1.5f, 7f).dp
        val delGap = (config.deleteLeftGapDp * 0.62f).coerceIn(0f, 18f).dp
        val spaceTopGap = (config.spacebarTopGapDp * 0.55f).coerceIn(0f, 16f).dp
        val arrowWeight = (0.85f * config.arrowRowHeightScale).coerceIn(0.32f, 1.35f)
        val arrowTopGap = (config.arrowRowTopGapDp * 0.55f).coerceIn(0f, 15f).dp
        val rowWeight = (1.0f * config.rowHeightScale).coerceIn(0.85f, 1.35f)

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(vGap)
        ) {
            // Row 1 (split)
            Row(modifier = Modifier.weight(rowWeight).fillMaxWidth()) {
                Row(modifier = Modifier.weight(0.415f), horizontalArrangement = Arrangement.spacedBy(hGap)) {
                    listOf("Q", "W", "E", "R", "T").forEach { l ->
                        PreviewKey(l, "char_${l.lowercase()}", config, mediaVersion, Modifier.weight(1f).fillMaxSize()) { onKeyTap(l[0].code) }
                    }
                }
                Spacer(Modifier.weight(0.17f))
                Row(modifier = Modifier.weight(0.415f), horizontalArrangement = Arrangement.spacedBy(hGap)) {
                    listOf("Y", "U", "I", "O", "P").forEach { l ->
                        PreviewKey(l, "char_${l.lowercase()}", config, mediaVersion, Modifier.weight(1f).fillMaxSize()) { onKeyTap(l[0].code) }
                    }
                }
            }

            // Row 2 (split with Shift + Delete + adjustable Delete left gap!)
            Row(modifier = Modifier.weight(rowWeight).fillMaxWidth()) {
                Row(modifier = Modifier.weight(0.415f), horizontalArrangement = Arrangement.spacedBy(hGap)) {
                    PreviewKey("⇧", "shift", config, mediaVersion, Modifier.weight(1.2f).fillMaxSize(), isFunctional = true) { onKeyTap(-1) }
                    listOf("Z", "X", "C").forEach { l ->
                        PreviewKey(l, "char_${l.lowercase()}", config, mediaVersion, Modifier.weight(1f).fillMaxSize()) { onKeyTap(l[0].code) }
                    }
                }
                Spacer(Modifier.weight(0.17f))
                Row(modifier = Modifier.weight(0.415f), horizontalArrangement = Arrangement.spacedBy(hGap), verticalAlignment = Alignment.CenterVertically) {
                    listOf("N", "M").forEach { l ->
                        PreviewKey(l, "char_${l.lowercase()}", config, mediaVersion, Modifier.weight(1f).fillMaxSize()) { onKeyTap(l[0].code) }
                    }
                    if (delGap > 0.dp) Spacer(Modifier.width(delGap))
                    PreviewKey("⌫", "delete", config, mediaVersion, Modifier.weight(1.35f).fillMaxSize(), isFunctional = true) { onKeyTap(-5) }
                }
            }

            // Adjustable space right above Spacebar row!
            if (spaceTopGap > 0.dp) Spacer(Modifier.height(spaceTopGap))

            // Bottom row (True Split Spacebar & spacing preview!)
            val bGap = hGap + (config.bottomKeyGapDp * 0.45f).dp
            val fnW = config.bottomFunctionalWidthScale.coerceIn(0.65f, 1.35f)
            if (config.splitBottomRow) {
                Row(modifier = Modifier.weight(rowWeight).fillMaxWidth()) {
                    Row(modifier = Modifier.weight(0.415f), horizontalArrangement = Arrangement.spacedBy(bGap)) {
                        PreviewKey("?123", "symbol", config, mediaVersion, Modifier.weight(0.95f * fnW).fillMaxSize(), isFunctional = true) { onKeyTap(-3) }
                        PreviewKey(",", "comma", config, mediaVersion, Modifier.weight(0.75f * fnW).fillMaxSize(), isFunctional = true) { onKeyTap(','.code) }
                        PreviewKey("☺", "emoji", config, mediaVersion, Modifier.weight(0.85f * fnW).fillMaxSize(), isFunctional = true) { onKeyTap(-2) }
                        PreviewKey("space", "space", config, mediaVersion, Modifier.weight(1.6f).fillMaxSize(), isSpacebar = true) { onKeyTap(32) }
                    }
                    Spacer(Modifier.weight(0.17f))
                    Row(modifier = Modifier.weight(0.415f), horizontalArrangement = Arrangement.spacedBy(bGap)) {
                        PreviewKey("space", "space", config, mediaVersion, Modifier.weight(1.8f).fillMaxSize(), isSpacebar = true) { onKeyTap(32) }
                        PreviewKey(".", "period", config, mediaVersion, Modifier.weight(0.80f * fnW).fillMaxSize(), isFunctional = true) { onKeyTap('.'.code) }
                        PreviewKey("↵", "enter", config, mediaVersion, Modifier.weight(1.15f * fnW).fillMaxSize(), isEnter = true) { onKeyTap(10) }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.weight(rowWeight).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(bGap)
                ) {
                    PreviewKey("?123", "symbol", config, mediaVersion, Modifier.weight(1.0f * fnW).fillMaxSize(), isFunctional = true) { onKeyTap(-3) }
                    PreviewKey(",", "comma", config, mediaVersion, Modifier.weight(0.75f * fnW).fillMaxSize(), isFunctional = true) { onKeyTap(','.code) }
                    PreviewKey("☺", "emoji", config, mediaVersion, Modifier.weight(0.85f * fnW).fillMaxSize(), isFunctional = true) { onKeyTap(-2) }
                    PreviewKey("space", "space", config, mediaVersion, Modifier.weight(3.2f).fillMaxSize(), isSpacebar = true) { onKeyTap(32) }
                    PreviewKey(".", "period", config, mediaVersion, Modifier.weight(0.80f * fnW).fillMaxSize(), isFunctional = true) { onKeyTap('.'.code) }
                    PreviewKey("↵", "enter", config, mediaVersion, Modifier.weight(1.15f * fnW).fillMaxSize(), isEnter = true) { onKeyTap(10) }
                }
            }

            // Arrow row (splits under left/right blocks when enabled!)
            if (arrowTopGap > 0.dp) Spacer(Modifier.height(arrowTopGap))
            if (config.splitArrowRow) {
                Row(modifier = Modifier.weight(arrowWeight).fillMaxWidth()) {
                    Row(modifier = Modifier.weight(0.415f), horizontalArrangement = Arrangement.spacedBy(bGap)) {
                        PreviewKey("▲", "arrow_up", config, mediaVersion, Modifier.weight(1f).fillMaxSize(), isArrow = true) { onKeyTap('a'.code) }
                        PreviewKey("▼", "arrow_down", config, mediaVersion, Modifier.weight(1f).fillMaxSize(), isArrow = true) { onKeyTap('a'.code) }
                    }
                    Spacer(Modifier.weight(0.17f))
                    Row(modifier = Modifier.weight(0.415f), horizontalArrangement = Arrangement.spacedBy(bGap)) {
                        PreviewKey("◀", "arrow_left", config, mediaVersion, Modifier.weight(1f).fillMaxSize(), isArrow = true) { onKeyTap('a'.code) }
                        PreviewKey("▶", "arrow_right", config, mediaVersion, Modifier.weight(1f).fillMaxSize(), isArrow = true) { onKeyTap('a'.code) }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.weight(arrowWeight).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(bGap)
                ) {
                    listOf("▲" to "arrow_up", "▼" to "arrow_down", "◀" to "arrow_left", "▶" to "arrow_right").forEach { (sym, keyId) ->
                        PreviewKey(sym, keyId, config, mediaVersion, Modifier.weight(1f).fillMaxSize(), isArrow = true) { onKeyTap('a'.code) }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun PreviewKey(
    label: String,
    keyId: String,
    config: StudioDesignConfig,
    mediaVersion: Int,
    modifier: Modifier = Modifier,
    isFunctional: Boolean = false,
    isSpacebar: Boolean = false,
    isEnter: Boolean = false,
    isArrow: Boolean = false,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val photoBmp = remember(keyId, mediaVersion) {
        StudioMediaStore.getKeyBitmap(context, keyId)
    }

    val glassActive = config.glassAllLetters
    val glassTint = config.glassTintColor
    val arrowTint = if (config.arrowUseCustomColor) config.arrowAccentColor else config.glassTintColor
    val cornerDp = if (glassActive || isArrow) config.glassCornerRadiusDp.coerceAtMost(14f) else 6f

    val usesArrowStyle = isArrow || (config.arrowApplyToDelete && keyId == "delete")
    val drawable = remember(config, usesArrowStyle, isEnter, isSpacebar, isFunctional, cornerDp) {
        when {
            usesArrowStyle -> StudioArrowKeyHelper.buildDrawable(config, density, 0xFF22D3EE.toInt(), pressed = false)
            config.keycap3dEnabled && !glassActive -> SculptedKeycapDrawable(
                style = config.keycap3dStyle,
                cornerRadiusPx = cornerDp * density,
                depthPx = config.keycap3dDepthDp * density * 0.65f,
                bevelStrength = config.keycap3dBevel,
                rimMode = config.keycap3dRimMode,
                rimStrength = config.keycap3dRimStrength,
                baseColor = if (config.keycap3dUseCustomColor) {
                    when {
                        isEnter -> config.keycap3dEnterColor
                        isSpacebar -> config.keycap3dSpaceColor
                        isFunctional -> config.keycap3dFuncColor
                        else -> config.keycap3dColor
                    }
                } else {
                    when {
                        isEnter -> config.splitShellLeftColor
                        isFunctional -> 0xFF1F2733.toInt()
                        else -> 0xFF283240.toInt()
                    }
                },
                accentColor = config.splitShellLeftColor,
                pressed = false,
                isAccentKey = isEnter,
                density = density * 0.72f
            )
            isEnter && glassActive && config.glassEnter -> CrystalKeyDrawable(
                cornerRadiusPx = cornerDp * density,
                shadowPx = 2.2f * density,
                tint = glassTint,
                pressed = false,
                tintAlpha = (config.glassTintStrength + 0.18f).coerceAtMost(0.55f),
                highlightStrength = config.glassHighlightStrength,
                rimBrightness = (config.glassRimBrightness + 0.35f).coerceAtMost(1f),
                shadowScale = config.glassShadowDepth,
                rimWidthScale = 1.5f,
                forcedRimColor = glassTint
            )
            glassActive && (!isSpacebar || config.glassSpacebar) -> CrystalKeyDrawable(
                cornerRadiusPx = cornerDp * density,
                shadowPx = 1.8f * density,
                tint = glassTint,
                pressed = false,
                tintAlpha = if (isFunctional) config.glassTintStrength + 0.06f else config.glassTintStrength,
                highlightStrength = config.glassHighlightStrength,
                rimBrightness = config.glassRimBrightness,
                shadowScale = config.glassShadowDepth
            )
            else -> null
        }
    }

    val fgColor = if (usesArrowStyle) {
        Color(StudioArrowKeyHelper.resolveForegroundColor(config, 0xFF22D3EE.toInt(), 0xFFFFFFFF.toInt()))
    } else if (config.keycap3dEnabled && !glassActive) {
        val bgCol = if (config.keycap3dUseCustomColor) {
            when {
                isEnter -> config.keycap3dEnterColor
                isSpacebar -> config.keycap3dSpaceColor
                isFunctional -> config.keycap3dFuncColor
                else -> config.keycap3dColor
            }
        } else {
            when {
                isEnter -> config.splitShellLeftColor
                isFunctional -> 0xFF1F2733.toInt()
                else -> 0xFF283240.toInt()
            }
        }
        val lum = (0.299f * ((bgCol ushr 16) and 0xFF) + 0.587f * ((bgCol ushr 8) and 0xFF) + 0.114f * (bgCol and 0xFF)) / 255f
        if (!config.keycap3dUseCustomColor || isEnter || isFunctional || isSpacebar) {
            if (lum > 0.60f) Color(0xFF0F172A) else Color.White
        } else {
            Color(config.keycap3dTextColor)
        }
    } else {
        Color.White
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerDp.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (photoBmp != null) {
            Image(
                bitmap = photoBmp.asImageBitmap(),
                contentDescription = label,
                contentScale = ContentScale.Crop,
                alpha = config.keyPhotoOpacity,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (usesArrowStyle && photoBmp == null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawIntoCanvas { canvas ->
                    StudioArrowKeyHelper.drawBackdropIfNeeded(
                        canvas.nativeCanvas, size.width, size.height, config, density, 0xFF22D3EE.toInt()
                    )
                }
            }
        }
        if (drawable != null && (photoBmp == null || config.keyPhotoGlassOverlay)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawIntoCanvas { canvas ->
                    drawable.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
                    drawable.draw(canvas.nativeCanvas)
                }
            }
        } else if (drawable == null && photoBmp == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (isEnter) Color(glassTint).copy(alpha = 0.78f) else Color.White.copy(alpha = 0.14f))
            )
        }
        if (photoBmp == null || config.keyPhotoShowLabel) {
            Text(
                text = if (isSpacebar) "SPACE" else label,
                color = fgColor,
                fontSize = when {
                    isSpacebar -> 7.sp
                    label.length > 2 -> 7.sp
                    isArrow -> 11.sp
                    else -> 10.sp
                },
                fontWeight = if (isArrow || isEnter) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CyberdeckTab(
    config: StudioDesignConfig,
    mediaVersion: Int,
    onUpdate: (StudioDesignConfig) -> Unit,
    onPickCablePhoto: () -> Unit,
    onRemoveCablePhoto: () -> Unit,
    onPickTrackpadPhoto: () -> Unit,
    onRemoveTrackpadPhoto: () -> Unit
) {
    val context = LocalContext.current
    val hasCablePhoto = remember(mediaVersion) { StudioMediaStore.hasCablePhoto(context) }
    val hasTrackpadPhoto = remember(mediaVersion) { StudioMediaStore.hasTrackpadPhoto(context) }

    // --- 1. 3D Stepped Split Shells + AMOLED Underglow ---
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("3D Stepped Split Shells + Underglow", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "Hugs the real staggered outline of your left and right keys with 3D beveled walls and realistic AMOLED underglow — never a plain straight line.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StudioSwitch(
                title = "Enable 3D split shells",
                subtitle = "Shows raised sculpted shells and underglow around both halves",
                checked = config.splitShellEnabled,
                onCheckedChange = { onUpdate(config.copy(splitShellEnabled = it)) }
            )
            StudioSlider(
                "Outer side margin (keeps blocks off screen edges!)",
                "${config.splitSideMarginDp.roundToInt()} dp",
                config.splitSideMarginDp,
                0f..90f
            ) {
                val cleanMargin = it.coerceIn(0f, 90f)
                onUpdate(config.copy(splitSideMarginDp = cleanMargin, splitFullEdge = cleanMargin <= 0.5f))
            }
            StudioSlider(
                "Minimum center gap (protects Left 'Y')",
                "${config.splitCenterGapMinDp.roundToInt()} dp",
                config.splitCenterGapMinDp,
                4f..32f
            ) {
                onUpdate(config.copy(splitCenterGapMinDp = it))
            }
            StudioSlider(
                "Spacebar stick-out toward center",
                "${config.splitSpacebarStickOutDp.roundToInt()} dp",
                config.splitSpacebarStickOutDp,
                -16f..20f
            ) {
                onUpdate(config.copy(splitSpacebarStickOutDp = it))
            }
            Text("Edge Hardware Accessories (fills side margins!)", fontSize = 13.sp, fontWeight = FontWeight.Medium)
            val edgeStyles = listOf(
                "plug_stub" to "Side Plug Stub",
                "usb_glow_bars" to "USB Glow Bars",
                "side_cables" to "Side Cables",
                "dual_usb_ports" to "Dual USB-C Ports",
                "metal_brackets" to "Metal Brackets",
                "status_leds" to "Status LEDs",
                "vent_grilles" to "Cooling Vents",
                "cyber_rails" to "Cyber Rails",
                "none" to "Off"
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                edgeStyles.forEach { (id, label) ->
                    FilterChip(
                        selected = config.edgeAccessoryStyle == id,
                        onClick = { onUpdate(config.copy(edgeAccessoryStyle = id)) },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }
            if (config.edgeAccessoryStyle != "none") {
                ColorSwatchRow("Accessory glow color", config.edgeAccessoryColor) {
                    onUpdate(config.copy(edgeAccessoryColor = it))
                }
                StudioSlider("Accessory glow", "${(config.edgeAccessoryGlow * 100).roundToInt()}%", config.edgeAccessoryGlow, 0f..1f) {
                    onUpdate(config.copy(edgeAccessoryGlow = it))
                }
            }

            // Full-Width Outer-Margin Cooling Vents, Heat-Pipes & Spinning ARGB Fans!
            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)))
            Text("Spinning ARGB Fans & Cooling Vents (Full-Width Layer)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "Sits freely in the outer left/right strips with zero clipping! Runs on its own light layer so it won't slow down typing.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StudioSwitch("Enable side fans & vents", "Shows chunky exhaust vents, heat-pipes, or spinning ARGB fans in the outer margins", config.sideFanEnabled) {
                onUpdate(config.copy(sideFanEnabled = it))
            }
            if (config.sideFanEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0A0D12))
                ) {
                    StudioDeckOverlay.SideRigPreview(config, modifier = Modifier.fillMaxSize())
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "cyber_vents_fan" to "Vent + ARGB Fan",
                        "argb_fan" to "ARGB Fan",
                        "dual_mini_fans" to "Dual Mini Fans",
                        "industrial_vent" to "Cooling Vents",
                        "heatpipe_vent" to "Heat-Pipes",
                        "off" to "Off"
                    ).forEach { (id, label) ->
                        FilterChip(
                            selected = config.sideFanStyle == id,
                            onClick = { onUpdate(config.copy(sideFanStyle = id)) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("both" to "Both Sides", "left" to "Left Only", "right" to "Right Only").forEach { (id, label) ->
                        FilterChip(
                            selected = config.sideFanSides == id,
                            onClick = { onUpdate(config.copy(sideFanSides = id)) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
                Text("Fan lighting style", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioDeckOverlay.fanModeOptions.forEach { (id, label) ->
                        FilterChip(
                            selected = config.sideFanMode == id,
                            onClick = { onUpdate(config.copy(sideFanMode = id, sideFanArgb = (id == "rainbow_ring"))) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
                ColorSwatchRow("Fan LED color", config.sideFanColor) {
                    onUpdate(config.copy(sideFanColor = it, sideFanArgb = false))
                }
                StudioSlider("Fan LED brightness", "${(config.sideFanBrightness * 100).roundToInt()}%", config.sideFanBrightness, 0.3f..1.6f) {
                    onUpdate(config.copy(sideFanBrightness = it))
                }
                StudioSlider("Fan / vent size", "${config.sideFanSizeDp.roundToInt()} dp", config.sideFanSizeDp, 20f..64f) {
                    onUpdate(config.copy(sideFanSizeDp = it))
                }
                StudioSlider("Fan spin speed (0 = still)", "${String.format("%.2f", config.sideFanSpeed)}x", config.sideFanSpeed, 0f..2.0f) {
                    onUpdate(config.copy(sideFanSpeed = it))
                }
                StudioSlider("Vertical position (Y)", "${(config.sideFanY * 100).roundToInt()}%", config.sideFanY, 0.28f..0.88f) {
                    onUpdate(config.copy(sideFanY = it))
                }
                StudioSlider("Edge offset (X)", "${config.sideFanOffsetXDp.roundToInt()} dp", config.sideFanOffsetXDp, -16f..28f) {
                    onUpdate(config.copy(sideFanOffsetXDp = it))
                }
                StudioSlider("Fan / vent glow", "${(config.sideFanGlow * 100).roundToInt()}%", config.sideFanGlow, 0f..1f) {
                    onUpdate(config.copy(sideFanGlow = it))
                }
            }

            // Unlimited Side Hardware Modules (Fan Top + Vent Bottom + USB Hubs + OLED Meters + Audio Jacks!)
            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)))
            Text("Unlimited Side Modules (Add / Place Anywhere)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "Stack fans on top, cooling vents on bottom, USB glow hubs, OLED meters, toggle banks, or audio jacks anywhere!",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StudioSwitch("Enable custom side modules", "Shows all your custom fans, vents, hubs & meters", config.sideModulesEnabled) {
                onUpdate(config.copy(sideModulesEnabled = it))
            }
            if (config.sideModulesEnabled) {
                var selModIdx by remember { mutableStateOf(0) }
                val mods = config.sideModules
                val safeMod = selModIdx.coerceIn(0, (mods.size - 1).coerceAtLeast(0))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    mods.forEachIndexed { idx, _ ->
                        FilterChip(
                            selected = safeMod == idx,
                            onClick = { selModIdx = idx },
                            label = { Text("Mod ${idx + 1}", fontSize = 12.sp) }
                        )
                    }
                    OutlinedButton(onClick = {
                        val added = SideModuleItem(
                            id = "m_${System.currentTimeMillis() % 100000}",
                            style = "fan",
                            x = 0.045f, y = 0.55f, sizeDp = 28f,
                            color = config.sideFanColor, brightness = 1.05f, speed = 0.9f, glow = 0.78f
                        )
                        val next = mods + added
                        selModIdx = next.size - 1
                        onUpdate(config.copy(sideModules = next))
                    }) { Text("+ Add", fontSize = 12.sp) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        selModIdx = 0
                        onUpdate(config.copy(sideFanEnabled = false, sideModulesEnabled = true, sideModules = defaultSideModules()))
                    }) { Text("Fan Top + Vent Bottom", fontSize = 12.sp) }
                    if (mods.isNotEmpty()) {
                        OutlinedButton(onClick = {
                            val next = mods.toMutableList()
                            next.removeAt(safeMod)
                            selModIdx = (safeMod - 1).coerceAtLeast(0)
                            onUpdate(config.copy(sideModules = next))
                        }) { Text("Remove ${safeMod + 1}", fontSize = 12.sp) }
                    }
                }
                if (mods.isNotEmpty()) {
                    val activeMod = mods[safeMod]
                    fun updateMod(fn: (SideModuleItem) -> SideModuleItem) {
                        val next = mods.toMutableList()
                        next[safeMod] = fn(activeMod)
                        onUpdate(config.copy(sideModules = next))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioDeckOverlay.sideModuleOptions.forEach { (id, label) ->
                            FilterChip(
                                selected = activeMod.style == id,
                                onClick = { updateMod { it.copy(style = id) } },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }
                    StudioSlider("Position X", "${(activeMod.x * 100).roundToInt()}%", activeMod.x, 0.01f..0.99f) { v ->
                        updateMod { it.copy(x = v) }
                    }
                    StudioSlider("Position Y", "${(activeMod.y * 100).roundToInt()}%", activeMod.y, 0.06f..0.94f) { v ->
                        updateMod { it.copy(y = v) }
                    }
                    StudioSlider("Module size", "${activeMod.sizeDp.roundToInt()} dp", activeMod.sizeDp, 16f..56f) { v ->
                        updateMod { it.copy(sizeDp = v) }
                    }
                    if (activeMod.style == "fan" || activeMod.style == "dual_fan") {
                        StudioSlider("Spin speed", "${String.format("%.2f", activeMod.speed)}x", activeMod.speed, 0f..2.0f) { v ->
                            updateMod { it.copy(speed = v) }
                        }
                    }
                    StudioSlider("Brightness", "${(activeMod.brightness * 100).roundToInt()}%", activeMod.brightness, 0.3f..1.6f) { v ->
                        updateMod { it.copy(brightness = v) }
                    }
                    StudioSlider("Glow", "${(activeMod.glow * 100).roundToInt()}%", activeMod.glow, 0f..1f) { v ->
                        updateMod { it.copy(glow = v) }
                    }
                    ColorSwatchRow("Module color", activeMod.color) { c ->
                        updateMod { it.copy(color = c) }
                    }
                }
            }

            StudioSwitch(
                title = "Duplicate 'Y' on left split",
                subtitle = "Places a naturally sized Y right next to T (no squeezing)",
                checked = config.splitDuplicateY,
                onCheckedChange = { onUpdate(config.copy(splitDuplicateY = it)) }
            )
            Text("Number Row Layout in Split Mode", fontSize = 13.sp, fontWeight = FontWeight.Medium)
            val numRowModes = listOf(
                "separate_full" to "Separate Top Bar",
                "fixed_aligned" to "Fixed Unsplit",
                "split_halves" to "Split With Halves"
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                numRowModes.forEach { (id, label) ->
                    FilterChip(
                        selected = config.splitNumberRowMode == id,
                        onClick = { onUpdate(config.copy(splitNumberRowMode = id)) },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }
            if (config.splitNumberRowMode != "split_halves") {
                StudioSlider(
                    "Gap below number row",
                    "${config.numberRowBottomGapDp.roundToInt()} dp",
                    config.numberRowBottomGapDp,
                    0f..22f
                ) {
                    onUpdate(config.copy(numberRowBottomGapDp = it))
                }
            }
            StudioSwitch(
                title = "True Split Spacebar (Left + Right)",
                subtitle = "Puts ?123 , 😊 [Space] on Left half and [Space] . ✓ on Right half with a clean center gap",
                checked = config.splitBottomRow,
                onCheckedChange = { onUpdate(config.copy(splitBottomRow = it)) }
            )
            StudioSwitch(
                title = "Split Arrow Row with Halves",
                subtitle = "Splits ▲ ▼ onto Left block and ◀ ▶ onto Right block",
                checked = config.splitArrowRow,
                onCheckedChange = { onUpdate(config.copy(splitArrowRow = it)) }
            )
            StudioSlider(
                "Bottom row key spacing (😊 , Space . ✓)",
                "${config.bottomKeyGapDp.roundToInt()} dp",
                config.bottomKeyGapDp,
                0f..14f
            ) {
                onUpdate(config.copy(bottomKeyGapDp = it))
            }
            StudioSlider(
                "Comma (,) key width (bigger = fewer mis-taps!)",
                "${(config.commaWidthScale * 100).roundToInt()}%",
                config.commaWidthScale,
                0.65f..2.2f
            ) {
                onUpdate(config.copy(commaWidthScale = it))
            }
            StudioSlider(
                "Emoji key width",
                "${(config.emojiWidthScale * 100).roundToInt()}%",
                config.emojiWidthScale,
                0.55f..1.5f
            ) {
                onUpdate(config.copy(emojiWidthScale = it))
            }
            StudioSlider(
                "Extra gap between Comma & Emoji",
                "${config.commaEmojiExtraGapDp.roundToInt()} dp",
                config.commaEmojiExtraGapDp,
                0f..14f
            ) {
                onUpdate(config.copy(commaEmojiExtraGapDp = it))
            }
            StudioSlider(
                "All bottom functional key size",
                "${(config.bottomFunctionalWidthScale * 100).roundToInt()}%",
                config.bottomFunctionalWidthScale,
                0.65f..1.35f
            ) {
                onUpdate(config.copy(bottomFunctionalWidthScale = it))
            }
            if (config.splitShellEnabled) {
                val shellStyles = listOf(
                    "solid_matte" to "Solid Matte",
                    "brushed_metal" to "Brushed Metal",
                    "carbon_weave" to "Carbon Weave",
                    "cozy_wood" to "Cozy Wood",
                    "smoked_acrylic" to "Smoked Acrylic",
                    "obsidian_3d" to "Obsidian 3D",
                    "neon_rim" to "Neon Rim",
                    "photo_fill" to "Photo Fill",
                    "off" to "Off"
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    shellStyles.forEach { (id, label) ->
                        FilterChip(
                            selected = config.splitShellStyle == id,
                            onClick = { onUpdate(config.copy(splitShellStyle = id)) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
                StudioSlider("3D wall depth", "${config.splitShellDepthDp.roundToInt()} dp", config.splitShellDepthDp, 0f..12f) {
                    onUpdate(config.copy(splitShellDepthDp = it))
                }
                StudioSlider("Shell padding", "${config.splitShellPaddingDp.roundToInt()} dp", config.splitShellPaddingDp, 1f..12f) {
                    onUpdate(config.copy(splitShellPaddingDp = it))
                }
                StudioSlider("Corner rounding (5dp = sharp!)", "${config.splitShellCornerDp.roundToInt()} dp", config.splitShellCornerDp, 2f..16f) {
                    onUpdate(config.copy(splitShellCornerDp = it))
                }
                StudioSlider("Shell opacity", "${(config.splitShellOpacity * 100).roundToInt()}%", config.splitShellOpacity, 0.15f..1f) {
                    onUpdate(config.copy(splitShellOpacity = it))
                }
                StudioSlider("AMOLED underglow", "${(config.splitShellUnderglow * 100).roundToInt()}%", config.splitShellUnderglow, 0f..1f) {
                    onUpdate(config.copy(splitShellUnderglow = it))
                }
                StudioSlider("Glow spread", "${config.splitShellGlowSpreadDp.roundToInt()} dp", config.splitShellGlowSpreadDp, 4f..28f) {
                    onUpdate(config.copy(splitShellGlowSpreadDp = it))
                }
                StudioSlider("Rim thickness", "${(config.splitShellRimWidthDp * 10).roundToInt() / 10f} dp", config.splitShellRimWidthDp, 0.5f..3.5f) {
                    onUpdate(config.copy(splitShellRimWidthDp = it))
                }
                StudioSwitch(
                    title = "Custom solid deck color",
                    subtitle = "Give the solid 3D casing its own color (e.g. Deep Teal or Espresso) separate from the rim",
                    checked = config.splitShellUseBodyColor,
                    onCheckedChange = { onUpdate(config.copy(splitShellUseBodyColor = it)) }
                )
                if (config.splitShellUseBodyColor) {
                    ColorSwatchRow(
                        title = "Block body color",
                        selectedColor = config.splitShellBodyColor,
                        onPick = { onUpdate(config.copy(splitShellBodyColor = it)) }
                    )
                }
                StudioSwitch(
                    title = "Subtle under-key RGB glow",
                    subtitle = "Soft glowing light bleeding between keycaps inside the stepped blocks",
                    checked = config.splitShellRgbKeys,
                    onCheckedChange = { onUpdate(config.copy(splitShellRgbKeys = it)) }
                )
                StudioSwitch(
                    title = "Same rim color on both halves",
                    subtitle = "Turn off to give Left and Right halves different rim colors",
                    checked = config.splitShellSyncColors,
                    onCheckedChange = { onUpdate(config.copy(splitShellSyncColors = it)) }
                )
                ColorSwatchRow(
                    title = if (config.splitShellSyncColors) "Shell & underglow color" else "Left half color",
                    selectedColor = config.splitShellLeftColor,
                    onPick = { onUpdate(config.copy(splitShellLeftColor = it)) }
                )
                if (!config.splitShellSyncColors) {
                    ColorSwatchRow(
                        title = "Right half color",
                        selectedColor = config.splitShellRightColor,
                        onPick = { onUpdate(config.copy(splitShellRightColor = it)) }
                    )
                }
                StudioSwitch("Metallic corner hex screws", "Tiny glowing rivets inside the outer shell corners", config.splitShellShowScrews) {
                    onUpdate(config.copy(splitShellShowScrews = it))
                }
                StudioSwitch("Glow pulse when typing", "Boosts the tapped half's underglow softly on each tap", config.splitShellTapPulse) {
                    onUpdate(config.copy(splitShellTapPulse = it))
                }
                StudioSwitch("Wrap number row in shells", "Extends the left/right 3D blocks up around 1-0", config.splitShellIncludeNumbers) {
                    onUpdate(config.copy(splitShellIncludeNumbers = it))
                }
                StudioSwitch("Wrap unsplit bottom row in shells", "When spacebar is unsplit, extends 3D blocks onto it (split bottom rows always wrap cleanly!)", config.splitShellIncludeBottom) {
                    onUpdate(config.copy(splitShellIncludeBottom = it))
                }
                StudioSwitch("Split spacebar center seam", "Adds a subtle crisp seam down the center of the spacebar", config.splitSpacebarSeam) {
                    onUpdate(config.copy(splitSpacebarSeam = it))
                }
            }
        }
    }

    // --- 2. Cosmetic 3D Bridge Cable + Custom Photo Mask ---
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("3D Bridge Cable (links both splits!)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "Pure cosmetic custom-keyboard cable connecting both halves — even supports masking any custom photo right inside the cable shape!",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StudioSwitch("Show bridge cable", "Links the left and right sculpted shells across the gap", config.bridgeCableEnabled) {
                onUpdate(config.copy(bridgeCableEnabled = it))
            }
            if (config.bridgeCableEnabled) {
                val cableStyles = listOf(
                    "coiled_aviator" to "Coiled Aviator",
                    "braided_dual" to "Braided Dual",
                    "trrs_armored" to "Armored TRRS",
                    "fiber_optic" to "Fiber Optic",
                    "ribbon_ide" to "Retro IDE Ribbon",
                    "usb_c_braid" to "USB-C Braided",
                    "twin_copper" to "Twin Copper",
                    "helical_dna" to "Helical DNA",
                    "chain_links" to "Drag Chain",
                    "plasma_conduit" to "Plasma Conduit",
                    "zip_tied_loom" to "Zip-Tied Loom",
                    "bungee_loop" to "Bungee Loop",
                    "top_arc" to "Top Arc",
                    "s_curve" to "S-Curve",
                    "neon_tube" to "LED Neon Tube",
                    "spacebar_bridge" to "Spacebar Bridge",
                    "cyber_ribbon" to "Cyber Ribbon",
                    "none" to "Off"
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    cableStyles.forEach { (id, label) ->
                        FilterChip(
                            selected = config.bridgeCableStyle == id,
                            onClick = { onUpdate(config.copy(bridgeCableStyle = id)) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
                Text("Draw Layer", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = config.bridgeCableLayer == "front",
                        onClick = { onUpdate(config.copy(bridgeCableLayer = "front")) },
                        label = { Text("Over Keys & Gap", fontSize = 12.sp) }
                    )
                    FilterChip(
                        selected = config.bridgeCableLayer == "behind_keys",
                        onClick = { onUpdate(config.copy(bridgeCableLayer = "behind_keys")) },
                        label = { Text("Tucked Behind Keys", fontSize = 12.sp) }
                    )
                }
                StudioSwitch(
                    "Free 2D X/Y plug anchors (anywhere!)",
                    "Unlock complete freedom to drag left & right cable ends to any coordinates on the keyboard",
                    config.bridgeCableCustomAnchors
                ) {
                    onUpdate(config.copy(bridgeCableCustomAnchors = it))
                }
                if (config.bridgeCableCustomAnchors) {
                    StudioSlider("Left Plug X", "${(config.bridgeCableStartX * 100).roundToInt()}%", config.bridgeCableStartX, -0.02f..1.02f) {
                        onUpdate(config.copy(bridgeCableStartX = it))
                    }
                    StudioSlider("Left Plug Y", "${(config.bridgeCableStartY * 100).roundToInt()}%", config.bridgeCableStartY, -0.02f..1.02f) {
                        onUpdate(config.copy(bridgeCableStartY = it))
                    }
                    StudioSlider("Right Plug X", "${(config.bridgeCableEndX * 100).roundToInt()}%", config.bridgeCableEndX, -0.02f..1.02f) {
                        onUpdate(config.copy(bridgeCableEndX = it))
                    }
                    StudioSlider("Right Plug Y", "${(config.bridgeCableEndY * 100).roundToInt()}%", config.bridgeCableEndY, -0.02f..1.02f) {
                        onUpdate(config.copy(bridgeCableEndY = it))
                    }
                    OutlinedButton(
                        onClick = {
                            onUpdate(config.copy(
                                bridgeCableStartX = 0.42f,
                                bridgeCableStartY = 0.25f,
                                bridgeCableEndX = 0.58f,
                                bridgeCableEndY = 0.25f,
                                bridgeCableCurveX = 0f,
                                bridgeCableCurveY = -22f,
                                bridgeCableSag = 0f
                            ))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Reset Cable Anchors & Curve", fontSize = 12.sp)
                    }
                } else {
                    StudioSlider("Vertical position", "${(config.bridgeCablePosition * 100).roundToInt()}%", config.bridgeCablePosition, -0.15f..1.15f) {
                        onUpdate(config.copy(bridgeCablePosition = it))
                    }
                }
                StudioSlider("Horizontal curve X", "${config.bridgeCableCurveX.roundToInt()} dp", config.bridgeCableCurveX, -180f..180f) {
                    onUpdate(config.copy(bridgeCableCurveX = it))
                }
                StudioSlider("Vertical arc / sag Y", "${config.bridgeCableCurveY.roundToInt()} dp", config.bridgeCableCurveY, -180f..180f) {
                    onUpdate(config.copy(bridgeCableCurveY = it))
                }
                StudioSlider("Fine length / slack bend", "${(config.bridgeCableSag * 100).roundToInt()}%", config.bridgeCableSag, -2.5f..2.5f) {
                    onUpdate(config.copy(bridgeCableSag = it))
                }
                StudioSlider("Coil / loop count", "${config.bridgeCableCoilCount.roundToInt()}", config.bridgeCableCoilCount, 2f..32f) {
                    onUpdate(config.copy(bridgeCableCoilCount = it))
                }
                StudioSlider("Coil loop width", "${config.bridgeCableCoilWidthDp.roundToInt()} dp", config.bridgeCableCoilWidthDp, 2f..30f) {
                    onUpdate(config.copy(bridgeCableCoilWidthDp = it))
                }
                StudioSlider("Cable thickness", "${config.bridgeCableThicknessDp.roundToInt()} dp", config.bridgeCableThicknessDp, 1.5f..22f) {
                    onUpdate(config.copy(bridgeCableThicknessDp = it))
                }
                StudioSlider("Cable glow", "${(config.bridgeCableGlow * 100).roundToInt()}%", config.bridgeCableGlow, 0f..1.4f) {
                    onUpdate(config.copy(bridgeCableGlow = it))
                }
                StudioSwitch("Match shell glow color", "Turn off to give the cable its own color (e.g. purple coil!)", config.bridgeCableUseAccent) {
                    onUpdate(config.copy(bridgeCableUseAccent = it))
                }
                if (!config.bridgeCableUseAccent) {
                    ColorSwatchRow("Cable color", config.bridgeCableColor) {
                        onUpdate(config.copy(bridgeCableColor = it))
                    }
                }
                StudioSwitch("Metal plug connectors", "Draws machined jack plugs gripping both ends", config.bridgeCableShowPlugs) {
                    onUpdate(config.copy(bridgeCableShowPlugs = it))
                }
                if (config.bridgeCableShowPlugs) {
                    StudioSlider("Plug connector size", "${(config.bridgeCablePlugScale * 100).roundToInt()}%", config.bridgeCablePlugScale, 0f..2.5f) {
                        onUpdate(config.copy(bridgeCablePlugScale = it))
                    }
                }
                Text("Middle cable glow / signal style", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "comet_orb" to "Comet Tail",
                        "plasma_bolt" to "Lightning Bolt",
                        "data_packets" to "Data Packets",
                        "dual_collision" to "Dual Collision",
                        "fiber_core" to "Fiber Optic Core",
                        "heartbeat_wave" to "Heartbeat Wave",
                        "neon_halo" to "Neon Halo",
                        "spark_dot" to "Spark Dot",
                        "off" to "Off"
                    ).forEach { (id, label) ->
                        FilterChip(
                            selected = config.bridgeCableGlowStyle == id,
                            onClick = { onUpdate(config.copy(bridgeCableGlowStyle = id)) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
                if (config.bridgeCableGlowStyle != "off") {
                    StudioSwitch("Custom signal glow color", "Pick a separate glow color from the cable itself", config.bridgeCableGlowUseCustomColor) {
                        onUpdate(config.copy(bridgeCableGlowUseCustomColor = it))
                    }
                    if (config.bridgeCableGlowUseCustomColor) {
                        ColorSwatchRow("Signal glow color", config.bridgeCableGlowColor) {
                            onUpdate(config.copy(bridgeCableGlowColor = it))
                        }
                    }
                    StudioSwitch("Pulse signal on keypress", "Fires the selected glow animation across the bridge cable when you tap", config.bridgeCableTapPulse) {
                        onUpdate(config.copy(bridgeCableTapPulse = it))
                    }
                    if (config.bridgeCableTapPulse) {
                        StudioSlider("Signal travel speed", "${config.bridgeCableTapSpeedMs.roundToInt()} ms", config.bridgeCableTapSpeedMs, 100f..950f) {
                            onUpdate(config.copy(bridgeCableTapSpeedMs = it))
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onPickCablePhoto, modifier = Modifier.weight(1f)) {
                        Text(if (hasCablePhoto) "Change Cable Graphic" else "Add Custom Cable Photo", fontSize = 12.sp, maxLines = 1)
                    }
                    if (hasCablePhoto) {
                        OutlinedButton(onClick = onRemoveCablePhoto) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove cable photo", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                if (hasCablePhoto) {
                    StudioSwitch("Use custom photo on cable", "Cuts your graphic right inside the coil or tube shape", config.bridgeCableUsePhoto) {
                        onUpdate(config.copy(bridgeCableUsePhoto = it))
                    }
                }
            }
        }
    }

    // --- 3. Interactive Center Trackpad Divider ---
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Center Trackpad Divider (drag to move cursor!)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "Hold and slide your thumb in the middle split gap to glide the cursor left/right (and up/down) — lights up live right under your finger.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StudioSwitch("Enable center cursor trackpad", "Works smoothly with any divider visual style", config.trackpadEnabled) {
                onUpdate(config.copy(trackpadEnabled = it))
            }
            if (config.trackpadEnabled) {
                val padStyles = listOf(
                    "trackpad_strip" to "Glass Strip Pad",
                    "trackpad_orb" to "Round Orb Pad"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    padStyles.forEach { (id, label) ->
                        FilterChip(
                            selected = config.splitDividerStyle == id,
                            onClick = { onUpdate(config.copy(trackpadStyle = id, splitDividerStyle = id)) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
                StudioSlider("Trackpad horizontal position (X)", "${config.trackpadOffsetXDp.roundToInt()} dp", config.trackpadOffsetXDp, -90f..90f) {
                    onUpdate(config.copy(trackpadOffsetXDp = it))
                }
                StudioSlider("Trackpad vertical position (Y)", "${config.trackpadOffsetYDp.roundToInt()} dp", config.trackpadOffsetYDp, -90f..90f) {
                    onUpdate(config.copy(trackpadOffsetYDp = it))
                }
                StudioSlider("Trackpad touch width", "${config.trackpadWidthDp.roundToInt()} dp", config.trackpadWidthDp, 12f..52f) {
                    onUpdate(config.copy(trackpadWidthDp = it))
                }
                StudioSlider("Cursor speed", "${(config.trackpadSensitivity * 100).roundToInt()}%", config.trackpadSensitivity, 0.4f..2.5f) {
                    onUpdate(config.copy(trackpadSensitivity = it))
                }
                StudioSlider("Touch glow brightness", "${(config.trackpadGlow * 100).roundToInt()}%", config.trackpadGlow, 0f..1f) {
                    onUpdate(config.copy(trackpadGlow = it))
                }
                StudioSwitch("Up / down cursor drag", "Slide vertically in the gap to move across lines too", config.trackpadVertical) {
                    onUpdate(config.copy(trackpadVertical = it))
                }
                StudioSwitch("Subtle haptic ticks", "Gentle tick feel for each cursor step", config.trackpadHaptics) {
                    onUpdate(config.copy(trackpadHaptics = it))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onPickTrackpadPhoto, modifier = Modifier.weight(1f)) {
                        Text(if (hasTrackpadPhoto) "Change Pad Graphic" else "Add Trackpad Photo", fontSize = 12.sp, maxLines = 1)
                    }
                    if (hasTrackpadPhoto) {
                        OutlinedButton(onClick = onRemoveTrackpadPhoto) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove pad photo", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                if (hasTrackpadPhoto) {
                    StudioSwitch("Use custom photo inside pad/orb", "Masks your artwork cleanly inside the strip or round puck", config.trackpadUsePhoto) {
                        onUpdate(config.copy(trackpadUsePhoto = it))
                    }
                }
            }
        }
    }

}

@Composable
private fun PresetsTab(
    current: StudioDesignConfig,
    customPresets: List<CustomStudioPreset>,
    onToggleKeepSpacing: (Boolean) -> Unit,
    onRequestApplyBuiltIn: (StudioPreset) -> Unit,
    onRequestApplyCustom: (CustomStudioPreset) -> Unit,
    onDeleteCustom: (CustomStudioPreset) -> Unit,
    onOpenSaveDialog: () -> Unit,
    onCopySetupJson: () -> Unit,
    onExportLiveBg: () -> Unit,
    hasLiveBg: Boolean
) {
    val cloudCtx = LocalContext.current
    val cloudScope = rememberCoroutineScope()
    val installedVer = remember { StudioAppUpdater.getInstalledVersionName(cloudCtx) }
    val installedCode = remember { StudioAppUpdater.getInstalledVersionCode(cloudCtx) }
    var latestRel by remember { mutableStateOf<StudioReleaseInfo?>(null) }
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var updateBusy by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf<Float?>(null) }
    var downloadedApk by remember { mutableStateOf<java.io.File?>(null) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.36f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("In-App App Updater (No Browser!)", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(
                "Installed: $installedVer (build #$installedCode). Pulls new Studio Keys APKs straight from your GitHub Releases.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (!updateBusy) {
                            updateBusy = true
                            downloadProgress = null
                            updateStatus = "Checking GitHub Releases..."
                            cloudScope.launch {
                                val res = StudioAppUpdater.checkLatestRelease()
                                updateBusy = false
                                res.onSuccess { rel ->
                                    latestRel = rel
                                    updateStatus = if (rel.remoteBuildNumber > installedCode) {
                                        "Update ready: ${rel.title}!"
                                    } else {
                                        "You're up to date (${rel.title})!"
                                    }
                                }.onFailure { e ->
                                    updateStatus = e.message ?: "Update check failed"
                                }
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (updateBusy && downloadProgress == null) "Checking..." else "Check Update", fontSize = 12.sp)
                }
                val rel = latestRel
                if (rel != null) {
                    Button(
                        onClick = {
                            if (!updateBusy) {
                                val ready = downloadedApk
                                if (ready != null && ready.exists()) {
                                    StudioAppUpdater.installApk(cloudCtx, ready).onFailure { e ->
                                        updateStatus = e.message
                                    }
                                } else {
                                    updateBusy = true
                                    downloadProgress = 0f
                                    updateStatus = "Downloading ${rel.apkName}..."
                                    cloudScope.launch {
                                        val dl = StudioAppUpdater.downloadApk(cloudCtx, rel) { prog ->
                                            downloadProgress = prog
                                        }
                                        updateBusy = false
                                        dl.onSuccess { file ->
                                            downloadedApk = file
                                            downloadProgress = 1f
                                            updateStatus = "Downloaded! Opening installer..."
                                            StudioAppUpdater.installApk(cloudCtx, file).onFailure { e ->
                                                updateStatus = e.message
                                            }
                                        }.onFailure { e ->
                                            downloadProgress = null
                                            updateStatus = "Download failed: ${e.message}"
                                        }
                                    }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (downloadedApk != null) "Install Now" else "Download & Install", fontSize = 12.sp)
                    }
                }
            }
            val prog = downloadProgress
            if (prog != null) {
                LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth())
            }
            if (updateStatus != null) {
                Text(updateStatus!!, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
            }
        }
    }

    var cloudPresets by remember { mutableStateOf(StudioCloudPresets.getCached(cloudCtx)) }
    var cloudStatus by remember { mutableStateOf<String?>(null) }
    var cloudBusy by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Downloadable Cloud Themes (No Rebuild!)", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(
                "Tap Sync to grab new presets, cable rigs, fan setups & colors straight from your repo — no APK rebuild needed!",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = {
                    if (!cloudBusy) {
                        cloudBusy = true
                        cloudStatus = "Checking for new themes..."
                        cloudScope.launch {
                            val res = StudioCloudPresets.syncFromUrl(cloudCtx)
                            cloudBusy = false
                            res.onSuccess { list ->
                                cloudPresets = list
                                cloudStatus = "Downloaded ${list.size} theme(s)!"
                            }.onFailure { e ->
                                cloudStatus = "Sync failed: ${e.message ?: "check internet"}"
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (cloudBusy) "Syncing..." else "Sync Themes from GitHub")
            }
            if (cloudStatus != null) {
                Text(cloudStatus!!, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
            }
            cloudPresets.forEach { cp ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onRequestApplyBuiltIn(cp) },
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(cp.accentHex))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cp.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(cp.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("Apply", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }

    StudioSwitch(
        title = "Keep my spacing & key sizes",
        subtitle = "When ON, tapping a built-in preset only changes colors, glass, divider & top bar — your layout stays untouched.",
        checked = current.keepSpacingOnPreset,
        onCheckedChange = onToggleKeepSpacing
    )

    Button(
        onClick = onOpenSaveDialog,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Save Current Setup as Preset")
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Share Exact Setup (Settings Only)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(
                "Load your setup first (e.g. Setup #5), then tap Copy Setup JSON (includes GIF crop/zoom, zero typing or word data). Use Save BG GIF to grab the exact animated file too.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onCopySetupJson, modifier = Modifier.weight(1f)) {
                    Text("Copy Setup JSON", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (hasLiveBg) {
                    OutlinedButton(onClick = onExportLiveBg, modifier = Modifier.weight(1f)) {
                        Text("Save BG GIF", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    if (customPresets.isNotEmpty()) {
        Text(
            "My Saved Presets",
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.primary
        )
        customPresets.forEach { saved ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onRequestApplyCustom(saved) },
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color(saved.config.splitDividerColor),
                                        Color(saved.config.splitDividerSecondaryColor)
                                    )
                                )
                            )
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(saved.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "Full snapshot • Tap to restore (asks first)",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { onDeleteCustom(saved) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete preset")
                    }
                }
            }
        }
    }

    Text(
        "Built-in Themes (asks before applying)",
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp
    )

    StudioPresets.all.forEach { preset ->
        val isMatch = current.splitDividerStyle == preset.config.splitDividerStyle &&
                current.glassTintColor == preset.config.glassTintColor &&
                current.glassAllLetters == preset.config.glassAllLetters
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { onRequestApplyBuiltIn(preset) },
            color = if (isMatch) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(preset.accentHex), Color(preset.secondaryHex))))
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(preset.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(preset.description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (isMatch) {
                    Icon(Icons.Default.Check, contentDescription = "Active", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun SpacingTab(
    config: StudioDesignConfig,
    hasSavedSizing: Boolean,
    onUpdate: (StudioDesignConfig) -> Unit,
    onSaveCurrentSize: () -> Unit,
    onRestoreSavedSize: () -> Unit
) {
    StudioSwitch(
        title = "Never squish letters for Delete",
        subtitle = "Keeps every letter key full width (v, b, n, m) and pushes only Delete rightward into outer screen margin.",
        checked = config.neverSquishLettersForDelete,
        onCheckedChange = { onUpdate(config.copy(neverSquishLettersForDelete = it)) }
    )
    StudioSlider("Gap left of Delete key", "${config.deleteLeftGapDp.roundToInt()} dp", config.deleteLeftGapDp, 0f..28f) {
        onUpdate(config.copy(deleteLeftGapDp = it))
    }
    StudioSlider("Space above Spacebar", "${config.spacebarTopGapDp.roundToInt()} dp", config.spacebarTopGapDp, 0f..32f) {
        onUpdate(config.copy(spacebarTopGapDp = it))
    }
    StudioSlider("Letter row height", "${(config.rowHeightScale * 100).roundToInt()}%", config.rowHeightScale, 0.85f..1.40f) {
        onUpdate(config.copy(rowHeightScale = it))
    }
    StudioSlider("Arrow row height", "${(config.arrowRowHeightScale * 100).roundToInt()}%", config.arrowRowHeightScale, 0.35f..1.6f) {
        onUpdate(config.copy(arrowRowHeightScale = it))
    }
    StudioSlider("Gap above Arrow row", "${config.arrowRowTopGapDp.roundToInt()} dp", config.arrowRowTopGapDp, 0f..28f) {
        onUpdate(config.copy(arrowRowTopGapDp = it))
    }
    StudioSlider("Side gap between keys", "${(config.horizontalGapScale * 100).roundToInt()}%", config.horizontalGapScale, 0.5f..2.2f) {
        onUpdate(config.copy(horizontalGapScale = it))
    }
    StudioSlider("Vertical gap between rows", "${(config.verticalGapScale * 100).roundToInt()}%", config.verticalGapScale, 0.5f..2.2f) {
        onUpdate(config.copy(verticalGapScale = it))
    }

    Spacer(Modifier.height(4.dp))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Muscle-Memory Size Lock", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            StudioSwitch(
                title = "Lock keyboard size & position",
                subtitle = "Blocks accidental drag/resizing in the resize menu until you unlock it.",
                checked = config.sizeLocked,
                onCheckedChange = { onUpdate(config.copy(sizeLocked = it)) }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onSaveCurrentSize,
                    modifier = Modifier.weight(1f),
                    contentPadding = ButtonDefaults.TextButtonContentPadding
                ) {
                    Text("Save Current Size", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onRestoreSavedSize,
                    enabled = hasSavedSizing,
                    modifier = Modifier.weight(1f),
                    contentPadding = ButtonDefaults.TextButtonContentPadding
                ) {
                    Text("Restore Size", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (hasSavedSizing) {
                Text(
                    "Saved portrait size snapshot is stored safely on your device.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun TopBarTab(config: StudioDesignConfig, onUpdate: (StudioDesignConfig) -> Unit) {
    // --- 1. Live Stacked Preview (Top Action Bar + Monitor Displays + Cables) ---
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0xFF0A0D12),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StudioTopBarConsole.PreviewBar(
                cfg = config,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
            )
            StudioSuggestionBar.PreviewBar(
                cfg = config,
                modifier = Modifier.fillMaxWidth()
            )
            if (config.suggestionBarBottomGapDp > 0.5f) {
                Spacer(Modifier.height(config.suggestionBarBottomGapDp.coerceIn(0f, 16f).dp))
            }
        }
    }

    // --- 2. Cyberdeck Monitor Displays & Attachable Cables (Suggestion Words!) ---
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Monitor Displays — 10 Cyberdeck Rigs", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(
                "Modeled after real cyberdeck builds: orange quad rig with overhead wires, CRT with top knobs, ultrawide wedge, Pi exposed-port wing, sticker deck, acrylic + top plugs, hex truss handle case, wood dual deck & handheld harness!",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StudioSuggestionBar.styles.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { (id, label) ->
                            val isSelected = config.suggestionBarStyle == id ||
                                (id == "crt_top_knobs" && config.suggestionBarStyle == "crt_amber")
                            FilterChip(
                                selected = isSelected,
                                onClick = { onUpdate(config.copy(suggestionBarStyle = id)) },
                                label = { Text(label, fontSize = 12.sp, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            // Vertical position quick presets (attach flush to number row OR lift away!)
            Text("Vertical position vs Number Row", fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "Flush (0dp)" to 0f,
                    "Tight (2dp)" to 2f,
                    "Lifted (8dp)" to 8f,
                    "Float (16dp)" to 16f
                ).forEach { (label, gapVal) ->
                    FilterChip(
                        selected = kotlin.math.abs(config.suggestionBarBottomGapDp - gapVal) < 0.6f,
                        onClick = { onUpdate(config.copy(suggestionBarBottomGapDp = gapVal)) },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }
            StudioSlider("Space above Number Row", "${config.suggestionBarBottomGapDp.roundToInt()} dp", config.suggestionBarBottomGapDp, 0f..24f) {
                onUpdate(config.copy(suggestionBarBottomGapDp = it))
            }

            StudioSwitch(
                "Hide left ^ arrow (keep top row always on)",
                "Removes the left expand arrow so the monitors and words get extra width!",
                config.suggestionBarHideExpandButton
            ) { onUpdate(config.copy(suggestionBarHideExpandButton = it)) }

            StudioSwitch(
                "Push side icons to screen edges",
                "Gives the 3D monitors the full width of your phone screen!",
                config.suggestionBarFullWidth
            ) { onUpdate(config.copy(suggestionBarFullWidth = it)) }

            if (config.suggestionBarStyle != "classic") {
                Text("Top hardware sticking out", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioSuggestionBar.topAddons.forEach { (id, label) ->
                        FilterChip(
                            selected = config.suggestionBarTopAddon == id,
                            onClick = { onUpdate(config.copy(suggestionBarTopAddon = id)) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
                StudioSwitch(
                    "Built-in monitor rig wires",
                    "Shows overhead jumper wires, side port pigtails, and hanging monitor harnesses",
                    config.suggestionBarRigWires
                ) { onUpdate(config.copy(suggestionBarRigWires = it)) }
                StudioSlider("Top headroom (room for knobs/wires)", "${config.suggestionBarHeadroomDp.roundToInt()} dp", config.suggestionBarHeadroomDp, 0f..18f) {
                    onUpdate(config.copy(suggestionBarHeadroomDp = it))
                }
                StudioSlider(
                    "3D Tilt Angle (− toward you / + back)",
                    "${config.suggestionBarTiltDeg.roundToInt()}°",
                    config.suggestionBarTiltDeg,
                    -38f..38f
                ) {
                    onUpdate(config.copy(suggestionBarTiltDeg = it))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(-22f to "Toward Me", 0f to "Flat", 22f to "Lean Back").forEach { (deg, lbl) ->
                        FilterChip(
                            selected = kotlin.math.abs(config.suggestionBarTiltDeg - deg) < 2f,
                            onClick = { onUpdate(config.copy(suggestionBarTiltDeg = deg)) },
                            label = { Text(lbl, fontSize = 11.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                StudioSlider("3D Cockpit Curve (angles outer pods)", "${config.suggestionBarCurveDeg.roundToInt()}°", config.suggestionBarCurveDeg, 0f..24f) {
                    onUpdate(config.copy(suggestionBarCurveDeg = it))
                }
                StudioSlider("Display height", "${config.suggestionBarHeightDp.roundToInt()} dp", config.suggestionBarHeightDp, 34f..68f) {
                    onUpdate(config.copy(suggestionBarHeightDp = it))
                }
                StudioSlider("Gap between monitor pods", "${String.format("%.1f", config.suggestionBarGapDp)} dp", config.suggestionBarGapDp, 0f..10f) {
                    onUpdate(config.copy(suggestionBarGapDp = it))
                }
                StudioSlider("Chassis opacity", "${(config.suggestionBarOpacity * 100).roundToInt()}%", config.suggestionBarOpacity, 0.25f..1f) {
                    onUpdate(config.copy(suggestionBarOpacity = it))
                }

                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)))
                Text("Screen Physics (inside each display)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("Screen phosphor tint", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioSuggestionBar.screenTints.forEach { (id, label) ->
                        FilterChip(
                            selected = config.suggestionBarScreenTint == id,
                            onClick = { onUpdate(config.copy(suggestionBarScreenTint = id)) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
                StudioSlider("Screen brightness (LCD backlight)", "${(config.suggestionBarScreenBrightness * 100).roundToInt()}%", config.suggestionBarScreenBrightness, 0.25f..1.4f) {
                    onUpdate(config.copy(suggestionBarScreenBrightness = it))
                }
                StudioSlider("Inner backlight bloom / glow", "${(config.suggestionBarScreenGlow * 100).roundToInt()}%", config.suggestionBarScreenGlow, 0f..1f) {
                    onUpdate(config.copy(suggestionBarScreenGlow = it))
                }
                StudioSwitch("CRT scanlines", "Fine dark horizontal lines inside the glass screen", config.suggestionBarScreenScanlines) {
                    onUpdate(config.copy(suggestionBarScreenScanlines = it))
                }
                StudioSwitch("Glass glare reflection", "Diagonal specular shine across the monitor glass", config.suggestionBarScreenGlare) {
                    onUpdate(config.copy(suggestionBarScreenGlare = it))
                }
                StudioSwitch("Corner bolts & status LEDs", "Hardware screws + live green/tint power LED dots", config.suggestionBarBoltsEnabled) {
                    onUpdate(config.copy(suggestionBarBoltsEnabled = it))
                }
                ColorSwatchRow("Monitor chassis / bezel color", config.suggestionBarChassisColor) {
                    onUpdate(config.copy(suggestionBarChassisColor = it))
                }
                StudioSwitch("Highlight best word", "Lights up the main monitor's rim and LED dot", config.suggestionBarHighlightPrimary) {
                    onUpdate(config.copy(suggestionBarHighlightPrimary = it))
                }
            }
        }
    }

    // --- 2b. Multi-Cable Braided Coil Studio (Add / Remove / Position ANY cable anywhere!) ---
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.26f),
        shape = RoundedCornerShape(14.dp)
    ) {
        var selectedIdx by remember { mutableStateOf(0) }
        val cables = config.customCables
        val safeIdx = selectedIdx.coerceIn(0, (cables.size - 1).coerceAtLeast(0))

        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Custom Keyboard Cables (Add / Move / Remove)", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(
                "Add twisty braided coils anywhere across the keyboard — from monitors down into keys, center split gap, or along outer edges!",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StudioSwitch("Enable custom cables", "Shows all your custom braided coils across the keyboard", config.customCablesEnabled) {
                onUpdate(config.copy(customCablesEnabled = it))
            }
            if (config.customCablesEnabled) {
                StudioSwitch(
                    "Connect across monitor seam (full-width layer)",
                    "Lets cables plug straight into the top monitors AND reach outer phone edges with zero invisible cutoff!",
                    config.customCablesOverlayMode
                ) { onUpdate(config.copy(customCablesOverlayMode = it)) }
            }

            if (config.customCablesEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    cables.forEachIndexed { idx, _ ->
                        FilterChip(
                            selected = safeIdx == idx,
                            onClick = { selectedIdx = idx },
                            label = { Text("Cable ${idx + 1}", fontSize = 12.sp) }
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val newItem = CustomCableItem(
                                id = "c_${System.currentTimeMillis() % 100000}",
                                style = "tight_coil",
                                startX = 0.25f, startY = 0.25f,
                                endX = 0.22f, endY = 0.54f,
                                curveX = -14f, curveY = 8f,
                                coilCount = 9, coilWidthDp = 6f,
                                thicknessDp = 3.0f, plugStyle = "aviator_gx16",
                                color = 0xFF22D3EE.toInt(), glow = 0.38f
                            )
                            val updated = cables + newItem
                            selectedIdx = updated.size - 1
                            onUpdate(config.copy(customCables = updated))
                        }
                    ) { Text("+ Add Cable", fontSize = 12.sp) }
                }

                if (cables.isNotEmpty()) {
                    val active = cables[safeIdx]
                    fun updateCable(mod: (CustomCableItem) -> CustomCableItem) {
                        val next = cables.toMutableList()
                        next[safeIdx] = mod(active)
                        onUpdate(config.copy(customCables = next))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val next = cables.toMutableList()
                                next.removeAt(safeIdx)
                                selectedIdx = (safeIdx - 1).coerceAtLeast(0)
                                onUpdate(config.copy(customCables = next))
                            }
                        ) { Text("Remove Cable ${safeIdx + 1}", fontSize = 12.sp) }
                        OutlinedButton(
                            onClick = {
                                selectedIdx = 0
                                onUpdate(config.copy(customCables = defaultCustomCables()))
                            }
                        ) { Text("Reset Defaults", fontSize = 12.sp) }
                    }

                    Text("Cable style", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioDeckOverlay.cableStyleOptions.forEach { (id, label) ->
                            FilterChip(
                                selected = active.style == id,
                                onClick = { updateCable { it.copy(style = id) } },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }

                    StudioSlider("Start X", "${(active.startX * 100).roundToInt()}%", active.startX, -0.04f..1.04f) { v ->
                        updateCable { it.copy(startX = v) }
                    }
                    StudioSlider("Start Y", "${(active.startY * 100).roundToInt()}%", active.startY, -0.04f..1.04f) { v ->
                        updateCable { it.copy(startY = v) }
                    }
                    StudioSlider("End X", "${(active.endX * 100).roundToInt()}%", active.endX, -0.04f..1.04f) { v ->
                        updateCable { it.copy(endX = v) }
                    }
                    StudioSlider("End Y", "${(active.endY * 100).roundToInt()}%", active.endY, -0.04f..1.04f) { v ->
                        updateCable { it.copy(endY = v) }
                    }
                    StudioSlider("Curve X (side bend)", "${active.curveX.roundToInt()} dp", active.curveX, -90f..90f) { v ->
                        updateCable { it.copy(curveX = v) }
                    }
                    StudioSlider("Curve Y (sag / arch)", "${active.curveY.roundToInt()} dp", active.curveY, -90f..90f) { v ->
                        updateCable { it.copy(curveY = v) }
                    }
                    if (active.style == "tight_coil" || active.style == "dual_coil" || active.style == "braided_coil" || active.style == "coiled") {
                        StudioSlider("Coil count", "${active.coilCount}", active.coilCount.toFloat(), 3f..20f) { v ->
                            updateCable { it.copy(coilCount = v.roundToInt()) }
                        }
                        StudioSlider("Coil loop width", "${active.coilWidthDp.roundToInt()} dp", active.coilWidthDp, 3f..22f) { v ->
                            updateCable { it.copy(coilWidthDp = v) }
                        }
                    }
                    StudioSlider("Thickness", "${String.format("%.1f", active.thicknessDp)} dp", active.thicknessDp, 1.5f..10f) { v ->
                        updateCable { it.copy(thicknessDp = v) }
                    }
                    val curStartPlug = active.startPlugStyle.ifBlank { active.plugStyle }
                    val curEndPlug = active.endPlugStyle.ifBlank { active.plugStyle }
                    val curStartDir = active.startPlugAngle.ifBlank { active.plugAngle }
                    val curEndDir = active.endPlugAngle.ifBlank { active.plugAngle }
                    val plugDirChoices = listOf(
                        "auto" to "Auto",
                        "down" to "Down ↓",
                        "up" to "Up ↑",
                        "right" to "Right →",
                        "left" to "Left ←",
                        "follow" to "Follow"
                    )
                    Text("Start connector (plugs in flush, pins hidden)", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioDeckOverlay.plugStyleOptions.forEach { (id, label) ->
                            FilterChip(
                                selected = curStartPlug == id,
                                onClick = { updateCable { it.copy(startPlugStyle = id) } },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }
                    Text("Start plug direction (independent!)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        plugDirChoices.forEach { (id, label) ->
                            FilterChip(
                                selected = curStartDir == id,
                                onClick = { updateCable { it.copy(startPlugAngle = id) } },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }
                    Text("End connector (can be different from Start!)", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioDeckOverlay.plugStyleOptions.forEach { (id, label) ->
                            FilterChip(
                                selected = curEndPlug == id,
                                onClick = { updateCable { it.copy(endPlugStyle = id) } },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }
                    Text("End plug direction (independent!)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        plugDirChoices.forEach { (id, label) ->
                            FilterChip(
                                selected = curEndDir == id,
                                onClick = { updateCable { it.copy(endPlugAngle = id) } },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }
                    StudioSlider("Cable glow", "${(active.glow * 100).roundToInt()}%", active.glow, 0f..1f) { v ->
                        updateCable { it.copy(glow = v) }
                    }
                    ColorSwatchRow("Cable color", active.color) { c ->
                        updateCable { it.copy(color = c) }
                    }
                }
            }
        }
    }

    // --- 3. Top Action Row Console (Undo, Redo, Select All, Copy, Paste, Settings) ---
    Text("Top Action Row Console", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
    Text(
        "Style the top control bar (undo, redo, select all, floating, split, copy, paste, settings, globe). Opacity now fades all the way to 0% see-through!",
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    StudioSlider("Top row height", "${config.topBarHeightDp.roundToInt()} dp", config.topBarHeightDp, 36f..68f) {
        onUpdate(config.copy(topBarHeightDp = it))
    }
    StudioSlider("Top icon size", "${config.topBarIconSizeDp.roundToInt()} dp", config.topBarIconSizeDp, 14f..28f) {
        onUpdate(config.copy(topBarIconSizeDp = it))
    }
    StudioSwitch(
        "Show live BG / GIF behind top row",
        "Makes tray & button edges see-through so animated GIFs glow underneath",
        config.topBarShowLiveBg
    ) { onUpdate(config.copy(topBarShowLiveBg = it)) }
    if (config.topBarShowLiveBg) {
        StudioSlider("Top row tray opacity (behind buttons)", "${(config.topBarTrayOpacity * 100).roundToInt()}%", config.topBarTrayOpacity, 0f..1f) {
            onUpdate(config.copy(topBarTrayOpacity = it))
        }
    }
    StudioSlider("Top bar button opacity", "${(config.topBarBgOpacity * 100).roundToInt()}%", config.topBarBgOpacity, 0f..1f) {
        onUpdate(config.copy(topBarBgOpacity = it))
    }
    StudioSlider("Top bar button gap", "${config.topBarKeyGapDp.roundToInt()} dp", config.topBarKeyGapDp, 0f..10f) {
        onUpdate(config.copy(topBarKeyGapDp = it))
    }
    StudioSwitch(
        title = "Stretch full screen width",
        subtitle = "Uses the full edge-to-edge screen even in split keyboard mode so buttons are big and easy to tap.",
        checked = config.topBarFullWidth,
        onCheckedChange = { onUpdate(config.copy(topBarFullWidth = it)) }
    )
    Text("Console Style", fontSize = 13.sp, fontWeight = FontWeight.Medium)
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StudioTopBarConsole.styles.forEach { (id, label) ->
            FilterChip(
                selected = config.topBarStyle == id,
                onClick = { onUpdate(config.copy(topBarStyle = id)) },
                label = { Text(label, fontSize = 12.sp) }
            )
        }
    }
    if (config.topBarStyle != "plain") {
        StudioSwitch(
            title = "Match divider accent colors",
            subtitle = "Automatically pairs your top console glow with your split divider colors.",
            checked = config.topBarUseDividerColor,
            onCheckedChange = { onUpdate(config.copy(topBarUseDividerColor = it)) }
        )
        if (!config.topBarUseDividerColor) {
            ColorSwatchRow("Top bar accent color", config.topBarAccentColor) {
                onUpdate(config.copy(topBarAccentColor = it))
            }
        }
        StudioSwitch(
            title = "3D raised deck buttons",
            subtitle = "Gives every top bar button a subtle beveled wall so it feels like real hardware.",
            checked = config.topBar3dEnabled,
            onCheckedChange = { onUpdate(config.copy(topBar3dEnabled = it)) }
        )
        if (config.topBar3dEnabled) {
            StudioSlider(
                "3D bevel depth",
                "${String.format("%.1f", config.topBar3dDepthDp)} dp",
                config.topBar3dDepthDp,
                0f..4f
            ) {
                onUpdate(config.copy(topBar3dDepthDp = it))
            }
            Text("3D lip finish (visible even on black BG!)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("gunmetal" to "Gunmetal", "silver" to "Silver", "accent" to "Accent", "classic" to "Classic Dark").forEach { (id, lbl) ->
                    FilterChip(
                        selected = config.topBar3dRimMode == id,
                        onClick = { onUpdate(config.copy(topBar3dRimMode = id)) },
                        label = { Text(lbl, fontSize = 11.sp) }
                    )
                }
            }
            StudioSlider(
                "3D rim brightness",
                "${(config.topBar3dRimStrength * 100).roundToInt()}%",
                config.topBar3dRimStrength,
                0f..1f
            ) {
                onUpdate(config.copy(topBar3dRimStrength = it))
            }
        }
        StudioSwitch(
            title = "Glowing bottom LED pips",
            subtitle = "Adds tiny glowing indicator bars along the bottom of every top console button.",
            checked = config.topBarLedPips,
            onCheckedChange = { onUpdate(config.copy(topBarLedPips = it)) }
        )
    }
}

@Composable
private fun GlassTab(config: StudioDesignConfig, onUpdate: (StudioDesignConfig) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("True 3D Sculpted Keycaps", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "Real vertical side-walls, plump beveled top faces, and physical press travel down into your split block tray.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StudioSwitch("Enable 3D sculpted keycaps", "Turns off flat/glass keys for solid physical depth", config.keycap3dEnabled) {
                onUpdate(config.copy(keycap3dEnabled = it, glassAllLetters = if (it) false else config.glassAllLetters))
            }
            if (config.keycap3dEnabled) {
                val capStyles = listOf(
                    "sculpted_matte" to "Sculpted Matte",
                    "beveled_pbt" to "Beveled PBT",
                    "pillowed_toy" to "Plump Pillowed 3D",
                    "machined_metal" to "Machined Metal",
                    "retro_dish" to "Retro Dish",
                    "flat_solid" to "Flat Solid"
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    capStyles.forEach { (id, label) ->
                        FilterChip(
                            selected = config.keycap3dStyle == id,
                            onClick = { onUpdate(config.copy(keycap3dStyle = id)) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
                StudioSlider("Keycap 3D wall height", "${String.format("%.1f", config.keycap3dDepthDp)} dp", config.keycap3dDepthDp, 0f..9f) {
                    onUpdate(config.copy(keycap3dDepthDp = it))
                }
                StudioSlider("Top bevel & sheen", "${(config.keycap3dBevel * 100).roundToInt()}%", config.keycap3dBevel, 0f..1f) {
                    onUpdate(config.copy(keycap3dBevel = it))
                }
                Text("3D wall finish (pops on black BG!)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("classic" to "Classic Dark", "gunmetal" to "Gunmetal", "silver" to "Silver", "accent" to "Accent").forEach { (id, lbl) ->
                        FilterChip(
                            selected = config.keycap3dRimMode == id,
                            onClick = { onUpdate(config.copy(keycap3dRimMode = id)) },
                            label = { Text(lbl, fontSize = 11.sp) }
                        )
                    }
                }
                StudioSlider("3D wall glow / rim", "${(config.keycap3dRimStrength * 100).roundToInt()}%", config.keycap3dRimStrength, 0f..1f) {
                    onUpdate(config.copy(keycap3dRimStrength = it))
                }
                ColorSwatchRow("Letter keycap color", config.keycap3dColor) {
                    onUpdate(config.copy(keycap3dColor = it, keycap3dUseCustomColor = true))
                }
                ColorSwatchRow("Functional key color", config.keycap3dFuncColor) {
                    onUpdate(config.copy(keycap3dFuncColor = it, keycap3dUseCustomColor = true))
                }
                ColorSwatchRow("Enter key accent", config.keycap3dEnterColor) {
                    onUpdate(config.copy(keycap3dEnterColor = it, keycap3dUseCustomColor = true))
                }
                ColorSwatchRow("Spacebar color", config.keycap3dSpaceColor) {
                    onUpdate(config.copy(keycap3dSpaceColor = it, keycap3dUseCustomColor = true))
                }
                ColorSwatchRow("Keycap legend text", config.keycap3dTextColor) {
                    onUpdate(config.copy(keycap3dTextColor = it, keycap3dUseCustomColor = true))
                }
                StudioSwitch("Wrap Left/Right photo to block shape only", "Clips custom wrap photos tightly to each stepped block body (off = half screen)", config.splitHalfPhotoWrapMode == "block_wrap") {
                    onUpdate(config.copy(splitHalfPhotoWrapMode = if (it) "block_wrap" else "full_half"))
                }
            }
        }
    }
    StudioSwitch("Crystal glass on ALL letters", "Clear body keeps your background photo untouched", config.glassAllLetters) {
        onUpdate(config.copy(glassAllLetters = it))
    }
    if (config.glassAllLetters) {
        StudioSwitch("Glass on Spacebar", "Matches letter keys with water-drop shine", config.glassSpacebar) {
            onUpdate(config.copy(glassSpacebar = it))
        }
        StudioSwitch("Glass on Enter key", "Glowing accented crystal Enter button", config.glassEnter) {
            onUpdate(config.copy(glassEnter = it))
        }
        StudioSwitch("Readable letter shadow", "Adds soft dark shadow behind letters over bright photos", config.glassTextShadow) {
            onUpdate(config.copy(glassTextShadow = it))
        }
        StudioSwitch("Use theme accent color", "Turn off to pick any custom glass color below", config.useThemeAccentForGlass) {
            onUpdate(config.copy(useThemeAccentForGlass = it))
        }
        if (!config.useThemeAccentForGlass) {
            ColorSwatchRow("Glass accent color", config.glassTintColor) {
                onUpdate(config.copy(glassTintColor = it))
            }
        }
        StudioSlider("Tint strength (clear ↔ colored)", "${(config.glassTintStrength * 100).roundToInt()}%", config.glassTintStrength, 0f..0.42f) {
            onUpdate(config.copy(glassTintStrength = it))
        }
        StudioSlider("Water-drop shine & sparkle", "${(config.glassHighlightStrength * 100).roundToInt()}%", config.glassHighlightStrength, 0f..1f) {
            onUpdate(config.copy(glassHighlightStrength = it))
        }
        StudioSlider("Key edge / rim brightness", "${(config.glassRimBrightness * 100).roundToInt()}%", config.glassRimBrightness, 0f..1f) {
            onUpdate(config.copy(glassRimBrightness = it))
        }
        StudioSlider("Raised shadow depth", "${(config.glassShadowDepth * 100).roundToInt()}%", config.glassShadowDepth, 0f..1.5f) {
            onUpdate(config.copy(glassShadowDepth = it))
        }
        StudioSlider("Corner roundness", "${config.glassCornerRadiusDp.roundToInt()} dp", config.glassCornerRadiusDp, 2f..22f) {
            onUpdate(config.copy(glassCornerRadiusDp = it))
        }
    }
}

@Composable
private fun ArrowsTab(config: StudioDesignConfig, onUpdate: (StudioDesignConfig) -> Unit) {
    Text("Bottom Arrow Row Style", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    val styles = listOf(
        "crystal" to "Clear Glass",
        "crystal_bold" to "Bold Crystal",
        "neon_rim" to "Neon Rim",
        "glow_glass" to "Glow Glass",
        "solid_accent" to "Solid Pop"
    )
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        styles.forEach { (id, label) ->
            FilterChip(
                selected = config.arrowVisibilityStyle == id,
                onClick = { onUpdate(config.copy(arrowVisibilityStyle = id)) },
                label = { Text(label) }
            )
        }
    }
    StudioSwitch("Custom arrow color", "Make bottom arrows pop with their own bright color", config.arrowUseCustomColor) {
        onUpdate(config.copy(arrowUseCustomColor = it))
    }
    if (config.arrowUseCustomColor) {
        ColorSwatchRow("Arrow color", config.arrowAccentColor) {
            onUpdate(config.copy(arrowAccentColor = it))
        }
    }
    StudioSlider("Arrow icon brightness", "${(config.arrowIconBrightness * 100).roundToInt()}%", config.arrowIconBrightness, 0.6f..1.0f) {
        onUpdate(config.copy(arrowIconBrightness = it))
    }
    StudioSwitch(
        title = "Match Delete key to arrow style",
        subtitle = "Makes the Delete key glow in the same bright color & style as your bottom arrows.",
        checked = config.arrowApplyToDelete,
        onCheckedChange = { onUpdate(config.copy(arrowApplyToDelete = it)) }
    )
}

@Composable
private fun DividerTab(
    config: StudioDesignConfig,
    mediaVersion: Int,
    onUpdate: (StudioDesignConfig) -> Unit,
    onPickDividerPhoto: () -> Unit,
    onRemoveDividerPhoto: () -> Unit
) {
    val context = LocalContext.current
    val hasPhoto = remember(mediaVersion) { StudioMediaStore.hasDividerPhoto(context) }

    Text("Split Keyboard Divider Style", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    Text("Shown right down the middle gap whenever you type in split portrait mode.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

    val styles = listOf(
        "trackpad_strip" to "Glass Strip Pad",
        "trackpad_orb" to "Round Orb Pad",
        "cyberdeck" to "Cyberdeck",
        "fractured" to "Fractured",
        "neon_rail" to "Neon Rail",
        "minimal" to "Minimal",
        "photo" to "Custom Photo",
        "none" to "Off"
    )
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        styles.forEach { (id, label) ->
            FilterChip(
                selected = config.splitDividerStyle == id,
                onClick = { onUpdate(config.copy(splitDividerStyle = id)) },
                label = { Text(label) }
            )
        }
    }

    if (config.splitDividerStyle != "none") {
        ColorSwatchRow("Primary accent", config.splitDividerColor) {
            onUpdate(config.copy(splitDividerColor = it))
        }
        ColorSwatchRow("Secondary accent", config.splitDividerSecondaryColor) {
            onUpdate(config.copy(splitDividerSecondaryColor = it))
        }
        StudioSlider("Neon glow intensity", "${(config.splitDividerGlow * 100).roundToInt()}%", config.splitDividerGlow, 0f..1f) {
            onUpdate(config.copy(splitDividerGlow = it))
        }
        StudioSlider("Divider width in gap", "${(config.splitDividerWidthFraction * 100).roundToInt()}%", config.splitDividerWidthFraction, 0.25f..1f) {
            onUpdate(config.copy(splitDividerWidthFraction = it))
        }

        Spacer(Modifier.height(4.dp))
        Text("Custom Divider Graphic", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onPickDividerPhoto, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (hasPhoto) "Change Graphic" else "Pick Divider Photo")
            }
            if (hasPhoto) {
                IconButton(onClick = onRemoveDividerPhoto) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove divider graphic")
                }
            }
        }
        if (hasPhoto || config.splitDividerStyle == "photo") {
            StudioSlider("Photo opacity", "${(config.splitDividerPhotoOpacity * 100).roundToInt()}%", config.splitDividerPhotoOpacity, 0.15f..1f) {
                onUpdate(config.copy(splitDividerPhotoOpacity = it))
            }
            StudioSwitch("Neon frame around graphic", "Outlines your divider photo with the glowing gradient", config.splitDividerPhotoFrame) {
                onUpdate(config.copy(splitDividerPhotoFrame = it))
            }
        }
    }
}

@Composable
private fun PhotosTab(
    config: StudioDesignConfig,
    mediaVersion: Int,
    customKeyInput: String,
    onCustomKeyInputChange: (String) -> Unit,
    onUpdate: (StudioDesignConfig) -> Unit,
    onPickKeyPhoto: (String) -> Unit,
    onRemoveKeyPhoto: (String) -> Unit,
    onPickLiveBg: () -> Unit,
    onRemoveLiveBg: () -> Unit,
    onExportLiveBg: () -> Unit,
    onPickSplitLeft: () -> Unit,
    onRemoveSplitLeft: () -> Unit,
    onPickSplitRight: () -> Unit,
    onRemoveSplitRight: () -> Unit
) {
    val context = LocalContext.current
    val existingIds = remember(mediaVersion) { StudioMediaStore.listCustomKeyIds(context) }
    val hasLiveBg = remember(mediaVersion) { StudioMediaStore.hasLiveBackground(context) }
    val isLiveGif = remember(mediaVersion) { StudioMediaStore.isLiveBackgroundAnimated(context) }
    val hasLeftSplit = remember(mediaVersion) { StudioMediaStore.hasSplitHalfPhoto(context, isLeft = true) }
    val hasRightSplit = remember(mediaVersion) { StudioMediaStore.hasSplitHalfPhoto(context, isLeft = false) }
    val leftThumb = remember(mediaVersion, hasLeftSplit) {
        if (hasLeftSplit) StudioMediaStore.getSplitHalfBitmap(context, isLeft = true, blurDp = 0f) else null
    }
    val rightThumb = remember(mediaVersion, hasRightSplit) {
        if (hasRightSplit) StudioMediaStore.getSplitHalfBitmap(context, isLeft = false, blurDp = 0f) else null
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Live Background (Animated GIF / Photo)",
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
            Text(
                if (hasLiveBg) {
                    if (isLiveGif) "Animated GIF active right behind your glass keys!"
                    else "Custom live background photo active!"
                } else {
                    "Pick any animated GIF, WebP, or photo (up to 25 MB) to play live behind your glass keys — keeps your matte spacebar photo too!"
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPickLiveBg, modifier = Modifier.weight(1f)) {
                    Text(if (hasLiveBg) "Change GIF / Photo" else "Pick GIF / Photo", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (hasLiveBg) {
                    OutlinedButton(onClick = onRemoveLiveBg) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove live background", modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (hasLiveBg) {
                StudioSwitch(
                    title = "Show live GIF / photo background",
                    subtitle = "Toggle off anytime to switch back to your theme background without deleting it.",
                    checked = config.liveBgEnabled,
                    onCheckedChange = { onUpdate(config.copy(liveBgEnabled = it)) }
                )
                StudioSlider(
                    "Dark readability overlay",
                    "${(config.liveBgDimAlpha * 100).roundToInt()}%",
                    config.liveBgDimAlpha,
                    0f..0.85f
                ) {
                    onUpdate(config.copy(liveBgDimAlpha = it))
                }
                val liveFile = remember(mediaVersion, hasLiveBg) { StudioMediaStore.getLiveBackgroundFile(context) }
                if (liveFile != null && config.liveBgEnabled) {
                    val latestCfg by rememberUpdatedState(config)
                    val latestUpd by rememberUpdatedState(onUpdate)
                    Text(
                        "Drag to position • Pinch to zoom (matches keyboard + top row)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .pointerInput(liveFile.absolutePath) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val cur = latestCfg
                                    val nextScale = (cur.liveBgScale * zoom).coerceIn(1.0f, 3.5f)
                                    val panSens = 1.6f / nextScale.coerceAtLeast(1.0f)
                                    val dx = if (size.width > 0) (pan.x / size.width.toFloat()) * panSens else 0f
                                    val dy = if (size.height > 0) (pan.y / size.height.toFloat()) * panSens else 0f
                                    latestUpd(
                                        cur.copy(
                                            liveBgScale = nextScale,
                                            liveBgOffsetX = (cur.liveBgOffsetX + dx).coerceIn(-1.0f, 1.0f),
                                            liveBgOffsetY = (cur.liveBgOffsetY + dy).coerceIn(-1.0f, 1.0f)
                                        )
                                    )
                                }
                            }
                    ) {
                        StudioLiveBackgroundView(
                            file = liveFile,
                            dimAlpha = config.liveBgDimAlpha,
                            reloadKey = mediaVersion,
                            scale = config.liveBgScale,
                            offsetX = config.liveBgOffsetX,
                            offsetY = config.liveBgOffsetY,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Subtle wireframe showing top row + key grid zone
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val topBarH = size.height * 0.16f
                            drawLine(
                                color = Color.White.copy(alpha = 0.55f),
                                start = androidx.compose.ui.geometry.Offset(0f, topBarH),
                                end = androidx.compose.ui.geometry.Offset(size.width, topBarH),
                                strokeWidth = 1.2.dp.toPx()
                            )
                            val rowCount = 4
                            for (r in 1 until rowCount) {
                                val ry = topBarH + (size.height - topBarH) * (r.toFloat() / rowCount.toFloat())
                                drawLine(
                                    color = Color.White.copy(alpha = 0.22f),
                                    start = androidx.compose.ui.geometry.Offset(0f, ry),
                                    end = androidx.compose.ui.geometry.Offset(size.width, ry),
                                    strokeWidth = 0.8.dp.toPx()
                                )
                            }
                            drawLine(
                                color = Color.White.copy(alpha = 0.22f),
                                start = androidx.compose.ui.geometry.Offset(size.width * 0.5f, topBarH),
                                end = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height),
                                strokeWidth = 0.8.dp.toPx()
                            )
                        }
                        Surface(
                            color = Color.Black.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                        ) {
                            Text(
                                "TOP ROW EDGE",
                                fontSize = 9.sp,
                                color = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                    StudioSlider(
                        "GIF / Photo zoom",
                        "${String.format("%.2f", config.liveBgScale)}x",
                        config.liveBgScale,
                        1.0f..3.5f
                    ) {
                        onUpdate(config.copy(liveBgScale = it))
                    }
                    StudioSlider(
                        "Move horizontal",
                        "${(config.liveBgOffsetX * 100).roundToInt()}%",
                        config.liveBgOffsetX,
                        -1.0f..1.0f
                    ) {
                        onUpdate(config.copy(liveBgOffsetX = it))
                    }
                    StudioSlider(
                        "Move vertical",
                        "${(config.liveBgOffsetY * 100).roundToInt()}%",
                        config.liveBgOffsetY,
                        -1.0f..1.0f
                    ) {
                        onUpdate(config.copy(liveBgOffsetY = it))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                onUpdate(config.copy(liveBgScale = 1.0f, liveBgOffsetX = 0.0f, liveBgOffsetY = 0.0f))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Reset Framing", fontSize = 11.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onExportLiveBg,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Save BG GIF", fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(2.dp))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Split Half Photos (Left & Right)",
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
            Text(
                "Give each half of your split keyboard its own artwork — e.g. matching cyberpunk/anime art left and right.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (leftThumb != null) {
                        Image(
                            bitmap = leftThumb.asImageBitmap(),
                            contentDescription = "Left half photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Button(onClick = onPickSplitLeft, modifier = Modifier.weight(1f)) {
                            Text(if (hasLeftSplit) "Left" else "Pick Left", fontSize = 11.sp, maxLines = 1)
                        }
                        if (hasLeftSplit) {
                            OutlinedButton(onClick = onRemoveSplitLeft) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove left", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (rightThumb != null) {
                        Image(
                            bitmap = rightThumb.asImageBitmap(),
                            contentDescription = "Right half photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Button(onClick = onPickSplitRight, modifier = Modifier.weight(1f)) {
                            Text(if (hasRightSplit) "Right" else "Pick Right", fontSize = 11.sp, maxLines = 1)
                        }
                        if (hasRightSplit) {
                            OutlinedButton(onClick = onRemoveSplitRight) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove right", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            if (hasLeftSplit || hasRightSplit) {
                StudioSwitch(
                    title = "Show split half photos",
                    subtitle = "Toggle off anytime without losing your saved art.",
                    checked = config.splitHalfBgEnabled,
                    onCheckedChange = { onUpdate(config.copy(splitHalfBgEnabled = it)) }
                )
                StudioSlider(
                    "Split photo opacity",
                    "${(config.splitHalfBgOpacity * 100).roundToInt()}%",
                    config.splitHalfBgOpacity,
                    0.15f..1.0f
                ) {
                    onUpdate(config.copy(splitHalfBgOpacity = it))
                }
                StudioSlider(
                    "Dark readability overlay",
                    "${(config.splitHalfBgDimAlpha * 100).roundToInt()}%",
                    config.splitHalfBgDimAlpha,
                    0f..0.85f
                ) {
                    onUpdate(config.copy(splitHalfBgDimAlpha = it))
                }
                Text(
                    "Tip: Switch your 3D Split Shell style to Photo Fill in the Cyberdeck tab to clip these photos to the exact stepped key outline!",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }

    Spacer(Modifier.height(2.dp))
    Text("Key Cap Photos", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)

    Text(
        "Put a custom photo on ANY key! Big photos are automatically resized small so typing stays buttery fast.",
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    StudioSlider("Key photo opacity", "${(config.keyPhotoOpacity * 100).roundToInt()}%", config.keyPhotoOpacity, 0.2f..1f) {
        onUpdate(config.copy(keyPhotoOpacity = it))
    }
    Text("Sharp Keycap Finish (zero blur!)", fontWeight = FontWeight.Medium, fontSize = 13.sp)
    val finishes = listOf(
        "sharp_matte" to "Sharp Matte",
        "acrylic_glaze" to "Acrylic Glaze",
        "tinted_glass" to "Tinted Glass",
        "raw" to "Untouched"
    )
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        finishes.forEach { (id, label) ->
            FilterChip(
                selected = config.keyPhotoFinish == id,
                onClick = { onUpdate(config.copy(keyPhotoFinish = id)) },
                label = { Text(label, fontSize = 12.sp) }
            )
        }
    }
    StudioSwitch("Keep letter/icon visible", "Draws the key label right on top of your photo", config.keyPhotoShowLabel) {
        onUpdate(config.copy(keyPhotoShowLabel = it))
    }
    StudioSwitch("Glass shine over key photos", "Makes your photo look sealed inside a crystal water-drop cap!", config.keyPhotoGlassOverlay) {
        onUpdate(config.copy(keyPhotoGlassOverlay = it))
    }

    Text("Quick Pick Special Key", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    val specialKeys = listOf(
        "space" to "Spacebar",
        "enter" to "Enter",
        "delete" to "Delete",
        "shift" to "Shift",
        "symbol" to "?123",
        "arrow_up" to "▲ Up",
        "arrow_down" to "▼ Down",
        "arrow_left" to "◀ Left",
        "arrow_right" to "▶ Right"
    )
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        specialKeys.forEach { (id, label) ->
            OutlinedButton(onClick = { onPickKeyPhoto(id) }) {
                Text(label, fontSize = 12.sp)
            }
        }
    }

    Spacer(Modifier.height(4.dp))
    Text("Any Letter or Symbol Key", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = customKeyInput,
            onValueChange = { if (it.length <= 2) onCustomKeyInputChange(it) },
            label = { Text("Type a key (e.g. A, Z, ?)") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        Button(
            onClick = {
                val id = StudioMediaStore.keyIdForSingleLabel(customKeyInput)
                onPickKeyPhoto(id)
            },
            enabled = customKeyInput.isNotBlank()
        ) {
            Text("Pick Photo")
        }
    }

    if (existingIds.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Text("Customized Keys (${existingIds.size})", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        existingIds.forEach { id ->
            val bmp = remember(id, mediaVersion) { StudioMediaStore.getKeyBitmap(context, id) }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = id,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp))
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        StudioMediaStore.displayNameForKeyId(id),
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.Medium
                    )
                    TextButton(onClick = { onPickKeyPhoto(id) }) { Text("Change") }
                    IconButton(onClick = { onRemoveKeyPhoto(id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove")
                    }
                }
            }
        }
    }
}

@Composable
private fun EffectsTab(config: StudioDesignConfig, onUpdate: (StudioDesignConfig) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Ambient Desk Glow", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "Soft under-desk warmth hugging the bottom & outer edges — breathes gently as you type.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StudioSwitch(
                title = "Enable ambient desk glow",
                subtitle = "Cozy backlit halo along the keyboard base",
                checked = config.ambientDeskGlowEnabled,
                onCheckedChange = { onUpdate(config.copy(ambientDeskGlowEnabled = it)) }
            )
            if (config.ambientDeskGlowEnabled) {
                StudioSlider(
                    "Glow warmth / intensity",
                    "${(config.ambientDeskGlowStrength * 100).roundToInt()}%",
                    config.ambientDeskGlowStrength,
                    0f..1f
                ) {
                    onUpdate(config.copy(ambientDeskGlowStrength = it))
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0xFFFF7A18.toInt(), 0xFFF59E0B.toInt(), 0xFFEF4444.toInt(), 0xFF22D3EE.toInt(), 0xFFA855F7.toInt(), 0xFF22C55E.toInt()).forEach { col ->
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(col))
                                .border(
                                    if (config.ambientDeskGlowColor == col) 2.5.dp else 1.dp,
                                    if (config.ambientDeskGlowColor == col) Color.White else Color.Black.copy(alpha = 0.4f),
                                    CircleShape
                                )
                                .clickable { onUpdate(config.copy(ambientDeskGlowColor = col)) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("Key-Tap Ripple Glow", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "A glowing ring or splash bursts out right where your thumb taps — looks extra slick over a live GIF or split art.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StudioSwitch(
                title = "Enable tap ripple glow",
                subtitle = "Turn on/off anytime with one tap",
                checked = config.tapEffectEnabled,
                onCheckedChange = { onUpdate(config.copy(tapEffectEnabled = it)) }
            )
            if (config.tapEffectEnabled) {
                Text("Ripple Style", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                val styles = listOf(
                    "water_ripple" to "Water Drop",
                    "neon_ring" to "Neon Ring",
                    "energy_splash" to "Splash Burst",
                    "glass_pulse" to "Glass Pulse",
                    "off" to "Off"
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    styles.forEach { (id, label) ->
                        FilterChip(
                            selected = config.tapEffectStyle == id,
                            onClick = { onUpdate(config.copy(tapEffectStyle = id)) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
                StudioSwitch(
                    title = "Match divider accent color",
                    subtitle = "Syncs your ripple glow with your split divider color",
                    checked = config.tapEffectUseAccent,
                    onCheckedChange = { onUpdate(config.copy(tapEffectUseAccent = it)) }
                )
                if (!config.tapEffectUseAccent) {
                    ColorSwatchRow(
                        title = "Custom Ripple Color",
                        selectedColor = config.tapEffectColor,
                        onPick = { onUpdate(config.copy(tapEffectColor = it)) }
                    )
                }
                StudioSlider(
                    "Ripple size",
                    "${(config.tapEffectSize * 100).roundToInt()}%",
                    config.tapEffectSize,
                    0.6f..2.2f
                ) {
                    onUpdate(config.copy(tapEffectSize = it))
                }
                StudioSlider(
                    "Glow brightness",
                    "${(config.tapEffectAlpha * 100).roundToInt()}%",
                    config.tapEffectAlpha,
                    0.15f..1.0f
                ) {
                    onUpdate(config.copy(tapEffectAlpha = it))
                }
                StudioSlider(
                    "Animation speed",
                    "${config.tapEffectDurationMs.roundToInt()} ms",
                    config.tapEffectDurationMs,
                    180f..700f
                ) {
                    onUpdate(config.copy(tapEffectDurationMs = it))
                }
            }
        }
    }

    Spacer(Modifier.height(4.dp))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.32f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Key Press Popup (10 Unique Styles!)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "Floats cleanly ABOVE your thumb with custom linger duration so you can actually SEE every key you tap!",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioKeyPopupHelper.styles.forEach { (id, label) ->
                    FilterChip(
                        selected = config.popupStyle == id,
                        onClick = { onUpdate(config.copy(popupStyle = id)) },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }
            if (config.popupStyle != "classic" && config.popupStyle != "hidden") {
                val pAccent = StudioKeyPopupHelper.resolveAccent(config)
                val pFg = Color(StudioKeyPopupHelper.resolveForegroundColor(config.popupStyle, pAccent))
                val pDens = LocalDensity.current.density
                val pDrawable = remember(config.popupStyle, pAccent, config.popupBgOpacity, pDens) {
                    StudioKeyPopupHelper.buildDrawable(config.popupStyle, pAccent, config.popupBgOpacity, pDens, 0)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(82.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0A0D12)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier.size(width = (52f * config.popupScale.coerceIn(0.8f, 1.45f)).dp, height = (54f * config.popupScale.coerceIn(0.8f, 1.45f)).dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            pDrawable.setBounds(0, 0, size.width.toInt(), size.height.toInt())
                            pDrawable.draw(drawContext.canvas.nativeCanvas)
                        }
                        Text("Q", color = pFg, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }
                StudioSlider(
                    "Stay visible (linger + fade)",
                    "${config.popupDurationMs.roundToInt()} ms",
                    config.popupDurationMs,
                    120f..900f
                ) { onUpdate(config.copy(popupDurationMs = it)) }
                StudioSlider(
                    "Popup size",
                    "${String.format("%.2f", config.popupScale)}x",
                    config.popupScale,
                    0.8f..1.7f
                ) { onUpdate(config.copy(popupScale = it)) }
                StudioSlider(
                    "Float height above key",
                    "${config.popupRiseDp.roundToInt()} dp",
                    config.popupRiseDp,
                    0f..28f
                ) { onUpdate(config.copy(popupRiseDp = it)) }
                StudioSlider(
                    "Popup solidity",
                    "${(config.popupBgOpacity * 100).roundToInt()}%",
                    config.popupBgOpacity,
                    0.35f..1.0f
                ) { onUpdate(config.copy(popupBgOpacity = it)) }
                StudioSwitch(
                    "Match popup accent to split color",
                    "Turn off to choose any custom popup accent color.",
                    config.popupUseThemeAccent
                ) { onUpdate(config.copy(popupUseThemeAccent = it)) }
                if (!config.popupUseThemeAccent) {
                    ColorSwatchRow("Popup accent color", config.popupAccentColor) {
                        onUpdate(config.copy(popupAccentColor = it))
                    }
                }
            }
            val desc = when (config.popupStyle) {
                "keycap_3d" -> "Miniature floating 3D sculpted keycap rising off your desk."
                "hud_reticle" -> "Cyberdeck targeting reticle with crisp L-shaped corner brackets."
                "typewriter_stamp" -> "Warm vintage ivory & brass double-ring stamp seal."
                "desk_bubble" -> "Plump glossy rounded bubble with bright top ridge."
                "crt_chip" -> "Retro glowing terminal readout chip with phosphor scanlines."
                "ribbon_banner" -> "Sharp angled pennant tag with accent header stripe."
                "holo_prism" -> "Cut-corner chamfered prism plate with dual bevels."
                "gauge_dial" -> "Instrument tile featuring a bright bottom LED bar."
                "comic_pop" -> "Bold graphic card with thick border and crisp hard shadow."
                "stealth_rim" -> "Minimal matte obsidian chip with sharp top edge light."
                "hidden" -> "No popup bubble at all — cleanest look with tap ripple glow."
                else -> "Standard built-in keyboard popup."
            }
            Text(desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)))
            Text("Bonus Cyberdeck Feedback", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            StudioSwitch(
                "Active Row Laser Guide",
                "Flashes a razor-thin glowing rail under the exact row you just tapped.",
                config.activeRowHighlightEnabled
            ) { onUpdate(config.copy(activeRowHighlightEnabled = it)) }
            StudioSwitch(
                "Center Gap Typing Beacon",
                "Pulses a tiny cyberdeck diamond inside the split gap with every keystroke.",
                config.splitGapBeaconEnabled
            ) { onUpdate(config.copy(splitGapBeaconEnabled = it)) }

        }
    }
}

@Composable
private fun CodingTab(config: StudioDesignConfig, onUpdate: (StudioDesignConfig) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Smart Auto-Pair (Code & Quotes)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "Tap \" or ( or { and both sides appear with the cursor parked right in the middle: \"|\" or {|}. Contractions like don\'t stay normal!",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StudioSwitch(
                title = "Enable smart auto-pair",
                subtitle = "Automatically closes quotes and brackets (disabled in password & number fields)",
                checked = config.smartAutoPairEnabled,
                onCheckedChange = { onUpdate(config.copy(smartAutoPairEnabled = it)) }
            )
        }
    }

    if (config.smartAutoPairEnabled) {
        Text("Which symbols auto-pair", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        StudioSwitch(
            title = "Quotes (\" \" and \' \')",
            subtitle = "Single quote avoids doubling right after a letter so \"it\'s\" stays clean",
            checked = config.smartAutoPairQuotes,
            onCheckedChange = { onUpdate(config.copy(smartAutoPairQuotes = it)) }
        )
        StudioSwitch(
            title = "Brackets ( )  [ ]  { }",
            subtitle = "Pairs parentheses, square brackets, and curly braces",
            checked = config.smartAutoPairBrackets,
            onCheckedChange = { onUpdate(config.copy(smartAutoPairBrackets = it)) }
        )
        StudioSwitch(
            title = "Angle brackets < >",
            subtitle = "Great for HTML tags and generics",
            checked = config.smartAutoPairAngles,
            onCheckedChange = { onUpdate(config.copy(smartAutoPairAngles = it)) }
        )
        StudioSwitch(
            title = "Backticks ` `",
            subtitle = "Great for Markdown inline code and JS template strings",
            checked = config.smartAutoPairBacktick,
            onCheckedChange = { onUpdate(config.copy(smartAutoPairBacktick = it)) }
        )

        Spacer(Modifier.height(4.dp))
        Text("Smart Behavior", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        StudioSwitch(
            title = "Switch back to ABC after pairing",
            subtitle = "After tapping \" or ( on ?123, jumps straight back to letters so you can type inside right away",
            checked = config.smartAutoPairSwitchToAbc,
            onCheckedChange = { onUpdate(config.copy(smartAutoPairSwitchToAbc = it)) }
        )
        StudioSwitch(
            title = "Skip over closing symbol",
            subtitle = "If ) or \" is already right after your cursor, typing it moves past instead of doubling",
            checked = config.smartAutoPairSkipCloser,
            onCheckedChange = { onUpdate(config.copy(smartAutoPairSkipCloser = it)) }
        )
        StudioSwitch(
            title = "Backspace deletes empty pair",
            subtitle = "Hitting Backspace inside \"|\" or (|) removes both sides cleanly",
            checked = config.smartAutoPairDeleteBoth,
            onCheckedChange = { onUpdate(config.copy(smartAutoPairDeleteBoth = it)) }
        )
    }
}

@Composable
private fun SoundsTab(
    config: StudioDesignConfig,
    soundRefreshKey: Int,
    isImportingZip: Boolean,
    onUpdate: (StudioDesignConfig) -> Unit,
    onTestPack: (String, Int) -> Unit,
    onImportZipPack: () -> Unit,
    onRemoveZipPack: () -> Unit,
    onImportCustomSound: () -> Unit,
    onRemoveCustomSound: () -> Unit
) {
    val context = LocalContext.current
    val hasCustom = remember(soundRefreshKey) { StudioSoundManager.hasCustomSound(context, "letter") }
    val zipMeta = remember(soundRefreshKey) { StudioSoundPackImporter.readMeta(context) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Import Mechvibes Sound Pack (.zip)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            if (zipMeta != null) {
                val byText = if (zipMeta.author.isNotBlank()) " by ${zipMeta.author}" else ""
                val swText = if (zipMeta.switchType.isNotBlank()) " • ${zipMeta.switchType}" else ""
                Text(
                    "${zipMeta.name}$byText$swText",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "${zipMeta.letterCount} varied letter clicks" +
                        (if (zipMeta.hasSpace) " • Space" else "") +
                        (if (zipMeta.hasEnter) " • Enter" else "") +
                        (if (zipMeta.hasDelete) " • Delete" else "") +
                        (if (zipMeta.hasMod) " • Mod" else ""),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    "Download any Mechvibes .zip (config.json + audio.ogg/wav) and pick it directly — the app slices real per-key tones on your phone automatically!",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onImportZipPack,
                    enabled = !isImportingZip,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        when {
                            isImportingZip -> "Importing ZIP..."
                            zipMeta != null -> "Replace ZIP Pack"
                            else -> "Pick Mechvibes .zip"
                        },
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
                if (zipMeta != null && !isImportingZip) {
                    OutlinedButton(onClick = { onTestPack("imported_zip", 'a'.code) }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Preview", modifier = Modifier.size(18.dp))
                    }
                    OutlinedButton(onClick = onRemoveZipPack) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Use Your Own Key Sound (.wav / .mp3 / .ogg)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                if (hasCustom) "Your custom sound clip is loaded! Tap Preview to test it."
                else "Drop in any short key-click clip (under 4 MB) — free real mechanical clips are easy to grab on sites like Freesound or Mechvibes.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onImportCustomSound, modifier = Modifier.weight(1f)) {
                    Text(if (hasCustom) "Replace Sound" else "Pick Audio File", fontSize = 12.sp, maxLines = 1)
                }
                if (hasCustom) {
                    OutlinedButton(onClick = { onTestPack("user_custom", 'a'.code) }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Preview", modifier = Modifier.size(18.dp))
                    }
                    OutlinedButton(onClick = onRemoveCustomSound) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    Text(
        "Built-in sound packs below (tap any to preview, or choose Silent / My Custom Sound).",
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    StudioSlider("Sound volume", "${(config.soundVolume * 100).roundToInt()}%", config.soundVolume, 0f..1f) {
        onUpdate(config.copy(soundVolume = it))
    }
    StudioSwitch("Natural micro pitch variation", "Tiny organic shift per tap so fast typing never sounds robotic", config.soundPitchJitter) {
        onUpdate(config.copy(soundPitchJitter = it))
    }

    StudioSoundManager.packs.forEach { pack ->
        val selected = config.soundPack == pack.id
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable {
                    onUpdate(config.copy(soundPack = pack.id))
                    if (pack.id != "off" && pack.id != "system") {
                        onTestPack(pack.id, 'a'.code)
                    }
                },
            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val title = if (pack.id == "imported_zip" && zipMeta != null) zipMeta.name else pack.name
                    val desc = if (pack.id == "imported_zip" && zipMeta != null) {
                        (if (zipMeta.author.isNotBlank()) "by ${zipMeta.author} • " else "") +
                            "${zipMeta.letterCount} per-key Mechvibes samples"
                    } else pack.description
                    Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (pack.id != "off" && pack.id != "system") {
                    IconButton(onClick = { onTestPack(pack.id, 'a'.code) }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Test sound")
                    }
                }
                if (selected) {
                    Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    if (config.soundPack != "off" && config.soundPack != "system") {
        Spacer(Modifier.height(2.dp))
        Text("Test each key tone", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Letter" to 'a'.code, "Space" to 32, "Enter" to 10, "Delete" to -5, "Shift" to -1).forEach { (label, code) ->
                OutlinedButton(
                    onClick = { onTestPack(config.soundPack, code) },
                    modifier = Modifier.weight(1f),
                    contentPadding = ButtonDefaults.TextButtonContentPadding
                ) {
                    Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun StudioSlider(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(end = 8.dp))
            Text(valueText, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun StudioSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ColorSwatchRow(title: String, selectedColor: Int, onPick: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StudioAccentSwatches.forEach { (name, colorInt) ->
                val selected = colorInt == selectedColor
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(colorInt))
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.35f),
                            shape = CircleShape
                        )
                        .clickable { onPick(colorInt) },
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        val lum = (0.299 * ((colorInt shr 16) and 0xFF) + 0.587 * ((colorInt shr 8) and 0xFF) + 0.114 * (colorInt and 0xFF)) / 255.0
                        Icon(
                            Icons.Default.Check,
                            contentDescription = name,
                            tint = if (lum > 0.6) Color.Black else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun StudioTopBarDockHost(
    config: StudioDesignConfig,
    onUpdate: (StudioDesignConfig) -> Unit
) {
    TopBarTab(config = config, onUpdate = onUpdate)
}

@Composable
internal fun StudioCyberdeckDockHost(
    config: StudioDesignConfig,
    mediaVersion: Int,
    onUpdate: (StudioDesignConfig) -> Unit,
    onPickCablePhoto: () -> Unit,
    onRemoveCablePhoto: () -> Unit,
    onPickTrackpadPhoto: () -> Unit,
    onRemoveTrackpadPhoto: () -> Unit
) {
    CyberdeckTab(
        config = config,
        mediaVersion = mediaVersion,
        onUpdate = onUpdate,
        onPickCablePhoto = onPickCablePhoto,
        onRemoveCablePhoto = onRemoveCablePhoto,
        onPickTrackpadPhoto = onPickTrackpadPhoto,
        onRemoveTrackpadPhoto = onRemoveTrackpadPhoto
    )
}
