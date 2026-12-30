package com.example.ui.screens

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
        Icon(Icons.Default.DateRange, null); Spacer(Modifier.width(8.dp)); Text("$label: ${ledgerDate(date)}")
    }
}

@Composable
fun PaymentHistoryScreen(viewModel: TractorViewModel, entryId: Long?, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val entries by viewModel.entries.collectAsState()
    val histories by viewModel.histories.collectAsState()
    val selected = entries.filter { entryId == null || it.id == entryId }
    val payments = selected.flatMap { e -> histories[e.id].orEmpty().map { e to it } }.sortedByDescending { it.second.date }
    var filter by remember { mutableStateOf("All") }
    val total = selected.sumOf { it.paidAmount }
    val cash = payments.filter { it.second.mode == "Cash" }.sumOf { it.second.amount }
    val online = payments.filter { it.second.mode == "UPI" }.sumOf { it.second.amount }
    val old = total - cash - online
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick=onBack) { Icon(Icons.Default.ArrowBack,"Back") }
                Text(if (entryId == null) "Payment history" else selected.firstOrNull()?.farmerName.orEmpty()+" • Payments",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("कुल प्राप्त: ${money(total)}",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                    Text("Cash: ${money(cash)}")
                    Text("Online / UPI: ${money(online)}")
                    if (kotlin.math.abs(old) > 0.005) Text("पुराना / बिना विवरण: ${money(old)}",color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                listOf("All","Cash","UPI").forEach { mode -> FilterChip(selected=filter==mode,onClick={filter=mode},label={Text(if(mode=="UPI") "Online" else mode)}) }
            }
        }
        items(payments.filter { filter=="All" || it.second.mode==filter },key={it.second.id}) { (e,p) ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.farmerName, fontWeight=FontWeight.Bold)
                        Text("${ledgerDate(p.date)} • ${if(p.mode=="UPI") "Online / UPI" else "Cash"}",style=MaterialTheme.typography.bodySmall)
                        Text(e.workType,style=MaterialTheme.typography.bodySmall)
                    }
                    Text(money(p.amount),fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                }
            }
        }
        if (filter == "All") items(selected.filter { kotlin.math.abs(it.paidAmount-histories[it.id].orEmpty().sumOf { p->p.amount }) > 0.005 }) { e ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("${e.farmerName} • ${money(e.paidAmount-histories[e.id].orEmpty().sumOf { it.amount })}",fontWeight=FontWeight.Bold)
                    Text("पुराना भुगतान / समायोजन • तारीख और माध्यम उपलब्ध नहीं",style=MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (payments.none { filter=="All" || it.second.mode==filter } && (filter!="All" || kotlin.math.abs(old)<0.005)) item { Text("कोई भुगतान नहीं मिला।") }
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
                Text("Diesel खर्च",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("कुल डीजल खर्च",style=MaterialTheme.typography.titleMedium)
                    Text(money(expenses.sumOf { it.amount }),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
                    Text("कुल दर्ज लीटर: ${WorkRates.format(expenses.sumOf { it.liters })}")
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick={editing=null;show=true},modifier=Modifier.fillMaxWidth()) { Icon(Icons.Default.Add,null);Text(" नया डीजल खर्च") }
        }
        items(expenses,key={it.id}) { e ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(money(e.amount),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                        Text("${ledgerDate(e.date)} • ${if (e.liters>0) WorkRates.format(e.liters)+" L" else "लीटर दर्ज नहीं"}")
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
        val a = amount.toDoubleOrNull()
        val l = if(liters.isBlank()) 0.0 else liters.toDoubleOrNull()
        AlertDialog(onDismissRequest={show=false},title={Text(if(editing==null) "डीजल खर्च जोड़ें" else "डीजल खर्च बदलें")},text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                LedgerDateField("तारीख",date){date=it}
                OutlinedTextField(amount,{amount=it},label={Text("कुल खर्च (₹) *")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                OutlinedTextField(liters,{liters=it},label={Text("डीजल लीटर (optional)")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                OutlinedTextField(note,{note=it},label={Text("पंप / नोट")})
            }
        },confirmButton={Button(onClick={if(a!=null && l!=null){viewModel.saveDiesel(editing?.id,date,a,l,note);show=false}},enabled=a!=null && a.isFinite() && a>0 && l!=null && l.isFinite() && l>=0){Text("Save")}},dismissButton={TextButton(onClick={show=false}){Text("Cancel")}})
    }
    deleting?.let { e -> AlertDialog(onDismissRequest={deleting=null},title={Text("खर्च हटाएँ?")},text={Text("${ledgerDate(e.date)} • ${money(e.amount)}")},confirmButton={TextButton(onClick={viewModel.deleteDiesel(e);deleting=null}){Text("Delete")}},dismissButton={TextButton(onClick={deleting=null}){Text("Cancel")}}) }
}
