package org.lokey.app

import android.content.Context
import java.io.File
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

internal fun sha256(file:File,cancelled:()->Boolean={ false }):String {
    val digest=MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer=ByteArray(262144)
        while(true) {
            check(!cancelled()) { "Cancelled" }
            val n=input.read(buffer)
            if(n<0) break
            digest.update(buffer,0,n)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

internal open class ModelPack(val name:String,val bytes:Long,val installedBytes:Long,val hash:String,val url:String) {
    fun file(context:Context)=File(Models.directory(context),name)
    fun installed(context:Context)=file(context).length()==installedBytes

    fun install(partial:File,target:File,cancelled:()->Boolean) {
        val tmp=File(target.path+".unpack")
        try {
            val buffer=ByteArray(131072)
            if(partial.length()!=bytes || sha256(partial,cancelled)!=hash) {
                partial.delete()
                error("Checksum mismatch: $name")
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
            check(tmp.length()==installedBytes && tmp.renameTo(target)) { "Could not save $name" }
            partial.delete()
        } finally { tmp.delete() }
    }
}
