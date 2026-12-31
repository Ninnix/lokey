package org.lokey.app

import android.app.Instrumentation
import android.content.Context
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

internal object TinyAsrChecks {
    fun run(test:Instrumentation,context:Context):JSONObject {
        check(BuildConfig.TINY_ASR)
        val prefs=Prefs(context)
        val store=context.getSharedPreferences("lokey",Context.MODE_PRIVATE)
        val original=listOf("tiny_languages","tiny_request","setup_language","layout","quick_layouts").associateWith { store.getString(it,null) }
        val model=Models.tiny
        val root=File(context.filesDir,"tiny-fixtures")
        val missing=ModelLanguages.all(context).filterNot { it.supportsVoice(model.id) }
        check(missing.map { it.base }.toSet()==setOf("fil","mt"))
        check(ModelLanguages.all(context).none { Models.recommended(it,true).second==model.id || Models.recommended(it,false).second==model.id })
        check(ModelLanguages.forModel(context,"qwen").all { lang -> Models.voices.any { lang.supportsVoice(it.id) } })
        check(!Models.downloading(context,model))
        val result=JSONObject()
        fun download(codes:List<String>,first:Boolean) {
            // Resume complete local fixtures through the real Android job without using mobile data.
            val pending=TinyAsr.missing(context,codes)
            for(pack in pending) {
                val source=File(root,pack.name+".gz")
                check(source.length()==pack.bytes)
                source.copyTo(File(pack.file(context).path+".part"))
            }
            val done=CountDownLatch(1)
            var status=""
            test.runOnMainSync {
                fun report(message:String) {
                    status=message
                    if(message!="Queued") done.countDown()
                }
                if(first) Models.download(context,model,::report)
                else {
                    if(pending.isNotEmpty()) {
                        TinyAsr.enable(context,codes)
                        check(prefs.tinyRequest==codes && prefs.tinyLanguages==listOf("it","en"))
                        Downloads.cancel(context,"model:${model.id}")
                        check(Models.ready(context,model) && prefs.tinyRequest.isEmpty() && prefs.tinyLanguages==listOf("it","en"))
                        result.put("cancelledAddition",true)
                    }
                    TinyAsr.enable(context,codes,::report)
                }
            }
            check(done.await(45,TimeUnit.SECONDS) && status=="Ready") { "TinyASR download: $status" }
            check(prefs.tinyLanguages==codes && prefs.tinyRequest.isEmpty() && Models.ready(context,model))
            result.put(if(first) "initialFiles" else "additionalFiles",pending.size)
        }
        try {
            prefs.setupLanguage="Maltese";prefs.layout="qwerty";prefs.quickLayouts=emptyList()
            check(TinyAsr.initial(context,prefs).isEmpty())
            prefs.setupLanguage="Italian"
            prefs.quickLayouts=listOf("intl","azerty","hindi_phonetic","bolnagri","unknown")
            val initial=TinyAsr.initial(context,prefs)
            check(initial==listOf("it","en","fr","hi") && TinyAsr.required(context,initial).size==5) { "$initial" }
            prefs.quickLayouts=listOf("intl")
            prefs.tinyLanguages=emptyList()
            download(listOf("it","en"),true)
            val packs=TinyAsr.required(context)
            check(packs.size==3 && packs.last().name=="en-es-it-pt.tzf")
            check(TinyAsr.config(context)=="it=en-es-it-pt,en=en-es-it-pt")
            check(TinyAsr.required(context,listOf("ru","en")).size==3)
            val bad=File(root,"bad.part").apply { writeText("broken") }
            check(runCatching { TinyAsr.install(packs.first(),bad,File(root,"bad")) { false } }.isFailure)
            check(!bad.exists() && !File(root,"bad").exists())
            val transfer=File(root,packs.first().name+".gz").copyTo(bad,overwrite=true)
            val cancelled=runCatching { TinyAsr.install(packs.first(),transfer,File(root,"bad")) { true } }
            check(cancelled.exceptionOrNull()?.message=="Cancelled" && transfer.exists())
            transfer.delete()
            check(Models.ready(context,model))
            check(TinyAsr.missing(context,listOf("es","pt")).isEmpty())
            check(TinyAsr.required(context,listOf("en","it","de")).minus(packs.toSet()).single().name=="fr-de.tzf")
            val path=Models.file(context,model).path
            check(!Native.loadTiny(path,""))
            check(!Native.loadTiny(path,"it=../it"))
            check(SpeechChecks.load(context,model))
            check(Native.speechBackend()=="CPU")
            val generation=Native.modelGeneration(ModelMemory.SPEECH)
            fun samples(name:String)=SpeechChecks.audio(File(root,"$name.wav"))
            val words=JSONArray()
            for((name,expected) in listOf("it-00" to "blog","en-00" to "communication","it-00" to "blog")) {
                val text=Voice.transcribe(samples(name))
                check(text.contains(expected,true)) { text }
                words.put(text)
            }
            check(Native.modelGeneration(ModelMemory.SPEECH)==generation)
            check(Native.transcribe(FloatArray(16000)).isEmpty())
            val long=samples("long-it")
            var error:Throwable?=null
            val task=thread { error=runCatching { Native.transcribe(long) }.exceptionOrNull() }
            while(task.isAlive) { task.join(10);if(task.isAlive) Native.cancelSpeech() }
            check(error?.message=="Transcription cancelled") { "Cancellation failed: $error" }
            check(Voice.transcribe(samples("it-00"))==words.getString(0))
            check(Native.trimModels(0) and 2==2)
            check(Native.modelGeneration(ModelMemory.SPEECH)!=generation)
            download(listOf("it","en","de"),false)
            check(Native.loadTiny(path,TinyAsr.config(context)))
            val reloaded=Native.modelGeneration(ModelMemory.SPEECH)
            val german=Voice.transcribe(samples("de-00"))
            check(german.contains("Insel",true)) { german }
            check(Voice.transcribe(samples("en-00"))==words.getString(1))
            check(Native.modelGeneration(ModelMemory.SPEECH)==reloaded)
            if(Models.ready(context,Models.speech)) {
                check(SpeechChecks.load(context,Models.speech,1))
                check(Voice.transcribe(samples("it-00")).contains("blog",true))
                check(SpeechChecks.load(context,model))
                check(Voice.transcribe(samples("en-00"))==words.getString(1))
                result.put("parakeetRoundTrip",true)
            }
            Native.unloadModel(path,true)
            check(Native.residentModels() and 2==0)
            result.put("switching",words).put("crossPack",german).put("cancellation",true).put("reuse",true).put("unload",true)
        } finally {
            Native.release()
            if(Models.downloading(context,model)) Downloads.cancel(context,"model:${model.id}")
            store.edit().apply { original.forEach { (key,value) -> putString(key,value) } }.apply()
        }
        return result
    }
}
