package com.example.ui.components.studio

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceDark
import com.example.ui.theme.StudioFontCatalog
import com.example.video.TextStyleTemplate
import com.example.video.TextTemplateCatalog
import com.example.video.TextTemplateCategory

private const val TPL_FAV_PREFS = "sham_text_template_favs"
private const val TPL_FAV_KEY = "fav_ids"

private fun loadFavTemplateIds(context: Context): Set<String> =
    context.applicationContext.getSharedPreferences(TPL_FAV_PREFS, Context.MODE_PRIVATE)
        .getStringSet(TPL_FAV_KEY, emptySet())?.toSet().orEmpty()

private fun toggleFavTemplateId(context: Context, id: String): Set<String> {
    val prefs = context.applicationContext.getSharedPreferences(TPL_FAV_PREFS, Context.MODE_PRIVATE)
    val next = loadFavTemplateIds(context).toMutableSet()
    if (!next.add(id)) next.remove(id)
    prefs.edit().putStringSet(TPL_FAV_KEY, next).apply()
    return next
}

/**
 * CapCut-style browsable Text Templates gallery (100 editable templates across 20 categories).
 * Every tile previews using the real Compose [TextStyleTemplate] font, shadow, stroke/bg colors.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioTextTemplatesSheet(
    isEnglish: Boolean = false,
    onSelectTemplate: (TextStyleTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<TextTemplateCategory?>(null) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var favIds by remember { mutableStateOf(loadFavTemplateIds(context)) }

    val filtered = remember(query, selectedCategory, favoritesOnly, favIds) {
        val base = TextTemplateCatalog.search(query, if (favoritesOnly) null else selectedCategory)
        if (favoritesOnly) base.filter { it.id in favIds } else base
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ShamSurfaceDark,
        contentColor = ShamSilverBright,
        modifier = Modifier.testTag("studio_text_templates_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .padding(horizontal = 14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = if (isEnglish) "Text Templates (${TextTemplateCatalog.templates.size})" else "قوالب الكتابة (${TextTemplateCatalog.templates.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ShamEmerald
                    )
                    Text(
                        text = if (isEnglish) "20 categories • Real editable text" else "20 تصنيفاً • نصوص حقيقية قابلة للتعديل",
                        fontSize = 11.sp,
                        color = ShamSilverMuted
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = ShamSilverBright)
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(if (isEnglish) "Search templates…" else "ابحث في القوالب…") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = ShamSilverMuted) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("text_templates_search_input")
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(
                        selected = !favoritesOnly && selectedCategory == null,
                        onClick = { favoritesOnly = false; selectedCategory = null },
                        label = { Text(if (isEnglish) "All" else "الكل") }
                    )
                }
                item {
                    FilterChip(
                        selected = favoritesOnly,
                        onClick = { favoritesOnly = !favoritesOnly },
                        label = { Text(if (isEnglish) "★ Fav (${favIds.size})" else "★ المفضلة (${favIds.size})") }
                    )
                }
                items(TextTemplateCategory.entries, key = { it.key }) { cat ->
                    FilterChip(
                        selected = !favoritesOnly && selectedCategory == cat,
                        onClick = { favoritesOnly = false; selectedCategory = cat },
                        label = { Text(cat.label(isEnglish)) },
                        modifier = Modifier.testTag("text_tpl_cat_${cat.key}")
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        if (isEnglish) "No templates match your search." else "لا توجد قوالب مطابقة للبحث.",
                        color = ShamSilverMuted
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 148.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f)
                ) {
                    items(filtered, key = { it.id }) { tpl ->
                        val isFav = tpl.id in favIds
                        val family = remember(tpl.fontKey) { StudioFontCatalog.resolveComposeFontFamily(tpl.fontKey) }
                        val sample = if (isEnglish) tpl.sampleTextEn else tpl.sampleTextAr
                        val bgAlpha = ((tpl.bgColorHex ushr 24) and 0xFFL).toInt()
                        Surface(
                            color = ShamObsidian,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ShamEmerald.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectTemplate(tpl); onDismiss() }
                                .testTag("text_tpl_card_${tpl.id}")
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(74.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF0A0F14))
                                        .padding(6.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .then(
                                                if (bgAlpha > 10) {
                                                    Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color(tpl.bgColorHex))
                                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                                } else Modifier
                                            )
                                    ) {
                                        Text(
                                            text = sample,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                            style = TextStyle(
                                                fontFamily = family,
                                                fontWeight = if (tpl.isBold) FontWeight.Bold else FontWeight.Normal,
                                                fontSize = 15.sp,
                                                color = Color(tpl.textColorHex),
                                                letterSpacing = (tpl.letterSpacing * 4f).sp,
                                                shadow = if (tpl.shadowRadius > 0.5f) Shadow(
                                                    color = Color(tpl.shadowColorHex),
                                                    offset = Offset(1.5f, 2f),
                                                    blurRadius = tpl.shadowRadius.coerceAtMost(18f)
                                                ) else null
                                            )
                                        )
                                    }
                                    IconButton(
                                        onClick = { favIds = toggleFavTemplateId(context, tpl.id) },
                                        modifier = Modifier.align(Alignment.TopEnd)
                                    ) {
                                        Icon(
                                            imageVector = if (isFav) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                                            contentDescription = if (isEnglish) "Favorite" else "مفضلة",
                                            tint = if (isFav) ShamEmerald else ShamSilverMuted.copy(alpha = 0.65f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (isEnglish) tpl.nameEn else tpl.nameAr,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ShamSilverBright,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (tpl.isBeatSynced) {
                                        Spacer(Modifier.width(4.dp))
                                        Text("♪", fontSize = 11.sp, color = ShamEmerald, fontWeight = FontWeight.Bold)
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
