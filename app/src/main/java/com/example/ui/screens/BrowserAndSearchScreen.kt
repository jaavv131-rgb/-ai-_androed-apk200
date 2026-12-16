package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.ShamGlassCard
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceElevated
import com.example.viewmodel.ToolsWorkspaceViewModel

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserAndSearchScreen(
    viewModel: ToolsWorkspaceViewModel,
    initialSearchTab: Boolean = false,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeTabIdx by viewModel.activeTabIndex.collectAsStateWithLifecycle()
    val searchResults by viewModel.webSearchResults.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val pageSummary by viewModel.pageAiSummary.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBrowserBusy.collectAsStateWithLifecycle()
    val statusMsg by viewModel.browserStatus.collectAsStateWithLifecycle()

    val currentTab = tabs.getOrNull(activeTabIdx) ?: tabs.first()
    var subMode by remember { mutableIntStateOf(if (initialSearchTab) 1 else 0) } // 0=Browser, 1=Search, 2=Bookmarks, 3=History
    var addressInput by remember(currentTab.url) { mutableStateOf(currentTab.url) }
    var searchInput by remember { mutableStateOf("") }
    var pageQuestion by remember { mutableStateOf("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 800.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            Text("متصفح وبحث شام AI", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright, modifier = Modifier.weight(1f))
            IconButton(onClick = { viewModel.addBookmark(currentTab.title, currentTab.url) }) {
                Icon(Icons.Outlined.BookmarkAdd, contentDescription = "إضافة للمفضلة", tint = ShamEmerald)
            }
            IconButton(onClick = {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, currentTab.url)
                }
                context.startActivity(Intent.createChooser(share, "مشاركة الرابط"))
            }) {
                Icon(Icons.Outlined.Share, contentDescription = "مشاركة الرابط", tint = ShamEmerald)
            }
        }

        TabRow(selectedTabIndex = subMode) {
            Tab(selected = subMode == 0, onClick = { subMode = 0 }, text = { Text("المتصفح") })
            Tab(selected = subMode == 1, onClick = { subMode = 1 }, text = { Text("بحث ويب") })
            Tab(selected = subMode == 2, onClick = { subMode = 2 }, text = { Text("المفضلة") })
            Tab(selected = subMode == 3, onClick = { subMode = 3 }, text = { Text("السجل") })
        }

        when (subMode) {
            0 -> {
                // Tab Switcher
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(tabs) { index, tab ->
                        FilterChip(
                            selected = index == activeTabIdx,
                            onClick = { viewModel.selectTab(index) },
                            label = { Text(tab.title.take(16), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = if (tabs.size > 1) {
                                {
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = "إغلاق",
                                        modifier = Modifier.size(16.dp).clickable { viewModel.closeTab(index) }
                                    )
                                }
                            } else null
                        )
                    }
                    item {
                        IconButton(onClick = { viewModel.addTab() }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Outlined.Add, contentDescription = "تبويب جديد", tint = ShamEmerald)
                        }
                    }
                }

                // Address Bar + Navigation Controls
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)
                ) {
                    IconButton(onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = "للخلف", tint = ShamSilverBright)
                    }
                    IconButton(onClick = { if (webViewRef?.canGoForward() == true) webViewRef?.goForward() }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "للأمام", tint = ShamSilverBright)
                    }
                    IconButton(onClick = { webViewRef?.reload() }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "تحديث الصفحة", tint = ShamEmerald)
                    }
                    OutlinedTextField(
                        value = addressInput,
                        onValueChange = { addressInput = it },
                        singleLine = true,
                        placeholder = { Text("رابط موقع أو كلمة بحث…") },
                        modifier = Modifier.weight(1f).testTag("browser_url_input")
                    )
                    Button(
                        onClick = {
                            val input = addressInput.trim()
                            val url = if (input.contains(".") && !input.contains(" ")) {
                                if (input.startsWith("http")) input else "https://$input"
                            } else {
                                "https://duckduckgo.com/?q=${Uri.encode(input)}"
                            }
                            viewModel.updateActiveTab(input, url)
                            webViewRef?.loadUrl(url)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian)
                    ) { Text("فتح") }
                }

                // AI Summarize / Ask Bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    OutlinedTextField(
                        value = pageQuestion,
                        onValueChange = { pageQuestion = it },
                        singleLine = true,
                        placeholder = { Text("اسأل شام عن الصفحة المفتوحة…") },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { viewModel.summarizeOpenPage(currentTab.url, pageQuestion.takeIf { it.isNotBlank() }) },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamBlue)
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" تلخيص/سؤال")
                    }
                }

                if (pageSummary.isNotBlank()) {
                    ShamGlassCard(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                        Text(pageSummary, style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright)
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                                runCatching {
                                    val req = DownloadManager.Request(Uri.parse(url)).apply {
                                        setMimeType(mimetype)
                                        addRequestHeader("User-Agent", userAgent)
                                        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "sham_download_${System.currentTimeMillis()}")
                                    }
                                    val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                                    dm.enqueue(req)
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) {
                                        viewModel.updateActiveTab(view?.title ?: url, url)
                                    }
                                }
                            }
                            loadUrl(currentTab.url)
                            webViewRef = this
                        }
                    },
                    update = { wv ->
                        webViewRef = wv
                        if (wv.url != currentTab.url && currentTab.url.startsWith("http")) {
                            wv.loadUrl(currentTab.url)
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }

            1 -> {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = searchInput,
                            onValueChange = { searchInput = it },
                            placeholder = { Text("ابحث في الإنترنت عن أي موضوع…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("web_search_input")
                        )
                        Button(
                            onClick = { viewModel.searchInternet(searchInput) },
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian)
                        ) {
                            Icon(Icons.Outlined.Search, contentDescription = null)
                            Text(" بحث")
                        }
                    }
                    if (isBusy) CircularProgressIndicator(color = ShamEmerald)
                    statusMsg?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(searchResults) { res ->
                            ShamGlassCard(onClick = {
                                viewModel.addTab(res.url)
                                subMode = 0
                            }) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                                    if (!res.imageUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = res.imageUrl,
                                            contentDescription = res.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(72.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                                        val badgeColor = when (res.credibilityTier) {
                                            com.example.data.remote.SourceCredibilityTier.OFFICIAL_GOV_EDU,
                                            com.example.data.remote.SourceCredibilityTier.TECH_DOCS -> ShamEmerald
                                            com.example.data.remote.SourceCredibilityTier.ENCYCLOPEDIA,
                                            com.example.data.remote.SourceCredibilityTier.NEWS_MEDIA -> ShamBlue
                                            com.example.data.remote.SourceCredibilityTier.PUBLIC_SOCIAL -> MaterialTheme.colorScheme.error
                                            else -> ShamSilverMuted
                                        }
                                        val metaLine = buildString {
                                            append(res.credibilityTier.arabicBadge)
                                            if (res.domain.isNotBlank()) append(" • ${res.domain}")
                                            if (!res.publishedDate.isNullOrBlank()) append(" • ${res.publishedDate}")
                                        }
                                        Text(
                                            text = metaLine,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = badgeColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(res.title, style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                                        Text(res.url, style = MaterialTheme.typography.bodySmall, color = ShamBlue, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(res.snippet, style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (bookmarks.isEmpty()) {
                        item { Text("لا توجد مواقع مفضلة بعد.", color = ShamSilverMuted) }
                    }
                    items(bookmarks, key = { it.id }) { bm ->
                        ShamGlassCard(onClick = {
                            viewModel.addTab(bm.url)
                            subMode = 0
                        }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, tint = ShamEmerald)
                                Spacer(Modifier.size(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(bm.title, color = ShamSilverBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(bm.url, style = MaterialTheme.typography.bodySmall, color = ShamBlue, maxLines = 1)
                                }
                                IconButton(onClick = { viewModel.deleteBookmark(bm.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "حذف", tint = ShamSilverMuted)
                                }
                            }
                        }
                    }
                }
            }

            3 -> {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                    TextButton(onClick = { viewModel.clearHistory() }, modifier = Modifier.align(Alignment.End)) {
                        Text("مسح السجل")
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(history, key = { it.id }) { h ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ShamSurfaceElevated)
                                    .clickable {
                                        viewModel.addTab(h.url)
                                        subMode = 0
                                    }
                                    .padding(12.dp)
                            ) {
                                Icon(Icons.Outlined.History, contentDescription = null, tint = ShamEmerald)
                                Spacer(Modifier.size(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(h.title, color = ShamSilverBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(h.url, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
