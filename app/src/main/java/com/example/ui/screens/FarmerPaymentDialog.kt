package com.example.ui.screens

import com.example.ui.L
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.FarmerPayments
import com.example.data.PaymentCorrections
import kotlinx.coroutines.launch
import com.example.viewmodel.TractorViewModel

@Composable
fun FarmerPaymentDialog(summary: FarmerSummary,viewModel: TractorViewModel,onDismiss: ()->Unit) {
    var amount by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }
    var mode by rememberSaveable { mutableStateOf("Cash") }
    var saveError by rememberSaveable { mutableStateOf("") }
    val pendingIds by viewModel.pendingIds.collectAsState()
    val submitting by viewModel.farmerPaymentPending.collectAsState()
    val waiting = (summary.farmerName to summary.village) in submitting
    val hasUnsynced = summary.entries.any { it.id in pendingIds }
    val due = FarmerPayments.due(summary.entries) ?: 0L
    val paise = FarmerPayments.inputPaise(amount)
    val plan = remember(summary.entries,paise) { paise?.let { FarmerPayments.allocate(summary.entries,it) } }
    val error = when {
        hasUnsynced -> "इस किसान के नए हिसाब को पहले Cloud में sync होने दें।"
        amount.isNotBlank() && paise==null -> "सही रकम लिखें (अधिकतम दो दशमलव अंक)।"
        paise!=null && paise>due -> "रकम कुल बकाया से अधिक नहीं हो सकती।"
        paise!=null && plan==null -> "भुगतान छोटी रकम में दर्ज करें।"
        else -> ""
    }

    AlertDialog(
        onDismissRequest={ if(!waiting) onDismiss() },
        title={ Text(L("पैसा जमा करें")) },
        text={
            Column(Modifier.fillMaxWidth().heightIn(max=430.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(summary.farmerName,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)
                if(summary.village.isNotBlank()) Text(summary.village,style=MaterialTheme.typography.bodySmall)
                Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.primaryContainer,modifier=Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(L("कुल बाकी"),style=MaterialTheme.typography.labelMedium)
                        Text("₹${FarmerPayments.format(due)}",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                    }
                }
                OutlinedTextField(
                    value=amount,onValueChange={amount=it;saveError=""},label={Text(L("प्राप्त रकम (₹) *"))},
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,
                    isError=error.isNotBlank() && !hasUnsynced,modifier=Modifier.fillMaxWidth(),enabled=!waiting
                )
                if(due>0 && !hasUnsynced) TextButton(onClick={amount=FarmerPayments.format(due);saveError=""},enabled=!waiting) { Text(L("पूरा बकाया भरें")) }
                LedgerDateField("Payment date",date){date=it}
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clickable(enabled=!waiting){mode="Cash"},verticalAlignment=Alignment.CenterVertically) {
                        RadioButton(selected=mode=="Cash",onClick={mode="Cash"},enabled=!waiting);Text(L("Cash"))
                    }
                    Row(Modifier.weight(1f).clickable(enabled=!waiting){mode="UPI"},verticalAlignment=Alignment.CenterVertically) {
                        RadioButton(selected=mode=="UPI",onClick={mode="UPI"},enabled=!waiting);Text(L("Online"))
                    }
                }
                if(plan!=null && paise!=null) {
                    Text("बचा बकाया: ₹${FarmerPayments.format(due-paise)}",fontWeight=FontWeight.SemiBold,color=MaterialTheme.colorScheme.primary)
                    Text("${plan.size} हिसाब में भुगतान जुड़ेगा • पुराने बकाया से शुरुआत",style=MaterialTheme.typography.bodySmall)
                }
                if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                if(saveError.isNotBlank()) Text(saveError,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                if(waiting) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton={
            Button(
                enabled=plan!=null && error.isBlank() && !waiting,
                onClick={
                    val received=paise ?: return@Button
                    if(viewModel.recordFarmerPayment(summary.farmerName,summary.village,received,mode,date)) onDismiss()
                    else saveError=viewModel.message.value.ifBlank{"भुगतान दर्ज नहीं हुआ।"}
                }
            ) { Text(L("भुगतान सेव करें")) }
        },
        dismissButton={TextButton(onClick=onDismiss,enabled=!waiting){Text(L("Cancel"))}}
    )
}

