package org.lokey.app

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.provider.Settings
import android.text.*
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.*
import java.util.concurrent.Executors

private const val TOP=0
private const val SHOW=1
private const val HIDE=2
internal enum class ScreenGroup(val label:Int,val initial:Int) {
    Chat(R.string.ui_messages,TOP),Mail(R.string.ui_email,TOP),Social(R.string.screen_social,SHOW),
    Work(R.string.screen_work,SHOW),Media(R.string.screen_media,HIDE),Bank(R.string.screen_bank,HIDE),
    Other(R.string.screen_other,HIDE)
}

private val favorites=listOf("com.whatsapp","com.google.android.gm","org.telegram.messenger","com.facebook.orca",
    "com.whatsapp.w4b","org.telegram.messenger.web","org.thoughtcrime.securesms","com.google.android.apps.messaging",
    "com.microsoft.office.outlook","com.discord","com.slack","com.microsoft.teams")
private val finance=Regex("bank|banc[ao]|banque|caisse|revolut|unicredit|intesasanpaolo|intesa sanpaolo|posteitaliane|postepay|paypal|fineco|satispay|wallet|\\bn26\\b|\\bwise\\b|銀行|银行|은행|банк|بنك")

// Android groups mail, messaging and social networks together. Prefer explicit handlers.
internal fun screenGroup(id:String,label:String,category:Int,messaging:Boolean,mail:Boolean):ScreenGroup {
    val key=Languages.fold("$id $label")
    return when {
        finance.containsMatchIn(key) -> ScreenGroup.Bank
        id in listOf("com.google.android.gm","com.microsoft.office.outlook","com.fsck.k9","net.thunderbird.android",
            "ch.protonmail.android","com.yahoo.mobile.client.android.mail") -> ScreenGroup.Mail
        id in favorites || id in listOf("org.thunderdog.challegram","com.viber.voip","com.tencent.mm","jp.naver.line.android",
            "com.samsung.android.messaging","com.google.android.apps.dynamite") -> ScreenGroup.Chat
        mail && !messaging -> ScreenGroup.Mail
        messaging && !mail -> ScreenGroup.Chat
        category==ApplicationInfo.CATEGORY_SOCIAL || id in listOf("com.instagram.android","com.facebook.katana","com.twitter.android") -> ScreenGroup.Social
        category==ApplicationInfo.CATEGORY_PRODUCTIVITY -> ScreenGroup.Work
        category in listOf(ApplicationInfo.CATEGORY_AUDIO,ApplicationInfo.CATEGORY_VIDEO,ApplicationInfo.CATEGORY_IMAGE,
            ApplicationInfo.CATEGORY_GAME,ApplicationInfo.CATEGORY_NEWS) -> ScreenGroup.Media
        else -> ScreenGroup.Other
    }
}

internal class ScreenApp(val id:String,val name:String,val group:ScreenGroup,val system:Boolean) {
    val priority=favorites.indexOf(id).let { if(it<0) favorites.size else it }
    val folded=Languages.fold(name)
}

private fun PackageManager.screenApps(self:String):List<ScreenApp> {
    fun handlers(category:String,scheme:String):Set<String> {
        val main=Intent(Intent.ACTION_MAIN).addCategory(category)
        val send=Intent(Intent.ACTION_SENDTO,Uri.parse("$scheme:"))
        return (queryIntentActivities(main,0)+queryIntentActivities(send,0)).map { it.activityInfo.packageName }.toSet()
    }
    val messaging=handlers(Intent.CATEGORY_APP_MESSAGING,"smsto")
    val mail=handlers(Intent.CATEGORY_APP_EMAIL,"mailto")
    val launcher=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return queryIntentActivities(launcher,0).filter { it.activityInfo.exported && it.activityInfo.packageName!=self }
        .distinctBy { it.activityInfo.packageName }.map { item ->
            val info=item.activityInfo.applicationInfo
            val id=info.packageName
            val name=sequenceOf(item.loadLabel(this),info.loadLabel(this)).map { it.toString().substringBefore('\n').trim() }
                .firstOrNull { it.isNotBlank() && it!=id } ?: id.substringAfterLast('.')
            val group=screenGroup(id,name,info.category,id in messaging,id in mail)
            ScreenApp(id,name,group,info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)!=0)
        }
}

internal fun List<ScreenApp>.visibleApps(chosen:Set<String>,order:Map<ScreenGroup,Int>,hideSystem:Boolean,query:String):List<ScreenApp> {
    val search=Languages.fold(query.trim())
    // Keep granted apps reachable even if a filter would hide them.
    return filter { app ->
        (search in app.folded || search in app.id) &&
            (app.id in chosen || order[app.group]!=HIDE && !(hideSystem && app.system))
    }.sortedWith(compareBy({ it.id !in chosen },{ order[it.group] },{ it.priority },{ it.folded },{ it.id }))
}

