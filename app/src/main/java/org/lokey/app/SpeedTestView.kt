package org.lokey.app

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.InputMethodManager
import android.widget.*
import org.json.JSONObject
import java.text.NumberFormat

class SpeedTestView(context:Context):LinearLayout(context) {
    companion object {
        private fun bestKey(passage:String,layout:String)="best-$passage-$layout"
        fun personalBest(context:Context,passage:String,layout:String):JSONObject? {
            val store=context.getSharedPreferences("speedtest",Context.MODE_PRIVATE)
            val saved=store.getString(bestKey(passage,layout),null) ?: return null
            return runCatching { JSONObject(saved).takeIf { it.optInt("version")==2 } }.getOrNull()
        }
    }
    private val prefs=Prefs(context)
    private val passage=SpeedPassages.selected(context,prefs)
    private fun newRun()=SpeedRun(passage.text,passage.id,passage.code,prefs.currentLayout.id)
    var run=newRun()
        private set
    private val store=context.getSharedPreferences("speedtest",Context.MODE_PRIVATE)
    private val light=prefs.appLight
    private val ink=if(light) Color.rgb(28,29,30) else Color.rgb(245,240,231)
    private val accent=if(light) Color.rgb(255,90,0) else Color.rgb(240,92,94)
    private val muted=if(light) Color.rgb(110,111,108) else Color.rgb(160,161,158)
    private val surface=if(light) Color.rgb(237,237,233) else Color.rgb(35,36,37)
    private val control=if(light) Color.rgb(223,223,219) else Color.rgb(53,53,54)
    private val numbers=NumberFormat.getIntegerInstance(context.uiLocale())
    private val percent=NumberFormat.getPercentInstance(context.uiLocale())
    private val speed=NumberFormat.getNumberInstance(context.uiLocale()).apply { minimumFractionDigits=1;maximumFractionDigits=1 }
    private val live=column()
    private val reward=column().apply { visibility=GONE;accessibilityLiveRegion=ACCESSIBILITY_LIVE_REGION_POLITE }
    private val hud=LinearLayout(context)
    private val wpm=metric(hud,"WPM","0")
    private val accuracy=metric(hud,context.tr("ACCURACY"),"—")
    private val points=metric(hud,context.tr("SCORE"),"0")
    private val position=label("",12f,muted)
    private val progress=ProgressBar(context,null,android.R.attr.progressBarStyleHorizontal).apply {
        max=passage.text.length;progressTintList=ColorStateList.valueOf(accent)
        progressBackgroundTintList=ColorStateList.valueOf(control)
    }
    private val multiplier=label("×1",13f,KeyboardTheme.ink(accent)).apply {
        background=shape(accent,8);gravity=Gravity.CENTER;typeface=Typeface.DEFAULT_BOLD
    }
    private val chain=Array(10) { View(context).apply { background=shape(control,4) } }
    private val combo=label("",13f)
    private val targets=listOf("30 WPM",percent.format(.9),"×4")
    private val goals=LinearLayout(context).apply { clipChildren=false;gravity=Gravity.CENTER_VERTICAL }
    private val badges=targets.map { goal ->
        val badge=label(goal,13f).apply { gravity=Gravity.CENTER;compoundDrawablePadding=dp(5) }
        styleBadge(badge,false)
        goals.addView(FrameLayout(context).apply {
            clipChildren=false
            addView(badge,FrameLayout.LayoutParams(-2,-2,Gravity.CENTER))
        },LayoutParams(0,-2,1f))
        badge
    }
    private val practice=label(context.tr("Practice run · paste or voice used"),13f,muted).apply {
        gravity=Gravity.CENTER;visibility=GONE
    }
    private var record=false
    var onFinished:(Boolean)->Unit={}
    private var predictionCommit=false
    val editor:EditText=object:SpeedEditor(context,passage.text,ink,accent) {
        override fun onPrivateIMECommand(action:String?,data:Bundle?):Boolean {
            if(command(action,data)) return true
            return super.onPrivateIMECommand(action,data)
        }
        override fun onTextContextMenuItem(id:Int):Boolean {
            if(id==android.R.id.paste || id==android.R.id.pasteAsPlainText) run.disqualify()
            return super.onTextContextMenuItem(id)
        }
        override fun onCreateInputConnection(info:EditorInfo):InputConnection? {
            val base=super.onCreateInputConnection(info) ?: return null
            info.privateImeOptions="org.lokey.app.speedtest"
            info.hintLocales=android.os.LocaleList(passage.locale)
            return object:InputConnectionWrapper(base,false) {
                override fun commitText(text:CharSequence?,newCursorPosition:Int):Boolean {
                    if(!predictionCommit && Languages.tokens(text?.toString().orEmpty()).size>1) run.disqualify()
                    val result=super.commitText(text,newCursorPosition)
                    predictionCommit=false
                    return result
                }
                override fun performPrivateCommand(action:String?,data:Bundle?)=command(action,data)
            }
        }
    }
    private val tick=object:Runnable {
        override fun run() {
            if(run.started==0L || run.finished) return
            updateSpeed();postDelayed(this,200)
        }
    }
    init {
        orientation=VERTICAL
        editor.apply {
            id=generateViewId();textSize=19f;setTextColor(ink);gravity=Gravity.TOP
            layoutDirection=android.text.TextUtils.getLayoutDirectionFromLocale(passage.locale)
            textDirection=if(layoutDirection==LAYOUT_DIRECTION_RTL) TEXT_DIRECTION_RTL else TEXT_DIRECTION_LTR
            setTextLocale(passage.locale)
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setPadding(0,0,0,0);background=null
            addTextChangedListener(object:TextWatcher {
                override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) { }
                override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) { }
                override fun afterTextChanged(value:Editable?) {
                    if(run.finished) return
                    val waiting=run.started==0L
                    val level=run.multiplier
                    run.update(value.toString(),SystemClock.elapsedRealtime())
                    if(run.finished) { complete();return }
                    if(waiting && run.started!=0L) postDelayed(tick,200)
                    if(run.multiplier>level) pop(multiplier)
                    updateStats()
                }
            })
        }
        live.addView(hud)
        live.addView(LinearLayout(context).apply {
            gravity=Gravity.CENTER_VERTICAL
            val attribution=context.tr("DANTE / INFERNO I")+" · "+passage.locale.getDisplayLanguage(context.uiLocale())
            addView(label(attribution,12f,muted),LayoutParams(0,-2,1f))
            addView(position)
        },LayoutParams(-1,-2).apply { topMargin=dp(12) })
        live.addView(progress,LayoutParams(-1,dp(9)).apply { topMargin=dp(2);bottomMargin=dp(6) })
        val meter=LinearLayout(context).apply {
            gravity=Gravity.CENTER_VERTICAL;clipChildren=false;clipToPadding=false
            addView(multiplier,LayoutParams(dp(36),dp(24)))
            for(segment in chain) addView(segment,LayoutParams(0,dp(6),1f).apply { marginStart=dp(4) })
            addView(combo,LayoutParams(-2,-2).apply { marginStart=dp(10) })
        }
        live.addView(column().apply {
            background=shape(surface,20);setPadding(dp(15),dp(12),dp(15),dp(12))
            clipChildren=false;clipToPadding=false
            addView(editor,LayoutParams(-1,0,1f))
            addView(meter,LayoutParams(-1,-2).apply { topMargin=dp(8) })
        },LayoutParams(-1,dp(138),1f))
        live.addView(goals,LayoutParams(-1,-2).apply { topMargin=dp(12) })
        live.addView(practice,LayoutParams(-1,-2).apply { topMargin=dp(12) })
        addView(live,LayoutParams(-1,-2,1f))
        addView(reward,LayoutParams(-1,-2))
        updateStats()
    }
    private fun command(action:String?,data:Bundle?):Boolean {
        if(action=="org.lokey.app.PREDICTION" && !run.finished) {
            predictionCommit=true;run.predictionTaps++;run.assistedWords+=data?.getInt("words",1) ?: 1
            return true
        }
        if(action=="org.lokey.app.VOICE" || action=="org.lokey.app.PASTE") { if(!run.finished) { run.disqualify();updateGoals(0.0) };return true }
        return false
    }
    private fun dp(value:Int)=(value*resources.displayMetrics.density).toInt()
    private fun shape(color:Int,radius:Int)=GradientDrawable().apply { setColor(color);cornerRadius=dp(radius).toFloat() }
    private fun label(value:String,size:Float,color:Int=ink)=TextView(context).apply { text=value;textSize=size;setTextColor(color);gravity=Gravity.CENTER_VERTICAL }
    private fun action(value:String,primary:Boolean=false,clicked:()->Unit)=label(value,14f,if(primary) KeyboardTheme.ink(accent) else ink).apply {
        val fill=if(primary) accent else control
        gravity=Gravity.CENTER;typeface=Typeface.DEFAULT_BOLD;minHeight=dp(50);setPadding(dp(8),dp(12),dp(8),dp(12))
        background=RippleDrawable(ColorStateList.valueOf(KeyboardTheme.blend(fill,ink,.2f)),shape(fill,13),shape(Color.WHITE,13))
        isClickable=true;isFocusable=true;isSoundEffectsEnabled=false;setOnClickListener { clicked() }
    }
    private fun column()=LinearLayout(context).apply { orientation=VERTICAL }
    private fun metric(row:LinearLayout,title:String,value:String):TextView {
        if(row.childCount>0) row.addView(View(context).apply { setBackgroundColor(control) },LayoutParams(dp(1),dp(32)))
        val number=label(value,22f).apply { typeface=Typeface.DEFAULT_BOLD;gravity=Gravity.CENTER }
        row.gravity=Gravity.CENTER_VERTICAL
        row.addView(column().apply {
            addView(number)
            addView(label(title,11f,muted).apply { gravity=Gravity.CENTER })
        },LayoutParams(0,-2,1f))
        return number
    }
    private fun pop(view:View,delay:Long=0) {
        view.animate().cancel()
        view.scaleX=.74f;view.scaleY=.74f
        view.animate().scaleX(1f).scaleY(1f).setStartDelay(delay).setDuration(320)
            .setInterpolator(android.view.animation.OvershootInterpolator()).start()
    }
    private fun styleBadge(view:TextView,earned:Boolean,large:Boolean=false) {
        view.isSelected=earned
        val size=dp(if(large) 32 else 18)
        val star=when {
            !earned -> FeelIcon(FeelIcon.Kind.Star,size,muted)
            !light -> FeelIcon(FeelIcon.Kind.EarnedStar,size,Color.rgb(255,201,87))
            else -> LayerDrawable(arrayOf(
                FeelIcon(FeelIcon.Kind.EarnedStar,size,Color.rgb(255,202,25),0f),
                FeelIcon(FeelIcon.Kind.Star,size,Color.rgb(185,101,0),1.1f)
            ))
        }
        view.setTextColor(if(earned) ink else muted)
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(if(large) null else star,if(large) star else null,null,null)
    }
    private fun achieved(index:Int,rate:Double)=run.eligible && run.started!=0L && when(index) {
        0 -> rate>=30
        1 -> run.accurate
        else -> run.topMultiplier
    }
    private fun updateGoals(rate:Double) {
        practice.visibility=if(run.eligible) GONE else VISIBLE
        goals.visibility=if(run.eligible) VISIBLE else GONE
        badges.forEachIndexed { index,view ->
            val earned=achieved(index,rate)
            if(view.isSelected!=earned) {
                styleBadge(view,earned)
                if(earned) pop(view)
            }
        }
    }
    private fun updateSpeed() {
        val rate=run.wpm(SystemClock.elapsedRealtime())
        val display=numbers.format(rate.toInt())
        if(wpm.text.toString()!=display) wpm.text=display
        updateGoals(rate)
    }
    private fun updateStats() {
        accuracy.text=if(run.index==0) "—" else percent.format(run.accuracy.toInt()/100.0)
        points.text=numbers.format(run.score)
        position.text=numbers.format(run.index)+" / "+numbers.format(run.passage.length)
        progress.progress=run.index
        combo.text=context.getString(R.string.ui_combo)+" "+numbers.format(run.combo)
        multiplier.text="×"+numbers.format(run.multiplier)
        val filled=if(run.multiplier==4) 10 else run.combo%10
        chain.forEachIndexed { i,segment ->
            (segment.background as GradientDrawable).setColor(if(i<filled) accent else control)
        }
        updateSpeed()
    }
    private fun complete() {
        removeCallbacks(tick)
        val rate=run.wpm(run.ended)
        val best=personalBest(context,run.passageId,run.layout)
        record=run.qualifies && rate>(best?.optDouble("wpm") ?: 0.0)
        val score=run.snapshot(run.ended).toString()
        val edit=store.edit().putString("last",score)
        if(record) edit.putString(bestKey(run.passageId,run.layout),score)
        edit.apply()
        TypingStats.shared(context).speedTest(run)
        context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(editor.windowToken,0)
        editor.clearFocus();editor.isEnabled=false;live.visibility=GONE
        showReward(rate,best)
        onFinished(true)
    }
    private fun showReward(rate:Double,best:JSONObject?) {
        val status=when {
            !run.eligible -> context.tr("Practice run · Voice or paste used")
            record -> context.tr("A new personal best.")
            else -> context.tr("Words on fire.")
        }
        val panel=column().apply {
            gravity=Gravity.CENTER_HORIZONTAL
            background=shape(KeyboardTheme.blend(surface,accent,.07f),22).apply { if(record) setStroke(dp(1),accent) }
            setPadding(dp(12),dp(26),dp(12),dp(26))
        }
        panel.addView(label(status,17f).apply {
            typeface=Typeface.DEFAULT_BOLD;gravity=Gravity.CENTER
            if(record) setFeelIcon(FeelIcon.Kind.Trophy,accent)
        },LayoutParams(-2,-2))
        panel.addView(label(speed.format(rate),54f).apply {
            typeface=Typeface.DEFAULT_BOLD;gravity=Gravity.CENTER
        },LayoutParams(-1,-2).apply { topMargin=dp(12) })
        panel.addView(label(context.tr("WORDS PER MINUTE"),12f,muted).apply { gravity=Gravity.CENTER })
        if(run.eligible) {
            val stars=LinearLayout(context)
            targets.forEachIndexed { index,goal ->
                val earned=achieved(index,rate)
                val view=label(goal,13f).apply {
                    gravity=Gravity.CENTER;compoundDrawablePadding=dp(6)
                    styleBadge(this,earned,true)
                }
                stars.addView(view,LayoutParams(0,-2,1f))
                if(earned) pop(view,180L+index*110)
            }
            panel.addView(stars,LayoutParams(-1,-2).apply { topMargin=dp(24) })
        }
        panel.addView(View(context).apply { setBackgroundColor(control) },LayoutParams(-1,dp(1)).apply {
            topMargin=dp(24);bottomMargin=dp(18)
        })
        val metrics=LinearLayout(context)
        val precise=NumberFormat.getPercentInstance(context.uiLocale()).apply { maximumFractionDigits=1 }
        metric(metrics,context.tr("ACCURACY"),precise.format(run.accuracy/100))
        metric(metrics,context.tr("SCORE"),numbers.format(run.score))
        metric(metrics,context.tr("BEST COMBO"),numbers.format(run.bestCombo))
        panel.addView(metrics)
        val note=when {
            !run.eligible || record -> null
            !run.qualifies -> context.getString(R.string.ui_speed_goal)
            best!=null -> context.tr("Personal best %1\$.1f WPM · %2\$d character combo",best.getDouble("wpm"),best.getInt("combo"))
            else -> null
        }
        if(note!=null) panel.addView(label(note,13f,muted).apply {
            gravity=Gravity.CENTER
        },LayoutParams(-1,-2).apply { topMargin=dp(20) })
        reward.addView(panel)
        reward.addView(action(context.tr("Restart"),true) { restart() },LayoutParams(-1,-2).apply { topMargin=dp(16) })
        reward.addView(action(context.tr("Share result")) { shareResult() },LayoutParams(-1,-2).apply { topMargin=dp(10) })
        reward.visibility=VISIBLE
    }
    fun restart() {
        removeCallbacks(tick)
        run=newRun();predictionCommit=false;record=false
        reward.visibility=GONE;reward.removeAllViews()
        onFinished(false)
        live.visibility=VISIBLE;editor.isEnabled=true;editor.setText("")
        editor.requestFocus()
        editor.post {
            if(editor.isAttachedToWindow && editor.hasFocus()) context.getSystemService(InputMethodManager::class.java).showSoftInput(editor,0)
        }
    }
    private fun shareResult() {
        if(!run.finished) return
        ScoreCard.create(context,run.snapshot(SystemClock.elapsedRealtime()),record)
        val uri=Uri.parse("content://${context.packageName}.scores/record.png")
        val intent=Intent(Intent.ACTION_SEND).apply {
            type="image/png";putExtra(Intent.EXTRA_STREAM,uri);clipData=ClipData.newRawUri(context.tr("Lokey speed record"),uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent,context.tr("Share your Lokey record")))
    }
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if(run.started!=0L && !run.finished) post(tick)
    }
    override fun onDetachedFromWindow() { removeCallbacks(tick);super.onDetachedFromWindow() }
}
