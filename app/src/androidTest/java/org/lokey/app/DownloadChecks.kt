package org.lokey.app

import android.app.*
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object DownloadChecks {
    fun modelDeletion(context:Context):JSONObject {
        val storage=Files.createTempDirectory(context.cacheDir.toPath(),"model-delete").toFile()
        val sandbox=object:ContextWrapper(context) {
            override fun getApplicationContext():Context=this
            override fun getFilesDir()=storage
            override fun getSharedPreferences(name:String,mode:Int)=context.getSharedPreferences("${storage.name}-$name",mode)
        }
        val prefs=Prefs(sandbox).apply { modelPair("gemma","qwen_asr");setupLanguage="English" }
        val alias=listOf("model:${Models.qwenEncoder.id}")
        fun delete(model:Models.Model):Boolean {
            val done=CountDownLatch(1);var success=false
            Models.delete(sandbox,model) { success=it;done.countDown() }
            check(done.await(10,TimeUnit.SECONDS))
            return success
        }
        try {
            val queue=sandbox.getSharedPreferences("downloads",Context.MODE_PRIVATE)
            queue.edit().putString("queue","model:lfm\nmodel:qwen\nmodel:cohere\n${TinyTranslate.key}").apply()
            check(Downloads.pending(sandbox)==listOf("model:cohere",TinyTranslate.key))
            queue.edit().putString("revision.model:qwen",Models.text.last().url).apply()
            check("model:qwen" in Downloads.pending(sandbox))
            queue.edit().putString("revision.model:qwen","old-revision").apply()
            check("model:qwen" !in Downloads.pending(sandbox))
            queue.edit().clear().apply()
            val model=Models.file(sandbox,Models.qwenAsr)
            val encoder=Models.file(sandbox,Models.qwenEncoder)
            val partial=File(model.path+".part")
            val legacy=File(model.parentFile,"Qwen3-ASR-0.6B-Q8_0.gguf")
            val other=Models.file(sandbox,Models.cohere)
            val text=Models.file(sandbox,Models.text.first())
            for(file in listOf(model,encoder,partial,legacy,other,text)) file.writeBytes(ByteArray(1025))
            check(Models.ready(sandbox,Models.qwenAsr))
            check(Downloads.beginDelete(sandbox,alias))
            try { check(!delete(Models.qwenAsr) && model.exists() && encoder.exists()) }
            finally { Downloads.finishDelete(alias) }
            check(delete(Models.qwenAsr))
            check(listOf(model,encoder,partial,legacy).none { it.exists() })
            check(!Models.ready(sandbox,Models.qwenAsr))
            check(Models.selectedVoice(sandbox,prefs)==Models.cohere && prefs.model=="gemma" && other.exists() && text.exists())
            prefs.speechModel=Models.qwenAsr.id
            check(Models.selectedVoice(sandbox,prefs)==Models.cohere)
            for((predictor,oldName) in Models.text.zip(listOf("LFM2.5-350M-Q4_K_M.gguf","Qwen3.5-0.8B-Q4_K_M.gguf"))) {
                val old=File(text.parentFile,oldName).apply { writeBytes(ByteArray(1025)) }
                val file=Models.file(sandbox,predictor).apply { writeText("GGUFfixture") }
                check(!Models.ready(sandbox,predictor) && predictor.sha256.length==64)
                val fixture=predictor.copy(bytes=file.length(),sha256=sha256(file))
                file.writeText("GGUFfixturE")
                Models.recoverUpgrades(sandbox,listOf(fixture))
                check(runCatching { Models.validate(file,fixture) }.isFailure && old.exists())
                file.writeText("GGUFfixture")
                Models.validate(file,fixture)
                check(Models.previous(sandbox,fixture)!=null)
                File(old.path+".part").writeText("partial")
                File(old.path+".part.validator").writeText("validator")
                Models.recoverUpgrades(sandbox,listOf(fixture))
                check(Models.previous(sandbox,fixture)==null && !File(old.path+".part.validator").exists())
                check(!old.exists() && Models.ready(sandbox,fixture))
                old.writeText("retired")
                val pending=File(file.path+".part").apply { writeText("resume") }
                val done=CountDownLatch(1)
                Models.discardPrevious(sandbox,fixture) { if(it) done.countDown() }
                check(done.await(10,TimeUnit.SECONDS) && !old.exists() && pending.readText()=="resume")
                Models.validate(file,fixture)
            }
            return JSONObject().put("multipart_removed",true).put("partial_removed",true).put("alias_guard",true)
                .put("installed_fallback",true).put("predictor_checksums",true)
        } finally {
            storage.deleteRecursively()
            for(name in listOf("lokey","downloads")) context.deleteSharedPreferences("${storage.name}-$name")
        }
    }

    private fun find(view:View,label:String):View? {
        if(view.contentDescription?.toString()==label || view is TextView && view.text.toString()==label) return view
        if(view is ViewGroup) for(i in 0 until view.childCount) find(view.getChildAt(i),label)?.let { return it }
        return null
    }
    private fun scroll(view:View):ScrollView? {
        if(view is ScrollView) return view
        if(view is ViewGroup) for(i in 0 until view.childCount) scroll(view.getChildAt(i))?.let { return it }
        return null
    }
    private fun icon(view:View):SwitchIcon? {
        if(view is SwitchIcon) return view
        if(view is ViewGroup) for(i in 0 until view.childCount) icon(view.getChildAt(i))?.let { return it }
        return null
    }
    fun run(test:Instrumentation,context:Context):JSONObject {
        val prefs=Prefs(context);val originalModel=prefs.model;val originalSwitch=prefs.switchId;val originalSound=prefs.soundEnabled
        val notifications=context.getSystemService(NotificationManager::class.java)
        var activity:Activity?=null
        val model=Models.text.firstOrNull { !Models.ready(context,it) } ?: Models.text.first()
        val key="model:${model.id}";val partial=File(Models.file(context,model).path+".part");val existed=partial.exists()

        fun await(message:String,condition:()->Boolean) {
            val until=SystemClock.uptimeMillis()+60000
            while(SystemClock.uptimeMillis()<until) { if(condition()) return;SystemClock.sleep(100) }
            error(message+": "+Downloads.state(context,key))
        }
        fun open(page:String):Activity {
            val next=test.startActivitySync(Intent().setClass(context,MainActivity::class.java).putExtra("page",page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            var ready=false
            await("Lost app focus") { test.runOnMainSync { ready=next.hasWindowFocus() };ready }
            activity=next;return next
        }
        fun root()=(activity!!.findViewById<ViewGroup>(android.R.id.content)).getChildAt(0)
        fun capture(name:String) { test.runOnMainSync {
            val view=activity!!.window.decorView
            val image=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888);view.draw(Canvas(image))
            File(context.filesDir,name+".png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) };image.recycle()
        } }
        try {
            for(switch in Switches.profiles) check(context.assets.list("switches/${switch.id}")!!.size==switch.samples)
            prefs.switchId="cherry_red";open("feel")
            SystemClock.sleep(500)
            test.runOnMainSync {
                val original=root();val position=scroll(original)!!;position.scrollTo(0,200);val top=position.scrollY
                find(original,Switches.profiles.first { it.id=="cherry_brown" }.let { "${it.name}, ${it.kind}" })!!.performClick()
                check(root()===original && position.scrollY==top) { "Switch selection rebuilt the page" }
                find(original,"Cherry MX Red, Linear")!!.performClick()
                check(root()===original && position.scrollY==top)
                check(icon(find(original,"Cherry MX Brown, Tactile")!!)!!.available)
            }
            capture("downloads-switches")
            open("models")
            test.runOnMainSync {
                val original=root();val position=scroll(original)!!;position.scrollTo(0,200);val top=position.scrollY
                find(original,"Select automatic model")!!.performClick()
                check(root()===original && position.scrollY==top) { "Automatic selection rebuilt the page" }
                val installed=Models.text.first { Models.ready(context,it) }
                find(original,"Model action: ${installed.id}")!!.performClick()
                check(root()===original && position.scrollY==top) { "Model selection rebuilt the page" }
            }
            activity=test.startActivitySync(Intent().setClass(context,SetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            test.runOnMainSync {
                find(root(),"Setup continue")!!.performClick()
                val original=root();val position=scroll(original)!!;position.scrollTo(0,100);val top=position.scrollY
                find(original,"Setup model: qwen")!!.performClick()
                check(root()===original && position.scrollY==top) { "Setup model selection rebuilt the page" }
                find(original,"Setup model: gemma")!!.performClick()
                check(root()===original && position.scrollY==top)
            }
            open("models")
            var background=false;var resumed=false
            if(!Models.ready(context,model)) {
                test.runOnMainSync { find(root(),"Model action: ${model.id}")!!.performClick() }
                await("No download progress") { Downloads.state(context,key)?.bytes?.let { it>0 }==true }
                check(notifications.activeNotifications.isEmpty()) { "Downloads must not show notifications" }
                test.runOnMainSync {
                    val card=find(root(),"Model action: ${model.id}")!!.parent.parent as View
                    card.requestRectangleOnScreen(android.graphics.Rect(0,0,card.width,card.height),true)
                }
                SystemClock.sleep(500)
                capture("downloads-model")
                val before=Downloads.state(context,key)!!.bytes
                test.runOnMainSync { find(root(),"Feel")!!.performClick() }
                await("Page change stopped download") { Models.ready(context,model) || (Downloads.state(context,key)?.bytes ?: 0)>before }
                context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                val leaving=Downloads.state(context,key)?.bytes ?: 0
                await("Backgrounding stopped download") { Models.ready(context,model) || (Downloads.state(context,key)?.bytes ?: 0)>leaving }
                background=true
                if(Downloads.state(context,key)?.active==true) {
                    Downloads.cancel(context,key);await("Cancellation did not finish") { Downloads.state(context,key)?.active==false }
                    val kept=partial.length();check(kept>0)
                    open("models")
                    test.runOnMainSync { find(root(),"Model action: ${model.id}")!!.performClick() }
                    await("Partial download did not resume") { Models.ready(context,model) || Downloads.state(context,key)?.let { it.resumedBytes==kept && it.bytes>kept }==true }
                    resumed=true
                    if(Downloads.state(context,key)?.active==true) { Downloads.cancel(context,key);await("Resume cancellation failed") { Downloads.state(context,key)?.active==false } }
                }
            }
            var feedback:Feedback?=null
            test.runOnMainSync { feedback=Feedback(context,prefs);prefs.soundEnabled=true }
            try {
                await("Recordings did not decode") { listOf("cherry_red","cherry_brown","cherry_blue").all { feedback!!.loadedSamples(it)>=Switches.profiles.first { p -> p.id==it }.samples } }
                test.runOnMainSync { prefs.switchId="cherry_red";check(feedback!!.tap("a")>0) { "Red playback did not start; check Silent / DND" } }
            } finally { test.runOnMainSync { feedback?.close() } }
            return JSONObject().put("all_eight_switches_bundled",true).put("switch_decoding",true).put("selection_preserves_views_and_scroll",true)
                .put("model_progress",true).put("no_notifications",true).put("continues_across_pages_and_background",background).put("partial_retry",resumed)
        } finally {
            if(Downloads.state(context,key)?.active==true) { Downloads.cancel(context,key);await("Could not stop test download") { Downloads.state(context,key)?.active==false } }
            if(!existed && !Models.ready(context,model)) { partial.delete();File(partial.path+".validator").delete() }
            prefs.model=originalModel;prefs.switchId=originalSwitch;prefs.soundEnabled=originalSound
            activity?.let { a -> test.runOnMainSync { a.finish() } }
        }
    }
}
