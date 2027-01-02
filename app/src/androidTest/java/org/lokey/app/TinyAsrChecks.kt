package org.lokey.app

import android.app.Instrumentation
import android.content.Context
import android.content.ContextWrapper
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

internal object TinyAsrChecks {
    fun packs(context:Context):JSONObject {
        val root=File(context.filesDir,"tiny-fixtures")
        val dir=java.nio.file.Files.createTempDirectory(context.cacheDir.toPath(),"tiny-packs").toFile()
        val path=File(dir,Models.tiny.filename).path
        val packs=TinyAsr.files.filter { it.name.endsWith(".tzf") }
        val codes=packs.flatMap { it.languages }.distinct()
        try {
            for(pack in TinyAsr.files-packs.toSet())
                pack.install(File(root,pack.name+".gz").copyTo(File(dir,"shared.part")),File(dir,pack.name)) { false }
            for(pack in packs) {
                val name=pack.name.removeSuffix(".tzf")
                val target=File(dir,pack.name)
                pack.install(File(root,pack.name+".gz").copyTo(File(dir,"pack.part")),target) { false }
                check(Native.loadTiny(path,pack.languages.joinToString(",") { "$it=$name" })) { name }
                check(target.delete())
            }
            check(codes.size==73)
            return JSONObject().put("loaded",packs.size).put("languages",codes.size)
        } finally { Native.release();dir.deleteRecursively() }
    }

    private fun removal(test:Instrumentation,context:Context) {
        val dir=java.nio.file.Files.createTempDirectory(context.cacheDir.toPath(),"tiny-remove").toFile()
        val sandbox=object:ContextWrapper(context) {
            override fun getFilesDir()=dir
            override fun getSharedPreferences(name:String,mode:Int)=context.getSharedPreferences("tiny-remove.$name",mode)
        }
        val prefs=Prefs(sandbox)
        fun remove(vararg codes:String) {
            val done=CountDownLatch(1)
            test.runOnMainSync { TinyAsr.remove(sandbox,codes.toSet()) { if(it) done.countDown() } }
            check(done.await(10,TimeUnit.SECONDS))
        }
        try {
            prefs.tinyLanguages=listOf("en","it","de")
            for(pack in TinyAsr.required(sandbox))
                java.io.RandomAccessFile(pack.file(sandbox),"rw").use { it.setLength(pack.installedBytes) }
            remove("it")
            check(prefs.tinyLanguages==listOf("en","de") && TinyAsr.ready(sandbox))
            check("it" !in TinyAsr.removable(sandbox) && TinyAsr.missing(sandbox,listOf("it")).isEmpty())
            remove("en")
            check(TinyAsr.ready(sandbox) && TinyAsr.missing(sandbox,listOf("it")).single().name=="en-es-it-pt.tzf")
            remove("de")
            check(prefs.tinyLanguages.isEmpty() && Models.directory(sandbox).list()!!.isEmpty())
        } finally {
            dir.deleteRecursively()
            context.deleteSharedPreferences("tiny-remove.lokey")
        }
    }

    fun run(test:Instrumentation,context:Context):JSONObject {
        val prefs=Prefs(context)
        val store=context.getSharedPreferences("lokey",Context.MODE_PRIVATE)
        val original=listOf("tiny_languages","tiny_request","setup_language","layout","quick_layouts").associateWith { store.getString(it,null) }
        val model=Models.tiny
        val root=File(context.filesDir,"tiny-fixtures")
        val missing=ModelLanguages.all(context).filterNot { it.supportsVoice(model.id) }
        check(missing.map { it.base }.toSet()==setOf("fil","mt"))
        val codes=ModelLanguages.forModel(context,model.id).map { it.base }
        check(codes.size==73 && TinyAsr.mapping(context,codes).size==73)
        check(TinyAsr.required(context,listOf("bn","as","gu","pa","si","or")).size==3)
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
            prefs.tinyLanguages=emptyList()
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
            check(runCatching { packs.first().install(bad,File(root,"bad")) { false } }.isFailure)
            check(!bad.exists() && !File(root,"bad").exists())
            val transfer=File(root,packs.first().name+".gz").copyTo(bad,overwrite=true)
            val cancelled=runCatching { packs.first().install(transfer,File(root,"bad")) { true } }
            check(cancelled.exceptionOrNull()?.message=="Cancelled" && transfer.exists())
            transfer.delete()
            check(Models.ready(context,model))
            check(TinyAsr.missing(context,listOf("es","pt")).isEmpty())
            check(TinyAsr.required(context,listOf("en","it","de")).minus(packs.toSet()).single().name=="fr-de.tzf")
            val path=Models.file(context,model).path
            val all=TinyAsr.mapping(context,listOf("it")+codes).entries.joinToString(",") { "${it.key}=${it.value.name.removeSuffix(".tzf")}" }
            check(Native.loadTiny(path,all))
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
            removal(test,context)
            result.put("shared_pack_removal",true)
            result.put("switching",words).put("crossPack",german).put("cancellation",true).put("reuse",true).put("unload",true)
        } finally {
            Native.release()
            if(Models.downloading(context,model)) Downloads.cancel(context,"model:${model.id}")
            store.edit().apply { original.forEach { (key,value) -> putString(key,value) } }.apply()
        }
        return result
    }
}
