package org.lokey.app

import android.Manifest
import android.content.Intent
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.Toast
import android.widget.LinearLayout
import android.view.KeyEvent
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher

class LokeyService : InputMethodService(), KeyboardView.Listener {
    private lateinit var prefs: Prefs
    private lateinit var feedback: Feedback
    private lateinit var prediction: Prediction
    private lateinit var stats: TypingStats
    private lateinit var voice: Voice
    private lateinit var floatingSpeech:FloatingSpeech
    private val keyboardLocation=IntArray(2)
    private fun updateFloatingSpeech() {
        if(!::floatingSpeech.isInitialized) return
        keyboard?.getLocationOnScreen(keyboardLocation)
        val show=inputVisible && prefs.oneTapSpeech && !privateField && !keyboardPanelOpen
        keyboard?.floatingSpeech=floatingSpeech.update(show,recording,processing,keyboard?.recordingPaused==true,keyboardLocation[1])
    }
    private lateinit var translation:Translation
    private lateinit var history:ClipboardHistory
    private lateinit var learning:UsageLearning
    private val learningDraft=UsageDraft()
    private var learningCaret=-1
    private fun resetLearning() { learningDraft.clear();learningCaret=-1 }
    private fun learningField(readOnly:Boolean=false):Boolean {
        val info=currentInputEditorInfo ?: return false
        if(screenActive && !(readOnly && prediction.hasConversation)) return false
        return prefs.learning && !privateField && toolMode.isEmpty() && !speedTestEditor() && inputLayout().wordSpaces &&
            inputLayout().composer in listOf("","dead") && UsageLearning.allowed(info.inputType,info.imeOptions)
    }
    private fun learningScope()=UsageLearning.scope(prefs.layout,displayedPrediction?.language ?: ModelLanguages.code(inputHint() ?: "English"))
    private lateinit var root:ImeLayout
    private var toolMode=""
    private var launcher:AppLauncher?=null
    private val keyboardPanelOpen get()=when(toolMode) { "apps","languages","layouts","clipboard","emoji" -> true;else -> false }
    private var editorAction="↵"
    private var translationBar:TranslationBar?=null
    private var sourceEditor:LocalEditor?=null
    private var translationBack:OnBackInvokedCallback?=null
    private var translationTarget:TranslationTarget?=null
    private var languagePicker:TranslationLanguages?=null
    private var outputPaused=false
    private val main=android.os.Handler(android.os.Looper.getMainLooper())
    private val localRefresh=Runnable { refresh() }
    private var lastInputRefresh=0L
    private var inputRefreshUrgent=false
    private val inputRefresh=object:Runnable {
        override fun run() {
            if(!inputVisible) { inputRefreshUrgent=false;return }
            val delay=lastInputRefresh+32-android.os.SystemClock.uptimeMillis()
            // Editor reads are synchronous; leave room for the next letter in a burst.
            if(!inputRefreshUrgent && delay>0) keyboard?.postOnAnimationDelayed(this,delay)
            else refresh()
        }
    }
    private var editorConnection:EditorConnection?=null
    private fun scheduleRefresh(urgent:Boolean=false) {
        val view=keyboard ?: return
        inputRefreshUrgent=inputRefreshUrgent || urgent
        view.forgetReleased()
        view.removeCallbacks(inputRefresh);view.postOnAnimation(inputRefresh)
    }
    private fun editor():LocalEditor?=when(toolMode) {
        "apps" -> launcher?.search
        "languages" -> languagePicker?.search
        else -> sourceEditor
    }
    private fun connection():InputConnection? {
        editor()?.let { return it.connection }
        val input=currentInputConnection ?: return null
        if(android.os.Build.VERSION.SDK_INT<31) return input
        if(editorConnection?.target!==input) { editorConnection?.invalidate();editorConnection=EditorConnection(input,main) }
        return editorConnection
    }
    private fun rawEditor()=editor()==null && currentInputEditorInfo?.inputType?.and(InputType.TYPE_MASK_CLASS)==InputType.TYPE_NULL
    private fun numberField()=editor()==null && currentInputEditorInfo?.inputType?.and(InputType.TYPE_MASK_CLASS) in listOf(InputType.TYPE_CLASS_NUMBER,InputType.TYPE_CLASS_PHONE)
    private var translationResult:Translation.Result?=null
    private var translationSource:String?=null
    private lateinit var direction:Translation.Direction
    private var choosingSource=false
    private var lastClipboardStamp=-1L
    private val deadKeys=DeadKeys()
    private var deadConnection:InputConnection?=null
    private var deadBefore=""
    private var deadAfter=""
    private var deadSelection=""
    private fun validDead():Boolean {
        val input=deadConnection ?: return false
        return input===connection() && input.getTextBeforeCursor(128,0)?.toString()==deadBefore &&
            input.getTextAfterCursor(80,0)?.toString()==deadAfter && input.getSelectedText(0)?.toString().orEmpty()==deadSelection
    }
    private fun clearDead(commit:Boolean=false) {
        if(commit && deadKeys.pending.isNotEmpty() && validDead()) deadConnection?.commitText(deadKeys.pending,1)
        deadKeys.clear();deadConnection=null
    }
    private val layoutListener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { _,key ->
        if(key=="split_landscape") {
            keyboard?.updateGeometry();keyboardBackground();refresh()
        }
        if(key=="launcher" || key=="tool_super_space" || key=="app_shortcuts") {
            if(!prefs.launcher && toolMode=="apps") endTool()
            keyboard?.cancelTouches()
        }
        if(key=="neovim") keyboard?.neovim=prefs.neovim && toolMode.isEmpty()
        if(key=="number_row" || key=="language_switch_key") keyboard?.updateGeometry()
        if(key=="spacebar_action") keyboard?.updateSpacebar()
        if(key==EmojiHistory.key || key=="learning") keyboard?.updateEmojiShortcuts()
        if(key=="keyboard_theme") { keyboardBackground();keyboard?.invalidate() }
        if(key=="multi_word") { requestedPrediction=null;refresh() }
        if(key in listOf("learning","learning_revision","one_tap_speech","adaptive","autocorrect","model")) {
            resetLearning();clearPrediction()
            if(screenActive && key!="model") watchScreen()
            refresh();keyboard?.invalidate()
        }
        if(key==null || key.startsWith("screen_") || key=="model" || key=="setup_language" || key.startsWith("translation_")) {
            clearScreenTranslation()
            watchScreen();refresh()
        }
        if(key in listOf("layout","setup_language") && keyboard!=null) {
            resetLearning()
            clearDead(true)
            resetComposition();clearGlide();correction.reset();clearPrediction()
            if(screenActive && key=="layout") watchScreen()
            currentInputEditorInfo?.let { info ->
                keyboard?.editor(info.inputType,editorAction,
                    !rawEditor() && inputLayout().automaticCaps && (connection()?.getCursorCapsMode(info.inputType) ?: 0)!=0,decimalSeparator(info))
            }
            keyboard?.requestLayout();refresh()
        }
    }
    private val clipboardListener=ClipboardManager.OnPrimaryClipChangedListener { captureClipboard() }
    private var composeDraft=""
    private var composeMethod=""
    private var composeBefore=""
    private var composeAfter=""
    private var composeConnection:InputConnection?=null
    private var composeChoices=emptyList<String>()
    private var composeReady=""
    private var composePage=0
    private var composeWaiting=false
    private val composeQueued=ArrayList<String?>()
    private var screenTranslation:ScreenTranslation?=null
    private var screenActive=false
    private var screenPending=false
    private fun watchScreen() {
        val editor=if(inputVisible && !privateField && toolMode.isEmpty() && !recording && !processing) currentInputEditorInfo else null
        ScreenContext.watch(prefs,editor,::screenChanged)
    }
    internal fun screenChanged(label:String,text:String?) {
        screenActive=label.isNotEmpty()
        screenPending=screenActive && text==null
        keyboard?.contextLabel=label
        if(screenActive && prefs.screenTranslation && ::root.isInitialized) {
            val strip=screenTranslation ?: ScreenTranslation(this,prefs,translation).also {
                ModelNotice.hide(root)
                screenTranslation=it
                root.addView(it,0,LinearLayout.LayoutParams(-1,dp(60)))
            }
            strip.update(text)
        } else clearScreenTranslation()
        resetLearning();clearGlide();correction.reset();editorConnection?.invalidate()
        clearPrediction(text.orEmpty())
        if(text!=null) refresh()
    }
    private fun clearScreenTranslation() {
        screenTranslation?.let { it.update(null);root.removeView(it) }
        screenTranslation=null
    }
    private fun speedTestEditor()=currentInputEditorInfo?.let { it.packageName==packageName && it.privateImeOptions=="org.lokey.app.speedtest" }==true
    private fun statsAllowed()=stats.enabled && !screenActive && !privateField && toolMode.isEmpty() && !speedTestEditor()
    private fun inputLayout()=prefs.currentLayout
    private fun inputHint()=if(speedTestEditor()) ModelLanguages.selected(this,prefs).name else ModelLanguages.inputHint(this,prefs)
    private fun composeKind()=if(toolMode=="languages" || privateField) "" else inputLayout().composer
    private fun phonetic()=KeyboardLayouts.all.any { it.composer==composeMethod.ifEmpty { composeKind() } && it.phonetic }
    private fun wubiLookup()=Composers.wubi(composeMethod) && composeDraft.startsWith("z",true)
    private fun fullWubiCode()=composeDraft.length==4 && Composers.wubi(composeMethod) && !wubiLookup()
    private fun unspaced()=toolMode!="languages" && !inputLayout().wordSpaces
    private fun displayComposition(final:Boolean=false)=Composers.display(composeMethod.ifEmpty { composeKind() },composeDraft,final)
    private fun compositionChoice()=composeChoices.getOrNull(composePage) ?: displayComposition(true)
    private fun dictionary()=Phonetic.shared(this,KeyboardLayouts.all.first { it.composer==composeMethod.ifEmpty { composeKind() } }.dictionary)
    private fun validComposition():Boolean {
        val input=composeConnection ?: return false
        val shown=displayComposition()
        return input===connection() && input.getTextBeforeCursor(composeBefore.length+shown.length,0)?.toString()==composeBefore+shown &&
            input.getTextAfterCursor(80,0)?.toString()==composeAfter && input.getSelectedText(0).isNullOrEmpty()
    }
    private fun resetComposition(finalize:Boolean=true) {
        if(composeConnection===connection()) {
            if(finalize && composeDraft.isNotEmpty() && validComposition()) {
                val final=displayComposition(true)
                if(final!=displayComposition()) composeConnection?.commitText(final,1)
            }
            composeConnection?.finishComposingText()
        }
        composeDraft="";composeMethod="";composeConnection=null;composeChoices=emptyList();composeReady="";composePage=0;composeWaiting=false;composeQueued.clear()
        keyboard?.moreCandidates=false
    }
    private fun showComposition() {
        displayedPrediction=null
        keyboard?.let { view ->
            val limit=view.suggestionCount
            view.moreCandidates=composeChoices.size>limit
            view.prediction(composeChoices.drop(composePage).take(limit).ifEmpty { listOf(displayComposition(true)) },FloatArray(26),false)
        }
    }
    private fun chooseComposition(value:String) {
        val queued=composeQueued.toList()
        if(validComposition()) composeConnection?.commitText(value,1)
        resetComposition(false);refresh()
        queued.forEach { if(it==null) enter() else text(it) }
    }
    private fun composeInput(value:String) {
        val input=connection() ?: return
        if(composeDraft.isNotEmpty() && !validComposition()) resetComposition(false)
        if(composeDraft.isEmpty()) {
            composeMethod=composeKind()
            clearGlide();correction.reset();clearPrediction()
            composeConnection=input;composeBefore=input.getTextBeforeCursor(128,0)?.toString().orEmpty();composeAfter=input.getTextAfterCursor(80,0)?.toString().orEmpty()
            if(toolMode=="translate" && phonetic()) { translation.cancel();translationSource=null }
        }
        if(composeDraft.length>=128) { resetComposition();composeInput(value);return }
        composeDraft+=value;composeReady="";composeChoices=emptyList();composePage=0
        if(!input.setComposingText(displayComposition(),1)) { resetComposition(false);return }
        if(phonetic()) requestComposition() else refresh()
    }
    private fun requestComposition() {
        val draft=composeDraft
        val method=composeMethod
        val lookup=wubiLookup()
        val converted=displayComposition(true)
        val query=when {
            lookup -> draft.drop(1)
            method=="japanese" -> Japanese.hiragana(converted)
            else -> draft
        }
        showComposition()
        val decoder=if(lookup) Phonetic.shared(this) else dictionary()
        decoder.request(query) { choices ->
            if(composeDraft!=draft || composeMethod!=method || !validComposition()) return@request
            composeReady=draft;composePage=0
            composeChoices=when {
                method=="pinyin" || lookup -> {
                    val chinese=choices.filter { it!=query }
                    chinese.take(1)+draft+chinese.drop(1)
                }
                method=="japanese" -> {
                    val first=if(draft.firstOrNull()?.isUpperCase()==true) converted else choices.firstOrNull() ?: converted
                    val ordered=(listOf(first)+choices+converted+draft).distinct()
                    (ordered.take(2)+converted+ordered.drop(2)).distinct()
                }
                method=="hindi_phonetic" -> (choices.filter { it!=draft }+converted+draft).distinct()
                else -> choices
            }
            // Ambiguous four-key codes stay available for selection until the next code starts.
            if(composeWaiting || fullWubiCode() && choices.size==2 && choices.first()!=draft)
                chooseComposition(compositionChoice())
            else showComposition()
        }
    }
    override fun moreCandidates() {
        val limit=keyboard?.suggestionCount ?: 3
        if(composeChoices.size>limit) { composePage=(composePage+limit).let { if(it>=composeChoices.size) 0 else it };showComposition() }
    }
    private var keyboard: KeyboardView? = null
    private val correction = Autocorrect()
    private data class PendingGlide(val connection: InputConnection, val before: String, val after: String, val caret: Int, val session: Int, var suffix: String = "")
    private var pendingGlide: PendingGlide? = null
    private data class QueuedGlide(val points: List<Glide.Point>, val centers: Map<Char, Glide.Point>, val caseMode: Int)
    private val glideQueue = java.util.ArrayDeque<QueuedGlide>()
    private var glideBefore = ""
    private var glideAfter = ""
    private var glideWords = emptyList<String>()
    private var glideInserted = ""
    private var autoSpace: String? = null
    private var displayedPrediction:Prediction.Result?=null
    private var requestedPrediction:String?=null
    private var requestedNeural=false
    private var requestedSuggestions=0
    private fun clearPrediction(screen:String="") {
        requestedPrediction=null;displayedPrediction=null
        prediction.clear(screen);keyboard?.prediction(emptyList(),FloatArray(26),false)
    }
    private fun clearGlide() { pendingGlide = null; glideQueue.clear(); glideWords = emptyList(); autoSpace = null }
    private var privateField = false
    private var inputVisible=false
    private var recording = false
    private var processing = false
    private var session = 0
    private var voiceConnection: InputConnection? = null
    private var voiceSession = 0
    private var selectionStart = -1
    private var selectionEnd = -1
    override fun onCreate() {
        setTheme(R.style.ImeTheme)
        super.onCreate()
        prefs = Prefs(this); feedback = Feedback(this, prefs); prediction = Prediction(this, prefs); voice = Voice(this)
        stats=TypingStats.shared(this)
        floatingSpeech=FloatingSpeech(this,prefs,{
            if(voice(true)) keyboard?.lockRecording()
        },{ voice(false) },{ pauseVoice(it) })
        translation=Translation(this);history=ClipboardHistory(this)
        learning=UsageLearning.shared(this)
        getSystemService(ClipboardManager::class.java).addPrimaryClipChangedListener(clipboardListener)
        getSharedPreferences("lokey",MODE_PRIVATE).registerOnSharedPreferenceChangeListener(layoutListener)
    }
    override fun onCreateInputView(): View {
        clearScreenTranslation()
        root=ImeLayout(this)
        keyboard=KeyboardView(this,prefs,this,allowLayoutSwitch=true).apply { addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ -> updateFloatingSpeech() } };renderTool()
        return root
    }
    override fun onConfigurationChanged(newConfig:Configuration) {
        super.onConfigurationChanged(newConfig);keyboardBackground();refresh()
    }
    override fun onComputeInsets(outInsets:Insets) {
        super.onComputeInsets(outInsets)
        if(::root.isInitialized) root.launcherInsets(outInsets)
    }
    private fun keyboardBackground() {
        if(!::root.isInitialized) return
        val split=keyboard?.let { it.parent===root && it.split }==true
        val color=KeyboardTheme.colors(prefs).background
        root.background(color,split)
        window?.window?.let { AppWindow.keyboard(it,color,split || launcher!=null) }
    }
    private fun dp(value:Int)=(value*resources.displayMetrics.density).toInt()
    private fun changeDirection(pair:Translation.Direction) {
        translation.cancel();translationSource=null;translationResult=null
        direction=pair
        TinyTranslate.download(applicationContext,pair)
        toolMode="translate";clearGlide();correction.reset();renderTool();refresh()
    }
    private fun renderTool() {
        if(!::root.isInitialized) return
        clearScreenTranslation()
        root.removeAllViews();translationBar=null;languagePicker=null;launcher=null
        keyboard?.superEnabled=toolMode.isEmpty() || toolMode=="apps"
        keyboard?.searchingApps=toolMode=="apps"
        keyboard?.suggestionsVisible=toolMode!="languages" && toolMode!="apps"
        keyboard?.neovim=prefs.neovim && toolMode.isEmpty()
        keyboard?.forceLatin=toolMode=="languages"
        val height=dp((if(resources.configuration.screenWidthDp>resources.configuration.screenHeightDp) 260 else 325)*prefs.height/100)
        when(toolMode) {
            "apps" -> {
                val panel=AppLauncher(this,prefs) { launchApp(Intent.makeMainActivity(it),it) }
                launcher=panel;root.addView(panel)
                keyboard?.let { root.addView(it,LinearLayout.LayoutParams(-1,-2)) }
                root.addView(panel.recentStrip)
                panel.search.requestFocus()
            }
            "layouts" -> {
                val panel=LayoutTool(this,prefs) { toolMode=if(sourceEditor!=null) "translate" else "";renderTool();refresh() }
                root.addView(panel,LinearLayout.LayoutParams(-1,height))
                updateFloatingSpeech()
            }
            "clipboard" -> root.addView(ClipboardPanel(this,prefs,history,{
                if(sourceEditor!=null) { toolMode="translate";renderTool();refresh() } else endTool()
            },{ paste(it) }),LinearLayout.LayoutParams(-1,height))
            "emoji" -> root.addView(EmojiPanel(this,prefs,{
                toolMode=if(sourceEditor!=null) "translate" else "";renderTool();refresh()
            },::text),LinearLayout.LayoutParams(-1,height))
            "languages" -> {
                val picker=TranslationLanguages(this,prefs,direction,choosingSource,{ toolMode="translate";renderTool();refresh() }) { language ->
                    val pair=direction.choose(choosingSource,language,ModelLanguages.selected(this,prefs).name)
                    if(!choosingSource) prefs.translationTarget=pair.target
                    changeDirection(pair)
                }
                languagePicker=picker
                val filter=picker.search.changed
                picker.search.changed={ filter?.invoke();main.removeCallbacks(localRefresh);main.post(localRefresh) }
                root.addView(picker,LinearLayout.LayoutParams(-1,dp(190)+height*48/325))
                keyboard?.let { root.addView(it,LinearLayout.LayoutParams(-1,-2)) }
                picker.search.requestFocus()
            }
            else -> {
                sourceEditor?.takeIf { toolMode=="translate" }?.let { source ->
                    val bar=TranslationBar(this,prefs,source,direction,{ from ->
                        if(!recording && !processing) {
                            choosingSource=from;translation.cancel();translationSource=null;translationResult=null
                            clearGlide();correction.reset();toolMode="languages";renderTool();refresh()
                        }
                    },{
                        if(!recording && !processing) changeDirection(direction.swapped())
                    },{ endTool() },{
                        if(outputPaused) translationTarget=currentInputConnection?.let { TranslationTarget.capture(it) }
                        outputPaused=false;translationSource=null;updateTranslation()
                    },{
                        translationSource=null;updateTranslation()
                    })
                    translationBar=bar;root.addView(bar)
                    translationResult?.let { bar.update(it) }
                    source.requestFocus()
                }
                keyboard?.let { root.addView(it,LinearLayout.LayoutParams(-1,-2)) }
            }
        }
        watchScreen()
        keyboardBackground()
    }
    // Predictive Back can dismiss the whole IME without sending KEYCODE_BACK.
    private fun watchTranslationBack(source:LocalEditor?) {
        if(android.os.Build.VERSION.SDK_INT<33) return
        val dispatcher=window?.onBackInvokedDispatcher ?: return
        translationBack?.let { dispatcher.unregisterOnBackInvokedCallback(it) }
        translationBack=if(source==null) null else OnBackInvokedCallback {
            if(inputVisible && sourceEditor===source) backTool()
        }.also { dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY,it) }
    }
    private fun backTool() {
        val layouts=root.getChildAt(0) as? LayoutTool
        if(layouts!=null) layouts.back()
        else if(sourceEditor!=null && toolMode!="translate") { toolMode="translate";renderTool();refresh() }
        else endTool()
    }
    private fun endTool(update:Boolean=true) {
        resetLearning()
        clearDead()
        resetComposition()
        if(toolMode=="apps") keyboard?.resetLayer()
        toolMode=""
        if(sourceEditor!=null) {
            watchTranslationBack(null)
            if(recording || processing) cancelVoice()
            editorConnection?.invalidate()
        }
        translation.cancel();sourceEditor?.changed=null;sourceEditor=null;translationTarget=null;translationResult=null;translationSource=null;outputPaused=false
        main.removeCallbacks(localRefresh);clearGlide();correction.reset()
        renderTool();if(update) refresh()
    }
    private fun launchApp(intent:Intent,recent:android.content.ComponentName?=null) {
        val token=session
        val launch=Runnable {
            if(!inputVisible || session!=token || !prefs.launcher) return@Runnable
            try {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
                if(recent!=null) prefs.launched(recent)
            } catch(_:android.content.ActivityNotFoundException) {
                message(tr("No matches"))
            } catch(_:SecurityException) {
                message(tr("No matches"))
            }
        }
        if(toolMode!="apps") { launch.run();return }
        // Submit a frame without the search panel before Android snapshots this task.
        endTool()
        if(android.os.Build.VERSION.SDK_INT>=29 && root.isHardwareAccelerated) {
            root.viewTreeObserver.registerFrameCommitCallback(launch)
            root.invalidate()
        } else root.postOnAnimation { root.post(launch) }
    }
    override fun tool(name:String) {
        if(privateField && name!="layout" && name!="emoji") { message(tr("Unavailable in private fields"));return }
        if(recording || processing) { message(tr("Finish recording first"));return }
        val apps=name=="apps"
        if(toolMode=="apps" && !apps) return
        if(apps && (!prefs.launcher || toolMode.isNotEmpty() && toolMode!="apps")) return
        resetLearning()
        clearDead(true);resetComposition();clearGlide();correction.reset()
        if(apps) {
            if(toolMode=="apps") { endTool();return }
            clearPrediction();keyboard?.resetLayer()
            toolMode="apps";renderTool();refresh()
        }
        else if(name=="clipboard") { translation.cancel();translationSource=null;toolMode="clipboard";captureClipboard();renderTool() }
        else if(name=="layout") { translation.cancel();translationSource=null;toolMode="layouts";renderTool() }
        else if(name=="emoji") { translation.cancel();translationSource=null;toolMode="emoji";renderTool();refresh() }
        else if(name=="translate") {
            if(sourceEditor==null) {
                direction=Translation.initial(this,prefs)
                MainActivity.translationSetup(this,direction)?.let { startActivity(it);return }
                translationTarget=currentInputConnection?.let { TranslationTarget.capture(it) }
                if(translationTarget==null) { message(tr("This app does not support translation editing"));return }
                sourceEditor=LocalEditor(this).apply {
                    setText(translationTarget!!.source);setSelection(length())
                    changed={ main.removeCallbacks(localRefresh);main.post(localRefresh) }
                }
                watchTranslationBack(sourceEditor)
            }
            toolMode="translate";translationSource=null;renderTool();refresh()
        }
        else if(prefs.launcher && prefs.appShortcuts && toolMode.isEmpty()) {
            val app=AppShortcut.entries.firstOrNull { it.command==name } ?: return
            if(app==AppShortcut.Terminal && currentInputEditorInfo?.packageName==AppShortcut.oma) {
                // OmaLauncher's terminal is private. Let its focused activity handle Super+T.
                editingKey(KeyEvent.KEYCODE_T,KeyEvent.META_META_ON or KeyEvent.META_META_LEFT_ON)
            } else app.intent(packageManager)?.let { launchApp(it) } ?: message(tr("No matches"))
        }
    }
    private fun captureClipboard() {
        if(privateField || !::history.isInitialized) return
        val manager=getSystemService(ClipboardManager::class.java)
        val stamp=try { manager.primaryClipDescription?.timestamp } catch(_:SecurityException) { null } ?: return
        if(stamp==lastClipboardStamp) return
        ClipboardHistory.current(this)?.let {
            history.add(it);lastClipboardStamp=stamp
            if(::root.isInitialized) (root.getChildAt(0) as? ClipboardPanel)?.refresh()
        }
    }
    private fun practice() {
        if(currentInputEditorInfo?.privateImeOptions=="org.lokey.app.speedtest") currentInputConnection?.performPrivateCommand("org.lokey.app.PASTE",null)
    }
    private fun paste(value:String) {
        if(privateField) return
        resetLearning();clearGlide();correction.reset();practice();connection()?.commitText(value,1);feedback.tap()
        if(sourceEditor!=null) { toolMode="translate";renderTool() }
        refresh()
    }
    private fun updateTranslation() {
        if(!inputVisible || toolMode!="translate" || privateField || recording || processing || composeDraft.isNotEmpty() && phonetic()) return
        val host=currentInputConnection ?: return
        val source=sourceEditor?.text?.toString() ?: return
        if(translationSource==source) return
        val pair=direction
        translationSource=source;translationResult=null
        val token=session
        translation.request(source,pair.target,pair.from) { result ->
            if(token!=session || toolMode!="translate" || host!==currentInputConnection || pair!=direction ||
                source!=sourceEditor?.text?.toString()) return@request
            var shown=result
            if(result.error==null && (result.text.isNotEmpty() || source.isEmpty())) {
                if(!outputPaused) {
                    practice()
                    if(translationTarget?.write(host,result.text)!=true) outputPaused=true
                }
            }
            if(outputPaused) shown=result.copy(error=tr("App cursor moved. Retry to insert at the new position."))
            translationResult=shown;translationBar?.update(shown)
        }
    }
    override fun onEvaluateFullscreenMode() = false
    override fun onStartInput(info: EditorInfo, restarting: Boolean) {
        super.onStartInput(info, restarting)
        inputVisible=false;watchScreen();floatingSpeech.hide();keyboard?.floatingSpeech=false
        keyboard?.removeCallbacks(inputRefresh);lastInputRefresh=0;inputRefreshUrgent=false
        editorConnection?.invalidate();editorConnection=null
        endTool(false)
        session++; clearGlide(); cancelVoice(); clearPrediction(); correction.reset()
        selectionStart = info.initialSelStart; selectionEnd = info.initialSelEnd
        val variation = info.inputType and InputType.TYPE_MASK_VARIATION
        val type = info.inputType and InputType.TYPE_MASK_CLASS
        privateField = (type == InputType.TYPE_CLASS_TEXT && variation in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
            (type == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD) ||
            info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
        keyboard?.adaptiveInput=false
        keyboard?.speechAllowed=!privateField
    }
    private fun enterAction(info:EditorInfo):Int {
        if(info.inputType and InputType.TYPE_MASK_CLASS==InputType.TYPE_NULL ||
            info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION!=0) return EditorInfo.IME_ACTION_NONE
        return info.imeOptions and EditorInfo.IME_MASK_ACTION
    }
    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        inputVisible=true;clearPrediction();watchScreen()
        if(::root.isInitialized && toolMode.isEmpty() && screenTranslation==null && !speedTestEditor())
            ModelNotice.show(root,prefs,info)
        keyboard?.spacePredictionsAllowed=AdaptiveKeys.allowed(info.inputType,info.imeOptions)
        val action = when (enterAction(info)) {
            EditorInfo.IME_ACTION_SEARCH -> "⌕"
            EditorInfo.IME_ACTION_GO -> tr("Go")
            EditorInfo.IME_ACTION_SEND -> tr("Send")
            EditorInfo.IME_ACTION_PREVIOUS -> "⇤"
            EditorInfo.IME_ACTION_NEXT -> tr("Next")
            EditorInfo.IME_ACTION_DONE -> tr("Done")
            else -> "↵"
        }
        editorAction=action
        keyboard?.editor(info.inputType,action,inputLayout().automaticCaps &&
            info.inputType and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES!=0 && currentInputConnection?.getCursorCapsMode(info.inputType)!=0,decimalSeparator(info))
        keyboard?.requestLayout()
        keyboardBackground()
        if(!privateField) captureClipboard()
        if(phonetic()) dictionary().request("") { }
        refresh()
    }
    private fun decimalSeparator(info:EditorInfo):Char {
        if(info.inputType and InputType.TYPE_MASK_CLASS!=InputType.TYPE_CLASS_NUMBER ||
            info.inputType and InputType.TYPE_NUMBER_FLAG_DECIMAL==0) return '.'
        val locale=info.hintLocales?.get(0) ?: return '.'
        return java.text.DecimalFormatSymbols.getInstance(locale).decimalSeparator
    }
    override fun symbol(text:String) {
        if(toolMode=="apps") return text(text)
        if(inputLayout().composer=="dead" && toolMode!="languages") {
            clearDead(true);typeText(text)
        } else text(text)
    }
    override fun text(text: String) {
        if(toolMode=="apps") { editor()?.connection?.commitText(text,1);return }
        if(inputLayout().composer=="dead" && toolMode!="languages" && !numberField() && text.length==1) {
            if(deadKeys.pending.isNotEmpty() && !validDead()) clearDead()
            val value=deadKeys.input(text)
            if(deadKeys.pending.isNotEmpty()) {
                val input=connection() ?: return
                deadSelection=input.getSelectedText(0)?.toString().orEmpty()
                deadConnection=input;deadBefore=input.getTextBeforeCursor(128,0)?.toString().orEmpty();deadAfter=input.getTextAfterCursor(80,0)?.toString().orEmpty()
                correction.reset();refresh();return
            }
            deadConnection=null;typeText(value);return
        }
        clearDead(true);typeText(text)
    }
    private fun commitTyped(connection:InputConnection,text:String):Boolean {
        val committed=connection.commitText(text,1)
        if(committed && text.isNotEmpty() && text[0]>='\u2600' && EmojiHistory.contains(text) &&
            !privateField && !speedTestEditor() && editor()==null) prefs.emojis.record(text,prefs.learning)
        return committed
    }
    private fun typeText(text:String) {
        if(composeWaiting) { composeQueued.add(text);return }
        val kind=composeKind()
        val tone=kind=="jyutping" && text.any { it in '1'..'6' }
        if((Composers.accepts(kind,text) || wubiLookup() && Composers.accepts("pinyin",text)) &&
            (!tone || composeDraft.lastOrNull()?.isLetter()==true)) {
            if(fullWubiCode()) {
                if(composeReady!=composeDraft) { composeWaiting=true;composeQueued.add(text);return }
                chooseComposition(compositionChoice())
            }
            composeInput(text);return
        }
        if(composeDraft.isNotEmpty()) {
            if(phonetic()) {
                if(composeReady!=composeDraft) { composeWaiting=true;if(text!=" " || !unspaced()) composeQueued.add(text);return }
                val choice=compositionChoice()
                chooseComposition(choice)
                if(text==" " && unspaced() && choice.any { it.code>127 }) return
            } else resetComposition()
        }
        val connection = connection() ?: return
        if(rawEditor()) { commitTyped(connection,text);if(inputLayout().composer.isNotEmpty()) refresh();return }
        val learn=learningField() && connection.getSelectedText(0).isNullOrEmpty() &&
            connection.getTextAfterCursor(1,0)?.firstOrNull()?.let { Languages.isWord(it) || it.isDigit() }!=true
        val caret=if(learn) Cursor.position(connection) else -1
        if(!learn || caret<0) resetLearning()
        else if(caret!=learningCaret) {
            resetLearning()
            if(connection.getTextBeforeCursor(1,0)?.lastOrNull()?.isWhitespace()==false) learningDraft.block()
        }
        if (pendingGlide != null) {
            pendingGlide!!.suffix += text
            commitTyped(connection,text)
            return
        }
        glideWords = emptyList()
        if (text.length == 1 && text[0] in ".,!?;:،؛؟。，！？：；" && autoSpace != null && connection.getTextBeforeCursor(240, 0)?.toString() == autoSpace)
            connection.deleteSurroundingText(1, 0)
        autoSpace = null
        val boundary=correction.boundary(text)
        val autocorrect=boundary && prefs.autocorrect && !privateField
        val hint=if(autocorrect) inputHint() else null
        val spellingOnly=hint!=null && StandardSpelling.scoped(hint)
        val enabled=autocorrect && !restrictedCorrection(hint,spellingOnly)
        var observed:String?=null
        val scope=if(learn) learningScope() else ""
        var deferred=false
        val result=if(enabled) connection.getTextBeforeCursor(240,0)?.toString()?.let { before ->
            if(spellingOnly) StandardSpelling.correction(before,checkNotNull(hint)) else prediction.spelling(before,learningField())
        } else null
        val corrected=correction.commit(connection,text,result ?: prediction.latest.takeUnless { spellingOnly },enabled)
        if(corrected && statsAllowed()) stats.correction()
        var committed=corrected
        if (!corrected) {
            if(commitTyped(connection,text)) {
                committed=true
                correction.defer(connection,text,enabled && !spellingOnly)?.let { before ->
                    deferred=true
                    val token=session
                    prediction.correct(before,learningField()) { result ->
                        if(token==session && connection===connection() && prefs.autocorrect && !privateField && !restrictedCorrection(inputHint(),false)) {
                            if(correction.finish(connection,result)) {
                                if(statsAllowed()) stats.correction()
                                resetLearning();refresh()
                            }
                            else if(result?.correction==null && learningField()) observed?.let { learning.learn(scope,it) }
                        }
                    }
                }
            }
        }
        if(learn && committed && !corrected) {
            observed=learningDraft.input(text)
            if(!deferred) observed?.let { learning.learn(scope,it) }
            learningCaret=caret+text.length
        } else resetLearning()
        scheduleRefresh(boundary)
    }
    override fun delete() {
        if(deadKeys.pending.isNotEmpty()) { clearDead();refresh();return }
        if(composeWaiting && composeQueued.isNotEmpty()) { composeQueued.removeAt(composeQueued.lastIndex);return }
        if(composeDraft.isNotEmpty() && validComposition()) {
            composeWaiting=false;composeDraft=Composers.delete(composeMethod,composeDraft)
            if(composeDraft.isEmpty()) { composeConnection?.commitText("",1);resetComposition();refresh() }
            else {
                composeConnection?.setComposingText(displayComposition(),1);composeReady="";composeChoices=emptyList();composePage=0
                if(phonetic()) requestComposition() else refresh()
            }
            return
        }
        resetComposition();clearGlide()
        if(rawEditor()) { sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);return }
        val connection = connection() ?: return
        if (correction.revert(connection) { if(learningField()) learning.reject(learningScope(),it) }) { resetLearning();refresh(); return }
        val learn=learningField() && Cursor.position(connection)==learningCaret && connection.getSelectedText(0).isNullOrEmpty()
        if (!connection.getSelectedText(0).isNullOrEmpty()) { connection.commitText("", 1);resetLearning() }
        else {
            val before=connection.getTextBeforeCursor(2,0)
            // Some terminals expose an empty buffer and handle Backspace through UTF-16 deletion.
            val deleted=before?.isEmpty()!=true && connection.deleteSurroundingTextInCodePoints(1,0)
            if(!deleted) {
                val length=if(before.isNullOrEmpty()) 1 else Character.charCount(Character.codePointBefore(before,before.length))
                connection.deleteSurroundingText(length,0)
            }
            if(deleted && learn && !before.isNullOrEmpty()) { learningDraft.delete();learningCaret-=Character.charCount(Character.codePointBefore(before,before.length)) }
            else resetLearning()
        }
        scheduleRefresh(true)
    }
    override fun editingKey(code:Int,modifiers:Int) {
        if(toolMode=="apps") {
            when(code) {
                KeyEvent.KEYCODE_ESCAPE -> endTool()
                KeyEvent.KEYCODE_DPAD_UP -> launcher?.move(-1)
                KeyEvent.KEYCODE_DPAD_DOWN,KeyEvent.KEYCODE_TAB -> launcher?.move(1)
                KeyEvent.KEYCODE_DPAD_LEFT -> cursor(-1)
                KeyEvent.KEYCODE_DPAD_RIGHT -> cursor(1)
                KeyEvent.KEYCODE_ENTER -> enter()
            }
            return
        }
        val input=currentInputConnection ?: return
        resetLearning();clearDead();resetComposition();clearGlide();correction.reset()
        editorConnection?.invalidate()
        val now=android.os.SystemClock.uptimeMillis()
        val down=KeyEvent(now,now,KeyEvent.ACTION_DOWN,code,0,modifiers,
            android.view.KeyCharacterMap.VIRTUAL_KEYBOARD,0,KeyEvent.FLAG_SOFT_KEYBOARD,android.view.InputDevice.SOURCE_KEYBOARD)
        input.sendKeyEvent(down)
        input.sendKeyEvent(KeyEvent.changeAction(down,KeyEvent.ACTION_UP))
        scheduleRefresh()
    }
    private fun finishTranslation():Boolean {
        val result=translationResult ?: return false
        if(toolMode!="translate" || result.busy || result.error!=null || result.text.isBlank() || outputPaused ||
            recording || processing || result.target!=direction.target || result.source!=translationSource ||
            result.source!=sourceEditor?.text?.toString()) return false
        // The live translation is already in the host. Don't send Enter or insert it again.
        endTool()
        return true
    }
    override fun enter() {
        if(toolMode=="apps") { launcher?.choose();return }
        resetLearning()
        clearDead(true)
        if(composeWaiting) { composeQueued.add(null);return }
        if(composeDraft.isNotEmpty() && phonetic()) {
            if(composeMethod=="pinyin" || wubiLookup()) chooseComposition(composeDraft)
            else if(composeReady==composeDraft) chooseComposition(compositionChoice()) else composeWaiting=true
            return
        }
        resetComposition()
        clearGlide()
        if(rawEditor()) { sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);return }
        if(toolMode=="languages") { languagePicker?.chooseFirst();return }
        if(sourceEditor!=null) { if(!finishTranslation()) text("\n");return }
        val info = currentInputEditorInfo ?: return
        val action = enterAction(info)
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED)
            connection()?.performEditorAction(action)
        else text("\n")
    }
    override fun cursor(delta: Int) {
        resetLearning()
        clearDead(true)
        resetComposition();clearGlide(); correction.clear()
        if(rawEditor()) { repeat(kotlin.math.abs(delta).coerceAtMost(80)) { sendDownUpKeyEvents(if(delta<0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT) };return }
        val connection = connection() ?: return
        val position = Cursor.move(connection, delta, editor()?.selectionStart ?: selectionStart, editor()?.selectionEnd ?: selectionEnd) ?: return
        if(editor()==null) { selectionStart = position; selectionEnd = position }
    }
    override fun glide(points: List<Glide.Point>, centers: Map<Char, Glide.Point>, caseMode: Int) {
        resetLearning()
        clearDead(true)
        val connection = connection() ?: return
        if (rawEditor() || privateField || !prefs.flow || recording || processing || !connection.getSelectedText(0).isNullOrEmpty()) return
        if (pendingGlide != null) { glideQueue.addLast(QueuedGlide(points, centers, caseMode)); return }
        correction.clear(); glideWords = emptyList(); autoSpace = null
        val pending = PendingGlide(connection, connection.getTextBeforeCursor(240, 0)?.toString().orEmpty(),
            connection.getTextAfterCursor(80, 0)?.toString().orEmpty(), Cursor.position(connection), session)
        if (pending.caret < 0) return
        pendingGlide = pending
        if(displayedPrediction==null) requestedPrediction=null
        prediction.glide(pending.before,points,centers,keyboard?.suggestionCount ?: 3) { words ->
            if (pendingGlide !== pending) return@glide
            pendingGlide = null
            val expected = pending.before + pending.suffix
            if (words.isEmpty() || session != pending.session || connection !== connection() ||
                !connection.getSelectedText(0).isNullOrEmpty() || connection.getTextBeforeCursor(expected.length, 0)?.toString() != expected ||
                connection.getTextAfterCursor(80, 0)?.toString() != pending.after ||
                Cursor.position(connection) != pending.caret + pending.suffix.length) { glideQueue.clear(); refresh(); return@glide }
            val locale = java.util.Locale.forLanguageTag(prediction.latest?.language ?: "en")
            val options = words.map { word -> when (caseMode) { 2 -> word.uppercase(locale); 1 -> word.replaceFirstChar { it.toString().uppercase(locale) }; else -> word } }
            val separator = if (pending.before.isNotEmpty() && !pending.before.last().isWhitespace()) " " else ""
            connection.beginBatchEdit()
            if (pending.suffix.isNotEmpty()) connection.deleteSurroundingText(pending.suffix.length, 0)
            connection.commitText(separator + options.first() + " " + pending.suffix, 1)
            connection.endBatchEdit()
            if (pending.suffix.isEmpty()) {
                glideInserted = options.first() + " "
                glideBefore = connection.getTextBeforeCursor(240, 0)?.toString().orEmpty()
                glideAfter = pending.after; glideWords = options; autoSpace = glideBefore
            }
            refresh()
            glideQueue.pollFirst()?.let { glide(it.points, it.centers, it.caseMode) }
        }
    }
    override fun candidate(word: String) {
        acceptCandidate(word,false)
    }
    override fun spacePrediction(word:String):Boolean {
        val info=currentInputEditorInfo ?: return false
        if(privateField || recording || processing || toolMode=="languages" || !AdaptiveKeys.allowed(info.inputType,info.imeOptions) ||
            deadKeys.pending.isNotEmpty() || composeDraft.isNotEmpty() || pendingGlide!=null || glideWords.isNotEmpty() ||
            word.none { it.isLetterOrDigit() }) return false
        return acceptCandidate(word,true)
    }
    private fun acceptCandidate(word:String,fromSpace:Boolean):Boolean {
        if(!fromSpace) {
            clearDead(true)
            if(composeDraft.isNotEmpty()) {
                if(phonetic()) { if(word in composeChoices || word==displayComposition(true)) chooseComposition(word);return false }
                resetComposition()
            }
            correction.clear()
        }
        val connection=connection() ?: return false
        if (word in glideWords && connection.getTextBeforeCursor(240, 0)?.toString() == glideBefore && connection.getTextAfterCursor(80, 0)?.toString() == glideAfter) {
            connection.beginBatchEdit(); connection.deleteSurroundingText(glideInserted.length, 0); connection.commitText("$word ", 1); connection.endBatchEdit()
            clearGlide(); autoSpace = connection.getTextBeforeCursor(240, 0)?.toString(); refresh(); return true
        }
        if(!fromSpace) clearGlide()
        val before = connection.getTextBeforeCursor(240, 0)?.toString().orEmpty()
        val shown=displayedPrediction
        if(shown==null || shown.before!=before || word !in shown.words) { if(!fromSpace) refresh();return false }
        if(fromSpace && (shown.words.firstOrNull()!=word || !connection.getSelectedText(0).isNullOrEmpty() ||
                connection.getTextAfterCursor(1,0)?.firstOrNull()?.let { Languages.isWord(it) || it.isDigit() }==true)) return false
        val append=word in shown.appendWords
        val learned=if(learningField() && Cursor.position(connection)==learningCaret && learningDraft.value==Languages.prefix(before)) learningDraft.value else ""
        val punctuation = word.length == 1 && word[0] in "?!."
        val replacement=shown.spelling?.takeIf { it.word==word }?.source
        if(replacement!=null && (!before.endsWith(replacement) || !connection.getSelectedText(0).isNullOrEmpty() ||
            connection.getTextAfterCursor(1,0)?.firstOrNull()?.let { Languages.isWord(it) || it.isDigit() }==true)) { if(!fromSpace) refresh();return false }
        val prefix = if (append || punctuation) 0 else replacement?.length ?: Languages.prefix(before).length
        if(fromSpace && prefix==word.length && before.endsWith(word)) return false
        val separator = if (append && !unspaced() && !punctuation && before.isNotEmpty() && !before.last().isWhitespace()) " " else ""
        connection.beginBatchEdit()
        val removed=when {
            punctuation -> connection.deleteSurroundingText(before.length-before.trimEnd(' ','\t').length,0)
            fromSpace && prefix==0 -> true
            else -> connection.deleteSurroundingText(prefix,0)
        }
        val ending=if(unspaced()) "" else " "
        val canCommit=!fromSpace || removed
        if(canCommit && currentInputEditorInfo?.privateImeOptions=="org.lokey.app.speedtest")
            connection.performPrivateCommand("org.lokey.app.PREDICTION",android.os.Bundle().apply { putInt("words",Languages.tokens(word).size) })
        val committed=canCommit && connection.commitText("$separator$word$ending",1)
        if(fromSpace && removed && !committed && prefix>0) connection.commitText(before.takeLast(prefix),1)
        connection.endBatchEdit()
        if(fromSpace && !committed) return false
        if(fromSpace) correction.clear()
        if(committed && statsAllowed()) {
            val saved=if(!punctuation && word.regionMatches(0,before,before.length-prefix,prefix,ignoreCase=true))
                word.codePointCount(prefix,word.length) else 0
            stats.suggestion(saved)
        }
        if(committed && ' ' !in word && learningField()) learning.learn(learningScope(),word,if(append) "" else learned)
        resetLearning()
        autoSpace=if(ending.isEmpty()) null else connection.getTextBeforeCursor(240,0)?.toString()
        refresh()
        return committed
    }
    private fun restrictedCorrection(hint:String?,spellingOnly:Boolean): Boolean {
        if(toolMode=="languages") return true
        if(inputLayout().composer !in listOf("","dead")) return true
        if(!spellingOnly && (!inputLayout().latin || hint!=null && ModelLanguages.code(hint) !in Languages.names)) return true
        if(sourceEditor!=null) return false
        val info = currentInputEditorInfo ?: return true
        val type = info.inputType
        val variation = type and InputType.TYPE_MASK_VARIATION
        return type and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT ||
            type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0 || variation in listOf(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_URI, InputType.TYPE_TEXT_VARIATION_FILTER)
    }
    private fun adaptiveField():Boolean {
        if(!prefs.adaptive || rawEditor() || privateField || recording || processing || keyboardPanelOpen) return false
        if(inputLayout().composer !in listOf("","dead")) return false
        if(!connection()?.getSelectedText(0).isNullOrEmpty()) return false
        if(sourceEditor!=null) return true
        val info=currentInputEditorInfo ?: return false
        return AdaptiveKeys.allowed(info.inputType,info.imeOptions)
    }
    private fun refresh() {
        keyboard?.removeCallbacks(inputRefresh)
        inputRefreshUrgent=false
        if(!inputVisible) return
        lastInputRefresh=android.os.SystemClock.uptimeMillis()
        keyboard?.rawInput=rawEditor()
        keyboard?.adaptiveInput=adaptiveField()
        keyboard?.speechAllowed=!privateField && !keyboardPanelOpen
        updateFloatingSpeech()
        if(deadKeys.pending.isNotEmpty()) {
            if(!validDead()) clearDead()
            else {
                clearPrediction()
                keyboard?.status(tr("Accent %1\$s · Letter to compose · Space for literal",deadKeys.pending));return
            }
        }
        if(toolMode=="apps") { keyboard?.action("↵");return }
        keyboard?.action(if(toolMode=="languages") "⌕" else if(sourceEditor!=null) "↵" else editorAction)
        if(!rawEditor()) currentInputEditorInfo?.let { info ->
            val connection=connection()
            val previous=connection?.getTextBeforeCursor(1,0)?.lastOrNull()
            val insideWord=previous?.let { Languages.isWord(it) || it.isDigit() }==true
            keyboard?.capitalization(inputLayout().automaticCaps && !insideWord && (connection?.getCursorCapsMode(editor()?.inputType ?: info.inputType) ?: 0)!=0)
        }
        if (recording || processing) return
        if(composeDraft.isNotEmpty()) {
            if(!validComposition()) resetComposition(false)
            else if(phonetic()) { showComposition();return }
        }
        if (pendingGlide != null) return
        if(rawEditor()) {
            clearPrediction()
            keyboard?.capitalization(false);keyboard?.status("");return
        }
        updateTranslation()
        if (glideWords.isNotEmpty()) {
            if (connection()?.getTextBeforeCursor(240, 0)?.toString() == glideBefore && connection()?.getTextAfterCursor(80, 0)?.toString() == glideAfter) {
                requestedPrediction=null;displayedPrediction=null
                keyboard?.prediction(glideWords, FloatArray(26), false); return
            }
            glideWords = emptyList()
        }
        if (privateField) { keyboard?.prediction(emptyList(), FloatArray(26), false); keyboard?.status(tr("PRIVATE FIELD · PREDICTION PAUSED")); return }
        if(numberField() || keyboardPanelOpen) { clearPrediction();keyboard?.status("");return }
        val before = connection()?.getTextBeforeCursor(240, 0)?.toString() ?: ""
        val neural=toolMode!="translate" && !screenPending
        val limit=keyboard?.suggestionCount ?: 3
        if(requestedPrediction==before && requestedNeural==neural && requestedSuggestions==limit) { keyboard?.status("");return }
        requestedPrediction=before;requestedNeural=neural;requestedSuggestions=limit;displayedPrediction=null
        prediction.request(before,neural,inputHint(),learningField(readOnly=true),stable=true,limit=limit,trackTiming=statsAllowed()) { result ->
            fun show() { displayedPrediction=result;keyboard?.prediction(result.words,result.letters,result.letters.any { it>0f },result.language) }
            if(displayedPrediction==null) show() else keyboard?.whenReleased(::show)
        }
        if(displayedPrediction==null) keyboard?.prediction(emptyList(),FloatArray(26),false)
        keyboard?.status("")
    }
    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        selectionStart = newSelStart; selectionEnd = newSelEnd
        val moved=newSelStart!=oldSelStart || newSelEnd!=oldSelEnd
        val read=moved && candidatesStart<0 && candidatesEnd<0 && editorConnection?.selectionMatches(newSelStart,newSelEnd)==true
        editorConnection?.invalidate()
        if(inputVisible) {
            if(moved) keyboard?.activity()
            // A frame may have read the new position before this notification arrived.
            if(!rawEditor() && !read) scheduleRefresh(newSelStart!=newSelEnd || candidatesStart>=0)
        }
    }
    override fun voice(start: Boolean): Boolean {
        resetLearning()
        clearDead(true)
        if (!start) {
            if (recording) { recording = false; processing = true; keyboard?.voiceState = tr("Transcribing on device…"); voice.stop();updateFloatingSpeech() }
            return true
        }
        if (recording || processing || toolMode=="languages" || toolMode=="apps") return false
        if (privateField) { message(tr("Voice is disabled in private fields")); return false }
        val language=ModelLanguages.dictationLanguage(this,prefs)
        val model=Models.selectedVoice(this,prefs,language)
        if(!Models.usable(this,model,language)) {
            startActivity(MainActivity.modelSetup(this,"speech"))
            return false
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("microphone", true)); return false
        }
        val wordSpaces=inputLayout().wordSpaces
        if(composeDraft.isNotEmpty()) chooseComposition(compositionChoice())
        clearGlide(); correction.clear()
        if (currentInputEditorInfo?.privateImeOptions == "org.lokey.app.speedtest")
            currentInputConnection?.performPrivateCommand("org.lokey.app.VOICE", null)
        voiceConnection = connection(); voiceSession = session; recording = true; watchScreen();clearPrediction()
        if(toolMode=="translate") { translation.cancel();translationSource=null;translationBar?.update(Translation.Result("",direction.target,busy=true)) }
        keyboard?.voiceState = "Listening"
        updateFloatingSpeech()
        voice.start({ level, millis ->
            keyboard?.audioLevel(level, millis)
            if (millis >= 59000 && recording) voice(false)
        }, { text, error ->
            recording = false; processing = false; keyboard?.voiceState = "";watchScreen()
            updateFloatingSpeech()
            // Never put a finished transcript into an editor opened after recording began.
            if (voiceSession == session && voiceConnection === connection()) {
                if (error != null) message(error)
                else if (!text.isNullOrBlank()) {
                    val connection = voiceConnection
                    val before=if(wordSpaces) connection?.getTextBeforeCursor(1,0)?.lastOrNull() else null
                    val inserted=connection?.commitText(Voice.insertion(text,before,wordSpaces),1)==true
                    if(inserted && statsAllowed()) stats.dictation()
                } else message(tr("No speech detected"))
                refresh()
            }
        }, trackTiming=statsAllowed(),language=language,model=model,started={ if(recording) feedback.voiceStarted() })
        return true
    }
    override fun cancelVoice() {
        val wasBusy=recording || processing
        recording=false;processing=false;voice.cancel();voiceConnection=null;keyboard?.voiceState=""
        updateFloatingSpeech()
        if(wasBusy) watchScreen()
        if(wasBusy && toolMode=="translate") { translationSource=null;updateTranslation() }
    }
    override fun pauseVoice(paused:Boolean):Boolean {
        if(!recording || !voice.pause(paused)) return false
        keyboard?.pauseRecording(paused);updateFloatingSpeech();return true
    }
    override fun nextKeyboard() { switchToNextInputMethod(false) }
    override fun switchLayout() {
        if(recording || processing || !prefs.cycleLayout()) tool("layout")
    }
    override fun feedback(key: String, down: Boolean) { feedback.tap(key, down, !recording) }
    private fun message(text: String) { Toast.makeText(this, tr(text), Toast.LENGTH_LONG).show() }
    private var handledDown=-1L
    override fun onKeyDown(keyCode:Int,event:KeyEvent):Boolean {
        if(event.downTime==handledDown && event.repeatCount>0) return true
        val enter=keyCode==KeyEvent.KEYCODE_ENTER || keyCode==KeyEvent.KEYCODE_NUMPAD_ENTER
        if(inputVisible && enter && event.hasNoModifiers() && finishTranslation()) {
            handledDown=event.downTime
            return true
        }
        if(inputVisible && event.hasModifiers(KeyEvent.META_META_ON) && prefs.launcher && toolMode.isEmpty()) {
            val command=when {
                keyCode==KeyEvent.KEYCODE_SPACE && prefs.toolEnabled("super_space") -> "apps"
                !prefs.appShortcuts -> null
                enter -> AppShortcut.Terminal.command
                keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> AppShortcut.action(('a'+(keyCode-KeyEvent.KEYCODE_A)).toString())
                else -> null
            }
            if(command!=null) {
                handledDown=event.downTime
                if(event.repeatCount==0) tool(command)
                return true
            }
        }
        if(toolMode=="apps" && keyCode!=KeyEvent.KEYCODE_BACK && !event.isSystem) {
            when(keyCode) {
                KeyEvent.KEYCODE_DEL -> delete()
                KeyEvent.KEYCODE_ESCAPE,KeyEvent.KEYCODE_DPAD_UP,KeyEvent.KEYCODE_DPAD_DOWN,KeyEvent.KEYCODE_TAB,
                KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent.KEYCODE_ENTER -> editingKey(keyCode,0)
                else -> if(event.unicodeChar in 32..Character.MAX_CODE_POINT) text(String(Character.toChars(event.unicodeChar)))
            }
            return true
        }
        if(keyCode==KeyEvent.KEYCODE_BACK && toolMode.isNotEmpty()) {
            handledDown=event.downTime
            backTool()
            return true
        }
        return super.onKeyDown(keyCode,event)
    }
    override fun onKeyUp(keyCode:Int,event:KeyEvent):Boolean {
        if(event.downTime==handledDown) { handledDown=-1L;return true }
        return super.onKeyUp(keyCode,event)
    }
    override fun onWindowHidden() {
        inputVisible=false;watchScreen();clearPrediction();clearGlide();correction.reset()
        if(toolMode=="apps" || sourceEditor!=null) endTool(false)
        keyboard?.removeCallbacks(inputRefresh);editorConnection?.invalidate();resetLearning();cancelVoice();floatingSpeech.hide();stats.flush();super.onWindowHidden()
    }
    override fun onFinishInputView(finishingInput: Boolean) { inputVisible=false;watchScreen();session++; clearGlide(); cancelVoice(); clearPrediction(); correction.reset(); keyboard?.cancelTouches();endTool(false); super.onFinishInputView(finishingInput) }
    override fun onFinishInput() { inputVisible=false;watchScreen();clearPrediction();clearGlide();correction.reset();super.onFinishInput() }
    override fun onDestroy() { inputVisible=false;watchScreen();floatingSpeech.hide();getSharedPreferences("lokey",MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(layoutListener);getSystemService(ClipboardManager::class.java).removePrimaryClipChangedListener(clipboardListener);translation.close();voice.close(); prediction.close(); feedback.close(); super.onDestroy() }
}
