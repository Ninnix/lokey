package org.lokey.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import org.json.JSONObject

internal object TinyTranslate {
    const val key="model:tinytranslate"
    private const val folder="tinytranslate"
    @Volatile private var catalog:Map<String,ModelPack>?=null

    private fun catalog(context:Context):Map<String,ModelPack> = catalog ?: synchronized(this) {
        catalog ?: run {
            val revision=context.assets.open("runtimes.json").bufferedReader().use {
                JSONObject(it.readText()).getJSONObject("tinytranslate").getString("revision")
            }
            val base="https://raw.githubusercontent.com/dkaraush/tinytranslate/$revision/models"
            context.assets.open("tinytranslate.txt").bufferedReader().useLines { rows ->
                rows.associate { line ->
                    val (name,bytes,size,hash)=line.split(' ')
                    name to ModelPack("$folder/$name.ttpack",bytes.toLong(),size.toLong(),hash,"$base/$name.ttpack.gz")
                }
            }.also { catalog=it }
        }
    }

    private fun code(name:String)=LanguageLayouts.all.getValue(name).code.let { if(it=="fil") "tl" else it }

    fun required(context:Context,pair:Translation.Direction):List<ModelPack> {
        val a=code(pair.from);val b=code(pair.target)
        require(a!=b)
        val packs=catalog(context)
        return listOf("core",a,a+"_in",b,b+"_out").map(packs::getValue)
    }

    // The model picker installs both directions. The keyboard can still add just one.
    fun required(context:Context,languages:List<String>):List<ModelPack> {
        val packs=catalog(context)
        return buildList {
            add(packs.getValue("core"))
            for(name in languages.distinct()) {
                val code=code(name)
                add(packs.getValue(code))
                add(packs.getValue(code+"_in"))
                add(packs.getValue(code+"_out"))
            }
        }
    }

    fun missing(context:Context,pair:Translation.Direction)=required(context,pair).filterNot { it.installed(context) }

    fun files(context:Context,pair:Translation.Direction):List<File>? {
        if(Downloads.deleting(key)) return null
        val packs=required(context,pair)
        return if(packs.all { it.installed(context) }) packs.map { it.file(context) } else null
    }

    fun size(context:Context,pair:Translation.Direction)=size(context,missing(context,pair).sumOf { it.bytes })

    fun size(context:Context,languages:List<String>)=size(context,required(context,languages).sumOf { if(it.installed(context)) 0L else it.bytes })

    private fun size(context:Context,bytes:Long):String {
        return if(bytes==0L) "" else context.tr("~%1\$d MB",(bytes+999999)/1000000)
    }

    // Persist catalog names only. Older queued jobs contain one directional pair.
    private fun store(context:Context)=context.getSharedPreferences("downloads",Context.MODE_PRIVATE)
    fun selection(context:Context)=store(context).getString("$key.languages",null)?.split('|')
    fun choices(context:Context,pair:Translation.Direction)=
        selection(context)?.takeIf { pair.from in it && pair.target in it } ?: listOf(pair.from,pair.target)
    fun request(context:Context):Translation.Direction {
        val (from,to)=store(context).getString(key,null)!!.split('|')
        return Translation.Direction(from,to)
    }

    fun download(context:Context,languages:List<String>) {
        val names=languages.distinct()
        if(names.size<2 || Downloads.deleting(key) || Downloads.state(context,key)?.active==true) return
        store(context).edit().remove(key).putString("$key.languages",names.joinToString("|")).apply()
        if(required(context,names).all { it.installed(context) }) completeSelection(context)
        else Downloads.start(context,key)
    }

    fun completeSelection(context:Context) {
        val names=selection(context) ?: return
        val prefs=Prefs(context)
        val primary=ModelLanguages.selected(context,prefs).name
        val from=if(primary in names) primary else names.first()
        prefs.translationSource=from.takeUnless { it==primary }
        if(prefs.translationTarget !in names || prefs.translationTarget==from)
            prefs.translationTarget=names.first { it!=from }
    }

    fun download(context:Context,pair:Translation.Direction,complete:(String?)->Unit={}) {
        if(Downloads.deleting(key) || Downloads.state(context,key)?.active==true) return
        if(missing(context,pair).isEmpty()) { complete(null);return }
        store(context).edit().remove("$key.languages").putString(key,pair.from+"|"+pair.target).apply()
        Downloads.start(context,key,complete)
    }

    fun directory(context:Context)=File(Models.directory(context),folder)
    fun delete(context:Context,complete:(Boolean)->Unit) {
        val keys=listOf(key)
        if(!Downloads.beginDelete(context,keys)) { complete(false);return }
        Models.io.execute {
            val dir=directory(context)
            val success=runCatching {
                try { dir.deleteRecursively() }
                finally { Native.unloadModel(File(dir,"core.ttpack").path,false) }
            }.getOrDefault(false)
            Handler(Looper.getMainLooper()).post {
                Downloads.finishDelete(keys)
                if(success) {
                    store(context).edit().remove(key).remove("$key.languages").apply()
                    Prefs(context).translationSource=null
                }
                complete(success)
            }
        }
    }
}
