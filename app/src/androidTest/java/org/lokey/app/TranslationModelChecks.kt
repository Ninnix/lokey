package org.lokey.app

import android.app.Instrumentation
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.system.Os
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object TranslationModelChecks {
    fun packs(test:Instrumentation,context:Context):JSONObject {
        val pair=Translation.Direction("English","Italian")
        val reverse=Translation.Direction("Italian","English")
        val names=ModelLanguages.all(context).map { it.name }
        val catalog=names.flatMap { name ->
            val other=if(name=="English") "Italian" else "English"
            TinyTranslate.required(context,Translation.Direction(name,other))+TinyTranslate.required(context,Translation.Direction(other,name))
        }.distinct()
        check(names.size==75 && catalog.size==226)
        check(catalog.any { it.name.endsWith("/tl_out.ttpack") })
        check(TinyTranslate.required(context,names).toSet()==catalog.toSet())
        val three=listOf("Spanish","English","Italian")
        val group=TinyTranslate.required(context,three+"Spanish")
        check(group.size==10 && group.distinct().size==10)
        for(from in three) for(to in three) if(from!=to)
            check(group.containsAll(TinyTranslate.required(context,Translation.Direction(from,to))))
        check(Downloads.state(context,TinyTranslate.key)?.active!=true)
        fun install(direction:Translation.Direction):Int {
            val missing=TinyTranslate.missing(context,direction)
            // Complete local fixtures exercise job resume without spending cellular data.
            for(pack in missing) check(File(pack.file(context).path+".part").length()==pack.bytes) { "Stage ${pack.name}.part first" }
            val done=CountDownLatch(1)
            var error:String?=null
            test.runOnMainSync {
                if(missing.isNotEmpty()) {
                    val bar=TranslationBar(context,Prefs(context),LocalEditor(context),direction,{},{},{},{},{})
                    val footer=bar.getChildAt(2) as android.widget.LinearLayout
                    val action=footer.getChildAt(1) as android.widget.TextView
                    check(action.text.contains(TinyTranslate.size(context,direction)))
                    check(action.performClick() && Downloads.state(context,TinyTranslate.key)?.active==true)
                    check(TinyTranslate.tools(context)==listOf(direction.from,direction.target))
                    check(action.performClick() && Downloads.state(context,TinyTranslate.key)?.active==false)
                    // Resume an older, one-direction job before adding the reverse files in the grid.
                    context.getSharedPreferences("downloads",Context.MODE_PRIVATE).edit()
                        .remove("model:tinytranslate.tools").putString(TinyTranslate.key,direction.from+"|"+direction.target).apply()
                    Downloads.start(context,TinyTranslate.key) { error=it;done.countDown() }
                } else {
                    TinyTranslate.download(context,direction)
                    check(Downloads.state(context,TinyTranslate.key)?.active!=true)
                    done.countDown()
                }
            }
            check(done.await(60,TimeUnit.SECONDS) && error==null) { error ?: "Pack installation timed out" }
            check(TinyTranslate.files(context,direction)?.size==5)
            check(MainActivity.translationSetup(context,direction)==null)
            return missing.size
        }
        val first=install(pair)
        val before=TinyTranslate.files(context,pair)!!.associateWith { it.lastModified() }
        val second=TinyTranslate.missing(context,reverse)
        check(second.size<=2 && second.all { File(it.file(context).path+".part").length()==it.bytes })
        val store=context.getSharedPreferences("lokey",Context.MODE_PRIVATE)
        val original=listOf("setup_language","translation_source","translation_target").associateWith { store.getString(it,null) }
        val prefs=Prefs(context)
        try {
            prefs.setupLanguage="French";prefs.translationTarget="Spanish"
            val chosen=listOf("Italian","English")
            test.runOnMainSync {
                TinyTranslate.download(context,chosen.take(1))
                check(Downloads.state(context,TinyTranslate.key)?.active!=true)
                TinyTranslate.download(context,chosen)
                check(TinyTranslate.selection(context)==chosen)
                if(second.isNotEmpty()) {
                    check(Downloads.state(context,TinyTranslate.key)?.active==true)
                    Downloads.cancel(context,TinyTranslate.key)
                    check(prefs.translationTarget=="Spanish")
                    TinyTranslate.download(context,chosen)
                }
            }
            val end=SystemClock.uptimeMillis()+60000
            while(Downloads.state(context,TinyTranslate.key)?.active==true && SystemClock.uptimeMillis()<end) SystemClock.sleep(50)
            check(TinyTranslate.size(context,chosen).isEmpty())
            check(Translation.initial(context,prefs)==reverse.copy(automatic=false))
            check(prefs.setupLanguage=="French" && TinyTranslate.files(context,reverse)?.size==5)
        } finally {
            store.edit().apply { original.forEach { (key,value) -> putString(key,value) } }.apply()
        }
        check(install(pair)==0 && before.all { (file,stamp) -> file.lastModified()==stamp })
        val additional=listOf("French","Spanish")
        val newPacks=TinyTranslate.required(context,additional).filterNot { it.installed(context) }
        val staged=newPacks.isNotEmpty() && newPacks.all { File(it.file(context).path+".part").length()==it.bytes }
        if(staged) {
            val initial=Translation.initial(context,prefs)
            test.runOnMainSync {
                TinyTranslate.download(context,pair.choose(true,"French","English"))
                check(Downloads.state(context,TinyTranslate.key)?.active==true)
                TinyTranslate.download(context,pair.choose(false,"Spanish","English"))
                check(TinyTranslate.queued(context).toSet()==newPacks.toSet())
            }
            val end=SystemClock.uptimeMillis()+60000
            while(Downloads.state(context,TinyTranslate.key)?.active==true && SystemClock.uptimeMillis()<end) SystemClock.sleep(50)
            check(TinyTranslate.size(context,additional).isEmpty() && Translation.initial(context,prefs)==initial)
            check(before.all { (file,stamp) -> file.lastModified()==stamp })
        }
        test.runOnMainSync {
            val editor=LocalEditor(context).apply { setText("Can you send me the address?");setSelection(length()) }
            val bar=TranslationBar(context,Prefs(context),editor,pair,{},{},{},{},{})
            val width=(360*context.resources.displayMetrics.density).toInt()
            bar.measure(android.view.View.MeasureSpec.makeMeasureSpec(width,android.view.View.MeasureSpec.EXACTLY),0)
            bar.layout(0,0,width,bar.measuredHeight)
            val bitmap=android.graphics.Bitmap.createBitmap(width,bar.height,android.graphics.Bitmap.Config.ARGB_8888)
            bar.draw(android.graphics.Canvas(bitmap))
            File(context.filesDir,"translation-bar.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
            bitmap.recycle()
        }
        return JSONObject().put("languages",names.size).put("packs",catalog.size).put("initial",first)
            .put("reverse",second.size).put("shared_files_unchanged",true).put("bidirectional_selection",true)
            .put("queued_tool_choices",staged)
    }

    fun run(test:Instrumentation,context:Context):JSONObject {
        val directory=File(context.cacheDir,"translation-model-check").apply { deleteRecursively();mkdirs() }
        val sandbox=object:ContextWrapper(context) {
            override fun getApplicationContext():Context=this
            override fun getFilesDir()=directory
            override fun getSharedPreferences(name:String,mode:Int)=context.getSharedPreferences("translation-model-check.$name",mode)
        }
        val prefs=Prefs(sandbox);prefs.model="qwen"
        val rows=JSONArray();lateinit var engine:Translation
        test.runOnMainSync { engine=Translation(sandbox) }
        fun missing() {
            test.runOnMainSync {
                var response:Translation.Result?=null
                engine.request("Ti va un caffè?","English","Italian") { response=it }
                check(response==Translation.Result("Ti va un caffè?","English"))
                val setup=checkNotNull(MainActivity.translationSetup(sandbox,Translation.Direction("Italian","English")))
                check(setup.getStringExtra("page")=="models" && setup.getStringExtra("suggestModel")=="translate")
            }
        }
        fun translate(source:String,target:String,expected:String,cached:Boolean=false) {
            prefs.setupLanguage=if(target=="English") "Italian" else "English"
            val done=CountDownLatch(1);var answer:Translation.Result?=null;var busy=0
            val start=SystemClock.elapsedRealtime()
            test.runOnMainSync { engine.request(source,target) {
                if(it.busy) busy++ else { answer=it;done.countDown() }
            } }
            check(done.await(60,TimeUnit.SECONDS)) { "TinyTranslate timed out" }
            val result=checkNotNull(answer)
            check(result.engine=="TinyTranslate") { "$result" }
            rows.put(JSONObject().put("model",result.engine).put("source",source).put("from",prefs.setupLanguage).put("target",target).put("text",result.text)
                .put("error",result.error ?: JSONObject.NULL).put("busy_updates",busy).put("ms",SystemClock.elapsedRealtime()-start))
            File(context.filesDir,"translation-model-details.json").writeText(rows.toString(2))
            check(result.error==null && Regex(expected,RegexOption.IGNORE_CASE).containsMatchIn(result.text)) { "$result" }
            check(!result.text.contains("<think>") && !result.text.contains("<|im_"))
            check(if(cached) busy==0 else busy>0) { "Translation cache ignored model identity" }
        }
        try {
            val languages=Languages.shared(context)
            check(languages.translationLanguage("Ciao, come stai?")=="Italian")
            check(languages.translationLanguage("Hello, how are you?")=="English")
            check(languages.translationLanguage("¿Cómo estás?")=="Spanish")
            check(languages.translationLanguage("No")==null)
            check(languages.translationLanguage("👋 18:45")==null)
            check(languages.translationLanguage("こんにちは")==null)
            check(languages.translationLanguage("Meeting at the station 明天")==null)
            val technical="Apri una pull request su GitHub per il ramo tiny-asr."
            check(languages.translationLanguage(technical)=="English")
            prefs.setupLanguage="English";prefs.translationTarget="English"
            val english=Translation.initial(sandbox,prefs)
            check(english==Translation.Direction("English","Italian"))
            prefs.translationTarget="French"
            check(Translation.initial(sandbox,prefs).target=="French")
            prefs.setupLanguage="Italian";prefs.translationTarget="English"
            val italian=Translation.initial(sandbox,prefs)
            check(italian==Translation.Direction("Italian","English"))
            val reverse=italian.choose(true,"English","Italian")
            check(reverse==english.copy(automatic=false))
            check(italian.swapped()==reverse && reverse.swapped()==italian.copy(automatic=false))
            check(reverse.choose(true,null,"Italian")==italian)
            check(italian.choose(false,"Italian","Italian")==reverse)
            test.runOnMainSync {
                var source=false
                var swapped=false
                val bar=TranslationBar(sandbox,prefs,LocalEditor(sandbox),italian,{ source=it },{ swapped=true },{},{},{})
                val row=bar.getChildAt(0) as android.widget.LinearLayout
                val from=row.getChildAt(0) as android.widget.TextView
                check(from.text==sandbox.tr("%1\$s (Auto)",sandbox.tr("Italian")) && from.performClick() && source)
                check(row.getChildAt(1).performClick() && swapped)
                fun checkFlags(picker:TranslationLanguages) {
                    val list=picker.getChildAt(2) as android.widget.ListView
                    val adapter=list.adapter
                    check(adapter.count==75)
                    var row:android.widget.TextView?=null
                    for(i in 0 until adapter.count) {
                        row=adapter.getView(i,row,list) as android.widget.TextView
                        val language=ModelLanguages.all(sandbox).single { it.name==adapter.getItem(i) }
                        check(row.text.startsWith(language.flag()+"  "+sandbox.tr(language.name)))
                        check(row.contentDescription==sandbox.tr(language.name))
                    }
                }
                var chosen:String?=""
                val picker=TranslationLanguages(sandbox,prefs,italian,true,{}) { chosen=it }
                checkFlags(picker)
                picker.search.setText("Japanese");picker.chooseFirst()
                check(chosen=="Japanese" && prefs.setupLanguage=="Italian")
                val header=picker.getChildAt(0) as android.widget.LinearLayout
                check(header.getChildAt(2).performClick() && chosen==null)
                check(row.getChildAt(2).performClick() && !source)
                val target=TranslationLanguages(sandbox,prefs,italian,false,{}) { chosen=it }
                checkFlags(target)
                target.search.setText("Spanish");target.chooseFirst()
                check(chosen=="Spanish")
                var same:Translation.Result?=null
                engine.request("Ciao","Italian") { same=it }
                check(same?.error!=null && same.text.isEmpty())
            }
            check(!Models.ready(sandbox,Models.selectedText(sandbox,prefs)))
            missing()
            for(model in Models.text) {
                java.io.RandomAccessFile(Models.file(sandbox,model),"rw").use { it.setLength(model.bytes) }
                prefs.model=model.id
                check(Models.ready(sandbox,model) && Models.selectedText(sandbox,prefs)==model)
                missing()
            }
            val packs=listOfNotNull(TinyTranslate.files(context,italian),TinyTranslate.files(context,english))
            val staged=packs.size==2
            if(staged) {
                val dir=TinyTranslate.directory(sandbox).apply { mkdirs() }
                val files=packs.flatten().distinct()
                for(file in files.drop(1)) Os.symlink(file.path,File(dir,file.name).path)
                missing()
                Os.symlink(files.first().path,File(dir,files.first().name).path)
                translate("Ti va un caffè?","English","Would you like a coffee")
                translate("Ti va un caffè?","English","coffee",cached=true)
                for(model in Models.text) Models.file(sandbox,model).delete()
                translate(technical,"English","GitHub.*tiny-asr")
                translate("Can you send me the address?","Italian","indirizzo")
                translate("Ti va un caffè?","English","coffee")
                val three=listOf("Italian","English","French")
                for(pack in TinyTranslate.required(sandbox,three)) {
                    if(!pack.installed(sandbox)) java.io.RandomAccessFile(pack.file(sandbox),"rw").use { it.setLength(pack.installedBytes) }
                }
                val partial=File(dir,"it_out.ttpack.part").apply { writeText("partial") }
                prefs.setupLanguage="Italian";prefs.translationTarget="English"
                val one=CountDownLatch(1)
                test.runOnMainSync { TinyTranslate.delete(sandbox,setOf("Italian")) { if(it) one.countDown() } }
                check(one.await(10,TimeUnit.SECONDS) && !partial.exists())
                check(TinyTranslate.removable(sandbox)==setOf("French","English") && TinyTranslate.local(sandbox)==setOf("French","English"))
                check(Translation.initial(sandbox,prefs)==Translation.Direction("French","English",false))
                check(TinyTranslate.files(sandbox,english)==null && Native.residentModels() and 4==0)
                missing()
                val removed=CountDownLatch(1)
                test.runOnMainSync { TinyTranslate.delete(sandbox) { if(it) removed.countDown() } }
                check(removed.await(10,TimeUnit.SECONDS))
                check(Native.residentModels() and 4==0 && TinyTranslate.files(sandbox,english)==null)
                missing()
            }
            return JSONObject().put("selected_source",true).put("tiny_directions",staged).put("language_removal",staged)
                .put("flagged_languages_per_picker",75).put("swap_control",true)
                .put("no_text_fallback",true).put("cache_requires_packs",staged).put("cases",rows)
        } finally {
            test.runOnMainSync { engine.close() }
            context.deleteSharedPreferences("translation-model-check.lokey")
            context.deleteSharedPreferences("translation-model-check.downloads")
            directory.deleteRecursively()
        }
    }
}
