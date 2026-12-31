package org.lokey.app

import android.app.Instrumentation
import android.content.Context
import org.json.JSONObject

object ScreenChecks {
    fun live(test:Instrumentation,context:Context,model:String):JSONObject=error("Requires GitHub Full")
    fun run(test:Instrumentation,context:Context,ui:Boolean):JSONObject {
        val services=context.packageManager.getPackageInfo(context.packageName,android.content.pm.PackageManager.GET_SERVICES).services!!
        check(services.none { it.permission=="android.permission.BIND_ACCESSIBILITY_SERVICE" })
        check(runCatching { Class.forName("org.lokey.app.ScreenContextService") }.exceptionOrNull() is ClassNotFoundException)
        return JSONObject().put("service_absent",true)
    }
}
