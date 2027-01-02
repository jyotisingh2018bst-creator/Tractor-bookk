package com.example.data
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
object LedgerWorkbook {
    private fun date(v:Long)=SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.US).format(Date(v))
    private fun esc(v:String)=v.filter{it=='\n'||it=='\r'||it=='\t'||it.code>=32}.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&apos;")
    private fun col(i:Int):String{var n=i+1;var s="";while(n>0){n--;s=('A'+(n%26)).toString()+s;n/=26};return s}
    fun write(output:OutputStream,entries:List<WorkEntryEntity>,history:Map<Long,List<PaymentEvent>>,diesel:List<DieselExpense>,business:List<BusinessRecord>){
        val names=listOf("Hisab","Payments","Diesel","Business")
        val biz=business.associateBy{it.id}
        val w=sequenceOf(listOf("Farmer","Village","Mobile","Date","Work","Minutes","Bigha","Trolley","Rate","Bill","Paid","Balance","Tractor","Driver","Notes","Signed"))+
            entries.asSequence().map{e->listOf(e.farmerName,e.village,e.mobileNumber,date(e.date),e.workType,e.durationMinutes,e.areaBigha,e.trolleyCount,e.ratePerHour,e.totalBill,e.paidAmount,e.totalBill-e.paidAmount,biz[e.tractorId]?.name.orEmpty(),biz[e.driverId]?.name.orEmpty(),e.notes,if(e.customerSignature.isNotEmpty())"Yes" else "No")}
        val p=sequenceOf(listOf("Farmer","Village","Work","Receipt","Date","Method","Amount"))+
            entries.asSequence().flatMap{e->history[e.id].orEmpty().asSequence().map{p->listOf(e.farmerName,e.village,e.workType,p.receiptId?:p.id,date(p.date),p.mode,p.amount)}}
        val d=sequenceOf(listOf("Date","Amount","Litres","Rate per litre","Note"))+diesel.asSequence().map{listOf(date(it.date),it.amount,it.liters,it.ratePerLiter,it.note)}
        val b=sequenceOf(listOf("Type","Name","Date","Amount","Village","Phone","Details","Status","Tractor","Driver"))+
            business.asSequence().filterNot{it.archived}.map{listOf(it.kind,it.name,date(it.date),it.amount,it.village,it.phone,it.detail,if(it.closed)"Completed" else "Open",biz[it.tractorId]?.name.orEmpty(),biz[it.driverId]?.name.orEmpty())}
        val root="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
        val rel="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        val pr="http://schemas.openxmlformats.org/package/2006/relationships"
        val xml="<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
        ZipOutputStream(output).use{z->
            fun out(s:String){z.write(s.toByteArray(Charsets.UTF_8))}
            fun file(path:String,s:String){z.putNextEntry(ZipEntry(path));out(xml+s);z.closeEntry()}
            file("[Content_Types].xml","<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"+names.indices.joinToString(""){"<Override PartName=\"/xl/worksheets/sheet${it+1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"}+"</Types>")
            file("_rels/.rels","<Relationships xmlns=\"$pr\"><Relationship Id=\"rId1\" Type=\"$rel/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
            file("xl/workbook.xml","<workbook xmlns=\"$root\" xmlns:r=\"$rel\"><sheets>"+names.mapIndexed{i,n->"<sheet name=\"$n\" sheetId=\"${i+1}\" r:id=\"rId${i+1}\"/>"}.joinToString("")+"</sheets></workbook>")
            file("xl/_rels/workbook.xml.rels","<Relationships xmlns=\"$pr\">"+names.indices.joinToString(""){"<Relationship Id=\"rId${it+1}\" Type=\"$rel/worksheet\" Target=\"worksheets/sheet${it+1}.xml\"/>"}+"</Relationships>")
            listOf(w,p,d,b).forEachIndexed{index,sheet->
                z.putNextEntry(ZipEntry("xl/worksheets/sheet${index+1}.xml"));out(xml+"<worksheet xmlns=\"$root\"><sheetData>")
                sheet.forEachIndexed{i,row->
                    val n=i+1;out("<row r=\"$n\">")
                    row.forEachIndexed{j,value->val ref=col(j)+n
                        if(value is Number&&value.toDouble().isFinite())out("<c r=\"$ref\"><v>$value</v></c>")
                        else out("<c r=\"$ref\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(value.toString())}</t></is></c>")
                    };out("</row>")
                };out("</sheetData></worksheet>");z.closeEntry()
            }
        }
    }
}
