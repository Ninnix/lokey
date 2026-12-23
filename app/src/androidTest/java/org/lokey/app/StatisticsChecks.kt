package org.lokey.app

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object StatisticsChecks {
    fun storage(context:Context):JSONObject {
        val name="typing_statistics_fixture"
        context.deleteSharedPreferences(name)
        val fixture=TypingStats(context,name)
        try {
            val empty=fixture.snapshot()
            check(!fixture.enabled)
            fun finish(elapsed:Long,text:String="abcdefghij")=SpeedRun("abcdefghij").apply {
                update("a",1000);update(text,1000+elapsed)
            }
            fixture.speedTest(finish(1000))
            fixture.suggestion(10);fixture.correction();fixture.dictation();fixture.sample("lfm",500)
            fixture.speechSample("parakeet",16_000,500);fixture.flush()
            check(fixture.snapshot()==empty && TypingStats(context,name).snapshot()==empty)
            fixture.enabled=true
            check(fixture.bestSpeed()==null)
            fixture.speedTest(SpeedRun("abcd").apply { update("a",1000) })
            fixture.speedTest(finish(1000).apply { disqualify() })
            fixture.speedTest(finish(1000,"abcdXXghij"))
            check(fixture.bestSpeed()==null)
            fixture.speedTest(finish(4000))
            check(fixture.bestSpeed()!!.getDouble("wpm")==30.0)
            fixture.speedTest(finish(2000,"abcdefghiX"))
            fixture.speedTest(finish(3000))
            val best=TypingStats(context,name).bestSpeed()!!
            check(best.getDouble("wpm")==54.0 && best.getDouble("accuracy")==90.0)
            check(best.getInt("combo")==9 && best.getInt("score")==90 && best.getString("language")=="en")
            for(ms in 1..67) fixture.sample("lfm",ms*1_000_000L)
            fixture.sample("qwen",25_000_000L);fixture.suggestion(4);fixture.correction();fixture.dictation()
            fixture.speechSample("parakeet",32_000,800_000_000L);fixture.speechSample("parakeet",16_000,400_000_000L)
            fixture.flush()
            val saved=TypingStats(context,name).snapshot()
            check(saved.suggestions==1L && saved.characters==4L && saved.corrections==1L && saved.dictations==1L)
            check(saved.models["lfm"]==TypingStats.Timing(64,35.5,64.0) && saved.models["qwen"]==TypingStats.Timing(1,25.0,25.0))
            check(saved.models["parakeet"]==TypingStats.Timing(2,400.0,400.0))
            check(TypingStats(context,name).enabled)
            fixture.enabled=false
            fixture.speedTest(finish(1000))
            check(fixture.bestSpeed()==null)
            fixture.enabled=true
            check(fixture.bestSpeed()!!.getDouble("wpm")==54.0)
            fixture.enabled=false
            fixture.suggestion(1);fixture.correction();fixture.dictation();fixture.sample("lfm",300);fixture.flush()
            check(fixture.snapshot()==saved && !TypingStats(context,name).enabled)
            fixture.reset()
            check(!fixture.enabled && fixture.snapshot()==empty && TypingStats(context,name).snapshot()==empty)
            fixture.enabled=true
            check(fixture.bestSpeed()==null)
            fixture.suggestion(3);fixture.sample("lfm",100)
            fixture.speedTest(finish(1000))
            fixture.reset();fixture.flush()
            val reset=TypingStats(context,name)
            check(reset.enabled && reset.snapshot()==empty && reset.bestSpeed()==null)
            return JSONObject().put("off_by_default",true).put("paused",true).put("reset_and_reopen",true)
                .put("bounded_timings",true).put("fastest_qualifying_run_only",true)
        } finally { context.deleteSharedPreferences(name) }
    }
    fun run(test:Instrumentation,context:Context):JSONObject {
        check(context.packageName=="org.lokey.app.features")
        storage(context)
        val prefs=Prefs(context);val stats=TypingStats.shared(context);val before=stats.snapshot()
        val recording=stats.enabled
        val layout=prefs.layoutSelection;val shortcuts=prefs.quickLayouts;val language=prefs.setupLanguage
        val correction=prefs.autocorrect;val modelId=prefs.model
        val spacebar=prefs.spacebarAction
        val info=test.uiAutomation.serviceInfo
        info.flags=info.flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        test.uiAutomation.serviceInfo=info
        fun start(page:String)=test.startActivitySync(Intent(context,MainActivity::class.java).putExtra("page",page)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        fun find(view:View,label:String):TextView? {
            if(view is TextView && view.text.toString()==label) return view
            if(view is ViewGroup) for(i in 0 until view.childCount) find(view.getChildAt(i),label)?.let { return it }
            return null
        }
        fun checkButtonIcons(root:View,vararg labels:String) {
            for(label in labels) {
                val button=find(root,context.tr(label)) ?: error("Missing $label button")
                check(button.isClickable && button.compoundDrawablesRelative[0] is FeelIcon) { "Missing icon on $label" }
            }
        }
        fun await(label:String,condition:()->Boolean) {
            val end=SystemClock.uptimeMillis()+15_000
            while(SystemClock.uptimeMillis()<end) { if(condition()) return;SystemClock.sleep(30) }
            error("Timed out waiting for $label")
        }
        fun node(matches:(String)->Boolean):AccessibilityNodeInfo? {
            if(android.os.Build.VERSION.SDK_INT>=34) test.uiAutomation.clearCache()
            fun walk(node:AccessibilityNodeInfo):AccessibilityNodeInfo? {
                if(node.packageName==context.packageName && matches(node.contentDescription?.toString().orEmpty())) return node
                for(i in 0 until node.childCount) node.getChild(i)?.let { walk(it) }?.let { return it }
                return null
            }
            for(window in test.uiAutomation.windows) if(window.type==AccessibilityWindowInfo.TYPE_INPUT_METHOD) window.root?.let { walk(it) }?.let { return it }
            return null
        }
        fun type(text:String) {
            for(c in text) {
                val name=if(c==' ') "Space" else c.toString()
                val key=node { it.substringBefore(',').equals(name,true) } ?: error("Missing key $name")
                check(key.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            }
        }
        val links=ArrayList<File>()
        val fixtures=File(context.getExternalFilesDir(null),"statistics-fixtures")
        fun stage(model:Models.Model) {
            for(part in listOf(model)+model.parts) {
                val installed=Models.file(context,part)
                val source=File(fixtures,part.filename)
                if(!installed.exists() && source.isFile) { android.system.Os.symlink(source.path,installed.path);links.add(installed) }
            }
        }
        var activity:android.app.Activity?=null
        try {
            stats.enabled=true
            prefs.layout="qwerty";prefs.setupLanguage="English";prefs.autocorrect=true;prefs.spacebarAction=SpacebarAction.Cursor
            val typing=start("lab").also { activity=it }
            await("editor window") { typing.hasWindowFocus() }
            fun editor(private:Boolean=false):EditText {
                lateinit var editor:EditText
                val manager=typing.getSystemService(InputMethodManager::class.java)
                test.runOnMainSync {
                    editor=EditText(typing).apply {
                        inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
                        if(private) imeOptions=EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                        importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
                    }
                    typing.setContentView(editor);editor.requestFocus();manager.restartInput(editor);manager.showSoftInput(editor,0)
                }
                await("keyboard") {
                    test.runOnMainSync { manager.showSoftInput(editor,0) }
                    node { it.startsWith("Space,") }!=null
                }
                SystemClock.sleep(150)
                return editor
            }
            fun value(editor:EditText):String {
                var text="";test.runOnMainSync { text=editor.text.toString() };return text
            }
            val first=editor()
            val prefix="tomor"
            type(prefix)
            fun completion()=node { it.startsWith("Suggestion: $prefix",true) && it.length>"Suggestion: $prefix".length }
            await("longer suggestion") { completion()!=null }
            val suggestion=completion()!!;val word=suggestion.contentDescription.toString().removePrefix("Suggestion: ")
            check(suggestion.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            await("accepted suggestion") { value(first)=="$word " && stats.snapshot().suggestions==before.suggestions+1 }
            check(stats.snapshot().characters==before.characters+word.codePointCount(prefix.length,word.length))
            val second=editor();type("teh ")
            await("applied autocorrection") { value(second)=="the " && stats.snapshot().corrections==before.corrections+1 }
            val normal=stats.snapshot()
            prefs.spacebarAction=SpacebarAction.Prediction
            val secret=editor(private=true);type("teh ")
            await("private text") { value(secret)=="teh " }
            check(stats.snapshot()==normal)
            prefs.autocorrect=false
            val predicted=editor();type(prefix)
            fun firstSuggestion()=node { it.startsWith("Suggestion: ") }?.contentDescription?.toString()?.removePrefix("Suggestion: ")
            await("first spacebar prediction") { firstSuggestion()?.let { it.startsWith(prefix,true) && it.length>prefix.length }==true }
            val accepted=firstSuggestion()!!
            type(" ")
            await("prediction inserted by spacebar") { value(predicted)=="$accepted " && stats.snapshot().suggestions==normal.suggestions+1 }
            val ordinary=editor();type(prefix)
            await("prediction before holding space") { firstSuggestion()?.startsWith(prefix,true)==true }
            val space=node { it.startsWith("Space,") }!!
            check(space.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK))
            await("ordinary space on hold") { value(ordinary)=="$prefix " }
            check(stats.snapshot().suggestions==normal.suggestions+1)
            test.runOnMainSync { typing.finish() };activity=null

            val timed=JSONObject()
            for(model in Models.text) {
                stage(model)
                if(!Models.ready(context,model)) continue
                prefs.model=model.id
                val done=CountDownLatch(1)
                val engine=Prediction(context,prefs)
                try {
                    test.runOnMainSync { engine.request("See you ",trackTiming=true) { if(it.neural && it.words.isNotEmpty()) done.countDown() } }
                    check(done.await(45,TimeUnit.SECONDS)) { "No autocomplete result for ${model.id}" }
                    val timing=stats.snapshot().models.getValue(model.id)
                    check(timing.count>0 && timing.medianMs>0)
                    timed.put(model.id,JSONObject().put("samples",timing.count).put("median_ms",timing.medianMs))
                } finally { engine.close() }
            }
            val speech=JSONObject()
            val wav=File(fixtures,"jfk.wav")
            if(wav.isFile) {
                val audio=SpeechChecks.audio(wav)
                for(model in Models.voices) {
                    stage(model)
                    if(!Models.ready(context,model)) continue
                    val encoder=model.parts.firstOrNull()?.let { Models.file(context,it).path }.orEmpty()
                    check(Native.loadSpeech(Models.file(context,model).path,encoder)) { "Could not load ${model.id}" }
                    val transcript=Voice.transcribe(audio) { stats.speechSample(model.id,audio.size,it) }
                    check(transcript.contains("country",true) && transcript.contains("ask",true)) { "Voice fixture failed for ${model.id}" }
                    val timing=stats.snapshot().models.getValue(model.id)
                    check(timing.count>0 && timing.medianMs>0)
                    check(Voice.transcribe(FloatArray(16_000)) { error("Silence recorded a speech sample") }.isEmpty())
                    speech.put(model.id,JSONObject().put("samples",timing.count).put("median_ms_per_audio_second",timing.medianMs))
                }
            }
            val feel=start("feel").also { activity=it }
            await("Feel window") { feel.hasWindowFocus() }
            test.runOnMainSync {
                val root=feel.window.decorView
                check(find(root,context.tr("Input & design credits"))!!.isClickable)
                val typing=find(root,context.tr("Typing features"))!!
                check(generateSequence<View>(typing) { it.parent as? View }.first { it.isClickable }.performClick())
                checkButtonIcons(root,"Erase learned data")
                check(find(root,context.tr("Spacebar action"))!=null && find(root,context.tr("Prediction"))!!.isSelected)
                check(find(root,context.tr("Dictation"))!!.performClick())
                check(Prefs(context).spacebarAction==SpacebarAction.Dictation && find(root,context.tr(SpacebarAction.Dictation.help))!=null)
            }
            val models=start("models").also { activity=it }
            await("Models window") { models.hasWindowFocus() }
            test.runOnMainSync {
                val root={ models.window.decorView }
                fun modelLink(label:String)=find(root(),context.tr(label))!!.parent.parent as ViewGroup
                for(label in listOf("Supported languages","Statistics for nerds","Models & inference credits","Privacy policy")) {
                    val link=modelLink(label)
                    check(link.isClickable && (link.getChildAt(0) as android.widget.ImageView).drawable is FeelIcon)
                }
                val allowed=context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED
                checkButtonIcons(root(),if(allowed) "Microphone is allowed" else "Allow microphone")
                modelLink("Statistics for nerds").performClick()
                check((find(root(),context.getString(R.string.ui_record_statistics)) as android.widget.Switch).isChecked)
                check(find(root(),context.tr("Characters saved"))!=null)
                for(label in listOf("Suggestions accepted","Autocorrections applied","Dictations inserted"))
                    check(find(root(),context.tr(label))!!.compoundDrawablesRelative[0] is FeelIcon)
                for(label in listOf("Autocomplete speed","Dictation speed")) check(find(root(),context.tr(label))!=null)
                val voice=Models.selectedVoice(context,prefs,ModelLanguages.dictationLanguage(context,prefs))
                val dictation=allowed && Models.ready(context,voice)
                for(model in Models.text+Models.voices) {
                    val title=find(root(),model.title)
                    check((title!=null)==(model.id in stats.snapshot().models && (model in Models.text || dictation)))
                    if(title!=null) {
                        val logo=(title.parent as ViewGroup).getChildAt(0) as android.widget.ImageView
                        check(logo.drawable!=null && logo.importantForAccessibility==View.IMPORTANT_FOR_ACCESSIBILITY_NO)
                    }
                }
            }
            val view=models.window.decorView
            val saved=stats.snapshot()
            fun record()=find(view,context.getString(R.string.ui_record_statistics)) as android.widget.Switch
            fun heading()=find(view,context.tr("Characters saved"))!!.currentTextColor
            fun capture(name:String) {
                val image=android.graphics.Bitmap.createBitmap(view.width,view.height,android.graphics.Bitmap.Config.ARGB_8888)
                view.draw(android.graphics.Canvas(image))
                File(context.filesDir,name).outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
                image.recycle()
            }
            var activeColor=0
            test.waitForIdleSync()
            test.runOnMainSync {
                activeColor=heading()
                record().performClick()
            }
            test.waitForIdleSync()
            test.runOnMainSync {
                check(!stats.enabled && !record().isChecked && heading()!=activeColor)
                check(find(view,context.getString(R.string.ui_reset_statistics))!!.isClickable)
                check(stats.snapshot()==saved)
                capture("statistics-off.png")
                record().performClick()
            }
            test.waitForIdleSync()
            test.runOnMainSync {
                check(stats.enabled && record().isChecked && heading()==activeColor && stats.snapshot()==saved)
                capture("typing-statistics.png")
                val body=models.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
                val scroll=(0 until body.childCount).map(body::getChildAt).filterIsInstance<android.widget.ScrollView>().single()
                scroll.scrollTo(0,scroll.getChildAt(0).height)
                capture("dictation-statistics.png")
            }
            return JSONObject().put("persisted_bounded_timings",true).put("accepted_suggestion_and_saved_characters",true)
                .put("committed_autocorrection",true).put("private_field_excluded",true).put("metric_icons_and_model_logos",true).put("button_icons",7)
                .put("spacebar_prediction_and_setting",true)
                .put("recording_toggle_preserves_totals_and_restores_color",true)
                .put("models",timed).put("speech_models",speech)
        } finally {
            activity?.let { current -> test.runOnMainSync { current.finish() } }
            Native.release();links.forEach { it.delete() }
            prefs.layout=layout;prefs.quickLayouts=shortcuts;prefs.setupLanguage=language;prefs.autocorrect=correction;prefs.model=modelId
            prefs.spacebarAction=spacebar
            stats.flush();stats.enabled=recording
        }
    }
}
