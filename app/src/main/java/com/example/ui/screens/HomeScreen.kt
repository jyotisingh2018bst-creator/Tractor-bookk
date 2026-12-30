package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.WorkEntryEntity
import com.example.data.WorkRates
import com.example.data.HisabInput
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.HarvestYellow
import com.example.viewmodel.TractorViewModel
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(viewModel: TractorViewModel) {
    val entries by viewModel.entries.collectAsState()
    val profileVersion by viewModel.settingsVersion.collectAsState()
    val welcomeName = remember(profileVersion) { viewModel.ownerName }
    val welcomeTractor = remember(profileVersion) { viewModel.tractorNumber }
    val isTimerRunning by viewModel.isTimerRunning.collectAsState()
    val timerSeconds by viewModel.timerSeconds.collectAsState()
    val timerWorkType by viewModel.timerWorkType.collectAsState()
    val timerCustomName by viewModel.timerCustomName.collectAsState()
    val timerRate by viewModel.timerRate.collectAsState()
    val timerTrolleyCount by viewModel.timerTrolleyCount.collectAsState()
    val trolleyMode = WorkRates.isTrolley(timerWorkType)
    var countInput by remember { mutableStateOf(timerTrolleyCount.toString()) }
    LaunchedEffect(timerTrolleyCount) {
        if (countInput.toIntOrNull() != timerTrolleyCount) countInput = timerTrolleyCount.toString()
    }
    val validCount = countInput.toIntOrNull()?.let(WorkRates::validCount)==true
    var rateInput by remember { mutableStateOf(WorkRates.format(timerRate)) }
    LaunchedEffect(timerRate) {
        if (rateInput.toDoubleOrNull() != timerRate) rateInput = WorkRates.format(timerRate)
    }
    val rateValid = rateInput.toDoubleOrNull()?.let(WorkRates::isValid) == true

    var showSaveDialog by rememberSaveable { mutableStateOf(false) }

    // Summary calculations
    val totalKamai = entries.sumOf { it.totalBill }
    val totalPaid = entries.sumOf { it.paidAmount }
    val totalBakaya = totalKamai - totalPaid
    val histories by viewModel.histories.collectAsState()
    val diesel by viewModel.dieselExpenses.collectAsState()
    val payments = histories.values.flatten()
    val totalCash = payments.filter { it.mode == "Cash" }.sumOf { it.amount }
    val totalUpi = payments.filter { it.mode == "UPI" }.sumOf { it.amount }
    val totalMinutes = entries.sumOf { it.durationMinutes }
    val totalTrolleys = entries.sumOf { it.trolleyCount.toLong() }
    val totalHours = totalMinutes / 60
    val totalMinsRem = totalMinutes % 60

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Welcome Banner
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Namaste, $welcomeName!",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tractor: $welcomeTractor",
                            color = HarvestYellow,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(HarvestYellow),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Agriculture, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // Summary Cards Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SummaryCard(
                        title = "Kul Kamai",
                        value = "₹${totalKamai}",
                        subtitle = "Total Earning",
                        icon = Icons.Default.TrendingUp,
                        iconTint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryCard(
                        title = "Kul Bakaya",
                        value = "₹${totalBakaya}",
                        subtitle = "Pending Due",
                        icon = Icons.Default.Warning,
                        iconTint = Color(0xFFDC2626),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SummaryCard(
                        title = "Kul Mila",
                        value = "₹${totalPaid}",
                        subtitle = "Cash: ₹${WorkRates.format(totalCash)} | Online: ₹${WorkRates.format(totalUpi)}" + if(kotlin.math.abs(totalPaid-totalCash-totalUpi)>0.005) " | Old: ₹${WorkRates.format(totalPaid-totalCash-totalUpi)}" else "",
                        icon = Icons.Default.AccountBalanceWallet,
                        iconTint = Color(0xFF16A34A),
                        modifier = Modifier.weight(1f)
                    )
                    SummaryCard(
                        title = "Kul Time Chala",
                        value = "${totalHours}h ${totalMinsRem}m",
                        subtitle = if (totalTrolleys > 0) "Timed jobs • $totalTrolleys trolley" else "Total Running Time",
                        icon = Icons.Default.Timer,
                        iconTint = HarvestYellow,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            SummaryCard(title="Diesel खर्च",value="₹${WorkRates.format(diesel.sumOf { it.amount })}",subtitle="Hisab → Diesel खर्च",icon=Icons.Default.LocalGasStation,iconTint=HarvestYellow,modifier=Modifier.fillMaxWidth())
        }
        // Live Timer Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(if(trolleyMode) Icons.Default.LocalShipping else Icons.Default.Timer, contentDescription = null, tint = ForestGreen)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if(trolleyMode) "Trolley Count" else "Live Work Timer", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        if (!trolleyMode) Badge(
                            containerColor = if (isTimerRunning) Color(0xFF16A34A) else Color(0xFF64748B)
                        ) {
                            Text(
                                if (isTimerRunning) "CHAL RAHA HAI" else "RUCA HUA",
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Work Type Selector & Rate
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        var expandedWork by remember { mutableStateOf(false) }
                        val workTypes = WorkRates.types

                        Box(modifier = Modifier.weight(1.5f)) {
                            OutlinedButton(
                                onClick = { expandedWork = true },
                                enabled = !isTimerRunning && timerSeconds == 0L,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(timerWorkType, maxLines = 2, fontSize = 13.sp)
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            }
                            DropdownMenu(expanded = expandedWork, onDismissRequest = { expandedWork = false }) {
                                workTypes.forEach { wt ->
                                    DropdownMenuItem(
                                        text = { Text("$wt · ₹${WorkRates.format(remember(profileVersion, wt) { viewModel.rateForWorkType(wt) })}/${WorkRates.unit(wt)}") },
                                        onClick = {
                                            if (wt != timerWorkType) {
                                                viewModel.setTimerWorkType(wt)
                                                rateInput = WorkRates.format(viewModel.rateForWorkType(wt))
                                            }
                                            expandedWork = false
                                        }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = rateInput,
                            onValueChange = { input ->
                                rateInput = input
                                input.toDoubleOrNull()?.takeIf(WorkRates::isValid)?.let(viewModel::setTimerRate)
                            },
                            isError = !rateValid,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            label = { Text("₹/${WorkRates.unit(timerWorkType)}") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }

                    if (timerWorkType == WorkRates.CUSTOM) {
                        Spacer(Modifier.height(8.dp))
                        CustomWorkNameField(viewModel,timerCustomName,viewModel::setTimerCustomName)
                    }
                    Spacer(modifier = Modifier.height(20.dp))

                    if (trolleyMode) {
                        TrolleyCountField(countInput,{ input ->
                            countInput=input
                            input.toIntOrNull()?.takeIf(WorkRates::validCount)?.let(viewModel::setTimerTrolleyCount)
                        },Modifier.fillMaxWidth())
                        val bill = if(validCount && rateValid) WorkRates.bill(0,rateInput.toDouble(),countInput.toInt()) else Double.NaN
                        if (bill.isFinite()) {
                            Spacer(Modifier.height(12.dp))
                            Text("${countInput} × ₹${WorkRates.format(rateInput.toDouble())} = ₹${WorkRates.format(bill)}",fontSize=22.sp,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                        }
                    } else {
                    // Timer Display
                    val hours = timerSeconds / 3600
                    val mins = (timerSeconds % 3600) / 60
                    val secs = timerSeconds % 60
                    val timeFormatted = String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, mins, secs)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = timeFormatted,
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Timer Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!isTimerRunning) {
                            Button(
                                onClick = { viewModel.startTimer() },
                                enabled = rateValid,
                                colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                                modifier = Modifier.weight(1f).height(50.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Start", fontSize = 16.sp)
                            }
                        } else {
                            Button(
                                onClick = { viewModel.pauseTimer() },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                                modifier = Modifier.weight(1f).height(50.dp)
                            ) {
                                Icon(Icons.Default.Pause, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Pause", fontSize = 16.sp)
                            }
                        }

                        OutlinedButton(
                            onClick = { viewModel.resetTimer() },
                            modifier = Modifier.weight(1f).height(50.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset", fontSize = 16.sp)
                        }
                    }

                    }
                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = { showSaveDialog = true },
                        enabled = rateValid && (if(trolleyMode) validCount && WorkRates.bill(0,timerRate,timerTrolleyCount).isFinite() else timerSeconds > 0),
                        colors = ButtonDefaults.buttonColors(containerColor = HarvestYellow, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if(trolleyMode) "Save Trolley to Hisab" else "Save Timer to Hisab", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        SaveTimerDialog(
            viewModel = viewModel,
            elapsedSeconds = timerSeconds,
            workType = timerWorkType,
            customName = timerCustomName,
            rate = timerRate,
            trolleyCount = if(trolleyMode) timerTrolleyCount else 0,
            onDismiss = { showSaveDialog = false }
        )
    }
}

@Composable
fun SummaryCard(
    title: String,
    value: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = title, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), fontWeight = FontWeight.Medium)
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
        }
    }
}

@Composable
fun SaveTimerDialog(
    viewModel: TractorViewModel,
    elapsedSeconds: Long,
    workType: String,
    customName: String = "",
    rate: Double,
    trolleyCount: Int = 0,
    onDismiss: () -> Unit
) {
    var customWorkName by rememberSaveable { mutableStateOf(customName) }
    var farmerName by rememberSaveable { mutableStateOf("") }
    var village by rememberSaveable { mutableStateOf("") }
    var mobile by rememberSaveable { mutableStateOf("") }
    var paidAmount by rememberSaveable { mutableStateOf("0") }
    var paymentMode by rememberSaveable { mutableStateOf("Cash") }
    var workDate by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }
    var paymentDate by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }

    var fieldPhoto by rememberSaveable { mutableStateOf("") }
    var fieldLocation by rememberSaveable { mutableStateOf("") }
    var evidenceBusy by remember { mutableStateOf(false) }
    var formError by rememberSaveable { mutableStateOf("") }
    val paidValue = HisabInput.amount(paidAmount,true)
    val counted = trolleyCount > 0
    val resolvedWorkType = WorkRates.resolveType(workType,customWorkName)
    val totalMinutes = if (counted) 0 else ((elapsedSeconds + 59) / 60).toInt() // round up
    val calculatedBill = WorkRates.bill(totalMinutes,rate,trolleyCount)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if(counted) "Save Trolley to Hisab" else "Save Timer Work to Hisab") },
        text = {
            Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if(counted) "$trolleyCount trolley × ₹${WorkRates.format(rate)} = ₹${WorkRates.format(calculatedBill)}" else "Duration: ${totalMinutes / 60}h ${totalMinutes % 60}m | Bill: ₹$calculatedBill", fontWeight = FontWeight.Bold, color = ForestGreen)
                if (workType == WorkRates.CUSTOM) {
                    CustomWorkNameField(viewModel,customWorkName,{customWorkName=it},isError=formError.isNotBlank() && resolvedWorkType==null)
                } else Text("Work: $workType",style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.SemiBold)
                FarmerContactFields(
                    viewModel, farmerName, village, mobile,
                    onChange = { n, v, m -> farmerName=n; village=v; mobile=m },
                    nameError = formError.isNotBlank() && farmerName.isBlank()
                )
                LedgerDateField("Work date",workDate){workDate=it}
                OutlinedTextField(value = paidAmount, onValueChange = { paidAmount = it }, label = { Text("Paid Amount (₹) · optional") }, keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal), isError=paidValue==null, singleLine = true, modifier = Modifier.fillMaxWidth())

                if ((paidValue ?: 0.0)>0) LedgerDateField("Payment date",paymentDate){paymentDate=it}
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Mode:")
                    RadioButton(selected = paymentMode == "Cash", onClick = { paymentMode = "Cash" })
                    Text("Cash")
                    RadioButton(selected = paymentMode == "UPI", onClick = { paymentMode = "UPI" })
                    Text("Online")
                }
                FieldEvidenceEditor(fieldPhoto, fieldLocation,{ fieldPhoto=it },{ fieldLocation=it },{ evidenceBusy=it })
            }
        },
        confirmButton = {
            Column(horizontalAlignment=Alignment.End) {
                if(formError.isNotBlank()) Text(formError,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(bottom=6.dp))
                Button(onClick={
                    if(farmerName.isBlank()) { formError="किसान का नाम लिखें।"; return@Button }
                    val actualWorkType = resolvedWorkType ?: run { formError="Custom काम का अलग नाम लिखें।"; return@Button }
                    val paid = paidValue
                    if(paid==null) { formError="भुगतान की सही रकम लिखें, या खाली छोड़ें।"; return@Button }
                    if(!calculatedBill.isFinite() || (counted && !WorkRates.validCount(trolleyCount)) || (!counted && totalMinutes<=0)) { formError="काम की सही संख्या, समय और रेट जांचें।"; return@Button }
                    if(viewModel.addEntry(farmerName=farmerName,village=village,mobileNumber=mobile,
                        workType=actualWorkType,date=workDate,durationMinutes=totalMinutes,ratePerHour=rate,
                        paidAmount=paid,paymentMode=paymentMode,notes=if(counted) "Saved from Trolley Count" else "Saved from Live Timer",
                        paymentDate=paymentDate,trolleyCount=trolleyCount,fieldPhoto=fieldPhoto,fieldLocation=fieldLocation)) {
                        if(workType==WorkRates.CUSTOM) viewModel.setTimerCustomName(actualWorkType)
                        viewModel.resetTimer(); onDismiss()
                    } else formError=viewModel.message.value.ifBlank { "हिसाब save नहीं हुआ। दोबारा कोशिश करें।" }
                },enabled=!evidenceBusy,colors=ButtonDefaults.buttonColors(containerColor=ForestGreen)) { Text("Save Entry") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
