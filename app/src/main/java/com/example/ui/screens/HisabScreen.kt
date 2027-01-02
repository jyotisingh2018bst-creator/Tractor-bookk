package com.example.ui.screens

import com.example.ui.L
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FarmerContact
import com.example.data.WorkEntryEntity
import com.example.data.isOldDue
import com.example.data.DailyLedger
import com.example.data.FarmerPayments
import androidx.compose.foundation.horizontalScroll
import com.example.data.WorkRates
import com.example.data.HisabInput
import com.example.data.isCountedTrolley
import com.example.data.isBigha
import com.example.data.quantityLabel
import com.example.data.rateUnit
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.HarvestYellow
import com.example.viewmodel.TractorViewModel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HisabScreen(viewModel: TractorViewModel) {
    val context = LocalContext.current
    val entries by viewModel.entries.collectAsState()
    val pendingIds by viewModel.pendingIds.collectAsState()
    val histories by viewModel.histories.collectAsState()
    var ledgerPage by rememberSaveable { mutableStateOf("") }
    var historyId by rememberSaveable { mutableStateOf<Long?>(null) }
    if (ledgerPage == "payment") { PaymentHistoryScreen(viewModel,historyId){ledgerPage=""}; return }
    if (ledgerPage == "diesel") { DieselScreen(viewModel){ledgerPage=""}; return }

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val measurement by viewModel.measuredBigha.collectAsState()
    LaunchedEffect(measurement){if(measurement!=null){editingId=null;showAddDialog=true}}
    var deletingId by rememberSaveable{mutableStateOf<Long?>(null)}
    deletingId?.let{id->AlertDialog(onDismissRequest={deletingId=null},title={Text("हिसाब हटाएँ?")},text={Text("इसे Business Tools के हटाया गया हिसाब सेक्शन से वापस ला सकेंगे।")},confirmButton={TextButton(onClick={entries.firstOrNull{it.id==id}?.let(viewModel::deleteEntry);deletingId=null}){Text("हटाएँ")}},dismissButton={TextButton(onClick={deletingId=null}){Text("रद्द")}})}
    val editingEntry = entries.firstOrNull { it.id == editingId }
    var paymentEntryTarget by remember { mutableStateOf<WorkEntryEntity?>(null) }
    var whatsappShareTarget by remember { mutableStateOf<WorkEntryEntity?>(null) }

    val filteredEntries = entries.filter { entry ->
        val matchesSearch = entry.farmerName.contains(searchQuery, ignoreCase = true) ||
                entry.village.contains(searchQuery, ignoreCase = true) ||
                entry.workType.contains(searchQuery, ignoreCase = true) || SimpleDateFormat("dd/MM/yyyy",Locale.getDefault()).format(Date(entry.date)).contains(searchQuery) || (entry.isOldDue && "पुराना बकाया".contains(searchQuery,ignoreCase=true))

        val bakaya = entry.totalBill - entry.paidAmount
        val matchesFilter = when (selectedFilter) {
            "Bakaya" -> bakaya > 0
            "Poora" -> bakaya <= 0
            "Cash" -> histories[entry.id].orEmpty().any { it.mode == "Cash" }
            "UPI" -> histories[entry.id].orEmpty().any { it.mode == "UPI" }
            else -> true
        }
        matchesSearch && matchesFilter
    }

    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(L("Hisab Kitab (All Entries)"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick={historyId=null;ledgerPage="payment"},modifier=Modifier.weight(1f)){Text(L("Payment history"))}
                    OutlinedButton(onClick={ledgerPage="diesel"},modifier=Modifier.weight(1f)){Text(L("Diesel खर्च"))}
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(L("Khojo Kisan ya Gaon...")) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = null)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val filters = listOf("All", "Bakaya", "Poora", "Cash", "UPI")
                    filters.forEach { f ->
                        FilterChip(
                            selected = selectedFilter == f,
                            onClick = { selectedFilter = f },
                            label = { Text(L(f)) }
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editingId = null; showAddDialog = true },
                containerColor = ForestGreen,
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Add, contentDescription = "Naya Hisab")
            }
        }
    ) { paddingVals ->
        if (filteredEntries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingVals),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(64.dp), tint = Color.Gray)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(L("Koi hisab nahi mila"), color = Color.Gray, fontSize = 16.sp)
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
                DailyLedger.group(filteredEntries).forEach { day ->
                    item(key="day:${day.date}") { DailyHisabHeader(day) }
                    items(day.entries,key={ "work:${it.id}" }) { entry ->
                    WorkEntryCard(
                        entry = entry,
                        pending = entry.id in pendingIds,
                        onRecordPayment = { paymentEntryTarget = entry },
                        onHistory = { historyId=entry.id; ledgerPage="payment" },
                        onEdit = { editingId = entry.id; showAddDialog = true },
                        onShareWhatsApp = { whatsappShareTarget = entry },
                        onDelete = { deletingId=entry.id }
                    )
                    }
                }
            }
        }
    }

    if (showAddDialog && (editingId == null || editingEntry != null)) {
        AddEditWorkDialog(
            viewModel = viewModel,
            existingEntry = editingEntry,
            onSaved = { searchQuery=""; selectedFilter="All" },
            onDismiss = { viewModel.clearMeasurement(); showAddDialog = false; editingId = null }
        )
    }

    if (paymentEntryTarget != null) {
        RecordPaymentDialog(
            entry = paymentEntryTarget!!,
            viewModel = viewModel,
            onDismiss = { paymentEntryTarget = null }
        )
    }

    if (whatsappShareTarget != null) {
        WhatsappShareDialog(
            entry = whatsappShareTarget!!,
            onDismiss = { whatsappShareTarget = null }
        )
    }
}

