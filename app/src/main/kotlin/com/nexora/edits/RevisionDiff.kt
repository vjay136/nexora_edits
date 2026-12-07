package com.nexora.edits

import org.json.JSONArray
import org.json.JSONObject

internal data class FieldChange(val field:String,val before:String,val after:String)
internal data class RevisionDiff(val changes:List<FieldChange>,val truncated:Boolean)
private object Missing

internal fun compareDocuments(before:JSONObject,after:JSONObject,limit:Int=100):RevisionDiff {
    require(limit in 1..500)
    val changes=mutableListOf<FieldChange>()
    var truncated=false
    fun text(value:Any?):String=when(value){
        Missing->"Missing"
        null,JSONObject.NULL->"None"
        is JSONArray->"${value.length()} items"
        is JSONObject->"${value.length()} fields"
        else->value.toString().replace(Regex("[\\p{Cntrl}]")," ").take(100)
    }
    fun visit(path:String,left:Any?,right:Any?,depth:Int) {
        if(truncated || left===right)return
        if(depth<12 && left is JSONObject && right is JSONObject){
            val keys=(left.keys().asSequence().toSet()+right.keys().asSequence().toSet()).sorted()
            for(key in keys){visit(if(path.isEmpty())key else "$path.$key",
                if(left.has(key))left.opt(key) else Missing,if(right.has(key))right.opt(key) else Missing,depth+1);if(truncated)break}
        }else if(depth<12 && left is JSONArray && right is JSONArray){
            for(i in 0 until maxOf(left.length(),right.length())){
                visit("$path[$i]",if(i<left.length())left.opt(i) else Missing,if(i<right.length())right.opt(i) else Missing,depth+1)
                if(truncated)break
            }
        }else if(left!=right && !(left is Number && right is Number && left.toDouble()==right.toDouble())){
            if(changes.size==limit)truncated=true else changes.add(FieldChange(path,text(left),text(right)))
        }
    }
    visit("",before,after,0)
    return RevisionDiff(changes,truncated)
}
