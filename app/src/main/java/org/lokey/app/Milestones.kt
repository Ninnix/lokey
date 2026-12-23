package org.lokey.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.icu.text.CompactDecimalFormat
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

internal class Milestones(context:Context,saved:Long,private val accent:Int,private val track:Int,muted:Int):LinearLayout(context) {
    private val density=resources.displayMetrics.density
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val progress:Float
    val next:Long

    init {
        val goals=mutableListOf(0L)
        var unit=10L
        while(unit<=Long.MAX_VALUE/10) {
            goals.add(unit);goals.add(unit/2*5);goals.add(unit*5)
            unit*=10
        }
        val index=goals.indexOfFirst { it>saved }.let { if(it<0) goals.lastIndex else it }
        val first=(index-2).coerceIn(0,goals.size-5)
        next=goals[index]
        val previous=goals[index-1]
        progress=index-first-1+(saved-previous).toFloat()/(next-previous)
        val numbers=CompactDecimalFormat.getInstance(context.uiLocale(),CompactDecimalFormat.CompactStyle.SHORT)
        importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        setWillNotDraw(false)
        for(goal in goals.subList(first,first+5)) {
            val color=if(goal<=saved) KeyboardTheme.ink(accent) else if(goal==next) accent else muted
            val icon=if(goal==0L) FeelIcon.Kind.Characters else FeelIcon.Kind.Trophy
            addView(TextView(context).apply {
                text=numbers.format(goal);textSize=12f;gravity=Gravity.CENTER
                setTextColor(if(goal<=next) accent else muted)
                setPadding(0,(6*density).toInt(),0,0)
                setCompoundDrawablesWithIntrinsicBounds(null,FeelIcon(icon,(20*density).toInt(),color),null,null)
                compoundDrawablePadding=(10*density).toInt()
            },LayoutParams(0,-2,1f))
        }
    }

    override fun onDraw(canvas:Canvas) {
        super.onDraw(canvas)
        val step=width/5f
        val y=16*density
        canvas.save()
        if(layoutDirection==LAYOUT_DIRECTION_RTL) canvas.scale(-1f,1f,width/2f,0f)
        paint.strokeWidth=3*density
        paint.color=track
        canvas.drawLine(step/2,y,width-step/2,y,paint)
        paint.color=accent
        canvas.drawLine(step/2,y,step*(.5f+progress.coerceIn(0f,4f)),y,paint)
        for(i in 0..4) {
            paint.color=if(i<=progress) accent else track
            canvas.drawCircle(step*(i+.5f),y,16*density,paint)
        }
        canvas.restore()
    }
}
