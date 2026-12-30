package com.example.ui.screens

import com.example.ui.L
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
fun FarmerReceiptCard(receipt: FarmerPayments.Receipt,showFarmer: Boolean = false) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Icon(if(receipt.mode=="UPI") Icons.Default.PhoneAndroid else Icons.Default.Payments,null,tint=MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                if(showFarmer) Text(receipt.farmerName,fontWeight=FontWeight.Bold)
                Text("${ledgerDate(receipt.date)} • ${L(if(receipt.mode=="UPI") "Online / UPI" else "Cash")}",fontWeight=FontWeight.Medium)
                Text(receipt.workLabel,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(FarmerPayments.money(receipt.amount),fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
        }
    }
}
