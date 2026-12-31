package org.lokey.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicInteger

class Translation(private val context:Context) {
    fun interface Sink { fun text(value:String) }
    data class Result(val source:String,val target:String,val text:String="",val busy:Boolean=false,val error:String?=null,val engine:String="")
    data class Direction(val from:String,val target:String,val automatic:Boolean=true) {
        fun swapped()=Direction(target,from,false)
        fun choose(source:Boolean,language:String?,primary:String):Direction {
            val name=language ?: primary
            if(source) return Direction(name,if(name==target) from else target,language==null)
            return if(name==from) swapped() else copy(target=name)
        }
    }
    private val main=Handler(Looper.getMainLooper())
    private val worker=ModelMemory.Worker("lokey-translation",ModelMemory.TRANSLATION)
    private val version=AtomicInteger()
    private var pending:Runnable?=null
    private var loaded=""
    private var loadedGeneration=-1L
    private var active=false
    private var lastSource=""
    private var lastFrom=""
    private var lastTarget=""
    private var lastText=""
    private var lastModel=""
    fun request(source:String,target:String,from:String=ModelLanguages.selected(context,Prefs(context)).name,callback:(Result)->Unit) {
        val ticket=version.incrementAndGet()
        pending?.let { main.removeCallbacks(it) }
        if(active) Native.cancelTranslation()
        active=false
        if(source.isBlank()) { callback(Result(source,target));return }
        if(from==target) { callback(Result(source,target,error=context.tr("Choose translation language")));return }
        if(source.length>2000) { callback(Result(source,target,error=context.tr("Choose up to 2,000 characters.")));return }
        val packs=TinyTranslate.files(context,Direction(from,target))
        val model=if(packs!=null) null else Models.selectedText(context,Prefs(context)).takeIf { Models.ready(context,it) }
        val file=model?.let { Models.file(context,it) }
        if(packs==null && file==null) { callback(Result(source,target));return }
        val engine=model?.title ?: "TinyTranslate"
        val identity=when {
            packs!=null -> packs.joinToString { "${it.name}:${it.length()}:${it.lastModified()}" }
            model!=null && file!=null -> "${model.id}:${file.length()}:${file.lastModified()}"
            else -> ""
        }
        if(source==lastSource && from==lastFrom && target==lastTarget && identity==lastModel && lastText.isNotEmpty()) { callback(Result(source,target,lastText,engine=engine));return }
        active=true
        val epoch=Native.cancelTranslation()
        callback(Result(source,target,busy=true,engine=engine))
        fun deliver(value:Result) { main.post { if(ticket==version.get()) { if(!value.busy) active=false;callback(value) } } }
        val task=Runnable {
            worker.execute {
                if(ticket!=version.get()) return@execute
                try {
                    if(loaded!=identity || loadedGeneration!=Native.modelGeneration(ModelMemory.TRANSLATION)) {
                        loaded=""
                        val ready=if(packs!=null) Native.loadTinyTranslator(packs.map { it.path }.toTypedArray(),4,4) else Native.loadTranslator(file!!.path)
                        check(ready) { context.tr("Could not load %1\$s for translation.",engine) }
                        loaded=identity
                        loadedGeneration=Native.modelGeneration(ModelMemory.TRANSLATION)
                    }
                    if(ticket!=version.get()) return@execute
                    val request=if(packs!=null) source else prompt(source,target,from)
                    val text=Native.translate(request,epoch,Sink { partial -> deliver(Result(source,target,partial,busy=true,engine=engine)) }).trim()
                    if(ticket!=version.get()) return@execute
                    check(text.isNotEmpty()) { context.tr("Could not translate this passage. Try again.") }
                    main.post {
                        if(ticket==version.get()) {
                            lastSource=source;lastFrom=from;lastTarget=target;lastText=text;lastModel=identity;active=false
                            callback(Result(source,target,text,engine=engine))
                        }
                    }
                } catch(error:Exception) { deliver(Result(source,target,error=error.message ?: context.tr("Translation failed. Try again."))) }
            }
        }
        pending=task;main.postDelayed(task,600)
    }
    fun cancel() { version.incrementAndGet();pending?.let { main.removeCallbacks(it) };if(active) Native.cancelTranslation();active=false }
    fun close() { cancel();worker.execute { if(loaded.isNotEmpty()) Native.closeTranslator() };worker.shutdown() }
    companion object {
        internal fun prompt(source:String,target:String,from:String)="Translate from $from into $target:\n$source"

        fun initial(context:Context,prefs:Prefs):Direction {
            val from=ModelLanguages.selected(context,prefs).name
            val target=prefs.translationTarget.takeUnless { it==from } ?: if(from=="English") "Italian" else "English"
            return Direction(from,target)
        }

        fun languages(context:Context)=context.assets.open("translation-languages.txt").bufferedReader().useLines { rows -> rows.filter { it.isNotBlank() && !it.startsWith('#') }.toList() }
    }
}
