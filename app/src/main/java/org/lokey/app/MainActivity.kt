package org.lokey.app

import android.Manifest
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.text.SpannableString
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.*
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import java.text.NumberFormat

class MainActivity : Activity() {
    companion object {
        internal fun modelSetup(context:Context,tool:String)=Intent(context,MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("page","models").putExtra("suggestModel",tool)

        internal fun translationSetup(context:Context,pair:Translation.Direction)=
            if(TinyTranslate.files(context,pair)==null) modelSetup(context,"translate") else null
    }

    private lateinit var prefs: Prefs
    private lateinit var body: LinearLayout
    private lateinit var tabs: BottomTabs
    private lateinit var content: LinearLayout
    private var page = "home"
    internal var paletteOpen=false
    private var layoutParent = "feel"
    private val parentPage get()=when(page) {
        "layout" -> layoutParent
        "theme","size","sound","typing","tools" -> "feel"
        "statistics" -> "models"
        "speed" -> "lab"
        else -> null
    }
    private val systemBack=if(Build.VERSION.SDK_INT>=33) OnBackInvokedCallback { navigateUp() } else null
    private var draft = ""
    private var feedback: Feedback? = null
    private var themeSound:ThemeSound?=null
    private val updates=ArrayList<()->Unit>()
    private var modelPulse:ValueAnimator?=null
    private val main=android.os.Handler(android.os.Looper.getMainLooper())
    private val poll=object:Runnable { override fun run() { refresh();main.postDelayed(this,350) } }
    private val ink get()=if(prefs.appLight) Color.rgb(28,29,30) else Color.rgb(245,240,231)
    private val muted get()=if(prefs.appLight) Color.rgb(110,111,108) else Color.rgb(160,161,158)
    private val accent get()=if(prefs.appLight) Color.rgb(255,90,0) else Color.rgb(240,92,94)
    private val bg get()=if(prefs.appLight) Color.rgb(248,248,245) else Color.rgb(23,24,25)
    private val surface get()=if(prefs.appLight) Color.rgb(237,237,233) else Color.rgb(35,36,37)
    private val control get()=if(prefs.appLight) Color.rgb(223,223,219) else Color.rgb(53,53,54)
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    override fun onCreate(state: Bundle?) {
        prefs=Prefs(this);applyAppTheme()
        super.onCreate(state); feedback = Feedback(this, prefs);themeSound=ThemeSound(this)
        if(!prefs.setupComplete && intent.getStringExtra("suggestModel")!="translate") {
            startActivity(Intent(this,SetupActivity::class.java));finish();return
        }
        val restored=state?.getString("settingsPage")
        if(restored==null) openPage(intent)
        else {
            layoutParent=state.getString("layoutParent","feel")
            paletteOpen=state.getBoolean("paletteOpen")
            show(restored)
        }
    }
    override fun onSaveInstanceState(state:Bundle) {
        super.onSaveInstanceState(state)
        // Keep the size preview visible when rotating to check the split keyboard.
        if(parentPage!=null || page=="feel") {
            state.putString("settingsPage",page)
            state.putString("layoutParent",layoutParent)
            state.putBoolean("paletteOpen",paletteOpen)
        }
    }
    override fun onNewIntent(intent:Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openPage(intent)
    }
    private fun openPage(intent:Intent) {
        if (intent.getBooleanExtra("microphone", false)) permission()
        val destination = intent.getStringExtra("page").takeIf { it in listOf("home", "feel", "models", "lab", "theme", "layout") } ?: "home"
        if(destination=="layout") layoutParent="feel"
        show(destination,if(intent.getBooleanExtra("suggestSpeech",false)) "speech" else intent.getStringExtra("suggestModel"))
    }
    private fun shape(color: Int, radius: Int = 20, border: Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat(); if (border != 0) setStroke(dp(1), border)
    }
    private fun text(value: String, size: Float = 15f, color: Int = ink, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    private fun vertical() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun gap(height: Int) { content.addView(View(this), LinearLayout.LayoutParams(1, dp(height))) }
    private fun card(): LinearLayout = vertical().apply {
        background = shape(surface); setPadding(dp(20), dp(20), dp(20), dp(20))
        content.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
    }
    internal fun button(label:String,primary:Boolean=false,icon:FeelIcon.Kind?=null,action:()->Unit) =
        TextView(this).apply { styleButton(label,primary,icon); setOnClickListener { action() } }
    private fun TextView.styleButton(label:String,primary:Boolean=false,icon:FeelIcon.Kind?=null) {
        text=label;textSize=14f;setTextColor(if(primary) bg else ink);typeface=Typeface.create("sans-serif",Typeface.BOLD)
        gravity = Gravity.CENTER; background = shape(if (primary) accent else control, 13)
        if(icon!=null) { setFeelIcon(icon,if(primary) bg else accent);gravity=Gravity.START or Gravity.CENTER_VERTICAL }
        setPadding(dp(18), dp(15), dp(18), dp(15)); isClickable = true
        isSoundEffectsEnabled = false; isHapticFeedbackEnabled = false
    }
    private fun navigateUp() { parentPage?.let { show(it) } }
    private fun pageTitle(id:String)=when(id) {
        "layout" -> tr("Keyboard layout")
        "theme" -> tr("Appearance")
        "size" -> tr("Keyboard size")
        "sound" -> tr("Sound & feedback")
        "typing" -> tr("Typing features")
        "tools" -> tr("tools").replaceFirstChar { it.titlecase(uiLocale()) }
        "statistics" -> tr("Statistics for nerds")
        "speed" -> tr("Speed test")
        else -> error("Unknown settings page $id")
    }
    @Deprecated("Uses the activity back callback")
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if(parentPage==null) super.onBackPressed() else navigateUp()
    }
    private fun show(destination: String, suggestion:String?=null) {
        modelPulse?.cancel()
        if(destination!="speed" && destination!="lab") currentFocus?.let {
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken,0)
        }
        val previousParent=parentPage
        page = destination
        if(page!="theme") paletteOpen=false
        val parent=parentPage
        if(Build.VERSION.SDK_INT>=33 && systemBack!=null && parent!=previousParent) {
            if(parent==null) onBackInvokedDispatcher.unregisterOnBackInvokedCallback(systemBack)
            else onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,systemBack)
        }
        updates.clear()
        if(!::body.isInitialized || tabs.light!=prefs.appLight) {
            body=vertical().apply { setBackgroundColor(bg) }
            setContentView(body)
            AppWindow.frame(window,body,prefs.appLight)
            tabs=BottomTabs(this,prefs.appLight,accent) { show(it) }
            body.addView(tabs)
        } else {
            // Replace the page without interrupting the underline or resetting window insets.
            body.removeViews(0,body.indexOfChild(tabs))
        }
        tabs.visibility=if(page=="speed") View.GONE else View.VISIBLE
        tabs.select(parent ?: page)
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(24), dp(14), dp(24), dp(14)) }
        if(parent!=null) {
            val back=BackButton(this,ink,::navigateUp)
            if(parent!="feel") back.contentDescription=tr("Back")
            header.addView(back,LinearLayout.LayoutParams(dp(40),dp(40)))
            header.addView(text(pageTitle(destination),22f,bold=true),LinearLayout.LayoutParams(0,-2,1f).apply { marginStart=dp(8) })
        } else {
            val logo=ImageView(this).apply { setImageResource(R.drawable.lokey_logo);clipToOutline=true;background=shape(bg,12) }
            header.addView(logo,LinearLayout.LayoutParams(dp(40),dp(40)))
            header.addView(text("Lokey",24f,bold=true).apply { textAlignment=View.TEXT_ALIGNMENT_VIEW_START },
                LinearLayout.LayoutParams(0,-2,1f).apply { marginStart=dp(10) })
        }
        val game=if(destination=="speed") SpeedTestView(this) else null
        val action=if(game!=null) ImageButton(this).apply {
            contentDescription=tr("Restart")
            setImageDrawable(FeelIcon(FeelIcon.Kind.Reset,dp(22),ink))
            background=shape(surface,14)
            setOnClickListener { game.restart() }
            game.onFinished={ visibility=if(it) View.INVISIBLE else View.VISIBLE }
        } else ThemeToggle(this,prefs.appLight) { themeSound?.click(!prefs.appLight);prefs.appLight=!prefs.appLight;applyAppTheme();show(page) }
        header.addView(action,LinearLayout.LayoutParams(dp(44),dp(40)))
        body.addView(header,0)
        val scroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false }
        content = vertical().apply { setPadding(dp(24), dp(16), dp(24), dp(20)) }
        scroll.addView(content); body.addView(scroll,1,LinearLayout.LayoutParams(-1,0,1f))
        when (destination) {
            "home" -> home()
            "feel" -> feel()
            "size" -> sizeSettings()
            "sound" -> soundSettings()
            "typing" -> typingSettings()
            "tools" -> toolSettings()
            "models" -> models(scroll,suggestion)
            "statistics" -> statistics()
            "lab" -> lab()
            "speed" -> {
                content.setPadding(dp(20),dp(2),dp(20),dp(12))
                content.addView(game,LinearLayout.LayoutParams(-1,-2,1f))
                focusEditor(checkNotNull(game).editor)
            }
            "theme" -> {
                content.setPadding(dp(16),dp(6),dp(16),dp(16))
                content.addView(ThemeEditor(this,prefs))
            }
            "layout" -> {
                content.setPadding(dp(20),dp(6),dp(20),dp(12))
                val actions=settingsGroup()
                settingsRow(actions,getString(R.string.ui_new_layout),FeelIcon.Kind.Add,getString(R.string.ui_layout_start)) {
                    startActivity(Intent(this,LayoutEditorActivity::class.java))
                }
                val language=vertical().apply { setPadding(dp(14),0,dp(14),0) }
                val hint=text(tr("Tap the globe to cycle through layout shortcuts. Hold it to open the layout picker."),13f,muted).apply {
                    setPaddingRelative(dp(31),0,0,dp(14))
                    visibility=if(prefs.languageSwitchKey) View.VISIBLE else View.GONE
                }
                language.addView(setting(tr("Show language switch key"),prefs.languageSwitchKey,FeelIcon.Kind.Globe) {
                    prefs.languageSwitchKey=it
                    hint.visibility=if(it) View.VISIBLE else View.GONE
                })
                language.addView(hint)
                settingsDivider(actions)
                actions.addView(language)
                gap(12)
                content.addView(LayoutPicker(this,prefs))
            }
        }
        refresh()
    }
    private fun refresh() { updates.forEach { it() } }
    private fun applyAppTheme() { setTheme(if(prefs.appLight) R.style.AppTheme_Light else R.style.AppTheme) }
    private fun home() {
        content.setPadding(dp(20),dp(10),dp(20),dp(12))
        content.addView(text(tr("Type. Speak.\nOne flow.").replace('\n',' '),23f,bold=true))
        gap(4)
        content.addView(text(tr("Intelligent typing. Private by design."),14f,muted))
        gap(18)
        for(model in Models.text+Models.standardVoices) {
            val old=Models.previous(this,model) ?: continue
            if(Models.ready(this,model)) continue
            val review=button(old.previous+" → "+model.title+" · "+Models.downloadSize(this,model),icon=FeelIcon.Kind.Download) {
                show("models",model.id)
            }
            content.addView(review,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(10) })
            updates.add { review.visibility=if(Models.ready(this,model)) View.GONE else View.VISIBLE }
        }
        val preview=settingsGroup()
        val keyboard = KeyboardView(this, prefs, object : KeyboardView.Listener {
            override fun text(text: String) { feedback?.tap() }
            override fun delete() { }
            override fun enter() { }
            override fun cursor(delta: Int) { }
            override fun voice(start: Boolean): Boolean {
                val language=ModelLanguages.dictationLanguage(this@MainActivity,prefs)
                if(Models.usable(this@MainActivity,Models.selectedVoice(this@MainActivity,prefs,language),language)) show("lab")
                else show("models","speech")
                return false
            }
            override fun tool(name:String) {
                if(name=="translate") translationSetup(this@MainActivity,Translation.initial(this@MainActivity,prefs))?.let(::openPage)
            }
            override fun cancelVoice() { }
            override fun nextKeyboard() { }
            override fun candidate(word: String) { show("lab") }
            override fun feedback(key: String, down: Boolean) { feedback?.tap(key, down) }
        })
        keyboard.background=shape(KeyboardTheme.colors(prefs).background,14)
        keyboard.clipToOutline=true
        preview.addView(keyboard,LinearLayout.LayoutParams(-1,dp(282)).apply { setMargins(dp(6),dp(6),dp(6),0) })
        keyboard.prediction(listOf("you", "your", "you're"), FloatArray(26), false)
        layoutRow(preview)
        gap(18)
        val enabled = getSystemService(InputMethodManager::class.java).enabledInputMethodList.any { it.packageName == packageName }
        val enableButton=button(if (enabled) tr("1   Lokey is enabled  ✓") else tr("1   Enable Lokey"), !enabled) {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }.apply { contentDescription=tr("Enable Lokey") }
        content.addView(enableButton,LinearLayout.LayoutParams(-1,-2))
        updates.add {
            val enabled=getSystemService(InputMethodManager::class.java).enabledInputMethodList.any { it.packageName==packageName }
            val label=if(enabled) tr("1   Lokey is enabled  ✓") else tr("1   Enable Lokey")
            if(enableButton.text.toString()!=label) enableButton.text=label
            if(enableButton.tag!=enabled) {
                enableButton.tag=enabled;enableButton.isSelected=enabled
                enableButton.background=shape(if(enabled) feelSurface else accent,15)
                enableButton.setTextColor(if(enabled) ink else KeyboardTheme.ink(accent))
            }
        }
        gap(10)
        val choose=button(tr("2   Choose Lokey")) { getSystemService(InputMethodManager::class.java).showInputMethodPicker() }.apply { contentDescription=tr("Choose Lokey") }
        content.addView(choose,LinearLayout.LayoutParams(-1,-2))
        updates.add {
            val id=Settings.Secure.getString(contentResolver,Settings.Secure.DEFAULT_INPUT_METHOD)
            val active=id?.let { android.content.ComponentName.unflattenFromString(it)?.packageName }==packageName
            val label=if(active) tr("2   Lokey is selected  ✓") else tr("2   Choose Lokey")
            if(choose.text.toString()!=label) choose.text=label
            val next=enableButton.isSelected && !active
            if(choose.tag!=next || choose.isSelected!=active) {
                choose.tag=next;choose.isSelected=active;choose.background=shape(if(next) accent else feelSurface,15)
                choose.setTextColor(if(next) KeyboardTheme.ink(accent) else ink)
            }
        }
    }
    private val feelSurface get()=if(prefs.appLight) Color.WHITE else surface

    private fun settingsGroup()=vertical().apply { background=shape(feelSurface);content.addView(this) }

    private fun settingsDivider(group:LinearLayout) {
        group.addView(View(this).apply { setBackgroundColor(if(prefs.appLight) surface else control) },
            LinearLayout.LayoutParams(-1,dp(1)).apply { marginStart=dp(47);marginEnd=dp(14) })
    }

    private fun settingsRow(group:LinearLayout,title:String,icon:FeelIcon.Kind,summary:String="",value:String="",description:String=title,open:()->Unit) {
        if(group.childCount>0 && group.getChildAt(0) !is KeyboardView) settingsDivider(group)
        val row=LinearLayout(this).apply {
            gravity=Gravity.CENTER_VERTICAL;minimumHeight=dp(54)
            setPaddingRelative(dp(14),dp(8),dp(12),dp(8))
            background=RippleDrawable(android.content.res.ColorStateList.valueOf(control),null,shape(Color.WHITE,16))
            isFocusable=true
            contentDescription=description
            if(Build.VERSION.SDK_INT>=30 && value.isNotEmpty()) stateDescription=value
            setOnClickListener { open() }
        }
        row.addView(ImageView(this).apply { setImageDrawable(FeelIcon(icon,dp(21),accent)) },
            LinearLayout.LayoutParams(dp(21),dp(21)).apply { marginEnd=dp(12) })
        row.addView(vertical().apply {
            addView(text(title,15f,bold=true))
            if(summary.isNotEmpty()) addView(text(summary,12f,muted).apply { setPadding(0,dp(2),0,0) })
        },LinearLayout.LayoutParams(0,-2,1f))
        if(icon==FeelIcon.Kind.Palette) {
            val colors=KeyboardTheme.colors(prefs)
            for(color in listOf(colors.background,colors.keys,colors.accent)) {
                row.addView(View(this).apply { background=shape(color,11,feelSurface) },
                    LinearLayout.LayoutParams(dp(20),dp(20)).apply { marginStart=-dp(4) })
            }
        } else if(value.isNotEmpty()) row.addView(text(value,13f,muted).apply {
            maxWidth=dp(108);maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END;gravity=Gravity.END
        },LinearLayout.LayoutParams(-2,-2).apply { marginStart=dp(8) })
        row.addView(ImageView(this).apply {
            setImageDrawable(FeelIcon(FeelIcon.Kind.Next,dp(17),muted))
            if(resources.configuration.layoutDirection==View.LAYOUT_DIRECTION_RTL) scaleX=-1f
        },LinearLayout.LayoutParams(dp(17),dp(17)).apply { marginStart=dp(6) })
        group.addView(row)
    }

    private fun layoutRow(group:LinearLayout) {
        val layout=prefs.currentLayout
        settingsRow(group,pageTitle("layout"),FeelIcon.Kind.Keyboard,value=if(layout.id=="qwerty") "QWERTY" else layoutName(layout),
            description=tr("Keyboard layout settings")) {
            layoutParent=page;show("layout")
        }
    }

    private fun feel() {
        content.setPadding(dp(20),dp(6),dp(20),0)
        val appearance=settingsGroup()
        layoutRow(appearance)
        settingsRow(appearance,pageTitle("theme"),FeelIcon.Kind.Palette,description=tr("Appearance and keyboard themes")) { show("theme") }
        val height=NumberFormat.getPercentInstance(uiLocale()).format(prefs.height/100.0)
        settingsRow(appearance,pageTitle("size"),FeelIcon.Kind.Height,value=height) { show("size") }

        gap(6)
        val tint=if(prefs.appLight) Color.rgb(193,67,0) else accent
        val header=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        header.addView(text(pageTitle("sound"),19f,bold=true),LinearLayout.LayoutParams(0,-2,1f))
        header.addView(text(getString(R.string.ui_adjust),14f,tint,true).apply {
            setFeelIcon(FeelIcon.Kind.Adjust,tint);compoundDrawablePadding=dp(5)
            minHeight=dp(48);gravity=Gravity.CENTER;maxWidth=dp(120);isFocusable=true
            setOnClickListener { show("sound") }
        },LinearLayout.LayoutParams(-2,-2).apply { marginStart=dp(8) })
        content.addView(header)
        gap(2)
        switchPicker()
        val quick=LinearLayout(this).apply { background=shape(feelSurface);gravity=Gravity.CENTER_VERTICAL }
        val sounds=setting(getString(R.string.ui_sounds),prefs.soundEnabled) { prefs.soundEnabled=it }
        val haptics=setting(tr("Haptics"),prefs.vibration>0) { enableHaptics(it) }
        for(toggle in listOf(sounds,haptics)) {
            if(toggle===haptics) quick.addView(View(this).apply { setBackgroundColor(if(prefs.appLight) surface else control) },dp(1),dp(26))
            toggle.setPaddingRelative(dp(12),dp(8),dp(12),dp(8));toggle.textSize=14f
            quick.addView(toggle,LinearLayout.LayoutParams(0,-2,1f))
        }
        content.addView(quick)
        updates.add { sounds.isChecked=prefs.soundEnabled }
        gap(14)
        val features=settingsGroup()
        settingsRow(features,pageTitle("typing"),FeelIcon.Kind.Characters,getString(R.string.ui_typing_summary)) { show("typing") }
        settingsRow(features,pageTitle("tools"),FeelIcon.Kind.Tools,getString(R.string.ui_tools_summary)) { show("tools") }
        content.addView(text(tr("Input & design credits"),13f,muted).apply {
            gravity=Gravity.CENTER;minHeight=dp(48);isFocusable=true
            setOnClickListener { startActivity(Intent(this@MainActivity,CreditsActivity::class.java).putExtra("section","input")) }
        },LinearLayout.LayoutParams(-1,-2))
    }

    private fun switchPicker() {
        val inset=content.paddingStart
        val spacing=dp(10)
        content.clipToPadding=false
        val switchRow=LinearLayout(this).apply { tag="switch-strip";setPadding(inset,0,inset,0) }
        val switchScroll=object:HorizontalScrollView(this) {
            init {
                isHorizontalScrollBarEnabled=false
                contentDescription=tr("Mechanical switches")
                addView(switchRow)
            }
            override fun onMeasure(widthSpec:Int,heightSpec:Int) {
                val width=MeasureSpec.getSize(widthSpec)
                val count=(width/(dp(148)+spacing)).coerceIn(2,switchRow.childCount)
                // Leave part of the next switch visible at the screen edge.
                val cardWidth=if(count==switchRow.childCount) (width-2*inset-(count-1)*spacing)/count
                    else ((width-inset-count*spacing)/(count+.45f)).toInt().coerceAtLeast(dp(110))
                for(i in 0 until switchRow.childCount) switchRow.getChildAt(i).layoutParams.width=cardWidth
                super.onMeasure(widthSpec,heightSpec)
            }
            override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int) {
                super.onLayout(changed,l,t,r,b)
                if(!changed) return
                val index=Switches.profiles.indexOfFirst { it.id==prefs.switchId }.coerceAtLeast(0)
                val card=switchRow.getChildAt(index)
                scrollTo(if(layoutDirection==LAYOUT_DIRECTION_RTL) card.right+inset-width else card.left-inset,0)
            }
        }
        content.addView(switchScroll,LinearLayout.LayoutParams(-1,-2).apply { setMargins(-inset,0,-inset,dp(10)) })
        for(profile in Switches.profiles) {
            val box=vertical().apply {
                gravity=Gravity.CENTER_HORIZONTAL;minimumHeight=dp(134);setPadding(dp(4),dp(13),dp(4),dp(10))
                isClickable=true;isFocusable=true
                setOnClickListener {
                    selectSwitch(profile)
                    if(left<switchScroll.scrollX) switchScroll.smoothScrollTo(left-inset,0)
                    else if(right>switchScroll.scrollX+switchScroll.width) switchScroll.smoothScrollTo(right+inset-switchScroll.width,0)
                }
            }
            val icon=SwitchIcon(this,profile.id,prefs.appLight)
            box.addView(icon,LinearLayout.LayoutParams(dp(66),dp(66)).apply { bottomMargin=dp(6) })
            box.addView(text(profile.name,13f,bold=true).apply { gravity=Gravity.CENTER })
            box.addView(text(tr(profile.kind),12f,muted).apply { gravity=Gravity.CENTER })
            var wasSelected:Boolean?=null
            updates.add {
                val selected=prefs.switchId==profile.id
                if(wasSelected!=selected) {
                    box.background=shape(if(selected) KeyboardTheme.blend(feelSurface,accent,.13f) else feelSurface,border=if(selected) accent else 0)
                    box.isSelected=selected;wasSelected=selected
                    box.contentDescription=profile.name+", "+tr(profile.kind)+if(selected) tr(", selected") else ""
                }
            }
            switchRow.addView(box,LinearLayout.LayoutParams(0,-1).apply { if(switchRow.childCount>0) marginStart=spacing })
        }
    }

    private fun enableHaptics(enabled:Boolean) {
        prefs.vibration=if(!enabled) 0 else if(feedback?.usesSystemTaps==true) prefs.hapticWeight else prefs.hapticStrength
        if(enabled) feedback?.preview()
    }

    private fun soundSettings() {
        val profile=Switches.profiles.firstOrNull { it.id==prefs.switchId } ?: Switches.profiles.first()
        val tryBox = card()
        val selected=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        selected.addView(SwitchIcon(this,profile.id,prefs.appLight),LinearLayout.LayoutParams(dp(54),dp(54)).apply { marginEnd=dp(12) })
        selected.addView(vertical().apply {
            addView(text(profile.name,16f,bold=true))
            addView(text(tr(profile.feel),13f,muted))
        })
        tryBox.addView(selected)
        tryBox.addView(text(tr("Try a few taps"), 15f, bold = true).apply { setPadding(0,dp(16),0,0) })
        tryBox.addView(text(tr("Touch the keys to compare press and return."), 12f, muted))
        val pads = LinearLayout(this)
        listOf("A" to "a", "S" to "s", tr("Space") to "space", "↵" to "enter").forEach { (label, key) ->
            pads.addView(object:TextView(this) {
                init { styleButton(label);isFocusable=true }
                override fun onTouchEvent(event:MotionEvent):Boolean {
                    when(event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> { isPressed=true;alpha=.65f;feedback?.tap(key,true) }
                        MotionEvent.ACTION_UP -> performClick()
                        MotionEvent.ACTION_CANCEL -> { isPressed=false;alpha=1f }
                    }
                    return true
                }
                override fun performClick():Boolean {
                    // Accessibility clicks arrive without a touch down.
                    if(!isPressed) feedback?.tap(key,true)
                    feedback?.tap(key,false)
                    isPressed=false;alpha=1f
                    super.performClick()
                    return true
                }
            }, LinearLayout.LayoutParams(0, dp(56), if (key == "space") 1.7f else 1f).apply { setMargins(dp(2), dp(12), dp(2), 0) })
        }
        tryBox.addView(pads)
        val sound=card()
        val soundToggle=setting(tr("Recorded switch sounds"),prefs.soundEnabled,FeelIcon.Kind.Sound) { enabled ->
            if(prefs.soundEnabled!=enabled) { prefs.soundEnabled=enabled;refresh() }
        }
        sound.addView(soundToggle)
        val volume=slider(sound,tr("Sound volume"),prefs.volume,0,100,FeelIcon.Kind.Volume) { prefs.volume=it;feedback?.preview() }
        val releaseVolume=slider(sound,tr("Release sound volume"),prefs.returnVolume,0,100,FeelIcon.Kind.Return) { prefs.returnVolume=it;feedback?.preview() }
        val soundSliders=listOf(volume,releaseVolume)
        updates.add {
            val enabled=prefs.soundEnabled
            if(soundToggle.isChecked!=enabled) soundToggle.isChecked=enabled
            for (bar in soundSliders) {
                bar.isEnabled=enabled
                bar.alpha=if(enabled) 1f else .5f
            }
        }
        val soundStatus=text("",12f,muted);sound.addView(soundStatus)
        val audio=getSystemService(android.media.AudioManager::class.java)
        updates.add {
            val status=if(audio.ringerMode!=android.media.AudioManager.RINGER_MODE_NORMAL) tr("Muted by Silent / Do Not Disturb") else tr("Silent mode and Do Not Disturb silence recordings.")
            if(soundStatus.text.toString()!=status) soundStatus.text=status
        }
        val haptics=card()
        val systemTaps=feedback?.usesSystemTaps==true
        var strengthSlider:SeekBar?=null
        val returnToggle=setting(tr("Haptic return on release"),prefs.vibration>0 && prefs.returnHaptics,FeelIcon.Kind.Return) { enabled ->
            if(prefs.vibration>0 && enabled!=prefs.returnHaptics) { prefs.returnHaptics=enabled;feedback?.preview() }
        }
        fun syncHaptics() {
            val enabled=prefs.vibration>0
            returnToggle.isEnabled=enabled
            returnToggle.isChecked=enabled && prefs.returnHaptics
            strengthSlider?.let { it.isEnabled=enabled;it.alpha=if(enabled) 1f else .5f }
        }
        haptics.addView(setting(tr("Haptics"),prefs.vibration>0,FeelIcon.Kind.Haptics) { enabled ->
            enableHaptics(enabled)
            syncHaptics()
        })
        if(systemTaps) {
            val values=listOf(15,45,85)
            val weight=prefs.hapticWeight
            haptics.addView(text(tr("Haptic weight"),15f,bold=true).apply { setPadding(0,0,0,dp(8)) })
            haptics.addView(segments(listOf(tr("Light"),tr("Balanced"),tr("Firm")),values.indexOf(weight)) { index ->
                if(prefs.vibration>0) { prefs.vibration=values[index];feedback?.preview() }
                else prefs.hapticWeight=values[index]
            })
        } else strengthSlider=slider(haptics,tr("Haptic strength"),prefs.hapticStrength,1,100) {
            prefs.vibration=it;feedback?.preview()
        }
        syncHaptics()
        haptics.addView(returnToggle)
    }

    private fun sizeSettings() {
        content.setPadding(dp(20),0,dp(20),dp(16))
        val preview=previewKeyboard(this,prefs).apply {
            neovim=prefs.neovim
            background=shape(KeyboardTheme.colors(prefs).background,14)
            clipToOutline=true
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            isEnabled=false
            prediction(listOf("you","your","you're"),FloatArray(26),false)
        }
        settingsGroup().apply {
            setPadding(dp(14),dp(12),dp(14),dp(4))
            slider(this,tr("Keyboard height"),prefs.height,85,120,FeelIcon.Kind.Height) {
                prefs.height=it
                preview.requestLayout()
            }
        }
        gap(8)
        content.addView(preview,LinearLayout.LayoutParams(-1,-2))
        gap(8)
        val rows=settingsGroup()
        fun toggle(title:CharSequence,enabled:Boolean,icon:FeelIcon.Kind,changed:(Boolean)->Unit) {
            if(rows.childCount>0) settingsDivider(rows)
            rows.addView(setting(title,enabled,icon,changed).apply { minHeight=dp(48) },insetRow())
        }
        toggle(tr("Show number row"),prefs.numberRow,FeelIcon.Kind.NumberRow) {
            prefs.numberRow=it;preview.updateGeometry()
        }
        val neovim=android.text.SpannableStringBuilder("Neovim   ").apply {
            val start=length
            append("Esc  Ctrl  Tab  ← ↓ ↑ →")
            setSpan(android.text.style.ForegroundColorSpan(muted),start,length,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(android.text.style.RelativeSizeSpan(.78f),start,length,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        toggle(neovim,prefs.neovim,FeelIcon.Kind.Command) {
            prefs.neovim=it;preview.neovim=it;preview.requestLayout()
        }
        toggle(tr("Split keyboard in landscape"),prefs.splitLandscape,FeelIcon.Kind.SplitKeyboard) {
            prefs.splitLandscape=it;preview.updateGeometry()
        }
        content.addView(text(tr("Hold the top edge of the keyboard and drag to resize while typing."),13f,muted).apply {
            setPadding(dp(4),dp(12),dp(4),0)
        })
    }

    private fun insetRow()=LinearLayout.LayoutParams(-1,-2).apply { marginStart=dp(14);marginEnd=dp(14) }

    internal fun typingFeature(group:LinearLayout,title:String,checked:Boolean,icon:FeelIcon.Kind,
                               help:String,action:View?=null,changed:(Boolean)->Unit):Switch {
        if(group.childCount>0) settingsDivider(group)
        val toggle=setting(title,checked,icon,changed).apply {
            minHeight=dp(48)
            setPaddingRelative(0,dp(12),0,dp(4))
        }
        group.addView(toggle,insetRow())
        group.addView(text(help,13f,muted).apply { setPaddingRelative(dp(45),0,dp(14),dp(13)) })
        if(action!=null) group.addView(action,insetRow().apply { bottomMargin=dp(14) })
        return toggle
    }

    private fun typingSettings() {
        content.setPadding(dp(20),dp(6),dp(20),dp(16))
        fun section(title:String):LinearLayout {
            content.addView(text(title,17f,bold=true).apply {
                isAccessibilityHeading=true
                setPaddingRelative(dp(3),dp(if(content.childCount==0) 4 else 18),dp(3),dp(10))
            })
            return settingsGroup()
        }

        val keyboard=section(getString(R.string.ui_keyboard_voice))
        val swipe=prefs.currentLayout.flow
        typingFeature(keyboard,tr("Swipe to type"),swipe && prefs.flow,FeelIcon.Kind.Swipe,
            if(swipe) tr("Slide across letters to write a word.") else tr("Swipe typing is available on Latin layouts without composition.")
        ) { prefs.flow=it }.isEnabled=swipe
        typingFeature(keyboard,tr("Adaptive letter sizes"),prefs.adaptive,FeelIcon.Kind.Adapt,
            tr("Likely keys grow; letter positions stay fixed.")) { prefs.adaptive=it }

        settingsDivider(keyboard)
        keyboard.addView(text(tr("Spacebar action"),15f).apply {
            setFeelIcon(FeelIcon.Kind.Spacebar,accent);setPadding(0,dp(14),0,dp(10))
        },insetRow())
        val actions=SpacebarAction.entries
        val spacebarHelp=text(tr(prefs.spacebarAction.help),13f,muted).apply { setPadding(0,dp(8),0,dp(13)) }
        keyboard.addView(segments(actions.map { tr(it.title) },prefs.spacebarAction.ordinal) { index ->
            prefs.spacebarAction=actions[index];spacebarHelp.text=tr(actions[index].help)
        },insetRow())
        keyboard.addView(spacebarHelp,insetRow())
        typingFeature(keyboard,tr("One-tap speech"),prefs.oneTapSpeech,FeelIcon.Kind.Speech,
            tr("Tap the floating microphone to record hands-free. Pause, resume or stop when ready.")) {
            prefs.oneTapSpeech=it
            if(it && !Settings.canDrawOverlays(this)) {
                val permission=Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,android.net.Uri.parse("package:$packageName"))
                if(permission.resolveActivity(packageManager)!=null) startActivityForResult(permission,13)
            }
        }

        val prediction=section(tr("Prediction & correction"))
        typingFeature(prediction,tr("Autocorrect"),prefs.autocorrect,FeelIcon.Kind.Correct,
            tr("Correct words on space or punctuation. Backspace restores the original.")) { prefs.autocorrect=it }
        typingFeature(prediction,tr("Multi-word suggestions"),prefs.multiWord,FeelIcon.Kind.Suggestion,
            tr("Offer a short phrase that continues the text. Requires a downloaded text model.")) { prefs.multiWord=it }

        val privacy=section(getString(R.string.ui_privacy))
        screenSettings(prefs,privacy)
        val erase=button(tr("Erase learned data"),icon=FeelIcon.Kind.Trash) {
            UsageLearning.shared(this).erase()
            prefs.emojis.clear()
            Toast.makeText(this,tr("Learned data erased"),Toast.LENGTH_SHORT).show()
        }
        typingFeature(privacy,tr("Learn from typing"),prefs.learning,FeelIcon.Kind.Learn,
            tr("Learn frequent words and corrections on this device. Encrypted, never uploaded. Private fields are excluded. Turning this off erases learning."),
            erase) { prefs.learning=it }
    }
    private fun toolSettings() {
        content.setPadding(dp(20),dp(6),dp(20),dp(16))
        val modifier=tr("hold").replaceFirstChar { it.titlecase(uiLocale()) }+" ?123"
        val shortcuts=vertical().apply { visibility=if(prefs.launcher) View.VISIBLE else View.GONE }
        content.addView(text(modifier,17f,bold=true).apply { setPaddingRelative(dp(3),dp(4),0,dp(10)) })
        val tools=settingsGroup()
        for((code,name) in keyboardTools) {
            if(tools.childCount>0) settingsDivider(tools)
            val row=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
            row.addView(ToolButton(this,code,tr(name),accent) {}.apply {
                isClickable=false;isFocusable=false;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },LinearLayout.LayoutParams(dp(21),dp(44)).apply { marginEnd=dp(12) })
            val enabled=if(code=="apps") prefs.launcher else prefs.toolEnabled(code)
            val toggle=setting(tr(name),enabled) {
                if(code=="apps") {
                    prefs.launcher=it
                    shortcuts.visibility=if(it) View.VISIBLE else View.GONE
                } else prefs.enableTool(code,it)
            }
            row.addView(toggle,LinearLayout.LayoutParams(0,-2,1f))
            row.setOnClickListener { toggle.performClick() }
            row.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            tools.addView(row,insetRow())
        }
        content.addView(shortcuts)
        val options=vertical().apply { background=shape(feelSurface) }
        shortcuts.addView(text("Super",17f,bold=true).apply { setPaddingRelative(dp(3),dp(18),0,dp(10)) })
        shortcuts.addView(options)
        options.addView(setting(tr("Search apps"),prefs.toolEnabled("super_space"),FeelIcon.Kind.Search) {
            prefs.enableTool("super_space",it)
        },insetRow())
        options.addView(text(modifier+" + "+tr("Space"),13f,muted).apply { setPaddingRelative(dp(45),0,dp(14),dp(12)) })
        settingsDivider(options)
        val keys=vertical()
        fun showKeys(enabled:Boolean) {
            keys.removeAllViews()
            if(!enabled) return
            keys.addView(text(getString(R.string.ui_super_help),13f,muted).apply { setPadding(0,0,0,dp(14)) })
            val available=AppShortcut.entries.filter {
                it!=AppShortcut.Terminal || it.intent(packageManager)!=null || packageManager.getLaunchIntentForPackage(AppShortcut.oma)!=null
            }
            val columns=if(resources.configuration.screenWidthDp<350 || resources.configuration.fontScale>1.2f) 1 else 2
            for(pair in available.chunked(columns)) {
                val row=LinearLayout(this).apply { isBaselineAligned=false }
                for(app in pair) {
                    val key=if(app==AppShortcut.Terminal) "T / ↵" else app.key.uppercase()
                    val label=getString(app.label)
                    val shortcut=LinearLayout(this).apply {
                        gravity=Gravity.CENTER_VERTICAL
                        contentDescription="Super + "+(if(app==AppShortcut.Terminal) "T / "+tr("Enter") else key)+", "+label
                        val cap=text(key,13f,ink,true).apply {
                            background=shape(control,8);gravity=Gravity.CENTER
                            minWidth=dp(32);setPadding(dp(5),dp(6),dp(5),dp(6))
                        }
                        addView(cap)
                        addView(text(label,13f).apply { setPaddingRelative(dp(8),dp(5),dp(6),dp(5)) })
                    }
                    row.addView(shortcut,LinearLayout.LayoutParams(0,-1,1f))
                }
                if(pair.size<columns) row.addView(View(this),LinearLayout.LayoutParams(0,1,1f))
                keys.addView(row,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(10) })
            }
        }
        options.addView(setting(getString(R.string.ui_app_shortcuts),prefs.appShortcuts,FeelIcon.Kind.Shortcut) {
            prefs.appShortcuts=it;showKeys(it)
        },insetRow())
        options.addView(keys,insetRow())
        showKeys(prefs.appShortcuts)
    }
    internal fun setting(title:CharSequence,checked:Boolean,icon:FeelIcon.Kind?=null,changed:(Boolean)->Unit)=Switch(this).apply {
        text=title;textSize=15f;isChecked=checked;minHeight=dp(52);switchPadding=dp(10)
        setTextColor(android.content.res.ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled),intArrayOf()),intArrayOf(muted,ink)))
        if(icon!=null) {
            setFeelIcon(icon,accent)
            setPaddingRelative(0,dp(7),0,dp(7))
        }
        val states=arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf())
        thumbTintList=android.content.res.ColorStateList(states,intArrayOf(accent,muted))
        trackTintList=android.content.res.ColorStateList(states,intArrayOf(KeyboardTheme.blend(surface,accent,.4f),control))
        setOnCheckedChangeListener { _,value -> changed(value) }
    }
    private fun selectSwitch(profile:Switches.Profile) {
        prefs.switchId=profile.id;prefs.soundEnabled=true
        if(page=="feel") feedback?.preview(profile.id)
        refresh()
    }
    internal fun segments(labels:List<String>,selected:Int,changed:(Int)->Unit):LinearLayout {
        val row=LinearLayout(this).apply { background=shape(control,22);setPadding(dp(3),dp(3),dp(3),dp(3)) }
        val ripple=android.content.res.ColorStateList.valueOf(KeyboardTheme.blend(control,accent,.3f))
        fun select(index:Int) {
            for(i in labels.indices) (row.getChildAt(i) as TextView).apply {
                isSelected=i==index
                setTextColor(if(isSelected) ink else muted)
                background=RippleDrawable(ripple,shape(if(isSelected) bg else Color.TRANSPARENT,18,if(isSelected) accent else 0),shape(Color.WHITE,18))
            }
        }
        for((i,label) in labels.withIndex()) row.addView(text(label,13f,bold=true).apply {
            gravity=Gravity.CENTER;minHeight=dp(44);setPadding(dp(5),dp(6),dp(5),dp(6));isFocusable=true
            setOnClickListener { select(i);changed(i) }
        },LinearLayout.LayoutParams(0,-2,1f))
        select(selected)
        return row
    }
    private fun slider(row:LinearLayout, title: String, initial: Int, min: Int, max: Int, icon:FeelIcon.Kind?=null, changed: (Int) -> Unit):SeekBar {
        val number=java.text.NumberFormat.getPercentInstance(resources.configuration.locales[0])
        val value=text(number.format(initial/100.0),13f,muted,true)
        row.addView(LinearLayout(this).apply {
            gravity=Gravity.CENTER_VERTICAL
            val heading=text(title,15f,bold=true).apply { if(icon!=null) setFeelIcon(icon,accent) }
            addView(heading,LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd=dp(12) })
            addView(value)
        })
        val bar=SeekBar(this).apply {
            contentDescription=title
            this.min=min;this.max=max
            progressDrawable=LayerDrawable(arrayOf(shape(control,2),ClipDrawable(shape(accent,2),Gravity.START,ClipDrawable.HORIZONTAL))).apply {
                setId(0,android.R.id.background);setId(1,android.R.id.progress)
                for(i in 0..1) { setLayerHeight(i,dp(4));setLayerGravity(i,Gravity.FILL_HORIZONTAL or Gravity.CENTER_VERTICAL) }
            }
            thumb=shape(ink,8).apply { setSize(dp(24),dp(14)) }
            progressTintList=null;thumbTintList=null;splitTrack=false
            setPaddingRelative(dp(12),0,dp(12),0);progress=initial
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, user: Boolean) {
                    value.text=number.format(progress/100.0)
                    if(user && bar.isEnabled) changed(progress)
                }
                override fun onStartTrackingTouch(bar: SeekBar) { }
                override fun onStopTrackingTouch(bar: SeekBar) { }
            })
        }
        row.addView(bar,LinearLayout.LayoutParams(-1,dp(44)))
        return bar
    }
    private fun models(scroll:ScrollView,suggestion:String?) {
        content.setPadding(dp(20),dp(6),dp(20),dp(16))
        content.clipToPadding=false
        val automatic=settingsGroup().apply { setPadding(dp(16),dp(12),dp(16),dp(16)) }
        val language=button("") {
            startActivityForResult(Intent(this,LanguageActivity::class.java).putExtra("select",true),12)
        }.apply {
            textSize=13f;contentDescription=tr("Automatic model language");isFocusable=true
            minHeight=dp(44);maxWidth=dp(154);compoundDrawablePadding=dp(6)
            setPadding(dp(10),dp(6),dp(10),dp(6))
            setCompoundDrawablesRelativeWithIntrinsicBounds(null,null,FeelIcon(FeelIcon.Kind.Down,dp(14),muted),null)
        }
        automatic.addView(LinearLayout(this).apply {
            gravity=Gravity.CENTER_VERTICAL
            addView(text(tr("Automatic"),20f,bold=true),LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd=dp(6) })
            addView(language)
        })
        automatic.addView(text(tr("Chooses text and speech models for your language."),13f,muted).apply { setPadding(0,dp(4),0,dp(4)) })
        val recommendation=text("",13f,ink)
        automatic.addView(recommendation)
        val progress=DownloadProgress(this,accent,ink,13f,compact=true)
        automatic.addView(progress)
        var suggested:Models.Model?=null
        val autoButton=button(tr("Use automatic")) {
            val model=suggested
            if(model!=null && Models.downloading(this,model)) Downloads.cancel(this,"model:${model.id}")
            else {
                prefs.model="auto"
                if(model!=null) Models.download(applicationContext,model) { }
            }
            refresh()
        }
        automatic.addView(autoButton,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(8) })
        updates.add {
            val current=ModelLanguages.selected(this,prefs)
            val pair=Models.recommended(current)
            val predictor=Models.text.first { it.id==pair.first }
            recommendation.text=tr("Suggested")+" · "+predictor.title+" + "+pair.second?.let { Models.voice(it).title }.orEmpty()
            val installed=Models.text.any { Models.ready(this,it) } ||
                Models.voices.any { current.supportsVoice(it.id) && Models.usable(this,it,current) }
            val model=if(installed) null else predictor
            suggested=model
            val download=model?.let { Models.downloadState(this,it) }?.takeIf { it.active }
            progress.visibility=if(model==null) View.GONE else View.VISIBLE
            if(model!=null) progress.update(download,model.title+" · "+tr("text model")+" · "+Models.downloadSize(this,model))
            val selected=installed && prefs.model=="auto"
            val label=when {
                download!=null -> tr("Cancel download")
                model!=null -> tr("Download suggested model")
                selected -> tr("Selected")
                else -> tr("Use automatic")
            }
            autoButton.contentDescription=if(installed) tr("Select automatic model") else label
            autoButton.isEnabled=model==null || !Models.deleting(model)
            modelAction(autoButton,label,selected,primary=!selected && download==null,downloadIcon=model!=null && download==null)
            if(language.tag!=current) {
                language.tag=current
                val name=tr(current.name)
                language.text=getString(R.string.flag_label,current.flag(),name)
                if(Build.VERSION.SDK_INT>=30) language.stateDescription=name
            }
        }
        content.addView(text(tr("Model downloads send your IP address to Hugging Face or GitHub. Typing and audio stay on your device."),12f,muted)
            .apply { setPadding(dp(4),dp(10),dp(4),0) })

        fun heading(title:String,icon:FeelIcon.Kind) {
            gap(18)
            content.addView(text(tr(title),19f,bold=true).apply { setFeelIcon(icon,accent) })
            gap(8)
        }
        fun guide(box:View,missing:()->Boolean) {
            scroll.addOnLayoutChangeListener { _,_,_,_,_,_,oldTop,_,oldBottom ->
                if(oldTop==oldBottom) {
                    scroll.scrollTo(0,box.top-dp(16))
                    if(missing()) pulseModel(box)
                }
            }
        }
        heading("Prediction",FeelIcon.Kind.Suggestion)
        for(model in Models.text) {
            val box=modelCard(model)
            if(suggestion==model.id) guide(box) { !Models.ready(this,model) }
        }
        heading("Speak",FeelIcon.Kind.Speech)
        val target=if(suggestion=="speech") Models.recommended(ModelLanguages.dictationLanguage(this,prefs)).second else null
        for(model in Models.voices) {
            val box=modelCard(model,true,target)
            if(model.id==target || suggestion==model.id) guide(box) { !Models.usable(this,model,ModelLanguages.dictationLanguage(this,prefs)) && !Models.downloading(this,model) }
        }
        gap(8)
        val microphone=button(tr("Allow microphone")) {
            if(microphoneAllowed()) startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:$packageName")))
            else permission()
        }.apply { isFocusable=true }
        content.addView(microphone,LinearLayout.LayoutParams(-1,-2))
        updates.add {
            val allowed=microphoneAllowed()
            if(microphone.tag!=allowed) {
                microphone.tag=allowed;microphone.isSelected=allowed
                microphone.text=tr(if(allowed) "Microphone is allowed" else "Allow microphone")
                val primary=!allowed && suggestion!="translate"
                microphone.background=shape(if(primary) accent else feelSurface,15)
                val color=if(primary) KeyboardTheme.ink(accent) else ink
                microphone.setTextColor(color);microphone.setFeelIcon(FeelIcon.Kind.Speech,color)
            }
        }
        heading("Translate",FeelIcon.Kind.Globe)
        val translate=translationCard(suggestion=="translate")
        if(suggestion=="translate") guide(translate) {
            !Downloads.deleting(TinyTranslate.key) && Downloads.state(this,TinyTranslate.key)?.active!=true &&
                TinyTranslate.files(this,Translation.initial(this,prefs))==null
        }
        gap(12)
        val links=settingsGroup()
        settingsRow(links,tr("Supported languages"),FeelIcon.Kind.Globe) { startActivity(Intent(this,LanguageActivity::class.java)) }
        settingsRow(links,tr("Statistics for nerds"),FeelIcon.Kind.Statistics) { show("statistics") }
        settingsRow(links,tr("Models & inference credits"),FeelIcon.Kind.Learn) { startActivity(Intent(this,CreditsActivity::class.java)) }
        settingsRow(links,tr("Privacy policy"),FeelIcon.Kind.Shield) { startActivity(Intent(this,PrivacyActivity::class.java)) }
    }
    private fun statistics() {
        content.setPadding(dp(20),dp(6),dp(20),dp(20))
        val history=TypingStats.shared(this)
        val stats=history.snapshot()
        val numbers=NumberFormat.getIntegerInstance(uiLocale())
        val decimals=NumberFormat.getNumberInstance(uiLocale()).apply { minimumFractionDigits=1;maximumFractionDigits=1 }
        val language=ModelLanguages.dictationLanguage(this,prefs)
        val speech=Models.selectedVoice(this,prefs,language)
        val dictation=microphoneAllowed() && Models.usable(this,speech,language)
        val recording=history.enabled
        val dataInk=if(recording) ink else KeyboardTheme.blend(muted,ink,.18f)
        val highlight=if(recording) accent else muted
        val track=if(prefs.appLight) surface else control
        val tint=if(recording && prefs.appLight) Color.rgb(193,67,0) else highlight
        val record=setting(getString(R.string.ui_record_statistics),recording,FeelIcon.Kind.Statistics) {
            history.enabled=it
            show("statistics")
        }
        if(!recording) record.compoundDrawablesRelative[0]?.setTint(muted)
        settingsGroup().apply {
            addView(record,insetRow())
            addView(text(tr("These statistics stay on this device."),12f,muted).apply {
                setPaddingRelative(dp(45),0,dp(14),dp(12))
            })
        }
        gap(12)
        val milestones=Milestones(this,stats.characters,highlight,track,muted)
        val totals=settingsGroup().apply { setPadding(dp(14),dp(14),dp(14),dp(8)) }
        totals.addView(text(tr("Characters saved"),15f,dataInk,true))
        totals.addView(LinearLayout(this).apply {
            gravity=Gravity.CENTER_VERTICAL
            addView(text(numbers.format(stats.characters),32f,dataInk,true),LinearLayout.LayoutParams(0,-2,1f))
            addView(text(getString(R.string.ui_next_goal,numbers.format(milestones.next)),13f,tint,true).apply {
                maxWidth=dp(126);gravity=Gravity.END
            })
        })
        totals.addView(milestones,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(10);bottomMargin=dp(12) })
        totals.addView(View(this).apply { setBackgroundColor(track) },LinearLayout.LayoutParams(-1,dp(1)).apply { bottomMargin=dp(4) })
        fun metric(title:String,value:Long?,icon:FeelIcon.Kind) {
            totals.addView(LinearLayout(this).apply {
                gravity=Gravity.CENTER_VERTICAL;minimumHeight=dp(40)
                addView(text(tr(title),14f,dataInk).apply { setFeelIcon(icon,if(value==null) muted else highlight) },
                    LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd=dp(8) })
                addView(if(value==null) text("N/A",14f,muted) else text(numbers.format(value),19f,dataInk,true))
            })
        }
        metric("Suggestions accepted",stats.suggestions,FeelIcon.Kind.Suggestion)
        metric("Autocorrections applied",stats.corrections.takeIf { prefs.autocorrect },FeelIcon.Kind.Correct)
        metric("Dictations inserted",stats.dictations.takeIf { dictation },FeelIcon.Kind.Speech)

        history.bestSpeed()?.let { best ->
            gap(12)
            val box=settingsGroup().apply { setPadding(dp(14),dp(14),dp(14),dp(14)) }
            val language=java.util.Locale.forLanguageTag(best.getString("language")).getDisplayLanguage(uiLocale())
            val accuracy=NumberFormat.getPercentInstance(uiLocale()).apply { maximumFractionDigits=1 }
            box.addView(text(getString(R.string.ui_best_speed),15f,dataInk,true).apply { setFeelIcon(FeelIcon.Kind.Trophy,highlight) })
            box.addView(text(decimals.format(best.getDouble("wpm"))+" WPM",28f,tint,true))
            box.addView(text(language+"  ·  "+accuracy.format(best.getDouble("accuracy")/100)+"  ·  "+
                tr("%1\$s points · %2\$s best combo",numbers.format(best.getInt("score")),numbers.format(best.getInt("combo"))),13f,muted))
        }

        fun timings(title:String,available:List<Models.Model>,empty:String,note:String,enabled:Boolean=true) {
            gap(18)
            content.addView(LinearLayout(this).apply {
                gravity=Gravity.CENTER_VERTICAL
                addView(text(tr(title),19f,dataInk,true),LinearLayout.LayoutParams(0,-2,1f))
                if(!enabled) addView(text("N/A",14f,muted))
            })
            if(!enabled) return
            gap(8)
            val group=settingsGroup().apply { setPadding(dp(14),dp(12),dp(14),dp(12)) }
            val models=available.filter { it.id in stats.models }
            if(models.isEmpty()) {
                group.addView(text(tr(empty),13f,muted))
                return
            }
            // All models in a section share the same scale. Voice times are per second of audio.
            val maximum=models.maxOf { stats.models.getValue(it.id).p95Ms }
            fun bar(label:String,ms:Double,color:Int) {
                group.addView(LinearLayout(this).apply {
                    gravity=Gravity.CENTER_VERTICAL;setPadding(0,dp(8),0,dp(4))
                    addView(text(tr(label),12f,muted),LinearLayout.LayoutParams(0,-2,1f))
                    addView(text(tr("%1\$s ms",decimals.format(ms)),13f,dataInk,true))
                })
                val fill=ClipDrawable(shape(color,4),Gravity.START,ClipDrawable.HORIZONTAL).apply {
                    level=(ms/maximum*10000).toInt()
                }
                group.addView(View(this).apply { background=LayerDrawable(arrayOf(shape(track,4),fill)) },LinearLayout.LayoutParams(-1,dp(6)))
            }
            for(model in models) {
                val timing=stats.models.getValue(model.id)
                val header=LinearLayout(this).apply {
                    gravity=Gravity.CENTER_VERTICAL
                    addView(ModelCredits.logo(this@MainActivity,model.id).apply {
                        if(!recording) setColorFilter(muted)
                        importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    },LinearLayout.LayoutParams(dp(23),dp(23)).apply { marginEnd=dp(9) })
                    addView(text(model.title,15f,dataInk,true),LinearLayout.LayoutParams(0,-2,1f))
                    addView(text(tr("Samples")+" · "+numbers.format(timing.count),12f,muted).apply {
                        maxWidth=dp(120);gravity=Gravity.END
                    })
                }
                group.addView(header,LinearLayout.LayoutParams(-1,-2).apply { if(group.childCount>0) topMargin=dp(20) })
                bar("Median",timing.medianMs,highlight)
                bar("95th percentile",timing.p95Ms,when {
                    !recording -> KeyboardTheme.blend(track,muted,.65f)
                    prefs.appLight -> 0xff386bb8.toInt()
                    else -> 0xff85a7f7.toInt()
                })
            }
            group.addView(text(tr(note),12f,muted).apply { setPadding(0,dp(14),0,0) })
        }
        timings("Autocomplete speed",Models.text,"Model timings appear after you type with a downloaded text model.",
            "Recent generation times vary with what you type. Loading and cached results are excluded.")
        timings("Dictation speed",Models.voices,"Speech timings appear after you dictate with a downloaded speech model.",
            "Processing times are per second of recorded audio. Model loading is excluded.",dictation)
        gap(18)
        val reset=getString(R.string.ui_reset_statistics)
        content.addView(button(reset,icon=FeelIcon.Kind.Reset) {
            val sheet=EditorSheet(this,prefs,reset)
            sheet.confirm(getString(R.string.ui_delete),message=getString(R.string.ui_reset_statistics_message)) {
                history.reset();show("statistics")
            }
        }.apply {
            background=shape(feelSurface,15)
            setTextColor(if(recording) tint else ink)
            if(!recording) compoundDrawablesRelative[0]?.setTint(muted)
        })
    }
    private fun modelAction(action:TextView,label:String,selected:Boolean,primary:Boolean,downloadIcon:Boolean=false) {
        if(action.tag==primary && action.isSelected==selected && action.text.toString()==label) return
        action.tag=primary;action.isSelected=selected;action.text=label
        if(Build.VERSION.SDK_INT>=30) action.stateDescription=label
        val tint=if(prefs.appLight) Color.rgb(193,67,0) else accent
        val color=when { selected -> tint;primary -> KeyboardTheme.ink(accent);else -> ink }
        val fill=when { selected -> KeyboardTheme.blend(feelSurface,accent,.08f);primary -> accent;else -> if(prefs.appLight) surface else control }
        action.background=shape(fill,13,if(selected) accent else 0)
        action.setTextColor(color)
        val icon=if(downloadIcon) FeelIcon(FeelIcon.Kind.Download,dp(17),color) else null
        action.setCompoundDrawablesRelativeWithIntrinsicBounds(icon,null,null,null)
    }
    private fun pulseModel(box:View) {
        if(!ValueAnimator.areAnimatorsEnabled()) return
        val normal=box.background
        val base=feelSurface;val color=accent
        val glow=shape(base)
        box.background=glow;box.isActivated=true
        val pulse=ValueAnimator.ofFloat(0f,1f).apply {
            duration=500;repeatMode=ValueAnimator.REVERSE;repeatCount=5
            addUpdateListener {
                val amount=it.animatedFraction
                glow.setColor(KeyboardTheme.blend(base,color,.20f*amount))
                glow.setStroke(dp(2),KeyboardTheme.blend(base,color,amount))
                box.scaleX=1f+.016f*amount;box.scaleY=box.scaleX
            }
            addListener(object:AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation:Animator) {
                    box.background=normal;box.isActivated=false
                    box.scaleX=1f;box.scaleY=1f;modelPulse=null
                }
            })
        }
        modelPulse=pulse;pulse.start()
    }
    private fun tinyLanguages(languages:List<ModelLanguages.Language>,translate:Boolean=false,deleting:Boolean=false) {
        fun id(language:ModelLanguages.Language)=if(translate) language.name else language.base
        val removable=if(translate) TinyTranslate.removable(this) else TinyAsr.removable(this)
        val enabled:MutableSet<String>
        val local:Set<String>
        if(deleting) {
            enabled=mutableSetOf()
            local=removable
        } else if(translate) {
            val pair=Translation.initial(this,prefs)
            local=TinyTranslate.local(this)
            enabled=local.toMutableSet()
            // After deleting half of the only pair, let the user pick its replacement.
            if(local.size!=1) enabled.addAll(listOf(pair.from,pair.target))
        } else {
            enabled=prefs.tinyLanguages.ifEmpty { TinyAsr.initial(this,prefs) }.toMutableSet()
            local=TinyAsr.files.filter { it.installed(this) }.flatMap { it.languages }.toSet()
        }
        val count=text("",13f,muted)
        val download=text("",13f,muted)
        val status=LinearLayout(this).apply {
            gravity=Gravity.CENTER_VERTICAL
            addView(count,LinearLayout.LayoutParams(0,-2,1f))
            addView(download)
            setPadding(0,0,0,dp(6))
        }
        val title=if(translate) "TinyTranslate" else "TinyASR"
        val sheet=EditorSheet(this,prefs,title+" · "+tr(if(deleting) "Delete" else "Languages"),status)
        val red=if(prefs.appLight) 0xffb3261e.toInt() else 0xfff05c5e.toInt()
        if(!deleting && removable.isNotEmpty()) status.addView(text(tr("Delete"),14f,red,true).apply {
            gravity=Gravity.CENTER;minHeight=dp(48);isFocusable=true
            setFeelIcon(FeelIcon.Kind.Trash,red);compoundDrawablePadding=dp(6)
            setPaddingRelative(dp(12),0,dp(4),0)
            setOnClickListener {
                sheet.dismiss()
                tinyLanguages(languages.filter { id(it) in removable },translate,deleting=true)
            }
        })
        sheet.action(tr("Cancel")) { sheet.dismiss() }
        val apply=sheet.action("",true) {
            sheet.dismiss()
            if(deleting) {
                fun done(success:Boolean) {
                    if(isFinishing || isDestroyed) return
                    if(!success) Toast.makeText(this,tr("Please retry"),Toast.LENGTH_SHORT).show()
                    refresh()
                }
                if(translate) TinyTranslate.delete(applicationContext,enabled,::done)
                else TinyAsr.remove(applicationContext,enabled,::done)
            } else if(translate) TinyTranslate.download(applicationContext,enabled.toList())
            else TinyAsr.enable(applicationContext,enabled.toList())
            refresh()
        }
        val color=if(deleting) red else sheet.accent
        if(deleting) {
            apply.text=tr("Delete")
            apply.background=sheet.shape(red)
            apply.setTextColor(KeyboardTheme.ink(red))
        }
        fun update() {
            count.text=tr("Selected")+"  "+enabled.size+" / "+languages.size
            apply.isEnabled=enabled.size >= (if(translate && !deleting) 2 else 1)
            apply.alpha=if(apply.isEnabled) 1f else .45f
            if(deleting) return
            val size=when {
                !apply.isEnabled -> ""
                translate -> TinyTranslate.size(this,enabled.toList())
                else -> TinyAsr.downloadSize(this,enabled.toList())
            }
            download.text=size
            apply.text=tr(if(apply.isEnabled && size.isEmpty()) "Save" else "Download")
        }
        val config=resources.configuration
        val columns=((config.screenWidthDp-56)/(98*config.fontScale)).toInt().coerceIn(1,6)
        val collator=java.text.Collator.getInstance(uiLocale())
        val sorted=languages.sortedWith(compareBy<ModelLanguages.Language> { id(it) !in enabled }
            .thenComparator { a,b -> collator.compare(tr(a.name),tr(b.name)) })
        for(group in sorted.chunked(columns)) {
            val row=LinearLayout(this)
            for(i in 0 until columns) {
                val language=group.getOrNull(i)
                val cell=if(language==null) View(this) else FrameLayout(this).apply {
                    val code=id(language)
                    val flag=language.flag()
                    val label=SpannableString(flag+"\n"+tr(language.name)).apply {
                        setSpan(RelativeSizeSpan(1.7f),0,flag.length,0)
                    }
                    val marker=ImageView(context)
                    val toggle=ToggleButton(context).apply {
                        textOn=label;textOff=label;text=label;isAllCaps=false
                        contentDescription=tr(language.name)
                        gravity=Gravity.CENTER;textSize=13f;setTextColor(sheet.ink)
                        minWidth=0;minHeight=dp(70);isSoundEffectsEnabled=false
                        stateListAnimator=null;elevation=0f
                        setPadding(dp(4),dp(8),dp(4),dp(8))
                        setLineSpacing(dp(2).toFloat(),1f)
                        isChecked=code in enabled
                    }
                    addView(toggle,FrameLayout.LayoutParams(-1,-1))
                    addView(marker,FrameLayout.LayoutParams(dp(16),dp(16),Gravity.TOP or Gravity.END).apply {
                        topMargin=dp(6);marginEnd=dp(6)
                    })
                    fun paintSelection(checked:Boolean) {
                        val fill=if(checked) KeyboardTheme.blend(sheet.surface,color,.12f) else sheet.surface
                        toggle.background=shape(fill,14,if(checked) color else 0)
                        marker.background=if(checked) shape(color,8) else null
                        marker.setImageDrawable(when {
                            checked -> FeelIcon(FeelIcon.Kind.Check,dp(14),KeyboardTheme.ink(color),2.5f)
                            code !in local -> FeelIcon(FeelIcon.Kind.Download,dp(14),sheet.muted)
                            else -> null
                        })
                    }
                    paintSelection(toggle.isChecked)
                    toggle.setOnCheckedChangeListener { _,checked ->
                        if(checked) enabled.add(code) else enabled.remove(code)
                        paintSelection(checked)
                        update()
                    }
                }
                row.addView(cell,LinearLayout.LayoutParams(0,-1,1f).apply { if(i>0) marginStart=dp(8) })
            }
            sheet.body.addView(row,LinearLayout.LayoutParams(-1,-2).apply { if(sheet.body.childCount>0) topMargin=dp(8) })
        }
        update()
        sheet.show()
    }
    private fun modelHeader(box:LinearLayout,id:String,title:String,subtitle:TextView,action:TextView,details:LinearLayout):View {
        val arrow=ImageView(this).apply { setImageDrawable(FeelIcon(FeelIcon.Kind.Down,dp(15),muted)) }
        val summary=LinearLayout(this).apply {
            gravity=Gravity.CENTER_VERTICAL;isFocusable=true;minimumHeight=dp(50)
            contentDescription=title+" · "+subtitle.text
            addView(ModelCredits.logo(this@MainActivity,id),LinearLayout.LayoutParams(dp(31),dp(31)).apply { marginEnd=dp(10) })
            addView(vertical().apply {
                addView(LinearLayout(this@MainActivity).apply {
                    gravity=Gravity.CENTER_VERTICAL
                    addView(text(title,16f,bold=true),LinearLayout.LayoutParams(-2,-2,1f))
                    addView(arrow,LinearLayout.LayoutParams(dp(15),dp(15)).apply { marginStart=dp(4) })
                },LinearLayout.LayoutParams(-2,-2))
                addView(subtitle)
            },LinearLayout.LayoutParams(0,-2,1f))
        }
        val header=LinearLayout(this).apply {
            gravity=Gravity.CENTER_VERTICAL
            addView(summary,LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd=dp(8) })
            addView(action)
        }
        box.addView(header)
        box.addView(details)
        summary.setOnClickListener {
            val expand=details.visibility==View.GONE
            details.visibility=if(expand) View.VISIBLE else View.GONE
            arrow.rotation=if(expand) 180f else 0f
            refresh()
        }
        return summary
    }
    private fun translationCard(guided:Boolean):LinearLayout {
        val box=settingsGroup().apply { setPadding(dp(12),dp(10),dp(12),dp(10)) }
        val languages=ModelLanguages.all(this)
        val detail=text(tr("%1\$s languages",languages.size),12f,muted).apply { setPadding(0,dp(3),0,0) }
        val progress=DownloadProgress(this,accent,muted,compact=true)
        val key=TinyTranslate.key
        val action=button(tr("Download")) {
            if(Downloads.state(this,key)?.active==true) Downloads.cancel(this,key)
            else tinyLanguages(languages,translate=true)
            refresh()
        }.apply {
            minHeight=dp(48);minWidth=dp(84);maxWidth=dp(124);textSize=13f
            setPadding(dp(9),dp(8),dp(9),dp(8))
        }
        val red=if(prefs.appLight) 0xffb3261e.toInt() else accent
        val remove=text(tr("Delete"),14f,red,true).apply {
            setFeelIcon(FeelIcon.Kind.Trash,red);compoundDrawablePadding=dp(6)
            gravity=Gravity.CENTER;minHeight=dp(48);isFocusable=true
            setPadding(dp(8),0,dp(8),0)
            contentDescription=tr("Delete %1\$s?","TinyTranslate")
            setOnClickListener {
                val sheet=EditorSheet(this@MainActivity,prefs,contentDescription.toString())
                sheet.confirm(tr("Delete"),message="TinyTranslate · "+tr("Languages")) {
                    TinyTranslate.delete(applicationContext) { success ->
                        if(!success) Toast.makeText(context,tr("Please retry"),Toast.LENGTH_SHORT).show()
                        refresh()
                    }
                    refresh()
                }
            }
        }
        val details=vertical().apply {
            visibility=View.GONE
            addView(modelLanguageFlags(languages).apply { setPadding(0,dp(10),0,dp(10)) })
            addView(View(this@MainActivity).apply { setBackgroundColor(if(prefs.appLight) surface else control) },-1,dp(1))
            addView(LinearLayout(this@MainActivity).apply {
                gravity=Gravity.CENTER_VERTICAL;minimumHeight=dp(40)
                addView(text("GitHub",13f,muted),LinearLayout.LayoutParams(0,-2,1f))
                addView(remove)
            })
        }
        modelHeader(box,"tinytranslate","TinyTranslate",detail,action,details)
        box.addView(progress)
        updates.add {
            val state=Downloads.state(this,key)
            val active=state?.active==true
            val pair=Translation.initial(this,prefs)
            val ready=TinyTranslate.files(this,pair)!=null
            if(box.isActivated && (active || ready || Downloads.deleting(key))) modelPulse?.cancel()
            action.isEnabled=!Downloads.deleting(key)
            modelAction(action,when {
                active -> tr("Cancel download")
                ready -> tr("Languages")
                else -> tr("Download")
            },ready && !active,primary=guided && !active && action.isEnabled)
            progress.visibility=if(active || !ready) View.VISIBLE else View.GONE
            if(progress.visibility==View.VISIBLE) {
                val idle=!active && state?.message?.startsWith("Download failed")!=true
                progress.setPaddingRelative(if(idle) dp(41) else 0,0,0,0)
                val size=if(idle) TinyTranslate.size(this,pair) else ""
                progress.update(if(idle) null else state,"$size · GitHub")
            }
            remove.visibility=if(!active && TinyTranslate.directory(this).isDirectory) View.VISIBLE else View.GONE
            remove.isEnabled=!Downloads.deleting(key)
        }
        return box
    }
    private fun modelCard(model:Models.Model,voice:Boolean=false,target:String?=null):LinearLayout {
        val box=settingsGroup().apply { setPadding(dp(12),dp(10),dp(12),dp(10)) }
        gap(8)
        val languages=ModelLanguages.forModel(this,model.id)
        val tiny=model==Models.tiny
        var previous=Models.previous(this,model)
        fun language()=if(target!=null) ModelLanguages.dictationLanguage(this,prefs) else ModelLanguages.selected(this,prefs)
        fun available()=Models.usable(this,model,language())
        var initial=emptyList<String>()
        val count=tr("%1\$s languages",languages.size)
        val info=if(tiny) "" else Models.downloadSize(this,model)+" · "+count
        val subtitle=text(info,12f,muted).apply { setPadding(0,dp(3),0,0) }
        val action=button(tr("Download")) {
            if(Models.downloading(this,model)) Downloads.cancel(this,"model:${model.id}")
            else if(tiny && !available()) {
                if(initial.isEmpty()) tinyLanguages(languages)
                else {
                    TinyAsr.enable(applicationContext,initial) {}
                    if(available()) Models.select(this,prefs,model.id,true)
                }
            }
            else if(Models.ready(this,model)) {
                val selected=if(voice) Models.selectedVoice(this,prefs,language()) else Models.selectedText(this,prefs)
                if(selected.id!=model.id) Models.select(this,prefs,model.id,voice)
            }
            else Models.download(applicationContext,model) { }
            refresh()
        }.apply {
            contentDescription=tr("Model action: %1\$s",model.id);isFocusable=true
            minHeight=dp(48);minWidth=dp(84);maxWidth=dp(124);textSize=13f
            setPadding(dp(9),dp(8),dp(9),dp(8))
        }
        val details=vertical().apply {
            visibility=View.GONE
            addView(text(tr(model.detail),12f,muted).apply { setPadding(0,dp(8),0,dp(8)) })
            addView(modelLanguageFlags(languages))
            addView(text(languages.joinToString(", ") { tr(it.name) },12f,muted).apply {
                setPadding(0,dp(6),0,dp(6))
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            })
            if(model.id=="gemma") addView(ModelCredits.gemmaTerms(this@MainActivity,prefs,if(prefs.appLight) Color.rgb(193,67,0) else accent))
        }
        val summary=modelHeader(box,model.id,model.title,subtitle,action,details)
        val red=if(prefs.appLight) 0xffb3261e.toInt() else 0xfff05c5e.toInt()
        val delete=ImageButton(this).apply {
            setImageDrawable(FeelIcon(FeelIcon.Kind.Trash,dp(18),red))
            background=shape(control,12)
            contentDescription=tr("Delete %1\$s?",model.title)
            isSoundEffectsEnabled=false
            visibility=View.GONE
            setOnClickListener {
                val retired=tag is Models.Replacement
                val sheet=EditorSheet(this@MainActivity,prefs,contentDescription.toString())
                sheet.action(tr("Cancel")) { sheet.dismiss() }
                sheet.action(tr("Delete"),true) {
                    sheet.dismiss()
                    fun completed(success:Boolean) {
                        if(success) previous=null
                        if(!isFinishing && !isDestroyed) {
                            if(!success) Toast.makeText(this@MainActivity,tr("Please retry"),Toast.LENGTH_SHORT).show()
                            refresh()
                        }
                    }
                    if(retired) Models.discardPrevious(applicationContext,model,::completed)
                    else Models.delete(applicationContext,model,::completed)
                    refresh()
                }.apply { background=sheet.shape(red);setTextColor(KeyboardTheme.ink(red)) }
                sheet.show()
            }
        }
        val progress=DownloadProgress(this,accent,muted,compact=true)
        val status=LinearLayout(this).apply {
            gravity=Gravity.CENTER_VERTICAL
            addView(progress,LinearLayout.LayoutParams(0,-2,1f))
            addView(delete,LinearLayout.LayoutParams(dp(48),dp(48)).apply { marginStart=dp(8) })
        }
        box.addView(status)
        val manage=if(tiny) text(tr("Manage languages"),14f).apply {
            gravity=Gravity.CENTER_VERTICAL;minHeight=dp(48);isFocusable=true
            compoundDrawablePadding=dp(10)
            val next=FeelIcon(FeelIcon.Kind.Next,dp(17),muted).apply { isAutoMirrored=true }
            setCompoundDrawablesRelativeWithIntrinsicBounds(FeelIcon(FeelIcon.Kind.Globe,dp(20),accent),null,next,null)
            setPaddingRelative(dp(5),dp(6),dp(3),dp(6))
            background=RippleDrawable(android.content.res.ColorStateList.valueOf(control),null,shape(Color.WHITE,12))
            setOnClickListener { tinyLanguages(languages) }
        } else null
        val divider=if(manage!=null) View(this).apply { setBackgroundColor(if(prefs.appLight) surface else control) } else null
        if(manage!=null) {
            box.addView(divider,LinearLayout.LayoutParams(-1,dp(1)).apply { topMargin=dp(8) })
            box.addView(manage,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=-dp(6) })
        }
        updates.add {
            val ready=available()
            val state=Models.downloadState(this,model)?.takeIf { it.active || !ready || tiny && it.message.startsWith("Download failed") }
            val active=state?.active==true
            if(box.isActivated && (active || ready)) modelPulse?.cancel()
            if(tiny && !ready) initial=when {
                active -> prefs.tinyRequest
                !language().supportsVoice(model.id) -> emptyList()
                else -> TinyAsr.initial(this,prefs,language())
            }
            val size=if(tiny && !ready) TinyAsr.downloadSize(this,initial) else ""
            val cached=tiny && !ready && initial.isNotEmpty() && size.isEmpty()
            val installed=ready || tiny && TinyAsr.files.any { it.installed(this) }
            if(manage!=null) {
                val codes=if(ready || cached && prefs.tinyLanguages.isNotEmpty()) prefs.tinyLanguages else initial
                val names=when {
                    codes.isEmpty() -> count
                    codes.size>4 -> tr("%1\$s languages",codes.size)
                    else -> codes.joinToString(", ").uppercase()
                }
                val detail=size.ifEmpty { "CPU" }+" · "+names
                if(subtitle.text!=detail) {
                    subtitle.text=detail
                    summary.contentDescription=model.title+" · "+detail
                }
                manage.visibility=if(ready || !active && initial.isNotEmpty() && TinyAsr.installed(this)) View.VISIBLE else View.GONE
                divider?.visibility=manage.visibility
                manage.isEnabled=!active && !Models.deleting(model)
            }
            val old=previous?.takeUnless { ready || Models.deleting(model) }
            delete.tag=old
            delete.contentDescription=tr("Delete %1\$s?",old?.previous ?: model.title)
            delete.visibility=if((installed || old!=null) && !active) View.VISIBLE else View.GONE
            val language=if(voice) language() else null
            val supported=language==null || language.supportsVoice(model.id)
            action.isEnabled=!Models.deleting(model) && (active || tiny || !ready || supported)
            val selected=ready && (if(language!=null) Models.selectedVoice(this,prefs,language) else Models.selectedText(this,prefs)).id==model.id
            val label=when {
                active -> tr("Cancel download")
                tiny && !ready && initial.isEmpty() -> tr("Languages")
                cached -> tr("Use model")
                !ready -> tr("Download")
                !supported -> tr("Not listed")
                !selected -> tr("Use model")
                else -> tr("Selected")
            }
            modelAction(action,label,selected && !active,primary=false)
            val pair=Models.recommended(language ?: ModelLanguages.selected(this,prefs))
            val suggested=model.id==if(voice) pair.second else pair.first
            val show=details.visibility==View.VISIBLE || state!=null || suggested && !selected || old!=null
            status.visibility=if(show) View.VISIBLE else View.GONE
            if(show) progress.update(state,when {
                selected && prefs.model=="auto" -> tr("Selected automatically")
                old!=null -> old.previous+" → "+model.title+" · "+tr("Download")
                suggested -> tr("Suggested")+" · "+if(ready || cached) tr("Ready on this device") else tr("Not downloaded")
                ready || cached -> tr("Ready on this device")
                else -> tr("Not downloaded")
            })
        }
        return box
    }
    private fun lab() {
        content.setPadding(dp(20),dp(6),dp(20),dp(8))
        val color=KeyboardTheme.ink(accent)
        val best=SpeedTestView.personalBest(this,SpeedPassages.selected(this,prefs).id,prefs.currentLayout.id)
        val detail=if(best==null) getString(R.string.ui_speed_goal) else
            tr("Personal best %1\$.1f WPM · %2\$d-character combo",best.getDouble("wpm"),best.getInt("combo"))
        val launch=LinearLayout(this).apply {
            gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(14),dp(12),dp(14),dp(12))
            background=RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff),shape(accent),shape(Color.WHITE))
            addView(SpeedGauge(this@MainActivity,accent),LinearLayout.LayoutParams(dp(50),dp(50)))
            addView(vertical().apply {
                addView(text(tr("Speed test"),19f,color,true))
                addView(text(detail,12f,color))
            },LinearLayout.LayoutParams(0,-2,1f).apply { marginStart=dp(12);marginEnd=dp(6) })
            addView(ImageView(this@MainActivity).apply {
                setImageDrawable(FeelIcon(FeelIcon.Kind.Next,dp(24),color))
                if(resources.configuration.layoutDirection==View.LAYOUT_DIRECTION_RTL) scaleX=-1f
            })
            isFocusable=true
            setOnClickListener { show("speed") }
        }
        content.addView(launch,LinearLayout.LayoutParams(-1,-2))
        gap(12)
        val count=text("",12f,muted).apply { gravity=Gravity.END }
        fun updateCount() { count.text=tr("%1\$s characters",NumberFormat.getIntegerInstance(uiLocale()).format(draft.codePointCount(0,draft.length))) }
        val editor=EditText(this).apply {
            id=View.generateViewId();hint=tr("Type something. Or say it.")
            setTextColor(ink);setHintTextColor(muted);textSize=19f
            gravity=Gravity.TOP;setPadding(0,0,0,0)
            background=null;inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setText(draft);setSelection(length())
            addTextChangedListener(object:android.text.TextWatcher {
                override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) { }
                override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) { }
                override fun afterTextChanged(value:android.text.Editable?) { draft=value.toString();updateCount() }
            })
        }
        updateCount()
        content.addView(vertical().apply {
            background=shape(surface);setPadding(dp(16),dp(14),dp(16),dp(12))
            addView(editor,LinearLayout.LayoutParams(-1,0,1f))
            addView(count,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(4) })
        },LinearLayout.LayoutParams(-1,dp(102),1f))
        focusEditor(editor)
    }
    private fun focusEditor(editor:EditText) {
        editor.requestFocus()
        editor.postDelayed({
            if(editor.isAttachedToWindow && editor.hasFocus()) getSystemService(InputMethodManager::class.java).showSoftInput(editor,0)
        },150)
    }
    private fun microphoneAllowed()=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED
    private fun permission() {
        if (!microphoneAllowed())
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 2)
        else Toast.makeText(this, tr("Microphone is allowed"), Toast.LENGTH_SHORT).show()
    }
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        if(request==13) { show("typing");return }
        if(request==12 && result==RESULT_OK) {
            data?.getStringExtra("language")?.takeIf { it in LanguageLayouts.all }?.let { prefs.setupLanguage=it;show("models") }
            return
        }
        if(request==11 && result==RESULT_OK) {
            val uri=data?.data ?: return
            Toast.makeText(this,tr("Preparing keycap image…"),Toast.LENGTH_SHORT).show()
            KeyboardTheme.io.execute {
                try {
                    val bitmap=KeyboardTheme.importImage(applicationContext,uri)
                    KeyboardTheme.applyPalette(prefs,bitmap);prefs.themePicture="user";prefs.userImageChosen=true
                    prefs.themeImageVersion=prefs.themeImageVersion+1;prefs.keyboardTheme="image";prefs.designDirty=true;prefs.activeDesign=""
                    runOnUiThread { show("theme") }
                } catch(error:Exception) { runOnUiThread { Toast.makeText(this,tr(error.message ?: "Could not open image"),Toast.LENGTH_LONG).show() } }
            }
            return
        }
    }
    override fun onDestroy() { main.removeCallbacks(poll);updates.clear();themeSound?.close();feedback?.close(); super.onDestroy() }
    override fun onResume() { super.onResume();if(page=="layout" || page=="statistics") show(page);main.removeCallbacks(poll);main.post(poll) }
    override fun onPause() { modelPulse?.cancel();main.removeCallbacks(poll);super.onPause() }
}
