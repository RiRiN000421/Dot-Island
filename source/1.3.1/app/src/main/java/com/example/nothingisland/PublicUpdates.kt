package com.example.nothingisland

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

class UpdateProvider : FileProvider()

internal data class PublicRelease(val version:String, val url:String, val size:Long, val digest:String)

internal object PublicUpdates {
    private const val repo=ReleasePolicy.repo
    private val hosts=setOf("api.github.com","github.com","release-assets.githubusercontent.com",
        "objects.githubusercontent.com","github-releases.githubusercontent.com")

    private fun <T> read(address:String, block:(InputStream)->T):T {
        var url=URL(address)
        repeat(6) {
            require(url.protocol=="https" && url.host in hosts && url.userInfo==null && url.port in listOf(-1,443))
            val request=url.openConnection() as HttpsURLConnection
            try {
                request.instanceFollowRedirects=false
                request.useCaches=false
                request.connectTimeout=12000
                request.readTimeout=25000
                request.setRequestProperty("User-Agent","DotIsland/"+BuildConfig.VERSION_NAME)
                when(val status=request.responseCode) {
                    200 -> return request.inputStream.use(block)
                    301,302,303,307,308 -> url=URL(url,request.getHeaderField("Location") ?: error("Redirect"))
                    else -> throw IOException("HTTP $status")
                }
            } finally { request.disconnect() }
        }
        throw IOException("Redirects")
    }

    fun latest():PublicRelease? {
        val data=read("https://api.github.com/repos/$repo/releases/latest") {
            JSONObject(it.bufferedReader().readText())
        }
        require(!data.getBoolean("draft") && !data.getBoolean("prerelease"))
        val tag=data.getString("tag_name")
        val version=ReleasePolicy.newer(tag,BuildConfig.VERSION_NAME) ?: return null
        val name="DotIsland-$version.apk"
        val assets=data.getJSONArray("assets")
        val asset=(0 until assets.length()).map { assets.getJSONObject(it) }.single { it.getString("name")==name }
        val url=asset.getString("browser_download_url")
        val size=asset.getLong("size")
        val digest=if(asset.isNull("digest")) "" else asset.getString("digest")
        ReleasePolicy.asset(tag,name,url,size,digest)
        return PublicRelease(version,url,size,digest)
    }

    @Suppress("DEPRECATION")
    private fun verify(context:Context,file:File,release:PublicRelease) {
        val pm=context.packageManager
        val modern=Build.VERSION.SDK_INT>=28
        val flags=if(modern) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val installed=pm.getPackageInfo(context.packageName,flags)
        val update=requireNotNull(pm.getPackageArchiveInfo(file.absolutePath,flags))
        fun PackageInfo.code()=if(Build.VERSION.SDK_INT>=28) longVersionCode else versionCode.toLong()
        fun PackageInfo.signers()=if(Build.VERSION.SDK_INT>=28)
            signingInfo?.apkContentsSigners.orEmpty().toSet() else signatures.orEmpty().toSet()
        require(update.packageName==context.packageName && update.versionName==release.version)
        require(update.code()>installed.code())
        val expected=installed.signers()
        require(expected.isNotEmpty() && update.signers()==expected)
    }

    fun file(context:Context,version:String)=File(context.cacheDir,"verified/DotIsland-$version.apk")

    suspend fun download(context:Context,release:PublicRelease,progress:(Int)->Unit):File {
        val job=currentCoroutineContext()
        val target=file(context,release.version)
        val dir=requireNotNull(target.parentFile)
        dir.mkdirs()
        val tmp=File.createTempFile("update-",".apk",context.cacheDir)
        try {
            val hash=MessageDigest.getInstance("SHA-256")
            var total=0L
            read(release.url) { input ->
                tmp.outputStream().use { out ->
                    val buffer=ByteArray(65536)
                    while(true) {
                        job.ensureActive()
                        val n=input.read(buffer)
                        if(n<0) break
                        total+=n
                        require(total<=release.size)
                        out.write(buffer,0,n)
                        hash.update(buffer,0,n)
                        progress((total*100/release.size).toInt())
                    }
                }
            }
            require(total==release.size)
            if(release.digest.isNotEmpty()) {
                val actual=hash.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
                require(release.digest.equals("sha256:$actual",true))
            }
            verify(context,tmp,release)
            job.ensureActive()
            check(tmp.renameTo(target))
            dir.listFiles()?.filter { it!=target && it.name.endsWith(".apk") }?.forEach { it.delete() }
            return target
        } finally { tmp.delete() }
    }
}
