package org.lokey.app

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityEvent.*
import android.view.accessibility.AccessibilityWindowInfo

open class ScreenContextService:AccessibilityService() {
    companion object {
        internal const val EVENTS=TYPE_WINDOW_STATE_CHANGED or TYPE_WINDOWS_CHANGED or
            TYPE_WINDOW_CONTENT_CHANGED or TYPE_VIEW_SCROLLED or TYPE_VIEW_CLICKED or TYPE_VIEW_FOCUSED
    }
    private val main=Handler(Looper.getMainLooper())
    private val thread=HandlerThread("lokey-screen",android.os.Process.THREAD_PRIORITY_BACKGROUND)
    private val worker by lazy { thread.start();Handler(thread.looper) }
    @Volatile internal var generation=0L
        private set

    override fun onServiceConnected() {
        if(!Prefs(this).screenContext) { disableSelf();return }
        ScreenContext.service=this
        if(Build.VERSION.SDK_INT>=33) setCacheEnabled(false)
        watch(ScreenContext.watching)
    }

    internal fun watch(app:String?) {
        invalidate(app,0)
        val info=serviceInfo ?: return
        val types=if(app==null) 0 else EVENTS
        if(info.eventTypes!=types) serviceInfo=info.apply { eventTypes=types }
    }

    override fun onAccessibilityEvent(event:AccessibilityEvent) {
        val app=ScreenContext.watching ?: return
        val pkg=event.packageName?.toString()
        if(pkg==packageName) return
        if(event.eventType==TYPE_WINDOWS_CHANGED) {
            if(event.windowChanges and (WINDOWS_CHANGE_ACTIVE or WINDOWS_CHANGE_FOCUSED or WINDOWS_CHANGE_TITLE or
                WINDOWS_CHANGE_ADDED or WINDOWS_CHANGE_REMOVED)!=0) invalidate(app)
        } else if(pkg!=app) {
            if(event.eventType==TYPE_WINDOW_STATE_CHANGED || event.eventType==TYPE_VIEW_FOCUSED || event.eventType==TYPE_VIEW_CLICKED) invalidate(null)
        } else if(relevant(event)) invalidate(app)
    }

    // Drop the old session before debouncing. Even the same editor in the same window
    // can now belong to a different chat. A scan already in Binder cannot publish.
    private fun invalidate(app:String?,delay:Long=180) {
        val ticket=++generation
        main.removeCallbacksAndMessages(null)
        if(thread.isAlive) worker.removeCallbacksAndMessages(null)
        if(ScreenContext.service!==this) return
        ScreenContext.changed(null)
        if(app==null) return
        worker.postDelayed({
            if(ticket!=generation) return@postDelayed
            val text=try { capture(app,ticket) } catch(_:RuntimeException) { "" }
            if(ticket==generation) main.post { publish(ticket,app,text) }
        },delay)
    }

    internal fun publish(ticket:Long,app:String,text:String) {
        if(ticket==generation && ScreenContext.service===this && app==ScreenContext.watching)
            ScreenContext.changed(text)
    }

    @Suppress("DEPRECATION")
    private fun capture(app:String,ticket:Long):String {
        if(getSystemService(KeyguardManager::class.java).isKeyguardLocked) return ""
        val all=windows
        try {
            val window=all.firstOrNull { it.isFocused && it.type==AccessibilityWindowInfo.TYPE_APPLICATION } ?: return ""
            if(ticket!=generation) return ""
            val root=(if(Build.VERSION.SDK_INT>=33) window.getRoot(0) else window.root) ?: return ""
            try {
                if(root.packageName?.toString()!=app || root.windowId!=window.id || ticket!=generation) return ""
                return ScreenText(app).collect(root) { ticket==generation }
            } finally { root.release() }
        } finally { if(Build.VERSION.SDK_INT<33) all.forEach { it.recycle() } }
    }

    override fun onInterrupt() { invalidate(null) }

    private fun disconnect() {
        if(ScreenContext.service!==this) return
        ScreenContext.service=null
        invalidate(null)
        ScreenContext.changed(null)
    }
    override fun onUnbind(intent:Intent?):Boolean { disconnect();return super.onUnbind(intent) }
    override fun onDestroy() {
        disconnect()
        if(thread.isAlive) thread.quitSafely()
        super.onDestroy()
    }

    private fun relevant(event:AccessibilityEvent)=when(event.eventType) {
        TYPE_WINDOW_STATE_CHANGED,TYPE_VIEW_CLICKED,TYPE_VIEW_FOCUSED -> true
        TYPE_VIEW_SCROLLED -> !event.className.toString().endsWith("EditText")
        TYPE_WINDOW_CONTENT_CHANGED -> {
            val mask=CONTENT_CHANGE_TYPE_SUBTREE or CONTENT_CHANGE_TYPE_TEXT or CONTENT_CHANGE_TYPE_PANE_TITLE or
                CONTENT_CHANGE_TYPE_PANE_APPEARED or CONTENT_CHANGE_TYPE_PANE_DISAPPEARED
            !event.className.toString().endsWith("EditText") && (event.contentChangeTypes==0 || event.contentChangeTypes and mask!=0)
        }
        else -> false
    }
}
