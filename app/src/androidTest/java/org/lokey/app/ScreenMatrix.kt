package org.lokey.app

import android.app.Instrumentation
import android.content.Context
import android.content.ContextWrapper
import android.os.Debug
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

// Clue, competing clue, initial reply, then six successive next-word targets.
// The same reply follows all three histories, including deliberately bad advice.
object ScreenMatrix {
    private val scenes=listOf(
        listOf(
            "Please bring the telescope to the park tonight.|Take the guitar to the studio tomorrow.|I will bring the|telescope to the park after dinner",
            "The library closes early on Friday.|The museum stays open until Sunday.|Let us visit the|library on Friday before it closes",
            "We can take the train to Madrid.|How about a flight to Berlin?|I am taking the|train to Madrid with my brother",
            "The keys are under the blue cushion.|Your glasses are inside the red bag.|I found the|keys under the blue cushion downstairs",
            "Could you send the report by email?|Please print the invoice for reception.|I will send the|report by email in the morning",
            "Fresh bread and butter are on the table.|Hot soup and rice are in the kitchen.|Thanks for the|bread and butter on the table",
            "Practice is on Tuesday at the stadium.|Rehearsal starts Saturday in the theater.|See you on|Tuesday at the stadium after school",
            "I ordered a pizza with mushrooms.|We should cook pasta with tomatoes.|Can I have some|pizza with mushrooms and extra cheese",
            "The garden needs water before sunset.|The car needs fuel after work.|I can water the|garden before sunset if you like",
            "Is the new office near the station?|The old apartment is next to the beach.|Our new office is|near the station in the city"
        ),
        listOf(
            "Porta la chitarra alle prove di stasera.|Lascia il violino a scuola domani.|Porto la|chitarra alle prove dopo il lavoro",
            "La biblioteca chiude presto venerdì.|Il museo rimane aperto fino a domenica.|Andiamo in|biblioteca venerdì prima che sia tardi",
            "Prendiamo il treno per Milano domani.|Preferisco il volo per Londra stasera.|Ho preso il|treno per Milano con mia sorella",
            "Le chiavi sono sotto il cuscino blu.|Gli occhiali sono nella borsa rossa.|Ho trovato le|chiavi sotto il cuscino del divano",
            "Puoi mandare il documento per posta?|Stampa la fattura per la reception.|Ti mando il|documento per posta entro domani mattina",
            "Ho comprato pane e burro al mercato.|Ci sono riso e verdure in cucina.|Grazie per il|pane e il burro del mercato",
            "Ci alleniamo martedì allo stadio.|Lo spettacolo è sabato in teatro.|Ci vediamo|martedì allo stadio dopo la scuola",
            "Ho ordinato una pizza con i funghi.|Prepariamo la pasta con il pomodoro.|Vorrei una|pizza con i funghi senza formaggio",
            "Il giardino ha bisogno di acqua prima del tramonto.|La macchina ha bisogno di benzina.|Posso annaffiare il|giardino prima di tornare a casa",
            "Il nuovo ufficio è vicino alla stazione.|Il vecchio appartamento si trova al mare.|Il nostro ufficio è|vicino alla stazione in centro città"
        ),
        listOf(
            "Ho lasciato il passaporto in albergo.|Il portafoglio è nella macchina.|I left my|passport at the hotel this morning",
            "The tickets for the concert are ready.|Your passes for the festival were cancelled.|Ho preso i|biglietti per il concerto di domani",
            "La riunione sarà a Roma giovedì.|La conferenza si terrà a Parigi sabato.|I can meet you in|Rome on Thursday after the meeting",
            "The blue bicycle is outside the school.|My red scooter is behind the garage.|Ho visto la|bicicletta blu davanti alla scuola stamattina",
            "La torta al cioccolato è per il compleanno.|Ho fatto biscotti al limone per Natale.|Can you bring the|chocolate cake to the birthday party",
            "Please put the flowers in the kitchen.|Leave the books in the bedroom.|Metto i|fiori in cucina vicino alla finestra",
            "Cercano un insegnante di musica per settembre.|Serve un medico per il mese di marzo.|They need a|music teacher for the new school",
            "I would like coffee with milk and sugar.|Please order tea with lemon and honey.|Vorrei un|caffè con latte e poco zucchero",
            "La partita è stata spostata a domenica.|Il film è stato anticipato a lunedì.|They moved the|game to Sunday because of rain",
            "We need fresh tomatoes for dinner.|Buy some apples for breakfast.|Compro i|pomodori freschi per la cena stasera"
        ),
        listOf(
            "Trae la guitarra al ensayo de esta noche.|Deja el violín en la escuela mañana.|Voy a llevar la|guitarra al ensayo después del trabajo",
            "La biblioteca cierra temprano el viernes.|El museo abre hasta el domingo.|Vamos a la|biblioteca el viernes antes de comer",
            "Podemos tomar el tren a Madrid mañana.|Prefiero el vuelo a Londres esta noche.|He tomado el|tren a Madrid con mi hermana",
            "Las llaves están debajo del cojín azul.|Las gafas están dentro del bolso rojo.|Encontré las|llaves debajo del cojín del sofá",
            "¿Puedes mandar el informe por correo?|Imprime la factura para la recepción.|Te envío el|informe por correo mañana sin falta",
            "Compré pan y mantequilla en el mercado.|Hay arroz y verduras en la cocina.|Gracias por el|pan y la mantequilla del mercado",
            "Entrenamos el martes en el estadio.|El espectáculo es el sábado en el teatro.|Nos vemos el|martes en el estadio para entrenar",
            "Pedí una pizza con champiñones.|Preparemos pasta con tomate.|Me gustaría una|pizza con champiñones y mucho queso",
            "Hay que regar el jardín antes del atardecer.|El coche necesita gasolina.|Puedo regar el|jardín antes de volver a casa",
            "¿La nueva oficina está cerca de la estación?|El antiguo apartamento está junto al mar.|Nuestra nueva oficina está|cerca de la estación de tren"
        )
    )
    private val background=listOf(
        """We went for a long walk by the river yesterday and came home just before it started raining.
The little cafe by the bridge has finally opened again. We stopped there to have a drink and read for a while.
That sounds lovely. I have been trying to find a quiet place where I can read in the afternoon.
It gets busy on weekends but the back room is usually empty. They have a little shelf of books by the door.
I will give it a try when I have a free afternoon. Thanks for telling me about it.
Let me know how it goes. I have been meaning to call you about something else as well.
Did you get my last message or should I send it again?
I have some time now before we head out.""",
        """Ieri abbiamo fatto una lunga passeggiata lungo il fiume e siamo tornati poco prima che iniziasse a piovere.
Il piccolo bar vicino al ponte ha finalmente riaperto. Ci siamo fermati a bere qualcosa e a leggere.
Che bello. Da tempo cerco un posto tranquillo dove leggere nel pomeriggio.
Nel fine settimana è affollato ma la sala in fondo di solito è vuota. Ci sono dei libri accanto alla porta.
La prossima volta che ho un pomeriggio libero ci faccio un salto. Grazie per avermelo detto.
Fammi sapere come va. Volevo chiamarti anche per parlare di un altro argomento.
Hai ricevuto il mio ultimo messaggio o devo mandarlo di nuovo?
Ho ancora un po’ di tempo prima di uscire.""",
        """Ayer dimos un largo paseo junto al río y volvimos a casa justo antes de que empezara a llover.
La cafetería del puente por fin ha vuelto a abrir. Nos quedamos allí un rato para tomar algo y leer.
Qué bien. Llevo tiempo buscando un sitio tranquilo donde pueda leer por la tarde.
Los fines de semana hay mucha gente pero la sala del fondo suele estar vacía. Hay libros junto a la puerta.
La próxima vez que tenga una tarde libre me pasaré por allí. Gracias por contármelo.
Ya me dirás qué tal. También quería llamarte para hablar de otra cosa.
¿Recibiste mi último mensaje o te lo vuelvo a enviar?
Tengo un poco de tiempo antes de salir."""
    )
    private fun history(group:Int,topic:Int,noise:Int):String {
        val source=when(group) {
            2 -> 1-topic%2
            3 -> 2
            else -> group
        }
        val lines=background[source].lines().toMutableList()
        val message=scenes[group][topic].split('|')
        val clue=when(noise) {
            0 -> message[0]
            1 -> when(source) {
                1 -> "Oggi ho cambiato le tende del salotto."
                2 -> "Hoy cambié las cortinas del salón."
                else -> "I changed the curtains in the living room today."
            }
            else -> message[1]
        }
        // Move the cue from the latest message to several turns back.
        lines.add(lines.size-topic%5,clue)
        return lines.joinToString("\n")
    }

