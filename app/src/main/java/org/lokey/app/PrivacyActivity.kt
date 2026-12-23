package org.lokey.app

import android.os.Bundle
import android.text.util.Linkify
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout

class PrivacyActivity:AppScreen() {
    override fun onCreate(state:Bundle?) { super.onCreate(state);render() }
    override fun render() {
        val body=document(tr("Privacy policy"))
        val sections=assets.open("privacy-policy.txt").bufferedReader().use { it.readText() }.trim().split("\n## ")
        val intro=sections.first().trim().split("\n\n")
        val icons=listOf(FeelIcon.Kind.Shield,FeelIcon.Kind.Keyboard,FeelIcon.Kind.Download,FeelIcon.Kind.Statistics)
        fun paragraph(value:String)=text("",14f).apply {
            setLineSpacing(dp(3).toFloat(),1f)
            setTextIsSelectable(true);setLinkTextColor(linkColor)
            autoLinkMask=Linkify.WEB_URLS or Linkify.EMAIL_ADDRESSES
            text=value.replace(Regex("(?<!\n)\n(?!\n)")," ")
        }
        fun heading(title:String) {
            body.addView(text(title,19f,bold=true).apply { setPadding(0,dp(16),0,dp(10)) })
        }
        val summary=body.group().apply { setPadding(dp(14),dp(12),dp(14),dp(10)) }
        summary.addView(text(sections[1].substringBefore('\n'),19f,bold=true))
        for((i,point) in sections[1].substringAfter('\n').lineSequence().filter { it.startsWith("- ") }.withIndex()) {
            summary.addView(LinearLayout(this).apply {
                gravity=Gravity.TOP;setPadding(0,dp(10),0,dp(4))
                addView(ImageView(this@PrivacyActivity).apply {
                    setImageDrawable(FeelIcon(icons.getOrElse(i) { FeelIcon.Kind.Shield },dp(20),accent))
                },LinearLayout.LayoutParams(dp(20),dp(20)).apply { marginEnd=dp(12) })
                addView(text(point.removePrefix("- "),14f).apply { setLineSpacing(dp(2).toFloat(),1f) })
            })
        }
        heading(intro.first())
        body.addView(text(intro[1],12f,muted).apply { setPadding(0,0,0,dp(10)) })
        val topics=body.group()
        for(section in sections.drop(2)) {
            val title=section.substringBefore('\n')
            val value=section.substringAfter('\n').trim()
            if(title=="Contact") continue
            topics.disclosure(title) { addView(paragraph(value)) }
        }
        val contact=sections.first { it.startsWith("Contact\n") }
        heading(contact.substringBefore('\n'))
        body.addView(paragraph(contact.substringAfter('\n').trim()))
        body.addView(text(intro.drop(2).joinToString("\n\n").replace('\n',' '),12f,muted).apply { setPadding(0,dp(10),0,0) })
    }
}
