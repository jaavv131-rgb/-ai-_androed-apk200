package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.studio.EffectAnimatedThumbnail
import com.example.ui.components.studio.EffectsInlineAdjustBar
import com.example.ui.components.studio.EffectsOfficialPacksPane
import com.example.ui.components.studio.StudioThemeTokens
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.video.AppliedEffectLayer
import com.example.video.EffectCategory
import com.example.video.EffectChainTemplate
import com.example.video.EffectPreset
import com.example.video.EffectTweakParams
import com.example.video.OfficialEffectPack

enum class EffectsGroupTab(val ar: String, val en: String) {
    VIDEO("فيديو", "Video"),
    BODY_FACE("جسم ووجه", "Body"),
    PHOTO("صور", "Photo"),
    OFFICIAL("حزم رسمية", "Official")
}

private val BodyFaceCategories = listOf(
    EffectCategory.PHOTO_FX,
    EffectCategory.LIGHT_LEAK,
    EffectCategory.PARTICLES,
    EffectCategory.MOTION_SHAKE,
    EffectCategory.GLITCH_DIGITAL,
    EffectCategory.THREE_D
)

private val PhotoCategories = listOf(
    EffectCategory.PHOTO_FX,
    EffectCategory.FILTER_LUT,
    EffectCategory.FRAME_OVERLAY,
    EffectCategory.LIGHT_LEAK,
    EffectCategory.CINEMATIC,
    EffectCategory.ADS_PROMO,
    EffectCategory.ANIME_GAMING
)

/**
 * CapCut-inspired docked bottom half-sheet Effects Library.
 * Leaves the live video preview visible in the top half while browsing live-animated tiles,
 * adjusting intensity/speed/duration/tint inline, or importing official licensed ZIP packs.
 */
