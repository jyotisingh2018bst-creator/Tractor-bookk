package com.example.data

import java.util.UUID
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.*

data class BusinessRecord(
    val id:String=UUID.randomUUID().toString(),val kind:String,val name:String,
    val detail:String="",val village:String="",val phone:String="",val date:Long=System.currentTimeMillis(),
    val amount:Double=0.0,val tractorId:String="",val driverId:String="",val closed:Boolean=false,val archived:Boolean=false
) {
    fun valid()=id.matches(Regex("[A-Za-z0-9_-]{1,60}")) && kind in kinds &&
        name.isNotBlank() && name.length<=100 && detail.length<=240 && village.length<=100 && phone.length<=25 &&
        tractorId.length<=60 && driverId.length<=60 && date>0 && amount.isFinite() && amount in 0.0..100000000.0 && (kind!="cost" || amount>0)
    fun toMap():Map<String,Any> = mapOf("id" to id,"kind" to kind,"name" to name,"detail" to detail,"village" to village,"phone" to phone,
        "date" to date,"amount" to amount,"tractorId" to tractorId,"driverId" to driverId,"closed" to closed,"archived" to archived)
    companion object {
        val kinds=setOf("tractor","driver","booking","cost","service","reminder")
        fun parse(m:Map<*,*>):BusinessRecord?=runCatching {
            fun str(k:String)=m[k] as? String ?: ""
            BusinessRecord(str("id"),str("kind"),str("name"),str("detail"),str("village"),str("phone"),
                (m["date"] as? Number)?.toLong()?:0L,(m["amount"] as? Number)?.toDouble()?:0.0,
                str("tractorId"),str("driverId"),m["closed"]==true,m["archived"]==true).takeIf{it.valid()}
        }.getOrNull()
        fun parseAll(raw:Any?):List<BusinessRecord> =(raw as? Map<*,*>)?.values?.mapNotNull{(it as? Map<*,*>)?.let(::parse)}?.sortedByDescending{it.date}.orEmpty()
    }
}
object BusinessAnalytics {
    data class Profit(val billed:Double,val received:Double,val diesel:Double,val wages:Double,val other:Double,val net:Double,val oldDues:Double)
    fun profit(window:LedgerReports.Window,entries:List<WorkEntryEntity>,history:Map<Long,List<PaymentEvent>>,diesel:List<DieselExpense>,records:List<BusinessRecord>):Profit {
        val r=LedgerReports.calculate(window,entries,history,diesel)
        val costs=records.filter{it.kind=="cost" && !it.archived && window.contains(it.date)}
        val wages=costs.filter{it.name in setOf("Salary","Advance")}.sumOf{it.amount}
        val other=costs.filterNot{it.name in setOf("Salary","Advance")}.sumOf{it.amount}
        return Profit(r.billed,r.received,r.diesel,wages,other,r.received-r.diesel-wages-other,r.oldDuesAdded)
    }
    fun season(year:Int,rabi:Boolean,zone:TimeZone=TimeZone.getDefault()):LedgerReports.Window {
        fun date(y:Int,m:Int)=Calendar.getInstance(zone).apply{clear();set(y,m,1,0,0,0)}.timeInMillis
        return if(rabi) LedgerReports.Window(date(year,Calendar.OCTOBER),date(year+1,Calendar.APRIL)) else LedgerReports.Window(date(year,Calendar.APRIL),date(year,Calendar.OCTOBER))
    }
    fun atHour(date:Long,hour:Int,minute:Int=0)=Calendar.getInstance().apply{
        timeInMillis=date;set(Calendar.HOUR_OF_DAY,hour);set(Calendar.MINUTE,minute);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)
    }.timeInMillis
}
object FieldAreaMath {
    data class Point(val lat:Double,val lon:Double,val accuracy:Float)
    fun valid(p:Point)=p.lat.isFinite() && p.lat in -90.0..90.0 && p.lon.isFinite() && p.lon in -180.0..180.0 && p.accuracy.isFinite() && p.accuracy in 0f..25f
    fun squareMeters(points:List<Point>):Double? {
        if(points.size !in 3..200 || points.any{!valid(it)}) return null
        val lat=points.map{it.lat}.average();val r=6371008.8
        val xy=points.map{p->Pair(Math.toRadians(((p.lon-points.first().lon+540)%360)-180)*r*cos(Math.toRadians(lat)),Math.toRadians(p.lat-lat)*r)}
        if(xy.any{hypot(it.first,it.second)>20000})return null
        fun cross(a:Pair<Double,Double>,b:Pair<Double,Double>,c:Pair<Double,Double>)=(b.first-a.first)*(c.second-a.second)-(b.second-a.second)*(c.first-a.first)
        var sum=0.0
        for(i in xy.indices){
            val a=xy[i];val b=xy[(i+1)%xy.size]
            if(hypot(a.first-b.first,a.second-b.second)<1.0)return null
            sum+=a.first*b.second-b.first*a.second
            for(j in i+1 until xy.size){
                val j2=(j+1)%xy.size
                if(j==(i+1)%xy.size || j2==i)continue
                val c=xy[j];val d=xy[j2]
                if(cross(a,b,c)*cross(a,b,d)<0 && cross(c,d,a)*cross(c,d,b)<0)return null
            }
        }
        return (abs(sum)/2).takeIf{it.isFinite()&&it>0.5}
    }
    fun acres(m2:Double)=m2/4046.8564224
    fun bigha(m2:Double,unit:Double)=if(m2.isFinite()&&m2>0&&unit.isFinite()&&unit>0)m2/unit else null
}
