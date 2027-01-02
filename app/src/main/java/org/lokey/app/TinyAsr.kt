package org.lokey.app

import android.content.Context

internal object TinyAsr {
    const val source="https://huggingface.co/TelegramMessenger/TinyASR"
    const val base="$source/resolve/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models/"
    class Pack(name:String,bytes:Long,installedBytes:Long,hash:String):ModelPack(name,bytes,installedBytes,hash,"$base$name.gz") {
        val languages=name.removeSuffix(".tzf").split('-')
    }
    val files=listOf(
        Pack("ar.tzf",31288180,47732701,"ab77dcb6a17fd2b4b0d0ecf1534f6b1147ab28dbabcd6e5a4c4340bdd5eeb4e3"),
        Pack("bg-sr-hr-bs-sl-mk.tzf",36792910,41178617,"5a0818f88129b4ca15a6e5684901329a056661d9b8b8025d69ac8bb242d9d189"),
        Pack("el.tzf",35845004,40113843,"d3f8672c1908d2bcc34c92ee33b32ea89deea0c0e94559b923d5b4a7f3cc2361"),
        Pack("en-es-it-pt.tzf",32201841,36923569,"7f2dcfcf16abd076769291aff538afa48ae08697c1ec69b90c7b9896f28b2e20"),
        Pack("en-ru-uk.tzf",33400935,38257705,"5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53"),
        Pack("fa.tzf",35815690,40114515,"88dce8f9af55e337f325834222808017fe5764a35e5a8ac52375b4779808e71f"),
        Pack("am.tzf",36730123,41182851,"51a75b6df8bdc1b1d220015c5a9849499dfe63b8e1c59b7e9d4fa5777f6bb827"),
        Pack("be.tzf",36771925,41182431,"550c75a2e67f7d9a8f9a294a30d174ea3d4e6823035ce7905581f034c406f744"),
        Pack("en-km.tzf",30127841,34618350,"3c967ecf85208ef859f8610084df306b844f01a82f072aeda1413f960774d590"),
        Pack("gu-bn-pa-si-or-as.tzf",38290793,42788832,"5199fb8981ed019731d7baa1b078043607814b9c10ee76f0ef741a4583d9c83d"),
        Pack("he.tzf",37799563,42249722,"dcda824d137c690816796803af6dfccaab82beb3a1d9387e446803b12aa2d365"),
        Pack("ka-hy.tzf",36813389,41183471,"28977ea8f4dae34968e1bc8f717dc8c34773fdbad97e5991c4fa369e22e5d73b"),
        Pack("kk-ky.tzf",37766858,42249763,"9af0bc3bb49824d7c5e02a9f81118b19d5d8984af75479a8ab18e8e0ccc7bd12"),
        Pack("ku.tzf",36787158,41178347,"142e1985f19571e75761fecd7d40d27d67f6c21090e4245cdebbb28205b08ae8"),
        Pack("mn.tzf",36715471,41184009,"4ad0c074a4996f2e7de27a96504b5967fb53dc218b1c701c7c7b34d87f50f295"),
        Pack("my.tzf",35838550,40117529,"d0deec7b8c745e5f66424c3b98e745d300b0c5f881372a040216dfcbdffda7ce"),
        Pack("ta-te-kn-ml.tzf",38749394,43324246,"650a602c38c3472f0edc7aed79419fa059dc1b8887dc2e49e2333503add04853"),
        Pack("tg.tzf",36742394,41182427,"362f72d70df36b7c7dfeb78b440165d2c3035468dcb39eed0997aa371ebe2f69"),
        Pack("tk.tzf",36778359,41178490,"17c8a03f92f6a80f3d20536fea81b685b8fe801f7b2226c767cf0f27fb27c967"),
        Pack("tt-ba.tzf",37754681,42248672,"3417ec872ce7cd9fff0935534a01d788d05b66d5c3e1b6c84f2b46d020442052"),
        Pack("uz.tzf",34192838,39151265,"28593eb4d94907077162a508c3953913e25ee1ae7e1c49888812e86e4a955546"),
        Pack("fr-de.tzf",32274593,37013290,"bad824503ae2250abab9004e36e863746e540209e01200a2294314e185a6b226"),
        Pack("hi-mr-ur.tzf",31845582,42916681,"e3e961db0dfb0fc7508b70015280a1e7aae97d5a458840ca08b7d475e59a94ed"),
        Pack("hu-fi-et.tzf",37774766,42240304,"1a9748a89206e1dd0d34111d36e9c26e6ce81118da9258287601adcaaebca353"),
        Pack("id-ms.tzf",31307736,37020915,"5f4dc3a9a59b4ffbac3dfcef3cbd487c1859cb3967f38c1400e7a85230ae7eac"),
        Pack("ja.tzf",38764152,43302166,"a45ae9ceefd835f445129186d305162ee40a2c7603b2c8bd762e4a51cbb303d7"),
        Pack("ko.tzf",37771646,42241406,"90628502ceb88b0d06f7d47a0d01f2a2c5be7ff5df940050c8a58837396a24f0"),
        Pack("lt-lv.tzf",36807639,41175992,"908d833e27a77289c20ff114b9567e45836d33eb7b79af037df649906b7d6991"),
        Pack("nl-sv-no-da-is-af.tzf",38278216,42774575,"f3953e13b986071c11fc333ae6d9ca973fc0a67e9364fb5203e4ac7082e8d234"),
        Pack("pl-cs-sk.tzf",31813763,39697123,"66ecf9a7b787e9dc77e8b1eb56357e38f309101ea8c531825b34961f8da891fd"),
        Pack("ro-sq.tzf",36809390,41175750,"3ded1e7a2330cf38ebabbf1521d90f91ab6f3c32fbf01be009910fc190546d91"),
        Pack("silero_vad.onnx",1936861,2204103,"4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13"),
        Pack("th-lo.tzf",36804870,41183271,"0293cfe94a3a344c308365e348570427d6436f7bcc737da961d69eedc4c2b7d8"),
        Pack("tinylid.bin",3877996,4443098,"40237963d6012b31ac8a62a3efe887f0a1a1a07ed6dd99bf0b3e48b739029876"),
        Pack("tr-az.tzf",31313496,37020527,"8c24de3262e4615cb0734a32be7ebf9e48eaddf60d9a9bfd4f95d16bb0691a78"),
        Pack("vi.tzf",36794068,41179177,"57435cb0ccc03aabd571b15fe550dcb5474f7abc75d4e7f541aaa7d5cf6d25fe"),
        Pack("yue.tzf",39728127,44359429,"8e7cce5aed5c546930259bb7f0eb5073b72194c2a403775b5b30e00c32fec29e"),
        Pack("zh.tzf",37248428,49852403,"533cd1ccf30fc6f4e0308dfa81f80f0323bacc51a927c1850a24e7a8e176bb59")
    )
    private val shared=files.filterNot { it.name.endsWith(".tzf") }
    private val packs=files-shared.toSet()
    fun supports(code:String)=packs.any { code in it.languages }
    fun installed(context:Context)=shared.all { it.installed(context) } && packs.any { it.installed(context) }

