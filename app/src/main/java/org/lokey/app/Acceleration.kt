package org.lokey.app

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object Acceleration {
    @Volatile var npu=false
        private set
    @Volatile private var textCpu=false
    @Volatile private var speechCpu=false
    val textNpu get()=npu && !textCpu
    val speechNpu get()=npu && !speechCpu
    @Volatile var checked=false
        private set
    @Volatile var lowEnd=false
        private set
    private var started=false
    private val done=CountDownLatch(1)
    @Synchronized fun start(context:android.content.Context?=null) {
        if(context!=null) {
            val manager=context.getSystemService(android.app.ActivityManager::class.java)
            val memory=android.app.ActivityManager.MemoryInfo()
            manager.getMemoryInfo(memory)
            lowEnd=manager.isLowRamDevice || memory.totalMem<=4L*1024*1024*1024 || Runtime.getRuntime().availableProcessors()<=4
        }
        if(started) return
        started=true
        Thread({
            try { npu=Native.npuAvailable() } catch(_:LinkageError) { npu=false }
            finally { checked=true;done.countDown() }
        },"lokey-acceleration").start()
    }
    fun await():Boolean { start();check(done.await(15,TimeUnit.SECONDS)) { "Acceleration probe timed out" };return npu }
    // A runtime falling back to CPU says nothing about the other runtime.
    fun observed(backend:String,speech:Boolean=false) {
        if(!checked || !npu) return
        if(speech) speechCpu=backend=="CPU" else textCpu=backend=="CPU"
    }
}
