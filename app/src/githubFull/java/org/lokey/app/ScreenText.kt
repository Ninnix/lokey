package org.lokey.app

import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

// Android's child order can be reversed, especially in recycled message lists.
internal class ScreenText(private val app:String) {
    private class Line(val rect:Rect,val text:String)
    private val lines=ArrayList<Line>()
    private val editor=Rect()
    private var headerBottom=0
    private var remaining=160

    fun collect(root:AccessibilityNodeInfo,current:()->Boolean):String {
        val deadline=SystemClock.uptimeMillis()+120
        fun visit(node:AccessibilityNodeInfo,depth:Int) {
            if(!add(node) || depth>=18) return
            for(i in node.childCount-1 downTo 0) {
                // Charge attempts, including missing children and rejected subtrees.
                if(--remaining<=0 || !current() || SystemClock.uptimeMillis()>=deadline) return
                val child=if(Build.VERSION.SDK_INT>=33) node.getChild(i,0) else node.getChild(i)
                if(child!=null) try { visit(child,depth+1) } finally { child.release() }
            }
        }
        visit(root,0)
        return result()
    }

    fun add(node:AccessibilityNodeInfo):Boolean {
        if(node.packageName?.toString()!=app || node.isPassword || node.inputType!=0 && !UsageLearning.allowed(node.inputType,0) ||
            Build.VERSION.SDK_INT>=34 && node.isAccessibilityDataSensitive) return false
        val type=node.className?.toString().orEmpty().substringAfterLast('.')
        if(node.isEditable || type.endsWith("EditText")) {
            if(node.isFocused && node.isVisibleToUser)
                node.getBoundsInScreen(editor)
            return false
        }
        val id=node.viewIdResourceName.orEmpty().substringAfterLast('/')
        if(node.isCheckable || control.containsMatchIn(type) || chrome.containsMatchIn(id)) return false
        if(!node.isVisibleToUser || node.isClickable || node.isHeading || node.isShowingHintText || node.isScrollable ||
            node.childCount!=0 || !node.isEnabled) return true
        val value=node.text ?: return true
        if(value.length !in 2..384) return true
        val text=value.toString().trim().replace(spaces," ")
        val rect=Rect()
        node.getBoundsInScreen(rect)
        if(rect.isEmpty) return true
        val label=text.lowercase()
        if(label in presence) headerBottom=maxOf(headerBottom,rect.bottom)
        if(label in labels || text.none(Char::isLetter) || time.matches(label) || text.any(Char::isISOControl) ||
            text.count(Char::isDigit)>=3 || sensitive.containsMatchIn(text)) return true
        lines.add(Line(rect,text))
        return true
    }

    fun result():String {
        if(editor.isEmpty) return ""
        val seen=HashSet<String>()
        var space=1024
        val recent=lines.filter { it.rect.bottom<=editor.top && it.rect.top>=headerBottom &&
            it.rect.right>editor.left && it.rect.left<editor.right }
            .sortedWith(compareByDescending<Line> { it.rect.bottom }.thenByDescending { it.rect.left })
            .filter { seen.add(it.text.lowercase()) }.take(10)
            .takeWhile { space-=it.text.length+1;space>=0 }
        return recent.sortedWith(compareBy({ it.rect.top },{ it.rect.left })).joinToString("\n") { it.text }
    }

    companion object {
        private val spaces=Regex("""\s+""")
        private val time=Regex("""\p{Nd}{1,2} ?[ap]\.? ?m\.?""")
        private val control=Regex("button|toolbar|actionbar|menu|spinner|switch|seekbar|tablayout|imageview",RegexOption.IGNORE_CASE)
        private val chrome=Regex("toolbar|action_bar|avatar|username|sender|contact_name|header|title|status|timestamp|date_divider|password|passcode|otp|credit_card",RegexOption.IGNORE_CASE)
        private val presence=setOf("online","offline","typing…","typing...")
        private val labels=presence+setOf("today","yesterday","send","reply","read","delivered",
            "type a message","message","write a message","search","back","cancel","more","ok","edited","seen","unread messages")
        private val sensitive=Regex("""[@•●*]|://|\w\.\w|[a-zA-Z0-9_=-]{24}|\b(password|passcode|pin|otp|code|token|secret|verification|one.time|security|recovery|cvv|iban|balance|account|card number|api key|private key|seed phrase|one time|codice|contraseña|passwort)\b""",RegexOption.IGNORE_CASE)
    }
}

@Suppress("DEPRECATION")
internal fun AccessibilityNodeInfo.release() { if(Build.VERSION.SDK_INT<33) recycle() }
