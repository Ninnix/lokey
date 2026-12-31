package org.lokey.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.Executors

object Models {
    data class Model(val id: String, val title: String, val detail: String, val filename: String, val url: String,val parts:List<Model> = emptyList())
    val text = listOf(
        Model("lfm", "LFM 2.5", "350M · compact prediction and translation", "LFM2.5-350M-Q4_K_M.gguf", "https://huggingface.co/LiquidAI/LFM2.5-350M-GGUF/resolve/main/LFM2.5-350M-Q4_K_M.gguf"),
        Model("qwen", "Qwen 3.5", "0.8B · text prediction and translation", "Qwen3.5-0.8B-Q4_K_M.gguf", "https://huggingface.co/unsloth/Qwen3.5-0.8B-GGUF/resolve/main/Qwen3.5-0.8B-Q4_K_M.gguf")
    )
    val speech = Model("parakeet", "Parakeet v3", "0.6B · on-device dictation", "parakeet-tdt-0.6b-v3-q4_k.gguf", "https://huggingface.co/cstr/parakeet-tdt-0.6b-v3-GGUF/resolve/dff69b0e675921ffd5a6133f5fbe2aac690d3ec3/parakeet-tdt-0.6b-v3-q4_k.gguf")
    val qwenEncoder=Model("qwen_asr_encoder","Qwen audio encoder","required for Qwen ASR","mmproj-Qwen3-ASR-0.6B-cstr-Q8_0.gguf","")
    val qwenAsr=Model("qwen_asr","Qwen3 ASR","0.6B · 30 languages, including Chinese and Arabic","Qwen3-ASR-0.6B-Q4_K.gguf","https://huggingface.co/cstr/qwen3-asr-0.6b-GGUF/resolve/58bd3202f835f46b24b17142cb503b0860c737a5/qwen3-asr-0.6b-q4_k.gguf",listOf(qwenEncoder))
    val cohere=Model("cohere","Cohere Transcribe 2 Nano","456M · on-device dictation in 14 languages","cohere-transcribe-2.0-nano-Q4_K_M.gguf","https://huggingface.co/handy-computer/cohere-transcribe-2.0-nano-gguf/resolve/e964315c3683c5c767418452ccce0819f455ac11/cohere-transcribe-2.0-nano-Q4_K_M.gguf")
    private val oldQwenFiles=listOf("Qwen3-ASR-0.6B-Q8_0.gguf","mmproj-Qwen3-ASR-0.6B-Q8_0.gguf")
    val tiny=Model("tinyasr","TinyASR","TinyLID chooses one enabled language per recording. Shared packs download once.","tinylid.bin",TinyAsr.source)
    val standardVoices=listOf(speech,qwenAsr,cohere)
    val voices=if(BuildConfig.TINY_ASR) standardVoices+tiny else standardVoices
    fun downloadSize(context:Context,model:Model):String {
        if(model==tiny) return TinyAsr.downloadSize(context,TinyAsr.initial(context,Prefs(context)))
        val mb=when(model.id) { "lfm" -> 230;"qwen" -> 533;"parakeet" -> 418;"qwen_asr" -> 631;"cohere" -> 335;else -> return "" }
        return context.tr("~%1\$d MB",mb)
    }
    fun voice(id:String)=voices.firstOrNull { it.id==id } ?: speech
    val io = Executors.newSingleThreadExecutor { r -> Thread(r, "lokey-models") }
    // Lowest measured error rate first. CPU ties use download size, Hexagon ties use latency.
    private val cpuVoiceOrder=mapOf(
        "ar" to listOf(cohere,qwenAsr),
        "cs" to listOf(speech,qwenAsr),
        "da" to listOf(speech,qwenAsr),
        "de" to listOf(cohere,speech,qwenAsr),
        "el" to listOf(cohere,speech,qwenAsr),
        "en" to listOf(cohere,speech,qwenAsr),
        "es" to listOf(cohere,speech,qwenAsr),
        "fi" to listOf(speech,qwenAsr),
        "fr" to listOf(cohere,speech,qwenAsr),
        "hu" to listOf(speech,qwenAsr),
        "it" to listOf(speech,cohere,qwenAsr),
        "ja" to listOf(cohere,qwenAsr),
        "ko" to listOf(cohere,qwenAsr),
        "nl" to listOf(cohere,speech,qwenAsr),
        "pl" to listOf(cohere,speech,qwenAsr),
        "pt" to listOf(speech,cohere,qwenAsr),
        "ro" to listOf(speech,qwenAsr),
        "ru" to listOf(speech,qwenAsr),
        "sv" to listOf(speech,qwenAsr),
        "vi" to listOf(cohere,qwenAsr),
        "zh" to listOf(qwenAsr,cohere)
    )
    private val hexagonVoiceOrder=mapOf("fr" to listOf(speech,cohere,qwenAsr))
    fun downloadState(context:Context,model:Model)=Downloads.state(context,"model:${model.id}")
    fun downloadStatus(context:Context,model:Model)=downloadState(context,model)?.message.orEmpty()
    fun downloading(context:Context,model:Model)=downloadState(context,model)?.active==true
    private fun voiceChoices(language:ModelLanguages.Language,npu:Boolean):List<Model> =
        (if(npu) hexagonVoiceOrder[language.base] else null)
            ?: cpuVoiceOrder[language.base] ?: standardVoices.filter { language.supportsVoice(it.id) }
    fun recommended(language:ModelLanguages.Language,npu:Boolean=Acceleration.npu)=
        (if(npu) "qwen" else language.textModel) to voiceChoices(language,npu).firstOrNull()?.id
    fun predictor(context: Context, selected: String, language: String): Model {
        if (selected != "auto") return text.firstOrNull { it.id == selected } ?: text.first()
        val id=if(Acceleration.npu) "qwen" else ModelLanguages.recommendedText(language)
        val preferred=text.first { it.id==id }
        return if(ready(context,preferred)) preferred else text.firstOrNull {
            (it.id=="qwen" || language.substringBefore('-') in ModelLanguages.lfmCodes) && ready(context,it)
        } ?: preferred
    }
    fun selectedText(context:Context,prefs:Prefs):Model {
        val preferred=predictor(context,prefs.model,ModelLanguages.selected(context,prefs).code)
        return preferred.takeIf { ready(context,it) } ?: text.firstOrNull { ready(context,it) } ?: preferred
    }
    fun selectedVoice(context:Context,prefs:Prefs,language:ModelLanguages.Language=ModelLanguages.selected(context,prefs)):Model {
        val manual=if(prefs.model!="auto") voice(prefs.speechModel) else null
        if(manual!=null && ready(context,manual)) return manual
        val choices=voiceChoices(language,Acceleration.npu)
        return choices.firstOrNull { ready(context,it) } ?: manual ?: choices.firstOrNull() ?: speech
    }
    fun select(context:Context,prefs:Prefs,id:String,voice:Boolean) {
        val text=selectedText(context,prefs).id;val speech=selectedVoice(context,prefs).id
        prefs.modelPair(if(voice) text else id,if(voice) id else speech)
    }
    fun directory(context: Context) = File(context.filesDir, "models").apply { mkdirs() }
    fun file(context: Context, model: Model) = File(directory(context), model.filename)
    fun deleting(model:Model)=Downloads.deleting("model:${model.id}")
    fun ready(context:Context,model:Model)=!deleting(model) && if(model==tiny)
        BuildConfig.TINY_ASR && TinyAsr.ready(context)
    else (listOf(model)+model.parts).all { file(context,it).length()>1024 }
    private fun downloadFiles(context:Context,model:Model):List<File> {
        val names=if(model==tiny) TinyAsr.files.map { it.name }
            else (listOf(model)+model.parts).map { it.filename } + if(model==qwenAsr) oldQwenFiles else emptyList()
        val dir=directory(context)
        return names.flatMap { name -> listOf("",".part",".part.validator",".repack",".unpack").map { File(dir,name+it) } }
    }
    fun delete(context:Context,model:Model,complete:(Boolean)->Unit) {
        val key="model:${model.id}"
        val keys=if(model==qwenAsr) listOf(key,"model:${qwenEncoder.id}") else listOf(key)
        if(!Downloads.beginDelete(context,keys)) { complete(false);return }
        io.execute {
            val success=runCatching {
                var removed=true
                try {
                    for(entry in downloadFiles(context,model)) if(entry.exists() && !entry.delete() && entry.exists()) removed=false
                } finally {
                    // Unlink first so a queued load cannot reopen the model after it is released.
                    Native.unloadModel(file(context,model).path,model in voices)
                }
                removed
            }.getOrDefault(false)
            Handler(Looper.getMainLooper()).post {
                Downloads.finishDelete(keys)
                if(success && model==tiny) Prefs(context).tinyLanguages=emptyList()
                if(!ready(context,model)) {
                    val prefs=Prefs(context)
                    if(prefs.model==model.id) text.firstOrNull { ready(context,it) }?.let { prefs.model=it.id }
                    if(prefs.model!="auto" && prefs.speechModel==model.id) {
                        val language=ModelLanguages.selected(context,prefs)
                        voiceChoices(language,Acceleration.npu).firstOrNull { ready(context,it) }?.let { prefs.speechModel=it.id }
                    }
                }
                complete(success)
            }
        }
    }
    fun download(context: Context, model: Model, progress: (String) -> Unit) {
        if(ready(context,model)) { progress("Ready");return }
        if(model==tiny) return TinyAsr.enable(context,TinyAsr.initial(context,Prefs(context)),progress)
        progress("Queued")
        Downloads.start(context,"model:${model.id}") { error -> progress(error ?: "Ready") }
    }
    fun validate(file: File) {
        val magic = ByteArray(4)
        file.inputStream().use { check(it.read(magic) == 4 && String(magic) == "GGUF") { "Choose a GGUF model file" } }
    }
    fun installQwen(context:Context,source:File) {
        val digest=java.security.MessageDigest.getInstance("SHA-256")
        source.inputStream().use { input ->
            val buffer=ByteArray(262144)
            while(true) { val count=input.read(buffer);if(count<0) break;digest.update(buffer,0,count) }
        }
        if(digest.digest().joinToString("") { "%02x".format(it) }!="f63771c02dfa486d9399d41ab6ab8cd2d8ca24e077cd32130ea1f67f4fd8dade") {
            source.delete();error("Qwen model checksum mismatch")
        }
        val decoder=file(context,qwenAsr);val encoder=file(context,qwenEncoder)
        val dec=File(decoder.path+".repack");val enc=File(encoder.path+".repack")
        try {
            check(Native.repackQwen(source.path,dec.path,enc.path)) { "Could not prepare Qwen model" }
            check(enc.renameTo(encoder) && dec.renameTo(decoder)) { "Could not save Qwen model" }
        } finally { dec.delete();enc.delete() }
        source.delete()
        for(name in oldQwenFiles)
            for(suffix in listOf("",".part",".part.validator")) File(directory(context),name+suffix).delete()
    }
}
