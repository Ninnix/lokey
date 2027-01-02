package org.lokey.app

import android.app.Instrumentation
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.InputDevice
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.SurroundingText
import android.widget.EditText
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object FastTypingChecks {
    fun run(test:Instrumentation,context:Context,includeTerminal:Boolean=true):JSONObject {
        val report=JSONObject()
        test.runOnMainSync {
            if(android.os.Build.VERSION.SDK_INT>=31) {
                val field=EditText(context).apply { setText("hello world");setSelection(5) }
                var reads=0
                val target=object:BaseInputConnection(field,true) {
                    override fun getEditable()=field.text
                    override fun getSurroundingText(before:Int,after:Int,flags:Int):SurroundingText? {
                        reads++;return super.getSurroundingText(before,after,flags)
                    }
                }
                val connection=EditorConnection(target,Handler(Looper.getMainLooper()))
                check(connection.getTextBeforeCursor(3,0).toString()=="llo")
                check(connection.getTextAfterCursor(3,0).toString()==" wo")
                check(connection.getSelectedText(0).isNullOrEmpty())
                check(Cursor.position(connection)==5)
                check(reads==1) { "One editor state required $reads remote reads" }
                check(connection.selectionMatches(5,5))
                val clipped=connection.getSurroundingText(1,2,0)!!
                check(clipped.text.toString()=="o w" && clipped.offset==4 && clipped.selectionStart==1)
                connection.commitText("!",1)
                check(!connection.selectionMatches(5,5))
                check(connection.getTextBeforeCursor(6,0).toString()=="hello!")
                check(connection.selectionMatches(6,6))
                check(reads==2) { "Mutation reused stale editor text" }
                connection.setSelection(0,5)
                check(connection.getSelectedText(0).toString()=="hello")
                check(Cursor.position(connection)==-1)
                check(reads==3)
                field.setText("external edit");field.setSelection(field.length());connection.invalidate()
                check(connection.getTextBeforeCursor(20,0).toString()=="external edit")
                connection.invalidate()
                report.put("atomic_reads_and_mutation_invalidation",true)
                field.setText("Ciao domnai");field.setSelection(field.length())
                connection.getTextBeforeCursor(240,0)
                field.setText("Ciao other");field.setSelection(field.length())
                val stale=Prediction.Result("Ciao domnai",listOf("domani"),FloatArray(26),"it",false,"domani")
                check(!Autocorrect().commit(connection," ",stale,true))
                check(field.text.toString()=="Ciao other") { "Cached validation replaced an external edit" }
                connection.invalidate();report.put("stale_correction_reads_fresh_editor",true)
                field.setText("typed ");field.setSelection(field.length())
                val correction=Autocorrect()
                check(correction.defer(connection," ",true)=="typed")
                val checked=reads
                check(!correction.finish(connection,null) && reads==checked) { "Empty correction queried the editor" }
                connection.invalidate();report.put("empty_correction_skips_editor_reads",true)
            }
            val sandbox=object:ContextWrapper(context) {
                override fun getSharedPreferences(name:String,mode:Int)=super.getSharedPreferences("fast-typing-$name",mode)
            }
            val store=sandbox.getSharedPreferences("lokey",0);store.edit().clear().commit()
            try {
                val prefs=Prefs(sandbox).apply { layout="qwerty";flow=true }
                val commands=mutableListOf<String>()
                val typed=StringBuilder()
                val view=KeyboardView(sandbox,prefs,object:KeyboardView.Listener {
                    override fun tool(name:String) { commands.add(name) }
                    override fun text(text:String) { typed.append(text) }
                    override fun delete() {};override fun enter() {};override fun cursor(delta:Int) {}
                    override fun voice(start:Boolean)=false;override fun cancelVoice() {};override fun nextKeyboard() {}
                    override fun candidate(word:String) {};override fun feedback(key:String,down:Boolean) {}
                })
                view.editor(false,"Done",false)
                view.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
                view.layout(0,0,1080,view.measuredHeight)
                @Suppress("UNCHECKED_CAST")
                val keys=KeyboardView::class.java.getDeclaredField("keys").apply { isAccessible=true }.get(view) as List<KeyboardView.Key>
                prefs.adaptive=true
                view.prediction(emptyList(),FloatArray(26).apply { this[1]=1f },true,"en")
                check(keys.any { it.rect!=it.anchor })
                view.adaptiveInput=false
                check(keys.all { it.rect==it.anchor }) { "Disabling adaptation left expanded keys" }
                view.prediction(emptyList(),FloatArray(26),false);view.adaptiveInput=true
                report.put("adaptive_selection_gate_rebuilds_geometry",true)
                val down=SystemClock.uptimeMillis()
                fun event(action:Int,vararg chars:Char) {
                    val props=chars.map { ch -> MotionEvent.PointerProperties().apply { id=when(ch) { ' ' -> 26;'.' -> 27;'?' -> 28;'#' -> 29;else -> ch-'a' };toolType=MotionEvent.TOOL_TYPE_FINGER } }.toTypedArray()
                    val coords=chars.map { ch -> keys.first { it.code==when(ch) {
                        ' ' -> "space";'?' -> "symbols";'#' -> "enter";else -> ch.toString()
                    } }.anchor.let { rect ->
                        MotionEvent.PointerCoords().apply { x=rect.centerX();y=rect.centerY();pressure=1f;size=1f }
                    } }.toTypedArray()
                    val e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,chars.size,props,coords,0,0,1f,1f,0,0,InputDevice.SOURCE_TOUCHSCREEN,0)
                    view.onTouchEvent(e);e.recycle()
                }
                val anchors=keys.map { android.graphics.RectF(it.anchor) }
                event(MotionEvent.ACTION_DOWN,'a')
                view.prediction(emptyList(),FloatArray(26).apply { this[1]=1f },true,"en")
                check(keys.map { it.rect }==anchors) { "Prediction moved keys under an active finger" }
                event(MotionEvent.ACTION_CANCEL,'a')
                check(keys.any { it.rect!=it.anchor }) { "Cancelled touch left adaptive geometry pending" }
                check(keys.map { it.anchor }==anchors) { "Prediction moved stationary letter anchors" }
                view.prediction(emptyList(),FloatArray(26),false)
                check(keys.all { it.rect==it.anchor }) { "Clearing priors left expanded geometry" }
                report.put("adaptive_geometry_freezes_and_flushes_after_cancel",true)
                var releases=0
                event(MotionEvent.ACTION_DOWN,'a')
                view.whenReleased { releases++ }
                check(releases==0)
                event(MotionEvent.ACTION_UP,'a')
                check(releases==1)
                event(MotionEvent.ACTION_DOWN,'b')
                view.whenReleased { releases++ }
                view.prediction(emptyList(),FloatArray(26),false)
                event(MotionEvent.ACTION_UP,'b')
                event(MotionEvent.ACTION_DOWN,'c')
                view.whenReleased { releases++ }
                event(MotionEvent.ACTION_CANCEL,'c')
                event(MotionEvent.ACTION_DOWN,'a');event(MotionEvent.ACTION_UP,'a')
                check(releases==1)
                typed.clear()
                report.put("late_suggestions_wait_for_release",true)
                repeat(100) {
                    event(MotionEvent.ACTION_DOWN,'a')
                    event(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),'a','b')
                    event(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),'a','b')
                    event(MotionEvent.ACTION_UP,'a')
                }
                check(typed.toString()=="ab".repeat(100)) { "Overlapping thumbs reversed or duplicated letters: $typed" }
                for(first in listOf(' ','.')) {
                    typed.clear()
                    repeat(100) {
                        event(MotionEvent.ACTION_DOWN,first)
                        event(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),first,'b')
                        event(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),first,'b')
                        event(MotionEvent.ACTION_UP,first)
                    }
                    check(typed.toString()=="${first}b".repeat(100)) { "Space or punctuation arrived after the next letter: $typed" }
                }
                typed.clear()
                check(!prefs.appShortcuts)
                for(ch in " #p.") {
                    event(MotionEvent.ACTION_DOWN,'?')
                    KeyboardView::class.java.getDeclaredMethod("hold",Int::class.javaPrimitiveType).apply {
                        isAccessible=true;invoke(view,28)
                    }
                    event(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),'?',ch)
                    event(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),'?',ch)
                    event(MotionEvent.ACTION_UP,'?')
                }
                check(commands==listOf("apps")) { "Unexpected tools: $commands" }
                check(typed.toString()=="p.")
                typed.clear()
                check(appRank("telegram","telegram")==0 && appRank("telegram","tel")==1 && appRank("telegram","gram")==2)
                check(appRank("telegram","tgm")==3 && appRank("telegram","gmt")==-1)
                view.superEnabled=false
                event(MotionEvent.ACTION_DOWN,'?')
                event(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),'?','b')
                event(MotionEvent.ACTION_CANCEL,'?','b')
                check(commands.size==1)
                view.superEnabled=true
                fun openTools() {
                    event(MotionEvent.ACTION_DOWN,'?')
                    KeyboardView::class.java.getDeclaredMethod("hold",Int::class.javaPrimitiveType).apply { isAccessible=true;invoke(view,28) }
                    event(MotionEvent.ACTION_UP,'?')
                }
                prefs.enableTool("clipboard",false)
                openTools()
                val menu=view.accessibilityNodeProvider.createAccessibilityNodeInfo(2000)!!
                check(menu.contentDescription==context.tr("Translate"))
                val menuBounds=android.graphics.Rect()
                menu.boundsIn(view,menuBounds)
                val secondRow=android.graphics.Rect()
                view.accessibilityNodeProvider.createAccessibilityNodeInfo(2003)!!.boundsIn(view,secondRow)
                val tools=keys.first { it.code=="symbols" }.rect
                check(menuBounds.left<tools.right && menuBounds.bottom<secondRow.top && secondRow.bottom<=tools.top)
                event(MotionEvent.ACTION_DOWN,' ');event(MotionEvent.ACTION_UP,' ')
                check(commands==listOf("apps","apps"))
                openTools();event(MotionEvent.ACTION_DOWN,'p');event(MotionEvent.ACTION_UP,'p')
                check(commands.size==2 && typed.toString()=="p")
                val symbols=keys.indexOfFirst { it.code=="symbols" }
                fun hint()=view.accessibilityNodeProvider.createAccessibilityNodeInfo(symbols)!!.contentDescription.toString()
                val superHint=context.tr("tools")+"/super"
                check(superHint in hint())
                prefs.enableTool("super_space",false)
                check(superHint !in hint())
                openTools();event(MotionEvent.ACTION_DOWN,' ');event(MotionEvent.ACTION_UP,' ')
                check(commands.size==2 && typed.toString()=="p ")
                report.put("tools_visibility_and_one_handed_super",true)
                prefs.appShortcuts=true
                check(superHint in hint())
                commands.clear()
                for(ch in "dbefcmst#") {
                    openTools()
                    view.accessibilityNodeProvider.createAccessibilityNodeInfo(2000)!!.boundsIn(view,menuBounds)
                    check(menuBounds.bottom<=keys.minOf { it.rect.top }+1)
                    event(MotionEvent.ACTION_DOWN,ch);event(MotionEvent.ACTION_UP,ch)
                }
                check(commands==listOf("apps","browser","email","files","calendar","maps","messages","terminal","terminal"))
                event(MotionEvent.ACTION_DOWN,'?')
                event(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),'?','b')
                event(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),'?','b')
                event(MotionEvent.ACTION_UP,'?')
                check(commands.size==10 && commands.last()=="browser" && typed.toString()=="p ")
                report.put("app_shortcuts_opt_in_and_top_row",true)
                val app=android.content.ComponentName(context,MainActivity::class.java)
                prefs.launched(app);prefs.launched(app)
                check(prefs.recentApps==listOf(app.flattenToString()))
                prefs.enableTool("super_space",true)
                prefs.launcher=false
                check(superHint !in hint() && prefs.recentApps.isEmpty())
                report.put("apps_off_disables_super",true)
                view.cancelTouches();report.put("overlapping_thumb_pairs",100).put("overlapping_space_pairs",100).put("overlapping_punctuation_pairs",100)
            } finally { store.edit().clear().commit() }
        }
        localPredictions(test,context)
        report.put("local_predictions_yield_to_touches",true)
        if(includeTerminal) report.put("terminal",terminal(test,context))
        return report
    }
    private fun localPredictions(test:Instrumentation,context:Context) {
        val sandbox=object:ContextWrapper(context) {
            override fun getFilesDir()=java.io.File(context.cacheDir,"fast-typing-model-free").apply { mkdirs() }
            override fun getSharedPreferences(name:String,mode:Int)=context.getSharedPreferences("fast-prediction-$name",mode)
        }
        val store=sandbox.getSharedPreferences("lokey",0);store.edit().clear().commit()
        var engine:Prediction?=null
        try {
            val prefs=Prefs(sandbox).apply { autocorrect=true }
            val warm=CountDownLatch(2)
            test.runOnMainSync { engine=Prediction(sandbox,prefs);engine.request("See you ") { warm.countDown() } }
            check(warm.await(15,TimeUnit.SECONDS))
            val done=CountDownLatch(2)
            test.runOnMainSync {
                var synchronous=false
                engine!!.request("See you tom") { synchronous=true;error("Superseded prediction was delivered") }
                check(!synchronous) { "Warm local prediction ran on the touch dispatch thread" }
                engine.request("See you tomo") { check(it.before=="See you tomo");done.countDown() }
            }
            check(done.await(15,TimeUnit.SECONDS))
        } finally {
            test.runOnMainSync { engine?.close() }
            store.edit().clear().commit()
        }
    }
    private fun terminal(test:Instrumentation,context:Context):JSONObject {
        fun shell(command:String)=android.os.ParcelFileDescriptor.AutoCloseInputStream(test.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText().trim() }
        val originalIme=shell("settings get secure default_input_method")
        val prefs=Prefs(context);val originalLayout=prefs.layout
        val oldNeovim=prefs.neovim;val setup=prefs.setupComplete;val target=prefs.translationTarget
        val events=ArrayList<KeyEvent>()
        var submitted=0
        var inputType=InputType.TYPE_NULL
        val output=StringBuilder();var reads=0;var arrows=0
        var legacyDeletes=0
        var activity:android.app.Activity?=null
        lateinit var field:View
        try {
            shell("ime enable ${context.packageName}/org.lokey.app.LokeyService")
            shell("ime set ${context.packageName}/org.lokey.app.LokeyService")
            test.runOnMainSync { prefs.setupComplete=true;prefs.layout="qwerty";prefs.neovim=true }
            activity=test.startActivitySync(android.content.Intent(context,MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            test.runOnMainSync {
                val host=activity!!
                field=object:View(host) {
                    init { isFocusableInTouchMode=true }
                    override fun onCheckIsTextEditor()=true
                    override fun onCreateInputConnection(info:android.view.inputmethod.EditorInfo):android.view.inputmethod.InputConnection {
                        info.inputType=inputType;info.imeOptions=EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_ACTION_DONE
                        if(inputType==InputType.TYPE_CLASS_TEXT) info.imeOptions=info.imeOptions or EditorInfo.IME_FLAG_NO_ENTER_ACTION
                        val raw=inputType==InputType.TYPE_NULL
                        return object:BaseInputConnection(this,raw) {
                            fun flush() { val content=editable ?: return;output.append(content);content.clear() }
                            override fun commitText(text:CharSequence?,position:Int):Boolean {
                                if(raw) { super.commitText(text,position);flush() } else output.append(text ?: "")
                                return true
                            }
                            override fun finishComposingText():Boolean { super.finishComposingText();flush();return true }
                            override fun deleteSurroundingText(before:Int,after:Int):Boolean {
                                if(raw) return super.deleteSurroundingText(before,after)
                                check(before==1 && after==0)
                                legacyDeletes++
                                if(output.isNotEmpty()) output.setLength(output.length-Character.charCount(Character.codePointBefore(output,output.length)))
                                return true
                            }
                            override fun getTextBeforeCursor(n:Int,flags:Int):CharSequence? { reads++;return super.getTextBeforeCursor(n,flags) }
                            override fun getTextAfterCursor(n:Int,flags:Int):CharSequence? { reads++;return super.getTextAfterCursor(n,flags) }
                            override fun getSelectedText(flags:Int):CharSequence? { reads++;return super.getSelectedText(flags) }
                            override fun getCursorCapsMode(types:Int):Int { reads++;return super.getCursorCapsMode(types) }
                            override fun getSurroundingText(before:Int,after:Int,flags:Int):SurroundingText? { reads++;return super.getSurroundingText(before,after,flags) }
                            override fun getExtractedText(request:android.view.inputmethod.ExtractedTextRequest?,flags:Int)=
                                android.view.inputmethod.ExtractedText().apply { text=output.toString();selectionStart=output.length;selectionEnd=output.length }
                            override fun performEditorAction(action:Int):Boolean { submitted=action;return true }
                            override fun sendKeyEvent(event:android.view.KeyEvent):Boolean {
                                events.add(KeyEvent(event))
                                if(event.action==android.view.KeyEvent.ACTION_DOWN) when(event.keyCode) {
                                    android.view.KeyEvent.KEYCODE_DEL -> if(output.isNotEmpty()) output.setLength(output.length-Character.charCount(Character.codePointBefore(output,output.length)))
                                    android.view.KeyEvent.KEYCODE_ENTER -> output.append('\n')
                                    android.view.KeyEvent.KEYCODE_DPAD_LEFT,android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> arrows++
                                }
                                return true
                            }
                        }
                    }
                }
                host.setContentView(field);field.requestFocus()
                host.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(field,0)
            }
            fun find(view:View):KeyboardView? {
                if(view is KeyboardView && view.isShown) return view
                if(view is android.view.ViewGroup) for(i in 0 until view.childCount) find(view.getChildAt(i))?.let { return it }
                return null
            }
            fun awaitKeyboard(type:Int):Pair<LokeyService,KeyboardView> {
                val until=SystemClock.uptimeMillis()+8000
                while(SystemClock.uptimeMillis()<until) {
                    var result:Pair<LokeyService,KeyboardView>?=null
                    test.runOnMainSync {
                        for(root in android.view.inspector.WindowInspector.getGlobalWindowViews()) {
                            val view=find(root) ?: continue
                            val listener=KeyboardView::class.java.getDeclaredField("listener").apply { isAccessible=true }.get(view) as? LokeyService ?: continue
                            if(listener.currentInputEditorInfo?.let { it.inputType==type && it.packageName==context.packageName }==true) {
                                result=listener to view;break
                            }
                        }
                    }
                    result?.let { return it }
                    SystemClock.sleep(30)
                }
                error("Terminal editor type $type did not receive the IME")
            }
            fun editingKeys(view:KeyboardView) {
                val nodes=view.accessibilityNodeProvider
                fun button(label:String):Int=(0..60).first { id ->
                    nodes.createAccessibilityNodeInfo(id)?.contentDescription?.toString()?.substringBefore(',')==label
                }
                fun tap(label:String) {
                    val bounds=android.graphics.Rect()
                    nodes.createAccessibilityNodeInfo(button(label))!!.boundsIn(view,bounds)
                    val now=SystemClock.uptimeMillis()
                    for(action in listOf(MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP)) {
                        val event=MotionEvent.obtain(now,now,action,bounds.exactCenterX(),bounds.exactCenterY(),0)
                        view.onTouchEvent(event);event.recycle()
                    }
                }
                check(button(context.tr("Enter"))>button("Tab"))
                events.clear()
                tap("Esc");tap("Tab");tap("Ctrl")
                check(nodes.createAccessibilityNodeInfo(button("Ctrl"))!!.checkedState)
                tap("c");tap("←");tap("↓");tap("↑");tap("→")
                val codes=listOf(KeyEvent.KEYCODE_ESCAPE,KeyEvent.KEYCODE_TAB,KeyEvent.KEYCODE_C,
                    KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_DPAD_DOWN,KeyEvent.KEYCODE_DPAD_UP,KeyEvent.KEYCODE_DPAD_RIGHT)
                check(events.map { it.keyCode }==codes.flatMap { listOf(it,it) }) { events.toString() }
                events.forEachIndexed { index,event ->
                    check(event.action==index%2 && event.isCtrlPressed==(event.keyCode==KeyEvent.KEYCODE_C))
                }
            }
            val (ime,keyboard)=awaitKeyboard(InputType.TYPE_NULL)
            test.runOnMainSync {
                check(keyboard.rawInput && !keyboard.adaptiveInput)
                editingKeys(keyboard)
                arrows=0
                val shot=android.graphics.Bitmap.createBitmap(keyboard.width,keyboard.height,android.graphics.Bitmap.Config.ARGB_8888)
                keyboard.draw(android.graphics.Canvas(shot))
                context.openFileOutput("neovim.png",Context.MODE_PRIVATE).use { shot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
                shot.recycle()
                reads=0;ime.text("ab😀");ime.delete();check(output.toString()=="ab")
                ime.text("c");ime.enter();ime.cursor(-1);ime.cursor(1)
                check(output.toString()=="abc\n" && arrows==2)
                check(reads==0) { "Raw typing made $reads editor reads" }
                output.clear();prefs.layout="korean"
                ime.text("ㄱ");ime.text("ㅏ");ime.text(" ")
                check(output.toString()=="가 ") { "Raw input lost Hangul composition: $output" }
                ime.delete();ime.text("ㄱ");ime.delete()
                check(output.toString()=="가") { "Deleting composition removed committed terminal text: $output" }
                prefs.layout="intl";ime.text("'");ime.delete()
                check(output.toString()=="가")
                ime.text("'");ime.text("e")
                check(output.toString()=="가é") { "Raw input lost dead-key composition: $output" }
                prefs.layout="qwerty";output.clear();inputType=InputType.TYPE_CLASS_TEXT
                field.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java).restartInput(field)
            }
            val (textIme,textKeyboard)=awaitKeyboard(InputType.TYPE_CLASS_TEXT)
            test.runOnMainSync {
                check(!textKeyboard.rawInput)
                editingKeys(textKeyboard)
                textIme.text("ab😀");textIme.delete();textIme.delete()
                check(output.toString()=="a" && legacyDeletes==2) { "Terminal text connection did not delete once per tap: $output" }
            }
            test.runOnMainSync {
                textIme.enter()
                check(output.toString()=="a\n" && submitted==0)
                inputType=InputType.TYPE_CLASS_NUMBER
                field.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java).restartInput(field)
            }
            val (numberIme,pad)=awaitKeyboard(InputType.TYPE_CLASS_NUMBER)
            test.runOnMainSync {
                val labels=(0..23).mapNotNull { pad.accessibilityNodeProvider.createAccessibilityNodeInfo(it)?.contentDescription?.toString()?.substringBefore(',') }
                check(context.tr("Done") in labels && "Esc" !in labels)
                numberIme.enter()
                check(submitted==EditorInfo.IME_ACTION_DONE)
            }
            val hostType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            test.runOnMainSync {
                inputType=hostType;submitted=0;output.clear()
                field.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java).restartInput(field)
            }
            val (hostIme,keys)=awaitKeyboard(hostType)
            val setupIntent=MainActivity.translationSetup(context,Translation.initial(context,prefs))
            test.runOnMainSync {
                fun findControl(view:View,label:String):View? {
                    if(view.contentDescription==context.tr(label)) return view
                    if(view is android.view.ViewGroup) for(i in 0 until view.childCount) findControl(view.getChildAt(i),label)?.let { return it }
                    return null
                }
                fun control(label:String)=checkNotNull(findControl(keys.rootView,label)) { label }
                fun action(label:String):Int {
                    val nodes=keys.accessibilityNodeProvider
                    val name=context.tr(label)
                    return (0..60).first { nodes.createAccessibilityNodeInfo(it)?.contentDescription?.startsWith(name)==true }
                }
                action("Done")
                if(setupIntent==null) {
                    hostIme.tool("translate")
                    val source=control("Translation source") as LocalEditor
                    keys.accessibilityNodeProvider.performAction(action("Enter"),android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,null)
                    check(source.text.toString()=="\n" && submitted==0 && output.isEmpty())
                    control("Choose translation language").performClick()
                    val search=control("Search languages") as LocalEditor
                    search.setText("jap")
                    check(!keys.speechAllowed)
                    keys.accessibilityNodeProvider.performAction(action("Search"),android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,null)
                    check(prefs.translationTarget=="Japanese" && source.text.toString()=="\n" && submitted==0)
                    action("Enter")
                    control("Close translation").performClick()
                    action("Done")
                } else check(setupIntent.getStringExtra("page")=="models" && setupIntent.getStringExtra("suggestModel")=="translate")
                if(prefs.launcher) {
                    hostIme.tool("apps")
                    val query=control("Search apps") as LocalEditor
                    hostIme.text("lokeyx");hostIme.delete()
                    check(query.text.toString()=="lokey" && !keys.speechAllowed)
                    for(label in listOf("↓","↑","Esc")) {
                        check(keys.accessibilityNodeProvider.performAction(action(label),android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,null))
                    }
                    check(output.isEmpty() && submitted==0 && !keys.searchingApps)
                    action("Done")
                }
            }
            return JSONObject().put(if(setupIntent==null) "translation_enter_and_search" else "translation_setup_intent",true)
                .put("enter_and_done",true).put("neovim_keys",true).put("plain_editor_reads",0).put("unicode_backspace",true).put("enter_and_arrows",true)
                .put("hangul_composition",true).put("dead_keys_and_pending_delete",true).put("text_connection_backspaces",legacyDeletes)
        } finally {
            test.runOnMainSync { prefs.translationTarget=target;prefs.neovim=oldNeovim;prefs.setupComplete=setup;prefs.layout=originalLayout;activity?.finish() }
            shell("ime set $originalIme")
        }
    }
}
