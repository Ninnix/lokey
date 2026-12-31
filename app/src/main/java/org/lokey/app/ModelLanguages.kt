package org.lokey.app

import android.content.Context
import java.util.Locale

object ModelLanguages {
    data class Language(val name:String,val code:String,val layout:String?) {
        val mapping get()=LanguageLayouts.all[name]
        val keyboardDescription get()=mapping?.let { "${it.target} · "+when(it.status) {
            "available" -> "Available"
            "partial" -> "Some characters missing"
            "review" -> "Character coverage needs review"
            "excluded" -> "Not included"
            else -> "Not available yet"
        } } ?: "No keyboard mapping"
        val searchText get()=name+" "+code+" "+Locale.forLanguageTag(code).let { it.getDisplayLanguage(it) }+if(name in listOf("Tagalog","Filipino")) " Filipino Tagalog" else ""
        val lfm get()=base in lfmCodes
        val parakeet get()=base in parakeetCodes
        val qwenVoice get()=base in qwenVoiceCodes
        val cohere get()=base in cohereCodes
        val base get()=code.substringBefore('-')
        fun supportsVoice(id:String)=when(id) {
            "parakeet" -> parakeet
            "qwen_asr" -> qwenVoice
            "cohere" -> cohere
            "tinyasr" -> BuildConfig.TINY_ASR && TinyAsr.supports(base)
            else -> false
        }
        val textModel get()=if(lfm && base!="zh") "lfm" else "qwen"
        val voiceModel get()=when { parakeet -> "parakeet";qwenVoice -> "qwen_asr";else -> null }
        val textDescription get()=if(lfm) "LFM 2.5 · Qwen 3.5" else "Qwen 3.5"
        val voiceDescription get()=Models.voices.filter { supportsVoice(it.id) }.joinToString(" · ") { it.title }.ifEmpty { "Not listed" }
    }
    val lfmCodes="en ar zh fr de ja ko pt es".split(' ').toSet()
    val parakeetCodes="bg hr cs da nl en et fi fr de el hu it lv lt mt pl pt ro sk sl es sv ru uk".split(' ').toSet()
    val qwenVoiceCodes="zh en yue ar de fr es pt id it ko ru th vi ja tr hi ms nl sv da fi pl cs fil fa el hu mk ro".split(' ').toSet()
    private val cohereCodes="en fr de it es pt el nl pl zh ja ko vi ar".split(' ').toSet()
    private val aliases=mapOf("Simplified Chinese" to "zh","Traditional Chinese" to "zh-Hant","Standard Arabic" to "ar","Cantonese" to "yue","Tagalog" to "fil","Norwegian Bokmål" to "nb","Norwegian Nynorsk" to "nn","Tosk Albanian" to "sq","Halh Mongolian" to "mn","Northern Uzbek" to "uz","North Azerbaijani" to "az")
    private val iso=Locale.getISOLanguages().associateBy { Locale.forLanguageTag(it).getDisplayLanguage(Locale.ENGLISH) }
    fun code(name:String)=LanguageLayouts.all[name]?.code ?: aliases[name] ?: iso[name] ?: ""
    fun latinLanguage(name:String)=LanguageLayouts.all[name]?.script=="Latn"
    fun layout(code:String)=LanguageLayouts.forCode(code)?.layout
    @Volatile private var catalog:List<Language>?=null
    fun all(context:Context):List<Language> = catalog ?: synchronized(this) {
        catalog ?: Translation.languages(context).map { name ->
            val mapping=checkNotNull(LanguageLayouts.all[name]) { "Missing keyboard mapping: $name" }
            Language(name,mapping.code,mapping.layout)
        }.also { catalog=it }
    }
    internal fun forModel(context:Context,id:String):List<Language> {
        val languages=all(context)
        return when(id) {
            "lfm" -> languages.filter { it.lfm }
            "qwen" -> languages
            else -> languages.filter { it.supportsVoice(id) }
        }
    }
    fun inputHint(context:Context,prefs:Prefs):String? {
        val layout=prefs.currentLayout;val primary=selected(context,prefs)
        if(layout.id in listOf("cangjie","sucheng") && primary.base in listOf("zh","yue")) return primary.name
        if(layout.id=="cyrillic" && primary.base in listOf("bg","mk")) return primary.name
        if(primary.base !in Languages.names && primary.layout!=null && KeyboardLayouts.find(primary.layout).latin && layout.latin && !layout.phonetic)
            return primary.name
        return layout.language
    }
    fun forLocale(context:Context,locale:Locale):Language {
        val code=if(locale.language=="tl") "fil" else locale.language
        val mapping=LanguageLayouts.forCode(locale.toLanguageTag())
        return all(context).firstOrNull { if(mapping!=null) it.mapping===mapping else it.base==code } ?: all(context).first { it.code=="en" }
    }
    fun selected(context:Context,prefs:Prefs):Language {
        val language=prefs.setupLanguage
        return all(context).firstOrNull { it.name==language } ?: forLocale(context,KeyboardLayouts.deviceLocale())
    }
    // Shared layouts belong to the selected language when it uses one.
    // A shortcut to a different layout adds only its primary language.
    internal fun layoutCode(layout:KeyboardLayouts.Layout,primary:Language):String {
        val id=layout.behaviorId
        if(id==primary.layout) return primary.base
        return when(id) {
            "intl","qwerty" -> "en"
            "azerty" -> "fr"
            "qwertz" -> "de"
            "spanish" -> "es"
            "portuguese" -> "pt"
            "turkish" -> "tr"
            "cangjie","sucheng" -> if(primary.base=="zh") "zh" else "yue"
            else -> layout.language?.let(::code).orEmpty().substringBefore('-')
        }
    }
    internal fun dictationLanguage(context:Context,prefs:Prefs):Language {
        if(prefs.automaticLayout) return selected(context,prefs)
        val name=inputHint(context,prefs)
        val languages=all(context)
        val layout=prefs.currentLayout.behaviorId
        return languages.firstOrNull { it.name==name } ?: languages.singleOrNull { it.layout==layout } ?: selected(context,prefs)
    }
    internal fun dictationHint(language:Language,accelerated:Boolean):String =
        when(language.base) { "hi","es" -> language.name;"ar","zh" -> if(accelerated) language.name else "";else -> "" }
    fun recommendedText(code:String)=if(code.substringBefore('-') in lfmCodes && code.substringBefore('-')!="zh") "lfm" else "qwen"
}
