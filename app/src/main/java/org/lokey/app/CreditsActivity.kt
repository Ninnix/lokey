package org.lokey.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import org.json.JSONObject

class CreditsActivity:AppScreen() {
    override fun onCreate(state:Bundle?) { super.onCreate(state);render() }
    private fun open(url:String) { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) }
    private fun license(title:String,path:String) {
        val sheet=EditorSheet(this,prefs,title)
        val value=assets.open(path).bufferedReader().use { it.readText() }
        sheet.body.addView(sheet.text(value,12f).apply { setTextIsSelectable(true);setLineSpacing(dp(3).toFloat(),1f) })
        sheet.action(tr("Close")) { sheet.dismiss() };sheet.show()
    }
    override fun render() {
        val input=intent.getStringExtra("section")=="input"
        val body=document(if(input) tr("Input credits") else tr("Credits"))
        fun heading(title:String) { body.addView(text(title,19f,bold=true).apply { setPadding(0,dp(18),0,dp(10)) }) }
        fun card()=vertical().apply {
            background=shape();setPadding(dp(16),dp(16),dp(16),dp(16));body.addView(this,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(12) })
        }
        fun LinearLayout.note(value:String) { addView(text(value,13f,muted).apply { setPadding(0,dp(6),0,dp(6));setLineSpacing(dp(2).toFloat(),1f) }) }
        fun LinearLayout.resource(label:String,icon:FeelIcon.Kind,action:()->Unit) {
            addView(button(label,action=action).apply {
                background=null;gravity=Gravity.START or Gravity.CENTER_VERTICAL;minHeight=dp(46)
                setPadding(0,dp(8),0,dp(8));setTextColor(linkColor);setFeelIcon(icon,linkColor)
            })
        }
        fun LinearLayout.link(label:String,url:String)=resource(label,FeelIcon.Kind.Shortcut) { open(url) }
        fun LinearLayout.notice(label:String,path:String)=resource(label,FeelIcon.Kind.Learn) { license(label,path) }
        if(input) {
            body.addView(text(tr("Input & design credits"),26f,bold=true))
            heading(tr("Recordings & artwork"))
            card().apply {
                notice(tr("Mechanical switch recordings"),"switches/CREDITS.txt")
                notice(tr("Mechvibes recording license"),"switches/MECHVIBES-LICENSE.txt")
                notice(tr("Keyboard simulator recording license"),"switches/KBSIM-LICENSE.txt")
                notice(tr("Light-switch recording"),"ui/CREDITS.txt")
                notice(tr("Great Wave artwork"),"themes/CREDITS.txt")
                notice(tr("Provider logo sources"),"model-brand-sources.json")
            }
            heading(tr("Keyboard & language data"))
            card().apply {
                note(tr("Keyboard icons, alphabets, dictionaries, and conversion data."))
                notice("Swipe dictionary · FrequencyWords","swipe-words/CREDITS.txt")
                notice("Offline word context · Universal Dependencies","context/CREDITS.txt")
                val covered=setOf("gemma-model.txt","qwen-model.txt","qwen3-asr.txt","parakeet-model.txt","cohere-model.txt","tinyasr.txt","tinytranslate.txt","loina-core.txt","llama.cpp.txt","whisper.cpp.txt","hexagon-toolchain.txt","android-ndk.txt","rotate-bits.txt","sha256.txt","xxhash.txt")
                for(file in assets.list("licenses").orEmpty().filter { it !in covered }.sorted()) notice(file.removeSuffix(".txt"),"licenses/$file")
                for(file in listOf("input-method-sources.json","pinyin-sources.json","wubi-sources.json","japanese-sources.json")) notice(file.removeSuffix(".json"),file)
            }
            return
        }
        body.addView(text(tr("The people behind Lokey."),19f,bold=true).apply { setPadding(0,0,0,dp(10)) })
        val people=body.group()
        fun person(role:String?,name:String,handle:String=name) {
            people.divide()
            people.addView(LinearLayout(this).apply {
                gravity=Gravity.CENTER_VERTICAL;isFocusable=true;setPadding(dp(14),dp(12),dp(14),dp(12))
                addView(vertical().apply {
                    if(role!=null) addView(text(tr(role),12f,muted))
                    addView(text(name,16f,bold=true).apply { setPadding(0,dp(3),0,0) })
                },LinearLayout.LayoutParams(0,-2,1f))
                addView(ImageView(this@CreditsActivity).apply { setImageDrawable(FeelIcon(FeelIcon.Kind.Shortcut,dp(19),linkColor)) },
                    LinearLayout.LayoutParams(dp(19),dp(19)).apply { marginStart=dp(8) })
                setOnClickListener { open("https://github.com/$handle") }
            })
        }
        person("Developer","Ninnix")
        person("Contributors","Federico (@federicoguastella0)","federicoguastella0")
        person(null,"MXC48")
        person(null,"Andrea Baccega (@vekexasia)","vekexasia")
        heading(tr("Models"))
        body.addView(text(tr("Model weights and inference code have separate licenses. Their notices are available here offline."),12f,muted).apply { setPadding(0,0,0,dp(10)) })
        val models=body.group()
        for(credit in ModelCredits.all) {
            val model=(Models.text+Models.voices).first { it.id==credit.id }
            models.disclosure(model.title,credit.provider+" · "+credit.license,ModelCredits.logo(this,credit.id)) {
                if(model==Models.tiny) note(credit.format)
                else {
                    val files=if(model.id=="qwen") "" else (listOf(model)+model.parts).joinToString("\n") { it.filename }
                    note(tr("%1\$s\nGGUF conversion: %2\$s\n%3\$s",credit.format,credit.conversion,files).trimEnd())
                }
                link(tr("Original model & provider"),credit.source)
                if(model!=Models.tiny) link(tr("GGUF source"),model.url.substringBefore("/resolve/"))
                notice(tr("Model license"),"licenses/${credit.file}")
            }
        }
        heading(tr("Inference"))
        val inference=body.group()
        val runtimes=JSONObject(assets.open("runtimes.json").bufferedReader().use { it.readText() })
        inference.disclosure("TinyTranslate","Apache 2.0") {
            val runtime=runtimes.getJSONObject("tinytranslate")
            link(tr("Source at this revision"),runtime.getString("url")+"/tree/"+runtime.getString("revision"))
            notice(tr("License & contributor notices"),"licenses/tinytranslate.txt")
        }
        inference.disclosure("TinyASR","Apache 2.0") {
            val runtime=runtimes.getJSONObject("tinyasr")
            link(tr("Source at this revision"),runtime.getString("url")+"/tree/"+runtime.getString("revision"))
            notice(tr("License & contributor notices"),"licenses/tinyasr.txt")
        }
        val roles=mapOf("loina-core" to tr("Loina AI · C inference API and speech adapters."),"llama.cpp" to tr("ggml authors and Loina AI contributors · text inference, Qwen ASR and acceleration."),"whisper.cpp" to tr("ggml authors and Loina AI contributors · Parakeet speech inference in the Loina fork.") + " · Cohere Transcribe 2 Nano")
        for(name in roles.keys) {
            val runtime=runtimes.getJSONObject(name);val revision=runtime.getString("revision");val url=runtime.getString("url")
            inference.disclosure(name,tr("\nMIT License").trim()) {
                note(roles.getValue(name))
                addView(text(tr("Revision %1\$s",revision),11f,muted).apply { setTextIsSelectable(true) })
                link(tr("Source at this revision"),"$url/tree/$revision")
                if(name=="llama.cpp" || name=="whisper.cpp") link(tr("Upstream project"),"https://github.com/ggml-org/$name")
                notice(tr("License & contributor notices"),"licenses/$name.txt")
            }
        }
        inference.disclosure(tr("ggml & Hexagon")) {
            note(tr("ggml provides tensor operations and CPU / DSP kernels. The optional Hexagon backend is built with Qualcomm’s SDK and uses the phone’s Qualcomm system libraries under separate vendor terms. CPU fallback remains available."))
            val llama=runtimes.getJSONObject("llama.cpp")
            link(tr("ggml source in this build"),llama.getString("url")+"/tree/"+llama.getString("revision")+"/ggml")
            notice(tr("Hexagon toolchain notices"),"licenses/hexagon-toolchain.txt")
            notice(tr("Android NDK distribution notices"),"licenses/android-ndk.txt")
        }
        inference.disclosure(tr("Supporting code")) {
            for(file in listOf("rotate-bits.txt","sha256.txt","xxhash.txt")) notice(file.removeSuffix(".txt"),"licenses/$file")
        }

    }
}
