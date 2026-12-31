package org.lokey.app

import android.content.Context
import java.io.File
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

internal object TinyAsr {
    const val source="https://huggingface.co/TelegramMessenger/TinyASR"
    private const val base="$source/resolve/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models/"
    data class Pack(val name:String,val bytes:Long,val installedBytes:Long,val hash:String) {
        val url="$base$name.gz"
        val languages=name.removeSuffix(".tzf").split('-')
        fun file(context:Context)=File(Models.directory(context),name)
        fun installed(context:Context)=file(context).length()==installedBytes
    }
    val files=listOf(
        Pack("ar.tzf",31288180,47732701,"ab77dcb6a17fd2b4b0d0ecf1534f6b1147ab28dbabcd6e5a4c4340bdd5eeb4e3"),
        Pack("bg-sr-hr-bs-sl-mk.tzf",36792910,41178617,"5a0818f88129b4ca15a6e5684901329a056661d9b8b8025d69ac8bb242d9d189"),
        Pack("el.tzf",35845004,40113843,"d3f8672c1908d2bcc34c92ee33b32ea89deea0c0e94559b923d5b4a7f3cc2361"),
        Pack("en-es-it-pt.tzf",32201841,36923569,"7f2dcfcf16abd076769291aff538afa48ae08697c1ec69b90c7b9896f28b2e20"),
        Pack("en-ru-uk.tzf",33400935,38257705,"5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53"),
        Pack("fa.tzf",35815690,40114515,"88dce8f9af55e337f325834222808017fe5764a35e5a8ac52375b4779808e71f"),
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

    fun initial(context:Context,prefs:Prefs):List<String> {
        val primary=ModelLanguages.selected(context,prefs)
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
        if(!BuildConfig.TINY_ASR || codes.isEmpty() || Models.deleting(model) || Models.downloading(context,model)) return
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

    fun install(pack:Pack,partial:File,target:File,cancelled:()->Boolean) {
        val tmp=File(target.path+".unpack")
        try {
            val digest=MessageDigest.getInstance("SHA-256")
            val buffer=ByteArray(131072)
            partial.inputStream().use { input ->
                while(true) {
                    check(!cancelled()) { "Cancelled" }
                    val n=input.read(buffer)
                    if(n<0) break
                    digest.update(buffer,0,n)
                }
            }
            if(partial.length()!=pack.bytes || digest.digest().joinToString("") { "%02x".format(it) }!=pack.hash) {
                partial.delete()
                error("TinyASR checksum mismatch")
            }
            GZIPInputStream(partial.inputStream(),buffer.size).use { input ->
                tmp.outputStream().use { output ->
                    while(true) {
                        check(!cancelled()) { "Cancelled" }
                        val n=input.read(buffer)
                        if(n<0) break
                        output.write(buffer,0,n)
                    }
                }
            }
            check(!cancelled()) { "Cancelled" }
            check(tmp.length()==pack.installedBytes && tmp.renameTo(target)) { "Could not save TinyASR pack" }
            partial.delete()
        } finally { tmp.delete() }
    }
}
