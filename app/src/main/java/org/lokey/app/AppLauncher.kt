package org.lokey.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.util.concurrent.Executors

internal enum class AppShortcut(val key:String,val command:String,val label:Int,val category:String?=null) {
    Search("d","apps",R.string.ui_search_apps),
    Browser("b","browser",R.string.ui_browser,Intent.CATEGORY_APP_BROWSER),
    Email("e","email",R.string.ui_email,Intent.CATEGORY_APP_EMAIL),
    Files("f","files",R.string.ui_files,Intent.CATEGORY_APP_FILES),
    Calendar("c","calendar",R.string.ui_calendar,Intent.CATEGORY_APP_CALENDAR),
    Maps("m","maps",R.string.ui_maps,Intent.CATEGORY_APP_MAPS),
    Messages("s","messages",R.string.ui_messages,Intent.CATEGORY_APP_MESSAGING),
    Terminal("t","terminal",R.string.ui_terminal);

    fun intent(pm:PackageManager):Intent? {
        if(this==Terminal) {
            val query=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(oma)
            val activity=pm.queryIntentActivities(query,0).firstOrNull {
                it.activityInfo.exported && it.activityInfo.name.substringAfterLast('.') in listOf("TerminalWindow","OmaterminalWindow")
            }?.activityInfo
            if(activity!=null) return Intent.makeMainActivity(ComponentName(oma,activity.name))
            return pm.getLaunchIntentForPackage("com.termux")
        }
        if(this==Browser) {
            // Ask Android for the default browser without opening a page.
            val web=Intent(Intent.ACTION_VIEW,Uri.parse("https://example.org"))
            val pkg=pm.resolveActivity(web,PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            if(pkg!=null && pkg!="android") pm.getLaunchIntentForPackage(pkg)?.let { return it }
        }
        return category?.let { Intent.makeMainSelectorActivity(Intent.ACTION_MAIN,it) }
    }

    companion object {
        const val oma="dev.omalauncher"
        fun action(key:String)=if(key=="enter") Terminal.command else entries.firstOrNull { it.key==key }?.command
    }
}

internal fun appRank(name:String,query:String):Int {
    if(query.isEmpty() || name==query) return 0
    if(name.startsWith(query)) return 1
    if(name.contains(query)) return 2
    var i=0
    for(c in query) {
        i=name.indexOf(c,i)
        if(i<0) return -1
        i++
    }
    return 3
}

internal class AppLauncher(context:Context,prefs:Prefs,
                          private val launch:(ComponentName)->Unit):LinearLayout(context) {
    private class App(val id:ComponentName,val name:String) {
        val folded=Languages.fold(name)
    }
    private val style=ToolStyle(context,prefs)
    private val colors=style.colors
    private val terminal=KeyboardTheme.isTerminal(prefs.keyboardTheme)
    private val worker=Executors.newSingleThreadExecutor()
    val search=LocalEditor(context)
    private val list=ListView(context)
    private val shortcuts=LinearLayout(context)
    val recentStrip=HorizontalScrollView(context).apply {
        layoutDirection=LAYOUT_DIRECTION_LTR
        isHorizontalScrollBarEnabled=false
        setPadding(style.dp(5),0,style.dp(4),style.dp(5))
        addView(shortcuts,FrameLayout.LayoutParams(-2,-1,Gravity.LEFT))
    }
    private var apps=emptyList<App>()
    private var matches=emptyList<App>()
    private var current=0
    private var query:String?=null
    private val adapter=object:BaseAdapter() {
        override fun getCount()=matches.size
        override fun getItem(position:Int)=matches[position]
        override fun getItemId(position:Int)=position.toLong()
        override fun getView(position:Int,convertView:View?,parent:ViewGroup):View {
            val app=matches[position]
            val active=position==current
            val row=convertView as? LinearLayout ?: LinearLayout(context).apply {
                gravity=Gravity.CENTER_VERTICAL
                setPadding(style.dp(12),0,style.dp(12),0)
                layoutParams=AbsListView.LayoutParams(-1,style.dp(44))
                addView(ImageView(context),LayoutParams(style.dp(26),style.dp(26)))
                addView(style.text("",15f).apply {
                    if(terminal) typeface=Typeface.MONOSPACE
                    setSingleLine();ellipsize=TextUtils.TruncateAt.END
                    setPadding(style.dp(12),0,style.dp(12),0)
                },LayoutParams(0,-2,1f))
            }
            row.background=if(active) style.shape(colors.accent) else null
            row.isSelected=active
            loadIcon(row.getChildAt(0) as ImageView,app)
            (row.getChildAt(1) as TextView).apply {
                text=app.name;setTextColor(if(active) KeyboardTheme.ink(colors.accent) else colors.ink)
            }
            return row
        }
    }
    private fun loadIcon(icon:ImageView,app:App) {
        if(icon.tag==app || worker.isShutdown) return
        icon.tag=app;icon.setImageDrawable(null)
        worker.execute {
            val drawable=runCatching { context.packageManager.getActivityIcon(app.id) }.getOrNull()
            if(!worker.isShutdown) post { if(icon.tag==app) icon.setImageDrawable(drawable) }
        }
    }
    private fun addShortcut(app:App) {
        val icon=ImageView(context).apply {
            contentDescription=app.name
            setPadding(style.dp(8),style.dp(7),style.dp(8),style.dp(7))
            isFocusable=true;isSoundEffectsEnabled=false
            setOnClickListener { launch(app.id) }
        }
        shortcuts.addView(icon,LayoutParams(style.dp(48),-1))
        loadIcon(icon,app)
    }
    init {
        orientation=VERTICAL
        val border=KeyboardTheme.blend(colors.background,colors.ink,.22f)
        background=style.shape(colors.background).apply {
            cornerRadius=style.dp(18).toFloat()
            setStroke(style.dp(1),border)
        }
        elevation=style.dp(8).toFloat()
        setPadding(style.dp(8),style.dp(8),style.dp(8),style.dp(8))
        minimumHeight=style.dp(110)
        search.apply {
            setSingleLine();hint=context.tr("Search apps");contentDescription=hint;textSize=16f
            inputType=android.text.InputType.TYPE_CLASS_TEXT
            if(terminal) typeface=Typeface.MONOSPACE
            setTextColor(colors.ink);setHintTextColor(colors.muted);background=style.shape(colors.special)
            setPadding(style.dp(12),0,style.dp(12),0)
        }
        addView(search,LayoutParams(-1,style.dp(46)).apply { bottomMargin=style.dp(4) })
        val empty=style.text("…").apply { gravity=Gravity.CENTER }
        list.adapter=adapter;list.divider=null;list.emptyView=empty
        list.setOnItemClickListener { _,_,index,_ -> launch(matches[index].id) }
        addView(list,LayoutParams(-1,-2))
        addView(empty,LayoutParams(-1,style.dp(44)))
        search.changed={ filter() }
        val recent=prefs.recentApps
        worker.execute {
            val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val pm=context.packageManager
            val available=pm.queryIntentActivities(intent,0).mapNotNull {
                val info=it.activityInfo
                if(!info.exported) null else App(ComponentName(info.packageName,info.name),it.loadLabel(pm).toString())
            }.distinctBy { it.id }.sortedWith(compareBy<App> {
                recent.indexOf(it.id.flattenToString()).let { index -> if(index<0) recent.size else index }
            }.thenBy { it.folded })
            if(!worker.isShutdown) post {
                for(app in available.take(recent.size)) if(app.id.flattenToString() in recent) addShortcut(app)
                apps=available;query=null;empty.text=context.tr("No matches");filter()
            }
        }
    }
    override fun onMeasure(widthSpec:Int,heightSpec:Int) {
        val limit=if(MeasureSpec.getMode(heightSpec)==MeasureSpec.UNSPECIFIED) Int.MAX_VALUE else MeasureSpec.getSize(heightSpec)
        val row=style.dp(44)
        val rows=((limit-minimumHeight+row)/row).coerceIn(1,5)
        list.layoutParams.height=row*minOf(rows,matches.size)
        super.onMeasure(widthSpec,heightSpec)
    }
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        alpha=0f;translationY=-style.dp(6).toFloat()
        animate().alpha(1f).translationY(0f).setDuration(140).start()
    }
    private fun filter() {
        val query=Languages.fold(search.text.toString().trim())
        if(this.query==query) return
        this.query=query
        matches=if(query.isEmpty()) apps else apps.mapNotNull { app ->
            val rank=appRank(app.folded,query)
            if(rank<0) null else rank to app
        }.sortedBy { it.first }.map { it.second }
        current=0;adapter.notifyDataSetChanged();list.setSelection(0)
    }
    fun move(delta:Int) {
        if(matches.isEmpty()) return
        current=(current+delta+matches.size)%matches.size
        adapter.notifyDataSetChanged()
        if(current<list.firstVisiblePosition || current>list.lastVisiblePosition) list.setSelection(current)
    }
    fun choose() { matches.getOrNull(current)?.let { launch(it.id) } }
    override fun onDetachedFromWindow() {
        search.changed=null
        worker.shutdownNow();super.onDetachedFromWindow()
    }
}
