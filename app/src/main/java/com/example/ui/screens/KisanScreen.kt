package com.example.ui.screens

import com.example.ui.L
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FarmerDirectory
import com.example.data.FarmerPayments
import com.example.data.WorkEntryEntity
import com.example.data.isOldDue
import com.example.data.DailyLedger
import com.example.data.quantityLabel
import com.example.data.rateUnit
import com.example.data.isCountedTrolley
import com.example.data.isBigha
import com.example.data.WorkRates
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.HarvestYellow
import com.example.utils.PdfGenerator
import com.example.viewmodel.TractorViewModel
import java.text.SimpleDateFormat
import java.util.*

data class FarmerSummary(
    val farmerName: String,
    val village: String,
    val entries: List<WorkEntryEntity>,
    val totalMinutes: Int,
    val totalTrolleys: Long,
    val totalBigha: Double,
    val totalBill: Double,
    val totalPaid: Double,
    val totalBakaya: Double
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KisanScreen(viewModel: TractorViewModel) {
    val entries by viewModel.entries.collectAsState()
    var selectedFarmerName by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedFarmerVillage by rememberSaveable { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    fun clearFarmer() { selectedFarmerName=null; selectedFarmerVillage=null }

    val farmerMap = mutableMapOf<Pair<String, String>, MutableList<WorkEntryEntity>>()
    for (entry in entries) {
        val key = Pair(entry.farmerName.trim(), entry.village.trim())
        farmerMap.getOrPut(key) { mutableListOf() }.add(entry)
    }

    val allFarmerSummaries = farmerMap.map { (key, list) ->
        val totalMins = list.sumOf { it.durationMinutes }
        val bill = list.sumOf { it.totalBill }
        val paid = list.sumOf { it.paidAmount }
        FarmerSummary(
            farmerName = key.first,
            village = key.second,
            entries = list,
            totalMinutes = totalMins,
            totalTrolleys = list.sumOf { it.trolleyCount.toLong() },
            totalBigha = list.sumOf { it.areaBigha },
            totalBill = bill,
            totalPaid = paid,
            totalBakaya = bill - paid
        )
    }.sortedByDescending { it.totalBakaya }
    val farmerSummaries = allFarmerSummaries.filter {
        it.farmerName.contains(searchQuery, ignoreCase = true) ||
                it.village.contains(searchQuery, ignoreCase = true)
    }

    val activeFarmerSummary = allFarmerSummaries.find { it.farmerName == selectedFarmerName && it.village == selectedFarmerVillage }

    if (activeFarmerSummary != null) {
        FarmerKhataDetailScreen(
            summary = activeFarmerSummary,
            viewModel = viewModel,
            onBack = { clearFarmer() }
        )
    } else {
        Scaffold(
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(L("Kisan Khata (Farmer Ledgers)"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(L("Kisan ya Gaon khojo...")) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Default.Clear, contentDescription = null) }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        ) { paddingVals ->
            if (farmerSummaries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingVals),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(64.dp), tint = Color.Gray)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(L("Koi Kisan Khata nahi hai"), color = Color.Gray, fontSize = 16.sp)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingVals),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(farmerSummaries) { summary ->
                        FarmerSummaryCard(
                            summary = summary,
                            viewModel = viewModel,
                            onClick = { selectedFarmerName=summary.farmerName; selectedFarmerVillage=summary.village }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FarmerSummaryCard(
    summary: FarmerSummary,
    viewModel: TractorViewModel,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val hours = summary.totalMinutes / 60
    val mins = summary.totalMinutes % 60

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = summary.farmerName, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(text = "Gaon: ${summary.village.ifEmpty { "N/A" }} • ${summary.entries.size} entries", fontSize = 12.sp, color = Color.Gray)
                }
                Badge(
                    containerColor = if (summary.totalBakaya > 0) Color(0xFFFEF2F2) else Color(0xFFF0FDF4)
                ) {
                    Text(
                        text = if (summary.totalBakaya > 0) "Bakaya: ₹${summary.totalBakaya}" else "Clear",
                        color = if (summary.totalBakaya > 0) Color(0xFFDC2626) else Color(0xFF16A34A),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Divider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(L("Total Time"), fontSize = 11.sp, color = Color.Gray)
                    Text("${hours}h ${mins}m", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    if (summary.totalBigha > 0) Text("${WorkRates.format(summary.totalBigha)} ${L("Bigha")}",fontSize=11.sp,fontWeight=FontWeight.SemiBold)
                    if (summary.totalTrolleys > 0) Text("${summary.totalTrolleys} trolley",fontSize=11.sp,fontWeight=FontWeight.SemiBold)
                }
                Column {
                    Text(L("Total Bill"), fontSize = 11.sp, color = Color.Gray)
                    Text("₹${summary.totalBill}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ForestGreen)
                }
                Column {
                    Text(L("Total Paid"), fontSize = 11.sp, color = Color.Gray)
                    Text("₹${summary.totalPaid}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                // Direct PDF Action Buttons in List
                Row {
                    IconButton(onClick = {
                        try {
                            val pdfFile = PdfGenerator.generateFarmerBillPdf(
                                context = context,
                                farmerName = summary.farmerName,
                                village = summary.village,
                                entries = summary.entries,
                                ownerName = viewModel.ownerName,
                                ownerPhone = viewModel.ownerPhone,
                                tractorNumber = viewModel.tractorNumber,
                                upiId = viewModel.upiId
                            )
                            if (pdfFile != null && pdfFile.exists()) {
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, "application/pdf")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
                                }
                                context.startActivity(intent)
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = "PDF", tint = Color.Red)
                    }

                    IconButton(onClick = {
                        try {
                            val pdfFile = PdfGenerator.generateFarmerBillPdf(
                                context = context,
                                farmerName = summary.farmerName,
                                village = summary.village,
                                entries = summary.entries,
                                ownerName = viewModel.ownerName,
                                ownerPhone = viewModel.ownerPhone,
                                tractorNumber = viewModel.tractorNumber,
                                upiId = viewModel.upiId
                            )
                            if (pdfFile != null && pdfFile.exists()) {
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/pdf"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                val chooser = Intent.createChooser(intent, "Share PDF Bill").apply {
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(chooser)
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Share, contentDescription = "Share PDF", tint = ForestGreen)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FarmerKhataDetailScreen(
    summary: FarmerSummary,
    viewModel: TractorViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val contact = FarmerDirectory.contactFor(summary.entries)
    var showAddHisab by rememberSaveable { mutableStateOf(false) }
    var showPayment by rememberSaveable { mutableStateOf(false) }
    var editingWorkId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingReceipt by remember { mutableStateOf<FarmerPayments.Receipt?>(null) }
    var deletingReceipt by remember { mutableStateOf<FarmerPayments.Receipt?>(null) }
    var deletingWork by remember { mutableStateOf<WorkEntryEntity?>(null) }
    var deletingFarmer by remember { mutableStateOf(false) }
    val histories by viewModel.histories.collectAsState()
    val pendingIds by viewModel.pendingIds.collectAsState()
    val pendingPayments by viewModel.farmerPaymentPending.collectAsState()
    val waitingPayment=(summary.farmerName to summary.village) in pendingPayments
    val pendingHisab=summary.entries.any { it.id in pendingIds }
    val due=FarmerPayments.due(summary.entries) ?: 0L
    val receipts=remember(summary.entries,histories){FarmerPayments.receipts(summary.entries,histories)}
    val oldPaid=summary.totalPaid-receipts.sumOf { it.amount }
    BackHandler(enabled = !showAddHisab && !showPayment && editingWorkId==null && editingReceipt==null, onBack = onBack)
    val hours = summary.totalMinutes / 60
    val mins = summary.totalMinutes % 60
    val workBreakdown = summary.entries.groupBy { it.workType }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(summary.farmerName, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        try {
                            val pdfFile = PdfGenerator.generateFarmerBillPdf(
                                context = context,
                                farmerName = summary.farmerName,
                                village = summary.village,
                                entries = summary.entries,
                                ownerName = viewModel.ownerName,
                                ownerPhone = viewModel.ownerPhone,
                                tractorNumber = viewModel.tractorNumber,
                                upiId = viewModel.upiId
                            )
                            if (pdfFile != null && pdfFile.exists()) {
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, "application/pdf")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
                                }
                                context.startActivity(intent)
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Download PDF", tint = Color.Red)
                    }

                    IconButton(onClick = {
                        try {
                            val pdfFile = PdfGenerator.generateFarmerBillPdf(
                                context = context,
                                farmerName = summary.farmerName,
                                village = summary.village,
                                entries = summary.entries,
                                ownerName = viewModel.ownerName,
                                ownerPhone = viewModel.ownerPhone,
                                tractorNumber = viewModel.tractorNumber,
                                upiId = viewModel.upiId
                            )
                            if (pdfFile != null && pdfFile.exists()) {
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/pdf"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                val chooser = Intent.createChooser(intent, "Share PDF Bill").apply {
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(chooser)
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Share PDF", tint = ForestGreen)
                    }
                }
            )
        }
    ) { paddingVals ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingVals),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(L("Ledger Summary"), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ForestGreen)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("${L("Village")}: ${summary.village.ifEmpty { "N/A" }}", fontSize = 13.sp)
                        Text("${L("Mobile number")}: ${contact?.mobile?.ifBlank { "N/A" } ?: "N/A"}", fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${L("Total Time")}: ${hours}h ${mins}m", fontWeight = FontWeight.SemiBold)
                            Text("${L("Total Bill")}: ₹${summary.totalBill}", fontWeight = FontWeight.Bold, color = ForestGreen)
                        }
                        if (summary.totalBigha>0) Text("${L("Total Bigha")}: ${WorkRates.format(summary.totalBigha)}",fontWeight=FontWeight.SemiBold)
                        if (summary.totalTrolleys>0) Text("Total Trolley: ${summary.totalTrolleys}",fontWeight=FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${L("Paid")}: ₹${summary.totalPaid}", color = Color(0xFF16A34A))
                            Text("${L("Bakaya")}: ₹${summary.totalBakaya}", color = if (summary.totalBakaya > 0) Color(0xFFDC2626) else ForestGreen, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = { showAddHisab=true },
                    enabled = contact != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min=50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen)
                ) {
                    Icon(Icons.Default.Add,null)
                    Spacer(Modifier.width(8.dp))
                    Text(L("इस किसान का नया हिसाब जोड़ें"),fontWeight=FontWeight.Bold)
                }
            }

            item {
                Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Button(
                        onClick = { showPayment=true },
                        enabled = due>0 && !pendingHisab && !waitingPayment,
                        modifier = Modifier.fillMaxWidth().heightIn(min=50.dp)
                    ) {
                        Icon(Icons.Default.Payments,null)
                        Spacer(Modifier.width(8.dp))
                        Text(L("पैसा जमा करें"),fontWeight=FontWeight.Bold)
                    }
                    if(pendingHisab) Text("नया हिसाब sync होने के बाद भुगतान जोड़ें।",style=MaterialTheme.typography.bodySmall)
                    else if(waitingPayment) Text("भुगतान दर्ज हो रहा है…",style=MaterialTheme.typography.bodySmall)
                    else if(due==0L) Text("इस किसान का कोई बकाया नहीं है।",style=MaterialTheme.typography.bodySmall)
                }
            }

            item {
                Text(L("Payment History • मिला हुआ पैसा"),fontWeight=FontWeight.Bold,fontSize=16.sp)
            }
            items(receipts,key={ "receipt:" + it.key }) { receipt ->
                FarmerReceiptCard(receipt,onEdit={ editingReceipt=receipt },editEnabled=!pendingHisab && !waitingPayment,onDelete={deletingReceipt=receipt})
            }
            if(kotlin.math.abs(oldPaid)>0.005) item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(FarmerPayments.money(oldPaid) + " • पुराना भुगतान",fontWeight=FontWeight.Bold)
                        Text("तारीख और माध्यम उपलब्ध नहीं",style=MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if(receipts.isEmpty() && kotlin.math.abs(oldPaid)<=0.005) item { Text("अभी कोई भुगतान दर्ज नहीं है।",style=MaterialTheme.typography.bodySmall) }

            item {
                Text(L("Work-wise Breakdown"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }

            items(workBreakdown.toList()) { (workType, list) ->
                val wMins = list.sumOf { it.durationMinutes }
                val wCount = list.sumOf { it.trolleyCount.toLong() }
                val wBill = list.sumOf { it.totalBill }
                val wBigha = list.sumOf { it.areaBigha }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(if(workType in WorkRates.entryTypes) L(workType) else workType, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            if(!WorkRates.isOldDue(workType)) Text(listOfNotNull(if(wCount>0) "$wCount trolley" else null,if(wBigha>0) "${WorkRates.format(wBigha)} bigha" else null,if(wMins>0 || wCount==0L && wBigha==0.0) "${wMins/60}h ${wMins%60}m" else null).joinToString(" • "), fontSize = 12.sp, color = Color.Gray)
                        }
                        Text("₹$wBill", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ForestGreen)
                    }
                }
            }

            item {
                Text(L("Chronological History"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }

            DailyLedger.group(summary.entries).forEach { day ->
                item(key="day:${day.date}") { DailyHisabHeader(day) }
                items(day.entries,key={ "work:${it.id}" }) { entry ->
                val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(entry.date))
                val eHours = entry.durationMinutes / 60
                val eMins = entry.durationMinutes % 60
                val eBakaya = entry.totalBill - entry.paidAmount

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if(entry.workType in WorkRates.entryTypes) L(entry.workType) else entry.workType, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(dateStr, fontSize = 12.sp, color = Color.Gray)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        if(!entry.isOldDue) Text("${if(entry.isCountedTrolley) "Count" else if(entry.isBigha) "Bigha" else "Time"}: ${entry.quantityLabel()} @ ₹${entry.ratePerHour}/${entry.rateUnit()}", fontSize = 12.sp)
                        FieldEvidenceSummary(entry.fieldPhoto,entry.fieldLocation)
                        SignatureSummary(entry)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Bill: ₹${entry.totalBill} | Paid: ₹${entry.paidAmount}", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text(if (eBakaya > 0) "Due: ₹$eBakaya" else "Paid", fontSize = 12.sp, color = if (eBakaya > 0) Color.Red else Color(0xFF16A34A), fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick={ editingWorkId=entry.id },
                            enabled=entry.id !in pendingIds && !waitingPayment,
                            modifier=Modifier.align(Alignment.End)
                        ) {
                            Icon(Icons.Default.Edit,null,Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(L("Edit entry"))
                        }
                        TextButton(onClick={deletingWork=entry},enabled=entry.id !in pendingIds && !waitingPayment,modifier=Modifier.align(Alignment.End)){
                            Icon(Icons.Default.Delete,null,Modifier.size(18.dp));Text(L("Delete"),color=MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            }
            item {
                OutlinedButton(onClick={deletingFarmer=true},enabled=!pendingHisab&&!waitingPayment,modifier=Modifier.fillMaxWidth()){
                    Icon(Icons.Default.Delete,null);Spacer(Modifier.width(6.dp));Text("पूरा किसान खाता हटाएँ",color=MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    deletingReceipt?.let{receipt->DeletePaymentDialog(receipt,viewModel){deletingReceipt=null}}
    deletingWork?.let{entry->AlertDialog(onDismissRequest={deletingWork=null},title={Text("हिसाब हटाएँ?")},text={Text("यह हिसाब और इससे जुड़ा भुगतान हटाए गए हिसाब में चले जाएँगे। वहाँ से बहाल कर सकते हैं।")},confirmButton={TextButton(onClick={viewModel.deleteEntry(entry);deletingWork=null}){Text(L("Delete"))}},dismissButton={TextButton(onClick={deletingWork=null}){Text(L("Cancel"))}})}
    if(deletingFarmer)AlertDialog(onDismissRequest={deletingFarmer=false},title={Text("पूरा किसान खाता हटाएँ?")},text={Text("${summary.farmerName} के ${summary.entries.size} हिसाब और उनसे जुड़े भुगतान हटाए गए हिसाब में चले जाएँगे। वहाँ से बहाल कर सकते हैं।")},confirmButton={TextButton(onClick={if(viewModel.deleteFarmer(summary.farmerName,summary.village)){deletingFarmer=false;onBack()}}){Text(L("Delete"))}},dismissButton={TextButton(onClick={deletingFarmer=false}){Text(L("Cancel"))}})
    if (showPayment) FarmerPaymentDialog(summary,viewModel,onDismiss={showPayment=false})
    editingReceipt?.let { receipt ->
        EditFarmerPaymentDialog(receipt,summary,viewModel,onDismiss={ editingReceipt=null })
    }
    summary.entries.firstOrNull { it.id==editingWorkId }?.let { entry ->
        key(entry.id) {
            AddEditWorkDialog(viewModel=viewModel,existingEntry=entry,onDismiss={editingWorkId=null})
        }
    }
    LaunchedEffect(editingWorkId,summary.entries) {
        if(editingWorkId!=null && summary.entries.none { it.id==editingWorkId }) editingWorkId=null
    }
    if (showAddHisab && contact != null) {
        AddEditWorkDialog(
            viewModel = viewModel,
            existingEntry = null,
            initialFarmer = contact,
            onDismiss = { showAddHisab=false }
        )
    }
}