@Composable
fun EffectsLibrarySheet(
    presets: List<EffectPreset>,
    favoriteIds: Set<String>,
    downloadedIds: Set<String>,
    isAiBusy: Boolean,
    onToggleFavorite: (String) -> Unit,
    onDownloadOffline: (EffectPreset) -> Unit,
    onImportCustomUri: (Uri) -> Unit,
    onGenerateAiEffect: (String) -> Unit,
    onApplyEffect: (EffectPreset, EffectTweakParams) -> Unit,
    recentIds: List<String> = emptyList(),
    chainTemplates: List<EffectChainTemplate> = emptyList(),
    onApplyChainTemplate: (EffectChainTemplate) -> Unit = {},
    onDeleteChainTemplate: (String) -> Unit = {},
    initialCategory: EffectCategory? = null,
    downloadedPackKeys: Set<String> = emptySet(),
    downloadingPackKey: String? = null,
    onDownloadCategoryPack: (EffectCategory) -> Unit = {},
    isEnglish: Boolean = false,
    onDismiss: () -> Unit,
    officialPacks: List<OfficialEffectPack> = emptyList(),
    onlyOfficialMode: Boolean = false,
    replaceLayerId: String? = null,
    activeEffectLayer: AppliedEffectLayer? = null,
    onImportOfficialPackUri: (Uri) -> Unit = onImportCustomUri,
    onDeleteOfficialPack: (String) -> Unit = {},
    onToggleOnlyOfficialMode: (Boolean) -> Unit = {},
    onReplaceEffect: (String, EffectPreset, EffectTweakParams) -> Unit = { _, p, t -> onApplyEffect(p, t) },
    onUpdateActiveLayer: (String, (AppliedEffectLayer) -> AppliedEffectLayer) -> Unit = { _, _ -> },
    onDeleteActiveLayer: (String) -> Unit = {},
    initialGroupTab: EffectsGroupTab = EffectsGroupTab.VIDEO,
    modifier: Modifier = Modifier
) {
    BackHandler { onDismiss() }

    var groupTab by remember(initialGroupTab, initialCategory) {
        mutableStateOf(
            when {
                initialCategory == EffectCategory.PHOTO_FX -> EffectsGroupTab.PHOTO
                initialCategory != null -> EffectsGroupTab.VIDEO
                else -> initialGroupTab
            }
        )
    }
    // Special keys: "trending", "imported", "recent", "fav", "templates", or EffectCategory.key
    var selectedSubTab by remember(initialCategory) {
        mutableStateOf(initialCategory?.key ?: "trending")
    }
    var searchQuery by remember { mutableStateOf("") }
    var visibleLimit by remember { mutableIntStateOf(48) }
    var showAiBar by remember { mutableStateOf(false) }
    var aiPrompt by remember { mutableStateOf("") }

    var selectedPreset by remember { mutableStateOf<EffectPreset?>(null) }
    var showAdjustBar by remember { mutableStateOf(false) }
    var tweakIntensity by remember { mutableFloatStateOf(0.75f) }
    var tweakSpeed by remember { mutableFloatStateOf(1.0f) }
    var tweakDurationMs by remember { mutableLongStateOf(2500L) }
    var tweakColorHex by remember { mutableLongStateOf(0xFF00E676L) }

    LaunchedEffect(searchQuery, selectedSubTab, groupTab, onlyOfficialMode) {
        visibleLimit = 48
    }

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportOfficialPackUri(uri)
    }
    val assetPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportCustomUri(uri)
    }

    val infinite = rememberInfiniteTransition(label = "effects_grid_anim")
    val animPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "effects_grid_phase"
    )

    val groupCategories = remember(groupTab) {
        when (groupTab) {
            EffectsGroupTab.VIDEO -> EffectCategory.entries
            EffectsGroupTab.BODY_FACE -> BodyFaceCategories
            EffectsGroupTab.PHOTO -> PhotoCategories
            EffectsGroupTab.OFFICIAL -> emptyList()
        }
    }

    val filteredPresets = remember(presets, searchQuery, selectedSubTab, groupTab, favoriteIds, recentIds, onlyOfficialMode) {
        val base = if (onlyOfficialMode) presets.filter { it.isOfficialImported } else presets
        val q = searchQuery.trim().lowercase()
        if (q.isNotEmpty()) {
            // Search across all matching presets regardless of tab
            base.filter {
                it.titleAr.lowercase().contains(q) ||
                    it.subtitleAr.lowercase().contains(q) ||
                    it.id.lowercase().contains(q) ||
                    it.category.englishTitle.lowercase().contains(q) ||
                    it.category.arabicTitle.lowercase().contains(q)
            }
        } else {
            when (selectedSubTab) {
                "fav" -> base.filter { it.id in favoriteIds }
                "imported" -> base.filter { it.isOfficialImported || it.isCustom }
                "recent" -> {
                    val map = base.associateBy { it.id }
                    recentIds.mapNotNull { map[it] }
                }
                "trending" -> {
                    val allowed = groupCategories.toSet()
                    base.filter { it.category in allowed }
                }
                else -> {
                    val cat = EffectCategory.entries.firstOrNull { it.key == selectedSubTab }
                    if (cat != null) base.filter { it.category == cat } else base
                }
            }
        }
    }

    fun pushLiveTweaks(intensity: Float, speed: Float, durMs: Long, tint: Long) {
        val targetLayer = activeEffectLayer?.takeIf { selectedPreset?.id == it.presetId }
        if (targetLayer != null) {
            onUpdateActiveLayer(targetLayer.id) { layer ->
                layer.copy(
                    endMs = layer.startMs + durMs.coerceAtLeast(300L),
                    tweaks = layer.tweaks.copy(
                        intensity = intensity,
                        speed = speed,
                        tintColorHex = tint,
                        durationMs = durMs
                    )
                )
            }
        }
    }

    Surface(
        color = StudioThemeTokens.SheetBg,
        contentColor = ShamSilverBright,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        tonalElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .testTag("effects_library_sheet")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Crisp neon emerald-to-blue top accent bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(StudioThemeTokens.BrandGradient)
            )

            // 1. Top CapCut Header: Close | Group Segmented Tabs | Confirm
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 4.dp)
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("effects_close_btn")) {
                    Icon(Icons.Outlined.Close, contentDescription = if (isEnglish) "Close" else "إغلاق", tint = ShamSilverBright, modifier = Modifier.size(20.dp))
                }
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    EffectsGroupTab.entries.forEach { tab ->
                        val active = groupTab == tab
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    groupTab = tab
                                    if (tab != EffectsGroupTab.OFFICIAL && selectedSubTab !in setOf("trending", "imported", "recent")) {
                                        selectedSubTab = "trending"
                                    }
                                    showAdjustBar = false
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("effects_group_${tab.name.lowercase()}")
                        ) {
                            Text(
                                text = if (isEnglish) tab.en else tab.ar,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) Color.White else ShamSilverMuted,
                                maxLines = 1
                            )
                            Spacer(Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (active) 18.dp else 0.dp)
                                    .height(2.dp)
                                    .clip(CircleShape)
                                    .background(StudioThemeTokens.BrandGradient)
                            )
                        }
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("effects_confirm_btn")) {
                    Icon(Icons.Outlined.Check, contentDescription = if (isEnglish) "Done" else "تأكيد", tint = StudioThemeTokens.AccentPrimary, modifier = Modifier.size(22.dp))
                }
            }

            if (replaceLayerId != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioThemeTokens.CyanNeon.copy(alpha = 0.14f))
                        .padding(vertical = 3.dp)
                ) {
                    Text(
                        text = if (isEnglish) "Replace Mode — tap any effect to swap in place" else "وضع الاستبدال — اضغط على أي تأثير لاستبداله بنفس التوقيت",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = StudioThemeTokens.CyanNeon
                    )
                }
            }

            // 2. Always-visible compact dark pill search + quick icon triggers
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(StudioThemeTokens.TileBg)
                        .border(1.dp, StudioThemeTokens.DividerSubtle, RoundedCornerShape(18.dp))
                        .padding(horizontal = 10.dp)
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = ShamSilverMuted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = if (isEnglish) "Search effects & filters…" else "ابحث عن تأثير أو فلتر…",
                                fontSize = 12.sp,
                                color = ShamSilverMuted,
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                if (it.isNotBlank() && groupTab == EffectsGroupTab.OFFICIAL) {
                                    groupTab = EffectsGroupTab.VIDEO
                                }
                            },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
                            cursorBrush = SolidColor(StudioThemeTokens.AccentPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("effects_search_input")
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = if (isEnglish) "Clear" else "مسح",
                            tint = ShamSilverMuted,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { searchQuery = "" }
                        )
                    }
                }
                IconButton(
                    onClick = {
                        groupTab = EffectsGroupTab.VIDEO
                        selectedSubTab = if (selectedSubTab == "fav") "trending" else "fav"
                    },
                    modifier = Modifier.testTag("effect_cat_favorites")
                ) {
                    Icon(
                        imageVector = if (selectedSubTab == "fav") Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (isEnglish) "Favorites" else "المفضلة",
                        tint = if (selectedSubTab == "fav") Color(0xFFEC4899) else ShamSilverMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = {
                        groupTab = EffectsGroupTab.VIDEO
                        selectedSubTab = if (selectedSubTab == "templates") "trending" else "templates"
                    },
                    modifier = Modifier.testTag("effect_cat_templates")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Bookmarks,
                        contentDescription = if (isEnglish) "Saved Presets" else "القوالب المحفوظة",
                        tint = if (selectedSubTab == "templates") StudioThemeTokens.AccentSecondarySoft else ShamSilverMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = { showAiBar = !showAiBar },
                    modifier = Modifier.testTag("effects_toggle_ai_btn")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = if (isEnglish) "AI Effect" else "توليد تأثير بالذكاء",
                        tint = if (showAiBar) StudioThemeTokens.AccentPrimary else ShamSilverMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            // Collapsible AI Effect Generator row
            AnimatedVisibility(visible = showAiBar, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    OutlinedTextField(
                        value = aiPrompt,
                        onValueChange = { aiPrompt = it },
                        placeholder = { Text(if (isEnglish) "Describe custom effect…" else "صف تأثيراً جديداً بالذكاء…", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("effects_ai_prompt_input")
                    )
                    Button(
                        onClick = {
                            val p = aiPrompt.trim()
                            if (p.isNotEmpty()) {
                                onGenerateAiEffect(p)
                                aiPrompt = ""
                                groupTab = EffectsGroupTab.VIDEO
                                selectedSubTab = "imported"
                            }
                        },
                        enabled = !isAiBusy && aiPrompt.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = StudioThemeTokens.AccentPrimary, contentColor = ShamObsidian),
                        modifier = Modifier.testTag("effect_ai_generate_btn")
                    ) {
                        if (isAiBusy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = ShamObsidian)
                        else Text(if (isEnglish) "Create" else "توليد", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (groupTab == EffectsGroupTab.OFFICIAL) {
                EffectsOfficialPacksPane(
                    officialPacks = officialPacks,
                    onlyOfficialMode = onlyOfficialMode,
                    downloadedPackKeys = downloadedPackKeys,
                    downloadingPackKey = downloadingPackKey,
                    onToggleOnlyOfficialMode = onToggleOnlyOfficialMode,
                    onPickOfficialZip = { zipPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                    onPickSingleAsset = { assetPicker.launch(arrayOf("*/*")) },
                    onDeleteOfficialPack = onDeleteOfficialPack,
                    onDownloadCategoryPack = onDownloadCategoryPack,
                    isEnglish = isEnglish
                )
            } else {
                // 3. Minimal horizontal underline category strip (CapCut style)
                val subTabs = remember(groupCategories, isEnglish) {
                    buildList {
                        add("trending" to if (isEnglish) "Trending" else "الرائج")
                        add("imported" to if (isEnglish) "Imported" else "المستوردة")
                        add("recent" to if (isEnglish) "Recent" else "الأخيرة")
                        groupCategories.forEach { cat ->
                            add(cat.key to if (isEnglish) cat.englishTitle else cat.arabicTitle)
                        }
                    }
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(subTabs, key = { it.first }) { (key, label) ->
                        val active = selectedSubTab == key
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { selectedSubTab = key }
                                .padding(vertical = 6.dp)
                                .testTag("effect_cat_$key")
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) Color.White else ShamSilverMuted,
                                maxLines = 1
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (active) 22.dp else 0.dp)
                                    .height(2.5.dp)
                                    .clip(CircleShape)
                                    .background(StudioThemeTokens.BrandGradient)
                            )
                        }
                    }
                }
                HorizontalDivider(color = StudioThemeTokens.DividerSubtle.copy(alpha = 0.6f))

                // 4. Inline Adjust bar (on 2nd tap of active tile)
                AnimatedVisibility(
                    visible = showAdjustBar && selectedPreset != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    selectedPreset?.let { preset ->
                        val matchingLayer = activeEffectLayer?.takeIf { it.presetId == preset.id }
                        EffectsInlineAdjustBar(
                            preset = preset,
                            intensity = tweakIntensity,
                            speed = tweakSpeed,
                            durationMs = tweakDurationMs,
                            tintHex = tweakColorHex,
                            isFavorite = preset.id in favoriteIds,
                            isDownloaded = preset.id in downloadedIds,
                            canDeleteActiveLayer = matchingLayer != null,
                            onIntensityChange = {
                                tweakIntensity = it
                                pushLiveTweaks(it, tweakSpeed, tweakDurationMs, tweakColorHex)
                            },
                            onSpeedChange = {
                                tweakSpeed = it
                                pushLiveTweaks(tweakIntensity, it, tweakDurationMs, tweakColorHex)
                            },
                            onDurationChange = {
                                tweakDurationMs = it
                                pushLiveTweaks(tweakIntensity, tweakSpeed, it, tweakColorHex)
                            },
                            onTintChange = {
                                tweakColorHex = it
                                pushLiveTweaks(tweakIntensity, tweakSpeed, tweakDurationMs, it)
                            },
                            onToggleFavorite = { onToggleFavorite(preset.id) },
                            onDownloadOffline = { onDownloadOffline(preset) },
                            onDeleteActiveLayer = {
                                matchingLayer?.let { onDeleteActiveLayer(it.id) }
                                showAdjustBar = false
                                selectedPreset = null
                            },
                            onConfirm = {
                                val tweaks = EffectTweakParams(
                                    intensity = tweakIntensity,
                                    speed = tweakSpeed,
                                    tintColorHex = tweakColorHex,
                                    durationMs = tweakDurationMs
                                )
                                if (matchingLayer == null) {
                                    if (replaceLayerId != null) onReplaceEffect(replaceLayerId, preset, tweaks)
                                    else onApplyEffect(preset, tweaks)
                                }
                                showAdjustBar = false
                            },
                            isEnglish = isEnglish
                        )
                    }
                }

                // 5. Templates list OR 4-column CapCut animated tile grid
                if (selectedSubTab == "templates") {
                    if (chainTemplates.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (isEnglish) "No saved effect presets yet." else "لا توجد قوالب تأثيرات محفوظة بعد.",
                                fontSize = 12.sp,
                                color = ShamSilverMuted
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(chainTemplates, key = { it.id }) { tpl ->
                                Surface(color = StudioThemeTokens.TileBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                                        Column(Modifier.weight(1f)) {
                                            Text(tpl.titleAr, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                            Text("${tpl.layers.size} ${if (isEnglish) "layers" else "طبقات"}", fontSize = 10.sp, color = ShamSilverMuted)
                                        }
                                        OutlinedButton(onClick = { onApplyChainTemplate(tpl); onDismiss() }) {
                                            Text(if (isEnglish) "Apply" else "تطبيق", fontSize = 11.sp)
                                        }
                                        IconButton(onClick = { onDeleteChainTemplate(tpl.id) }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = StudioThemeTokens.Danger, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (filteredPresets.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (onlyOfficialMode) {
                                    if (isEnglish) "No imported official effects match. Import a .zip pack or disable Official-Only mode."
                                    else "لا توجد تأثيرات رسمية مستوردة مطابقة. استورد حزمة رسمية (.zip) أو أوقف وضع الحزم الرسمية فقط."
                                } else {
                                    if (isEnglish) "No matching effects found." else "لا توجد تأثيرات مطابقة للبحث."
                                },
                                fontSize = 12.sp,
                                color = ShamSilverMuted,
                                textAlign = TextAlign.Center
                            )
                            if (onlyOfficialMode) {
                                OutlinedButton(onClick = { groupTab = EffectsGroupTab.OFFICIAL }) {
                                    Text(if (isEnglish) "Open Official Packs" else "فتح الحزم الرسمية", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                } else {
                    val displayed = remember(filteredPresets, visibleLimit) { filteredPresets.take(visibleLimit) }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(displayed, key = { it.id }) { preset ->
                            val isSelected = selectedPreset?.id == preset.id ||
                                (selectedPreset == null && activeEffectLayer?.presetId == preset.id)
                            val isFav = preset.id in favoriteIds
                            val isDownloaded = preset.id in downloadedIds
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (selectedPreset?.id == preset.id) {
                                            showAdjustBar = !showAdjustBar
                                        } else {
                                            selectedPreset = preset
                                            tweakIntensity = preset.defaultTweaks.intensity
                                            tweakSpeed = preset.defaultTweaks.speed
                                            tweakDurationMs = preset.defaultTweaks.durationMs
                                            tweakColorHex = preset.defaultTweaks.tintColorHex
                                            showAdjustBar = false
                                            if (replaceLayerId != null) {
                                                onReplaceEffect(replaceLayerId, preset, preset.defaultTweaks)
                                            } else {
                                                onApplyEffect(preset, preset.defaultTweaks)
                                            }
                                        }
                                    }
                                    .testTag("effect_quick_apply_${preset.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .then(
                                            if (isSelected) {
                                                Modifier.border(2.dp, StudioThemeTokens.BrandGlowGradient, RoundedCornerShape(10.dp))
                                            } else {
                                                Modifier.border(0.8.dp, StudioThemeTokens.DividerSubtle, RoundedCornerShape(10.dp))
                                            }
                                        )
                                ) {
                                    EffectAnimatedThumbnail(
                                        preset = preset,
                                        phase = animPhase,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    // Corner badge
                                    when {
                                        preset.isOfficialImported -> {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(3.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(StudioThemeTokens.CyanNeon.copy(alpha = 0.9f))
                                                    .padding(horizontal = 3.dp, vertical = 1.dp)
                                            ) {
                                                Text(if (isEnglish) "OFF" else "رسمي", fontSize = 7.sp, fontWeight = FontWeight.ExtraBold, color = ShamObsidian)
                                            }
                                        }
                                        preset.isCustom -> {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(3.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(StudioThemeTokens.AccentSecondary.copy(alpha = 0.9f))
                                                    .padding(horizontal = 3.dp, vertical = 1.dp)
                                            ) {
                                                Text("AI", fontSize = 7.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                            }
                                        }
                                    }
                                    if (isFav) {
                                        Icon(
                                            imageVector = Icons.Outlined.Favorite,
                                            contentDescription = null,
                                            tint = Color(0xFFEC4899),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(3.dp)
                                                .size(12.dp)
                                        )
                                    } else if (!isDownloaded) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.65f))
                                        )
                                    }
                                    if (isSelected) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.45f))
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(Icons.Outlined.Tune, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                                Text(if (isEnglish) "Adjust" else "ضبط", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = preset.titleAr,
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) StudioThemeTokens.AccentPrimaryBright else ShamSilverBright,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        if (filteredPresets.size > visibleLimit) {
                            item(span = { GridItemSpan(4) }) {
                                Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                                    OutlinedButton(onClick = { visibleLimit += 48 }) {
                                        Text(
                                            text = if (isEnglish) "Show More (${filteredPresets.size - visibleLimit})" else "عرض المزيد (${filteredPresets.size - visibleLimit})",
                                            fontSize = 11.sp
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