@Composable
fun FarmerReceiptCard(receipt: FarmerPayments.Receipt,showFarmer: Boolean = false,onEdit: (() -> Unit)? = null,editEnabled: Boolean = true,onDelete:(()->Unit)?=null) {
    val context=LocalContext.current
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Icon(if(receipt.mode=="UPI") Icons.Default.PhoneAndroid else Icons.Default.Payments,null,tint=MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                if(showFarmer) Text(receipt.farmerName,fontWeight=FontWeight.Bold)
                Text("${ledgerDate(receipt.date)} • ${L(if(receipt.mode=="UPI") "Online / UPI" else "Cash")}",fontWeight=FontWeight.Medium)
                Text(receipt.workLabel,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment=Alignment.End) {
                Text(FarmerPayments.money(receipt.amount),fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                TextButton(onClick={
                    val message="TRACTOR BOOK • भुगतान रसीद\nकिसान: ${receipt.farmerName} (${receipt.village})\nदिनांक: ${ledgerDate(receipt.date)}\nकाम: ${receipt.workLabel}\nभुगतान: ${FarmerPayments.money(receipt.amount)}\nमाध्यम: ${receipt.mode}\nरसीद ID: ${receipt.key}\nयह ऐप में दर्ज भुगतान का विवरण है।"
                    runCatching{ context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,message),"रसीद शेयर करें")) }
                }){Text("रसीद शेयर")}
                if(onEdit!=null) TextButton(onClick=onEdit,enabled=editEnabled) {
                    Icon(Icons.Default.Edit,null,Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(L("Edit payment"))
                }
                if(onDelete!=null)TextButton(onClick=onDelete,enabled=editEnabled){
                    Icon(Icons.Default.Delete,null,Modifier.size(16.dp));Spacer(Modifier.width(4.dp))
                    Text(L("Delete"),color=MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
fun EditFarmerPaymentDialog(receipt: FarmerPayments.Receipt, summary: FarmerSummary,
    viewModel: TractorViewModel, onDismiss: () -> Unit) {
    val original = PaymentCorrections.originalPaise(receipt) ?: return
    var amount by rememberSaveable(receipt.key) { mutableStateOf(FarmerPayments.format(original)) }
    var date by rememberSaveable(receipt.key) { mutableStateOf(receipt.date) }
    var mode by rememberSaveable(receipt.key) { mutableStateOf(receipt.mode) }
    var error by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val paise = FarmerPayments.inputPaise(amount)
    val grouped = receipt.parts.firstOrNull()?.event?.receiptId != null
    val due = FarmerPayments.due(summary.entries) ?: 0L
    val validIncrease = paise==null || !grouped || paise<=original || paise-original<=due
    val newDue = paise?.let { (summary.totalBill-summary.totalPaid + (original-it)/100.0) }
    AlertDialog(
        onDismissRequest={if(!saving) onDismiss()},
        title={Text(L("Edit payment"))},
        text={
            Column(Modifier.fillMaxWidth().heightIn(max=450.dp).verticalScroll(rememberScrollState()),
                verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(receipt.farmerName,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)
                if(receipt.village.isNotBlank()) Text(receipt.village)
                Text("${L("Paid")}: ₹${FarmerPayments.format(original)}",style=MaterialTheme.typography.bodyMedium)
                OutlinedTextField(value=amount,onValueChange={amount=it;error=""},label={Text(L("Received amount (₹)"))},
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,
                    modifier=Modifier.fillMaxWidth(),enabled=!saving,isError=paise==null || !validIncrease)
                if(!validIncrease) Text("रकम बढ़ाकर कुल बकाया से अधिक नहीं कर सकते।",color=MaterialTheme.colorScheme.error)
                LedgerDateField("Payment date",date){if(!saving) date=it}
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    RadioButton(selected=mode=="Cash",onClick={mode="Cash"},enabled=!saving); Text(L("Cash"))
                    RadioButton(selected=mode=="UPI",onClick={mode="UPI"},enabled=!saving); Text(L("Online"))
                }
                if(newDue!=null && newDue.isFinite() && validIncrease) {
                    val dueLabel = if(newDue>=0) L("Pending due") else L("Advance")
                    Text("$dueLabel: ${FarmerPayments.money(kotlin.math.abs(newDue))}",fontWeight=FontWeight.SemiBold)
                }
                Text(L("Needs internet to update payment"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton={Button(enabled=!saving && paise!=null && validIncrease,onClick={
            val corrected=paise ?: return@Button
            saving=true; error=""
            scope.launch {
                val failure=viewModel.editFarmerPayment(receipt,corrected,mode,date)
                saving=false
                if(failure==null) onDismiss() else error=failure
            }
        }) { Text(L("Save payment")) }},
        dismissButton={TextButton(onClick=onDismiss,enabled=!saving){Text(L("Cancel"))}}
    )
}

@Composable
fun DeletePaymentDialog(receipt:FarmerPayments.Receipt,viewModel:TractorViewModel,onDismiss:()->Unit){
    var saving by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf("")}
    val scope=rememberCoroutineScope()
    AlertDialog(onDismissRequest={if(!saving)onDismiss()},title={Text("भुगतान हटाएँ?")},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("${receipt.farmerName} • ${FarmerPayments.money(receipt.amount)} • ${ledgerDate(receipt.date)}")
            Text("इस रसीद का भुगतान सभी संबंधित हिसाबों से हटेगा और बकाया वापस बढ़ेगा। दूसरे भुगतान नहीं बदलेंगे। इंटरनेट जरूरी है।")
            if(saving)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
        }
    },confirmButton={Button(enabled=!saving,onClick={
        saving=true;error=""
        scope.launch{
            val result=viewModel.deleteFarmerPayment(receipt)
            saving=false
            if(result==null)onDismiss() else error=result
        }
    }){Text(L("Delete"))}},dismissButton={TextButton(enabled=!saving,onClick=onDismiss){Text(L("Cancel"))}})
}