internal fun MainActivity.chooseScreenApps(prefs:Prefs) {
    val store=prefs.screenStore
    val groups=ScreenGroup.entries
    val order=groups.associateWith { store.getInt("screen_group_${it.name}",it.initial) }.toMutableMap()
    var hideSystem=store.getBoolean("screen_hide_system",false)
    val header=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
    val list=ListView(this).apply { divider=null }
    val sheet=EditorSheet(this,prefs,getString(R.string.ui_screen_apps),header,list)
    val worker=Executors.newSingleThreadExecutor()
    sheet.setOnDismissListener { worker.shutdownNow() }
    val permission=Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    val open=ScreenContext.service==null && permission.resolveActivity(packageManager)!=null
    val done=sheet.action(if(open) getString(R.string.screen_permission) else tr("Done"),true) {
        sheet.dismiss()
        if(open) startActivity(permission)
    }
    done.isEnabled=!open || prefs.screenApps.isNotEmpty()
    val search=EditText(this).apply {
        hint=tr("Search apps");textSize=15f;setTextColor(sheet.ink);setHintTextColor(sheet.muted)
        inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_FILTER or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions=EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_ACTION_DONE
        isSingleLine=true;setPadding(sheet.dp(10),0,sheet.dp(10),0);background=sheet.shape()
        setFeelIcon(FeelIcon.Kind.Search,sheet.muted)
    }
    var apps=emptyList<ScreenApp>()
    var rows=emptyList<ScreenApp>()
    val empty=sheet.text("…",14f,sheet.muted).apply { gravity=Gravity.CENTER;minHeight=sheet.dp(60) }
    val adapter=object:BaseAdapter() {
        override fun getCount()=rows.size
        override fun getItem(position:Int)=rows[position]
        override fun getItemId(position:Int)=position.toLong()
        override fun getView(position:Int,convert:View?,parent:ViewGroup):View {
            val app=rows[position]
            val row=convert as? Switch ?: setting("",false) {}.apply {
                minHeight=sheet.dp(60);compoundDrawablePadding=sheet.dp(12)
            }
            row.setOnCheckedChangeListener(null)
            row.isChecked=app.id in prefs.screenApps
            row.setOnCheckedChangeListener { _,enabled ->
                prefs.screenApps=if(enabled) prefs.screenApps+app.id else prefs.screenApps-app.id
                done.isEnabled=!open || prefs.screenApps.isNotEmpty()
            }
            row.text=SpannableString(app.name+"\n"+getString(app.group.label)).apply {
                setSpan(ForegroundColorSpan(sheet.muted),app.name.length+1,length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(RelativeSizeSpan(.83f),app.name.length+1,length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if(row.tag!=app && !worker.isShutdown) {
                row.tag=app
                val size=sheet.dp(34)
                row.setCompoundDrawablesRelative(ColorDrawable(0).apply { setBounds(0,0,size,size) },null,null,null)
                worker.execute {
                    val icon=runCatching { packageManager.getApplicationIcon(app.id) }.getOrNull() ?: return@execute
                    if(!worker.isShutdown) list.post {
                        if(row.tag==app) {
                            icon.setBounds(0,0,size,size)
                            row.setCompoundDrawablesRelative(icon,null,null,null)
                        }
                    }
                }
            }
            return row
        }
    }
    fun update() {
        rows=apps.visibleApps(prefs.screenApps,order,hideSystem,search.text.toString())
        adapter.notifyDataSetChanged()
        list.setSelection(0)
    }
    fun filters() {
        val panel=EditorSheet(this,prefs,getString(R.string.screen_filters))
        val labels=listOf(R.string.screen_top,R.string.screen_show,R.string.screen_hide).map { getString(it) }
        val choices=order.toMutableMap()
        for(group in groups) {
            val row=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
            row.addView(panel.text(getString(group.label)),LinearLayout.LayoutParams(0,-2,1f))
            row.addView(segments(labels,choices.getValue(group)) { choices[group]=it },LinearLayout.LayoutParams(0,-2,2f))
            panel.body.addView(row,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=panel.dp(6) })
        }
        val system=setting(getString(R.string.screen_hide_system),hideSystem) {}
        panel.body.addView(system)
        fun save() {
            order.putAll(choices)
            hideSystem=system.isChecked
            val edit=store.edit().putBoolean("screen_hide_system",hideSystem)
            for((group,value) in order) edit.putInt("screen_group_${group.name}",value)
            edit.apply()
            panel.dismiss();update()
        }
        panel.action(tr("Suggested")) {
            for(group in groups) choices[group]=group.initial
            system.isChecked=false;save()
        }
        panel.action(getString(R.string.screen_all)) {
            for(group in groups) choices[group]=minOf(choices.getValue(group),SHOW)
            system.isChecked=false;save()
        }
        panel.action(tr("Apply"),true) { save() }
        panel.show()
    }
    header.addView(sheet.text(getString(R.string.ui_screen_apps_help),13f,sheet.muted))
    val bar=LinearLayout(this)
    bar.addView(search,LinearLayout.LayoutParams(0,-1,1f))
    bar.addView(sheet.button(getString(R.string.screen_filters)) { filters() },LinearLayout.LayoutParams(-2,-2).apply { marginStart=sheet.dp(8) })
    header.addView(bar,LinearLayout.LayoutParams(-1,-2).apply { topMargin=sheet.dp(12);bottomMargin=sheet.dp(6) })
    header.addView(empty)
    list.emptyView=empty;list.adapter=adapter
    search.addTextChangedListener(object:TextWatcher {
        override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
        override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) { update() }
        override fun afterTextChanged(s:Editable?) {}
    })
    sheet.show()
    worker.execute {
        val available=packageManager.screenApps(packageName)
        if(!worker.isShutdown) header.post {
            apps=available;empty.text=tr("No matches");update()
        }
    }
}
