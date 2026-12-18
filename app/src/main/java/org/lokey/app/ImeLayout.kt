package org.lokey.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Region
import android.inputmethodservice.InputMethodService.Insets
import android.os.Build
import android.view.WindowInsets
import android.widget.LinearLayout

class ImeLayout(context:Context):LinearLayout(context) {
    private val fill=Paint()
    private var split=false
    init { orientation=VERTICAL;setWillNotDraw(false) }
    fun background(color:Int,split:Boolean) {
        fill.color=color;this.split=split;invalidate()
    }
    private val launcher get()=getChildAt(0) as? AppLauncher
    private val location=IntArray(2)
    private fun dp(value:Int)=(value*resources.displayMetrics.density).toInt()

    override fun onMeasure(widthSpec:Int,heightSpec:Int) {
        val panel=launcher
        if(panel==null || MeasureSpec.getMode(heightSpec)==MeasureSpec.UNSPECIFIED) {
            super.onMeasure(widthSpec,heightSpec)
            return
        }
        val width=MeasureSpec.getSize(widthSpec)
        val height=MeasureSpec.getSize(heightSpec)
        val available=(width-paddingLeft-paddingRight).coerceAtLeast(0)
        val keys=getChildAt(1) as KeyboardView
        val gap=dp(12)
        val space=(height-paddingBottom-2*gap).coerceAtLeast(0)
        val exact=MeasureSpec.makeMeasureSpec(available,MeasureSpec.EXACTLY)
        val limit=maxOf(space/2,space-panel.minimumHeight)
        keys.measure(exact,
            MeasureSpec.makeMeasureSpec(limit,MeasureSpec.AT_MOST))
        panel.measure(MeasureSpec.makeMeasureSpec((available-2*gap).coerceIn(0,dp(520)),MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(space-keys.measuredHeight,MeasureSpec.AT_MOST))
        setMeasuredDimension(width,height)
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int) {
        val panel=launcher
        if(panel==null) { super.onLayout(changed,l,t,r,b);return }
        val x=(width+paddingLeft-paddingRight-panel.measuredWidth)/2
        panel.layout(x,dp(12),x+panel.measuredWidth,dp(12)+panel.measuredHeight)
        val keys=getChildAt(1) as KeyboardView
        val bottom=height-paddingBottom
        val top=bottom-keys.measuredHeight
        keys.layout(paddingLeft,top,width-paddingRight,bottom)
        val strip=panel.recentStrip
        strip.measure(MeasureSpec.makeMeasureSpec(keys.shortcutWidth.toInt(),MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(keys.shortcutHeight.toInt(),MeasureSpec.EXACTLY))
        strip.layout(paddingLeft,top,paddingLeft+strip.measuredWidth,top+strip.measuredHeight)
    }
    // Reserve only the keyboard in the host app. The gap belongs to the host.
    fun launcherInsets(out:Insets) {
        val panel=launcher ?: return
        getLocationInWindow(location)
        val x=location[0];val y=location[1]
        val top=y+getChildAt(1).top
        out.contentTopInsets=top;out.visibleTopInsets=top
        out.touchableInsets=Insets.TOUCHABLE_INSETS_REGION
        out.touchableRegion.set(x,top,x+width,y+height)
        out.touchableRegion.op(x+panel.left,y+panel.top,x+panel.right,y+panel.bottom,Region.Op.UNION)
    }
    override fun onDraw(canvas:Canvas) {
        val top=if(launcher!=null) getChildAt(1).top else 0
        if(!split) canvas.drawRect(0f,top.toFloat(),width.toFloat(),height.toFloat(),fill)
        else {
            val bottom=(height-paddingBottom).toFloat()
            canvas.drawRect(0f,top.toFloat(),paddingLeft.toFloat(),bottom,fill)
            canvas.drawRect((width-paddingRight).toFloat(),top.toFloat(),width.toFloat(),bottom,fill)
            canvas.drawRect(0f,bottom,width.toFloat(),height.toFloat(),fill)
        }
    }
    override fun onApplyWindowInsets(insets:WindowInsets):WindowInsets {
        val left:Int;val right:Int;val bottom:Int
        if(Build.VERSION.SDK_INT>=30) {
            val safe=insets.getInsets(WindowInsets.Type.navigationBars() or WindowInsets.Type.captionBar() or WindowInsets.Type.displayCutout())
            left=safe.left;right=safe.right;bottom=safe.bottom
        } else {
            val cutout=insets.displayCutout
            left=maxOf(insets.systemWindowInsetLeft,cutout?.safeInsetLeft ?: 0)
            right=maxOf(insets.systemWindowInsetRight,cutout?.safeInsetRight ?: 0)
            bottom=maxOf(insets.systemWindowInsetBottom,cutout?.safeInsetBottom ?: 0)
        }
        // Ancestors may already consume navigation insets on older Android versions.
        if(paddingLeft!=left || paddingRight!=right || paddingBottom!=bottom) setPadding(left,0,right,bottom)
        return insets
    }
}
