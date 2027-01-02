package org.lokey.app

import android.app.Instrumentation
import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.LocaleList
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.SeekBar
import android.widget.Switch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

object LocaleChecks {
    private fun locales(context:Context)=context.resources.getXml(R.xml.locales_config).use { xml ->
        buildList {
            while(xml.next()!=org.xmlpull.v1.XmlPullParser.END_DOCUMENT)
                if(xml.eventType==org.xmlpull.v1.XmlPullParser.START_TAG && xml.name=="locale")
                    add(xml.getAttributeValue(0).let { if(it=="in") "id" else it })
        }
    }
    private val format=Regex("%(\\d+)\\$(?:\\.\\d+)?([sdf])|%%")
    fun feel(test:Instrumentation,context:Context,locale:String?=null):JSONObject {
        val manager=context.getSystemService(LocaleManager::class.java)
        val original=manager.applicationLocales
        val prefs=Prefs(context);val setup=prefs.setupComplete
        val strength=prefs.vibration;val weight=prefs.hapticWeight;val release=prefs.returnHaptics
        val soundEnabled=prefs.soundEnabled;val volume=prefs.volume;val releaseVolume=prefs.returnVolume
        val rows=JSONArray()
        prefs.setupComplete=true
        prefs.vibration=45;prefs.returnHaptics=true
        prefs.soundEnabled=false
        try {
            val locales=locale?.let(::listOf) ?: (locales(context))
            for(code in locales) {
                manager.applicationLocales=LocaleList.forLanguageTags(code)
                val activity=test.startActivitySync(Intent(context,MainActivity::class.java).putExtra("page","feel").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                fun verify() {
                    check(activity.getString(R.string.ui_language_tag)==code) { "Feel did not open in $code" }
                    fun views(view:View):Sequence<View> = sequence {
                        yield(view)
                        if(view is ViewGroup) for(i in 0 until view.childCount) yieldAll(views(view.getChildAt(i)))
                    }
                    val root=activity.window.decorView
                    fun control(name:String)=views(root).filterIsInstance<Switch>().single { it.text.toString()==activity.tr(name) }
                    fun label(group:View,name:String)=views(group).filterIsInstance<TextView>().single { it.text.toString()==activity.tr(name) }
                    val density=activity.resources.displayMetrics.density
                    fun measure(group:View,dp:Int) {
                        val width=(dp*density).toInt()
                        group.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
                        group.layout(0,0,width,group.measuredHeight)
                    }
                    fun checkLabel(control:TextView) {
                        val textLayout=checkNotNull(control.layout) { "Unmeasured label in $code: ${control.text}" }
                        check(textLayout.height<=control.height-control.totalPaddingTop-control.totalPaddingBottom &&
                            (0 until textLayout.lineCount).all { textLayout.getEllipsisCount(it)==0 && textLayout.getLineMax(it)<=textLayout.width+1f }) {
                            "Clipped Feel label in $code: ${control.text}"
                        }
                    }
                    val row=root.findViewWithTag<ViewGroup>("switch-strip")
                    val strip=row.parent as android.widget.HorizontalScrollView
                    val overview=strip.parent as View
                    measure(overview,320)
                    val quickSound=control(activity.getString(R.string.ui_sounds))
                    val quickHaptics=control("Haptics")
                    check(!quickSound.isChecked && quickHaptics.isChecked)
                    for(item in views(overview).filterIsInstance<TextView>()) checkLabel(item)
                    if(code=="en") {
                        quickSound.performClick()
                        check(prefs.soundEnabled)
                        quickSound.performClick()
                        quickHaptics.performClick()
                        check(!prefs.soundEnabled && prefs.vibration==0 && prefs.returnHaptics)
                        quickHaptics.performClick()
                        check(prefs.vibration==45)
                    }
                    check(views(root).single { it.contentDescription==activity.tr("Typing features") }.performClick())
                    val multi=control("Multi-word suggestions")
                    val enabled=prefs.multiWord
                    check(multi.isChecked==enabled)
                    try {
                        multi.performClick()
                        check(prefs.multiWord!=enabled)
                        multi.performClick()
                        check(prefs.multiWord==enabled)
                    } finally { prefs.multiWord=enabled }
                    val keyboard=control("Swipe to type").parent
                    val typing=keyboard.parent as ViewGroup
                    check(typing.isShown)
                    typing.layoutDirection=activity.resources.configuration.layoutDirection
                    measure(typing,320)
                    val titles=listOf(R.string.ui_keyboard_voice,R.string.ui_prediction_correction,R.string.ui_privacy)
                    val headings=views(typing).filterIsInstance<TextView>().filter { it.isAccessibilityHeading }
                    check(headings.map { it.text.toString() }.toList()==titles.map { activity.getString(it) })
                    val prediction=multi.parent
                    val privacy=control("Learn from typing").parent
                    check(setOf(keyboard,prediction,privacy).size==3)
                    check(control("Adaptive letter sizes").parent===keyboard && control("One-tap speech").parent===keyboard)
                    check(label(typing,"Spacebar action").parent===keyboard && control("Autocorrect").parent===prediction)
                    check(label(typing,"Erase learned data").parent===privacy)
                    val switches=views(typing).filterIsInstance<Switch>().toList()
                    val start=if(typing.layoutDirection==View.LAYOUT_DIRECTION_RTL) 2 else 0
                    check(switches.map { (it.compoundDrawables[start] as FeelIcon).kind }.distinct().size==switches.size)
                    for(item in views(typing).filterIsInstance<TextView>()) {
                        check(item.text.toString()!=activity.tr("Enter / microphone"))
                        if(item.isShown) checkLabel(item)
                    }
                    if(code in listOf("en","ar")) {
                        val bitmap=Bitmap.createBitmap(typing.width,typing.height,Bitmap.Config.ARGB_8888)
                        typing.draw(Canvas(bitmap))
                        File(context.filesDir,"feel-$code.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
                        bitmap.recycle()
                    }
                    check(views(root).filterIsInstance<BackButton>().single().performClick())
                    check(label(root,activity.getString(R.string.ui_adjust)).performClick())
                    val sound=control("Recorded switch sounds")
                    val returned=control("Haptic return on release")
                    val master=control("Haptics")
                    val soundCard=sound.parent as View
                    val hapticsCard=returned.parent as View
                    val iconLabels=listOf(sound,returned,label(soundCard,"Sound volume"),label(soundCard,"Release sound volume"),master)
                    for(group in listOf(soundCard,hapticsCard)) measure(group,272)
                    for(control in iconLabels) {
                        check(control.compoundDrawablesRelative[0]!=null)
                        checkLabel(control)
                    }
                    if(code in listOf("en","ar")) {
                        fun visible(index:Int):Int {
                            val item=row.getChildAt(index)
                            return minOf(item.right,strip.scrollX+strip.width)-maxOf(item.left,strip.scrollX)
                        }
                        for(dp in listOf(320,364,412,600,800)) {
                            measure(strip,dp)
                            val rtl=code=="ar"
                            strip.scrollTo(if(rtl) row.width else 0,0)
                            val cardWidth=row.getChildAt(0).width
                            check(visible(0)==cardWidth && visible(1)==cardWidth)
                            val next=(2 until row.childCount).first { visible(it)<cardWidth }
                            check(visible(next)>=density*28 && visible(next)<cardWidth/2) { "No clear switch preview at $dp dp ($code)" }
                            strip.scrollTo(if(rtl) 0 else row.width,0)
                            check(visible(row.childCount-1)==cardWidth)
                        }
                    }
                    if(code=="en") {
                        fun setProgress(bar:SeekBar,value:Int)=bar.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id,
                            android.os.Bundle().apply { putFloat(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,value.toFloat()) })
                        val soundBars=views(soundCard).filterIsInstance<SeekBar>().toList()
                        val saved=soundBars.map { it.progress }
                        check(soundBars.size==2 && !sound.isChecked && soundBars.all { !it.isEnabled && !setProgress(it,12) })
                        check(soundBars.map { it.progress }==saved && prefs.volume==volume && prefs.returnVolume==releaseVolume)
                        sound.performClick()
                        check(soundBars.all { it.isEnabled } && soundBars.map { it.progress }==saved)
                        sound.performClick()
                        check(!prefs.soundEnabled && soundBars.all { !it.isEnabled })
                        val slider=views(activity.window.decorView).filterIsInstance<SeekBar>().firstOrNull { it.contentDescription==activity.tr("Haptic strength") }
                        val selected=if(slider==null) 45 else 63
                        if(slider!=null) check(setProgress(slider,selected))
                        check(master.isChecked && returned.isEnabled && returned.isChecked)
                        master.performClick()
                        check(prefs.vibration==0 && !returned.isEnabled && !returned.isChecked && prefs.returnHaptics)
                        check(slider==null || !slider.isEnabled && !setProgress(slider,10))
                        master.performClick()
                        check(prefs.vibration==selected && returned.isEnabled && returned.isChecked)
                        check(slider==null || slider.isEnabled && slider.progress==selected)
                    }
                    rows.put(code)
                }
                var failure:Throwable?=null
                test.runOnMainSync {
                    try { verify() } catch(error:Throwable) { failure=error }
                    finally { activity.finish() }
                }
                failure?.let { throw it }
            }
        } finally {
            manager.applicationLocales=original
            prefs.setupComplete=setup;prefs.vibration=strength;prefs.hapticWeight=weight;prefs.returnHaptics=release
            prefs.soundEnabled=soundEnabled;prefs.volume=volume;prefs.returnVolume=releaseVolume
        }
        return JSONObject().put("locales",rows).put("screen_width_dp",320).put("release_haptics_toggle",true).put("disabled_sound_sliders",true)
    }
    private fun bottomTabs(context:Context,code:String) {
        val density=context.resources.displayMetrics.density
        val width=(320*density).toInt()
        val color=android.graphics.Color.RED
        val tabs=BottomTabs(context,false,color) { }
        tabs.layoutDirection=context.resources.configuration.layoutDirection
        val image=Bitmap.createBitmap(width,(68*density).toInt(),Bitmap.Config.ARGB_8888)
        val canvas=Canvas(image)
        for((index,page) in listOf("home","feel","models","lab").withIndex()) {
            tabs.select(page)
            tabs.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.UNSPECIFIED)
            tabs.layout(0,0,width,tabs.measuredHeight)
            check(tabs.childCount==4 && tabs.height==image.height)
            image.eraseColor(0);tabs.draw(canvas)
            for(i in 0 until tabs.childCount) {
                val tab=tabs.getChildAt(i) as TextView
                val lines=tab.layout
                check(tab.isSelected==(i==index) && tab.isClickable && tab.isFocusable)
                check(tab.compoundDrawables[1] is FeelIcon)
                check(lines.lineCount<=2 && lines.getLineEnd(lines.lineCount-1)==tab.length() &&
                    lines.height<=tab.height-tab.compoundPaddingTop-tab.compoundPaddingBottom) { "Clipped tab in $code: ${tab.text}" }
                val pixel=image.getPixel((tab.left+tab.right)/2,tabs.height-(8*density).toInt())
                check((pixel==color)==(i==index)) { "Wrong underline in $code on $page" }
            }
        }
        image.recycle()
    }
    fun run(test:Instrumentation,context:Context):JSONObject {
        val codes=locales(context)
        check(codes.size==41 && codes.distinct().size==codes.size)
        val rows=JSONArray();val prefs=Prefs(context);val original=if(prefs.automaticLayout) "auto" else prefs.layout
        val shortcuts=prefs.quickLayouts
        fun locale(code:String):Context {
            val config=Configuration(context.resources.configuration)
            config.setLocales(LocaleList.forLanguageTags(code));config.setLayoutDirection(Locale.forLanguageTag(code))
            return ContextThemeWrapper(context.createConfigurationContext(config),R.style.AppTheme)
        }
        val english=locale("en")
        val samples=english.resources.getStringArray(R.array.preview_suggestions)
        for(tag in listOf("uz-UZ","uz-Latn-UZ")) {
            val uz=locale(tag)
            check(uz.getString(R.string.ui_language_tag)=="uz") { "Resource fallback for $tag" }
            val words=uz.resources.getStringArray(R.array.preview_suggestions)
            check(words.size==3 && words.none { it.isBlank() || it in samples })
        }
        for((source,id) in Strings.ids) check(english.getString(id)==source) { "English changed: $source -> ${english.getString(id)}" }
        try {
            prefs.layout="qwerty"
            for(code in codes) {
                val localized=locale(code)
                check(localized.getString(R.string.ui_language_tag)==code) { "Resource fallback for $code" }
                var unchanged=0
                for((source,id) in Strings.ids) {
                    val value=localized.getString(id)
                    check(value.isNotBlank()) { "Empty $code: $source" }
                    check(format.findAll(value).map { it.value }.toList().sorted()==format.findAll(source).map { it.value }.toList().sorted()) { "Format changed in $code: $source" }
                    if(value==source) unchanged++
                    val substitutions=format.findAll(source).filter { it.groupValues[1].isNotEmpty() }.toList()
                    if(substitutions.isNotEmpty()) {
                        val args=Array<Any>(substitutions.maxOf { it.groupValues[1].toInt() }) { "value" }
                        for(item in substitutions) args[item.groupValues[1].toInt()-1]=when(item.groupValues[2]) { "d" -> 7;"f" -> 1.5;else -> "value" }
                        check(localized.getString(id,*args).isNotBlank())
                    }
                }
                if(code!="en") check(localized.tr("Welcome to Lokey")!="Welcome to Lokey") { "English welcome in $code" }
                if(code!="en") for(model in Models.text+Models.voices) {
                    check(localized.tr(model.detail)!=model.detail) { "English subtitle for ${model.title} in $code" }
                }
                test.runOnMainSync {
                    bottomTabs(localized,code)
                    val view=KeyboardView(localized,prefs,object:KeyboardView.Listener {
                        override fun text(text:String) { }
                        override fun delete() { }
                        override fun enter() { }
                        override fun cursor(delta:Int) { }
                        override fun voice(start:Boolean)=false
                        override fun cancelVoice() { }
                        override fun nextKeyboard() { }
                        override fun candidate(word:String) { }
                        override fun feedback(key:String,down:Boolean) { }
                    })
                    view.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
                    view.layout(0,0,view.measuredWidth,view.measuredHeight);view.editor(false,localized.tr("Done"),false)
                    check(view.layoutDirection==View.LAYOUT_DIRECTION_LTR)
                    check(view.accessibilityNodeProvider.createAccessibilityNodeInfo(37)!!.contentDescription==localized.tr("Backspace, hold to keep deleting"))
                    val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
                    for(label in listOf("Enter","Done","Go","Next","Send","Search")) {
                        val name=localized.tr(label)
                        view.action(when(label) { "Enter" -> "↵";"Search" -> "⌕";else -> name })
                        view.draw(Canvas(bitmap))
                        val key=view.accessibilityNodeProvider.createAccessibilityNodeInfo(42)!!
                        check(key.contentDescription==localized.tr("%1\$s, hold to record, slide up to lock",name)) { "$code $label" }
                    }
                    bitmap.recycle()
                    val history=ClipboardHistory(localized,"localization-check")
                    history.clearRecent();history.add("Models")
                    val panel=ClipboardPanel(localized,prefs,history,{},{})
                    fun texts(view:View):List<String> = (if(view is TextView) listOf(view.text.toString()) else emptyList())+
                        if(view is ViewGroup) (0 until view.childCount).flatMap { texts(view.getChildAt(it)) } else emptyList()
                    check("Models" in texts(panel)) { "Clipboard text translated in $code" }
                    history.clearRecent()
                    val custom=CustomLayouts.create(prefs).copy(name="Light")
                    check(localized.layoutName(custom.layout())=="Light") { "Custom layout name translated" }
                }
                rows.put(JSONObject().put("locale",code).put("rtl",localized.resources.configuration.layoutDirection==View.LAYOUT_DIRECTION_RTL)
                    .put("strings",Strings.ids.size).put("unchanged",unchanged).put("welcome",localized.tr("Welcome to Lokey")))
                File(context.filesDir,"localization-details.json").writeText(rows.toString(2))
            }
            check(locale("sw").getString(R.string.ui_language_tag)=="en")
        } finally { prefs.layout=original;prefs.quickLayouts=shortcuts }
        return JSONObject().put("languages",codes.distinctBy { it.substringBefore('-') }.size).put("locales",rows).put("english_fallback",true).put("formatted_strings_valid",true)
            .put("keyboard_geometry_preserved",true).put("user_text_preserved",true).put("bottom_tabs_320dp",true)
    }
}
