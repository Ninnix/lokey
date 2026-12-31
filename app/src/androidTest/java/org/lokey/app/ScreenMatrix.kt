package org.lokey.app

import android.content.Context
import android.os.Debug
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject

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
