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

    fun required(context:Context,pair:Translation.Direction):List<ModelPack> {
        fun code(name:String)=LanguageLayouts.all.getValue(name).code.let { if(it=="fil") "tl" else it }
        val a=code(pair.from);val b=code(pair.target)
        require(a!=b)
        val packs=catalog(context)
        return listOf("core",a,a+"_in",b,b+"_out").map(packs::getValue)
    }

    fun missing(context:Context,pair:Translation.Direction)=required(context,pair).filterNot { it.installed(context) }

    fun files(context:Context,pair:Translation.Direction):List<File>? {
        if(Downloads.deleting(key)) return null
        val packs=required(context,pair)
        return if(packs.all { it.installed(context) }) packs.map { it.file(context) } else null
    }

    fun size(context:Context,pair:Translation.Direction):String {
        val bytes=missing(context,pair).sumOf { it.bytes }
        return if(bytes==0L) "" else context.tr("~%1\$d MB",(bytes+999999)/1000000)
    }

    // Only the two catalog names survive a job restart. Never store the editor text.
    private fun store(context:Context)=context.getSharedPreferences("downloads",Context.MODE_PRIVATE)
    fun request(context:Context):Translation.Direction {
        val (from,to)=store(context).getString(key,null)!!.split('|')
        return Translation.Direction(from,to)
    }

    fun download(context:Context,pair:Translation.Direction,complete:(String?)->Unit={}) {
        if(Downloads.deleting(key) || Downloads.state(context,key)?.active==true) return
        if(missing(context,pair).isEmpty()) { complete(null);return }
        store(context).edit().putString(key,pair.from+"|"+pair.target).apply()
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
                store(context).edit().remove(key).apply()
                complete(success)
            }
        }
    }
}
