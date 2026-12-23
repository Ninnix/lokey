package org.lokey.app

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.animation.PathInterpolator
import android.widget.LinearLayout
import android.widget.TextView

internal class BottomTabs(context:Context,val light:Boolean,accent:Int,open:(String)->Unit):LinearLayout(context) {
    private data class Tab(val page:String,val label:String,val icon:FeelIcon.Kind)
    private val items=listOf(
        Tab("home",context.tr("Keyboard"),FeelIcon.Kind.Keyboard),
        Tab("feel",context.tr("Feel"),FeelIcon.Kind.Sliders),
        Tab("models",context.tr("Models"),FeelIcon.Kind.Layers),
        Tab("lab",context.tr("Try it"),FeelIcon.Kind.Speed)
    )
    private val highlight=if(light) Color.rgb(172,57,0) else Color.rgb(255,116,117)
    private val muted=if(light) Color.rgb(104,105,103) else Color.rgb(166,167,164)
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=accent }
    private var selected=-1
    private var position=0f
    private var inset=0f
    private var slide:ValueAnimator?=null
    private fun dp(value:Int)=(value*resources.displayMetrics.density).toInt()

    init {
        isBaselineAligned=false
        setPadding(dp(12),0,dp(12),0)
        val ripple=ColorStateList.valueOf((accent and 0xffffff) or 0x22000000)
        for(item in items) {
            addView(object:TextView(context) {
                override fun onDraw(canvas:Canvas) {
                    val saved=canvas.save()
                    canvas.translate(0f,inset)
                    super.onDraw(canvas)
                    canvas.restoreToCount(saved)
                }
            }.apply {
                text=item.label;gravity=Gravity.TOP or Gravity.CENTER_HORIZONTAL;maxLines=2
                compoundDrawablePadding=dp(2)
                setAutoSizeTextTypeUniformWithConfiguration(9,12,1,TypedValue.COMPLEX_UNIT_SP)
                isFocusable=true
                background=RippleDrawable(ripple,null,GradientDrawable().apply {
                    setColor(Color.WHITE);cornerRadius=dp(16).toFloat()
                })
                setOnClickListener { open(item.page) }
            },LayoutParams(0,dp(68),1f))
        }
    }

    fun select(page:String) {
        val next=items.indexOfFirst { it.page==page }
        if(next<0 || next==selected) return
        for((i,item) in items.withIndex()) {
            if(selected!=-1 && i!=selected && i!=next) continue
            val active=i==next
            val color=if(active) highlight else muted
            val icon=FeelIcon(item.icon,dp(if(active) 24 else 22),color,1.8f)
            (getChildAt(i) as TextView).apply {
                isSelected=active
                typeface=if(active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(color)
                setPadding(dp(2),dp(if(active) 0 else 2),dp(2),dp(10))
                setCompoundDrawablesRelativeWithIntrinsicBounds(null,icon,null,null)
            }
        }
        selected=next
        slide?.cancel()
        if(!isLaidOut || !isShown || !ValueAnimator.areAnimatorsEnabled()) {
            position=next.toFloat();invalidate()
            return
        }
        slide=ValueAnimator.ofFloat(position,next.toFloat()).apply {
            duration=300;interpolator=PathInterpolator(.22f,.82f,.22f,1f)
            addUpdateListener { position=it.animatedValue as Float;invalidate() }
            start()
        }
    }

    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int) {
        super.onLayout(changed,l,t,r,b)
        // TextView centers just the text. Center the icons and labels together on a common baseline.
        val offset=(0 until childCount).minOf { i ->
            val tab=getChildAt(i) as TextView
            tab.height-tab.compoundPaddingTop-tab.compoundPaddingBottom-(tab.layout?.height ?: 0)
        }.coerceAtLeast(0)*.5f
        if(offset!=inset) {
            inset=offset
            for(i in 0 until childCount) getChildAt(i).invalidate()
        }
    }

    override fun dispatchDraw(canvas:Canvas) {
        super.dispatchDraw(canvas)
        // Interpolate between actual centers so resizing and RTL keep the line under its tab.
        val i=position.toInt()
        fun center(index:Int)=getChildAt(index).let { (it.left+it.right)*.5f }
        val x=center(i)+(center(minOf(i+1,childCount-1))-center(i))*(position-i)
        val y=height-dp(8).toFloat()
        val half=dp(13);val radius=dp(2).toFloat()
        canvas.drawRoundRect(x-half,y-radius,x+half,y+radius,radius,radius,pen)
    }

    override fun onDetachedFromWindow() {
        slide?.cancel();position=selected.toFloat()
        super.onDetachedFromWindow()
    }
}
