package org.lokey.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.Executors

object Models {
    data class Model(val id:String,val title:String,val detail:String,val filename:String,val url:String,
        val parts:List<Model> = emptyList(),val bytes:Long=0,val sha256:String="")
    val text=listOf(
        Model("gemma","Gemma 3","Prediction · 270M · Base · Q8_0","gemma-3-270m-Q8_0.gguf",
            "https://huggingface.co/Ninnix96/Lokey-Gemma-3-270M-GGUF/resolve/be2462e73272e8454505e48acf4ac60af69fac21/gemma-3-270m-Q8_0.gguf",
            bytes=291548576,sha256="2141681f22a959040183796c534242c76b76f46c967493471549fbfa4eea863d"),
        Model("qwen","Qwen 3.5","Prediction · 0.8B · Base · Q4_K_M","Qwen3.5-0.8B-Base-GSQ-RCO-Q4_K_M.gguf",
            "https://huggingface.co/Ninnix96/Lokey-Qwen3.5-0.8B-Base-GGUF/resolve/95647b7592aaaed60486d0f8f48341fb86f34c6e/Qwen3.5-0.8B-Base-GSQ-RCO-Q4_K_M.gguf",
            bytes=534707488,sha256="61892558c3e28ba8e4abe85e36b0bb1caf194ec9d060009d0d7bb83eb0c694c4")
    )
    val speech = Model("parakeet", "Parakeet v3", "0.6B · on-device dictation", "parakeet-tdt-0.6b-v3-q4_k.gguf", "https://huggingface.co/cstr/parakeet-tdt-0.6b-v3-GGUF/resolve/dff69b0e675921ffd5a6133f5fbe2aac690d3ec3/parakeet-tdt-0.6b-v3-q4_k.gguf")
    val qwenEncoder=Model("qwen_asr_encoder","Qwen audio encoder","required for Qwen ASR","mmproj-Qwen3-ASR-0.6B-cstr-Q8_0.gguf","")
    val qwenAsr=Model("qwen_asr","Qwen3 ASR","0.6B · 30 languages, including Chinese and Arabic","Qwen3-ASR-0.6B-Q4_K.gguf","https://huggingface.co/cstr/qwen3-asr-0.6b-GGUF/resolve/58bd3202f835f46b24b17142cb503b0860c737a5/qwen3-asr-0.6b-q4_k.gguf",listOf(qwenEncoder))
    val cohere=Model("cohere","Cohere Transcribe 2 Nano","456M · on-device dictation in 14 languages","cohere-transcribe-2.0-nano-Q4_K_M.gguf","https://huggingface.co/handy-computer/cohere-transcribe-2.0-nano-gguf/resolve/e964315c3683c5c767418452ccce0819f455ac11/cohere-transcribe-2.0-nano-Q4_K_M.gguf")
    private val oldQwenFiles=listOf("Qwen3-ASR-0.6B-Q8_0.gguf","mmproj-Qwen3-ASR-0.6B-Q8_0.gguf")
    val tiny=Model("tinyasr","TinyASR","TinyLID chooses one enabled language per recording. Shared packs download once.","tinylid.bin",TinyAsr.source)
    val standardVoices=listOf(speech,qwenAsr,cohere)
    val voices=standardVoices+tiny
    fun downloadSize(context:Context,model:Model):String {
        if(model==tiny) return TinyAsr.downloadSize(context,TinyAsr.initial(context,Prefs(context)))
        val mb=if(model.bytes>0) (model.bytes+999999)/1000000 else when(model.id) { "parakeet" -> 418;"qwen_asr" -> 631;"cohere" -> 335;else -> return "" }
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
        recommendedText(npu) to voiceChoices(language,npu).firstOrNull()?.id
    fun recommendedText(npu:Boolean=Acceleration.npu)=if(npu) "qwen" else "gemma"
    fun selectedText(context:Context,prefs:Prefs):Model {
        val id=if(prefs.model=="auto") recommendedText() else prefs.model
        val preferred=text.firstOrNull { it.id==id } ?: text.first()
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
        TinyAsr.ready(context)
    else (listOf(model)+model.parts).all { installed(file(context,it),it.bytes) }
    fun installed(file:File,bytes:Long)=if(bytes>0) file.length()==bytes else file.length()>1024
    internal fun deleteFiles(context:Context,names:List<String>):Boolean {
        val dir=directory(context)
        var removed=true
        for(name in names) for(suffix in listOf("",".part",".part.validator",".repack",".unpack")) {
            val entry=File(dir,name+suffix)
            if(entry.exists() && !entry.delete() && entry.exists()) removed=false
        }
        return removed
    }
    fun delete(context:Context,model:Model,complete:(Boolean)->Unit) {
        val names=if(model==tiny) TinyAsr.files.map { it.name }
            else (listOf(model)+model.parts).map { it.filename } + if(model==qwenAsr) oldQwenFiles else emptyList()
        delete(context,model,names,emptyList(),complete)
    }
    internal fun delete(context:Context,model:Model,names:List<String>,remaining:List<String>,complete:(Boolean)->Unit) {
        val key="model:${model.id}"
        val keys=if(model==qwenAsr) listOf(key,"model:${qwenEncoder.id}") else listOf(key)
        if(!Downloads.beginDelete(context,keys)) { complete(false);return }
        io.execute {
            val success=runCatching {
                try {
                    deleteFiles(context,names)
                } finally {
                    // Unlink first so a queued load cannot reopen the model after it is released.
                    Native.unloadModel(file(context,model).path,model in voices)
                }
            }.getOrDefault(false)
            Handler(Looper.getMainLooper()).post {
                Downloads.finishDelete(keys)
                if(success && model==tiny) Prefs(context).tinyLanguages=remaining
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
    // Keep an old download until its replacement has passed verification and been installed.
    fun retirePrevious(context:Context,model:Model) {
        val name=when(model.id) {
            "gemma" -> "LFM2.5-350M-Q4_K_M.gguf"
            "qwen" -> "Qwen3.5-0.8B-Q4_K_M.gguf"
            else -> return
        }
        for(suffix in listOf("",".part",".part.validator")) File(directory(context),name+suffix).delete()
    }
    fun validate(file:File,model:Model,cancelled:()->Boolean={ false }) {
        val magic = ByteArray(4)
        file.inputStream().use { check(it.read(magic) == 4 && String(magic) == "GGUF") { "Choose a GGUF model file" } }
        if(model.sha256.isNotEmpty()) check(file.length()==model.bytes && sha256(file,cancelled)==model.sha256) {
            "Checksum mismatch: ${model.filename}"
        }
    }
    fun installQwen(context:Context,source:File) {
        if(sha256(source)!="f63771c02dfa486d9399d41ab6ab8cd2d8ca24e077cd32130ea1f67f4fd8dade") {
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
