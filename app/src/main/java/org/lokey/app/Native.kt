package org.lokey.app

object Native {
    external fun dotprod():Boolean
    internal val optimized=BuildConfig.DOTPROD && try {
        System.loadLibrary("lokey-cpu")
        dotprod() && run { System.loadLibrary("lokey-dotprod");true }
    } catch(_:UnsatisfiedLinkError) { false }
    init { if(!optimized) System.loadLibrary("lokey") }
    external fun npuAvailable():Boolean
    external fun beginModelUse(kind:Int)
    external fun endModelUse(kind:Int)
    external fun touchModel(kind:Int)
    external fun modelGeneration(kind:Int):Long
    external fun modelIdleMillis(kind:Int):Long
    external fun modelUsers(kind:Int):Int
    external fun residentModels():Int
    external fun nextModelIdleMillis(idleMillis:Long):Long
    external fun trimModels(idleMillis:Long):Int
    private fun modelChanged() { ModelMemory.changed() }
    external fun loadText(path: String,accelerator:Int=0): Boolean
    external fun textBackend():String
    external fun resetText()
    external fun cancelText()
    external fun prefill(context:String,language:String):Boolean
    external fun tokenSuffix(text:String,budget:Int):String
    external fun promptTokens(context:String,language:String):Int
    external fun predict(text: String): String
    external fun rank(context: String, language: String, words: Array<String>): FloatArray
    fun interface Words { fun words(value:String) }
    external fun complete(context:String,language:String,prefix:String,edits:Int=0,first:Words?=null):String
    external fun phrase(context:String,language:String,first:String):String
    external fun score(context:String,language:String,words:Array<String>):FloatArray
    external fun letters(): FloatArray
    external fun loadSpeech(path: String,projector:String="",accelerator:Int=0): Boolean
    external fun loadTiny(path:String,packs:String):Boolean
    external fun repackQwen(source:String,decoder:String,encoder:String):Boolean
    external fun speechBackend():String
    external fun transcribe(samples:FloatArray,language:String=""):String
    external fun cancelSpeech()
    external fun loadTranslator(path:String):Boolean
    external fun loadTinyTranslator(packs:Array<String>,threads:Int,beam:Int):Boolean
    external fun translate(request:String,epoch:Long,sink:Translation.Sink):String
    external fun cancelTranslation():Long
    external fun closeTranslator()
    external fun unloadModel(path:String,voice:Boolean)
    external fun release()
}
