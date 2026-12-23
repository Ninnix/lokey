package org.lokey.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import android.view.animation.DecelerateInterpolator

internal class SpeedGauge(context:Context,private val accent:Int):View(context) {
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap=Paint.Cap.ROUND }
    private val dark=Color.rgb(28,29,30)
    private val cream=Color.rgb(245,240,231)
    private var sweep=1f
    private var animation:ValueAnimator?=null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if(!ValueAnimator.areAnimatorsEnabled()) return
        animation=ValueAnimator.ofFloat(0f,1.12f,1f).apply {
            duration=760;interpolator=DecelerateInterpolator()
            addUpdateListener { sweep=it.animatedValue as Float;invalidate() }
            start()
        }
    }
    override fun onDetachedFromWindow() {
        animation?.cancel();super.onDetachedFromWindow()
    }
    override fun onDraw(canvas:Canvas) {
        val scale=minOf(width,height)/64f
        canvas.save()
        canvas.translate(width/2f,height/2f);canvas.scale(scale,scale)
        pen.style=Paint.Style.FILL;pen.color=dark
        canvas.drawCircle(0f,0f,31f,pen)
        canvas.save()
        canvas.rotate(-125f)
        for(i in 0..10) {
            pen.color=if(i<8) cream else accent
            pen.strokeWidth=if(i%2==0) 3f else 1.6f
            canvas.drawLine(0f,-24f,0f,if(i%2==0) -19f else -21f,pen)
            canvas.rotate(25f)
        }
        canvas.restore()
        canvas.save()
        canvas.rotate(-125f+184f*sweep)
        pen.color=accent;pen.strokeWidth=3.5f
        canvas.drawLine(0f,5f,0f,-17f,pen)
        canvas.drawCircle(0f,0f,5.5f,pen)
        pen.color=dark;canvas.drawCircle(0f,0f,2f,pen)
        canvas.restore()
        pen.color=cream;pen.strokeWidth=2.5f
        canvas.drawLine(-6f,19f,6f,19f,pen)
        canvas.restore()
    }
}
