package com.nexora.editing

import org.junit.Assert.*
import org.junit.Test

class CubeLutTest {
    private fun table(domain: String = "", transform: (Int,Int,Int)->String): String = buildString {
        appendLine("TITLE \"Color study\"")
        appendLine("LUT_3D_SIZE 2")
        if(domain.isNotEmpty()) appendLine(domain)
        for(b in 0..1) for(g in 0..1) for(r in 0..1) appendLine(transform(r,g,b))
    }
    @Test fun identityInterpolatesEightCornersAndPreservesAlpha() {
        val lut=CubeLut.parse(table { r,g,b -> "$r $g $b" }.reader())
        val original=intArrayOf(0x71000000,0x7f4192d3,0x20ffffff,0x00334455)
        val pixels=original.clone()
        lut.apply(pixels,1f)
        assertArrayEquals(original,pixels)
    }
    @Test fun swappedChannelsStrengthAndDomainAreApplied() {
        val swap=CubeLut.parse(table { r,g,b -> "$b $g $r" }.reader())
        val data=intArrayOf(0x7fff8000)
        swap.apply(data,.5f)
        assertEquals(0x7f808080,data[0])
        val domain=CubeLut.parse(table("DOMAIN_MIN 0.25 0.25 0.25\nDOMAIN_MAX 0.75 0.75 0.75") { r,g,b -> "$r $g $b" }.reader())
        val ends=intArrayOf(0xff0080ffL.toInt())
        domain.apply(ends,1f)
        assertEquals(0xff0081ffL.toInt(),ends[0])
    }
    @Test fun malformedTablesDoNotProduceAnEdit() {
        val identity=table { r,g,b -> "$r $g $b" }
        val invalid=listOf("LUT_1D_SIZE 2", "LUT_3D_SIZE 128", "LUT_3D_SIZE 2\n0 0 0",identity+"0 0 0",
            identity.replace("1 1 1","1 NaN 1"),identity.replace("LUT_3D_SIZE 2","DOMAIN_MIN 1 1 1\nLUT_3D_SIZE 2"))
        for(text in invalid) assertThrows(IllegalArgumentException::class.java) {CubeLut.parse(text.reader())}
    }
}
