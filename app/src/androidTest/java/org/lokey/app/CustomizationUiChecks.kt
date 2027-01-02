package org.lokey.app

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import org.json.JSONObject
import java.io.File

object CustomizationUiChecks {
    private fun views(view:View):List<View> = listOf(view)+if(view is ViewGroup) (0 until view.childCount).flatMap { views(view.getChildAt(it)) } else emptyList()
    fun run(test:Instrumentation,context:Context,mode:String):JSONObject {
        val editorOnly=mode=="layouteditor"
        val prefs=Prefs(context);val settings=prefs.designSettings();val original=if(prefs.automaticLayout) "auto" else prefs.layout
        val shortcuts=prefs.quickLayouts;val numberRow=prefs.numberRow
        val designs=prefs.designs;val layouts=prefs.customLayouts;val active=prefs.activeDesign;val dirty=prefs.designDirty;val light=prefs.appLight
        val report=JSONObject();val created=ArrayList<String>()
        val suffix=SystemClock.uptimeMillis().toString(36)
        val layoutName="Test layout $suffix"
        val info=test.uiAutomation.serviceInfo
        info.flags=info.flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        test.uiAutomation.serviceInfo=info
        val main=test.startActivitySync(Intent().setClass(context,MainActivity::class.java).putExtra("page",if(editorOnly) "layout" else "theme").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        fun press(value:String?=null,desc:String?=null) { test.runOnMainSync {
            val matches=views(main.window.decorView).filter { (value==null || it is TextView && it.text.toString()==value) && (desc==null || it.contentDescription==desc) }
            (matches.firstOrNull { it.isClickable } ?: error("Missing $value / $desc")).performClick()
        };test.waitForIdleSync() }
        fun node(value:String?=null,desc:String?=null,ignoreCase:Boolean=false):AccessibilityNodeInfo {
            val until=SystemClock.uptimeMillis()+5000
            fun walk(root:AccessibilityNodeInfo,out:MutableList<AccessibilityNodeInfo>) {
                if((value==null || root.text?.toString()?.equals(value,true)==true) && (desc==null || root.contentDescription?.toString()?.equals(desc,ignoreCase)==true)) out.add(root)
                for(i in 0 until root.childCount) root.getChild(i)?.let { walk(it,out) }
            }
            while(SystemClock.uptimeMillis()<until) {
                if(android.os.Build.VERSION.SDK_INT>=34) test.uiAutomation.clearCache()
                val matches=ArrayList<AccessibilityNodeInfo>()
                for(window in test.uiAutomation.windows.sortedByDescending { it.layer }) window.root?.let {
                    if(it.packageName==context.packageName || window.type==android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD) walk(it,matches)
                }
                if(matches.isEmpty()) test.uiAutomation.rootInActiveWindow?.let { walk(it,matches) }
                (matches.firstOrNull { it.isClickable } ?: matches.firstOrNull())?.let { return it }
                SystemClock.sleep(50)
            }
            error("Missing visible $value / $desc")
        }
        fun click(value:String?=null,desc:String?=null) { check(node(value,desc).performAction(AccessibilityNodeInfo.ACTION_CLICK));test.waitForIdleSync();SystemClock.sleep(80) }
        fun set(desc:String,text:String) { check(node(desc=desc).performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,text) }));test.waitForIdleSync() }
        fun await(check:()->Boolean) {
            val until=SystemClock.uptimeMillis()+5000
            while(SystemClock.uptimeMillis()<until) { if(check()) return;SystemClock.sleep(50) }
            error("UI change did not complete")
        }
        fun shot(name:String) {
            SystemClock.sleep(300)
            val bitmap=test.uiAutomation.takeScreenshot() ?: error("Screen capture unavailable")
            File(context.filesDir,"customization-$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle()
        }
        fun save(name:String):DesignPresets.Design {
            press("Save as new preset");set("Preset name",name);shot("preset-name");click("Save")
            await { DesignPresets.all(prefs).any { it.name==name } }
            return DesignPresets.all(prefs).first { it.name==name }.also { created.add(it.id) }
        }
        fun keyboard()=views(main.window.decorView).filterIsInstance<KeyboardView>().first { it.chooseKey!=null }
        fun keyColor(index:Int) { test.runOnMainSync {
            val view=keyboard();val bounds=android.graphics.Rect()
            view.accessibilityNodeProvider.createAccessibilityNodeInfo(index)!!.boundsIn(view,bounds)
            val event=MotionEvent.obtain(0,0,MotionEvent.ACTION_UP,bounds.exactCenterX(),bounds.exactCenterY(),0)
            view.onTouchEvent(event);event.recycle()
        };test.waitForIdleSync() }
        fun fills(color:Int) {
            val missed=mutableListOf<Int>()
            test.runOnMainSync {
                val view=keyboard();view.editor(false,"Done",false)
                val bitmap=android.graphics.Bitmap.createBitmap(view.width,view.height,android.graphics.Bitmap.Config.ARGB_8888)
                view.draw(android.graphics.Canvas(bitmap))
                for(index in listOf(0,10,20,29,37,38,40,42)) {
                    val bounds=android.graphics.Rect();view.accessibilityNodeProvider.createAccessibilityNodeInfo(index)!!.boundsIn(view,bounds)
                    val expected=if(index==42) KeyboardTheme.colors(prefs).accent else color
                    // A single pixel can land on the label or an alternate in a compact preview.
                    var matches=0
                    for(x in 1..5) for(y in 1..5)
                        if(bitmap.getPixel(bounds.left+x*bounds.width()/6,bounds.top+y*bounds.height()/6)==expected) matches++
                    if(matches<13) missed.add(index)
                }
                bitmap.recycle()
            }
            check(missed.isEmpty()) { "Keys $missed kept their old colors" }
        }
        fun checkDesigns() {
            prefs.numberRow=true
            if(prefs.appLight) press(desc="Switch to dark theme")
            press(desc="Light keyboard theme")
            keyColor(20);click(desc="Pink");click("Apply")
            press("Your palette")
            press("Numbers");click(desc="Blue");click("Apply")
            check(prefs.keyColor("a")!=null && prefs.rowColor(0)!=null)
            press("Keys");click(desc="Green");click("Apply")
            check(prefs.keyColor("a")==null && prefs.rowColor(0)==null)
            fills(android.graphics.Color.rgb(77,170,122))
            report.put("global_keys_reset_individual_and_row_colors",true).put("global_keys_include_space_and_controls",true)
            keyColor(37);click(desc="Purple");click("Apply")
            press("Numbers");click(desc="Orange");click("Apply")
            fun resets():List<Boolean> {
                var result=listOf<Boolean>()
                test.runOnMainSync {
                    result=views(main.window.decorView).filterIsInstance<TextView>()
                        .filter { it.text=="Reset row colors" || it.text=="Reset individual key colors" }.map { it.isEnabled }
                }
                return result
            }
            check(resets()==listOf(true,true))
            press("Reset row colors")
            check(!prefs.hasRowColors && prefs.hasKeyColors && resets()==listOf(false,true))
            press("Reset individual key colors")
            check(!prefs.hasKeyColors && resets()==listOf(false,false))
            report.put("independent_reset_controls",true)
            keyColor(37);click(desc="Purple");click("Apply")
            press("Numbers");click(desc="Orange");click("Apply")
            press("Keyboard themes")
            press(desc="Light keyboard theme")
            check(prefs.keyColor("delete")==null && prefs.rowColor(0)==null)
            fills(android.graphics.Color.WHITE)
            report.put("light_preset_restores_white_keys_and_clears_overrides",true)
            press(desc="Light keyboard theme");press("Your palette");press("Background");click(desc="Blue");shot("color-dark");click("Apply")
            val first=save("Test palette alpha $suffix")
            press("Accent");click(desc="Coral");click("Apply");val second=save("Test palette beta $suffix")
            check(first.id!=second.id && DesignPresets.all(prefs).first { it.id==first.id }.settings.toString()==first.settings.toString())
            press("Keyboard themes");press(desc=first.name+" keyboard theme");await { prefs.activeDesign==first.id }
            test.runOnMainSync {
                val tiles=views(main.window.decorView).mapNotNull { it.contentDescription?.toString() }.filter { it.endsWith("keyboard theme") }
                check(tiles.take(6)==listOf("Dark","Light","Terminal","High contrast","Great Wave","Your image").map { "$it keyboard theme" })
            }
            shot("presets")
            press(desc="Delete design: ${second.name}");node("Delete ${second.name}?");click("Delete");await { DesignPresets.all(prefs).none { it.id==second.id } }
            report.put("preset_save_as_new_apply_delete_and_theme_order",true)
            if(!prefs.appLight) press(desc="Switch to light theme")
            press("Your palette");press("Background");shot("color-light");click("Cancel")
            report.put("color_panels_in_both_appearances",true)
        }
        fun openEditor(action:String):android.app.Activity {
            val monitor=test.addMonitor(LayoutEditorActivity::class.java.name,null,false)
            press(desc=action)
            val editor=checkNotNull(test.waitForMonitorWithTimeout(monitor,5000))
            test.waitForIdleSync()
            return editor
        }
        fun waitForMenu() {
            await { var focused=false;test.runOnMainSync { focused=main.hasWindowFocus() };focused }
        }
        fun deleteLayout(name:String,confirm:Boolean) {
            press(desc="Delete layout: $name")
            // Wait for the sheet. The layout list also contains a Delete button.
            node("Delete $name?")
            click(if(confirm) "Delete" else "Cancel")
            waitForMenu()
        }
        try {
            prefs.layout="qwerty"
            if(!editorOnly) {
                checkDesigns()
                if(mode=="appearance") return report
                press("Feel");press(desc="Keyboard layout settings")
            }
            val editor=openEditor("New layout")
            set("Layout name",layoutName)
            click(desc="Add key to row 2");shot("add-key");set("Primary text","§");set("Secondary choices · one per line","😅\n😭");click("Add key")
            click(desc="Edit key: 1");shot("edit-key");set("Primary text","x");set("Secondary choices · one per line","😅\n😭");click(desc="Move key →")
            val source=FloatArray(2);val target=FloatArray(2)
            test.runOnMainSync {
                val all=views(editor.window.decorView)
                for((desc,point) in listOf("Edit key: x" to source,"Edit key: q" to target)) {
                    val view=all.first { it.contentDescription==desc };val location=IntArray(2);view.getLocationOnScreen(location)
                    point[0]=location[0]+view.width/2f;point[1]=location[1]+view.height/2f
                }
            }
            val down=SystemClock.uptimeMillis()
            fun touch(action:Int,x:Float,y:Float) {
                val event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,y,0);event.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
                check(test.uiAutomation.injectInputEvent(event,true));event.recycle()
            }
            touch(MotionEvent.ACTION_DOWN,source[0],source[1]);SystemClock.sleep(700)
            for(i in 1..8) { touch(MotionEvent.ACTION_MOVE,source[0]+(target[0]-source[0])*i/8,source[1]+(target[1]-source[1])*i/8);SystemClock.sleep(35) }
            touch(MotionEvent.ACTION_UP,target[0],target[1]);test.waitForIdleSync();shot("layout-editor")
            click(desc="Save custom layout")
            await { prefs.layouts().any { it.name==layoutName } }
            val saved=prefs.layouts().first { it.name==layoutName }
            check(saved.rows[0].first().primary=="2" && saved.rows[1].first().primary=="x") { "Key drag did not move between rows" }
            check(saved.rows[1].first().secondary==listOf("😅","😭") && saved.rows[1].any { it.primary=="§" })
            check(prefs.layout==saved.id)
            report.put("visible_add_remap_secondary_move_drag_and_save",true)
            waitForMenu()
            if(editorOnly) {
                val copy=openEditor("New layout")
                node(desc="Edit key: §")
                val name="Blank $suffix"
                click(desc="Save custom layout")
                val warning="Give your layout a name"
                node(warning)
                set("Layout name","  ");node(warning)
                set("Layout name",name)
                var cleared=false
                test.runOnMainSync {
                    val fields=views(copy.window.decorView).filterIsInstance<TextView>()
                    val field=fields.single { it.contentDescription=="Layout name" }
                    cleared=field.hasFocus() && field.error==null && fields.none { it.text==warning && it.isShown }
                    copy.getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(field.windowToken,0)
                }
                check(cleared && prefs.layout==saved.id)
                report.put("inline_name_validation_and_recovery",true)
                click("Start blank")
                click(desc="Save custom layout");node("Add key to row 1")
                click("Add row");click("Delete row");click(desc="Delete row 2")
                click("Fill row");set("Fill row","q".repeat(25));click("Apply");node("1–24 characters")
                set("Fill row","qA👩‍💻e\u0301");click("Apply")
                click("Current layout");node(desc="Edit key: §")
                click("Start blank");node(desc="Edit key: 👩‍💻");node(name)
                click(desc="Save custom layout");waitForMenu()
                val blank=prefs.layouts().single { it.name==name }
                check(blank.rows.size==3 && blank.rows.first().map { it.primary }==listOf("q","A","👩‍💻","e\u0301"))
                check(prefs.layout==blank.id && prefs.layouts().single { it.id==saved.id }==saved)
                report.put("switch_drafts_fill_unicode_row_and_save_copy",true)
                val edit=openEditor("Edit layout: $name")
                var hasTabs=false
                test.runOnMainSync { hasTabs=views(edit.window.decorView).filterIsInstance<TextView>().any { it.text=="Start blank" } }
                check(!hasTabs)
                click(desc="Edit key: q");set("Primary text","a");click("Apply")
                click(desc="Save custom layout");waitForMenu()
                check(prefs.layouts().single { it.name==name }.let { it.id==blank.id && it.rows.first().first().primary=="a" })
                report.put("edit_saved_layout_in_place",true)
                openEditor("Edit layout: $name")
                click("Delete row");click(desc="Delete row 1");click("Cancel")
                node(desc="Edit key: a")
                click("Delete row");click(desc="Delete row 1");click("Delete")
                click(desc="Back");click("Keep editing")
                node(desc="Edit key: Caps")
                check(test.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK))
                click("Discard");waitForMenu()
                check(prefs.layouts().single { it.id==blank.id }.rows.first().first().primary=="a")
                deleteLayout(name,false)
                check(prefs.layout==blank.id)
                deleteLayout(name,true)
                await { prefs.layouts().none { it.id==blank.id } }
                check(prefs.automaticLayout)
                report.put("keep_editing_discard_and_confirm_delete",true)
                return report
            }
            press("Try it")
            val primary=node(desc="x, hold for 😅 😭",ignoreCase=true)
            val expected=primary.contentDescription.toString().substringBefore(',')+"😅"
            check(primary.performAction(AccessibilityNodeInfo.ACTION_CLICK));test.waitForIdleSync()
            check(node(desc="x, hold for 😅 😭",ignoreCase=true).performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK))
            test.waitForIdleSync();SystemClock.sleep(100);shot("live-keyboard")
            test.runOnMainSync {
                val input=views(main.window.decorView).filterIsInstance<android.widget.EditText>().first()
                check(input.text.toString()==expected) { "Live custom layout input: ${input.text}, expected $expected" }
            }
            report.put("custom_layout_types_into_live_android_editor",true)
            press("Feel");press(desc="Keyboard layout settings")
            deleteLayout(saved.name,true);await { prefs.layouts().none { it.id==saved.id } }
            check(prefs.automaticLayout);report.put("layout_delete_restores_automatic",true)
        } finally {
            for(id in created) DesignPresets.delete(prefs,id)
            prefs.designs=designs;prefs.customLayouts=layouts;prefs.layout=original;prefs.quickLayouts=shortcuts;prefs.applyDesign(settings)
            prefs.activeDesign=active;prefs.designDirty=dirty;prefs.appLight=light;prefs.numberRow=numberRow
            test.runOnMainSync { main.finish() }
        }
        return report
    }
    private fun capture(view:View,name:String) {
        val image=android.graphics.Bitmap.createBitmap(view.width,view.height,android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(image))
        File(view.context.filesDir,name+".png").outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        image.recycle()
    }
    private fun cancelRemoval(test:Instrumentation,button:TextView,model:String,language:String) {
        fun grid()=android.view.inspector.WindowInspector.getGlobalWindowViews().single { root ->
            views(root).any { it is android.widget.ToggleButton }
        }
        test.runOnMainSync { check(button.performClick()) }
        test.waitForIdleSync()
        test.runOnMainSync { check(views(grid()).filterIsInstance<TextView>().single { it.text=="Delete" }.performClick()) }
        test.waitForIdleSync()
        test.runOnMainSync {
            val root=grid()
            val labels=views(root).filterIsInstance<TextView>()
            check(labels.any { it.text=="$model · Delete" })
            val remove=labels.single { it.text=="Delete" }
            check(!remove.isEnabled)
            labels.filterIsInstance<android.widget.ToggleButton>().single { it.contentDescription==language }.performClick()
            check(remove.isEnabled)
            capture(root,"$model-remove")
            labels.single { it.text=="Cancel" }.performClick()
        }
        test.waitForIdleSync()
    }

    private fun tinyGrid(test:Instrumentation,context:Context,button:TextView) {
        test.runOnMainSync {
            capture(button.parent as View,"tiny-card")
            check(button.isShown && button.performClick())
        }
        test.waitForIdleSync()
        test.runOnMainSync {
            val root=android.view.inspector.WindowInspector.getGlobalWindowViews().single { root ->
                views(root).any { it is android.widget.ToggleButton }
            }
            val items=views(root)
            val toggles=items.filterIsInstance<android.widget.ToggleButton>()
            check(toggles.size==73 && toggles.map { it.contentDescription }.distinct().size==73)
            check(toggles.filter { it.isChecked }.map { it.contentDescription }.toSet()==setOf("English","Italian"))
            if(context.resources.configuration.screenWidthDp>=360 && context.resources.configuration.fontScale<=1f)
                check(toggles[0].parent.parent==toggles[2].parent.parent)
            check(toggles.all { it.text.contains('\n') && it.lineCount>=2 && it.layout.getLineEnd(it.lineCount-1)==it.text.length })
            val labels=items.filterIsInstance<TextView>()
            check(labels.none { "Filipino" in it.text || "Maltese" in it.text || "Qwen3 ASR" in it.text || "Parakeet" in it.text })
            capture(root,"tiny-grid")
            val save=labels.single { it.text=="Save" }
            for(toggle in toggles.filter { it.isChecked }) toggle.performClick()
            check(!save.isEnabled)
            toggles.single { it.contentDescription=="Spanish" }.performClick()
            check(save.isEnabled && save.text=="Save")
            check(Prefs(context).tinyLanguages.isEmpty())
            save.performClick()
            check(Prefs(context).tinyLanguages==listOf("es") && !Models.downloading(context,Models.tiny))
        }
    }
    private fun guidedModel(test:Instrumentation,action:View) {
        val guided=action.parent.parent as View
        check(action.isEnabled && !action.isSelected)
        if(android.animation.ValueAnimator.areAnimatorsEnabled()) {
            val end=SystemClock.uptimeMillis()+8000
            var active=true;var pulsed=false
            while(active && SystemClock.uptimeMillis()<end) {
                test.runOnMainSync {
                    active=guided.isActivated
                    if(guided.scaleX>1f) pulsed=true
                }
                SystemClock.sleep(40)
            }
            check(pulsed && !active && guided.scaleX==1f && guided.scaleY==1f)
        }
        val visible=android.graphics.Rect()
        test.runOnMainSync { action.getLocalVisibleRect(visible) }
        check(visible.height()==action.height && visible.width()==action.width) { "Clipped model action: $visible" }
    }
    fun translationGuide(test:Instrumentation,context:Context):JSONObject {
        val prefs=Prefs(context)
        val old=prefs.translationTarget
        val from=Translation.initial(context,prefs).from
        val missing=Translation.languages(context).first { it!=from && TinyTranslate.files(context,Translation.Direction(from,it))==null }
        check(Downloads.state(context,TinyTranslate.key)?.active!=true)
        try {
            prefs.translationTarget=missing
            val intent=checkNotNull(MainActivity.translationSetup(context,Translation.initial(context,prefs)))
            val activity=test.startActivitySync(intent)
            try {
                var failure:Throwable?=null
                test.runOnMainSync {
                    val root=activity.window.decorView
                    val display=context.resources.displayMetrics
                    root.measure(View.MeasureSpec.makeMeasureSpec(display.widthPixels,View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(display.heightPixels,View.MeasureSpec.EXACTLY))
                    root.layout(0,0,display.widthPixels,display.heightPixels)
                    capture(root,"translate-guided")
                    failure=runCatching {
                        val label="TinyTranslate · "+activity.tr("%1\$s languages",ModelLanguages.all(context).size)
                        val summary=views(root).single { it.contentDescription==label }
                        val button=views(summary.parent as View).filterIsInstance<TextView>().single { it.text==activity.tr("Download") }
                        check(button.isEnabled && button.tag==true)
                        val rect=android.graphics.Rect()
                        check(button.getLocalVisibleRect(rect) && rect.height()==button.height)
                        if(android.os.Build.VERSION.SDK_INT>=29) check(button.performClick())
                    }.exceptionOrNull()
                }
                failure?.let { throw it }
                if(android.os.Build.VERSION.SDK_INT>=29) {
                    test.waitForIdleSync()
                    test.runOnMainSync {
                        val root=android.view.inspector.WindowInspector.getGlobalWindowViews().single { root ->
                            views(root).any { it is android.widget.ToggleButton }
                        }
                        val items=views(root)
                        val toggles=items.filterIsInstance<android.widget.ToggleButton>()
                        check(toggles.size==ModelLanguages.all(context).size)
                        val local=TinyTranslate.local(context)
                        val selection=if(local.size==1) local else local+from+missing
                        check(toggles.filter { it.isChecked }.map { it.contentDescription }.toSet()==selection.map { activity.tr(it) }.toSet())
                        for(toggle in toggles) {
                            val chosen=toggle.contentDescription in setOf(activity.tr(from),activity.tr(missing))
                            if(chosen!=toggle.isChecked) toggle.performClick()
                        }
                        val buttons=items.filterIsInstance<TextView>()
                        val download=buttons.single { it.text==activity.tr("Download") }
                        check(download.isEnabled && Downloads.state(context,TinyTranslate.key)?.active!=true)
                        check(buttons.any { it.text==TinyTranslate.size(context,listOf(from,missing)) })
                        capture(root,"translate-languages")
                        val target=toggles.single { it.contentDescription==activity.tr(missing) }
                        target.performClick()
                        check(!download.isEnabled)
                        target.performClick()
                        toggles.first { !it.isChecked }.performClick()
                        check(download.isEnabled && toggles.count { it.isChecked }==3)
                        buttons.single { it.text==activity.tr("Cancel") }.performClick()
                    }
                }
                check(Downloads.state(context,TinyTranslate.key)?.active!=true)
                return JSONObject().put("direction","$from → $missing").put("highlighted",true).put("download_started",false)
            } finally { test.runOnMainSync { activity.finish() } }
        } finally { prefs.translationTarget=old }
    }

    fun models(test:Instrumentation,context:Context):JSONObject {
        Acceleration.await()
        check(!context.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) { "Unlock the screen for modelui" }
        val prefs=Prefs(context)
        val store=context.getSharedPreferences("lokey",Context.MODE_PRIVATE)
        val previousTarget=store.getString("translation_target",null)
        val original=listOf("tiny_languages","tiny_request","setup_language","layout","quick_layouts","model","speech_model")
            .associateWith { store.getString(it,null) }
        val tiny=!Models.downloading(context,Models.tiny)
        val grid=tiny && android.os.Build.VERSION.SDK_INT>=29 && TinyAsr.missing(context,listOf("it","en")).isEmpty()
        val first=tiny && !TinyAsr.installed(context)
        if(grid || first) {
            prefs.setupLanguage="Italian";prefs.layout="qwerty";prefs.quickLayouts=listOf("intl")
            prefs.tinyLanguages=emptyList()
        }
        val activity=test.startActivitySync(Intent().setClass(context,MainActivity::class.java).putExtra("page","models").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        test.runOnMainSync { activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        fun page()=views(activity.window.decorView)
        try {
            lateinit var views:List<View>
            test.waitForIdleSync();test.runOnMainSync { views=page() }
            val labels=views.filterIsInstance<TextView>().map { it.text.toString() }
            val buttons=views.filterIsInstance<TextView>().filter { it.contentDescription?.startsWith("Model action: ")==true }
            val actions=buttons.map { it.contentDescription.toString().removePrefix("Model action: ") }
            val expected=setOf("gemma","qwen","parakeet","qwen_asr","cohere","tinyasr")
            check(actions.toSet()==expected && actions.size==expected.size)
            check(labels.none { it in listOf("Set up language & models","Choose file","Choose audio encoder") })
            check("Chooses text and speech models for your language." in labels)
            check(labels.containsAll(listOf("Prediction","Speak","Translate","TinyTranslate","Models & inference credits")))
            val gemma=views.single { it.contentDescription?.startsWith("Gemma 3 · ")==true }
            val terms=views.filterIsInstance<TextView>().single { it.text=="Gemma Terms of Use" }
            test.runOnMainSync {
                val trash=views.single { it.contentDescription=="Delete Gemma 3?" }
                check(!terms.isShown && !trash.isShown)
                check(gemma.performClick() && terms.isShown && terms.isClickable)
                check(trash.isShown==Models.ready(context,Models.text.first()))
                check(gemma.performClick() && !terms.isShown && !trash.isShown)
            }
            check(context.tr("Prediction · 0.8B · Base · Q4_K_M") in labels)
            check(ModelCredits.all.single { it.id=="qwen" }.format=="Q4_K_M")
            check(views.count { it.contentDescription?.toString()?.endsWith(" logo")==true }==actions.size+1)
            val translationCount=context.tr("%1\$s languages",ModelLanguages.all(context).size)
            val translate=views.single { it.contentDescription=="TinyTranslate · $translationCount" }
            check(CustomizationUiChecks.views(translate).any { it.contentDescription=="Telegram logo" })
            val card=translate.parent.parent as View
            val remove=views.single { it.contentDescription=="Delete TinyTranslate?" }
            check(!remove.isShown)
            test.runOnMainSync {
                capture(card,"translate-card")
                check(translate.performClick())
            }
            test.waitForIdleSync()
            test.runOnMainSync {
                if(TinyTranslate.directory(context).isDirectory && Downloads.state(context,TinyTranslate.key)?.active!=true)
                    check(remove.isShown && remove is TextView && remove.text=="Delete")
                capture(card,"translate-details")
                translate.performClick()
            }
            test.waitForIdleSync()
            check(!remove.isShown)
            if(android.os.Build.VERSION.SDK_INT>=29 && TinyTranslate.local(context).contains("English") &&
                Downloads.state(context,TinyTranslate.key)?.active!=true) {
                val action=CustomizationUiChecks.views(translate.parent as View).filterIsInstance<TextView>()
                    .single { it.text=="Languages" || it.text=="Download" }
                cancelRemoval(test,action,"TinyTranslate","English")
                check("English" in TinyTranslate.local(context))
            }
            check(views.any { it.contentDescription=="Cohere Labs logo" })
            val models=Models.text+Models.voices
            for(model in models) {
                if(model==Models.tiny) {
                    check(views.any { it.contentDescription=="Telegram logo" } && "TinyASR" in labels)
                    val manage=views.filterIsInstance<TextView>().single { it.text=="Manage languages" }
                    if(grid) {
                        check("CPU · IT, EN" in labels && manage.isShown)
                        tinyGrid(test,context,manage)
                        cancelRemoval(test,manage,"TinyASR","Spanish")
                        check(manage.isShown && page().filterIsInstance<TextView>().any { it.text=="CPU · ES" })
                        val use=buttons.single { it.contentDescription=="Model action: tinyasr" }
                        test.runOnMainSync {
                            if(!use.isSelected) check(use.text=="Use model" && use.performClick())
                            check(use.isSelected && Models.selectedVoice(context,prefs)==Models.tiny)
                        }
                    } else if(first) {
                        val download=buttons.single { it.contentDescription=="Model action: tinyasr" }
                        check(!manage.isShown && download.text=="Download")
                        test.runOnMainSync {
                            try {
                                download.performClick()
                                check(Models.downloading(context,model) && prefs.tinyRequest==listOf("it","en"))
                                check(download.text=="Cancel download")
                                download.performClick()
                                check(!Models.downloading(context,model) && prefs.tinyRequest.isEmpty() && prefs.tinyLanguages.isEmpty())
                            } finally {
                                if(Models.downloading(context,model)) Downloads.cancel(context,"model:${model.id}")
                            }
                        }
                    }
                    continue
                }
                val count=ModelLanguages.forModel(context,model.id).size
                check(Models.downloadSize(context,model)+" · "+context.tr("%1\$s languages",count) in labels)
            }
            SetupChecks.checkModelFlags(test,activity)
            val installed=models.filter { Models.ready(context,it) }
            if(installed.isEmpty()) {
                check(buttons.none { it.isSelected } && labels.none { it.endsWith("●") })
                val id=Models.recommended(ModelLanguages.selected(context,prefs)).first
                val model=Models.text.first { it.id==id }
                check(model.title+" · text model · "+Models.downloadSize(context,model) in labels)
                val download=views.filterIsInstance<TextView>().single { it.text.toString()=="Download suggested model" }
                check(!download.isSelected && download.contentDescription==download.text)
                val previous=prefs.model
                test.runOnMainSync {
                    check(models.none { Models.downloading(context,it) })
                    // Cancel before the main thread can dispatch the download job.
                    try {
                        download.performClick()
                        check(models.filter { Models.downloading(context,it) }==listOf(model))
                        check(download.text.toString()=="Cancel download" && !download.isSelected)
                        download.performClick()
                        check(models.none { Models.downloading(context,it) } && download.text.toString()=="Download suggested model")
                    } finally {
                        for(entry in models) if(Models.downloading(context,entry)) Downloads.cancel(context,"model:${entry.id}")
                        prefs.model=previous
                    }
                }
            } else {
                val automatic=views.single { it.contentDescription=="Select automatic model" } as TextView
                check(automatic.isSelected==(prefs.model=="auto"))
                check(automatic.compoundDrawablesRelative[0]==null)
                check(page().filterIsInstance<TextView>().none { it.text=="Download suggested model" })
                val selected=buttons.first { it.isSelected };val available=buttons.first { !it.isSelected }
                check(selected.currentTextColor!=available.currentTextColor)
            }
            val ranks=views.filterIsInstance<TextView>().filter { it.text.toString() in listOf("Prediction","Speak","Translate") }
            check(ranks.map { it.text.toString() }==listOf("Prediction","Speak","Translate"))
            check(ranks.all { it.textSize>=19*context.resources.displayMetrics.density })
            val credits=views.filterIsInstance<TextView>().first { it.text.toString()=="Models & inference credits" }
            val allowed=context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED
            val mic=views.filterIsInstance<TextView>().single { it.text.toString()==if(allowed) "Microphone is allowed" else "Allow microphone" }
            check(mic.isSelected==allowed && mic.isClickable && mic.compoundDrawablesRelative[0] is FeelIcon)
            val language=views.filterIsInstance<TextView>().single { it.contentDescription=="Automatic model language" }
            check(language.text.startsWith(ModelLanguages.selected(context,prefs).flag()))
            check(views.indexOf(mic)<views.indexOf(ranks.last()) && views.indexOf(translate)<views.indexOf(credits))
            SystemClock.sleep(300)
            val bitmap=test.uiAutomation.takeScreenshot() ?: error("Cannot capture model page")
            File(context.filesDir,"models-clean.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle()
            val pins=JSONObject(context.assets.open("runtimes.json").bufferedReader().use { it.readText() })
            check(pins.keys().asSequence().toSet()==setOf("loina-core","llama.cpp","whisper.cpp","tinyasr","tinytranslate"))
            for(name in pins.keys()) check(pins.getJSONObject(name).getString("revision").matches(Regex("[a-f0-9]{40}")))
            for(model in ModelCredits.all) check(context.assets.open("licenses/${model.file}").use { it.readBytes() }.size>1000)
            val creditsActivity=test.startActivitySync(Intent().setClass(context,CreditsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            test.waitForIdleSync();SystemClock.sleep(400)
            val providerLabels=ArrayList<String>()
            fun collect(view:View,labels:MutableList<String>) {
                if(view is TextView) labels.add(view.text.toString())
                if(view is ViewGroup) for(i in 0 until view.childCount) collect(view.getChildAt(i),labels)
            }
            test.runOnMainSync { collect(creditsActivity.window.decorView,providerLabels) }
            val people=listOf("The people behind Lokey.","Developer","Ninnix","Contributors","Federico (@federicoguastella0)","MXC48","Andrea Baccega (@vekexasia)")
            check(providerLabels.windowed(people.size).contains(people))
            val profile=android.content.IntentFilter(Intent.ACTION_VIEW).apply {
                addDataScheme("https");addDataAuthority("github.com",null)
                addDataPath("/vekexasia",android.os.PatternMatcher.PATTERN_LITERAL)
            }
            val monitor=test.addMonitor(profile,null,true)
            try {
                test.runOnMainSync {
                    val name=CustomizationUiChecks.views(creditsActivity.window.decorView).filterIsInstance<TextView>().single { it.text==people.last() }
                    check((name.parent.parent as View).performClick())
                }
                check(monitor.hits==1)
            } finally { test.removeMonitor(monitor) }
            check(providerLabels.containsAll(listOf("Models","Inference","loina-core","llama.cpp","whisper.cpp","TinyASR","TinyTranslate")))
            check("Mechanical switch recordings" !in providerLabels)
            check("Model license" !in providerLabels)
            test.runOnMainSync {
                for(name in listOf("Gemma 3","llama.cpp")) {
                    val title=CustomizationUiChecks.views(creditsActivity.window.decorView).filterIsInstance<TextView>().first { it.text==name }
                    (title.parent.parent as View).performClick()
                }
            }
            val opened=ArrayList<String>()
            test.runOnMainSync { collect(creditsActivity.window.decorView,opened) }
            check(opened.containsAll(listOf("Original model & provider","GGUF source","Model license","Source at this revision","License & contributor notices")))
            val bitmapCredits=test.uiAutomation.takeScreenshot() ?: error("Cannot capture credits")
            File(context.filesDir,"models-credits.png").outputStream().use { bitmapCredits.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) };bitmapCredits.recycle()
            test.runOnMainSync { creditsActivity.finish() }
            val inputActivity=test.startActivitySync(Intent().setClass(context,CreditsActivity::class.java).putExtra("section","input").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            val inputLabels=ArrayList<String>();test.waitForIdleSync()
            test.runOnMainSync { collect(inputActivity.window.decorView,inputLabels) }
            check(inputLabels.containsAll(listOf("Mechanical switch recordings","Great Wave artwork","Keyboard & language data","lucide")))
            check("Inference" !in inputLabels && "Model license" !in inputLabels)
            SystemClock.sleep(400)
            val bitmapInput=test.uiAutomation.takeScreenshot() ?: error("Cannot capture input credits")
            File(context.filesDir,"input-credits.png").outputStream().use { bitmapInput.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) };bitmapInput.recycle()
            test.runOnMainSync { inputActivity.finish() }
            if(installed.none { it in Models.voices }) {
                test.runOnMainSync { views.filterIsInstance<TextView>().single { it.text=="Keyboard" }.performClick() }
                test.waitForIdleSync()
                test.runOnMainSync {
                    val keys=page().filterIsInstance<KeyboardView>().single().accessibilityNodeProvider
                    val enter=(0 until keys.createAccessibilityNodeInfo(View.NO_ID)!!.childCount).first {
                        keys.createAccessibilityNodeInfo(it)?.contentDescription?.startsWith("Enter, hold to record")==true
                    }
                    check(keys.performAction(enter,AccessibilityNodeInfo.ACTION_LONG_CLICK,null))
                }
                test.waitForIdleSync()
                val target=Models.recommended(ModelLanguages.dictationLanguage(context,prefs)).second
                lateinit var action:View
                test.runOnMainSync {
                    action=page().single { it.contentDescription=="Model action: $target" }
                }
                guidedModel(test,action)
            }
            val from=Translation.initial(context,prefs).from
            val missing=Translation.languages(context).firstOrNull { it!=from && TinyTranslate.files(context,Translation.Direction(from,it))==null }
            val guide=missing!=null && prefs.toolEnabled("translate") && Downloads.state(context,TinyTranslate.key)?.active!=true
            if(guide) {
                prefs.translationTarget=checkNotNull(missing)
                test.runOnMainSync { page().filterIsInstance<TextView>().single { it.text=="Keyboard" }.performClick() }
                test.waitForIdleSync()
                test.runOnMainSync {
                    val keys=page().filterIsInstance<KeyboardView>().single().accessibilityNodeProvider
                    val tools=(0 until keys.createAccessibilityNodeInfo(View.NO_ID)!!.childCount).first {
                        keys.createAccessibilityNodeInfo(it)?.contentDescription?.startsWith("?123")==true
                    }
                    check(keys.performAction(tools,AccessibilityNodeInfo.ACTION_LONG_CLICK,null))
                    val item=keyboardTools.indices.first { keys.createAccessibilityNodeInfo(2000+it)?.contentDescription=="Translate" }
                    check(keys.performAction(2000+item,AccessibilityNodeInfo.ACTION_CLICK,null))
                }
                test.waitForIdleSync();SystemClock.sleep(400)
                lateinit var action:TextView
                test.runOnMainSync {
                    val summary=page().single { it.contentDescription=="TinyTranslate · $translationCount" }
                    val header=CustomizationUiChecks.views(summary.parent as View).filterIsInstance<TextView>()
                    check(header.any { it.text==translationCount } && header.none { '→' in it.text })
                    action=header.single { it.text=="Download" }
                    check(action.isEnabled && action.tag==true)
                    capture(activity.window.decorView,"translate-guided")
                }
                guidedModel(test,action)
                check(Downloads.state(context,TinyTranslate.key)?.active!=true)
            }
            return JSONObject().put("tiny_language_grid",grid).put("tiny_first_download",first)
                .put("curated_models",actions.size).put("compact_sizes_and_languages",true).put("expandable_flags",true)
                .put("setup_and_import_controls_removed",true).put("concise_automatic_description",true)
                .put(if(installed.isEmpty()) "suggested_text_only" else "selected_and_available_colors_differ",true)
                .put("provider_logos",actions.size+1).put("large_section_titles",true).put("credits_below_microphone",true)
                .put("translate_below_speak",true).put("translate_tool_highlight",guide)
                .put("translation_delete_in_details",true)
                .put("pinned_runtime_sources",pins.length()).put("model_licenses_available_offline",ModelCredits.all.size)
                .put("developer_and_contributors_separate",true).put("input_and_design_credits_separate",true)
        } finally {
            test.runOnMainSync { activity.finish() }
            store.edit().putString("translation_target",previousTarget).apply()
            if(grid || first) store.edit().apply { original.forEach { (key,value) -> putString(key,value) } }.apply()
        }
    }
}