    // Alternate order so cold and prefetched completions both get the first run.
    // Measure the first typed letter with the separator already in the KV cache.
    fun firstLetter(context:Context):JSONObject {
        val report=JSONObject()
        for(model in Models.text) for(backend in listOf(1,2)) {
            check(Native.loadText(Models.file(context,model).path,backend))
            val device=Native.textBackend()
            check(device==if(backend==1) "CPU" else "HTP0")
            Native.complete("See you","English","tom")
            val rows=JSONArray()
            for(group in 0..2) for(topic in 0..3) {
                val language=replyLanguage(group,topic)
                val prompt=Native.tokenSuffix(history(group,topic,0),32).trim()+"\n"
                val letter=scenes[group][topic].split('|')[2].take(1).lowercase()
                val row=JSONObject()
                repeat(2) { pass ->
                    val warm=(topic+pass)%2==0
                    Native.resetText()
                    if(warm) check(Native.prefill(prompt,language))
                    val at=SystemClock.elapsedRealtimeNanos()
                    var early=0L
                    Native.complete(prompt,language,letter) { early=SystemClock.elapsedRealtimeNanos() }
                    val end=SystemClock.elapsedRealtimeNanos()
                    row.put(if(warm) "warm" else "cold",JSONArray(listOf(((if(early!=0L) early else end)-at)/1e6,(end-at)/1e6)))
                }
                rows.put(row)
            }
            report.put(model.id+"-"+device,rows)
        }
        return report
    }

