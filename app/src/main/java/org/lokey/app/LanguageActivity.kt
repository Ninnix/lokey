package org.lokey.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*

class LanguageActivity:AppScreen() {
    private var languages=emptyList<ModelLanguages.Language>()
    private var query=""
    override fun onCreate(state:Bundle?) {
        super.onCreate(state);languages=ModelLanguages.all(this)
        query=state?.getString("query").orEmpty();render()
    }
    private fun showCoverage() {
        val sheet=EditorSheet(this,prefs,tr("Language coverage"))
        val models=Models.text+Models.voices
        for(credit in ModelCredits.all) {
            val model=models.first { it.id==credit.id }
            sheet.body.addView(sheet.button(model.title) {
                sheet.dismiss();startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(credit.source)))
            },LinearLayout.LayoutParams(-1,-2).apply { if(sheet.body.childCount>0) topMargin=dp(6) })
        }
        sheet.show()
    }
    override fun render() {
        val root=frame(tr("Languages")) { finish() }
        val select=intent.getBooleanExtra("select",false)
        val current=if(select) ModelLanguages.selected(this,prefs) else null
        val card=panelColor
        val search=EditText(this).apply {
            hint=tr("Search languages");contentDescription=tr("Search supported languages");textSize=16f;setTextColor(ink);setHintTextColor(muted)
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_FILTER or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine=true;minHeight=dp(48);setPadding(dp(14),dp(10),dp(14),dp(10));background=shape(card)
            setFeelIcon(FeelIcon.Kind.Search,muted);setText(query);setSelection(query.length)
        }
        root.addView(search,LinearLayout.LayoutParams(-1,-2).apply { setMargins(dp(20),dp(4),dp(20),0) })
        val count=text("",12f,muted)
        root.addView(LinearLayout(this).apply {
            gravity=Gravity.CENTER_VERTICAL;setPadding(dp(20),0,dp(20),0)
            addView(count,LinearLayout.LayoutParams(0,-2,1f))
            addView(button(tr("Coverage sources"),action=::showCoverage).apply {
                background=null;textSize=13f;maxWidth=dp(155);minHeight=dp(48)
                setTextColor(linkColor)
                setPaddingRelative(dp(8),dp(6),0,dp(6))
            })
        })
        val list=ListView(this).apply {
            divider=android.graphics.drawable.ColorDrawable(bg);dividerHeight=dp(8)
            isFastScrollEnabled=true;clipToPadding=false;setPadding(dp(20),0,dp(20),dp(12))
        }
        fun update() {
            val rows=languages.filter { language ->
                query.isBlank() || language.searchText.contains(query,true) || tr(language.name).contains(query,true)
            }
            count.text=tr("%1\$s languages & dialects",rows.size)
            list.adapter=object:BaseAdapter() {
                override fun getCount()=rows.size
                override fun getItem(position:Int)=rows[position]
                override fun getItemId(position:Int)=position.toLong()
                override fun getView(position:Int,convert:View?,parent:ViewGroup):View {
                    val language=rows[position]
                    return LinearLayout(this@LanguageActivity).apply {
                        val chosen=language==current
                        setPadding(dp(14),dp(12),dp(14),dp(12))
                        background=shape(if(chosen) KeyboardTheme.blend(card,accent,.09f) else card,chosen)
                        addView(text(language.flag(),22f).apply {
                            includeFontPadding=false;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        },LinearLayout.LayoutParams(-2,-2).apply { marginEnd=dp(12) })
                        addView(vertical().apply {
                            addView(text(tr(language.name),16f,bold=true).apply { setPadding(0,0,0,dp(4)) })
                            addView(text(tr("Text · %1\$s",tr(language.textDescription)),12f,muted))
                            addView(text(tr("Voice · %1\$s",tr(language.voiceDescription)),12f,muted))
                            addView(text(tr("Keys · %1\$s",tr(language.keyboardDescription)),12f,if(language.mapping?.status=="available") muted else accent))
                            language.mapping?.note?.takeIf { it.isNotEmpty() }?.let { addView(text(tr(it),11f,muted)) }
                        },LinearLayout.LayoutParams(0,-2,1f))
                        if(select) contentDescription=tr("Language: %1\$s",tr(language.name))+if(chosen) tr(", selected") else ""
                    }
                }
            }
        }
        search.addTextChangedListener(object:TextWatcher {
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) { }
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) { query=s.toString();update() }
            override fun afterTextChanged(s:Editable?) { }
        })
        if(select) list.setOnItemClickListener { _,_,position,_ ->
            val language=list.adapter.getItem(position) as ModelLanguages.Language
            setResult(RESULT_OK,Intent().putExtra("language",language.name));finish()
        }
        root.addView(list,LinearLayout.LayoutParams(-1,0,1f))
        root.addView(text(tr("Lokey’s language list follows its voice models. Native character coverage and model quality differ."),11f,muted)
            .apply { setPadding(dp(20),dp(8),dp(20),dp(12)) })
        update()
    }
    override fun onSaveInstanceState(state:Bundle) { state.putString("query",query);super.onSaveInstanceState(state) }
}
