package org.lokey.app

import android.app.Dialog
import android.content.Context
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.inputmethod.InputMethodManager
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*

internal fun inputWarning(context:Context,prefs:Prefs)=TextView(context).apply {
    val unit=resources.displayMetrics.density
    textSize=13f;setTextColor(if(prefs.appLight) 0xffc14300.toInt() else 0xfff05c5e.toInt())
    visibility=View.GONE
    accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE
    setPadding((12*unit).toInt(),(6*unit).toInt(),(12*unit).toInt(),0)
}

internal fun inputValidator(prefs:Prefs,input:EditText,message:String,box:View=input,changed:(String)->Unit={},valid:(String)->Boolean):()->Boolean {
    val note=inputWarning(input.context,prefs).apply { text=message }
    val group=box.parent as LinearLayout
    group.addView(note,group.indexOfChild(box)+1)
    fun highlight(show:Boolean) {
        note.visibility=if(show) View.VISIBLE else View.GONE
        val stroke=if(show) input.resources.displayMetrics.density.toInt() else 0
        (box.background as GradientDrawable).setStroke(stroke,note.currentTextColor)
        input.compoundDrawablesRelative.first()?.setTint(if(show) note.currentTextColor else input.currentHintTextColor)
    }
    input.addTextChangedListener(object:TextWatcher {
        override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) { }
        override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) { }
        override fun afterTextChanged(s:Editable) {
            val value=s.toString()
            changed(value)
            if(note.visibility==View.VISIBLE && valid(value)) highlight(false)
        }
    })
    return {
        val ok=valid(input.text.toString())
        if(!ok) {
            highlight(true)
            input.requestFocus()
            input.post {
                box.requestRectangleOnScreen(Rect(0,0,box.width,box.height+note.height))
                input.context.getSystemService(InputMethodManager::class.java).showSoftInput(input,0)
            }
        }
        ok
    }
}

class EditorSheet(context:Context,prefs:Prefs,title:String,preview:View?=null,list:ListView?=null):Dialog(context) {
    val ink=if(prefs.appLight) 0xff1c1d1e.toInt() else 0xfff5f0e7.toInt()
    val muted=if(prefs.appLight) 0xff6e6f6c.toInt() else 0xffa0a19e.toInt()
    val accent=if(prefs.appLight) 0xffff5a00.toInt() else 0xfff05c5e.toInt()
    val bg=if(prefs.appLight) 0xfff8f8f5.toInt() else 0xff171819.toInt()
    val surface=if(prefs.appLight) 0xffedede9.toInt() else 0xff292a2c.toInt()
    val body=LinearLayout(context).apply { orientation=LinearLayout.VERTICAL }
    val heading=text(title,21f).apply { typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL) }
    private val footer=LinearLayout(context)
    fun dp(value:Int)=(value*context.resources.displayMetrics.density).toInt()
    fun shape(color:Int=surface,radius:Int=12)=GradientDrawable().apply { setColor(color);cornerRadius=dp(radius).toFloat() }
    fun text(value:String,size:Float=14f,color:Int=ink)=TextView(context).apply { text=value;textSize=size;setTextColor(color) }
    fun button(label:String,primary:Boolean=false,action:()->Unit)=text(label,14f,if(primary) KeyboardTheme.ink(accent) else ink).apply {
        gravity=Gravity.CENTER;minimumHeight=dp(48);setPadding(dp(12),dp(10),dp(12),dp(10));background=shape(if(primary) accent else surface)
        isClickable=true;isFocusable=true;isSoundEffectsEnabled=false;setOnClickListener { action() }
    }
    fun action(label:String,primary:Boolean=false,run:()->Unit):TextView {
        val view=button(label,primary,run)
        footer.addView(view,LinearLayout.LayoutParams(0,-1,1f).apply { if(footer.childCount>0) marginStart=dp(8) })
        return view
    }
    fun confirm(label:String,cancel:String=context.tr("Cancel"),message:String?=null,run:()->Unit) {
        if(message!=null) body.addView(text(message,14f,muted))
        action(cancel) { dismiss() }
        action(label,true) { dismiss();run() }
        show()
    }
    init {
        val panel=LinearLayout(context).apply { orientation=LinearLayout.VERTICAL;background=shape(bg,24);setPadding(dp(20),dp(10),dp(20),dp(16)) }
        val header=LinearLayout(context).apply { gravity=Gravity.CENTER_VERTICAL }
        header.addView(heading,LinearLayout.LayoutParams(0,-2,1f))
        header.addView(button("×") { dismiss() }.apply { contentDescription=context.tr("Close %1\$s",title);background=null;textSize=24f;setTextColor(muted) },LinearLayout.LayoutParams(dp(44),dp(48)))
        panel.addView(header)
        if(preview!=null) panel.addView(preview,LinearLayout.LayoutParams(-1,-2))
        val scroll=list ?: object:ScrollView(context) {
            private val frame=Rect()
            override fun onMeasure(widthSpec:Int,heightSpec:Int) {
                window?.decorView?.getWindowVisibleDisplayFrame(frame)
                val available=(if(frame.height()>0) frame.height() else resources.displayMetrics.heightPixels)-dp(150)-(preview?.measuredHeight ?: 0)
                val limit=if(MeasureSpec.getMode(heightSpec)==MeasureSpec.UNSPECIFIED) available else minOf(available,MeasureSpec.getSize(heightSpec)-dp(64))
                super.onMeasure(widthSpec,MeasureSpec.makeMeasureSpec(minOf(dp(560),limit.coerceAtLeast(dp(100))),MeasureSpec.AT_MOST))
            }
        }.apply { isFillViewport=false;clipToPadding=preview!=null;setPadding(0,dp(8),0,dp(8));addView(body) }
        panel.addView(scroll,if(list==null) LinearLayout.LayoutParams(-1,-2) else LinearLayout.LayoutParams(-1,dp(360),1f))
        panel.addView(footer,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(10) })
        val wrapper=FrameLayout(context).apply { setPadding(dp(12),0,dp(12),dp(12));addView(panel) }
        setContentView(wrapper)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT));setGravity(Gravity.BOTTOM)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attributes=attributes.apply { dimAmount=.5f }
            val adjust=if(android.os.Build.VERSION.SDK_INT>=30) WindowManager.LayoutParams.SOFT_INPUT_ADJUST_UNSPECIFIED
                else @Suppress("DEPRECATION") WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            setSoftInputMode(adjust or WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        }
    }
    override fun show() { super.show();window?.setLayout(-1,-2) }
}