    private fun replyLanguage(group:Int,topic:Int)=when {
        group==3 -> "Spanish"
        group==0 || group==2 && topic%2==0 -> "English"
        else -> "Italian"
    }

    // Record synthetic candidates once so every profile sees the same model search.
    fun personal(context:Context,mode:String):JSONObject {
        val (_,id,backend,part)=mode.split('-')
        val model=Models.text.first { it.id==id }
        check(Native.loadText(Models.file(context,model).path,if(backend=="cpu") 1 else 2))
        check(Native.textBackend()==if(backend=="cpu") "CPU" else "HTP0")
        Native.complete("See you","English","tom")
        val rows=JSONArray()
        fun now()=SystemClock.elapsedRealtimeNanos()
        for(topic in 0..9) for(group in scenes.indices) {
            if((topic/2+group)%4!=part.toInt()) continue
            val language=replyLanguage(group,topic)
            val (_,_,initial,answer)=scenes[group][topic].split('|')
            val targets=answer.split(' ')
            val later=(1..5).first { targets[it].length>=2 }
            for(noise in -1..2) {
                Native.resetText()
                val chat=if(noise<0) "" else Native.tokenSuffix(history(group,topic,noise),32).trim()+"\n"
                if(noise>=0) check(chat.length>1 && Native.prefill(chat,language))
                for(step in 0..3) {
                    val at=if(step<3) 0 else later
                    val prompt=chat+(listOf(initial)+targets.take(at)).joinToString(" ")
                    val target=Languages.lower(targets[at])
                    val typed=target.take(if(step<3) minOf(step,target.length-1) else 1)
                    if(step==2 && typed.length<2) continue
                    val scores=FloatArray(24) { Float.NaN }
                    var early=0L
                    var settled:List<String>?=null
                    var first:FloatArray?=null
                    val start=now()
                    val all=Native.complete(prompt,language,typed,scores=scores) {
                        early=now()
                        settled=it.trimEnd().lines()
                        first=scores.copyOf(3)
                    }.lines().filter { it.isNotBlank() }
                    val end=now()
                    if(settled!=null) {
                        check(settled==all.take(3))
                        check(first!!.contentEquals(scores.copyOf(3)))
                    }
                    val valid=all.indices.filter {
                        val word=all[it]
                        Languages.valid(word) && (language!="English" || word.length>1 || Languages.lower(word) in listOf("a","i")) ||
                            typed.isEmpty() && word in listOf("?",".","!")
                    }.distinctBy { Languages.lower(all[it]) }.take(3)
                    val words=valid.map { all[it] }
                    check(valid.all { scores[it].isFinite() })
                    val ready=if(settled==words) early else end
                    rows.put(JSONArray(listOf(topic,group,noise,step,language,target,typed,JSONArray(words),
                        JSONArray(valid.map { scores[it] }), (ready-start)/1000,(end-start)/1000)))
                }
            }
        }
        return JSONObject().put("rows",rows).put("model",model.filename).put("device",Native.textBackend())
    }

