package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddBusiness
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.ShamModelTier
import com.example.di.ShamContainer
import com.example.ui.components.ShamGlassCard
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamWarning
import com.example.viewmodel.ToolsWorkspaceViewModel
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MerchantModeScreen(
    viewModel: ToolsWorkspaceViewModel,
    container: ShamContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val products by viewModel.merchantProducts.collectAsStateWithLifecycle()
    val sales by viewModel.merchantSales.collectAsStateWithLifecycle()
    val debts by viewModel.merchantDebts.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()

    var tabIndex by remember { mutableIntStateOf(0) } // 0=POS, 1=Inventory, 2=Debts, 3=P&L Reports
    var barcodeFilter by remember { mutableStateOf("") }
    var posQty by remember { mutableStateOf("1") }
    var posCustomer by remember { mutableStateOf("زبون نقدي") }
    var posOnCredit by remember { mutableStateOf(false) }
    var posStatus by remember { mutableStateOf<String?>(null) }

    val barcodeCamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) {
            posStatus = "جارٍ قراءة رقم الباركود بالذكاء البصري…"
            scope.launch {
                container.aiRepository.generateSingleShot(
                    ShamModelTier.SHAM,
                    "اقرأ رقم الباركود أو اسم المنتج الموجود في هذه الصورة وأرجِع الرقم أو الاسم فقط:",
                    listOf(bmp)
                ).onSuccess { text ->
                    barcodeFilter = text.trim()
                    posStatus = "تم التقاط: $barcodeFilter"
                }.onFailure {
                    posStatus = it.localizedMessage
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("merchant_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            Text("Sham للتجار — إدارة المتجر والمحاسبة", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
        }

        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("الكاشير") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("المخزون") })
            Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("الديون") })
            Tab(selected = tabIndex == 3, onClick = { tabIndex = 3 }, text = { Text("الأرباح") })
        }

        when (tabIndex) {
            0 -> { // POS Cashier & Invoices
                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("نقطة البيع السريعة (POS)", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = barcodeFilter,
                                onValueChange = { barcodeFilter = it },
                                label = { Text("ابحث بالاسم أو الباركود") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { barcodeCamera.launch(null) }) {
                                Icon(Icons.Outlined.QrCodeScanner, contentDescription = "مسح الباركود", tint = ShamEmerald)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = posQty, onValueChange = { posQty = it.filter(Char::isDigit) }, label = { Text("الكمية") }, modifier = Modifier.width(96.dp))
                            OutlinedTextField(value = posCustomer, onValueChange = { posCustomer = it }, label = { Text("اسم الزبون") }, modifier = Modifier.weight(1f))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("بيع بالدين (آجل)", style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright)
                            Switch(checked = posOnCredit, onCheckedChange = { posOnCredit = it })
                        }
                        posStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ShamBlue) }
                    }
                }

                val filtered = products.filter {
                    barcodeFilter.isBlank() ||
                        it.name.contains(barcodeFilter, ignoreCase = true) ||
                        it.barcode.contains(barcodeFilter, ignoreCase = true)
                }
                if (filtered.isEmpty()) {
                    Text("لا توجد منتجات مطابقة. أضف منتجات من تبويب المخزون.", color = ShamSilverMuted)
                }
                filtered.forEach { prod ->
                    ShamGlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(prod.name, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                                Text("السعر: ${prod.sellPrice} • المتوفر: ${prod.stockQuantity} • باركود: ${prod.barcode}", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                            }
                            Button(
                                onClick = {
                                    val q = posQty.toIntOrNull() ?: 1
                                    viewModel.recordMerchantSale(prod, q, posCustomer, posOnCredit)
                                    posStatus = "تم تسجيل فاتورة بيع لـ ${prod.name} (×$q)"
                                },
                                enabled = prod.stockQuantity > 0,
                                colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian)
                            ) {
                                Icon(Icons.Outlined.PointOfSale, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("بيع")
                            }
                        }
                    }
                }

                if (sales.isNotEmpty()) {
                    Text("آخر الفواتير (${sales.size})", style = MaterialTheme.typography.titleMedium, color = ShamBlue)
                    sales.take(8).forEach { s ->
                        ShamGlassCard {
                            Column {
                                Text("${s.invoiceNumber} — ${s.itemsSummary}", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                                Text("المبلغ: ${s.totalAmount} • الربح: ${s.profitAmount} • ${s.customerName}", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                            }
                        }
                    }
                }
            }

            1 -> { // Inventory
                var name by remember { mutableStateOf("") }
                var barcode by remember { mutableStateOf("") }
                var buy by remember { mutableStateOf("") }
                var sell by remember { mutableStateOf("") }
                var stock by remember { mutableStateOf("") }

                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("إضافة / تحديث صنف بالمخزون", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم المنتج") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = barcode, onValueChange = { barcode = it }, label = { Text("رقم الباركود") }, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = buy, onValueChange = { buy = it }, label = { Text("سعر الشراء") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = sell, onValueChange = { sell = it }, label = { Text("سعر البيع") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = stock, onValueChange = { stock = it.filter(Char::isDigit) }, label = { Text("الكمية") }, modifier = Modifier.width(92.dp))
                        }
                        Button(
                            onClick = {
                                viewModel.saveMerchantProduct(
                                    name = name,
                                    barcode = barcode,
                                    buyPrice = buy.toDoubleOrNull() ?: 0.0,
                                    sellPrice = sell.toDoubleOrNull() ?: 0.0,
                                    stock = stock.toIntOrNull() ?: 0,
                                    category = "عام"
                                )
                                name = ""
                                barcode = ""
                                buy = ""
                                sell = ""
                                stock = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.fillMaxWidth().testTag("merchant_add_product_button")
                        ) {
                            Icon(Icons.Outlined.AddBusiness, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("حفظ المنتج")
                        }
                    }
                }

                products.forEach { prod ->
                    ShamGlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(prod.name, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                                Text("شراء: ${prod.buyPrice} | بيع: ${prod.sellPrice} | الكمية: ${prod.stockQuantity}", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                            }
                            IconButton(onClick = { viewModel.deleteMerchantProduct(prod.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "حذف المنتج", tint = ShamSilverMuted)
                            }
                        }
                    }
                }
            }

            2 -> { // Debts & Suppliers
                var party by remember { mutableStateOf("") }
                var partyType by remember { mutableStateOf("customer") }
                var amount by remember { mutableStateOf("") }
                var phone by remember { mutableStateOf("") }
                var note by remember { mutableStateOf("") }

                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("إدارة الديون والموردين", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = partyType == "customer", onClick = { partyType = "customer" }, label = { Text("دين على زبون") })
                            FilterChip(selected = partyType == "supplier", onClick = { partyType = "supplier" }, label = { Text("مستحق لمورد") })
                        }
                        OutlinedTextField(value = party, onValueChange = { party = it }, label = { Text("الاسم") }, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("المبلغ") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("الهاتف") }, modifier = Modifier.weight(1f))
                        }
                        OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظة") }, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                viewModel.addMerchantDebt(party, partyType, amount.toDoubleOrNull() ?: 0.0, phone, note)
                                party = ""
                                amount = ""
                                phone = ""
                                note = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("تسجيل السجل") }
                    }
                }

                debts.forEach { d ->
                    ShamGlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { viewModel.toggleDebtSettled(d) }) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = "تسديد", tint = if (d.settled) ShamEmerald else ShamWarning)
                            }
                            Column(Modifier.weight(1f)) {
                                val kind = if (d.partyType == "supplier") "مورد" else "زبون"
                                Text("$kind: ${d.partyName} — ${d.amount}", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                                Text(if (d.settled) "مسدّد" else "غير مسدّد • ${d.note}", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                            }
                        }
                    }
                }
            }

            else -> { // Profit & Loss Reports + Export PDF/Excel
                var periodDays by remember { mutableIntStateOf(30) } // 1=Daily, 7=Weekly, 30=Monthly
                val cutoff = System.currentTimeMillis() - periodDays * 86_400_000L
                val periodSales = sales.filter { it.createdAt >= cutoff }
                val periodExpenses = expenses.filter { it.createdAt >= cutoff }
                val totalRevenue = periodSales.sumOf { it.totalAmount }
                val grossProfit = periodSales.sumOf { it.profitAmount }
                val totalExpenses = periodExpenses.sumOf { it.amount }
                val netProfit = grossProfit - totalExpenses
                val openCustomerDebts = debts.filter { !it.settled && it.partyType == "customer" }.sumOf { it.amount }

                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("تقارير الأرباح والخسائر", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = periodDays == 1, onClick = { periodDays = 1 }, label = { Text("يومي") })
                            FilterChip(selected = periodDays == 7, onClick = { periodDays = 7 }, label = { Text("أسبوعي") })
                            FilterChip(selected = periodDays == 30, onClick = { periodDays = 30 }, label = { Text("شهري") })
                        }
                        Text(String.format(Locale.US, "إجمالي المبيعات (%d فاتورة): %.2f", periodSales.size, totalRevenue), color = ShamSilverBright)
                        Text(String.format(Locale.US, "الربح الإجمالي: %.2f", grossProfit), color = ShamBlue)
                        Text(String.format(Locale.US, "المصاريف: %.2f", totalExpenses), color = ShamWarning)
                        Text(String.format(Locale.US, "صافي الربح: %.2f", netProfit), style = MaterialTheme.typography.titleLarge, color = ShamEmerald)
                        Text(String.format(Locale.US, "ديون الزبائن المفتوحة: %.2f", openCustomerDebts), style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)

                        val summaryContent = """
                            تقرير المبيعات والأرباح (${periodDays} يوم)
                            عدد الفواتير: ${periodSales.size}
                            إجمالي المبيعات: $totalRevenue
                            إجمالي الأرباح: $grossProfit
                            إجمالي المصاريف: $totalExpenses
                            صافي الربح: $netProfit
                            الديون المستحقة: $openCustomerDebts
                        """.trimIndent()

                        val tableRows = listOf(listOf("الفاتورة", "الأصناف", "الزبون", "المبلغ", "الربح")) +
                            periodSales.map { listOf(it.invoiceNumber, it.itemsSummary, it.customerName, "${it.totalAmount}", "${it.profitAmount}") }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { viewModel.exportTextDocument("تقرير_التاجر", summaryContent, "pdf") },
                                colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تصدير PDF")
                            }
                            OutlinedButton(
                                onClick = { viewModel.exportTextDocument("مبيعات_التاجر", summaryContent, "xlsx", tableRows) },
                                modifier = Modifier.weight(1f)
                            ) { Text("تصدير Excel") }
                        }
                    }
                }
            }
        }
    }
}
