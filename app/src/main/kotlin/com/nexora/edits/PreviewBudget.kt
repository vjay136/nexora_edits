package com.nexora.edits

import android.app.ActivityManager
import android.content.Context
import android.os.PowerManager

internal data class PreviewBudget(val photoEdge:Int,val videoHeight:Int,val reason:String)

internal fun previewBudget(lowRam:Boolean,lowMemory:Boolean,thermal:Int):PreviewBudget = when {
    thermal>=PowerManager.THERMAL_STATUS_SEVERE -> PreviewBudget(640,240,"Device temperature")
    lowRam || lowMemory -> PreviewBudget(720,360,"Available memory")
    thermal>=PowerManager.THERMAL_STATUS_MODERATE -> PreviewBudget(900,360,"Device temperature")
    else -> PreviewBudget(1080,480,"Standard")
}

internal fun previewBudget(context:Context):PreviewBudget {
    val memory=context.getSystemService(ActivityManager::class.java)
    val info=ActivityManager.MemoryInfo().also(memory::getMemoryInfo)
    val power=context.getSystemService(PowerManager::class.java)
    return previewBudget(memory.isLowRamDevice,info.lowMemory,power.currentThermalStatus)
}
