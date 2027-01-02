package org.lokey.app

import android.graphics.Typeface
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout

internal class ModelNotice private constructor(root:ImeLayout,prefs:Prefs,model:Models.Model,upgrade:Models.Replacement):LinearLayout(root.context) {
    companion object {
        fun hide(root:ImeLayout) {
            if(root.getChildAt(0) is ModelNotice) root.removeViewAt(0)
        }

        fun show(root:ImeLayout,prefs:Prefs,info:EditorInfo) {
            hide(root)
            if(!prefs.setupComplete || !UsageLearning.allowed(info.inputType,info.imeOptions)) return
            val (model,upgrade)=Models.upgrade(root.context,prefs) ?: return
            root.addView(ModelNotice(root,prefs,model,upgrade),0)
        }
    }

    init {
        val style=ToolStyle(context,prefs)
        val colors=style.colors
        val gap=style.dp(6)
        layoutParams=LayoutParams(-1,-2).apply { setMargins(gap,gap,gap,0) }
        background=style.shape(colors.keys)
        gravity=Gravity.CENTER_VERTICAL
        val title=context.getString(R.string.ui_upgrade_title)
        val message=context.getString(R.string.ui_upgrade_message,upgrade.previous,upgrade.title)
        val review=LinearLayout(context).apply {
            orientation=VERTICAL
            setPaddingRelative(2*gap,gap,0,gap)
            addView(style.text(title,14f).apply {
                setPadding(0,0,0,0)
                setTypeface(typeface,Typeface.BOLD)
                compoundDrawablePadding=gap
                val next=FeelIcon(FeelIcon.Kind.Next,style.dp(15),colors.ink).apply { isAutoMirrored=true }
                setCompoundDrawablesRelativeWithIntrinsicBounds(null,null,next,null)
            },LayoutParams(-2,-2))
            addView(style.text(message,13f).apply { setPadding(0,style.dp(2),0,0) })
            isFocusable=true
            contentDescription=title+". "+message+" "+context.tr("Models")
            setOnClickListener { context.startActivity(MainActivity.modelSetup(context,model.id)) }
        }
        addView(review,LayoutParams(0,-2,1f))
        addView(ToolButton(context,"close",context.tr("Close"),colors.ink) {
            prefs.dismissUpgrade(model)
            hide(root)
        },LayoutParams(style.dp(48),style.dp(48)))
    }
}
