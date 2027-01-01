package com.example.nothingisland

internal object ReleasePolicy {
    const val repo="RiRiN000421/Dot-Island"
    fun newer(tag:String,current:String):String? {
        val version=tag.removePrefix("v").removePrefix("V")
        require(Regex("""[0-9]{1,6}\.[0-9]{1,6}\.[0-9]{1,6}""").matches(version))
        val parts=current.split('.').map { it.toInt() }
        val cmp=version.split('.').map { it.toInt() }.zip(parts).firstOrNull { it.first!=it.second }
        return if(cmp!=null && cmp.first>cmp.second) version else null
    }
    fun asset(tag:String,name:String,url:String,size:Long,digest:String) {
        require(url=="https://github.com/$repo/releases/download/$tag/$name")
        require(size in 1L..128L*1024*1024)
        require(digest.isEmpty() || Regex("sha256:[a-fA-F0-9]{64}").matches(digest))
    }
}
