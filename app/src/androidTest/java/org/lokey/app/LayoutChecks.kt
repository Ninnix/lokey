package org.lokey.app

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object LayoutChecks {
    fun intl(test:Instrumentation,context:Context):JSONObject {
        val prefs=Prefs(context);val original=if(prefs.automaticLayout) "auto" else prefs.layout
        val activity=test.startActivitySync(Intent().setClass(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val raw=StringBuilder();val typed=StringBuilder();val dead=DeadKeys()
        lateinit var view:KeyboardView
        val density=context.resources.displayMetrics.density
        fun id(code:String):Int {
            if(code=="space") return 40
            if(code.singleOrNull()?.isDigit()==true) return "1234567890".indexOf(code)
            val index="qwertyuiopasdfghjklzxcvbnm".indexOf(code)
            return 10+index+if(index>=19) 1 else 0
        }
        fun reset(capital:Boolean=false) { test.runOnMainSync { raw.clear();typed.clear();dead.clear();view.editor(false,"Done",capital) } }
        fun tap(code:String) { test.runOnMainSync { view.accessibilityNodeProvider.performAction(id(code),AccessibilityNodeInfo.ACTION_CLICK,null) } }
        fun capture(name:String) { test.runOnMainSync {
            val image=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888);view.draw(Canvas(image))
            File(context.filesDir,name+".png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) };image.recycle()
        } }
        fun secondary(code:String,index:Int,leftFlick:Boolean=false,shot:String?=null) {
            val rect=android.graphics.Rect()
            test.runOnMainSync { view.accessibilityNodeProvider.createAccessibilityNodeInfo(id(code))!!.boundsIn(view,rect) }
            val start=SystemClock.uptimeMillis();val x=rect.exactCenterX();val y=rect.exactCenterY()
            fun event(action:Int,dx:Float=0f,dy:Float=0f) { test.runOnMainSync {
                val event=android.view.MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,(x+dx*density).coerceIn(0f,view.width-1f),y+dy*density,0)
                view.onTouchEvent(event);event.recycle()
            } }
            event(android.view.MotionEvent.ACTION_DOWN)
            if(leftFlick) {
                event(android.view.MotionEvent.ACTION_MOVE,dx=-15f);event(android.view.MotionEvent.ACTION_UP,dx=-15f)
            } else if(index==0) {
                event(android.view.MotionEvent.ACTION_MOVE,dy=-15f);event(android.view.MotionEvent.ACTION_UP,dy=-15f)
            } else {
                SystemClock.sleep(350)
                val direction=if(x>view.width/2f+density) -1 else 1
                event(android.view.MotionEvent.ACTION_MOVE,dx=41f*index*direction)
                if(shot!=null) capture(shot)
                event(android.view.MotionEvent.ACTION_UP,dx=41f*index*direction)
            }
        }
        try {
            test.runOnMainSync {
                activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                prefs.layout="intl"
                view=KeyboardView(activity,prefs,object:KeyboardView.Listener {
                    override fun text(text:String) { raw.append(text);typed.append(if(prefs.currentLayout.composer=="dead") dead.input(text) else text) }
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
                view.layout(0,0,1080,view.measuredHeight);view.editor(false,"Done",false)
                check(view.accessibilityNodeProvider.createAccessibilityNodeInfo(43)==null) { "Extra bottom-row key remains" }
                val bottom=android.graphics.Rect();view.accessibilityNodeProvider.createAccessibilityNodeInfo(40)!!.boundsIn(view,bottom)
                check(view.height-bottom.bottom<=6*context.resources.displayMetrics.density) { "Unused keyboard footer remains" }
            }
            val mappings=mapOf("l" to "'\"","k" to ":;","m" to "<>/","p" to "|\\","o" to "=+","9" to "[{","0" to "]}","q" to "`~")
            for((key,symbols) in mappings) for((index,symbol) in symbols.withIndex()) {
                reset();secondary(key,index)
                check(raw.toString()==symbol.toString()) { "$key option $index: $raw, expected $symbol" }
            }
            reset();secondary("0",0,true);check(raw.toString()=="}") { "Left flick on 0: $raw" }
            reset();secondary("p",0,true);check(raw.toString()=="\\") { "Left flick on P: $raw" }
            test.runOnMainSync {
                for((key,symbols) in mappings) check(view.accessibilityNodeProvider.createAccessibilityNodeInfo(id(key))!!.contentDescription.toString().endsWith("hold for "+symbols.map { it.toString() }.joinToString(" "))) { "Missing secondary labels on $key" }
            }
            for((key,index,pair) in listOf(Triple("l",0,"e" to "é"),Triple("l",1,"u" to "ü"),Triple("q",0,"e" to "è"),Triple("q",1,"n" to "ñ"),Triple("6",0,"o" to "ô"),Triple("l",0,"space" to "'"))) {
                reset();secondary(key,index);tap(pair.first)
                check(typed.toString()==pair.second) { "Dead key $key/$index: $typed" }
            }
            reset(true);secondary("l",1);tap("u");tap("a");check(typed.toString()=="Üa") { "Dead key consumed Shift: $typed" }
            reset();tap("d");tap("o");tap("n");secondary("l",0);tap("space");check(typed.toString()=="don'" && dead.pending.isEmpty())
            tap("t");check(typed.toString()=="don't") { "Literal apostrophe composed an accent: $typed" }
            reset();secondary("0",1,shot="intl-popup-number");secondary("p",1,shot="intl-popup-p");secondary("m",2,shot="intl-popup-m")
            test.runOnMainSync {
                view.suggestionsVisible=false
                view.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
                view.layout(0,0,1080,view.measuredHeight)
            }
            secondary("0",1,shot="intl-popup-no-suggestions")
            test.runOnMainSync {
                view.suggestionsVisible=true
                view.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
                view.layout(0,0,1080,view.measuredHeight)
            }
            reset();test.runOnMainSync {
                view.accessibilityNodeProvider.performAction(38,AccessibilityNodeInfo.ACTION_CLICK,null)
                val image=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888);view.draw(Canvas(image))
                File(context.filesDir,"intl-symbols.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) };image.recycle()
            }
            test.runOnMainSync { prefs.layout="qwerty" };reset();secondary("p",0)
            check(typed.toString()=="'" && dead.pending.isEmpty()) { "Accent layout P apostrophe: $typed" }
            return JSONObject().put("secondary_symbols",17).put("all_secondary_labels_visible",true).put("fast_upward_flick",true).put("zero_brace_slide_left",true).put("zero_brace_fast_left_flick",true).put("p_backslash_slide_left",true).put("p_backslash_fast_left_flick",true).put("held_symbol_selection",true).put("dead_key_cases",7).put("shift_preserved",true).put("dedicated_apostrophe_removed",true).put("accent_p_apostrophe",true).put("popup_screenshots_with_and_without_suggestions",true).put("event_delivery","Direct events to Lokey View")
        } finally { prefs.layout=original;test.runOnMainSync { activity.finish() } }
    }
    fun run(test:Instrumentation,context:Context):JSONObject {
        val prefs=Prefs(context);val original=if(prefs.automaticLayout) "auto" else prefs.layout;val originalLanguage=prefs.setupLanguage
        val activity=test.startActivitySync(Intent().setClass(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val report=JSONArray()
        try {
            for(layout in KeyboardLayouts.all) test.runOnMainSync {
                prefs.layout=layout.id
                val typed=StringBuilder()
                val view=KeyboardView(activity,prefs,object:KeyboardView.Listener {
                    override fun text(text:String) { typed.append(text) }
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
                view.layout(0,0,1080,view.measuredHeight);view.editor(false,"Done",false)
                val nodes=view.accessibilityNodeProvider
                var id=10
                for(row in layout.rows) {
                    if(row===layout.rows.last()) id++
                    for(letter in row) {
                        val description=nodes.createAccessibilityNodeInfo(id)!!.contentDescription.toString()
                        val label=if(letter=="\u200c") "Half space" else layout.label(letter,false)
                        check(description==label || description.startsWith(label+", hold for ")) { "${layout.id}: key $id $description, expected $label" }
                        nodes.performAction(id,AccessibilityNodeInfo.ACTION_CLICK,null);id++
                    }
                }
                check(typed.toString()==layout.rows.flatten().joinToString("") { layout.output(it,false) }) { "${layout.id}: $typed" }
                val shift=10+layout.rows.dropLast(1).sumOf { it.size }
                nodes.performAction(shift,AccessibilityNodeInfo.ACTION_CLICK,null)
                typed.clear();nodes.performAction(10,AccessibilityNodeInfo.ACTION_CLICK,null);nodes.performAction(11,AccessibilityNodeInfo.ACTION_CLICK,null)
                check(typed.toString()==layout.output(layout.rows[0][0],true)+layout.output(layout.rows[0][1],false)) { "${layout.id}: consumed shift $typed" }
                view.editor(false,"Done",false)
                val image=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888);view.draw(Canvas(image))
                File(context.filesDir,"layout-${layout.id}.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) };image.recycle()
                report.put(JSONObject().put("layout",layout.id).put("all_letters",true).put("one_letter_shift",true))
            }
            val accents=JSONArray()
            for((language,key,expected) in listOf(Triple("German","u","ü"),Triple("Romanian","i","î"),Triple("Czech","r","ř"),Triple("Dutch","j","j́"))) test.runOnMainSync {
                prefs.layout="qwerty";prefs.setupLanguage=language
                val typed=StringBuilder()
                val view=KeyboardView(activity,prefs,object:KeyboardView.Listener {
                    override fun text(text:String) { typed.append(text) }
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
                view.layout(0,0,1080,view.measuredHeight);view.editor(false,"Done",false)
                val index="qwertyuiopasdfghjklzxcvbnm".indexOf(key)
                val id=10+index+if(index>=19) 1 else 0
                view.accessibilityNodeProvider.performAction(id,AccessibilityNodeInfo.ACTION_LONG_CLICK,null)
                check(typed.toString()==expected) { "$language: $typed, expected $expected" }
                view.prediction(emptyList(),FloatArray(26),false,"ro");typed.clear()
                view.accessibilityNodeProvider.performAction(17,AccessibilityNodeInfo.ACTION_LONG_CLICK,null)
                check(typed.toString()=="î") { "Detected language: $typed" }
                view.prediction(emptyList(),FloatArray(26),false,"de");typed.clear()
                val bounds=android.graphics.Rect();view.accessibilityNodeProvider.createAccessibilityNodeInfo(16)!!.boundsIn(view,bounds)
                val down=SystemClock.uptimeMillis();val x=bounds.exactCenterX();val y=bounds.exactCenterY()
                fun touch(action:Int,at:Float) {
                    val event=android.view.MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,at,0)
                    view.onTouchEvent(event);event.recycle()
                }
                touch(android.view.MotionEvent.ACTION_DOWN,y)
                touch(android.view.MotionEvent.ACTION_MOVE,y-15*context.resources.displayMetrics.density)
                view.prediction(emptyList(),FloatArray(26),false,"it")
                touch(android.view.MotionEvent.ACTION_UP,y-15*context.resources.displayMetrics.density)
                check(typed.toString()=="ü") { "Accent changed under the finger: $typed" }
                typed.clear();view.accessibilityNodeProvider.performAction(16,AccessibilityNodeInfo.ACTION_LONG_CLICK,null)
                check(typed.toString()=="ù")
                view.prediction(emptyList(),FloatArray(26),false,"nl")
                if(language=="Dutch") {
                    val image=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888);view.draw(Canvas(image))
                    File(context.filesDir,"layout-dutch-accents.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) };image.recycle()
                }
                accents.put(JSONObject().put("language",language).put("key",key).put("typed",expected).put("detected_language_updates_menu",true))
            }
            val composers=compositionChecks()
            val engine=Phonetic.shared(context);val candidates=JSONArray()
            for((input,expected) in listOf("nihao" to "你好","zhongguo" to "中国","beijing" to "北京","xiexie" to "谢谢","woaini" to "我爱你","xi'an" to "西安")) {
                val done=CountDownLatch(1);var choices=emptyList<String>();val start=SystemClock.elapsedRealtime()
                test.runOnMainSync { engine.request(input) { choices=it;done.countDown() } }
                check(done.await(15,TimeUnit.SECONDS)) { "Pinyin timed out: $input" }
                check(expected in choices) { "$input: ${choices.take(10)}" }
                if(input in listOf("nihao","zhongguo","beijing","xiexie")) check(choices.first()==expected) { "Default $input: ${choices.take(5)}" }
                candidates.put(JSONObject().put("input",input).put("first",choices.first()).put("ms",SystemClock.elapsedRealtime()-start))
            }
            val japanese=JSONArray()
            for((reading,word) in listOf("にほん" to "日本","わたし" to "私","とうきょう" to "東京")) {
                val done=CountDownLatch(1);var choices=emptyList<String>()
                test.runOnMainSync { Phonetic.shared(context,"japanese.tsv").request(reading) { choices=it;done.countDown() } }
                check(done.await(15,TimeUnit.SECONDS)) { "Japanese timed out" }
                check(word in choices) { "$reading: ${choices.take(10)}" }
                japanese.put(JSONObject().put("reading",reading).put("first",choices.first()).put("expected_in_candidates",word))
            }
            return JSONObject().put("keymaps",report).put("pinyin",candidates).put("japanese",japanese).put("new_input_methods",inputMethods(test,context)).put("composers",composers).put("accent_typing",accents)
        } finally { prefs.layout=original;prefs.setupLanguage=originalLanguage;test.runOnMainSync { activity.finish() } }
    }
    private fun inputMethods(test:Instrumentation,context:Context):JSONArray {
        val report=JSONArray()
        val fixtures=mapOf(
            "jyutping" to listOf("neihou" to "你好","nei5hou2" to "你好","nei5'hou2" to "你好","hoenggong" to "香港","mgoi" to "唔該","doze" to "多謝","gwongdungwaa" to "廣東話","gamjat" to "今日","m" to "唔","fu1" to "夫","fu2" to "虎"),
            "cangjie" to listOf("onf" to "你","vnd" to "好","onfvnd" to "你好"),
            "sucheng" to listOf("of" to "你","vd" to "好","ofvd" to "你好","hu" to "𫏮"),
            "hindi" to listOf("namaste" to "नमस्ते","hindi" to "हिंदी","dhanyavad" to "धन्यवाद","kripya" to "कृपया","mera" to "मेरा","khaa" to "खा")
        )
        for((method,cases) in fixtures) for((raw,expected) in cases) {
            val done=CountDownLatch(1);var choices=emptyList<String>();val start=SystemClock.elapsedRealtime()
            test.runOnMainSync { Phonetic.shared(context,"$method.tsv").request(raw) { choices=it;done.countDown() } }
            check(done.await(15,TimeUnit.SECONDS)) { "$method timed out: $raw" }
            check(expected in choices) { "$method $raw: ${choices.take(12)}; expected $expected" }
            if(method=="jyutping" && raw=="fu1") check("虎" !in choices)
            if(method=="jyutping" && raw=="fu2") check("夫" !in choices)
            if(method=="sucheng" && raw=="hu") check(choices.size>500) { "Rare shape candidates were truncated" }
            report.put(JSONObject().put("method",method).put("raw",raw).put("expected",expected).put("first",choices.first()).put("ms",SystemClock.elapsedRealtime()-start))
        }
        check("ृ" in KeyboardLayouts.find("hindi").variants("र"))
        check("ऋ" in KeyboardLayouts.find("hindi").variants("र"))
        check("๎" in KeyboardLayouts.find("thai").variants("ื"))
        check("ʼ" in KeyboardLayouts.find("ukrainian").variants("ь"))
        return report
    }
    private fun compositionChecks():JSONObject {
        val cases=mapOf(
            "korean" to listOf("ㅎㅏㄴㄱㅡㄹ" to "한글","ㅇㅏㄴㄴㅕㅇㅎㅏㅅㅔㅇㅛ" to "안녕하세요","ㄱㅏㄴㅏ" to "가나","ㄱㅗㅏㄴ" to "관","ㄷㅏㄹㄱㅏ" to "달가"),
            "japanese" to listOf("konnichiha" to "こんにちは","nihongo" to "にほんご","gakkou" to "がっこう","kan'i" to "かんい","shinbun" to "しんぶん","Ko-hi-" to "コーヒー"),
            "vietnamese" to listOf("tieengs" to "tiếng","Vieetj" to "Việt","ddawngj" to "đặng","dduowngf" to "đường","chaof" to "chào","aaa" to "aa","aww" to "aw","ddd" to "dd"),
            "hindi_phonetic" to listOf("namaste" to "नमस्ते","khaa" to "खा","kRpaa" to "कृपा","Ta" to "ट","pha" to "फ")
        )
        val report=JSONObject()
        for((kind,words) in cases) {
            for((raw,expected) in words) check(Composers.display(kind,raw,true)==expected) { "$kind: $raw → ${Composers.display(kind,raw,true)}, expected $expected" }
            report.put(kind,words.size)
        }
        check(Japanese.kana(Japanese.delete("kya"))=="き")
        check(Hangul.render(Composers.delete("korean","ㅎㅏㄴ"))=="하")
        val locales=mapOf("en" to "intl","it" to "qwerty","fr" to "azerty","de" to "qwertz","es" to "spanish","pt" to "portuguese","tr" to "turkish","uk" to "ukrainian","ru" to "cyrillic","ar" to "arabic","fa" to "persian","el" to "greek","hi" to "hindi","ko" to "korean","ja" to "japanese","zh" to "pinyin","yue-HK" to "jyutping","vi" to "vietnamese","th" to "thai","bn" to "bengali","he" to "hebrew","ur" to "urdu","nb" to "qwerty")
        for((language,id) in locales) check(KeyboardLayouts.forLocale(java.util.Locale.forLanguageTag(language)).id==id) { language }
        check(KeyboardLayouts.families.size==28 && KeyboardLayouts.all.size==42)
        check("ї" in KeyboardLayouts.find("cyrillic").variants("и"))
        check("پ" in KeyboardLayouts.find("arabic").variants("ب"))
        check(KeyboardLayouts.predictionLanguage("Hello","Russian")==null)
        check(KeyboardLayouts.predictionLanguage("Hello","Arabic")==null)
        check(KeyboardLayouts.predictionLanguage("Selamat","Indonesian")=="Indonesian")
        for((text,language) in listOf("Привет" to "Russian","Привіт" to "Ukrainian","مرحبا" to "Arabic","خوبی" to "Persian","γεια" to "Greek","नमस्ते" to "Hindi","안녕" to "Korean","こんにちは" to "Japanese","你好" to "Chinese","สวัสดี" to "Thai","tiếng" to "Vietnamese"))
            check(KeyboardLayouts.predictionLanguage(text,null)==language) { text }
        check(KeyboardLayouts.predictionLanguage("你好","Cantonese")=="Cantonese")
        report.put("locale_cases",locales.size).put("families",KeyboardLayouts.families.size).put("variants",KeyboardLayouts.all.size)
        return report
    }
    fun picker(test:Instrumentation,context:Context):JSONObject {
        val prefs=Prefs(context);val original=if(prefs.automaticLayout) "auto" else prefs.layout;val light=prefs.appLight
        val shortcuts=prefs.quickLayouts
        val oldLanguageKey=prefs.languageSwitchKey
        var activity:Activity?=null
        fun find(view:View,label:String):View? {
            if(view.contentDescription?.toString()==label || view is android.widget.Switch && view.text.toString()==label) return view
            if(view is ViewGroup) for(i in 0 until view.childCount) find(view.getChildAt(i),label)?.let { return it }
            return null
        }
        fun capture(name:String) {
            SystemClock.sleep(200)
            test.runOnMainSync {
                val view=activity!!.window.decorView
                check(activity!!.hasWindowFocus()) { "Layout picker lost focus" }
                val image=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888);view.draw(Canvas(image))
                File(context.filesDir,name+".png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) };image.recycle()
            }
        }
        try {
            for(isLight in listOf(false,true)) {
                prefs.layout="auto";prefs.appLight=isLight
                activity=test.startActivitySync(Intent().setClass(context,MainActivity::class.java).putExtra("page","feel").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                val until=SystemClock.uptimeMillis()+8000
                var focused=false
                while(SystemClock.uptimeMillis()<until) { test.runOnMainSync { focused=activity!!.hasWindowFocus() };if(focused) break;SystemClock.sleep(50) }
                check(focused)
                test.runOnMainSync {
                    val root=activity!!.window.decorView
                    val layout=find(root,"Keyboard layout settings")!!;val appearance=find(root,"Appearance and keyboard themes")!!
                    check(layout.top<appearance.top);layout.performClick()
                    check(find(activity!!.window.decorView,"Automatic keyboard layout")!=null)
                    val languageKey=find(activity!!.window.decorView,context.tr("Show language switch key")) as android.widget.Switch
                    check(languageKey.isChecked==oldLanguageKey)
                    languageKey.performClick();check(prefs.languageSwitchKey!=oldLanguageKey)
                    languageKey.performClick();check(prefs.languageSwitchKey==oldLanguageKey)
                }
                capture("layout-picker-"+if(isLight) "light" else "dark")
                test.runOnMainSync {
                    val root=activity!!.window.decorView
                    find(root,"Keyboard layout: Cyrillic")!!.performClick()
                    check(prefs.layout=="cyrillic" && !prefs.automaticLayout)
                    find(root,"Layout variant: Ukrainian")!!.performClick();check(prefs.layout=="ukrainian")
                    find(root,"Keyboard layout: Arabic script")!!.performClick()
                    find(root,"Layout variant: Persian")!!.performClick();check(prefs.layout=="persian")
                    find(root,"Keyboard layout: QWERTY")!!.performClick()
                    find(root,"Layout variant: Vietnamese Telex")!!.performClick();check(prefs.layout=="vietnamese")
                    find(root,"Keyboard layout: Hindi")!!.performClick()
                    find(root,"Layout variant: Roman transliteration")!!.performClick();check(prefs.layout=="hindi_phonetic")
                    find(root,"Layout variant: Bolnagri")!!.performClick();check(prefs.layout=="bolnagri")
                    find(root,"Keyboard layout: Chinese & Cantonese")!!.performClick()
                    find(root,"Layout variant: Wubi 86")!!.performClick();check(prefs.layout=="wubi86")
                    find(root,"Layout variant: Wubi 98")!!.performClick();check(prefs.layout=="wubi98")
                    find(root,"Layout variant: Jyutping")!!.performClick();check(prefs.layout=="jyutping")
                    find(root,"Layout variant: Cangjie 5")!!.performClick();check(prefs.layout=="cangjie")
                    find(root,"Layout variant: Sucheng")!!.performClick();check(prefs.layout=="sucheng")
                    find(root,"Automatic keyboard layout")!!.performClick();check(prefs.automaticLayout)
                }
                test.runOnMainSync { activity!!.finish() };activity=null
            }
            return JSONObject().put("layout_before_appearance",true).put("family_and_variant_selection",true).put("automatic_restored",true).put("dark_and_light",true)
        } finally { prefs.layout=original;prefs.quickLayouts=shortcuts;prefs.appLight=light;prefs.languageSwitchKey=oldLanguageKey;activity?.let { a -> test.runOnMainSync { a.finish() } } }
    }
    private fun editor(view:View):EditText? {
        if(view is EditText) return view
        if(view is ViewGroup) for(i in 0 until view.childCount) editor(view.getChildAt(i))?.let { return it }
        return null
    }
    fun live(test:Instrumentation,context:Context,quick:Boolean=false,spelling:Boolean=false,chinese:Boolean=false):JSONObject {
        val prefs=Prefs(context);val original=if(prefs.automaticLayout) "auto" else prefs.layout
        val oldShortcuts=prefs.quickLayouts
        val oldLanguageKey=prefs.languageSwitchKey
        val store=context.getSharedPreferences("lokey",Context.MODE_PRIVATE)
        val oldEmojiHistory=store.getString(EmojiHistory.key,null)
        val oldLearning=prefs.learning
        val oldLanguage=prefs.setupLanguage
        val oldAutocorrect=prefs.autocorrect
        data class SpellingCase(val language:String,val typed:String,val fixed:String,val valid:String)
        val spellingCases=mapOf(
            "arabic" to SpellingCase("Arabic","قلت انا","قلت أنا","أريد أن أذهب"),
            "qwerty" to SpellingCase("Indonesian","Saya ucapkan terimakasih","Saya ucapkan terima kasih","Buku itu dikirim"),
            "cyrillic" to SpellingCase("Russian","Мы зделали","Мы сделали","Я хочу учиться"),
            "qwertz" to SpellingCase("German","Wir mussen","Wir müssen","Wir fuhren")
        )
        val info=test.uiAutomation.serviceInfo
        info.flags=info.flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        test.uiAutomation.serviceInfo=info
        val report=JSONArray()
        try {
            if(quick) prefs.languageSwitchKey=false
            val cases=if(quick) listOf(Triple("qwerty","ciao","Ciao")) else listOf(
                Triple("qwerty","ciao","Ciao"),Triple("intl","'e","É"),Triple("spanish","niño","Niño"),Triple("portuguese","cç","Cç"),Triple("turkish","ıiş","Iiş"),
                Triple("azerty","aze","Aze"),Triple("qwertz","qwe","Qwe"),Triple("cyrillic","йцу","Йцу"),Triple("ukrainian","привіт","Привіт"),
                Triple("arabic","ضصث","ضصث"),Triple("persian","سلام","سلام"),Triple("greek","γεια","Γεια"),Triple("hindi","नमस्ते","नमस्ते"),Triple("bolnagri","नमस्ते","नमस्ते"),Triple("hindi_phonetic","namaste","नमस्ते "),
                Triple("korean","ㅎㅏㄴㄱㅡㄹ","한글"),Triple("japanese","toukyou","東京"),Triple("pinyin","nihao","你好"),Triple("wubi86","wqvb","你好"),Triple("wubi98","wqvb","你好"),
                Triple("jyutping","nei5hou2","你好"),Triple("cangjie","onfvnd","你好"),Triple("sucheng","ofvd","你好"),Triple("vietnamese","tieengs","Tiếng"),Triple("thai","สวัสดี","สวัสดี")
            )
            for((layout,raw,expected) in cases) {
                if(spelling && layout !in spellingCases || chinese && KeyboardLayouts.find(layout).family!="pinyin") continue
                val keys=raw.map { KeyboardLayouts.display(it.toString()) }
                val firstKey=if(layout=="intl" && keys.first()=="'") "l" else keys.first()
                prefs.layout=layout
                if(spelling) { prefs.setupLanguage=spellingCases.getValue(layout).language;prefs.autocorrect=true }
                if(quick) prefs.quickLayouts=listOf("qwerty","cyrillic","azerty","intl")
                val activity=test.startActivitySync(Intent().setClass(context,MainActivity::class.java).putExtra("page","lab").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                lateinit var input:EditText
                fun focused():Boolean { var ready=false;test.runOnMainSync { ready=activity.hasWindowFocus() };return ready }
                fun value():String { var value="";test.runOnMainSync { value=input.text.toString() };return value }
                fun node(label:String,popup:Boolean=false,unique:Boolean=false):AccessibilityNodeInfo? {
                    if(android.os.Build.VERSION.SDK_INT>=34) test.uiAutomation.clearCache()
                    val matches=ArrayList<AccessibilityNodeInfo>()
                    fun description(n:AccessibilityNodeInfo)=(n.contentDescription ?: n.text)?.toString()?.let {
                        if(it.startsWith(",")) "," else it.substringBefore(',')
                    }
                    fun walk(n:AccessibilityNodeInfo) {
                        if(!n.refresh()) return
                        if(n.packageName==context.packageName && description(n)?.equals(label,true)==true) matches.add(n)
                        for(i in 0 until n.childCount) n.getChild(i)?.let { walk(it) }
                    }
                    for(window in test.uiAutomation.windows) if(popup || window.type==AccessibilityWindowInfo.TYPE_INPUT_METHOD) window.root?.let { walk(it) }
                    if(unique) check(matches.count { it.isClickable }<=1) { "Duplicate layout tile: $label" }
                    return matches.firstOrNull { description(it)==label } ?: matches.firstOrNull()
                }
                fun firstSuggestion():String? {
                    if(android.os.Build.VERSION.SDK_INT>=34) test.uiAutomation.clearCache()
                    fun find(n:AccessibilityNodeInfo):String? {
                        if(!n.refresh()) return null
                        val label=n.contentDescription?.toString().orEmpty()
                        if(n.packageName==context.packageName && label.startsWith("Suggestion: ")) return label.removePrefix("Suggestion: ")
                        for(i in 0 until n.childCount) n.getChild(i)?.let { find(it) }?.let { return it }
                        return null
                    }
                    return test.uiAutomation.windows.firstOrNull { it.type==AccessibilityWindowInfo.TYPE_INPUT_METHOD }?.root?.let { find(it) }
                }
                fun await(requireFocus:Boolean=true,condition:()->Boolean) {
                    val until=SystemClock.uptimeMillis()+15000
                    while(SystemClock.uptimeMillis()<until) {
                        if((!requireFocus || focused()) && condition()) return
                        SystemClock.sleep(50)
                    }
                    var details=""
                    test.runOnMainSync {
                        details="focus=${activity.hasWindowFocus()}, editor=${input.hasFocus()}, active=${activity.getSystemService(InputMethodManager::class.java).isActive(input)}, composingFrom=${BaseInputConnection.getComposingSpanStart(input.text)}"
                    }
                    val windows=test.uiAutomation.windows.joinToString { "${it.type}:${it.root?.packageName}" }
                    error("$layout timed out: ${value()}; $details; first suggestion: ${firstSuggestion()}; $windows")
                }
                fun action(label:String,operation:Int=AccessibilityNodeInfo.ACTION_CLICK,popup:Boolean=false) {
                    await(requireFocus=!popup) { node(label,popup)!=null }
                    var target=node(label,popup)!!
                    if(popup) while(!target.isClickable) target=target.parent ?: error("No clickable menu entry: $label")
                    check(target.performAction(operation));SystemClock.sleep(30)
                }
                fun type(value:String) { for(key in value) action(key.toString()) }
                fun enter()=action(if(node(context.tr("Enter"))!=null) context.tr("Enter") else context.tr("Done"))
                fun clear() { test.runOnMainSync { input.setText("") };SystemClock.sleep(150) }
                fun composing():Boolean {
                    var active=false
                    test.runOnMainSync { active=BaseInputConnection.getComposingSpanStart(input.text)>=0 }
                    return active
                }
                try {
                    test.runOnMainSync { activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
                    val until=SystemClock.uptimeMillis()+8000
                    while(!focused() && SystemClock.uptimeMillis()<until) SystemClock.sleep(50)
                    check(focused())
                    test.runOnMainSync { input=editor(activity.window.decorView)!!;input.setText("");input.requestFocus();activity.getSystemService(InputMethodManager::class.java).showSoftInput(input,0) }
                    var restarted=false;val shown=SystemClock.uptimeMillis()
                    await {
                        if(node(firstKey)==null) test.runOnMainSync {
                            val manager=activity.getSystemService(InputMethodManager::class.java)
                            if(!restarted && SystemClock.uptimeMillis()-shown>500) { manager.restartInput(input);restarted=true }
                            manager.showSoftInput(input,0)
                            if(android.os.Build.VERSION.SDK_INT>=30) activity.window.insetsController?.show(android.view.WindowInsets.Type.ime())
                        }
                        node(firstKey)!=null
                    }
                    for(key in keys) if(layout=="intl" && key=="'") action("l",AccessibilityNodeInfo.ACTION_LONG_CLICK) else action(key)
                    if(KeyboardLayouts.find(layout).phonetic) {
                        await { node("Suggestion: ${expected.trim()}")!=null }
                        action(if(layout=="sucheng") "Suggestion: ${expected.trim()}" else "space")
                    }
                    await { value()==expected }
                    check(focused())
                    if(spelling) {
                        val sample=spellingCases.getValue(layout)
                        val boundary=if(layout=="arabic") "،" else " "
                        fun set(value:String) {
                            test.runOnMainSync { input.setText(value);input.setSelection(input.length()) }
                            SystemClock.sleep(150)
                        }
                        fun finish()=action(if(boundary==" ") "space" else boundary)
                        set(sample.typed);finish();await { value()==sample.fixed+boundary }
                        action("Backspace");await { value()==sample.typed }
                        set(sample.valid);finish();await { value()==sample.valid+boundary }
                        prefs.autocorrect=false
                        set(sample.typed);finish();await { value()==sample.typed+boundary }
                        report.put(JSONObject().put("layout",layout).put("language",sample.language)
                            .put("correction",true).put("undo",true).put("valid_form",true).put("switch_off",true))
                        continue
                    }
                    if(quick) {
                        fun open() { action("?123",AccessibilityNodeInfo.ACTION_LONG_CLICK);action("Layout") }
                        fun capture(name:String) {
                            SystemClock.sleep(150)
                            test.uiAutomation.takeScreenshot()?.let { image ->
                                File(context.filesDir,name+".png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) };image.recycle()
                            }
                        }
                        val english=context.layoutName(KeyboardLayouts.find("qwerty"))
                        val russian=context.layoutName(KeyboardLayouts.find("cyrillic"))
                        val french=context.layoutName(KeyboardLayouts.find("azerty"))
                        val intl=context.layoutName(KeyboardLayouts.find("intl"))
                        open()
                        await { node(russian)!=null && node(intl)!=null && node(english)==null }
                        val first=Rect();val second=Rect()
                        await {
                            val russianTile=node(russian) ?: return@await false
                            val frenchTile=node(french) ?: return@await false
                            russianTile.getBoundsInScreen(first);frenchTile.getBoundsInScreen(second)
                            first.top==second.top && first.left!=second.left
                        }
                        capture("tools-layouts")
                        action(intl,AccessibilityNodeInfo.ACTION_LONG_CLICK)
                        check("intl" in prefs.quickLayouts)
                        val remove=context.tr("Remove shortcut")
                        await(requireFocus=false) { node(remove,popup=true)!=null }
                        capture("tools-remove-layout")
                        action(remove,popup=true)
                        check(Prefs(context).quickLayouts==listOf("qwerty","cyrillic","azerty") && prefs.layout=="qwerty")
                        action("Back to keyboard");open()
                        check(node(intl)==null)
                        action("Add layout");action("Back")
                        await { node(russian)!=null && node(intl)==null }
                        action("Add layout");await { node(intl)!=null && node(russian)==null && node(english)==null };action(intl)
                        check(Prefs(context).quickLayouts==listOf("qwerty","cyrillic","azerty","intl"))
                        action(russian);action("space")
                        for(key in "йцу") action(key.toString())
                        await { value()=="Ciao йцу" }
                        check(Prefs(context).quickLayouts.first()=="cyrillic")
                        open();await { node(english)!=null && node(russian)==null };action(english);action("space")
                        for(key in "qwe") action(key.toString())
                        await { value()=="Ciao йцу qwe" }
                        val derived=KeyboardLayouts.automatic().id
                        val resolved=context.layoutName(KeyboardLayouts.find(derived))
                        val automatic="${context.tr("Automatic")} · $resolved"
                        val other=if(derived=="cyrillic") "qwerty" else "cyrillic"
                        val otherName=context.layoutName(KeyboardLayouts.find(other))
                        prefs.layout="auto";prefs.quickLayouts=listOf("auto",derived,other)
                        open();await { node(otherName)!=null && node(resolved)==null && node(automatic)==null }
                        action(otherName);open()
                        await { node(resolved,unique=true)!=null && node(automatic)==null }
                        action("Add layout")
                        check(node(resolved)==null && node(automatic)==null)
                        action("Back");action(resolved)
                        await { prefs.automaticLayout && node("?123")!=null }
                        open();action(otherName);open()
                        action(resolved,AccessibilityNodeInfo.ACTION_LONG_CLICK);action(remove,popup=true)
                        check(prefs.quickLayouts==listOf(other))
                        action("Back to keyboard")
                        val globe=context.tr("Switch language")
                        val languageKey=context.tr("Show language switch key")
                        check(node(globe)==null)
                        prefs.layout="qwerty";prefs.quickLayouts=listOf("qwerty","cyrillic")
                        open()
                        await { node(languageKey)?.let { it.isCheckable && !it.checkedState }==true }
                        action(languageKey);await { Prefs(context).languageSwitchKey && node(languageKey)?.checkedState==true }
                        action("Back to keyboard")
                        fun touchGlobe(held:Boolean=false) {
                            await { node(globe)!=null }
                            val bounds=Rect();node(globe)!!.getBoundsInScreen(bounds)
                            val started=SystemClock.uptimeMillis()
                            for(event in listOf(MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP)) {
                                if(held && event==MotionEvent.ACTION_UP) SystemClock.sleep(420)
                                val touch=MotionEvent.obtain(started,SystemClock.uptimeMillis(),event,bounds.exactCenterX(),bounds.exactCenterY(),0)
                                touch.source=InputDevice.SOURCE_TOUCHSCREEN
                                try { check(test.uiAutomation.injectInputEvent(touch,true)) } finally { touch.recycle() }
                            }
                        }
                        await { node(globe)!=null };capture("tools-layout-globe")
                        touchGlobe();await { prefs.layout=="cyrillic" && node("й")!=null }
                        action("space");action("й")
                        touchGlobe();await { prefs.layout=="qwerty" && node("q")!=null }
                        action("space");action("q")
                        await { value()=="Ciao йцу qwe й q" }
                        touchGlobe(held=true);await { node(russian)!=null && prefs.layout=="qwerty" }
                        action("Back to keyboard")
                        prefs.quickLayouts=listOf("qwerty","cyrillic","azerty")
                        for(expectedLayout in listOf("azerty","cyrillic","qwerty","azerty")) {
                            action(globe);await { prefs.layout==expectedLayout && node(globe)!=null }
                        }
                        prefs.layout="auto"
                        prefs.quickLayouts=listOf("auto",derived,other)
                        action(globe);await { prefs.layoutSelection==other && node(globe)!=null }
                        action(globe);await { prefs.automaticLayout && prefs.layout==derived && node(globe)!=null }
                        prefs.quickLayouts=emptyList()
                        action(globe);await { node(context.tr("Add layout"))!=null }
                        await { node(languageKey)?.checkedState==true }
                        action(languageKey);await { !Prefs(context).languageSwitchKey && node(languageKey)?.checkedState==false }
                        action("Back to keyboard")
                        await { node("?123")!=null && node(globe)==null }
                        val typed=value()
                        test.runOnMainSync { store.edit().putBoolean("learning",true).remove(EmojiHistory.key).apply() }
                        check(prefs.emojis.shortcuts(true)==listOf("😊","❤️","👍","😂","😭","🥺"))
                        action("?123",AccessibilityNodeInfo.ACTION_LONG_CLICK);action(context.tr("Emoji"))
                        action("🥺");action("🥺");action("🤣");action("😅")
                        await { value()==typed+"🥺🥺🤣😅" }
                        check(prefs.emojis.shortcuts(true)==listOf("🥺","😅","🤣","😊","❤️","👍"))
                        test.runOnMainSync { prefs.learning=false }
                        check(prefs.emojis.shortcuts(false)==listOf("😅","🤣","🥺","😊","❤️","👍"))
                        action("👍");action("😊");action("😂");action("😀")
                        val emojiText=typed+"🥺🥺🤣😅👍😊😂😀"
                        await { value()==emojiText }
                        check(prefs.emojis.shortcuts(false)==listOf("😀","😂","😊","👍","😅","🤣"))
                        action("Back to keyboard");await { node("?123")!=null }
                        action(",");action(",",AccessibilityNodeInfo.ACTION_LONG_CLICK)
                        await { value()==emojiText+",😀" }
                        return JSONObject().put("same_editor",typed).put("shortcut_grid_filters_active",true).put("emoji_picker",true)
                            .put("most_used_and_recent_emoji_shortcuts",true)
                            .put("add_and_remove_shortcuts",true).put("automatic_deduplicated",true).put("in_keyboard_language_switch_toggle",true)
                    }
                    test.uiAutomation.takeScreenshot()?.let { image -> File(context.filesDir,"layout-live-$layout.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) };image.recycle() }
                    if(layout=="pinyin") {
                        for(key in "shijie") action(key.toString())
                        await { node("Suggestion: 世界")!=null };action("space");await { value()=="你好世界" }
                        action("Backspace");await { value()=="你好世" }
                        test.runOnMainSync { input.setText("keep old end");input.setSelection(5,8) };SystemClock.sleep(150)
                        for(key in "nihao") action(key.toString())
                        await { node("Suggestion: 你好")!=null };action("space");await { value()=="keep 你好 end" }
                        clear();type("to")
                        await { node("Suggestion: to")!=null && firstSuggestion()?.any { it in '一'..'龯' }==true }
                        enter();await { value()=="to" && !composing() }
                        action("space");type("nihao")
                        await { firstSuggestion()=="你好" && node("Suggestion: nihao")!=null }
                        action("Suggestion: nihao");await { value()=="to nihao" && !composing() }
                        clear();action("Shift off");type("to");enter()
                        await { value()=="To" && !composing() }
                    }
                    if(Composers.wubi(layout)) {
                        val unique=if(layout=="wubi86") "斯蒂芬" else "茉莉花"
                        clear();type("aaaw");await { value()==unique && !composing() }
                        clear();type("wqvb")
                        await { node("Suggestion: 您好")!=null && composing() }
                        action("Suggestion: 您好");await { value()=="您好" && !composing() }
                        clear();type("wqvbaaaw");await { value()=="你好$unique" && !composing() }
                        clear();type("qwer")
                        await { value()=="qwer" && composing() }
                        enter();await { value()=="qwer" && !composing() }
                        clear();type("znihao")
                        await { firstSuggestion()=="你好" }
                        action("Suggestion: 你好");await { value()=="你好" && !composing() }
                        type("wq");action("space");await { value()=="你好你" && !composing() }
                    }
                    if(layout=="hindi_phonetic") {
                        for(key in "mera") action(key.toString())
                        await { node("Suggestion: मेरा")!=null };action("space");await { value()=="नमस्ते मेरा " }
                        test.runOnMainSync { input.setText("keep old end");input.setSelection(5,8) };SystemClock.sleep(150)
                        for(key in "namaste") action(key.toString())
                        await { node("Suggestion: नमस्ते")!=null };action("Suggestion: नमस्ते");await { value()=="keep नमस्ते end" }
                    }
                    if(layout=="jyutping") {
                        action("1");await { value()=="你好1" }
                        test.runOnMainSync { input.setText("keep old end");input.setSelection(5,8) };SystemClock.sleep(150)
                        for(key in "neihou") action(key.toString())
                        await { node("Suggestion: 你好")!=null };action("space");await { value()=="keep 你好 end" }
                    }
                    if(layout=="sucheng") {
                        test.runOnMainSync { input.setText("") };SystemClock.sleep(150)
                        action("o");action("f");await { node("More candidates")!=null }
                        val first=firstSuggestion();action("More candidates")
                        val paged=firstSuggestion();check(paged!=null && first!=paged)
                        action("space");await { value()==paged }
                    }
                    if(layout=="intl") {
                        action("space");action("l",AccessibilityNodeInfo.ACTION_LONG_CLICK);action("space");await { value()=="É '" }
                        action("l",AccessibilityNodeInfo.ACTION_LONG_CLICK);action("Backspace");await { value()=="É '" }
                        test.runOnMainSync { input.setText("keep old end");input.setSelection(5,8) };SystemClock.sleep(150)
                        action("l",AccessibilityNodeInfo.ACTION_LONG_CLICK);check(value()=="keep old end");action("e");await { value()=="keep é end" }
                        action("l",AccessibilityNodeInfo.ACTION_LONG_CLICK);test.runOnMainSync { input.setSelection(0) };SystemClock.sleep(150)
                        action("e");await { value()=="Ekeep é end" }
                        test.runOnMainSync { input.setText("") };SystemClock.sleep(150)
                        action("q",AccessibilityNodeInfo.ACTION_LONG_CLICK);action("e");await { value()=="È" }
                        action("9",AccessibilityNodeInfo.ACTION_LONG_CLICK);action("0",AccessibilityNodeInfo.ACTION_LONG_CLICK);await { value()=="È[]" }
                        test.runOnMainSync { input.setText("don");input.setSelection(3) };SystemClock.sleep(150)
                        action("l",AccessibilityNodeInfo.ACTION_LONG_CLICK);action("space");await { value()=="don'" };action("t");await { value()=="don't" }
                    }
                    if(layout=="qwerty") {
                        action("p",AccessibilityNodeInfo.ACTION_LONG_CLICK);await { value()=="Ciao'" }
                    }
                    if(layout=="korean") {
                        action("Backspace");await { value()=="한그" };action("ㄹ");await { value()=="한글" }
                        action("space");await { value()=="한글 " }
                    }
                    if(layout=="vietnamese") {
                        action("Backspace");await { value()=="Tiến" };action("g");await { value()=="Tiếng" }
                        action("space");await { value()=="Tiếng " }
                    }
                    report.put(JSONObject().put("layout",layout).put("typed",expected).put("live_input",true))
                    File(context.filesDir,"layout-details.json").writeText(report.toString(2))
                } finally { test.runOnMainSync { activity.finish() } }
            }
        } finally {
            prefs.layout=original;prefs.quickLayouts=oldShortcuts;prefs.languageSwitchKey=oldLanguageKey
            if(quick) store.edit().putBoolean("learning",oldLearning).putString(EmojiHistory.key,oldEmojiHistory).apply()
            if(spelling) { prefs.setupLanguage=oldLanguage;prefs.autocorrect=oldAutocorrect }
        }
        return JSONObject().put("layouts",report).apply { if(!spelling) put("pinyin_space_and_selection",true) }
    }
}
