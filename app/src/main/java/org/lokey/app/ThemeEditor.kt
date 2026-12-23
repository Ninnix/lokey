package org.lokey.app

import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.widget.*

class ThemeEditor(private val activity:MainActivity,private val prefs:Prefs):LinearLayout(activity) {
    private val ink get()=if(prefs.appLight) Color.rgb(28,29,30) else Color.rgb(245,240,231)
    private val accent get()=if(prefs.appLight) Color.rgb(255,90,0) else Color.rgb(240,92,94)
    private val surface get()=if(prefs.appLight) Color.WHITE else Color.rgb(35,36,37)
    private val muted get()=if(prefs.appLight) 0xff6e6f6c.toInt() else 0xffa0a19e.toInt()
    private val tint get()=if(prefs.appLight) 0xffc14300.toInt() else accent
    private fun dp(value:Int)=(value*resources.displayMetrics.density).toInt()
    private fun shape(color:Int,radius:Int=14)=GradientDrawable().apply { setColor(color);cornerRadius=dp(radius).toFloat() }
    private fun text(value:String,size:Float=14f)=TextView(context).apply { text=value;textSize=size;setTextColor(ink);setPadding(0,dp(5),0,dp(5)) }
    private fun note(value:String)=text(value,13f).apply { setTextColor(muted);setPadding(dp(4),dp(8),dp(4),dp(10)) }
    private fun button(value:String,action:()->Unit)=text(value).apply {
        gravity=Gravity.CENTER;setTextColor(tint);setPadding(dp(8),dp(10),dp(8),dp(10));minHeight=dp(48);isFocusable=true
        setOnClickListener { if(!busy) action() }
    }
    init { orientation=VERTICAL;render() }
    private fun custom() {
        prefs.designDirty=true;prefs.activeDesign=""
        if(prefs.keyboardTheme !in listOf("custom","image",KeyboardTheme.CUSTOM_TERMINAL)) {
            val colors=KeyboardTheme.colors(prefs)
            prefs.themeBackground=colors.background;prefs.themeKeys=colors.keys;prefs.themeAccent=colors.accent
            if(prefs.keyboardTheme=="wave") { prefs.themePicture="wave";prefs.keyboardTheme="image" } else prefs.keyboardTheme=KeyboardTheme.customStyle(prefs.keyboardTheme)
        }
    }
    private fun image() { activity.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type="image/*";addCategory(Intent.CATEGORY_OPENABLE) },11) }
    private fun checkmark()=LayerDrawable(arrayOf(
        shape(accent,12).apply { setSize(dp(22),dp(22)) },
        FeelIcon(FeelIcon.Kind.Check,dp(18),KeyboardTheme.ink(accent))
    )).apply { setLayerInset(1,dp(2),dp(2),dp(2),dp(2)) }

    private fun terminalPicker() {
        var selected=prefs.keyboardTheme
        val height=(resources.configuration.screenHeightDp/4).coerceIn(72,200)
        val preview=PresetPreview(activity,prefs,selected,height) {}
        val sheet=EditorSheet(activity,prefs,"Terminal",preview)
        sheet.heading.apply {
            maxLines=2
            setAutoSizeTextTypeUniformWithConfiguration(15,21,1,android.util.TypedValue.COMPLEX_UNIT_SP)
        }
        fun showPreview() {
            val name=if(selected==KeyboardTheme.CUSTOM_TERMINAL) context.tr("Your palette") else selected.substringAfter(':')
            sheet.heading.text="Terminal · $name"
            preview.showTheme(selected)
            preview.background=sheet.shape(KeyboardTheme.colors(prefs,selected).background)
            preview.clipToOutline=true
        }
        showPreview()
        val choices=mutableMapOf<String,TextView>()
        fun mark(id:String,checked:Boolean) {
            val tile=choices[id] ?: return
            val colors=KeyboardTheme.terminalColors.getValue(id)
            tile.isSelected=checked
            val chip=if(checked) checkmark() else sheet.shape(colors.accent,4).apply { setSize(dp(16),dp(16)) }
            tile.setCompoundDrawablesRelativeWithIntrinsicBounds(chip,null,null,null)
            tile.typeface=if(checked) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
            tile.background=sheet.shape(colors.background).apply {
                setStroke(dp(if(checked) 2 else 1),if(checked) accent else colors.shadow)
            }
        }
        for(pair in KeyboardTheme.terminalColors.entries.chunked(2)) {
            val row=LinearLayout(activity).apply { isBaselineAligned=false }
            for((id,colors) in pair) {
                val name=id.substringAfter(':')
                val tile=sheet.button(name) {
                    mark(selected,false)
                    selected=id
                    mark(id,true)
                    showPreview()
                }.apply {
                    contentDescription=name
                    gravity=Gravity.START or Gravity.CENTER_VERTICAL
                    textSize=13f
                    setPadding(dp(10),dp(8),dp(10),dp(8))
                    setTextColor(colors.ink)
                    compoundDrawablePadding=dp(8)
                }
                choices[id]=tile
                mark(id,id==selected)
                row.addView(tile,LayoutParams(0,-1,1f).apply { setMargins(dp(3),dp(4),dp(3),dp(4)) })
            }
            if(pair.size==1) row.addView(View(activity),LayoutParams(0,1,1f))
            sheet.body.addView(row)
        }
        sheet.action(context.tr("Cancel")) { sheet.dismiss() }
        sheet.action(context.tr("Apply"),true) {
            sheet.dismiss()
            if(selected!=prefs.keyboardTheme) { prefs.useTheme(selected);render() }
        }
        sheet.show()
        choices[selected]?.let { tile ->
            tile.post { tile.requestRectangleOnScreen(Rect(0,0,tile.width,tile.height+dp(14)),true) }
        }
    }
    private fun render() {
        removeAllViews()
        val colors=KeyboardTheme.colors(prefs)
        val layout=prefs.currentLayout
        val preview=previewKeyboard(context,prefs).apply {
            suggestionsVisible=false
            chooseKey={ code ->
                val key=layout.keyRows.flatten().firstOrNull { it.id==code }
                val action=key?.action ?: code
                val color=prefs.keyColor(code) ?: if(action=="enter" || action=="shift") colors.accent else colors.keys
                val label=if(key?.action=="") key.primary else context.tr(key?.label ?: code)
                pick(context.tr("Key: %1\$s",label),color,{ custom();prefs.keyColor(code,it);render() },{ custom();prefs.keyColor(code,null);render() })
            }
        }
        val count=layout.keyRows.size.takeIf { it>0 } ?: (layout.rows.size+if(prefs.numberRow) 2 else 1)
        addView(FrameLayout(context).apply {
            background=shape(colors.background);clipToOutline=true
            addView(preview,FrameLayout.LayoutParams(-1,dp(count*42)).apply { topMargin=dp(5) })
        })
        addView(note(context.getString(R.string.ui_tap_key_color)).apply { gravity=Gravity.CENTER })
        if(prefs.designDirty) addView(button(context.tr("Save as new preset")) { save() }.apply {
            background=shape(accent);setTextColor(KeyboardTheme.ink(accent))
        },LayoutParams(-1,-2).apply { bottomMargin=dp(12) })
        addView(activity.segments(listOf(context.tr("Keyboard themes"),context.tr("Your palette")),if(activity.paletteOpen) 1 else 0) {
            if(activity.paletteOpen!=(it==1)) { activity.paletteOpen=it==1;render() }
        },LayoutParams(-1,-2).apply { bottomMargin=dp(12) })
        if(activity.paletteOpen) showPalette() else showThemes()
    }

    private fun showThemes() {
        val saved=DesignPresets.all(prefs)
        val terminal=prefs.keyboardTheme.takeIf { it in KeyboardTheme.terminalColors }
        val active=prefs.activeDesign.ifEmpty {
            when {
                prefs.keyboardTheme=="image" && prefs.themePicture=="wave" -> "wave"
                terminal!=null -> KeyboardTheme.TERMINAL
                else -> prefs.keyboardTheme
            }
        }
        val columns=when {
            resources.configuration.fontScale>1.2f || resources.configuration.screenWidthDp<350 -> 2
            resources.configuration.screenWidthDp>=680 -> 6
            else -> 3
        }
        val presets=KeyboardTheme.presets.map { (id,name) -> id to context.tr(name) }+("image" to context.tr("Your image"))
        for((index,items) in listOf(presets,saved.map { it.id to it.name }).withIndex()) {
            val width=if(index==0) columns else 2
            for(pair in items.chunked(width)) {
                val row=LinearLayout(context).apply { isBaselineAligned=false }
                for((id,name) in pair) {
                    val design=saved.firstOrNull { it.id==id }
                    fun select() {
                        if(busy) return
                        if(design!=null) { work { check(DesignPresets.apply(prefs,id)) };return }
                        if(id=="image") { image();return }
                        if(id==KeyboardTheme.TERMINAL && KeyboardTheme.isTerminal(prefs.keyboardTheme)) { terminalPicker();return }
                        prefs.useTheme(id);render()
                    }
                    val tile=LinearLayout(context).apply {
                        orientation=VERTICAL;setPadding(dp(6),dp(6),dp(6),dp(4))
                        isSelected=id==active
                        background=shape(surface).apply { if(id==active) setStroke(dp(1),accent) }
                        contentDescription=context.tr("%1\$s keyboard theme",name);isFocusable=true;setOnClickListener { select() }
                    }
                    val preview=if(id=="image" && (!prefs.userImageChosen || !KeyboardTheme.imageFile(context).exists()))
                        UploadPreview(context,accent) { select() }
                    else PresetPreview(context,prefs,if(id==KeyboardTheme.TERMINAL && terminal!=null) terminal else id,design=design,thumbnail=true) { select() }
                    preview.background=shape(KeyboardTheme.blend(surface,ink,.06f),9);preview.clipToOutline=true
                    val frame=FrameLayout(context)
                    frame.addView(preview,FrameLayout.LayoutParams(-1,-2))
                    if(id==active) frame.addView(ImageView(context).apply { setImageDrawable(checkmark()) },
                        FrameLayout.LayoutParams(dp(22),dp(22),Gravity.TOP or Gravity.END))
                    tile.addView(frame,LayoutParams(-1,-2))
                    tile.addView(text(name,12f).apply {
                        gravity=Gravity.CENTER
                        if(id==active) setTextColor(tint)
                        if(design!=null) { maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END }
                    })
                    if(design!=null) tile.addView(button(context.tr("Delete")) {
                        EditorSheet(context,prefs,context.tr("Delete %1\$s?",design.name)).confirm(context.tr("Delete"),
                            message=context.tr("Your current keyboard design will stay as it is.")) { work { DesignPresets.delete(prefs,id) } }
                    }.apply { contentDescription=context.tr("Delete design: %1\$s",design.name) })
                    row.addView(tile,LayoutParams(0,-1,1f).apply { if(row.childCount>0) marginStart=dp(8) })
                }
                repeat(width-pair.size) { row.addView(View(context),LayoutParams(0,1,1f).apply { marginStart=dp(8) }) }
                addView(row,LayoutParams(-1,-2).apply { bottomMargin=dp(8) })
            }
            if(index==0 && KeyboardTheme.isTerminal(prefs.keyboardTheme)) {
                val name=terminal?.substringAfter(':') ?: context.tr("Your palette")
                addView(button("Terminal · $name") { terminalPicker() }.apply {
                    background=shape(surface);gravity=Gravity.CENTER_VERTICAL
                    setPaddingRelative(dp(14),dp(8),dp(12),dp(8));setTextColor(ink)
                    setCompoundDrawablesRelativeWithIntrinsicBounds(FeelIcon(FeelIcon.Kind.Palette,dp(21),accent),null,FeelIcon(FeelIcon.Kind.Adjust,dp(20),muted),null)
                    compoundDrawablePadding=dp(10)
                },LayoutParams(-1,-2).apply { bottomMargin=dp(8) })
            }
        }
    }

    private fun showPalette() {
        val colors=KeyboardTheme.colors(prefs)
        val paletteRow=LinearLayout(context).apply { isBaselineAligned=false }
        fun chip(label:String,color:Int,change:(Int)->Unit) {
            val title=context.tr(label)
            paletteRow.addView(button(title) { pick(title,color,{ change(it);render() }) }.apply {
                background=shape(surface);setTextColor(ink);textSize=13f
                val sample=swatch(color,32)
                setCompoundDrawablesRelativeWithIntrinsicBounds(null,sample,null,null)
                compoundDrawablePadding=dp(6)
            },LayoutParams(0,-1,1f).apply { if(paletteRow.childCount>0) marginStart=dp(8) })
        }
        chip("Background",colors.background) { custom();prefs.themeBackground=it }
        chip("Keys",colors.keys) { prefs.uniformKeys(it) }
        chip("Accent",colors.accent) { custom();prefs.themeAccent=it }
        addView(paletteRow)
        addView(note(context.tr("Keys applies one color to every key and resets row and individual colors. Enter and active Caps use Accent.")))
        if(prefs.keyboardTheme in listOf("image","wave")) addView(button(context.tr("Match colors to image")) {
            val builtin=prefs.keyboardTheme=="wave" || prefs.themePicture=="wave"
            KeyboardTheme.image(context,prefs.themeImageVersion,80,80,builtin) { bitmap ->
                if(bitmap!=null) { custom();KeyboardTheme.applyPalette(prefs,bitmap);post { render() } }
            }
        })
        addView(text(context.tr("Row colors"),17f).apply { typeface=android.graphics.Typeface.DEFAULT_BOLD })
        val layout=prefs.currentLayout
        val count=layout.rows.size
        val names=if(layout.keyRows.isNotEmpty()) layout.keyRows.indices.map { context.tr("Row %1\$s",it+1) }
            else listOf(context.tr("Numbers"))+(if(count==3) listOf(context.tr("Top letters"),context.tr("Middle letters"),context.tr("Bottom letters"))
            else (1..count).map { context.tr("Letter row %1\$s",it) })+context.tr("Spacebar row")
        val rows=LinearLayout(context).apply { orientation=VERTICAL;background=shape(surface) }
        names.forEachIndexed { index,name ->
            val color=prefs.rowColor(index) ?: colors.keys
            rows.addView(button(name) {
                pick(name,color,{ custom();prefs.rowColor(index,it);render() },{ custom();prefs.rowColor(index,null);render() })
            }.apply {
                gravity=Gravity.CENTER_VERTICAL;setTextColor(ink);setPaddingRelative(dp(14),dp(6),dp(14),dp(6))
                setCompoundDrawablesRelativeWithIntrinsicBounds(swatch(color,24),null,FeelIcon(FeelIcon.Kind.Edit,dp(17),muted),null)
                compoundDrawablePadding=dp(12)
            })
        }
        addView(rows)
        val resets=LinearLayout(context).apply { orientation=VERTICAL;background=shape(surface) }
        fun reset(title:String,enabled:Boolean,clear:()->Unit) {
            val action=button(context.tr(title)) { custom();clear();render() }.apply {
                isEnabled=enabled
                gravity=Gravity.CENTER_VERTICAL
                setPaddingRelative(dp(14),dp(10),dp(14),dp(10))
                setTextColor(if(enabled) ink else muted)
                setFeelIcon(FeelIcon.Kind.Reset,if(enabled) tint else muted)
                background=android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(KeyboardTheme.blend(surface,ink,.12f)),null,shape(Color.WHITE))
            }
            resets.addView(action)
        }
        reset("Reset row colors",prefs.hasRowColors,prefs::clearRowColors)
        resets.addView(View(context).apply { setBackgroundColor(KeyboardTheme.blend(surface,ink,.1f)) },
            LayoutParams(-1,dp(1)).apply { marginStart=dp(45);marginEnd=dp(14) })
        reset("Reset individual key colors",prefs.hasKeyColors,prefs::clearKeyColors)
        addView(resets,LayoutParams(-1,-2).apply { topMargin=dp(12) })
    }

    private fun swatch(color:Int,size:Int)=shape(color,size/2).apply {
        setSize(dp(size),dp(size))
        setStroke(dp(1),KeyboardTheme.blend(color,ink,.22f))
    }
    private var busy=false
    private fun work(action:()->Unit) {
        if(busy) return
        busy=true;alpha=.6f
        KeyboardTheme.io.execute {
            val result=runCatching(action)
            post {
                busy=false;alpha=1f
                result.exceptionOrNull()?.let { Toast.makeText(context,context.tr(it.message ?: "Could not save design"),Toast.LENGTH_LONG).show() }
                render()
            }
        }
    }
    private fun save() {
        val sheet=EditorSheet(context,prefs,context.tr("Save as new preset"))
        val name=EditText(context).apply {
            hint=context.tr("Preset name");contentDescription=context.tr("Preset name");isSingleLine=true;textSize=16f;setTextColor(sheet.ink);setHintTextColor(sheet.muted)
            background=sheet.shape();setPadding(dp(14),dp(12),dp(14),dp(12));filters=arrayOf(android.text.InputFilter.LengthFilter(80))
            inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions=android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or android.view.inputmethod.EditorInfo.IME_ACTION_DONE
        }
        sheet.body.addView(name)
        val validName=inputValidator(prefs,name,context.tr("Give your design a name")) { it.isNotBlank() }
        sheet.action(context.tr("Cancel")) { sheet.dismiss() }
        sheet.action(context.tr("Save"),true) {
            if(!validName()) return@action
            val label=name.text.toString();sheet.dismiss();work { DesignPresets.save(prefs,label) }
        }
        sheet.show()
    }
    private fun pick(title:String,initial:Int,apply:(Int)->Unit,reset:(()->Unit)?=null) {
        ColorPicker.show(activity,prefs,title,initial,apply,reset)
    }
}
