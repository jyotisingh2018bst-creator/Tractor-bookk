package com.example.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.*
import com.example.viewmodel.TractorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

private val titles=mapOf("tractor" to "ट्रैक्टर प्रबंधन","driver" to "ड्राइवर प्रबंधन","booking" to "आगामी काम की बुकिंग","service" to "सर्विस और मेंटेनेंस",
    "cost" to "खर्च / वेतन / एडवांस","reminder" to "भुगतान रिमाइंडर","report" to "लाभ व विस्तृत रिपोर्ट","gps" to "GPS खेत मापन","trash" to "हटाया गया हिसाब")
private fun rupee(a:Double)=FarmerPayments.money(a)
private fun shortDate(t:Long)=SimpleDateFormat("dd MMM yyyy • HH:mm",Locale.getDefault()).format(Date(t))
private fun phoneDigits(raw:String):String? = PhoneNumbers.whatsapp(raw)

@Composable
fun BusinessScreen(viewModel:TractorViewModel,onBack:()->Unit,onHisab:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val records by viewModel.business.collectAsState()
    val entries by viewModel.entries.collectAsState()
    val histories by viewModel.histories.collectAsState()
    val diesel by viewModel.dieselExpenses.collectAsState()
    val deleted by viewModel.deletedEntries.collectAsState()
    val contacts=remember(entries){FarmerDirectory.fromEntries(entries)}
    val live=records.filterNot{it.archived}
    val dueJobs=live.count{it.kind in setOf("booking","service","reminder")&&!it.closed&&it.date<=System.currentTimeMillis()}
    var page by rememberSaveable{mutableStateOf("")}
    val reminderTarget by viewModel.reminderTarget.collectAsState()
    var selectedReminder by rememberSaveable{mutableStateOf("")}
    LaunchedEffect(reminderTarget,records){
        val target=reminderTarget
        if(target!=null){
            val record=records.firstOrNull{it.id==target && !it.archived && !it.closed}
            if(record!=null){page=record.kind;selectedReminder=record.id;viewModel.consumeReminder()}
            else if(records.isNotEmpty()){page="reminder";viewModel.consumeReminder()}
        }
    }
    var editorKind by rememberSaveable{mutableStateOf("")}
    var editorId by rememberSaveable{mutableStateOf("")}
    var billingId by rememberSaveable{mutableStateOf("")}
    var archiveId by rememberSaveable{mutableStateOf("")}
    var restoreId by rememberSaveable{mutableStateOf<Long?>(null)}
    var exportBusy by remember{mutableStateOf(false)}
    val notify=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        if(granted)BusinessReminders.rearm(context)
        viewModel.reportMessage(if(granted)"रिमाइंडर नोटिफिकेशन चालू हैं।" else "नोटिफिकेशन अनुमति नहीं मिली। रिमाइंडर ऐप में दिखेंगे।")
    }
    fun back(){if(page.isEmpty())onBack() else page=""}
    BackHandler(onBack={back()})
    Column(Modifier.fillMaxSize()){
        Row(Modifier.fillMaxWidth().padding(8.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick={back()}){Icon(Icons.Default.ArrowBack,"वापस")}
            Text(titles[page]?:"Business Tools",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
            if(page in BusinessRecord.kinds)IconButton(onClick={editorId="";editorKind=page}){Icon(Icons.Default.Add,"नया रिकॉर्ड")}
        }
        when(page){
            "gps"->GpsFieldTool(viewModel,onHisab)
            "report"->BusinessReports(entries,histories,diesel,records)
            "trash"->LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
                item{Text("V3.5 से हटाए गए हिसाब यहाँ मिलेंगे। बहाल करने पर भुगतान इतिहास भी वापस आएगा।")}
                if(deleted.isEmpty()&&records.none{it.archived})item{Text("कोई हटाया गया रिकॉर्ड नहीं।")}
                items(records.filter{it.archived},key={"business:"+it.id}){r->Card(Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp)){Text(r.name+" • "+(titles[r.kind]?:r.kind),fontWeight=FontWeight.Bold);Button(onClick={viewModel.saveBusiness(r.copy(archived=false))}){Text("रिकॉर्ड वापस लाएँ")}}}}
                items(deleted,key={it.id}){e->Card(Modifier.fillMaxWidth()){
                    Column(Modifier.padding(14.dp)){
                        Text(e.farmerName+" • "+e.village,fontWeight=FontWeight.Bold);Text("${ledgerDate(e.date)} • ${e.workType} • ${rupee(e.totalBill)}")
                        Text("हटाया: ${shortDate(e.deletedAt)}",style=MaterialTheme.typography.bodySmall)
                        Button(onClick={restoreId=e.id}){Text("हिसाब वापस लाएँ")}
                    }
                }}
            }
            ""->LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                item{
                    val month=BusinessAnalytics.profit(LedgerReports.window(LedgerReports.Period.MONTH,0),entries,histories,diesel,records)
                    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)){
                        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                            Text("इस महीने का नकद शुद्ध परिणाम",style=MaterialTheme.typography.labelLarge)
                            Text(rupee(month.net),style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.Bold)
                            Text("प्राप्त ${rupee(month.received)} • खर्च ${rupee(month.diesel+month.wages+month.other)}")
                            Text("$dueJobs रिमाइंडर / बुकिंग / सर्विस बाकी",fontWeight=FontWeight.SemiBold)
                        }
                    }
                }
                item{Button(onClick={if(Build.VERSION.SDK_INT>=33)notify.launch(Manifest.permission.POST_NOTIFICATIONS) else viewModel.reportMessage("फोन की Settings में Tractor Book notifications चालू रखें।")},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Notifications,null);Spacer(Modifier.width(8.dp));Text("रिमाइंडर नोटिफिकेशन चालू करें")}}
                item{
                    OutlinedButton(onClick={
                        if(Build.VERSION.SDK_INT>=31 && !BusinessReminders.exactAllowed(context)){
                            runCatching{context.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+context.packageName)))}
                                .onFailure{viewModel.reportMessage("फोन Settings में Alarms & reminders की अनुमति दें।")}
                        }else{BusinessReminders.rearm(context);viewModel.reportMessage("सही समय वाले रिमाइंडर चालू हैं।")}
                    },modifier=Modifier.fillMaxWidth()){Text("सही समय पर रिमाइंडर की अनुमति")}
                }
                items(titles.entries.toList()){(key,label)->Card(onClick={page=key},modifier=Modifier.fillMaxWidth()){
                    Row(Modifier.padding(15.dp),verticalAlignment=Alignment.CenterVertically){
                        Icon(when(key){"tractor"->Icons.Default.LocalShipping;"driver"->Icons.Default.Person;"booking"->Icons.Default.DateRange;"service"->Icons.Default.Build;"cost"->Icons.Default.Payments;"reminder"->Icons.Default.Notifications;"report"->Icons.Default.BarChart;"gps"->Icons.Default.LocationOn;else->Icons.Default.Restore},null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(30.dp))
                        Spacer(Modifier.width(13.dp));Text(label,modifier=Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                        Icon(Icons.Default.ChevronRight,null)
                    }
                }}
                item{OutlinedButton(onClick={
                    exportBusy=true
                    scope.launch{
                        try{
                            val f=withContext(Dispatchers.IO){File.createTempFile("TractorBook_",".xlsx",context.cacheDir).also{file->file.outputStream().use{LedgerWorkbook.write(it,entries,histories,diesel,records)}}}
                            val u=FileProvider.getUriForFile(context,context.packageName+".fileprovider",f)
                            val i=Intent(Intent.ACTION_SEND).setType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet").putExtra(Intent.EXTRA_STREAM,u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(Intent.createChooser(i,"Excel हिसाब शेयर करें"))
                        }catch(e:Exception){viewModel.reportMessage("Excel export failed: ${e.localizedMessage}")}
                        finally{exportBusy=false}
                    }
                },enabled=!exportBusy,modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text(if(exportBusy)"Excel बन रहा है…" else "पूरा हिसाब Excel (.xlsx) में शेयर करें")}}
                item{Text("Cloud: पुराने हिसाब और नए रिकॉर्ड उसी Google खाते में। शुरुआती login/restore के बाद हिसाब ऑफलाइन भी दर्ज कर सकते हैं।",style=MaterialTheme.typography.bodySmall)}
            }
            else->LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
                item{
                    Button(onClick={editorId="";editorKind=page},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Add,null);Spacer(Modifier.width(7.dp));Text("नया जोड़ें")}
                    if(page=="booking"||page=="service"||page=="reminder")Text("तय तारीख/समय पर फोन नोटिफिकेशन • बकाया पुराने होने पर भी सूची में रहेगा।",style=MaterialTheme.typography.bodySmall)
                    if(page=="reminder"){
                        Text("समय पर फोन नोटिफिकेशन आएगा। उस पर टैप करके WhatsApp खोलें और Send दबाएँ। निजी WhatsApp में अपने-आप संदेश नहीं भेजा जा सकता।",style=MaterialTheme.typography.bodySmall)
                        TextButton(onClick={
                            if(Build.VERSION.SDK_INT>=33 && ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)notify.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else runCatching{context.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,context.packageName))}
                        }){Text("नोटिफिकेशन सेटिंग")}
                        if(Build.VERSION.SDK_INT>=31 && !BusinessReminders.exactAllowed(context))TextButton(onClick={runCatching{context.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+context.packageName)))}}){Text("सही समय की अनुमति दें")}
                    }
                    if(page=="cost")Text("डीजल अलग Diesel खाते में दर्ज करें; सैलरी में पहले से दर्ज एडवांस दोबारा न जोड़ें।",style=MaterialTheme.typography.bodySmall)
                    if(page=="driver")Text("सैलरी तय राशि है। वास्तविक दिए गए वेतन/एडवांस खर्च सेक्शन में दर्ज करें।",style=MaterialTheme.typography.bodySmall)
                }
                val list=live.filter{it.kind==page}.sortedWith(compareBy<BusinessRecord>{it.id!=selectedReminder}.thenBy{it.closed}.thenBy{if(page in setOf("booking","service","reminder"))it.date else -it.date})
                if(list.isEmpty())item{Text("अभी कोई रिकॉर्ड नहीं है।")}
                items(list,key={it.id}){r->
                    Card(Modifier.fillMaxWidth()){
                        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                            if(r.id==selectedReminder)Text("रिमाइंडर",color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold)
                            Text(r.name,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)
                            if(r.village.isNotBlank()||r.phone.isNotBlank())Text(listOf(r.village,r.phone).filter{it.isNotBlank()}.joinToString(" • "))
                            if(r.detail.isNotBlank())Text(r.detail)
                            if(page !in setOf("tractor","driver"))Text(shortDate(r.date))
                            if(r.amount>0)Text((if(page=="driver")"तय मासिक सैलरी: " else "राशि: ")+rupee(r.amount))
                            if(page=="tractor"||page=="driver"){
                                val work=entries.filter{if(page=="tractor")it.tractorId==r.id else it.driverId==r.id}
                                val expenses=live.filter{it.kind=="cost"&&(if(page=="tractor")it.tractorId==r.id else it.driverId==r.id)}
                                Text("काम ${work.count{!it.isOldDue}} • बिल ${rupee(work.sumOf{it.totalBill})} • खर्च ${rupee(expenses.sumOf{it.amount})}")
                                if(page=="driver")Text("दिया वेतन: ${rupee(expenses.filter{it.name=="Salary"}.sumOf{it.amount})} • एडवांस: ${rupee(expenses.filter{it.name=="Advance"}.sumOf{it.amount})}")
                            }
                            if(page in setOf("booking","service","reminder")){
                                Text(if(r.closed)"पूर्ण" else if(r.date<=System.currentTimeMillis())"समय हो चुका है" else "आगामी",color=if(!r.closed&&r.date<=System.currentTimeMillis())MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Medium)
                            }
                            if(page=="reminder"){
                                val selected=entries.filter{it.farmerName.trim()==r.name.trim()&&it.village.trim()==r.village.trim()}
                                val due=FarmerPayments.due(selected)?:0L
                                Text("वर्तमान बकाया: ₹"+FarmerPayments.format(due))
                                Button(enabled=!r.closed&&due>0&&phoneDigits(r.phone)!=null,onClick={
                                    val text="नमस्ते ${r.name} जी, Tractor Book के हिसाब में आपका ₹${FarmerPayments.format(due)} भुगतान बाकी है। कृपया भुगतान करें। धन्यवाद।"
                                    runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://wa.me/${phoneDigits(r.phone)}?text=${Uri.encode(text)}")))}.onFailure{viewModel.reportMessage("WhatsApp नहीं खुला।")}
                                }){Text("WhatsApp में संदेश खोलें")}
                            }
                            if(page=="booking"&&!r.closed)Button(onClick={billingId=r.id}){Text("इस बुकिंग का हिसाब जोड़ें")}
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                                TextButton(onClick={editorId=r.id;editorKind=r.kind}){Text("Edit")}
                                if(page in setOf("booking","service","reminder"))TextButton(onClick={viewModel.saveBusiness(r.copy(closed=!r.closed))}){Text(if(r.closed)"फिर खोलें" else "पूर्ण करें")}
                                TextButton(onClick={archiveId=r.id}){Text("हटाएँ",color=MaterialTheme.colorScheme.error)}
                            }
                        }
                    }
                }
            }
        }
    }
    if(editorKind.isNotBlank()){
        val old=records.firstOrNull{it.id==editorId}
        key(editorKind,editorId){BusinessEditor(editorKind,old,records,contacts,{r->if(viewModel.saveBusiness(r)){editorKind="";editorId=""}},{editorKind="";editorId=""})}
    }
    records.firstOrNull{it.id==billingId}?.let{r->
        key(billingId){AddEditWorkDialog(viewModel,null,initialFarmer=FarmerContact(r.name,r.village,r.phone),booking=r,onSaved={viewModel.saveBusiness(r.copy(closed=true))},onDismiss={billingId=""})}
    }
    records.firstOrNull{it.id==archiveId}?.let{r->AlertDialog(onDismissRequest={archiveId=""},title={Text("रिकॉर्ड हटाएँ?")},text={Text(r.name)},confirmButton={TextButton(onClick={viewModel.saveBusiness(r.copy(archived=true));archiveId=""}){Text("हटाएँ")}},dismissButton={TextButton(onClick={archiveId=""}){Text("रद्द")}})}
    restoreId?.let{id->AlertDialog(onDismissRequest={restoreId=null},title={Text("हिसाब बहाल करें?")},confirmButton={Button(onClick={viewModel.restoreEntry(id);restoreId=null}){Text("बहाल करें")}},dismissButton={TextButton(onClick={restoreId=null}){Text("रद्द")}})}
}

