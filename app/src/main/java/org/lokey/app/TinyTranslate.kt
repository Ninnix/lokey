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

    private fun languagePacks(context:Context,name:String):List<ModelPack> {
        val packs=catalog(context)
        val code=code(name)
        return listOf(packs.getValue(code),packs.getValue(code+"_in"),packs.getValue(code+"_out"))
    }

    // Both language pickers install encoders and decoders so swapping works offline.
    fun required(context:Context,languages:List<String>):List<ModelPack> {
        return buildList {
            add(catalog(context).getValue("core"))
            for(name in languages.distinct()) addAll(languagePacks(context,name))
        }
    }

    fun missing(context:Context,pair:Translation.Direction)=required(context,pair).filterNot { it.installed(context) }

    fun files(context:Context,pair:Translation.Direction):List<File>? {
        if(Downloads.deleting(key)) return null
        val packs=required(context,pair)
        return if(packs.all { it.installed(context) }) packs.map { it.file(context) } else null
    }

    fun size(context:Context,pair:Translation.Direction)=size(context,listOf(pair.from,pair.target))

    fun size(context:Context,languages:List<String>)=size(context,required(context,languages).sumOf { if(it.installed(context)) 0L else it.bytes })

    private fun size(context:Context,bytes:Long):String {
        return if(bytes==0L) "" else context.tr("~%1\$d MB",(bytes+999999)/1000000)
    }

    // The grid sets defaults on success. A choice in the editor is for that draft.
    private fun store(context:Context)=context.getSharedPreferences("downloads",Context.MODE_PRIVATE)
    fun selection(context:Context)=store(context).getString("$key.languages",null)?.split('|')
    fun tools(context:Context)=store(context).getString("$key.tools",null)?.split('|').orEmpty()
    fun queued(context:Context):List<ModelPack> {
        val names=selection(context).orEmpty()+tools(context)
        // A job queued by an older build can have just a directional pair.
        val legacy=store(context).getString(key,null)?.split('|')
        val packs=if(legacy==null) emptyList() else required(context,Translation.Direction(legacy[0],legacy[1]))
        return (packs+required(context,names)).distinct().filterNot { it.installed(context) }
    }

    fun download(context:Context,languages:List<String>) {
        val names=languages.distinct()
        if(names.size<2 || Downloads.deleting(key) || Downloads.state(context,key)?.active==true) return
        store(context).edit().remove(key).remove("$key.tools").putString("$key.languages",names.joinToString("|")).apply()
        if(required(context,names).all { it.installed(context) }) completeSelection(context)
        else Downloads.start(context,key)
    }

    fun completeSelection(context:Context) {
        val names=selection(context) ?: return
        defaults(context,names)
    }

    private fun defaults(context:Context,names:List<String>,previous:Translation.Direction?=null) {
        val prefs=Prefs(context)
        val primary=ModelLanguages.selected(context,prefs).name
        val from=when {
            previous!=null -> previous.from.takeIf { it in names } ?: names.first { it!=previous.target }
            primary in names -> primary
            else -> names.first()
        }
        prefs.translationSource=from.takeUnless { it==primary }
        val target=previous?.target ?: prefs.translationTarget
        prefs.translationTarget=target.takeIf { it in names && it!=from } ?: names.first { it!=from }
    }

    fun download(context:Context,pair:Translation.Direction) {
        val names=listOf(pair.from,pair.target)
        if(Downloads.deleting(key) || required(context,names).all { it.installed(context) }) return
        val pending=key in Downloads.pending(context)
        val edit=store(context).edit()
        val queued=if(pending) tools(context) else {
            edit.remove(key).remove("$key.languages")
            emptyList()
        }
        edit.putString("$key.tools",(queued+names).distinct().joinToString("|")).apply()
        if(!pending) Downloads.start(context,key)
    }

    fun directory(context:Context)=File(Models.directory(context),folder)
    fun local(context:Context):Set<String> {
        if(!catalog(context).getValue("core").installed(context)) return emptySet()
        return ModelLanguages.all(context).map { it.name }.filter { name ->
            languagePacks(context,name).all { it.installed(context) }
        }.toSet()
    }

    fun removable(context:Context):Set<String> {
        val files=directory(context).list()?.toSet() ?: return emptySet()
        return ModelLanguages.all(context).map { it.name }.filter { name ->
            languagePacks(context,name).any {
                val file=it.name.substringAfter('/')
                file in files || "$file.part" in files
            }
        }.toSet()
    }

    fun delete(context:Context,languages:Set<String>?=null,complete:(Boolean)->Unit) {
        if(languages!=null && languages.isEmpty()) { complete(false);return }
        val keys=listOf(key)
        if(!Downloads.beginDelete(context,keys)) { complete(false);return }
        Models.io.execute {
            val dir=directory(context)
            val success=runCatching {
                try {
                    if(languages==null || removable(context).all { it in languages }) dir.deleteRecursively()
                    else Models.deleteFiles(context,languages.flatMap { languagePacks(context,it) }.map { it.name })
                } finally { Native.unloadModel(File(dir,"core.ttpack").path,false) }
            }.getOrDefault(false)
            Handler(Looper.getMainLooper()).post {
                Downloads.finishDelete(keys)
                if(success) {
                    store(context).edit().remove(key).remove("$key.languages").remove("$key.tools").apply()
                    val prefs=Prefs(context)
                    val pair=Translation.initial(context,prefs)
                    if(languages==null) prefs.translationSource=null
                    else if(pair.from in languages || pair.target in languages) {
                        val remaining=local(context)
                        if(remaining.size>=2) defaults(context,remaining.toList(),pair)
                        else prefs.translationSource=remaining.firstOrNull()
                    }
                }
                complete(success)
            }
        }
    }
}