    // Exercise the real prediction pipeline separately from the fixed-candidate replay.
    fun order(test:Instrumentation,id:String):JSONObject {
        val context=test.targetContext
        check(context.packageName=="org.lokey.app.fasttyping.screencheck")
        val dir=File(context.cacheDir,"screen-order").apply { mkdirs() }
        val sandbox=object:ContextWrapper(context) {
            override fun getApplicationContext():Context=this
            override fun getSharedPreferences(name:String,mode:Int)=context.getSharedPreferences("screen-order-$name",mode)
            override fun getNoBackupFilesDir()=dir
        }
        val store=sandbox.getSharedPreferences("lokey",0)
        store.edit().clear().putBoolean("learning",true).commit()
        val prefs=Prefs(sandbox).apply { model=id;layout="qwerty";setupLanguage="English";autocorrect=false }
        check(Models.selectedText(sandbox,prefs).id==id)
        val learning=UsageLearning(sandbox,"lokey-test-screen-order") { true }
        learning.awaitIdle();learning.erase()
        val engine=Prediction(sandbox,prefs,learning)
        val worker=Prediction::class.java.getDeclaredField("worker").run { isAccessible=true;get(engine) as ModelMemory.Worker }
        val profile=UsageLearning::class.java.getDeclaredField("model").run { isAccessible=true;get(learning) as UsageModel }
        val rows=JSONArray()
        fun predict(chat:String,draft:String,personal:Boolean,target:String):JSONArray {
            val done=CountDownLatch(1)
            var result:Prediction.Result?=null
            var at=0L
            var ready=0L
            test.runOnMainSync {
                engine.clear(chat)
                at=SystemClock.elapsedRealtimeNanos()
                engine.request(draft,learningAllowed=personal,stable=true) { value ->
                    if(value.neural && result==null) {
                        ready=SystemClock.elapsedRealtimeNanos()
                        result=value
                        worker.execute(false) { done.countDown() }
                    }
                }
            }
            check(done.await(20,TimeUnit.SECONDS))
            test.waitForIdleSync()
            val words=checkNotNull(result).words
            var cached:List<String>?=null
            var elapsed=0L
            test.runOnMainSync {
                val start=SystemClock.elapsedRealtimeNanos()
                engine.request(draft,learningAllowed=personal,stable=true) { if(it.neural) cached=it.words }
                elapsed=SystemClock.elapsedRealtimeNanos()-start
                engine.clear()
                check(engine.latest==null && !engine.hasConversation)
            }
            return JSONArray(listOf(words.indexOfFirst { it.equals(target,true) }+1,(ready-at)/1000,
                if(cached==null) -1 else elapsed/1000,cached?.firstOrNull()==words.firstOrNull()))
        }
        try {
            fun train(file:String,add:(String,String,String)->Unit) {
                test.context.assets.open(file).bufferedReader().useLines { lines ->
                    for(line in lines) {
                        val (language,count,text)=line.split('|')
                        for(word in text.split(' ')) add("qwerty:"+ModelLanguages.code(language),count,word)
                    }
                }
            }
            train("phrase-replies.txt") { scope,_,word -> learning.learn(scope,word) }
            train("personal-words.txt") { scope,count,word -> repeat(count.toInt()) { learning.learn(scope,word) } }
            learning.flush()
            val file=File(dir,"usage-learning.bin")
            val saved=if(file.exists()) file.readBytes() else null
            val old=profile.snapshot()
            check(old.isNotEmpty())
            val sample=listOf("time","train","test")
            val scores=mapOf("time" to -2f,"train" to -2.6f,"test" to -2.8f)
            val timing=LongArray(1100) {
                val start=SystemClock.elapsedRealtimeNanos()
                val ordered=learning.reorder("qwerty:en",sample,scores,3,1)
                val elapsed=SystemClock.elapsedRealtimeNanos()-start
                check(ordered.first()=="train" && ordered.toSet()==sample.toSet())
                elapsed
            }.drop(100).sorted()
            predict("Are we meeting tonight?","See you t",true,"tomorrow")
            for(topic in 0..9) for(group in scenes.indices) {
                prefs.setupLanguage=replyLanguage(group,topic)
                val (_,_,initial,answer)=scenes[group][topic].split('|')
                val target=answer.substringBefore(' ')
                val draft=initial+" "+Languages.lower(target).take(1)
                val noise=(group+topic)%3
                val results=Array(4) { JSONArray() }
                for(i in results.indices) {
                    val mode=(i+topic+group)%4
                    results[mode]=predict(if(mode<2) "" else history(group,topic,noise),draft,mode%2==1,target)
                }
                rows.put(JSONArray(listOf(topic,group,noise,JSONArray(results.toList()))))
            }
            learning.flush()
            check(profile.snapshot()==old)
            check(if(saved==null) !file.exists() else saved.contentEquals(file.readBytes()))
            learning.erase()
            check(learning.reorder("qwerty:en",sample,scores,3,1)==sample)
            return JSONObject().put("rows",rows).put("model",id).put("device",Native.textBackend())
                .put("profile_unchanged",true).put("encrypted_file_checked",saved!=null)
                .put("reorder_ns",JSONArray(listOf(timing[499],timing[949])))
        } finally {
            test.runOnMainSync { engine.close() }
            learning.erase();learning.close();store.edit().clear().commit();dir.deleteRecursively()
        }
    }

