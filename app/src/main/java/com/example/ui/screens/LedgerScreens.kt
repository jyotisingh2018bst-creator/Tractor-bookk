package com.example.ui.screens

import com.example.ui.L
import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.example.data.DieselExpense
import com.example.data.FarmerPayments
import com.example.data.WorkRates
import com.example.viewmodel.TractorViewModel
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.text.SimpleDateFormat

fun ledgerDate(value: Long): String = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(value))
private fun money(value: Double) = "₹" + WorkRates.format(value)

@Composable
fun LedgerDateField(label: String, date: Long, onChange: (Long) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(onClick = {
        val cal = Calendar.getInstance().apply { timeInMillis = date }
        DatePickerDialog(context, { _, y, m, d ->
            cal.set(y,m,d,12,0,0); cal.set(Calendar.MILLISECOND,0); onChange(cal.timeInMillis)
        },cal.get(Calendar.YEAR),cal.get(Calendar.MONTH),cal.get(Calendar.DAY_OF_MONTH)).show()
    }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.DateRange, null); Spacer(Modifier.width(8.dp)); Text("${L(label)}: ${ledgerDate(date)}")
    }
}

@Composable
fun PaymentHistoryScreen(viewModel: TractorViewModel, entryId: Long?, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val entries by viewModel.entries.collectAsState()
    val histories by viewModel.histories.collectAsState()
    val selected = entries.filter { entryId == null || it.id == entryId }
    val payments = FarmerPayments.receipts(selected,histories)
    var filter by remember { mutableStateOf("All") }
    var deletingReceipt by remember{mutableStateOf<FarmerPayments.Receipt?>(null)}
    var editingReceipt by remember{mutableStateOf<FarmerPayments.Receipt?>(null)}
    val allReceipts=FarmerPayments.receipts(entries,histories)
    fun fullReceipt(receipt:FarmerPayments.Receipt)=allReceipts.firstOrNull{r->r.parts.any{p->receipt.parts.any{it.entryId==p.entryId&&it.event.id==p.event.id}}} ?: receipt
    val total = selected.sumOf { it.paidAmount }
    val cash = payments.filter { it.mode == "Cash" }.sumOf { it.amount }
    val online = payments.filter { it.mode == "UPI" }.sumOf { it.amount }
    val old = total - cash - online
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick=onBack) { Icon(Icons.Default.ArrowBack,"Back") }
                Text(if (entryId == null) L("Payment history") else selected.firstOrNull()?.farmerName.orEmpty()+" • Payments",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("कुल प्राप्त: ${money(total)}",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                    Text("${L("Cash")}: ${money(cash)}")
                    Text("${L("Online / UPI")}: ${money(online)}")
                    if (kotlin.math.abs(old) > 0.005) Text("पुराना / बिना विवरण: ${money(old)}",color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                listOf("All","Cash","UPI").forEach { mode -> FilterChip(selected=filter==mode,onClick={filter=mode},label={Text(L(if(mode=="UPI") "Online" else mode))}) }
            }
        }
        items(payments.filter { filter=="All" || it.mode==filter },key={it.key}) { receipt ->
            FarmerReceiptCard(receipt,showFarmer=true,onEdit={editingReceipt=fullReceipt(receipt)},onDelete={deletingReceipt=fullReceipt(receipt)})
        }
        if (filter == "All") items(selected.filter { kotlin.math.abs(it.paidAmount-histories[it.id].orEmpty().sumOf { p->p.amount }) > 0.005 }) { e ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("${e.farmerName} • ${money(e.paidAmount-histories[e.id].orEmpty().sumOf { it.amount })}",fontWeight=FontWeight.Bold)
                    Text("पुराना भुगतान / समायोजन • तारीख और माध्यम उपलब्ध नहीं",style=MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (payments.none { filter=="All" || it.mode==filter } && (filter!="All" || kotlin.math.abs(old)<0.005)) item { Text("कोई भुगतान नहीं मिला।") }
    }
    deletingReceipt?.let{r->DeletePaymentDialog(r,viewModel){deletingReceipt=null}}
    editingReceipt?.let{r->
        val list=entries.filter{it.farmerName.trim()==r.farmerName&&it.village.trim()==r.village}
        val bill=list.sumOf{it.totalBill};val paid=list.sumOf{it.paidAmount}
        val summary=FarmerSummary(r.farmerName,r.village,list,list.sumOf{it.durationMinutes},list.sumOf{it.trolleyCount.toLong()},list.sumOf{it.areaBigha},bill,paid,bill-paid)
        EditFarmerPaymentDialog(r,summary,viewModel){editingReceipt=null}
    }
}

@Composable
fun DieselScreen(viewModel: TractorViewModel,onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val expenses by viewModel.dieselExpenses.collectAsState()
    var show by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<DieselExpense?>(null) }
    var deleting by remember { mutableStateOf<DieselExpense?>(null) }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick=onBack) { Icon(Icons.Default.ArrowBack,"Back") }
                Text(L("Diesel खर्च"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(L("कुल डीजल खर्च"),style=MaterialTheme.typography.titleMedium)
                    Text(money(expenses.sumOf { it.amount }),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
                    Text("कुल दर्ज लीटर: ${WorkRates.format(expenses.sumOf { it.liters })}")
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick={editing=null;show=true},modifier=Modifier.fillMaxWidth()) { Icon(Icons.Default.Add,null);Text(L(" नया डीजल खर्च")) }
        }
        items(expenses,key={it.id}) { e ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(money(e.amount),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                        Text("${ledgerDate(e.date)} • ${if (e.liters>0) WorkRates.format(e.liters)+" L" else "लीटर दर्ज नहीं"}")
                        if(e.ratePerLiter>0) Text("₹${WorkRates.format(e.ratePerLiter)}/L")
                        if (e.note.isNotBlank()) Text(e.note)
                    }
                    IconButton(onClick={editing=e;show=true}) { Icon(Icons.Default.Edit,"Edit expense") }
                    IconButton(onClick={deleting=e}) { Icon(Icons.Default.Delete,"Delete expense") }
                }
            }
        }
        if (expenses.isEmpty()) item { Text("अभी कोई डीजल खर्च दर्ज नहीं है।") }
    }
    if(show) {
        var date by remember { mutableStateOf(editing?.date ?: System.currentTimeMillis()) }
        var amount by remember { mutableStateOf(editing?.amount?.let(WorkRates::format) ?: "") }
        var liters by remember { mutableStateOf(editing?.liters?.takeIf { it>0 }?.let(WorkRates::format) ?: "") }
        var note by remember { mutableStateOf(editing?.note ?: "") }
        var rate by remember { mutableStateOf((editing?.ratePerLiter ?: viewModel.dieselRate).takeIf{it>0}?.let(WorkRates::format) ?: "") }
        val a = com.example.data.HisabInput.amount(amount)
        val r = com.example.data.HisabInput.amount(rate,true)
        val l = if(r!=null && r>0) a?.let{DieselExpense.calculateLiters(it,r)} else com.example.data.HisabInput.amount(liters,true)
        AlertDialog(onDismissRequest={show=false},title={Text(if(editing==null) "डीजल खर्च जोड़ें" else "डीजल खर्च बदलें")},text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                LedgerDateField("तारीख",date){date=it}
                OutlinedTextField(amount,{amount=it},label={Text(L("कुल खर्च (₹) *"))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                OutlinedTextField(rate,{rate=it},label={Text("डीजल रेट (₹/लीटर)")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                OutlinedTextField(if(r!=null && r>0) l?.let{String.format(Locale.US,"%.3f",it)} ?: "" else liters,{liters=it},label={Text(if(r!=null && r>0) "डीजल लीटर (ऑटो)" else "डीजल लीटर (optional)")},readOnly=r!=null && r>0,singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                Text("रकम ÷ प्रति लीटर रेट = डीजल लीटर",style=MaterialTheme.typography.bodySmall)
                OutlinedTextField(note,{note=it},label={Text(L("पंप / नोट"))})
            }
        },confirmButton={Button(onClick={if(a!=null && l!=null && r!=null){viewModel.saveDiesel(editing?.id,date,a,l,note,r);show=false}},enabled=a!=null && a.isFinite() && a>0 && l!=null && l.isFinite() && l>=0 && r!=null && r.isFinite() && r>=0){Text(L("Save"))}},dismissButton={TextButton(onClick={show=false}){Text(L("Cancel"))}})
    }
    deleting?.let { e -> AlertDialog(onDismissRequest={deleting=null},title={Text("खर्च हटाएँ?")},text={Text("${ledgerDate(e.date)} • ${money(e.amount)}")},confirmButton={TextButton(onClick={viewModel.deleteDiesel(e);deleting=null}){Text(L("Delete"))}},dismissButton={TextButton(onClick={deleting=null}){Text(L("Cancel"))}}) }
}
