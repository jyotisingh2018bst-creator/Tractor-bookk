package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.util.Base64
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.BusinessRecord
import com.example.data.WorkEntryEntity
import com.example.data.HisabInput
import com.example.viewmodel.TractorViewModel
import java.io.ByteArrayOutputStream

class VoiceEntryState {
    var request by mutableStateOf<String?>(null)
    var result by mutableStateOf<Pair<String,String>?>(null)
    lateinit var launch:(String)->Unit
}
val LocalVoiceEntry=staticCompositionLocalOf<VoiceEntryState>{error("Voice input unavailable")}
@Composable
fun rememberVoiceEntry(language:String):VoiceEntryState{
    val state=remember{VoiceEntryState()}
    var key by rememberSaveable{mutableStateOf<String?>(null)}
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){r->
        val k=key
        if(k!=null){
            val value=if(r.resultCode==Activity.RESULT_OK)r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty() else ""
            state.result=k to value
        }
        key=null;state.request=null
    }
    SideEffect{
        state.request=key
        state.launch={id->
            if(key==null){
                key=id;state.request=id;state.result=null
                try{
                    launcher.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE,if(language=="en")"en-IN" else "hi-IN")
                        .putExtra(RecognizerIntent.EXTRA_PROMPT,"Speak clearly • बोलकर भरें")
                        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1))
                } catch(e:Exception){key=null;state.request=null;state.result=id to ""}
            }
        }
    }
    return state
}
@Composable
fun VoiceEntryField(token:String,fields:List<Pair<String,(String)->Unit>>){
    val state=LocalVoiceEntry.current
    var expanded by remember{mutableStateOf(false)}
    var status by rememberSaveable{mutableStateOf("")}
    val result=state.result
    LaunchedEffect(result){
        if(result!=null && result.first.startsWith("$token:")){
            val i=result.first.substringAfterLast(":").toIntOrNull()
            if(result.second.isNotBlank()&&i!=null&&i in fields.indices){fields[i].second(result.second);status="बोला गया: ${result.second} • Save से पहले जांचें।"}
            else status="आवाज़ नहीं मिली या speech service उपलब्ध नहीं है।"
            state.result=null
        }
    }
    Box{
        OutlinedButton(onClick={expanded=true},enabled=state.request==null,modifier=Modifier.fillMaxWidth()){
            Icon(Icons.Default.Mic,null);Spacer(Modifier.width(7.dp));Text("बोलकर हिसाब भरें")
        }
        DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){
            fields.forEachIndexed{i,f->DropdownMenuItem(text={Text(f.first)},onClick={expanded=false;state.launch("$token:$i")})}
        }
    }
    if(status.isNotEmpty())Text(status,style=MaterialTheme.typography.bodySmall)
}
fun voiceNumber(s:String):String {
    val normalized=s.map{c->Character.digit(c,10).takeIf{it>=0}?.let{('0'+it)}?:c}.joinToString("")
    return Regex("[0-9]+(?:[.,][0-9]+)?").find(normalized)?.value?.replace(",","").orEmpty()
}
@Composable
fun BusinessChoice(label:String,value:String,choices:List<Pair<String,String>>,onChange:(String)->Unit){
    var open by remember{mutableStateOf(false)}
    Box(Modifier.fillMaxWidth()){
        OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()){
            Text("$label: ${choices.firstOrNull{it.first==value}?.second?:value.ifBlank{"नहीं चुना"}}",modifier=Modifier.weight(1f));Icon(Icons.Default.ArrowDropDown,null)
        }
        DropdownMenu(expanded=open,onDismissRequest={open=false}){
            choices.forEach{(id,name)->DropdownMenuItem(text={Text(name)},onClick={onChange(id);open=false})}
        }
    }
}
@Composable
fun AssignmentFields(records:List<BusinessRecord>,tractor:String,driver:String,onTractor:(String)->Unit,onDriver:(String)->Unit){
    fun options(kind:String,current:String)=listOf("" to "नहीं चुना")+records.filter{it.kind==kind&&(!it.archived||it.id==current)}.map{it.id to it.name}
    if(records.any{it.kind=="tractor"&&!it.archived}||tractor.isNotBlank())BusinessChoice("ट्रैक्टर",tractor,options("tractor",tractor),onTractor)
    if(records.any{it.kind=="driver"&&!it.archived}||driver.isNotBlank())BusinessChoice("ड्राइवर",driver,options("driver",driver),onDriver)
}
@Composable
fun CustomerSignatureField(signature:String,onChange:(String)->Unit){
    var open by rememberSaveable{mutableStateOf(false)}
    OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()){
        Icon(Icons.Default.Edit,null);Spacer(Modifier.width(6.dp));Text(if(signature.isEmpty())"किसान का हस्ताक्षर लें" else "हस्ताक्षर देखें / बदलें")
    }
    if(signature.isNotEmpty())TextButton(onClick={onChange("")}){Text("हस्ताक्षर हटाएँ")}
    if(open)SignatureDialog(signature,{onChange(it);open=false},{open=false})
}
@Composable
private fun SignaturePreview(value:String){
    val bitmap=remember(value){runCatching{val b=Base64.decode(value,Base64.DEFAULT);BitmapFactory.decodeByteArray(b,0,b.size)?.asImageBitmap()}.getOrNull()}
    if(bitmap!=null)Image(bitmap,"किसान का हस्ताक्षर",Modifier.fillMaxWidth().height(110.dp).background(Color.White))
}
@Composable
fun SignatureSummary(entry:WorkEntryEntity){
    if(entry.customerSignature.isBlank())return
    var open by remember{mutableStateOf(false)}
    TextButton(onClick={open=true}){Icon(Icons.Default.CheckCircle,null);Spacer(Modifier.width(4.dp));Text("किसान का हस्ताक्षर")}
    if(open)AlertDialog(onDismissRequest={open=false},title={Text("काम का हस्ताक्षर")},text={SignaturePreview(entry.customerSignature)},confirmButton={TextButton(onClick={open=false}){Text("बंद करें")}})
}
@Composable
private fun SignatureDialog(existing:String,onSave:(String)->Unit,onClose:()->Unit){
    val strokes=remember{mutableStateListOf<List<Offset>>()}
    var active by remember{mutableStateOf(emptyList<Offset>())}
    AlertDialog(onDismissRequest=onClose,title={Text("काम की पुष्टि • हस्ताक्षर")},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("किसान स्वयं बिल और काम देखकर अपनी सहमति से हस्ताक्षर करें।",style=MaterialTheme.typography.bodySmall)
            if(existing.isNotBlank()&&strokes.isEmpty()&&active.isEmpty())SignaturePreview(existing)
            Canvas(Modifier.fillMaxWidth().height(170.dp).background(Color.White).border(1.dp,Color.LightGray).pointerInput(Unit){
                fun norm(o:Offset)=Offset((o.x/size.width).coerceIn(0f,1f),(o.y/size.height).coerceIn(0f,1f))
                detectDragGestures(onDragStart={active=listOf(norm(it))},onDragEnd={if(active.size>1)strokes.add(active);active=emptyList()},onDragCancel={active=emptyList()}){change,_->change.consume();if(active.size<2000)active=active+norm(change.position)}
            }){
                (strokes.toList()+listOf(active)).forEach{line->line.zipWithNext().forEach{(a,b)->drawLine(Color.Black,Offset(a.x*size.width,a.y*size.height),Offset(b.x*size.width,b.y*size.height),strokeWidth=4f,cap=StrokeCap.Round)}}
            }
            TextButton(onClick={strokes.clear();active=emptyList()}){Text("साफ करें")}
        }
    },confirmButton={Button(enabled=strokes.isNotEmpty(),onClick={
        val bm=Bitmap.createBitmap(540,200,Bitmap.Config.RGB_565)
        val canvas=android.graphics.Canvas(bm);canvas.drawColor(android.graphics.Color.WHITE)
        val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK;strokeWidth=3.5f;strokeCap=android.graphics.Paint.Cap.ROUND}
        strokes.forEach{line->line.zipWithNext().forEach{(a,b)->canvas.drawLine(a.x*540,a.y*200,b.x*540,b.y*200,paint)}}
        val bytes=ByteArrayOutputStream();bm.compress(Bitmap.CompressFormat.JPEG,80,bytes);bm.recycle()
        val value=Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP)
        if(value.length<=64000)onSave(value)
    }){Text("हस्ताक्षर सेव")}},dismissButton={TextButton(onClick=onClose){Text("रद्द")}})
}
