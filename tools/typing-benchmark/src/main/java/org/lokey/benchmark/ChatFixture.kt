package org.lokey.benchmark

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

// Runs in the benchmark APK, across the process boundary from the IME.
// Both conversations deliberately keep the same window, editor, selection and draft.
class ChatFixture:Activity() {
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val chat=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;setPadding(24,60,24,24) }
        val message=TextView(this).apply { text="Can you bring the guitar?" }
        val editor=EditText(this).apply {
            inputType=InputType.TYPE_CLASS_TEXT
        }
        fun button(label:String,action:()->Unit) {
            chat.addView(Button(this).apply { text=label;setOnClickListener { action() } })
        }
        button("SWITCH THREAD") {
            message.text=if(message.text.endsWith("guitar?")) "Can you bring the pizza?" else "Can you bring the guitar?"
        }
        button("NEW MESSAGE") { message.postDelayed({ message.text="Can you bring the telescope?" },750) }
        button("CLOSE KEYBOARD") { getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(editor.windowToken,0) }
        button("FINISH TEST") { finish() }
        chat.addView(message);chat.addView(editor)
        setContentView(chat)
        editor.requestFocus()
        editor.postDelayed({ getSystemService(InputMethodManager::class.java).showSoftInput(editor,0) },300)
    }
}
