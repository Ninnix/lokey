package org.lokey.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicBoolean

class Prediction(private val context: Context, private val prefs: Prefs,private val learning:UsageLearning=UsageLearning.shared(context)) {
    data class Result(val before: String, val words: List<String>, val letters: FloatArray, val language: String, val neural: Boolean, val correction: String? = null, val appendWords: Set<String> = emptySet(),val wordScores:Map<String,Double> = emptyMap(),val spelling:Languages.Spelling?=null)
    private val main = Handler(Looper.getMainLooper())
    private val worker=ModelMemory.Worker("lokey-prediction",ModelMemory.TEXT,Thread.MIN_PRIORITY)
    private val dictionary=ModelMemory.Worker("lokey-dictionary",ModelMemory.TEXT,Thread.MIN_PRIORITY)
    private val version = AtomicInteger()
    private val correctionVersion=AtomicInteger()
    private val session=AtomicInteger()
    private val cleared=AtomicBoolean()
    internal val workCount get()=worker.executions+dictionary.executions
    private val languageData=lazy { Languages.shared(context) }
    private val languages by languageData
    private val localData=lazy { LocalPrediction(context,languages) }
    private val local by localData
    private fun scope(code:String)=UsageLearning.scope(prefs.layout,code)
    private fun primaryLanguage()=ModelLanguages.selected(context,prefs).base.takeIf { it in Languages.names } ?: "en"
    private fun correctionLanguage(before:String,cached:Boolean=false):Languages.Language {
        val primary=primaryLanguage();val detected=languages.detect(before,primary)
        if(detected.code!=primary) {
            val selected=languages.all.first { it.code==primary }
            if(Languages.tokens(before).size==1 && local.correction(before,selected,cached)!=null) return selected
            if(AccentSpelling.supported(primary) && local.spelling(before,selected,cached)?.automatic==true) {
                // A missing accent can make the last word look like a word in another language.
                val prefix=Languages.prefix(before)
                val stem=before.dropLast(prefix.length).takeLastWhile { it !in ".!?;:\n" }
                val words=Languages.tokens(stem)
                if(words.size>=2 && languages.detect(stem,primary).code==primary) return selected
                if(words.size==1 && Languages.lower(words[0]) in selected.words && Languages.lower(prefix) !in detected.words)
                    return selected
            }
        }
        return detected
    }
    @Volatile private var language = primaryLanguage()
    private var loaded = ""
    @Volatile private var loadedGeneration=-1L
    private var failed = ""
    private val stats by lazy { TypingStats.shared(context) }
    private var checkedBefore:String?=null
    private var checkedCorrection:Result?=null
    private data class WordCache(val boundary:String,val language:String,val prefix:String,val words:Map<String,List<String>>,val model:String,val session:Int,
        val scores:Map<String,Double>,val letters:Map<String,FloatArray>,val completed:Map<String,Float>)
    @Volatile private var wordCaches=emptyList<WordCache>()
    private fun wordContext(text:String)=text.trimEnd().takeLast(192)
    // Only the worker touches the tokenized prefix. It belongs to one editor generation.
    private class Conversation(val text:String,val budget:Int) {
        var started=false
        var prefix=""
        var model=-1L
    }
    @Volatile private var conversation:Conversation?=null
    internal val hasConversation get()=conversation!=null
    // Prefill survives a keystroke, never a change of editor or conversation.
    private fun prefill(chat:Conversation,script:String?) {
        if(chat.started) return
        chat.started=true
        val epoch=session.get()
        val name=script ?: Languages.names[language] ?: "English"
        worker.execute {
            if(epoch!=session.get() || !load()) return@execute
            val prompt=modelContext("",name,epoch) ?: return@execute
            if(prompt.isNotEmpty() && epoch==session.get()) Native.prefill(prompt,name)
        }
    }
    private fun modelContext(text:String,language:String,epoch:Int):String? {
        val chat=conversation
        if(epoch!=session.get()) return null
        if(chat==null) return text
        if(chat.model!=loadedGeneration) {
            chat.prefix=Native.tokenSuffix(chat.text,chat.budget).trim()
            chat.model=loadedGeneration
        }
        if(chat.prefix.isEmpty()) return text
        val prompt="${chat.prefix}\n$text"
        return if(Native.promptTokens(prompt,language) in 1..240) prompt else text
    }
    private fun key(word:String)=Languages.fold(word).replace("'","")
    private fun cached(boundary:String,prefix:String,language:String?=null):Pair<WordCache,List<String>>? {
        if(loadedGeneration!=Native.modelGeneration(ModelMemory.TEXT)) return null
        val typed=key(prefix)
        val model=Models.selectedText(context,prefs)
        val file=Models.file(context,model)
        val identity="${model.id}:${file.lastModified()}:${file.length()}"
        return wordCaches.filter { it.session==session.get() && it.boundary==wordContext(boundary) && (language==null || it.language==language) && it.model==identity && typed.startsWith(it.prefix) }
            .map { cache -> cache to cache.words[typed].orEmpty() }.maxByOrNull { it.second.size }
    }
    private fun remember(boundary:String,prefix:String,language:String,words:List<String>,epoch:Int,scores:Map<String,Double> = emptyMap(),
                         completed:Map<String,Float> = emptyMap()) {
        // Build all prefix states on the worker so a tap never scans or scores words.
        val index=HashMap<String,MutableList<String>>()
        for(word in words) {
            val folded=key(word)
            for(end in 0..folded.length) index.getOrPut(folded.take(end)) { ArrayList() }.add(word)
        }
        val letters=index.mapValues { (prefix,matches) -> AdaptiveKeys.contextual(prefix,matches.mapNotNull { word -> scores[word]?.let { word to it } },completed.filterKeys { it in matches }) }
        val cache=WordCache(wordContext(boundary),language,key(prefix),index,loaded,epoch,scores,letters,completed)
        synchronized(this) {
            if(epoch==session.get()) wordCaches=(listOf(cache)+wordCaches.filter { it.boundary!=cache.boundary || it.language!=language || it.prefix!=cache.prefix }).take(4)
        }
    }
    private var pending: Runnable? = null
    // The inference in progress. It stays useful while the text still continues from its sentence.
    private class Run(val sentence:String,val prefix:String) {
        val search=Native.Search()
        @Volatile var settled=false
    }
    @Volatile private var running:Run?=null
    // Shows words found by a run that started before the current request.
    private var fromCache:(()->Unit)?=null
    private fun stopStale(before:String?=null) {
        fromCache=null
        val run=running ?: return
        run.search.superseded=true
        if(before!=null && !run.settled) {
            val typed=Languages.prefix(before)
            if(run.sentence==wordContext(before) && run.prefix.isEmpty() ||
                run.sentence==wordContext(before.dropLast(typed.length)) && typed.startsWith(run.prefix)) return
        }
        run.search.stopped=true
    }
    @Volatile var latest: Result? = null
        private set
    init { dictionary.execute(false) {
        languages.all
        if(prefs.autocorrect) local.prepare(languages.all.first { it.code==primaryLanguage() })
    } }
    // Safe spelling rules must be available when Space arrives before prediction.
    fun spelling(before:String,learningAllowed:Boolean=false):Result? {
        if(!languageData.isInitialized() || !localData.isInitialized()) return null
        val detected=correctionLanguage(before,true)
        val form=latest?.takeIf { it.before==before && it.language==detected.code }?.spelling
            ?: local.spelling(before,detected,true)
        if(form!=null) return form.takeIf { it.automatic }?.let {
            Result(before,listOf(it.word),FloatArray(26),detected.code,false,it.word,spelling=it)
        }
        val prefix=Languages.prefix(before)
        val personal=if(learningAllowed) learning.correction(scope(detected.code),prefix) else null
        val word=personal?.let { Languages.casing(it,prefix,detected.code) } ?: local.correction(before,detected,true) ?: return null
        return Result(before,listOf(word),FloatArray(26),detected.code,false,word)
    }
    // Finishing a word must not cancel its correction while next-word suggestions refresh.
    fun correct(before:String,learningAllowed:Boolean=false,callback:(Result?)->Unit) {
        cleared.set(false)
        val ticket=correctionVersion.incrementAndGet()
        worker.execute {
            if(ticket!=correctionVersion.get()) return@execute
            var result:Result?=null
            try {
                val detected=correctionLanguage(before)
                val spelling=local.spelling(before,detected)
                val personal=if(learningAllowed) learning.correction(scope(detected.code),Languages.prefix(before)) else null
                result=if(spelling!=null) spelling.takeIf { it.automatic }?.let {
                    Result(before,listOf(it.word),FloatArray(26),detected.code,false,it.word,spelling=it)
                } else if(personal!=null) Languages.casing(personal,Languages.prefix(before),detected.code).let {
                    Result(before,listOf(it),FloatArray(26),detected.code,false,it)
                } else local.correction(before,detected)?.let {
                    Result(before,listOf(it),FloatArray(26),detected.code,false,it)
                } ?: if(Models.text.any { Models.ready(context,it) }) evaluateCorrection(before,detected) else null
            }
            catch (_:Exception) { /* Keep the typed word when inference is unavailable. */ }
            main.post { if(ticket==correctionVersion.get()) callback(result) }
        }
    }
    private fun load():Boolean {
        return loadModel(Models.selectedText(context,prefs))
    }
    private fun loadModel(model:Models.Model):Boolean {
        if(!Models.ready(context,model)) return false
        val file=Models.file(context,model)
        val identity="${model.id}:${file.lastModified()}:${file.length()}"
        val generation=Native.modelGeneration(ModelMemory.TEXT)
        if(loadedGeneration!=generation) failed=""
        if(failed==identity) return false
        if(loaded!=identity || loadedGeneration!=generation) {
            loaded="";wordCaches=emptyList()
            val ready=Native.loadText(file.path)
            loadedGeneration=Native.modelGeneration(ModelMemory.TEXT)
            if(!ready) { failed=identity;return false }
            Acceleration.observed(Native.textBackend())
            loaded=identity;checkedBefore=null;checkedCorrection=null;wordCaches=emptyList()
        }
        return true
    }
    private fun evaluateCorrection(before:String,detected:Languages.Language,generated:List<String> = emptyList()):Result? {
        val prefix=Languages.prefix(before)
        val alias=languages.contraction(detected,prefix)
        fun result(word:String)=Languages.casing(word,prefix,detected.code).let { fixed ->
            Result(before,listOf(fixed),FloatArray(26),detected.code,true,fixed)
        }
        if(alias!=null) return result(alias.word)
        local.correction(before,detected)?.let { return result(it) }
        if(prefix.length !in 3..24 || prefix.first().isUpperCase() || languages.all.any { Languages.lower(prefix) in it.words } ||
            local.hasAccentForm(prefix,detected) || !load()) return null
        if(checkedBefore==before) return checkedCorrection
        val stem=wordContext(before.dropLast(prefix.length))
        fun nearby(words:List<String>)=words.filter { Languages.valid(it) && !it.equals(prefix,true) && Languages.distance(Languages.fold(prefix),Languages.fold(it))<=1 }
            .distinctBy { Languages.lower(it) }.take(3)
        val known=nearby(generated+languages.corrections(detected,prefix).map { it.word })
        val choices=known.ifEmpty {
            val ending=if(prefix.length>=5) Native.complete(stem.takeLast(240),detected.name,prefix.dropLast(1)).lines() else emptyList()
            nearby(ending+Native.complete(stem.takeLast(240),detected.name,prefix,1).lines())
        }
        var answer:Result?=null
        if(choices.isNotEmpty()) {
            // Screen text may disambiguate existing spelling candidates, never supply a replacement.
            val prompt=if(choices.all { Languages.lower(it) in detected.words })
                modelContext(stem,detected.name,session.get()) ?: return null else stem
            val scores=Native.score(prompt,detected.name,(listOf(prefix)+choices).toTypedArray())
            if(scores.size==choices.size+1 && scores.all { it.isFinite() }) {
                val ranked=choices.indices.sortedByDescending { scores[it+1] }
                val best=ranked.first();val margin=if(ranked.size>1) scores[best+1]-scores[ranked[1]+1] else 10f
                if(scores[best+1]-scores[0]>=2.5f && margin>=1f &&
                    (detected.code!="pl" || !LocalPrediction.addsPolishInfinitiveEnding(prefix,choices[best]))) answer=result(choices[best])
            }
        }
        checkedBefore=before;checkedCorrection=answer
        return answer
    }
    private fun complete(model:Models.Model,stem:String,language:String,prefix:String,edits:Int,track:Boolean,scores:FloatArray?=null,search:Native.Search?=null,first:Native.Words?=null):String {
        val start=if(track) SystemClock.elapsedRealtimeNanos() else 0L
        val result=Native.complete(stem,language,prefix,edits,scores,search,first)
        if(track) {
            val elapsed=SystemClock.elapsedRealtimeNanos()-start
            if(search?.stopped!=true && result.isNotBlank()) stats.sample(model.id,elapsed)
        }
        return result
    }
    private fun requestScript(before:String,name:String,allowed:Boolean,ticket:Int,limit:Int,trackTiming:Boolean,callback:(Result,Boolean)->Unit) {
        val code=when(name) {
            "Russian" -> "ru";"Ukrainian" -> "uk";"Bulgarian" -> "bg";"Macedonian" -> "mk";"Arabic" -> "ar";"Persian" -> "fa";"Greek" -> "el"
            "Hindi" -> "hi";"Korean" -> "ko";"Japanese" -> "ja";"Vietnamese" -> "vi";"Thai" -> "th";"Chinese" -> "zh";else -> ModelLanguages.code(name)
        }
        val unspaced=code in listOf("zh","yue","ja","th","lo","km","my")
        val epoch=session.get()
        val prefix=if(unspaced) "" else Languages.prefix(before)
        val stem=wordContext(before.dropLast(prefix.length))
        fun result(words:List<String>,letters:FloatArray?)=words.take(limit).map { Languages.casing(it,prefix,code) }.let {
            Result(before,it,letters ?: FloatArray(26),code,true,appendWords=if(unspaced) it.toSet() else emptySet())
        }
        fun hit()=cached(stem,prefix,code)?.let { (cache,words) ->
            if(words.isEmpty()) null else result(words,cache.letters[key(prefix)])
        }
        val cached=if(allowed) hit() else null
        val immediate=cached ?: Result(before,emptyList(),FloatArray(26),code,false)
        val empty=before.isBlank() && conversation==null
        callback(immediate,!allowed || empty)
        if(!allowed || empty || immediate.words.size>=limit) return
        if(cached==null && running!=null && ticket==version.get()) fromCache={
            if(ticket==version.get() && epoch==session.get()) {
                hit()?.let { fromCache=null;callback(it,true) }
            }
        }
        val task=Runnable { worker.execute {
            if(ticket!=version.get()) return@execute
            try {
                val model=Models.selectedText(context,prefs)
                if(!loadModel(model)) return@execute
                val prompt=modelContext(stem,name,epoch) ?: return@execute
                val current=Run(stem,prefix)
                running=current
                if(ticket!=version.get()) return@execute
                val scores=if(prefs.adaptive && ModelLanguages.latinLanguage(name)) FloatArray(24) else null
                val lines=complete(model,prompt,name,prefix.lowercase(),0,trackTiming,scores,current.search).lines().take(24)
                val completed=if(scores==null) emptyMap() else lines.zip(scores.toList()).toMap()
                val words=lines.filter { it.isNotBlank() && it.any { c -> c.isLetter() } }.distinctBy { Languages.lower(it) }.take(24)
                if(current.search.stopped || epoch!=session.get()) return@execute
                remember(stem,prefix,code,words,epoch,completed=completed)
                val value=result(words,AdaptiveKeys.contextual(prefix,emptyList(),completed))
                main.post {
                    if(ticket==version.get()) callback(value,true)
                    else if(epoch==session.get()) fromCache?.invoke()
                }
            } catch(_:Exception) { }
            finally { running=null }
        } }
        pending=task;main.postDelayed(task,150)
    }
    fun request(before:String,neuralAllowed:Boolean=true,script:String?=null,learningAllowed:Boolean=false,stable:Boolean=false,limit:Int=3,trackTiming:Boolean=false,callback:(Result)->Unit) {
        val ticket=version.incrementAndGet()
        pending?.let { main.removeCallbacks(it) }
        stopStale(if(neuralAllowed) before else null)
        val contextual=hasConversation
        val deadline=SystemClock.uptimeMillis()+85
        var fallback:Result?=null
        var shown:Result?=null
        fun publish(value:Result) {
            shown=value
            fallback=null
            callback(value)
        }
        // After the dictionary gives way to settled words, only the last slot can become a phrase.
        fun better(value:Result):Boolean {
            val old=shown ?: return true
            if(!value.neural || value.words==old.words) return false
            if(!old.neural) return true
            return value.words.lastOrNull()?.contains(' ')==true && prefs.multiWord &&
                value.words.dropLast(1)==old.words.take(value.words.size-1)
        }
        // Give warm inference a short window. A late result can still seed the next prefix.
        val timeout=Runnable { if(ticket==version.get()) fallback?.let(::publish) }
        if(stable) main.postAtTime(timeout,deadline)
        requestBase(before,neuralAllowed,script,learningAllowed && !contextual,learningAllowed && contextual,ticket,stable,limit,trackTiming && !contextual) { result,finished ->
            val personal=if(learningAllowed && !contextual) learning.personalize(result,scope(result.language),limit) else result
            val value=if(languageData.isInitialized()) languages.spelling(personal,prefs.autocorrect,limit) else personal
            latest=value
            if(!stable) callback(value)
            else if(contextual && value.neural && value.words==shown?.words && value.letters.any { it>0f } &&
                !value.letters.contentEquals(shown.letters)) publish(value)
            else if(better(value) && (value.words.isNotEmpty() || finished)) {
                if(value.neural || finished || SystemClock.uptimeMillis()>=deadline) {
                    main.removeCallbacks(timeout)
                    publish(value)
                } else fallback=value
            }
        }
    }
    private fun requestBase(before:String,neuralAllowed:Boolean,script:String?,learningAllowed:Boolean,readOnly:Boolean,ticket:Int,stable:Boolean,limit:Int,trackTiming:Boolean,callback:(Result,Boolean)->Unit) {
        cleared.set(false)
        if(neuralAllowed) Native.touchModel(ModelMemory.TEXT)
        if(neuralAllowed && before.isEmpty()) conversation?.let { prefill(it,script) }
        val detected=KeyboardLayouts.predictionLanguage(before,script)
        if(detected!=null) { requestScript(before,detected,neuralAllowed,ticket,limit,trackTiming,callback);return }
        val localOnly=neuralAllowed && Models.text.none { Models.ready(context,it) }
        val epoch=session.get()
        val typed=Languages.prefix(before)
        // Keep the original ranking in the cache. A new prefix or an erased profile can change the winner.
        fun ordered(words:List<String>,code:String,completed:Map<String,Float>)=
            if(readOnly && completed.isNotEmpty()) learning.reorder(scope(code),words,completed,limit,typed.length) else words
        val boundary=before.dropLast(typed.length).trimEnd()
        fun remembered():Boolean {
            val (cache,matches)=cached(boundary,typed) ?: return false
            if(matches.isEmpty()) return false
            val words=ordered(matches,cache.language,cache.completed).take(limit).map { Languages.casing(it,typed,cache.language) }
            val letters=cache.letters[key(typed)]?.copyOf() ?: FloatArray(26)
            val result=Result(before,words,letters,cache.language,true,wordScores=cache.scores.mapKeys { Languages.lower(it.key) })
            fromCache=null
            callback(result,true)
            return true
        }
        val instant=neuralAllowed && remembered()
        if(!instant && neuralAllowed && stable && running!=null && ticket==version.get()) fromCache={
            if(ticket==version.get() && epoch==session.get()) remembered()
        }
        val task = Runnable {
            dictionary.execute(false) {
                if (ticket != version.get()) return@execute
                val prefix = Languages.prefix(before)
                val stem = wordContext(before.dropLast(prefix.length))
                // A shorter prefix can be a word in another language ("tomo" in "tomorrow").
                val preferred=when {
                    stem.isEmpty() -> primaryLanguage()
                    localOnly -> latest?.language ?: primaryLanguage()
                    else -> language
                }
                val detected = languages.detect(before, preferred)
                language = detected.code
                fun deliver(result:Result,finished:Boolean=false) { main.post { if(ticket==version.get()) callback(result,finished) } }
                if(localOnly) {
                    // Dictionary scans must yield to the next touch even without a neural model.
                    val basic=LocalPrediction.basic(languages,before,detected,prefs.autocorrect,limit)
                    deliver(basic)
                    if(ticket!=version.get()) return@execute
                    val result=local.request(before,detected,prefs.autocorrect,limit)
                    deliver(result,true)
                    return@execute
                }
                val completions = languages.choices(detected, stem, prefix)
                val contraction=languages.contraction(detected,prefix)
                val complete = prefix.length >= 2 && contraction==null && detected.words.containsKey(Languages.lower(prefix))
                val sentence = if (complete) wordContext(before) else stem
                val pool = languages.choices(detected, sentence, if (complete) "" else prefix).toMutableList()
                if(learningAllowed && !complete && prefix.isNotEmpty()) for((word,score) in learning.candidates(scope(detected.code),prefix)) {
                    if(pool.none { it.word.equals(word,true) }) pool.add(Languages.Choice(word,score.coerceAtMost(3.0)))
                }
                val localCount=pool.size
                if ((complete || prefix.isEmpty()) && Languages.tokens(sentence).isNotEmpty() && sentence.lastOrNull() !in listOf('.', '?', '!'))
                    for(mark in listOf("?",".","!")) if(pool.none { it.word==mark }) pool.add(Languages.Choice(mark,3.4))
                val fixes = if(prefs.autocorrect) contraction?.let { listOf(it) } ?: if(pool.isEmpty()) languages.corrections(detected,prefix) else emptyList() else emptyList()
                fun render(scores: FloatArray?, neural: Boolean, generated:List<String> = emptyList(),cachedScores:Map<String,Double> = emptyMap(),
                           completed:Map<String,Float> = emptyMap()): Result {
                    fun score(choice: Languages.Choice, index: Int) = choice.prior + (scores?.getOrNull(index)?.toDouble() ?: 0.0)
                    val ranked=(if(neural) pool else pool.subList(0,localCount)).mapIndexed { index,choice -> choice to score(choice,index) }
                        .sortedByDescending { it.second }
                    val corrections = fixes.mapIndexed { index, choice -> choice to score(choice, pool.size + index) }.sortedByDescending { it.second }
                    val correction=if(prefs.autocorrect) contraction?.word else null
                    fun casing(word:String)=Languages.casing(word,prefix,detected.code,complete)
                    val choices=if(complete || corrections.isNotEmpty()) generated else ordered(generated,detected.code,completed)
                    val suggested=(corrections.take(if(ranked.isEmpty()) limit else 1).map { it.first.word } + choices + ranked.map { it.first.word })
                    val words=suggested.map { casing(it) }.distinctBy { Languages.lower(it) }.take(limit).toMutableList()
                    if(words.isEmpty() && prefix.isNotEmpty()) words.add(prefix)
                    val append = if (complete) words.toMutableSet() else mutableSetOf<String>()
                    if (complete) completions.firstOrNull { choice -> choice.word !in words }?.let { completion ->
                        if(words.size==limit) append.remove(words.removeAt(words.lastIndex))
                        val word = Languages.casing(completion.word,prefix,detected.code)
                        words.add(word)
                    }
                    val letterScores=pool.mapIndexedNotNull { i,choice -> scores?.getOrNull(i)?.let { choice.word to it.toDouble() } }+
                        generated.mapIndexedNotNull { i,word -> (scores?.getOrNull(pool.size+fixes.size+i)?.toDouble() ?: cachedScores[word])?.let { word to it } }
                    val adaptiveScores=if(stable && (!neural || letterScores.isEmpty())) ranked.take(24).map { (choice,score) -> choice.word to score } else letterScores
                    val letters=AdaptiveKeys.contextual(if(complete) "" else prefix,adaptiveScores,completed)
                    val wordScores=(cachedScores.toList()+letterScores).associate { Languages.lower(it.first) to it.second }
                    return local.spelling(Result(before, words, letters, detected.code, neural, correction?.let { casing(it) }, append,wordScores),detected,prefs.autocorrect,cached=!neural,limit=limit)
                }
                if(!instant) deliver(render(null,false),!neuralAllowed)
                if(!neuralAllowed) return@execute
                main.post {
                    if(ticket!=version.get()) return@post
                    worker.execute inference@{
                        try {
                            if(ticket!=version.get()) return@inference
                            val model=Models.selectedText(context,prefs)
                            if(!loadModel(model) || ticket!=version.get()) return@inference
                            val start=if(complete) "" else prefix
                            val cache=cached(sentence,start,detected.code)
                            val cached=cache?.second.orEmpty()
                            val phrases=limit>=2 && before.lastOrNull()?.isWhitespace()==true && sentence.isNotEmpty() && prefs.multiWord
                            val hit=if(cached.isEmpty()) null else render(null,true,cached,cache?.first?.scores.orEmpty(),cache?.first?.completed.orEmpty())
                            if(hit!=null) deliver(hit)
                            if(cached.size>=3 && !phrases) return@inference
                            val prompt=modelContext(sentence,detected.name,epoch) ?: return@inference
                            val current=Run(sentence,start)
                            running=current
                            if(ticket!=version.get()) return@inference
                            // Never put a phrase into the word cache, correction pool or key probabilities.
                            val typedOnly=prompt==sentence
                            fun phraseStart(value:Result,candidates:Int):String? {
                                if(!phrases || ticket!=version.get() || !prefs.multiWord) return null
                                val first=value.words.firstOrNull() ?: return null
                                if(!Languages.valid(first) || ' ' in first || first.equals(sentence.substringAfterLast(' '),true)) return null
                                // With only typed text, keep the neural choices and extend a strong first word.
                                if(typedOnly && (candidates>=minOf(limit,3) ||
                                        (value.wordScores[Languages.lower(first)] ?: return null)<-.5)) return null
                                val clause=before.takeLastWhile { it !in ".!?;:\n\r…。！？؟" }
                                if(Languages.tokens(clause).size<(if(typedOnly) 4 else 1)) return null
                                return first
                            }
                            fun offer(value:Result,text:String) {
                                val phrase=if(text.length>24) text.substringBeforeLast(' ') else text
                                val words=phrase.split(' ')
                                if(phrase.length>24 || words.size !in 2..3 || words.first()!=value.words.first() || !words.all { Languages.valid(it) } ||
                                    words.distinctBy { Languages.lower(it) }.size!=words.size) return
                                main.post {
                                    if(ticket==version.get() && prefs.multiWord)
                                        callback(value.copy(words=value.words.take(limit-1)+phrase),true)
                                }
                            }
                            fun extend(value:Result,candidates:Int) {
                                if(current.search.first!=null) return
                                val first=phraseStart(value,candidates) ?: return
                                offer(value,Native.phrase(prompt,detected.name,first,twoWords=typedOnly,search=current.search))
                            }
                            if(hit!=null && cached.size>=3) { extend(hit,cached.size);return@inference }
                            fun usable(text:String)=text.lines().filter { word ->
                                    (Languages.valid(word) && (detected.code!="en" || word.length>1 || Languages.lower(word) in listOf("a","i"))) ||
                                        (prefix.isEmpty() || complete) && word in listOf("?",".","!")
                                }.distinctBy { Languages.lower(it) }.take(24)
                            // Native.rank estimates first-token scores. Use actual word probabilities for close calls.
                            val probabilities=if((readOnly || prefs.adaptive) && prompt!=sentence && fixes.isEmpty()) FloatArray(24) else null
                            fun completed(text:String):Map<String,Float> {
                                if(probabilities==null || text.isEmpty()) return emptyMap()
                                return text.trimEnd().lines().mapIndexed { i,word -> word to probabilities[i] }.toMap()
                            }
                            val first=if(!stable || fixes.isNotEmpty() || learningAllowed && prefix.isNotEmpty() || limit>3) null else Native.Words { text ->
                                val words=usable(text)
                                if(words.size==3 && !current.search.stopped && epoch==session.get()) {
                                    val confidence=completed(text)
                                    remember(sentence,start,detected.code,words,epoch,completed=confidence)
                                    current.settled=true
                                    if(ticket==version.get()) {
                                        val value=render(null,true,words,completed=confidence)
                                        deliver(value)
                                        // Native still holds the model lock and the saved prompt at this point.
                                        phraseStart(value,words.size)?.let {
                                            current.search.first=it
                                            current.search.continuation={ text -> offer(value,text) }
                                        }
                                    } else {
                                        // The new prefix deserves its own search before the tail of this one.
                                        current.search.stopped=true
                                        main.post { if(epoch==session.get()) fromCache?.invoke() }
                                    }
                                }
                            }
                            val text=complete(model,prompt,detected.name,start,if(fixes.isNotEmpty() && contraction==null) 1 else 0,trackTiming,probabilities,current.search,first)
                            if(current.search.stopped) return@inference
                            val generated=usable(text).ifEmpty { cached }
                            val confidence=completed(text)
                            if(ticket!=version.get()) {
                                if(epoch==session.get() && generated.isNotEmpty()) {
                                    remember(sentence,start,detected.code,generated,epoch,completed=confidence)
                                    main.post { if(epoch==session.get()) fromCache?.invoke() }
                                }
                                return@inference
                            }
                            val choices=(pool+fixes).map { Languages.casing(it.word,"",detected.code) }+generated.map { Languages.casing(it,"",detected.code) }
                            val unique=choices.distinct();val raw=Native.rank(prompt,detected.name,unique.toTypedArray())
                            val scores=if(raw.size==unique.size) unique.zip(raw.toList()).toMap().let { values -> FloatArray(choices.size) { values.getValue(choices[it]) } } else raw
                            if(scores.size==choices.size && scores.all { it.isFinite() }) {
                                val fallback=pool.mapIndexed { i,choice -> choice.word to (choice.prior+scores[i]) }.sortedByDescending { it.second }
                                    .map { it.first }.filter { word -> word.none(Char::isWhitespace) }
                                val retained=(generated+fallback).distinctBy { Languages.lower(it) }
                                val retainedScores=pool.mapIndexed { i,choice -> choice.word to scores[i].toDouble() }.toMap()+
                                    generated.mapIndexed { i,word -> word to scores[pool.size+fixes.size+i].toDouble() }.toMap()
                                if(epoch!=session.get()) return@inference
                                remember(sentence,start,detected.code,retained,epoch,retainedScores,confidence)
                                if(ticket!=version.get()) return@inference
                                val value=render(scores,true,generated,completed=confidence)
                                deliver(value)
                                if(generated.isNotEmpty()) extend(value,generated.size)
                                if(prefs.autocorrect && fixes.isNotEmpty() && ticket==version.get()) {
                                    val checked=evaluateCorrection(before,detected,if(prompt==sentence) generated else emptyList())
                                    if(checked?.correction!=value.correction) deliver(value.copy(correction=checked?.correction))
                                }
                            } else if(conversation==null && epoch==session.get()) android.util.Log.w("Lokey","Prediction scores: ${scores.size}/${choices.size}; finite=${scores.all { it.isFinite() }}")
                        } catch(error:Exception) { if(conversation==null && epoch==session.get()) android.util.Log.w("Lokey","Prediction inference failed",error) }
                        finally { running=null }
                    }
                }
            }
        }
        pending = task
        main.postDelayed(task, if(localOnly || (stable || prefs.adaptive) && !instant) 0 else 35)
    }
    fun glide(before:String,points:List<Glide.Point>,centers:Map<Char,Glide.Point>,limit:Int=3,callback:(List<String>)->Unit) {
        cleared.set(false)
        val ticket = version.incrementAndGet()
        val epoch=session.get()
        stopStale()
        pending?.let { main.removeCallbacks(it) }
        worker.execute {
            if (ticket != version.get()) return@execute
            val detected = languages.detect(before, language)
            language = detected.code
            val candidates = if (Languages.tokens(before).size < 2) languages.all.filter { it.code in listOf(detected.code, "en", "it", "es", "fr") } else listOf(detected)
            val matches = candidates.flatMap { Glide.decode(points,centers,languages.swipe(it)) }.sortedByDescending { it.score }.distinctBy { it.word }.take(16)
            if (matches.isEmpty()) { main.post { if (ticket == version.get()) callback(emptyList()) }; return@execute }
            var ranked = matches
            try {
                val model = Models.selectedText(context,prefs)
                if (Models.ready(context, model)) {
                    if (loadModel(model) && ticket == version.get()) {
                        val stem=wordContext(before)
                        val prompt=modelContext(stem,detected.name,epoch) ?: return@execute
                        val words=matches.map { it.word }.toTypedArray()
                        // Never prefill a conversation on the path from finger-up to commit.
                        val warm=if(prompt!=stem) Native.rank(prompt,detected.name,words,cachedOnly=true) else null
                        if(ticket!=version.get()) return@execute
                        val screen=warm?.takeIf { it.size==matches.size && it.all(Float::isFinite) }
                        val scores=screen ?: Native.rank(stem,detected.name,words)
                        val best=screen?.maxOrNull()
                        if(scores.size==matches.size) ranked=matches.mapIndexed { i,match ->
                            // Cap the advantage at 2.24 so a clear gesture still wins.
                            val weight=if(best==null) scores[i]*.16 else (scores[i]-best).coerceAtLeast(-8f)*.28
                            match.copy(score=match.score+weight)
                        }.sortedByDescending { it.score }
                    }
                }
            } catch (_: Exception) { /* Geometry decoding remains available without a model. */ }
            val words = ranked.take(limit).map { it.word }
            main.post { if(ticket==version.get() && epoch==session.get()) callback(words) }
        }
    }
    @Synchronized fun clear(screen:String="",budget:Int=32) {
        stopStale()
        conversation=if(screen.isEmpty() || budget<=0) null else Conversation(screen,budget)
        session.incrementAndGet();version.incrementAndGet();correctionVersion.incrementAndGet();latest=null;language=primaryLanguage();wordCaches=emptyList()
        main.removeCallbacksAndMessages(null);pending=null
        // Editor cleanup must not keep otherwise idle weights resident.
        if(!cleared.getAndSet(true) && !worker.isShutdown) {
            Native.cancelText()
            worker.execute(false) { wordCaches=emptyList();checkedBefore=null;checkedCorrection=null;Native.resetText() }
        }
    }
    fun close() { clear();dictionary.shutdown();worker.shutdown() }
}
