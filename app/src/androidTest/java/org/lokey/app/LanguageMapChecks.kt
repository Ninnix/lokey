package org.lokey.app

import android.content.Context
import org.json.JSONObject

object LanguageMapChecks {
    fun run(context:Context):JSONObject {
        check(Models.text.map { it.id }==listOf("gemma","qwen"))
        val retired=object:android.content.ContextWrapper(context) {
            override fun getSharedPreferences(name:String,mode:Int)=super.getSharedPreferences("retired-model-test",mode)
        }
        try {
            retired.getSharedPreferences("lokey",Context.MODE_PRIVATE).edit().putString("model","onejev").commit()
            check(Prefs(retired).model=="auto")
            Prefs(retired).modelPair("lfm","qwen_asr")
            check(Prefs(retired).model=="gemma" && Prefs(retired).speechModel=="qwen_asr")
            Prefs(retired).model="qwen"
            check(Prefs(retired).model=="qwen")
            val prefs=Prefs(retired)
            prefs.layout="auto"
            prefs.setupLanguage=""
            check(prefs.currentLayout==KeyboardLayouts.forLocale(KeyboardLayouts.deviceLocale()))
            prefs.setupLanguage="English"
            check(prefs.layout=="intl" && prefs.currentLayout.composer=="dead")
            prefs.setupLanguage="Italian"
            check(prefs.automaticLayout && prefs.layout=="qwerty" && prefs.currentLayout.composer.isEmpty())
            check(prefs.layoutChoices().getValue("auto")==prefs.currentLayout)
            check(context.layoutName(prefs.currentLayout)=="Intl Accent" && context.layoutVariant(prefs.currentLayout)=="Intl Accent")
            check(context.languageLabel(ModelLanguages.selected(context,prefs)).startsWith("🇮🇹"))
            prefs.layout="intl"
            prefs.setupLanguage="French"
            check(prefs.layout=="intl" && prefs.suggestedLayout.family in listOf("azerty","qwerty","qwertz"))
            prefs.setupLanguage="Italian"
            check(prefs.layout=="intl" && prefs.suggestedLayout.id=="qwerty")
            check(KeyboardLayouts.automatic("French",java.util.Locale.CANADA_FRENCH).id=="qwerty")
            check(KeyboardLayouts.automatic("Italian",java.util.Locale.US).id=="qwerty")
            val malayalam=KeyboardLayouts.find("malayalam")
            check(malayalam.label("ം",true)=="␣" && malayalam.output("ം",true)=="\u200b")
        } finally { context.deleteSharedPreferences("retired-model-test") }
        val languages=ModelLanguages.all(context)
        check(languages.size==75 && LanguageLayouts.all.size==75)
        check(languages.map { it.code }.toSet()==ModelLanguages.parakeetCodes+ModelLanguages.qwenVoiceCodes+TinyAsr.files.filter { it.name.endsWith(".tzf") }.flatMap { it.languages })
        for(language in languages) {
            val mapping=checkNotNull(language.mapping)
            check(mapping.code.isNotBlank() && mapping.script.isNotBlank() && mapping.target.isNotBlank())
            check(mapping.layout==null || KeyboardLayouts.all.any { it.id==mapping.layout })
            check(mapping.layout!=null || mapping.status=="missing")
            check(mapping.status=="available" || mapping.note.isNotEmpty())
        }
        val tiny=ModelLanguages.forModel(context,"tinyasr")
        check(tiny.size==73 && tiny.count { it.cohere }==14)
        check(tiny.count { !it.qwenVoice && !it.parakeet }==36)
        for(language in languages) {
            val locale=java.util.Locale.forLanguageTag(language.code)
            check(ModelLanguages.forLocale(context,locale)==language) { language.name }
            check(KeyboardLayouts.forLocale(locale).id==language.layout) { language.name }
        }
        fun mapping(name:String)=LanguageLayouts.all.getValue(name)
        check(KeyboardLayouts.variants("qwerty").take(2).map { it.id }==listOf("intl","qwerty"))
        check(KeyboardLayouts.find("unknown").id=="qwerty")
        check(mapping("English").layout=="intl" && mapping("Italian").layout=="qwerty")
        check(mapping("French").layout=="azerty" && mapping("German").layout=="qwertz")
        check(mapping("Cantonese").layout=="jyutping")
        check(languages.all { it.mapping!!.status=="available" })
        check(KeyboardLayouts.variants("hindi").map { it.id }==listOf("hindi","hindi_phonetic","bolnagri"))
        check(KeyboardLayouts.variants("pinyin").map { it.id }==listOf("pinyin","wubi86","wubi98","jyutping","cangjie","sucheng"))
        check("simplified" in mapping("Chinese").note)
        for(name in listOf("Welsh","Akan","Yoruba")) check(name !in LanguageLayouts.all)
        check(LatinAccents.common.values.flatten().none { it in listOf("ō","ŷ","ŵ","ẁ","ẃ","ẅ","ĝ","ĥ","ĵ") })
        check(LatinAccents.common.values.sumOf { it.size }==77)
        check(LatinAccents.options('u',"de").first()=="ü")
        check(LatinAccents.options('i',"ro").first()=="î")
        check(LatinAccents.options('r',"cs").first()=="ř")
        check(LatinAccents.options('j',"nl").contains("j́"))
        check(LatinAccents.options('e',"it").take(2)==listOf("è","é"))
        check("ɛ" !in LatinAccents.options('e',"it"))
        val azerty=KeyboardLayouts.find("azerty")
        val qwerty=KeyboardLayouts.find("qwerty")
        for(layout in listOf(azerty,qwerty)) {
            for(language in listOf("French","fr","fr-CA"))
                check(layout.variants("e",language).take(2)==listOf("é","è"))
            check(layout.variants("e","it").take(2)==listOf("è","é"))
        }
        check(azerty.variants("e","nl-BE").take(2)==listOf("é","ë"))
        check(KeyboardLayouts.find("qwertz").variants("e","fr").first()=="è")
        check(azerty.variants("'").joinToString("")=="‘’“”«»")
        check(azerty.rows.first().joinToString("") { azerty.variants(it,"fr").last() }=="1234567890")
        val statuses=JSONObject()
        languages.groupingBy { it.mapping!!.status }.eachCount().forEach { (key,count) -> statuses.put(key,count) }
        return JSONObject().put("mapped_languages",75).put("voice_models_define_scope",true).put("qwerty_intl_first",true).put("common_accents",77).put("language_specific_order",true).put("combining_accents",true).put("all_input_methods_available",true).put("statuses",statuses)
    }
}
