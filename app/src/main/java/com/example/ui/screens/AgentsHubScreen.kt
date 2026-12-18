package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ScreenShare
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.ShamModelTier
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamGlowIconBox
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamWarning
import com.example.viewmodel.MainAppViewModel

data class AgentFeatureItem(
    val route: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val testTag: String,
    val requiresSignIn: Boolean = true
)

@Composable
fun AgentsHubScreen(
    viewModel: MainAppViewModel,
    isAdmin: Boolean = false,
    onNavigate: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    pendingLoginRequestsCount: Int = 0
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedTier = ShamModelTier.fromKey(settings.selectedModelKey)
    val isGuest = viewModel.isGuestMode

    BackHandler(onBack = onBack)

    val agentsList = remember(settings.merchantModeEnabled, isAdmin) {
        buildList {
            add(AgentFeatureItem("sham_command", "Sham Command", "تخطيط وتنفيذ المهام متعددة الخطوات", Icons.Outlined.Terminal, "agent_command", true))
            add(AgentFeatureItem("voice", "المحادثة الصوتية", "تحدث مباشرة باللهجة السورية والعربية", Icons.Outlined.Mic, "agent_voice", true))
            add(AgentFeatureItem("browser_search", "البحث الذكي", "بحث ويب مباشر مع ذكر المصادر", Icons.Outlined.Search, "agent_search", true))
            add(AgentFeatureItem("browser", "المتصفح الذكي", "تصفح المواقع وتلخيص صفحاتها", Icons.Outlined.Public, "agent_browser", true))
            add(AgentFeatureItem("maps", "خرائط شام والملاحة", "بحث الأماكن، المسارات، ومشاركة المواقع", Icons.Outlined.Map, "agent_maps", false))
            add(AgentFeatureItem("media_studio", "الصور والفيديو", "توليد وتعديل الصور واستوديو الوسائط", Icons.Outlined.PhotoLibrary, "agent_media", true))
            add(AgentFeatureItem("video_editor", "محرر الفيديو والمونتاج", "خط زمني متعدد، مؤثرات، مونتاج AI، وتصدير MP4", Icons.Outlined.MovieCreation, "agent_video_editor", true))
            add(AgentFeatureItem("vision", "مشاركة الشاشة", "تحليل محتوى الشاشة وشرح الخطوات", Icons.AutoMirrored.Outlined.ScreenShare, "agent_vision", true))
            add(AgentFeatureItem("coding_lab", "استوديو البرمجة", "بناء التطبيقات والمواقع بالمحادثة والمعاينة الحية وAPK", Icons.Outlined.Code, "agent_coding", true))
            add(AgentFeatureItem("files", "إدارة الملفات", "قراءة وتحليل المستندات وملفات PDF", Icons.Outlined.FolderOpen, "agent_files", true))
            add(AgentFeatureItem("phone_control", "إدارة الهاتف", "أدوات المساعد السريعة وإدارة الجهاز", Icons.Outlined.PhoneAndroid, "agent_phone", true))
            add(AgentFeatureItem("daily_tools", "الأدوات اليومية", "الملاحظات، التذكيرات، المصاريف، الحافظة", Icons.Outlined.Build, "agent_daily", true))
            add(AgentFeatureItem("social_feed", "الشبكة الاجتماعية", "منشورات، متابعة، تعليقات، إشعارات، وتوثيق", Icons.Outlined.DynamicFeed, "agent_social_feed", true))
            add(AgentFeatureItem("smart_storage", "التخزين الذكي", "الضغط، التحميل عند الطلب، وسقف 800 م.ب", Icons.Outlined.Storage, "agent_smart_storage", false))
            add(AgentFeatureItem("sham_chat", "Sham Chat", "مراسلة فورية، مجموعات، وحالات 24 ساعة", Icons.Outlined.Forum, "agent_sham_chat", true))
            add(AgentFeatureItem("social_hub", "Sham Social Manager", "إدارة وربط 10 منصات اجتماعية وبريدية", Icons.Outlined.Hub, "agent_social", true))
            if (settings.merchantModeEnabled) {
                add(AgentFeatureItem("merchant", "وضع التجار", "المبيعات والفواتير والمخزون والديون", Icons.Outlined.Storefront, "agent_merchant", true))
            }
            if (isAdmin) {
                add(AgentFeatureItem("admin_panel", "لوحة المالك والإدارة", "إدارة الحسابات، التوثيق، المشرفين، والمزايا", Icons.Outlined.AdminPanelSettings, "agent_admin", true))
            }
            add(AgentFeatureItem("library", "المكتبة", "استعراض والبحث في المحادثات المحفوظة", Icons.Outlined.BookmarkBorder, "agent_library", false))
            add(AgentFeatureItem("support_center", "الدعم والبلاغات", "تذاكر الدعم، واتساب، QR، وإرسال البلاغات", Icons.Outlined.SupportAgent, "agent_support", true))
            add(AgentFeatureItem("settings", "الإعدادات والدعم", "تخصيص التطبيق، النسخ الاحتياطي، الدعم", Icons.Outlined.Settings, "agent_settings", false))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("agents_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = "الوكلاء والمزايا",
                    style = MaterialTheme.typography.titleLarge,
                    color = ShamSilverBright
                )
                Text(
                    text = "النموذج النشط: ${selectedTier.displayName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamEmerald
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 152.dp),
            contentPadding = PaddingValues(bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("agents_grid")
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ShamGlassCard(
                    onClick = { onNavigate("sham_command") }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ShamGlowIconBox(
                            icon = Icons.Outlined.AutoAwesome,
                            contentDescription = "منظومة وكلاء شام",
                            boxSize = 46.dp,
                            iconTint = ShamEmerald
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "مركز وكلاء شام الذكي",
                                style = MaterialTheme.typography.titleMedium,
                                color = ShamSilverBright
                            )
                            Text(
                                text = "جميع الأدوات الذكية متاحة بالكامل في مكان واحد.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ShamSilverMuted
                            )
                        }
                    }
                }
            }

            items(agentsList, key = { it.route }) { item ->
                ShamGlassCard(
                    modifier = Modifier
                        .clickable { onNavigate(item.route) }
                        .testTag(item.testTag),
                    onClick = { onNavigate(item.route) }
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ShamGlowIconBox(
                                icon = item.icon,
                                contentDescription = item.title,
                                boxSize = 42.dp,
                                iconTint = ShamEmerald
                            )
                            if (item.route == "admin_panel" && pendingLoginRequestsCount > 0) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(ShamWarning.copy(alpha = 0.2f))
                                        .border(1.dp, ShamWarning, RoundedCornerShape(999.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                        .testTag("agent_admin_pending_badge")
                                ) {
                                    Text(
                                        text = pendingLoginRequestsCount.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ShamWarning,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = ShamSilverBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamBlue,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
