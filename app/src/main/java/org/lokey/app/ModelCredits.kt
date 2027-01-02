package org.lokey.app

import android.content.Context
import android.widget.ImageView

object ModelCredits {
    data class Credit(val id:String,val provider:String,val license:String,val file:String,val source:String,val conversion:String,val format:String)
    val all=listOf(
        Credit("gemma","Google","Gemma Terms of Use","gemma-model.txt","https://huggingface.co/google/gemma-3-270m","Ninnix96","Q8_0"),
        Credit("qwen","Qwen Team · Alibaba Cloud","Apache 2.0","qwen-model.txt","https://huggingface.co/Qwen/Qwen3.5-0.8B-Base","Ninnix96","GSQ-RCO Q4_K_M"),
        Credit("parakeet","NVIDIA","CC BY 4.0","parakeet-model.txt","https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3","cstr","Q4_K"),
        Credit("qwen_asr","Qwen Team · Alibaba Cloud","Apache 2.0","qwen3-asr.txt","https://huggingface.co/Qwen/Qwen3-ASR-0.6B","cstr · repacked for llama.cpp by Lokey","Q4_K model and Q8_0 audio encoder"),
        Credit("cohere","Cohere Labs","Apache 2.0","cohere-model.txt","https://huggingface.co/CohereLabs/cohere-transcribe-2.0-nano","handy-computer","Q4_K_M")
    )+if(BuildConfig.TINY_ASR) listOf(Credit("tinyasr","Telegram","Apache 2.0 · Silero VAD MIT","tinyasr.txt",TinyAsr.source,"Telegram","INT4 · TinyLID · Silero VAD")) else emptyList()
    fun gemmaTerms(context:Context,prefs:Prefs,color:Int)=android.widget.TextView(context).apply {
        text="Gemma Terms of Use · § 3.2"
        textSize=12f;setTextColor(color);isFocusable=true
        minHeight=(40*resources.displayMetrics.density).toInt()
        gravity=android.view.Gravity.CENTER_VERTICAL
        setOnClickListener {
            val sheet=EditorSheet(context,prefs,text.toString())
            val terms=context.assets.open("licenses/gemma-model.txt").bufferedReader().use { it.readText() }
            sheet.body.addView(sheet.text(terms,13f).apply { setTextIsSelectable(true) })
            sheet.action(context.tr("Close")) { sheet.dismiss() };sheet.show()
        }
    }
    fun logo(context:Context,id:String)=ImageView(context).apply {
        val icon=when(id) {
            "tinyasr","tinytranslate" -> R.drawable.model_telegram
            "gemma" -> R.drawable.model_gemma
            "parakeet" -> R.drawable.model_nvidia
            "cohere" -> R.drawable.model_cohere
            else -> R.drawable.model_qwen
        }
        setImageResource(icon)
        scaleType=ImageView.ScaleType.FIT_CENTER
        contentDescription=if(icon==R.drawable.model_telegram) "Telegram logo" else all.first { it.id==id }.provider+" logo"
    }
}