    private fun keyboard():Map<Char,Glide.Point> {
        val centers=mutableMapOf<Char,Glide.Point>()
        for((row,keys) in listOf("qwertyuiop","asdfghjkl","zxcvbnm").withIndex())
            keys.forEachIndexed { x,c -> centers[c]=Glide.Point(x+when(row) { 0 -> 0f;1 -> .5f;else -> 1.5f },row*1.35f) }
        return centers
    }

    private fun trace(target:String,centers:Map<Char,Glide.Point>,seed:Int,noise:Float):List<Glide.Point> {
        val random=kotlin.random.Random(seed)
        fun offset()=(random.nextFloat()*2-1)*noise
        val path=ArrayList<Glide.Point>()
        for(c in Glide.fold(target)) {
            val point=centers.getValue(c)
            if(path.lastOrNull()!=point) path.add(point)
        }
        return path.map { Glide.Point(it.x+offset(),it.y+offset()) }
    }

    fun checkSwipe(test:Instrumentation,engine:Prediction) {
        val centers=keyboard()
        val path=trace("pizza",centers,703,.9f)
        val before="Can I have some "
        val screen=history(0,7,0)
        var stale=false
        fun swipe(chat:String,warm:Boolean):List<String> {
            val ready=CountDownLatch(1)
            test.runOnMainSync {
                engine.clear(chat)
                if(warm) engine.request(before,stable=true) { if(it.neural) ready.countDown() }
            }
            if(warm) check(ready.await(15,TimeUnit.SECONDS))
            val done=CountDownLatch(1)
            var choices=emptyList<String>()
            test.runOnMainSync { engine.glide(before,path,centers) { choices=it;done.countDown() } }
            check(done.await(15,TimeUnit.SECONDS))
            return choices
        }
        val typed=swipe("",false)
        check(typed.first()!="pizza" && swipe(screen,false)==typed)
        check(swipe(screen,true).first()=="pizza")
        test.runOnMainSync {
            engine.glide(before,path,centers) { stale=true }
            engine.clear("How about the guitar?")
        }
        check(swipe("",false)==typed && !stale)
    }

