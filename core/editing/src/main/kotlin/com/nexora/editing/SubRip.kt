package com.nexora.editing

import java.util.Locale

data class Subtitle(val start:Long,val end:Long,val text:String) {
    init { require(start>=0 && end>start && text.isNotBlank() && text.length<=500) }
}

object SubRip {
    private val timing=Regex("""(\d{2,3}):(\d{2}):(\d{2})[,.](\d{3})""")
    private fun ms(text:String):Long {
        val m=requireNotNull(timing.matchEntire(text.trim())) {"Invalid subtitle timestamp"}
        val (h,min,s,frac)=m.destructured
        require(min.toInt()<60 && s.toInt()<60)
        return ((h.toLong()*60+min.toInt())*60+s.toInt())*1000+frac.toInt()
    }
    private fun stamp(ms:Long)=String.format(Locale.ROOT,"%02d:%02d:%02d,%03d",ms/3600000,(ms/60000)%60,(ms/1000)%60,ms%1000)
    fun read(s:String):List<Subtitle> {
        require(s.length<=512_000)
        val blocks=s.removePrefix("\uFEFF").replace("\r","").trim().split(Regex("\n[ \\t]*\n+"))
        require(blocks.size in 1..1200)
        return blocks.map { block ->
            val lines=block.lines()
            val i=if(lines.first().trim().toIntOrNull()!=null)1 else 0
            val pair=lines[i].split("-->")
            require(pair.size==2)
            Subtitle(ms(pair[0]),ms(pair[1]),lines.drop(i+1).joinToString("\n").trim())
        }.sortedBy {it.start}
    }
    fun write(cues:List<Subtitle>):String=cues.sortedBy {it.start}.mapIndexed {i,c->
        "${i+1}\n${stamp(c.start)} --> ${stamp(c.end)}\n${c.text}\n"
    }.joinToString("\n")
}