    fun removable(context:Context):Set<String> {
        val enabled=Prefs(context).tinyLanguages
        val used=mapping(context,enabled).values
        val cached=packs.filter { it !in used && it.installed(context) }
        return enabled.toSet()+cached.flatMap { it.languages }
    }

    fun remove(context:Context,codes:Set<String>,complete:(Boolean)->Unit) {
        if(codes.isEmpty()) { complete(false);return }
        val remaining=Prefs(context).tinyLanguages.filterNot { it in codes }
        val keep=mapping(context,remaining).values
        // A shared pack stays until its last enabled language is removed.
        val remove=packs.filter { it !in keep && it.languages.any(codes::contains) }
        if(remaining.isEmpty() && packs.none { it !in remove && it.installed(context) })
            Models.delete(context,Models.tiny,complete)
        else Models.delete(context,Models.tiny,remove.map { it.name },remaining,complete)
    }

    fun initial(context:Context,prefs:Prefs,primary:ModelLanguages.Language=ModelLanguages.selected(context,prefs)):List<String> {
        // After the first install, respect explicitly disabled languages.
        if(prefs.tinyLanguages.isNotEmpty()) return (prefs.tinyLanguages+primary.base).distinct().filter(::supports)
        val choices=prefs.layoutChoices()
        val codes=linkedSetOf(primary.base)
        for(id in listOf(prefs.layoutSelection)+prefs.quickLayouts) {
            val layout=choices[id] ?: continue
            codes+=if(id=="auto") ModelLanguages.forLocale(context,KeyboardLayouts.deviceLocale()).base
                else ModelLanguages.layoutCode(layout,primary)
        }
        return codes.filter(::supports)
    }

    fun downloadSize(context:Context,codes:List<String>):String {
        if(codes.isEmpty()) return ""
        val bytes=missing(context,codes).sumOf { it.bytes }
        return if(bytes==0L) "" else context.tr("~%1\$d MB",(bytes+999999)/1000000)
    }

    fun enable(context:Context,codes:List<String>,progress:(String)->Unit={}) {
        val model=Models.tiny
        if(codes.isEmpty() || Models.deleting(model) || Models.downloading(context,model)) return
        val prefs=Prefs(context)
        if(missing(context,codes).isEmpty()) {
            Downloads.states.remove("model:${model.id}")
            prefs.tinyLanguages=codes
            progress("Ready")
            return
        }
        // Keep working packs active until every new file is ready, even across a job restart.
        prefs.tinyRequest=codes
        progress("Queued")
        Downloads.start(context,"model:${model.id}") { error -> progress(error ?: "Ready") }
    }

    // English also ships with Russian and Ukrainian. Prefer a pack we need
    // anyway, then an installed pack, then the default English pack.
    fun mapping(context:Context,codes:List<String>):Map<String,Pack> {
        val selected=codes.filter { it!="en" }.associateWith { code -> packs.first { code in it.languages } }
        if("en" !in codes) return selected
        val english=packs.filter { "en" in it.languages }
        val pack=english.firstOrNull { it in selected.values } ?: english.firstOrNull { it.installed(context) } ?: english.first()
        return selected+("en" to pack)
    }
    fun required(context:Context,codes:List<String> = Prefs(context).tinyLanguages)=
        shared+mapping(context,codes).values.distinct()
    fun missing(context:Context,codes:List<String> = Prefs(context).tinyLanguages)=
        required(context,codes).filterNot { it.installed(context) }
    fun ready(context:Context):Boolean {
        val codes=Prefs(context).tinyLanguages
        return codes.isNotEmpty() && missing(context,codes).isEmpty()
    }
    fun config(context:Context)=mapping(context,Prefs(context).tinyLanguages).entries.joinToString(",") {
        "${it.key}=${it.value.name.removeSuffix(".tzf")}"
    }
}
