package com.example.nothingisland

fun main(){
    check(ReleasePolicy.newer("v1.0.6","1.0.5")=="1.0.6")
    check(ReleasePolicy.newer("v1.0.5","1.0.4")=="1.0.5")
    val current="1.0.2"
    check(ReleasePolicy.newer("v1.0.10",current)=="1.0.10")
    check(ReleasePolicy.newer("1.1.0",current)=="1.1.0")
    for(tag in listOf("1.0.2","v1.0.0","0.99.99")) check(ReleasePolicy.newer(tag,current)==null)
    for(tag in listOf("v1.1.0-beta","../1.2.3","", "1.0")) check(runCatching{ReleasePolicy.newer(tag,current)}.isFailure)
    val name="DotIsland-1.0.3.apk"
    val url="https://github.com/RiRiN000421/Dot-Island/releases/download/v1.0.3/$name"
    fun valid(link:String=url,size:Long=100,digest:String="")=runCatching{ ReleasePolicy.asset("v1.0.3",name,link,size,digest) }.isSuccess
    check(valid() && valid(digest="sha256:"+"a".repeat(64)))
    check(!valid(url.replace("https","http")) && !valid(url.replace("RiRiN000421","other")))
    check(!valid(size=0) && !valid(size=200000000) && !valid(digest="sha256:bad"))
    println("PASS release selection, repository, asset size and digest format")
}