@Composable
fun DailyHisabHeader(day: DailyLedger.Day) {
    val date=SimpleDateFormat("EEE, dd MMM yyyy",Locale.getDefault()).format(Date(day.date))
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Text(date,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)
            Text("${L("Jobs recorded")}: ${day.jobs}" + listOfNotNull(
                if(day.minutes>0) "${day.minutes/60}h ${day.minutes%60}m" else null,
                if(day.bigha>0) "${WorkRates.format(day.bigha)} ${L("Bigha")}" else null,
                if(day.trolleys>0) "${day.trolleys} ${L("Trolley")}" else null).joinToString("") { " • $it" },
                style=MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Text("${L("Work bill")}: ${FarmerPayments.money(day.billed)}",fontWeight=FontWeight.SemiBold)
                Text("${L("Bakaya")}: ${FarmerPayments.money(day.due)}",fontWeight=FontWeight.Bold)
            }
            if(day.oldDues>0) Text("${L("Purana Bakaya")}: ${FarmerPayments.money(day.oldDues)}",style=MaterialTheme.typography.bodySmall)
            Text("${L("Paid")}: ${FarmerPayments.money(day.paid)}",style=MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun WorkEntryCard(
    entry: WorkEntryEntity,
    onRecordPayment: () -> Unit,
    onHistory: () -> Unit = {},
    onEdit: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onDelete: () -> Unit,
    pending: Boolean = false
) {
    val bakaya = entry.totalBill - entry.paidAmount
    val hours = entry.durationMinutes / 60
    val mins = entry.durationMinutes % 60
    val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(entry.date))

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = entry.farmerName, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(text = "${entry.village} • $dateStr", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
                Badge(
                    containerColor = if (bakaya > 0) Color(0xFFFEF2F2) else Color(0xFFF0FDF4)
                ) {
                    Text(
                        text = if (bakaya > 0) "Bakaya: ₹$bakaya" else "Poora Hua",
                        color = if (bakaya > 0) Color(0xFFDC2626) else Color(0xFF16A34A),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if(pending) Text("फोन में saved • Cloud sync बाकी",color=MaterialTheme.colorScheme.tertiary,style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(top=6.dp))
            Spacer(modifier = Modifier.height(12.dp))
            Divider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(L("Work Type"), fontSize = 11.sp, color = Color.Gray)
                    Text(if(entry.workType in WorkRates.entryTypes) L(entry.workType) else entry.workType, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                if(!entry.isOldDue) Column {
                    Text(L(if(entry.isCountedTrolley) "Count" else if(entry.isBigha) "Bigha" else "Time Chala"), fontSize = 11.sp, color = Color.Gray)
                    Text(entry.quantityLabel(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Column {
                    Text(L("Total Bill"), fontSize = 11.sp, color = Color.Gray)
                    Text("₹${entry.totalBill}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ForestGreen)
                }
                Column {
                    Text(L("Paid"), fontSize = 11.sp, color = Color.Gray)
                    Text("₹${entry.paidAmount}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            FieldEvidenceSummary(entry.fieldPhoto, entry.fieldLocation)
            SignatureSummary(entry)
            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (bakaya > 0) {
                    OutlinedButton(
                        onClick = onRecordPayment,
                        enabled = !pending,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ForestGreen),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(Icons.Default.Payment, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(L("Paisa Jama"), fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }

                IconButton(onClick = onHistory, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.History, contentDescription = "Payment history", tint = ForestGreen) }
                IconButton(onClick = onEdit, enabled = !pending, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit Entry", tint = ForestGreen)
                }

                IconButton(onClick = onShareWhatsApp, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Share, contentDescription = "Share WhatsApp", tint = Color(0xFF25D366))
                }

                IconButton(onClick = onDelete, enabled = !pending, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Gray)
                }
            }
        }
    }
}

@Composable
fun AddEditWorkDialog(
    viewModel: TractorViewModel,
    existingEntry: WorkEntryEntity?,
    initialFarmer: FarmerContact? = null,
    onSaved: () -> Unit = {},
    booking: com.example.data.BusinessRecord?=null,
    onDismiss: () -> Unit
) {
    var farmerName by rememberSaveable { mutableStateOf(existingEntry?.farmerName ?: initialFarmer?.name.orEmpty()) }
    var village by rememberSaveable { mutableStateOf(existingEntry?.village ?: initialFarmer?.village.orEmpty()) }
    var mobile by rememberSaveable { mutableStateOf(existingEntry?.mobileNumber ?: initialFarmer?.mobile.orEmpty()) }
    var workType by rememberSaveable { mutableStateOf(WorkRates.selectionFor(existingEntry?.workType ?: booking?.detail?.takeIf{it in WorkRates.entryTypes} ?: "Rotavator")) }
    var customWorkName by rememberSaveable { mutableStateOf(WorkRates.customNameFor(existingEntry?.workType.orEmpty())) }
    var countBilling by rememberSaveable { mutableStateOf(existingEntry?.isCountedTrolley ?: WorkRates.isTrolley(workType)) }
    var areaBilling by rememberSaveable { mutableStateOf(existingEntry?.isBigha ?: ((viewModel.bighaMode || viewModel.measuredBigha.value!=null) && !WorkRates.isTrolley(workType))) }
    var areaStr by rememberSaveable { mutableStateOf(existingEntry?.areaBigha?.takeIf { it>0 }?.let(WorkRates::format) ?: viewModel.measuredBigha.value?.let{String.format(java.util.Locale.US,"%.3f",it)} ?: "") }
    var countStr by rememberSaveable { mutableStateOf((existingEntry?.trolleyCount?.takeIf { it > 0 } ?: 1).toString()) }

    var workDate by rememberSaveable { mutableStateOf(existingEntry?.date ?: booking?.date ?: System.currentTimeMillis()) }
    var paymentDate by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }
    val initialMinutes = existingEntry?.durationMinutes ?: 60
    var hoursStr by rememberSaveable { mutableStateOf((initialMinutes / 60).toString()) }
    var minsStr by rememberSaveable { mutableStateOf((initialMinutes % 60).toString()) }

    val defaultRateForType = viewModel.rateForWorkType(workType)
    var rateStr by rememberSaveable { mutableStateOf(if(existingEntry!=null) WorkRates.format(existingEntry.ratePerHour) else if(areaBilling) viewModel.bighaRate?.let(WorkRates::format).orEmpty() else WorkRates.format(defaultRateForType)) }

    var paidStr by rememberSaveable { mutableStateOf((existingEntry?.paidAmount ?: 0.0).toString()) }
    var paymentMode by rememberSaveable { mutableStateOf(existingEntry?.paymentMode ?: "Cash") }
    var notes by rememberSaveable { mutableStateOf(existingEntry?.notes ?: "") }
    var expandedWork by rememberSaveable { mutableStateOf(false) }

    val photoToken=rememberSaveable { java.util.UUID.randomUUID().toString() }
    val business by viewModel.business.collectAsState()
    val measured by viewModel.measuredBigha.collectAsState()
    var tractorId by rememberSaveable{mutableStateOf(existingEntry?.tractorId?:booking?.tractorId.orEmpty())}
    var driverId by rememberSaveable{mutableStateOf(existingEntry?.driverId?:booking?.driverId.orEmpty())}
    var signature by rememberSaveable{mutableStateOf(existingEntry?.customerSignature.orEmpty())}
    var fieldPhoto by rememberSaveable { mutableStateOf(existingEntry?.fieldPhoto ?: "") }
    var fieldLocation by rememberSaveable { mutableStateOf(existingEntry?.fieldLocation ?: "") }
    var evidenceBusy by remember { mutableStateOf(false) }
    var formError by rememberSaveable { mutableStateOf("") }
    val workTypes = WorkRates.entryTypes
    val oldDueMode = WorkRates.isOldDue(workType)
    val resolvedWorkType = WorkRates.resolveType(workType,customWorkName,existingEntry?.workType)
    val rateValue = HisabInput.amount(rateStr)
    val paidValue = if(existingEntry != null) existingEntry.paidAmount else if(oldDueMode) 0.0 else HisabInput.amount(paidStr,true)
    val countValue = HisabInput.whole(countStr)
    val areaValue = HisabInput.amount(areaStr)
    val minsValue = HisabInput.minutes(hoursStr,minsStr)
    val rateValid = rateValue != null && (!oldDueMode || FarmerPayments.inputPaise(rateStr)!=null)
    val selectedCount = if(countBilling && !oldDueMode) countValue ?: 0 else 0
    val selectedArea = if(areaBilling && !oldDueMode) areaValue ?: 0.0 else 0.0
    val selectedMinutes = if(oldDueMode || countBilling || areaBilling) 0 else minsValue ?: 0
    val quantityValid = if(oldDueMode) true else if(countBilling) countValue?.let(WorkRates::validCount) == true else if(areaBilling) areaValue?.let(WorkRates::validArea)==true else minsValue != null && (minsValue>0 || (existingEntry?.durationMinutes==0 && existingEntry?.areaBigha==0.0))
    val previewBill = if (quantityValid && rateValue!=null) WorkRates.entryBill(workType,selectedMinutes,rateValue,selectedCount,selectedArea) else Double.NaN
    fun validationError(): String? = when {
        farmerName.isBlank() -> "किसान का नाम लिखें।"
        resolvedWorkType == null -> "Custom काम का अलग नाम लिखें (जैसे Jutai), या सूची से सही Work Type चुनें।"
        !quantityValid -> if(countBilling) "ट्रॉली की सही संख्या लिखें (कम से कम 1)।" else if(areaBilling) "सही बीघा संख्या लिखें।" else "काम का समय लिखें (घंटे या मिनट)।"
        !rateValid -> if(oldDueMode) "पुराना बकाया सही रकम में लिखें (₹ में अधिकतम दो दशमलव)।" else "सही किराया रेट लिखें।"
        paidValue==null -> "भुगतान की सही रकम लिखें, या खाली छोड़ें।"
        !previewBill.isFinite() -> "बिल की रकम बहुत बड़ी या गलत है।"
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L(if (existingEntry == null) "Naya Hisab Jodein" else "Hisab Edit Karein")) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp)
            ) {
                FarmerContactFields(
                    viewModel, farmerName, village, mobile,
                    onChange = { n, v, m -> farmerName=n; village=v; mobile=m },
                    fixedFarmer = initialFarmer != null && existingEntry == null,
                    allowSuggestions = existingEntry == null,
                    nameError = formError.isNotBlank() && farmerName.isBlank()
                )

                VoiceEntryField(photoToken,listOf(
                    "किसान का नाम" to {v:String->if(initialFarmer==null)farmerName=v},
                    "गांव" to {v:String->if(initialFarmer==null)village=v},
                    "मोबाइल" to {v:String->if(initialFarmer==null)voiceNumber(v).takeIf{it.isNotEmpty()}?.let{mobile=it}},
                    "घंटे" to {v:String->voiceNumber(v).takeIf{it.isNotEmpty()}?.let{hoursStr=it}},
                    "मिनट" to {v:String->voiceNumber(v).takeIf{it.isNotEmpty()}?.let{minsStr=it}},
                    "बीघा" to {v:String->voiceNumber(v).takeIf{it.isNotEmpty()}?.let{areaStr=it}},
                    "ट्रॉली संख्या" to {v:String->voiceNumber(v).takeIf{it.isNotEmpty()}?.let{countStr=it}},
                    "रेट / पुराना बकाया" to {v:String->voiceNumber(v).takeIf{it.isNotEmpty()}?.let{rateStr=it}},
                    "प्राप्त भुगतान" to {v:String->voiceNumber(v).takeIf{it.isNotEmpty()}?.let{paidStr=it}},
                    "नोट" to {v:String->notes=v}))
                LedgerDateField("Work date",workDate){workDate=it}
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { expandedWork = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("${L("Work Type")}: ${L(workType)}")
                    }
                    DropdownMenu(expanded = expandedWork, onDismissRequest = { expandedWork = false }) {
                        workTypes.forEach { wt ->
                            DropdownMenuItem(
                                text = { Text(if(WorkRates.isOldDue(wt)) L(wt) else if(areaBilling && !WorkRates.isTrolley(wt)) "${L(wt)} · ${L("Bigha")}" else "${L(wt)} · ₹${WorkRates.format(viewModel.rateForWorkType(wt))}/${WorkRates.unit(wt)}") },
                                onClick = {
                                    if (workType != wt) {
                                        workType = wt
                                        if(WorkRates.isOldDue(wt)) evidenceBusy=false
                                        countBilling = WorkRates.isTrolley(wt)
                                        areaBilling = !WorkRates.isOldDue(wt) && !countBilling && (existingEntry?.isBigha ?: viewModel.bighaMode)
                                        if (!countBilling && !WorkRates.isOldDue(wt) && hoursStr == "0" && minsStr == "0") hoursStr = "1"
                                        rateStr = if(WorkRates.isOldDue(wt)) "" else if(areaBilling) viewModel.bighaRate?.let(WorkRates::format).orEmpty() else WorkRates.format(viewModel.rateForWorkType(wt))
                                    }
                                    expandedWork = false
                                }
                            )
                        }
                    }
                }

                if (workType == WorkRates.CUSTOM) {
                    CustomWorkNameField(viewModel,customWorkName,{customWorkName=it},isError=formError.isNotBlank() && resolvedWorkType==null)
                }
                if(!oldDueMode) {
                    AssignmentFields(business,tractorId,driverId,{tractorId=it},{driverId=it})
                    if(!countBilling) {
                        Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=areaBilling,onCheckedChange={areaBilling=it;rateStr=if(it)viewModel.bighaRate?.let(WorkRates::format).orEmpty() else WorkRates.format(viewModel.rateForWorkType(workType))});Spacer(Modifier.width(8.dp));Text("बीघा के अनुसार हिसाब")}
                        if(areaBilling&&measured!=null)TextButton(onClick={areaStr=String.format(java.util.Locale.US,"%.3f",measured!!);viewModel.clearMeasurement()}){Text("GPS से मापा बीघा भरें")}
                    }
                }
                if (oldDueMode) {
                    OutlinedTextField(value=rateStr,onValueChange={rateStr=it},label={Text(L("Old due amount (₹)"))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),isError=formError.isNotBlank() && !rateValid,modifier=Modifier.fillMaxWidth())
                } else if (countBilling) {
                    TrolleyCountField(countStr,{countStr=it},Modifier.fillMaxWidth())
                    OutlinedTextField(value = rateStr, onValueChange = { rateStr = it }, label = { Text(L("Rate (₹/trolley)")) }, singleLine = true, isError = !rateValid, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    if (previewBill.isFinite()) Text("${countStr} × ₹${WorkRates.format(rateValue ?: 0.0)} = ₹${WorkRates.format(previewBill)}",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold,color=ForestGreen)
                } else if(areaBilling) {
                    OutlinedTextField(value=areaStr,onValueChange={areaStr=it},label={Text(L("Bigha quantity"))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.fillMaxWidth())
                    OutlinedTextField(value=rateStr,onValueChange={rateStr=it},label={Text(L("Rate (₹/bigha)"))},isError=!rateValid,singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.fillMaxWidth())
                } else {
                    if (WorkRates.isTrolley(workType)) {
                        Text("पुराना hourly trolley record",style=MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick={countBilling=true;rateStr=WorkRates.format(viewModel.rateForWorkType("Trolley"))}) { Text("Use trolley count instead") }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = hoursStr, onValueChange = { hoursStr = it }, label = { Text(L("Hours")) }, keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = minsStr, onValueChange = { minsStr = it }, label = { Text(L("Mins")) }, keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = rateStr, onValueChange = { rateStr = it }, label = { Text(L("Rate (₹/hr)")) }, singleLine = true, isError = !rateValid, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    }
                }

                if (!oldDueMode && !countBilling && previewBill.isFinite()) Text("${L("Total Bill")}: ₹${WorkRates.format(previewBill)}",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold,color=ForestGreen)
                if (existingEntry == null && !oldDueMode) {
                    OutlinedTextField(value = paidStr, onValueChange = { paidStr = it }, label = { Text(L("Paid Amount (₹) · optional")) }, isError = paidValue==null, singleLine = true, keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    if ((paidValue ?: 0.0) > 0) {
                        LedgerDateField("Payment date",paymentDate){paymentDate=it}
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            RadioButton(selected=paymentMode=="Cash",onClick={paymentMode="Cash"});Text(L("Cash"))
                            RadioButton(selected=paymentMode=="UPI",onClick={paymentMode="UPI"});Text(L("Online"))
                        }
                    }
                } else if(existingEntry!=null) Text("Paid: ₹${existingEntry.paidAmount}. Use Paisa Jama to record a new payment.")
                if(!oldDueMode) {
                FieldEvidenceEditor(fieldPhoto, fieldLocation, { fieldPhoto=it }, { fieldLocation=it }, { evidenceBusy=it }, photoToken)
                CustomerSignatureField(signature){signature=it}
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(L("Notes / Remarks")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Column(horizontalAlignment=Alignment.End) {
                if (formError.isNotBlank()) Text(L(formError),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(bottom=6.dp))
                Button(
                    onClick = {
                        val error = validationError()
                        if(error!=null) { formError=error; return@Button }
                        val actualWorkType = resolvedWorkType ?: return@Button
                        val rate = rateValue ?: return@Button
                        val paid = paidValue ?: return@Button
                        val saved = if(existingEntry == null) {
                            viewModel.addEntry(farmerName=farmerName,village=village,mobileNumber=mobile,
                                workType=actualWorkType,date=workDate,durationMinutes=selectedMinutes,ratePerHour=rate,
                                paidAmount=paid,paymentMode=paymentMode,notes=notes,paymentDate=paymentDate,trolleyCount=selectedCount,fieldPhoto=fieldPhoto,fieldLocation=fieldLocation,areaBigha=selectedArea,tractorId=tractorId,driverId=driverId,customerSignature=if(oldDueMode)"" else signature)
                        } else {
                            viewModel.updateEntry(existingEntry.copy(farmerName=farmerName.trim(),village=village.trim(),mobileNumber=mobile.trim(),
                                workType=actualWorkType,date=workDate,durationMinutes=selectedMinutes,ratePerHour=rate,totalBill=previewBill,
                                trolleyCount=selectedCount,notes=notes,fieldPhoto=fieldPhoto,fieldLocation=fieldLocation,areaBigha=selectedArea,tractorId=tractorId,driverId=driverId,
                                customerSignature=if(oldDueMode || (signature==existingEntry.customerSignature && (existingEntry.totalBill!=previewBill || existingEntry.workType!=actualWorkType || existingEntry.date!=workDate || existingEntry.farmerName!=farmerName.trim() || existingEntry.durationMinutes!=selectedMinutes || existingEntry.areaBigha!=selectedArea || existingEntry.trolleyCount!=selectedCount)))"" else signature))
                        }
                        if(saved) { viewModel.clearMeasurement(); onSaved(); onDismiss() } else formError=viewModel.message.value.ifBlank { "हिसाब save नहीं हुआ। दोबारा कोशिश करें।" }
                    },
                    enabled = !evidenceBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen)
                ) { Text(L(if(existingEntry==null) "Save Entry" else "Update Entry")) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(L("Cancel")) }
        }
    )
}

@Composable
fun WhatsappShareDialog(entry: WorkEntryEntity, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var targetPhone by remember { mutableStateOf(entry.mobileNumber.ifEmpty { "91" }) }

    val hours = entry.durationMinutes / 60
    val mins = entry.durationMinutes % 60
    val bakaya = entry.totalBill - entry.paidAmount
    val quantityLine=if(entry.isOldDue) "" else "\n${if(entry.isCountedTrolley) "Trolley count" else if(entry.isBigha) "Bigha" else "Time"}: ${entry.quantityLabel()} @ ₹${entry.ratePerHour}/${entry.rateUnit()}"
    val msg = "Tractor Book Bill:\nKisan: ${entry.farmerName} (${entry.village})\nWork: ${entry.workType}$quantityLine\nTotal Bill: ₹${entry.totalBill}\nPaid: ₹${entry.paidAmount}\nBakaya: ₹$bakaya\nLast payment mode: ${entry.paymentMode}\nThank you!"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L("Share Bill on WhatsApp")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Enter any WhatsApp mobile number to send this bill:")
                OutlinedTextField(
                    value = targetPhone,
                    onValueChange = { targetPhone = it },
                    label = { Text("Mobile Number (with country code)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        data = Uri.parse("https://api.whatsapp.com/send?phone=$targetPhone&text=${Uri.encode(msg)}")
                    }
                    try {
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, msg)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Bill"))
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ForestGreen)
            ) {
                Text(L("Send on WhatsApp"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(L("Cancel")) }
        }
    )
}

@Composable
fun RecordPaymentDialog(entry: WorkEntryEntity, viewModel: TractorViewModel, onDismiss: () -> Unit) {
    var amountStr by remember { mutableStateOf("${entry.totalBill - entry.paidAmount}") }
    var paymentMode by remember { mutableStateOf("Cash") }
    var paymentDate by remember { mutableStateOf(System.currentTimeMillis()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L("Paisa Jama Karein (Receive Payment)")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Farmer: ${entry.farmerName} | Pending Bakaya: ₹${entry.totalBill - entry.paidAmount}")
                OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text(L("Amount Received (₹)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LedgerDateField("Payment date",paymentDate){paymentDate=it}
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(L("Mode:"))
                    RadioButton(selected = paymentMode == "Cash", onClick = { paymentMode = "Cash" })
                    Text(L("Cash"))
                    RadioButton(selected = paymentMode == "UPI", onClick = { paymentMode = "UPI" })
                    Text(L("Online"))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountStr.toDoubleOrNull() ?: 0.0
                    if (amt.isFinite() && amt > 0) {
                        viewModel.recordPayment(entry, amt, paymentMode,paymentDate)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ForestGreen)
            ) {
                Text(L("Confirm Payment"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(L("Cancel")) }
        }
    )
}