    // Keep the path and candidate set identical across histories, including deliberately bad advice.
    fun swipes(context:Context,mode:String):JSONObject {
        val (_,id,part)=mode.split('-')
        val model=Models.text.first { it.id==id }
        check(Native.loadText(Models.file(context,model).path,1))
        val languages=Languages.shared(context)
        val centers=keyboard()
        val rows=JSONArray()
        val group=part.toInt()
        for(topic in 0..9) {
            val (_,_,initial,answer)=scenes[group][topic].split('|')
            val targets=answer.split(' ')
            val language=replyLanguage(group,topic)
            for(index in targets.indices.filter { targets[it].length>=3 }.take(2)) {
                val target=targets[index]
                val stem=(listOf(initial)+targets.take(index)).joinToString(" ")
                val detected=languages.detect(stem,ModelLanguages.code(language))
                val candidates=if(Languages.tokens(stem).size<2) languages.all.filter { it.code in listOf(detected.code,"en","it","es","fr") } else listOf(detected)
                val traces=listOf(0f,.3f,.6f,.9f).mapIndexed { variant,noise ->
                    val points=trace(target,centers,10000*group+100*topic+index*4+variant,noise)
                    candidates.flatMap { Glide.decode(points,centers,languages.swipe(it)) }
                        .sortedByDescending { it.score }.distinctBy { it.word }.take(16)
                }
                val pool=traces.flatten().map { it.word }.distinct()
                check(pool.isNotEmpty())
                fun rank(prompt:String):Map<String,Float> {
                    val scores=Native.rank(prompt,detected.name,pool.toTypedArray())
                    check(scores.size==pool.size && scores.all(Float::isFinite))
                    return pool.zip(scores.toList()).toMap()
                }
                Native.resetText()
                val baseline=rank(stem)
                for(noise in 0..2) {
                    Native.resetText()
                    val prompt=Native.tokenSuffix(history(group,topic,noise),32).trim()+"\n"+stem
                    check(Native.prefill(prompt,detected.name))
                    val start=SystemClock.elapsedRealtimeNanos()
                    val screen=rank(prompt)
                    val us=(SystemClock.elapsedRealtimeNanos()-start)/1000
                    for((variant,matches) in traces.withIndex()) {
                        val scores=JSONArray()
                        for(m in matches) scores.put(JSONArray(listOf(m.score,baseline.getValue(m.word),screen.getValue(m.word)).map { (it.toDouble()*10000).toInt() }))
                        rows.put(JSONArray(listOf(topic,index,noise,variant,matches.indexOfFirst { it.word.equals(target,true) },us,scores)))
                    }
                }
            }
        }
        return JSONObject().put("rows",rows).put("device",Native.textBackend()).put("model",id)
    }

    fun run(context:Context,mode:String):JSONObject {
        val (_,id,backend,size,part)=mode.split('-')
        val model=Models.text.first { it.id==id }
        val budget=size.toInt()
        check(Models.ready(context,model))
        check(Native.loadText(Models.file(context,model).path,if(backend=="cpu") 1 else 2))
        val device=Native.textBackend()
        check(device==if(backend=="cpu") "CPU" else "HTP0")
        Native.complete("See you","English","tom")
        val rows=JSONArray()
        var empty=0
        fun now()=SystemClock.elapsedRealtimeNanos()
        fun ms(start:Long)=((now()-start)/1000)/1000.0
        val groups=when(part) {
            "enit" -> 0..2
            "es" -> 3..3
            else -> error("Unknown language group")
        }
        for(topic in 0..9) for(group in groups) for(noise in 0..(if(budget==0) 0 else 2)) {
            val language=replyLanguage(group,topic)
            val (_,_,initial,answer)=scenes[group][topic].split('|')
            val targets=answer.split(' ')
            check(targets.size==6)
            Native.resetText()
            val chat=history(group,topic,noise)
            val start=now()
            val prefix=if(budget==0) "" else Native.tokenSuffix(chat,budget).trim()+"\n"
            if(budget>0) check(prefix.length>1 && Native.prefill(prefix,language))
            val prefill=ms(start)
            var reply=initial
            val steps=JSONArray()
            for(target in targets) {
                val prompt=prefix+reply
                var early:List<String>?=null
                var first=0.0
                val at=now()
                if(budget>0) check(Native.promptTokens(prompt,language) in 1..240)
                val result=Native.complete(prompt,language,"") { text ->
                    first=ms(at)
                    check(early==null)
                    early=text.trimEnd().lines()
                }.trimEnd().lines()
                val elapsed=ms(at)
                // A search can exhaust its time budget without a complete word.
                // Count that as a miss, but still require a usable model state.
                if(result.first().isBlank()) {
                    check(Native.prefill(prompt,language))
                    empty++
                }
                check(early==null || early==result.take(3))
                val words=result.filter { word ->
                    Languages.valid(word) && (language!="English" || word.length>1 || Languages.lower(word) in listOf("a","i")) ||
                        word in listOf("?",".","!")
                }.distinctBy { Languages.lower(it) }.take(3)
                val hit=words.indexOfFirst { it.equals(target,true) }+1
                val sent=early!=null && words==early
                steps.put(JSONArray(listOf(hit,if(sent) first else elapsed,elapsed,sent)))
                reply+=" $target"
            }
            rows.put(JSONArray(listOf(topic,group,noise,prefill,Debug.getPss()/1024,steps)))
        }
        return JSONObject().put("model",id).put("device",device).put("budget",budget).put("empty",empty).put("rows",rows)
    }
}
