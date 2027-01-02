package org.lokey.app

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.math.sqrt

class Voice(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val worker=ModelMemory.Worker("lokey-transcription",ModelMemory.SPEECH)
    private val stats by lazy { TypingStats.shared(context) }
    @Volatile private var active = false
    @Volatile private var processing = false
    @Volatile private var generation = 0
    @Volatile private var paused = false
    private val pauseLock=Object()
    private fun load(model:Models.Model) {
        check(Models.ready(context,model)) { context.tr("Add %1\$s in Lokey → Models",model.title) }
        val file=Models.file(context,model)
        val encoder=model.parts.firstOrNull()?.let { Models.file(context,it) }
        val packs=if(model==Models.tiny) TinyAsr.config(context) else ""
        val identity="${model.id}:${file.length()}:${file.lastModified()}:${encoder?.length()}:${encoder?.lastModified()}:$packs"
        if(identity!=loaded || loadedGeneration!=Native.modelGeneration(ModelMemory.SPEECH)) {
            loaded=""
            val ok=if(model==Models.tiny) Native.loadTiny(file.path,packs) else Native.loadSpeech(file.path,encoder?.path ?: "")
            check(ok) { context.tr("Could not load %1\$s",model.title) }
            if(model!=Models.tiny) Acceleration.observed(Native.speechBackend(),speech=true)
            loaded=identity
            loadedGeneration=Native.modelGeneration(ModelMemory.SPEECH)
        }
    }
    private var audio: AudioRecord? = null
    fun prepare(model:Models.Model=Models.selectedVoice(context,Prefs(context))) {
        worker.execute { synchronized(speechLock) { try { if(Models.ready(context,model)) load(model) } catch(_:Exception) { } } }
    }
    @SuppressLint("MissingPermission")
    fun start(level: (Float, Long) -> Unit,complete: (String?, String?) -> Unit,trackTiming:Boolean=false,
        language:ModelLanguages.Language=ModelLanguages.dictationLanguage(context,Prefs(context)),
        model:Models.Model=Models.selectedVoice(context,Prefs(context),language),started:()->Unit={}) {
        if (active) return
        active = true
        paused = false
        val ticket = ++generation
        Thread({
            var recorder: AudioRecord? = null
            try {
                val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                check(min > 0) { context.tr("Microphone format unavailable") }
                recorder = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(8192, min))
                check(recorder.state == AudioRecord.STATE_INITIALIZED) { context.tr("Cannot open microphone") }
                audio = recorder
                val samples = FloatArray(16000 * 60)
                val buffer = ShortArray(800)
                var count = 0
                var running=false
                if(active && ticket==generation) {
                    recorder.startRecording()
                    check(recorder.recordingState==AudioRecord.RECORDSTATE_RECORDING) { context.tr("Cannot open microphone") }
                    running=true
                    main.post { if(active && ticket==generation) started() }
                    prepare(model)
                }
                while (active && ticket == generation && count < samples.size - buffer.size) {
                    if(paused) {
                        if(running) { recorder.stop();running=false }
                        synchronized(pauseLock) { while(active && ticket==generation && paused) pauseLock.wait() }
                        continue
                    }
                    if(!running) { recorder.startRecording();running=true }
                    val n = recorder.read(buffer, 0, buffer.size)
                    check(n >= 0 || !active) { context.tr("Microphone interrupted") }
                    if (n <= 0) break
                    if(paused) continue
                    var energy = 0f
                    for (i in 0 until n) { val sample = buffer[i] / 32768f; samples[count++] = sample; energy += sample * sample }
                    val amplitude = sqrt(energy / n).coerceIn(0f, 1f)
                    val millis = count * 1000L / 16000
                    main.post { if (ticket == generation) level(amplitude, millis) }
                }
                if (ticket != generation) return@Thread
                active = false
                if (count < 1600) { main.post { complete(null, context.tr("Hold a little longer and speak")) }; return@Thread }
                worker.execute {
                    try {
                        val result=synchronized(speechLock) {
                            if(ticket!=generation) return@execute
                            processing=true;load(model)
                            if(ticket!=generation) return@execute
                            val hint=when(model.id) {
                                "qwen_asr" -> ModelLanguages.dictationHint(language,Native.speechBackend().startsWith("HTP"))
                                "cohere" -> language.base.takeIf { language.cohere }.orEmpty()
                                else -> ""
                            }
                            transcribe(samples.copyOf(count),hint,if(trackTiming) { elapsed ->
                                if(ticket==generation) stats.speechSample(model.id,count,elapsed)
                            } else null)
                        }
                        main.post { if (ticket == generation) complete(result, null) }
                    } catch (error: Exception) { main.post { if (ticket == generation) complete(null, error.message ?: context.tr("Transcription failed")) } }
                    finally { processing=false }
                }
            } catch (error: Exception) {
                active = false
                main.post { if (ticket == generation) complete(null, error.message ?: context.tr("Recording failed")) }
            } finally {
                try { recorder?.stop() } catch (_: IllegalStateException) { }
                recorder?.release(); audio = null
            }
        }, "lokey-microphone").start()
    }
    fun pause(value:Boolean):Boolean {
        if(!active) return false
        synchronized(pauseLock) { paused=value;pauseLock.notifyAll() }
        return true
    }
    fun stop() {
        synchronized(pauseLock) { active=false;paused=false;pauseLock.notifyAll() }
        try { audio?.stop() } catch (_: IllegalStateException) { }
    }
    fun cancel() { generation++; stop(); if(processing) Native.cancelSpeech() }
    fun close() { cancel(); worker.shutdown() }
    companion object {
        internal fun insertion(text:String,before:Char?,wordSpaces:Boolean):String {
            if(!wordSpaces) return text
            return (if(before!=null && !before.isWhitespace()) " " else "")+text+" "
        }
        internal fun transcribe(samples:FloatArray,language:String="",timing:((Long)->Unit)?=null):String {
            val start=if(timing!=null) SystemClock.elapsedRealtimeNanos() else 0L
            val result=Native.transcribe(samples,language)
            if(timing!=null) {
                val elapsed=SystemClock.elapsedRealtimeNanos()-start
                if(result.isNotBlank()) timing(elapsed)
            }
            return result.trim()
        }
        private val speechLock=Any()
        private var loaded=""
        private var loadedGeneration=-1L
    }
}