@Composable
private fun BusinessEditor(kind:String,old:BusinessRecord?,records:List<BusinessRecord>,contacts:List<FarmerContact>,onSave:(BusinessRecord)->Unit,onClose:()->Unit){
    val context=LocalContext.current
    val timed=kind in setOf("booking","reminder","service")
    var name by rememberSaveable{mutableStateOf(old?.name?:if(kind=="cost")"Salary" else if(kind=="service")"Engine oil" else "")}
    var detail by rememberSaveable{mutableStateOf(old?.detail?:if(kind=="booking")"Rotavator" else "")}
    var village by rememberSaveable{mutableStateOf(old?.village.orEmpty())}
    var phone by rememberSaveable{mutableStateOf(old?.phone.orEmpty())}
    var amount by rememberSaveable{mutableStateOf(old?.amount?.takeIf{it>0}?.let(WorkRates::format).orEmpty())}
    var date by rememberSaveable{mutableStateOf(old?.date?:if(timed)System.currentTimeMillis()+3600000 else System.currentTimeMillis())}
    var tractor by rememberSaveable{mutableStateOf(old?.tractorId.orEmpty())}
    var driver by rememberSaveable{mutableStateOf(old?.driverId.orEmpty())}
    var error by rememberSaveable{mutableStateOf("")}
    val id=rememberSaveable{old?.id?:UUID.randomUUID().toString()}
    AlertDialog(onDismissRequest=onClose,title={Text(titles[kind].orEmpty())},text={
        Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(9.dp)){
            if(kind=="cost")BusinessChoice("खर्च का प्रकार",name,listOf("Salary" to "वेतन","Advance" to "एडवांस","Repair" to "मरम्मत","Service" to "सर्विसिंग","Other" to "अन्य खर्च")){name=it}
            else if(kind=="service")BusinessChoice("सर्विस",name,listOf("Engine oil","Filter","Tyre","Greasing","General service","Repair","Other").map{it to it}){name=it}
            else OutlinedTextField(name,{name=it.take(100)},label={Text(if(kind=="tractor")"ट्रैक्टर नंबर / नाम" else if(kind=="driver")"ड्राइवर नाम" else "किसान नाम")},singleLine=true,modifier=Modifier.fillMaxWidth())
            if(kind in setOf("booking","reminder","driver")){
                if(kind!="driver"&&contacts.isNotEmpty()){
                    val matches=contacts.filter{name.isBlank()||it.name.contains(name,ignoreCase=true)}.take(8)
                    matches.forEach{c->TextButton(onClick={name=c.name;village=c.village;phone=c.mobile}){Text(c.name+" • "+c.village)}}
                }
                OutlinedTextField(village,{village=it.take(100)},label={Text("गांव")},singleLine=true,modifier=Modifier.fillMaxWidth())
                CountryPhoneField(phone,{phone=it},"मोबाइल")
            }
            if(kind=="booking")BusinessChoice("काम",detail,WorkRates.types.map{it to it}){detail=it}
            else OutlinedTextField(detail,{detail=it.take(240)},label={Text("विवरण / नोट")},modifier=Modifier.fillMaxWidth())
            if(kind in setOf("cost","driver","service"))OutlinedTextField(amount,{amount=it},label={Text(if(kind=="driver")"तय मासिक वेतन ₹" else if(kind=="service")"अनुमानित खर्च ₹ (वास्तविक खर्च अलग)" else "दिया गया खर्च ₹")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,modifier=Modifier.fillMaxWidth())
            if(kind!="tractor"&&kind!="driver"){
                LedgerDateField("तारीख",date){d->val c=Calendar.getInstance().apply{timeInMillis=date};date=BusinessAnalytics.atHour(d,c.get(Calendar.HOUR_OF_DAY),c.get(Calendar.MINUTE))}
                if(timed)OutlinedButton(onClick={val c=Calendar.getInstance().apply{timeInMillis=date};TimePickerDialog(context,{_,h,m->date=BusinessAnalytics.atHour(date,h,m)},c.get(Calendar.HOUR_OF_DAY),c.get(Calendar.MINUTE),true).show()},modifier=Modifier.fillMaxWidth()){Text("समय: "+SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date(date)))}
            }
            if(kind in setOf("booking","cost","service"))AssignmentFields(records,tractor,driver,{tractor=it},{driver=it})
            if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={Button(onClick={
        val a=HisabInput.amount(amount,true)
        val r=BusinessRecord(id,kind,name.trim(),detail.trim(),village.trim(),PhoneNumbers.saved(phone),date,a?:-1.0,tractor,driver,old?.closed?:false)
        if(!r.valid()||(kind=="reminder"&&phoneDigits(phone)==null)){error="नाम, रकम, मोबाइल या विवरण सही भरें।"}else onSave(r)
    }){Text("सेव करें")}},dismissButton={TextButton(onClick=onClose){Text("रद्द")}})
}

@Composable
private fun BusinessReports(entries:List<WorkEntryEntity>,histories:Map<Long,List<PaymentEvent>>,diesel:List<DieselExpense>,records:List<BusinessRecord>){
    val now=Calendar.getInstance()
    var period by rememberSaveable{mutableStateOf("Month")}
    var offset by rememberSaveable{mutableStateOf(0)}
    var seasonYear by rememberSaveable{mutableStateOf(now.get(Calendar.YEAR)-if(now.get(Calendar.MONTH)<3)1 else 0)}
    var group by rememberSaveable{mutableStateOf("Village")}
    val window=when(period){"Rabi"->BusinessAnalytics.season(seasonYear,true);"Kharif"->BusinessAnalytics.season(seasonYear,false);"Week"->LedgerReports.window(LedgerReports.Period.WEEK,offset);"Year"->LedgerReports.window(LedgerReports.Period.YEAR,offset);else->LedgerReports.window(LedgerReports.Period.MONTH,offset)}
    val p=BusinessAnalytics.profit(window,entries,histories,diesel,records)
    val names=records.associateBy{it.id}
    val jobs=entries.filter{window.contains(it.date)}
    val grouped=jobs.groupBy{when(group){"Tractor"->names[it.tractorId]?.name?: "बिना ट्रैक्टर";"Driver"->names[it.driverId]?.name?:"बिना ड्राइवर";else->it.village.ifBlank{"गांव नहीं लिखा"}}}.toList().sortedByDescending{(_,v)->v.sumOf{it.totalBill}}
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        item{
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                listOf("Week" to "सप्ताह","Month" to "महीना","Year" to "साल","Rabi" to "रबी","Kharif" to "खरीफ").forEach{(k,v)->FilterChip(selected=period==k,onClick={period=k;offset=0},label={Text(v)})}
            }
            Row(verticalAlignment=Alignment.CenterVertically){
                IconButton(onClick={if(period in setOf("Rabi","Kharif"))seasonYear-- else offset--}){Icon(Icons.Default.ChevronLeft,"पिछला")}
                Text(ledgerDate(window.start)+" – "+ledgerDate(window.endExclusive-1),modifier=Modifier.weight(1f),fontWeight=FontWeight.Bold)
                IconButton(onClick={if(period in setOf("Rabi","Kharif"))seasonYear++ else offset++}){Icon(Icons.Default.ChevronRight,"अगला")}
            }
            Card(Modifier.fillMaxWidth()){
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                    Text("नकद लाभ / हानि",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
                    Text(rupee(p.net),style=MaterialTheme.typography.headlineMedium,color=if(p.net<0)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    listOf("नया काम का बिल" to p.billed,"प्राप्त भुगतान (भुगतान तिथि)" to p.received,"डीजल" to p.diesel,"वेतन व एडवांस" to p.wages,"मरम्मत व अन्य खर्च" to p.other,"जोड़ा गया पुराना बकाया" to p.oldDues).forEach{(label,v)->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(label);Text(rupee(v),fontWeight=FontWeight.Medium)}}
                    Text("शुद्ध परिणाम = रिकॉर्ड किए गए प्राप्त भुगतान − वास्तविक खर्च। बिना तारीख के पुराने भुगतान इसमें नहीं गिने जाते।",style=MaterialTheme.typography.bodySmall)
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){listOf("Village" to "गांव","Tractor" to "ट्रैक्टर","Driver" to "ड्राइवर").forEach{(k,v)->FilterChip(selected=group==k,onClick={group=k},label={Text(v)})}}
        }
        if(grouped.isEmpty())item{Text("इस अवधि में कोई हिसाब नहीं।")}
        items(grouped){(name,list)->
            Card(Modifier.fillMaxWidth()){
                Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Text(name,fontWeight=FontWeight.Bold);Text("${list.count{!it.isOldDue}} काम • ${list.sumOf{it.durationMinutes}} मिनट • ${WorkRates.format(list.sumOf{it.areaBigha})} बीघा")
                    Text("बिल ${rupee(list.sumOf{it.totalBill})} • जमा ${rupee(list.sumOf{it.paidAmount})}")
                    val due=list.groupBy{it.farmerName.trim() to it.village.trim()}.values.sumOf{(FarmerPayments.due(it)?:0L)/100.0}
                    Text("बकाया ${rupee(due)}",fontWeight=FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun GpsFieldTool(viewModel:TractorViewModel,onHisab:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val points=remember{mutableStateListOf<FieldAreaMath.Point>()}
    var unit by rememberSaveable{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var status by remember{mutableStateOf("")}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){r->status=if(r[Manifest.permission.ACCESS_FINE_LOCATION]==true)"अब खेत के कोने पर GPS पॉइंट जोड़ें।" else "सटीक लोकेशन की अनुमति जरूरी है।"}
    val area=FieldAreaMath.squareMeters(points.toList())
    val unitValue=HisabInput.amount(unit)
    val bigha=if(area!=null&&unitValue!=null)FieldAreaMath.bigha(area,unitValue) else null
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text("खेत की सीमा के कोनों पर क्रम से चलें और हर कोने पर पॉइंट जोड़ें। कम से कम 3 अलग पॉइंट चाहिए।",style=MaterialTheme.typography.bodyMedium)
        Button(onClick={
            if(ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))}
            else {
                busy=true;status="GPS लोकेशन ली जा रही है…"
                scope.launch{
                    try{
                        val p=capturePosition(context);val point=FieldAreaMath.Point(p.lat,p.lng,p.accuracy)
                        if(!FieldAreaMath.valid(point))status="GPS सटीकता ${p.accuracy.toInt()}m है। खुले स्थान में दोबारा कोशिश करें (25m या बेहतर)।"
                        else{points.add(point);status="पॉइंट ${points.size} • सटीकता ±${p.accuracy.toInt()}m"}
                    }catch(e:Exception){status=e.localizedMessage?:"GPS नहीं मिला।"}finally{busy=false}
                }
            }
        },enabled=!busy&&points.size<200,modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.AddLocation,null);Spacer(Modifier.width(6.dp));Text(if(busy)"GPS मिल रहा है…" else "इस कोने का GPS पॉइंट जोड़ें")}
        if(status.isNotEmpty())Text(status)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onClick={if(points.isNotEmpty())points.removeAt(points.lastIndex)},enabled=!busy&&points.isNotEmpty()){Text("पिछला हटाएँ")};OutlinedButton(onClick={points.clear();status=""},enabled=!busy){Text("फिर शुरू")}}
        Card(Modifier.fillMaxWidth()){
            Column(Modifier.padding(12.dp)){
                Canvas(Modifier.fillMaxWidth().height(180.dp).background(MaterialTheme.colorScheme.surfaceVariant)){
                    if(points.isNotEmpty()){
                        val minX=points.minOf{it.lon};val maxX=points.maxOf{it.lon};val minY=points.minOf{it.lat};val maxY=points.maxOf{it.lat}
                        val dots=points.map{Offset((16+(it.lon-minX)/(maxX-minX).coerceAtLeast(0.0000001)*(size.width-32)).toFloat(),(16+(maxY-it.lat)/(maxY-minY).coerceAtLeast(0.0000001)*(size.height-32)).toFloat())}
                        dots.zipWithNext().forEach{(a,b)->drawLine(Color(0xFF2E7D32),a,b,4f)}
                        if(dots.size>=3)drawLine(Color(0xFF2E7D32),dots.last(),dots.first(),4f)
                        dots.forEach{drawCircle(Color(0xFF1B5E20),6f,it)}
                    }
                }
                Text("${points.size} GPS पॉइंट",fontWeight=FontWeight.Bold)
                Text(if(area!=null)"अनुमानित क्षेत्रफल: %.1f m² • %.3f acre".format(Locale.US,area,FieldAreaMath.acres(area)) else "पॉइंट जोड़ें; सीमा न काटें।")
            }
        }
        OutlinedTextField(unit,{unit=it},label={Text("आपके क्षेत्र में 1 बीघा = कितने m²?")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.fillMaxWidth())
        if(bigha!=null){
            Text("अनुमानित %.3f बीघा".format(Locale.US,bigha),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
            Button(onClick={viewModel.useMeasurement(bigha);onHisab()},enabled=WorkRates.validArea(bigha),modifier=Modifier.fillMaxWidth()){Text("इस माप से नया हिसाब बनाएँ")}
        }
        Text("GPS माप अनुमानित है। स्थानीय बीघा का वास्तविक मान स्वयं भरें; जमीन की कानूनी पैमाइश नहीं।",style=MaterialTheme.typography.bodySmall)
    }
}
