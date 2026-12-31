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
        check(names.size==39 && catalog.size==118)
        check(catalog.any { it.name.endsWith("/tl_out.ttpack") })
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
                    check(TinyTranslate.request(context)==direction)
                    check(action.performClick() && Downloads.state(context,TinyTranslate.key)?.active==false)
                }
                TinyTranslate.download(context,direction) { error=it;done.countDown() }
            }
            check(done.await(60,TimeUnit.SECONDS) && error==null) { error ?: "Pack installation timed out" }
            check(TinyTranslate.files(context,direction)?.size==5)
            check(MainActivity.translationSetup(context,direction)==null)
            return missing.size
        }
        val first=install(pair)
        val before=TinyTranslate.files(context,pair)!!.associateWith { it.lastModified() }
        val second=install(reverse)
        check(second<=2 && install(pair)==0 && before.all { (file,stamp) -> file.lastModified()==stamp })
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
            .put("reverse",second).put("shared_files_unchanged",true)
    }

    fun run(test:Instrumentation,context:Context):JSONObject {
        val directory=File(context.cacheDir,"translation-model-check").apply { deleteRecursively();mkdirs() }
        val sandbox=object:ContextWrapper(context) {
            override fun getFilesDir()=directory
            override fun getSharedPreferences(name:String,mode:Int)=context.getSharedPreferences("translation-model-check.$name",mode)
        }
        val prefs=Prefs(sandbox);prefs.model="qwen"
        val lfm=Models.text.first { it.id=="lfm" };val qwen=Models.text.first { it.id=="qwen" }
        check(Models.ready(context,lfm) && Models.ready(context,qwen)) { "Install both curated text models for this check" }
        fun install(model:Models.Model) { Os.symlink(Models.file(context,model).path,Models.file(sandbox,model).path) }
        val rows=JSONArray();lateinit var engine:Translation
        test.runOnMainSync { engine=Translation(sandbox) }
        fun translate(source:String,target:String,model:String,expected:String,cached:Boolean=false) {
            prefs.setupLanguage=if(target=="English") "Italian" else "English"
            if(model!="tiny") check(Models.selectedText(sandbox,prefs).id==model)
            val done=CountDownLatch(1);var answer:Translation.Result?=null;var busy=0
            val start=SystemClock.elapsedRealtime()
            test.runOnMainSync { engine.request(source,target) {
                if(it.busy) busy++ else { answer=it;done.countDown() }
            } }
            check(done.await(60,TimeUnit.SECONDS)) { "$model translation timed out" }
            val result=checkNotNull(answer)
            check(result.engine==if(model=="tiny") "TinyTranslate" else Models.text.single { it.id==model }.title) { "$model: $result" }
            rows.put(JSONObject().put("model",model).put("source",source).put("from",prefs.setupLanguage).put("target",target).put("text",result.text)
                .put("error",result.error ?: JSONObject.NULL).put("busy_updates",busy).put("ms",SystemClock.elapsedRealtime()-start))
            File(context.filesDir,"translation-model-details.json").writeText(rows.toString(2))
            check(result.error==null && Regex(expected,RegexOption.IGNORE_CASE).containsMatchIn(result.text)) { "$model: $result" }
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
                    check(adapter.count==39)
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
            install(qwen);prefs.model="lfm"
            check(Models.selectedText(sandbox,prefs).id=="qwen")
            Models.file(sandbox,qwen).delete();install(lfm);prefs.model="qwen"
            check(Models.selectedText(sandbox,prefs).id=="lfm")
            translate("Good morning.","French","lfm","bonjour|bonne matinée")
            translate("Good morning.","French","lfm","bonjour|bonne matinée",cached=true)
            test.runOnMainSync {
                var busy=false
                engine.request("Good morning.","French","Italian") { busy=it.busy }
                check(busy) { "Source language change reused cached translation" }
                engine.cancel()
            }
            translate(technical,"English","lfm","GitHub.*tiny-asr")
            translate("Buonasera.","English","lfm","good evening")
            translate("Ciao, come stai?","English","lfm","how are you")
            translate("Ciao, come va?","English","lfm","how.*[?]")
            translate("Ciao!","English","lfm","hello|hi\\b")
            translate("Ci vediamo alle 8, Luca.","English","lfm","8.*Luca")
            install(qwen)
            translate(technical,"English","qwen","^Open .*GitHub.*tiny-asr")
            translate("Ciao, come stai?","English","qwen","how are you")
            translate("Buonasera.","English","qwen","good evening")
            translate("Ti va un caffè?","English","qwen","(want|need|like|fancy).*coffee.*[?]")
            translate("Good morning.","French","qwen","bonjour|bonne matinée")
            prefs.model="lfm"
            translate("Good morning.","French","lfm","bonjour|bonne matinée")
            translate("Good morning.","Spanish","lfm","buen(?:os)? d[ií]as?")
            translate("Thank you.","French","lfm","merci")
            val packs=listOfNotNull(TinyTranslate.files(context,italian),TinyTranslate.files(context,english))
            val staged=packs.size==2
            if(staged) {
                val dir=TinyTranslate.directory(sandbox).apply { mkdirs() }
                for(file in packs.flatten().distinct()) Os.symlink(file.path,File(dir,file.name).path)
                translate("Ti va un caffè?","English","tiny","Would you like a coffee")
                Models.file(sandbox,lfm).delete();Models.file(sandbox,qwen).delete()
                translate(technical,"English","tiny","GitHub.*tiny-asr")
                translate("Can you send me the address?","Italian","tiny","indirizzo")
                translate("Ti va un caffè?","English","tiny","coffee")
                val removed=CountDownLatch(1)
                test.runOnMainSync { TinyTranslate.delete(sandbox) { if(it) removed.countDown() } }
                check(removed.await(10,TimeUnit.SECONDS))
                check(Native.residentModels() and 4==0 && TinyTranslate.files(sandbox,english)==null)
                install(lfm)
                translate("Buonasera.","English","lfm","good evening")
            }
            return JSONObject().put("selected_source",true).put("cache_tracks_source",true).put("tiny_directions",staged).put("distinct_greetings",true)
                .put("flagged_languages_per_picker",39).put("swap_control",true)
                .put("lfm_only_uses_lfm",true).put("qwen_only_uses_qwen",true)
                .put("shared_text_selection",true).put("manual_model_respected",true).put("cache_tracks_model",true).put("cases",rows)
        } finally {
            test.runOnMainSync { engine.close() }
            context.deleteSharedPreferences("translation-model-check.lokey")
            directory.deleteRecursively()
        }
    }
}
