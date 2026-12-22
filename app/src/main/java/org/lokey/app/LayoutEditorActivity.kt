package org.lokey.app

import android.content.ClipData
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.*

class LayoutEditorActivity:AppScreen() {
    private lateinit var draft:CustomLayouts.Saved
    private var alternate:CustomLayouts.Saved?=null
    private var blank=false
    private var selected:String?=null
    private var dirty=false
    private var scrollY=0
    private lateinit var scroll:ScrollView
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        blank=state?.getBoolean("blank") ?: intent.getBooleanExtra("blank",false)
        fun restored(key:String)=state?.getString(key)?.let { CustomLayouts.decode(org.json.JSONObject(it)) }
        alternate=restored("alternate")
        draft=restored("draft")
            ?: prefs.layouts().firstOrNull { it.id==intent.getStringExtra("layout") }
            ?: CustomLayouts.create(prefs,blank)
        dirty=state?.getBoolean("dirty") ?: false;render()
        if(android.os.Build.VERSION.SDK_INT>=33) onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) { back() }
    }
    private fun changed(rows:List<List<CustomLayouts.Key>>) { draft=draft.copy(rows=rows);dirty=true;render() }
    private fun back() {
        if(!dirty) { finish();return }
        EditorSheet(this,prefs,tr("Discard layout changes?")).confirm(tr("Discard"),tr("Keep editing")) { finish() }
    }
    @Deprecated("Uses the activity back callback")
    @android.annotation.SuppressLint("GestureBackNavigation")
    override fun onBackPressed()=back()
    override fun render() {
        if(::scroll.isInitialized) scrollY=scroll.scrollY
        val creating=!intent.hasExtra("layout")
        val root=frame(if(creating) getString(R.string.ui_new_layout) else tr("Edit layout")) { back() }
        scroll=ScrollView(this)
        val body=vertical().apply { setPadding(dp(16),dp(8),dp(16),dp(12)) }
        scroll.addView(body);root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        if(creating) {
            val source=LinearLayout(this).apply { background=shape(paper,radius=15);setPadding(dp(4),dp(4),dp(4),dp(4)) }
            for((title,empty) in listOf(tr("Current layout") to false,tr("Start blank") to true)) {
                val choice=button(title) {
                    if(blank==empty) return@button
                    // Trying the other starting point must not discard edits.
                    val next=alternate ?: CustomLayouts.create(prefs,empty)
                    alternate=draft;draft=next.copy(name=draft.name)
                    selected=null;blank=empty;render()
                }.apply {
                    isSelected=blank==empty
                    minHeight=dp(44);setPadding(dp(6),dp(7),dp(6),dp(7))
                    background=if(isSelected) shape(KeyboardTheme.blend(paper,accent,.14f),radius=12) else null
                    setTextColor(if(isSelected) tint else muted)
                }
                source.addView(choice,LinearLayout.LayoutParams(0,-1,1f))
            }
            body.addView(source,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(12) })
        }
        val name=EditText(this).apply {
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions=android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or android.view.inputmethod.EditorInfo.IME_ACTION_DONE
            isSingleLine=true;hint=tr("Layout name");contentDescription=hint;textSize=16f
            setTextColor(ink);setHintTextColor(muted);setFeelIcon(FeelIcon.Kind.Edit,muted)
            background=shape(paper);setPadding(dp(14),dp(13),dp(14),dp(13));setText(draft.name)
            filters=arrayOf(android.text.InputFilter.LengthFilter(80))
        }
        body.addView(name)
        val validName=validator(name,tr("Give your layout a name"),changed={ draft=draft.copy(name=it);dirty=true }) { it.isNotBlank() }
        val header=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL;setPadding(dp(3),dp(22),dp(3),dp(10)) }
        header.addView(text(tr("Keys"),18f,bold=true))
        header.addView(text(tr("%1\$s input rules",layoutName(KeyboardLayouts.find(draft.base))),12f,muted).apply {
            gravity=Gravity.END
        },LinearLayout.LayoutParams(0,-2,1f).apply { marginStart=dp(12) })
        body.addView(header)
        val board=vertical().apply {
            background=shape(paper,radius=18)
            setPadding(dp(7),dp(9),dp(5),dp(9))
        }
        draft.rows.forEachIndexed { index,keys ->
            board.addView(keyRow(index,keys),LinearLayout.LayoutParams(-1,-2).apply { if(index>0) topMargin=dp(5) })
        }
        body.addView(board)
        val boardError=warning()
        body.addView(boardError)
        val actions=LinearLayout(this)
        fun rowButton(title:String,icon:FeelIcon.Kind,enabled:Boolean,run:()->Unit) {
            val item=button(title,action=run).apply {
                setFeelIcon(icon,if(enabled) tint else muted);compoundDrawablePadding=dp(6)
                setPadding(dp(10),dp(10),dp(10),dp(10));minHeight=dp(48);background=shape(paper,radius=14)
                isEnabled=enabled;alpha=if(enabled) 1f else .45f
            }
            actions.addView(item,LinearLayout.LayoutParams(0,-1,1f).apply { if(actions.childCount>0) marginStart=dp(8) })
        }
        rowButton(tr("Add row"),FeelIcon.Kind.Add,draft.rows.size<CustomLayouts.maxRows) {
            val rows=draft.rows.toMutableList()
            // Keep the modifier and space rows below the letters when building a keyboard.
            val index=rows.indexOfFirst { row -> row.any { it.action=="space" || it.action=="shift" } }
            rows.add(if(index<0) rows.size else index,emptyList())
            changed(rows)
        }
        rowButton(getString(R.string.ui_delete_row),FeelIcon.Kind.Trash,draft.rows.size>1) { deleteRow() }
        body.addView(actions,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(12) })
        body.addView(text(tr("Tap a key to edit it. Hold and drag to move it."),13f,muted).apply {
            setPadding(dp(4),dp(14),dp(4),dp(4));gravity=Gravity.CENTER
        })
        val footer=vertical().apply { setPadding(dp(16),dp(8),dp(16),dp(16)) }
        footer.addView(button(tr("Save layout"),true) {
            if(!validName()) return@button
            try {
                CustomLayouts.save(prefs,draft.copy(name=draft.name.trim()))
            } catch(error:IllegalArgumentException) {
                getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(name.windowToken,0)
                val empty=draft.rows.indexOfFirst { it.isEmpty() }
                boardError.text=if(empty>=0) tr("Add key to row %1\$s",empty+1) else tr(error.message ?: "Each key needs text or an action")
                boardError.visibility=View.VISIBLE
                boardError.post { boardError.requestRectangleOnScreen(Rect(0,0,boardError.width,boardError.height)) }
                return@button
            }
            prefs.layout=draft.id;dirty=false;finish()
        }.apply { contentDescription=tr("Save custom layout");setTextColor(KeyboardTheme.ink(accent));textSize=16f })
        root.addView(footer)
        scroll.post { scroll.scrollTo(0,scrollY) }
    }

    private val paper get()=if(prefs.appLight) android.graphics.Color.WHITE else surface
    private val tint get()=if(prefs.appLight) 0xffc14300.toInt() else accent

    private fun warning()=text("",13f,tint).apply {
        visibility=View.GONE
        accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE
        setPadding(dp(12),dp(6),dp(12),0)
    }

    private fun validator(input:EditText,message:String,changed:(String)->Unit={},valid:(String)->Boolean):()->Boolean {
        val note=warning().apply { text=message }
        (input.parent as LinearLayout).addView(note)
        fun highlight(show:Boolean) {
            note.visibility=if(show) View.VISIBLE else View.GONE
            (input.background as GradientDrawable).setStroke(if(show) dp(1) else 0,accent)
            input.compoundDrawablesRelative.first()?.setTint(if(show) tint else muted)
        }
        input.addTextChangedListener(object:TextWatcher {
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) { }
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) { }
            override fun afterTextChanged(s:Editable) {
                val value=s.toString()
                changed(value)
                if(note.visibility==View.VISIBLE && valid(value)) highlight(false)
            }
        })
        return {
            val ok=valid(input.text.toString())
            if(!ok) {
                highlight(true)
                input.requestFocus()
                input.post {
                    input.requestRectangleOnScreen(Rect(0,0,input.width,input.height+note.height))
                    getSystemService(InputMethodManager::class.java).showSoftInput(input,0)
                }
            }
            ok
        }
    }

    private fun keyLabel(key:CustomLayouts.Key)=when(key.action) {
        "" -> KeyboardLayouts.display(key.primary)
        "symbols" -> "?123"
        else -> tr(key.label)
    }

    private fun keyFace(key:CustomLayouts.Key,color:Int):View {
        val icon=when(key.action) {
            "shift" -> getDrawable(R.drawable.ic_shift)
            "delete" -> getDrawable(R.drawable.ic_backspace)
            "enter" -> FeelIcon(FeelIcon.Kind.Return,dp(24),color)
            else -> null
        }
        val offset=if(key.secondary.isEmpty()) 0 else dp(6)
        if(icon!=null) return ImageView(this).apply {
            val inset=dp(if(key.action=="delete") 10 else 12)
            setImageDrawable(icon.mutate().apply { setTint(color) })
            setPadding(0,inset+offset/2,0,inset-offset/2)
        }
        return text(keyLabel(key),16f,color).apply {
            gravity=Gravity.CENTER;maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END
            setAutoSizeTextTypeUniformWithConfiguration(9,if(key.action.isEmpty()) 16 else 12,1,android.util.TypedValue.COMPLEX_UNIT_SP)
            setPadding(dp(1),offset,dp(1),0)
        }
    }

    private fun keyRow(index:Int,keys:List<CustomLayouts.Key>):LinearLayout {
        val row=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        val add=button(if(keys.isEmpty()) tr("Add key") else "+") { edit(index,null) }.apply {
            contentDescription=tr("Add key to row %1\$s",index+1)
            background=null;setPadding(0,0,0,0);setTextColor(tint);minHeight=dp(48)
            if(keys.isNotEmpty()) textSize=21f
            isEnabled=keys.size<CustomLayouts.maxKeys
            if(!isEnabled) alpha=.35f
        }
        drop(add,index,keys.size)
        if(keys.isEmpty()) {
            val fill=button(getString(R.string.ui_fill_row)) { fillRow(index) }.apply {
                background=shape(KeyboardTheme.blend(paper,accent,.13f),radius=10)
                setTextColor(tint);minHeight=dp(48)
            }
            drop(fill,index,0)
            row.addView(fill,LinearLayout.LayoutParams(0,-2,1f))
            row.addView(add,LinearLayout.LayoutParams(0,-2,1f))
            return row
        }
        val strip=LinearLayout(this).apply { layoutDirection=View.LAYOUT_DIRECTION_LTR }
        val keyColor=KeyboardTheme.blend(paper,ink,if(prefs.appLight) .07f else .1f)
        for((column,key) in keys.withIndex()) {
            val enter=key.action=="enter"
            val tile=FrameLayout(this).apply {
                background=shape(if(enter) accent else keyColor,selected==key.id,8)
                contentDescription=tr("Edit key: %1\$s",if(key.action.isEmpty()) key.primary else tr(CustomLayouts.actions.getValue(key.action)))
                isFocusable=true
                setOnClickListener { edit(index,key) }
                setOnLongClickListener {
                    startDragAndDrop(ClipData.newPlainText(tr("Lokey key"),key.id),View.DragShadowBuilder(this),key.id,0)
                }
            }
            tile.addView(keyFace(key,if(enter) KeyboardTheme.ink(accent) else ink))
            val hint=key.secondary.firstOrNull()
            if(hint!=null) tile.addView(text(KeyboardLayouts.display(hint),9f,if(enter) KeyboardTheme.ink(accent) else muted).apply {
                gravity=Gravity.END;maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END
                setPadding(0,dp(1),dp(4),0)
            },FrameLayout.LayoutParams(-1,-2,Gravity.TOP))
            drop(tile,index,column)
            // Share the available width. Only dense rows need horizontal scrolling.
            val minWidth=dp((22*key.width).toInt().coerceAtLeast(21))
            strip.addView(tile,LinearLayout.LayoutParams(minWidth,dp(48),key.width).apply { if(column>0) marginStart=dp(3) })
        }
        val scroller=HorizontalScrollView(this).apply {
            layoutDirection=View.LAYOUT_DIRECTION_LTR;isFillViewport=true;addView(strip)
        }
        row.layoutDirection=View.LAYOUT_DIRECTION_LTR
        row.addView(scroller,LinearLayout.LayoutParams(0,-2,1f))
        row.addView(add,LinearLayout.LayoutParams(dp(38),-2))
        val focus=keys.indexOfFirst { it.id==selected }
        if(focus>=0) scroller.post {
            val tile=strip.getChildAt(focus)
            scroller.scrollTo((tile.right-scroller.width).coerceAtLeast(0),0)
        }
        return row
    }

    private fun fillRow(index:Int) {
        val sheet=EditorSheet(this,prefs,getString(R.string.ui_fill_row))
        sheet.body.addView(sheet.text(getString(R.string.ui_fill_row_hint),14f,sheet.muted))
        val input=EditText(this).apply {
            background=sheet.shape();setTextColor(ink);setHintTextColor(muted);hint="qwertyuiop"
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine=true;contentDescription=getString(R.string.ui_fill_row)
            setPadding(dp(14),dp(12),dp(14),dp(12))
        }
        sheet.body.addView(input,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(12) })
        var keys=emptyList<CustomLayouts.Key>()
        val validRow=validator(input,tr("%1\$s characters","1–${CustomLayouts.maxKeys}")) {
            keys=CustomLayouts.textRow(it)
            keys.size in 1..CustomLayouts.maxKeys
        }
        sheet.action(tr("Cancel")) { sheet.dismiss() }
        sheet.action(tr("Apply"),true) {
            if(!validRow()) return@action
            sheet.dismiss()
            changed(draft.rows.toMutableList().apply { set(index,keys) })
        }
        sheet.show()
    }

    private fun deleteRow() {
        val sheet=EditorSheet(this,prefs,getString(R.string.ui_delete_row))
        draft.rows.forEachIndexed { index,keys ->
            val delete=sheet.button(tr("Row %1\$s",index+1)+"    "+keys.joinToString("  ",transform=::keyLabel)) {
                sheet.dismiss()
                fun remove()=changed(draft.rows.filterIndexed { i,_ -> i!=index })
                if(keys.isEmpty()) remove()
                else EditorSheet(this,prefs,tr("Delete row %1\$s?",index+1)).confirm(tr("Delete"),
                    message=tr("This removes all its keys. Changes apply when you save.")) { remove() }
            }.apply {
                contentDescription=tr("Delete row %1\$s",index+1)
                gravity=Gravity.START or Gravity.CENTER_VERTICAL;maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END
            }
            sheet.body.addView(delete,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(6) })
        }
        sheet.action(tr("Cancel")) { sheet.dismiss() };sheet.show()
    }
    private fun drop(view:View,row:Int,index:Int) {
        view.setOnDragListener { target,event ->
            when(event.action) {
                DragEvent.ACTION_DRAG_STARTED -> event.localState is String
                DragEvent.ACTION_DRAG_ENTERED -> { target.alpha=.5f;true }
                DragEvent.ACTION_DRAG_EXITED,DragEvent.ACTION_DRAG_ENDED -> { target.alpha=1f;true }
                DragEvent.ACTION_DROP -> { target.alpha=1f;move(event.localState as String,row,index);true }
                else -> true
            }
        }
    }
    private fun move(id:String,row:Int,index:Int) {
        val sourceRow=draft.rows.indexOfFirst { keys -> keys.any { it.id==id } }
        if(sourceRow<0) return
        if(row!=sourceRow && draft.rows[row].size>=CustomLayouts.maxKeys) {
            Toast.makeText(this,tr("Use 1–8 rows, with 1–24 keys per row"),Toast.LENGTH_SHORT).show()
            return
        }
        val sourceIndex=draft.rows[sourceRow].indexOfFirst { it.id==id }
        val rows=draft.rows.map { it.toMutableList() }
        val key=rows[sourceRow].removeAt(sourceIndex)
        rows[row].add((index-if(sourceRow==row && sourceIndex<index) 1 else 0).coerceIn(0,rows[row].size),key)
        selected=id;changed(rows)
    }
    private fun edit(rowIndex:Int,original:CustomLayouts.Key?) {
        val key=original ?: CustomLayouts.Key()
        val sheet=EditorSheet(this,prefs,if(original==null) tr("Add key") else tr("Edit %1\$s",keyLabel(key)))
        val box=sheet.body
        fun field(label:String,value:String,multiline:Boolean=false):EditText {
            val group=vertical()
            group.addView(sheet.text(label,13f,sheet.muted).apply { setPadding(0,dp(12),0,dp(6)) })
            box.addView(group)
            return EditText(this).apply {
                setText(value);contentDescription=label;textSize=16f;setTextColor(sheet.ink)
                inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or (if(multiline) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
                if(!multiline) isSingleLine=true
                background=sheet.shape();minHeight=dp(48);setPadding(dp(14),dp(10),dp(14),dp(10));group.addView(this)
            }
        }
        var action=key.action
        val actionChoice=sheet.button("") { }.apply {
            gravity=Gravity.START or Gravity.CENTER_VERTICAL;contentDescription=tr("Key action")
            setCompoundDrawablesRelativeWithIntrinsicBounds(null,null,FeelIcon(FeelIcon.Kind.Next,dp(18),sheet.muted),null)
        }
        box.addView(actionChoice)
        val primary=field(tr("Primary text"),key.primary)
        val validPrimary=validator(primary,tr("Enter text or choose an action")) { it.isNotEmpty() || action.isNotEmpty() }
        fun updateAction() {
            actionChoice.text=tr(CustomLayouts.actions.getValue(action))
            (primary.parent as View).visibility=if(action.isEmpty()) View.VISIBLE else View.GONE
        }
        actionChoice.setOnClickListener {
            val chooser=EditorSheet(this,prefs,tr("Primary function"))
            for((id,title) in CustomLayouts.actions) chooser.body.addView(chooser.button(tr(title)+if(action==id) "  ✓" else "") {
                action=id;updateAction();chooser.dismiss()
            }.apply { contentDescription=tr("Key action: %1\$s",tr(title)) },LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(6) })
            chooser.action(tr("Cancel")) { chooser.dismiss() };chooser.show()
        }
        updateAction()
        val secondary=field(tr("Secondary choices · one per line"),key.secondary.joinToString("\n"),true)
        secondary.maxLines=3
        fun choices(s:String)=s.split('\n').filter { it.isNotEmpty() }
        val validChoices=validator(secondary,tr("Use up to 32 choices")) { choices(it).size<=32 }
        box.addView(sheet.text(tr("Symbols, emoji, or text. Flick up for the first choice."),12f,sheet.muted).apply { setPadding(0,dp(6),0,dp(10)) })
        val widthRow=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        widthRow.addView(sheet.text(tr("Key width"),13f,sheet.muted),LinearLayout.LayoutParams(0,-2,1f))
        val widthLabel=sheet.text("${key.width}×",13f);widthRow.addView(widthLabel);box.addView(widthRow)
        var width=key.width
        box.addView(SeekBar(this).apply {
            max=30;progress=((key.width-.5f)*4).toInt();contentDescription=tr("Key width")
            progressTintList=android.content.res.ColorStateList.valueOf(sheet.accent);thumbTintList=android.content.res.ColorStateList.valueOf(sheet.accent)
            setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar:SeekBar,value:Int,user:Boolean) { if(user) { width=.5f+value*.25f;widthLabel.text="${width}×" } }
                override fun onStartTrackingTouch(bar:SeekBar) { }
                override fun onStopTrackingTouch(bar:SeekBar) { }
            })
        },LinearLayout.LayoutParams(-1,dp(44)))
        fun value():CustomLayouts.Key? {
            if(!validPrimary() || !validChoices()) return null
            return key.copy(primary=primary.text.toString(),secondary=choices(secondary.text.toString()),action=action,width=width)
        }
        fun replace(value:CustomLayouts.Key):List<List<CustomLayouts.Key>> {
            val rows=draft.rows.map { it.toMutableList() }
            if(original==null) rows[rowIndex].add(value) else rows[rowIndex][rows[rowIndex].indexOfFirst { it.id==key.id }]=value
            return rows
        }
        if(original!=null) {
            box.addView(sheet.text(tr("Move key"),12f,sheet.muted).apply { setPadding(0,dp(8),0,dp(6)) })
            val row=LinearLayout(this).apply { layoutDirection=View.LAYOUT_DIRECTION_LTR }
            val index=draft.rows[rowIndex].indexOfFirst { it.id==key.id }
            listOf(rowIndex to index-1,rowIndex to index+2,rowIndex-1 to index,rowIndex+1 to index).forEachIndexed { i,(r,c) ->
                val arrow=listOf("←","→","↑","↓")[i]
                row.addView(sheet.button(arrow) {
                    val value=value() ?: return@button
                    draft=draft.copy(rows=replace(value));sheet.dismiss();move(key.id,r,c)
                }.apply {
                    textSize=22f;contentDescription=tr("Move key %1\$s",arrow)
                    isEnabled=r in draft.rows.indices && (if(r!=rowIndex) draft.rows[r].size<CustomLayouts.maxKeys else if(i==0) index>0 else index<draft.rows[r].lastIndex)
                    alpha=if(isEnabled) 1f else .3f
                },LinearLayout.LayoutParams(0,dp(48),1f).apply { if(i>0) marginStart=dp(6) })
            }
            box.addView(row)
        }
        if(original==null) sheet.action(tr("Cancel")) { sheet.dismiss() }
        else sheet.action(tr("Delete key")) {
            sheet.dismiss();changed(draft.rows.map { row -> row.filter { it.id!=key.id } })
        }.apply { background=null;setTextColor(tint) }
        sheet.action(if(original==null) tr("Add key") else tr("Apply"),true) {
            val value=value() ?: return@action
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(primary.windowToken,0)
            selected=value.id;sheet.dismiss();changed(replace(value))
        }
        sheet.show()
    }
    override fun onSaveInstanceState(state:Bundle) {
        state.putBoolean("blank",blank)
        alternate?.let { state.putString("alternate",it.json().toString()) }
        state.putString("draft",draft.json().toString());state.putBoolean("dirty",dirty);super.onSaveInstanceState(state)
    }
}
