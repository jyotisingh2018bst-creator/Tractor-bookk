package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.DieselExpense
import com.example.data.FarmerPayments
import com.example.data.LedgerReports
import com.example.data.PaymentEvent
import com.example.data.WorkEntryEntity
import com.example.data.WorkRates
import com.example.ui.L
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun HomeReports(entries: List<WorkEntryEntity>, histories: Map<Long,List<PaymentEvent>>, expenses: List<DieselExpense>) {
    var choice by rememberSaveable { mutableStateOf(LedgerReports.Period.WEEK.name) }
    var offset by rememberSaveable { mutableStateOf(0) }
    var showBreakdown by rememberSaveable { mutableStateOf(true) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while(true) { delay(60_000L); now=System.currentTimeMillis() }
    }
    val period = LedgerReports.Period.valueOf(choice)
    val zone=TimeZone.getDefault()
    val window=remember(period,offset,now,zone.id) { LedgerReports.window(period,offset,now,zone) }
    val report=remember(entries,histories,expenses,window) { LedgerReports.calculate(window,entries,histories,expenses) }
    val dateRange=remember(window,period,zone.id) {
        val formatter=SimpleDateFormat(when(period) {
            LedgerReports.Period.MONTH -> "MMMM yyyy"
            LedgerReports.Period.YEAR -> "yyyy"
            LedgerReports.Period.WEEK -> "dd MMM yyyy"
        },Locale.getDefault()).apply { timeZone=zone }
        if(period==LedgerReports.Period.WEEK) formatter.format(Date(window.start))+" – "+formatter.format(Date(window.endExclusive-1))
        else formatter.format(Date(window.start))
    }
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(L("Work and payment reports"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
        Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    listOf(LedgerReports.Period.WEEK to "Weekly",LedgerReports.Period.MONTH to "Monthly",LedgerReports.Period.YEAR to "Yearly").forEach { (p,label) ->
                        FilterChip(selected=period==p,onClick={choice=p.name;offset=0},label={Text(L(label))})
                    }
                }
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    IconButton(onClick={offset--},enabled=offset>-5200) { Icon(Icons.Default.ChevronLeft,L("Previous period")) }
                    Text(dateRange,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,textAlign=TextAlign.Center,fontWeight=FontWeight.SemiBold)
                    IconButton(onClick={offset++},enabled=offset<0) { Icon(Icons.Default.ChevronRight,L("Next period")) }
                }
                if(offset<0) TextButton(onClick={offset=0},modifier=Modifier.align(Alignment.CenterHorizontally)) { Text(L("Current period")) }
            }
        }
        Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Agriculture,null,tint=MaterialTheme.colorScheme.primary)
                    Text(L("Work report"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                }
                Text(L("Work bill"),style=MaterialTheme.typography.labelLarge)
                Text(FarmerPayments.money(report.billed),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                HorizontalDivider()
                ReportLine("Jobs recorded",report.jobs.toString())
                ReportLine("Farmers served",report.farmers.toString())
                ReportLine("Total time",timeLabel(report.minutes))
                ReportLine("Total Bigha",WorkRates.format(report.bigha))
                ReportLine("Total trolley",report.trolleys.toString())
                HorizontalDivider()
                if(report.oldDuesAdded>0) ReportLine("Old dues added",FarmerPayments.money(report.oldDuesAdded))
                ReportLine("Paid on these records",FarmerPayments.money(report.workPaid))
                ReportLine("Pending on these records",FarmerPayments.money(report.workDue),emphasize=true)
                if(report.workAdvance>0) ReportLine("Advance",FarmerPayments.money(report.workAdvance))
                Text(L("Job balances are current, not limited to payment dates."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(report.workTypes.isNotEmpty()) {
                    HorizontalDivider()
                    TextButton(onClick={showBreakdown=!showBreakdown},modifier=Modifier.fillMaxWidth()) {
                        Text(L("Work-wise Breakdown"),Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                        Icon(if(showBreakdown) Icons.Default.ExpandLess else Icons.Default.ExpandMore,null)
                    }
                    if(showBreakdown) report.workTypes.forEach { part ->
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(if(part.workType in WorkRates.types) L(part.workType) else part.workType,style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.Medium)
                                val quantities=listOfNotNull(
                                    "${part.jobs} ${L("Jobs recorded")}",
                                    if(part.minutes>0) timeLabel(part.minutes) else null,
                                    if(part.bigha>0) "${WorkRates.format(part.bigha)} ${L("Bigha")}" else null,
                                    if(part.trolleys>0) "${part.trolleys} ${L("Trolley")}" else null)
                                Text(quantities.joinToString(" • "),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(FarmerPayments.money(part.billed),fontWeight=FontWeight.SemiBold)
                        }
                    }
                } else Text(L("No entries"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Payments,null,tint=MaterialTheme.colorScheme.primary)
                    Text(L("Payment report"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                }
                Text(L("Received in period"),style=MaterialTheme.typography.labelLarge)
                Text(FarmerPayments.money(report.received),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                HorizontalDivider()
                ReportLine("Cash",FarmerPayments.money(report.cash))
                ReportLine("Online",FarmerPayments.money(report.online))
                ReportLine("Payment count",report.paymentCount.toString())
                HorizontalDivider()
                ReportLine("Diesel expense",FarmerPayments.money(report.diesel))
                ReportLine("Diesel litres",WorkRates.format(report.dieselLitres))
                ReportLine("Received minus diesel",FarmerPayments.money(report.receivedMinusDiesel),emphasize=true)
                Text(L("Payments use the actual received date, even for older jobs."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(report.undatedWorkPayments>0.005) ReportLine("Undated payments on these jobs",FarmerPayments.money(report.undatedWorkPayments))
                Text(L("Old payments without dates are not counted in this payment report."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ReportLine(label: String, value: String, emphasize: Boolean = false) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(L(label),modifier=Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium,
            color=MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value,style=MaterialTheme.typography.bodyMedium,fontWeight=if(emphasize) FontWeight.Bold else FontWeight.Medium,
            textAlign=TextAlign.End,color=if(emphasize) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

private fun timeLabel(minutes: Long) = "${minutes/60}h ${minutes%60}m"
