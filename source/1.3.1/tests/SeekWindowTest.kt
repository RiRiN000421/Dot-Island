package com.example.nothingisland
fun main(){
 val w=SeekWindow()
 var retries=0
 var errors=0
 fun at(ms:Long,pos:Long,id:String="A",speed:Float=1f,stamp:Long=ms)=
  w.resolve(id,pos,ms,speed,stamp,{retries++},{errors++})
 w.start("A",90000,1000,20000)
 check(at(1250,20250)==20250L&&w.pending)
 check(at(1500,20500)==20500L&&w.pending)
 check(at(2000,21000)==21000L&&retries==1)
 check(at(2250,21250)==21250L&&retries==1)
 check(at(2500,90500)==90500L&&!w.pending)
 check(at(5000,93000)==93000L&&errors==0)
 w.start("A",12000,6000,93000)
 check(at(6500,93000,speed=0f)==93000L&&w.pending)
 check(at(6800,12000,speed=0f)==12000L)
 w.start("A",55000,7000,12000)
 check(at(8200,1000,"B")==1000L&&retries==1)
 w.start("A",78000,9000,12000)
 w.start("A",45000,9200,12200)
 check(at(9900,78700)==78700L)
 check(at(10200,13200)==13200L&&retries==2)
 check(at(12500,15500)==15500L&&errors==1)
 check(at(13000,16000)==16000L&&errors==1)
 w.start("A",10000,15000,20000);w.clear()
 check(at(16500,21500)==21500L&&retries==2)
 var retryMs=-1L
 var n=0
 fun sample(at:Long,position:Long){
  w.resolve("A",position,at,1f,at,{retryMs=it;n++},{errors++})
 }
 w.start("A",0,20000,184000)
 sample(20300,184300);check(w.pending && n==0)
 sample(21000,185000);check(w.pending && n==1 && retryMs==100L)
 sample(21500,600);check(!w.pending && errors==1)
 w.start("A",0,30000,184000)
 sample(30100,100);check(!w.pending && n==1)
 w.start("A",0,40000,184000)
 sample(41100,185100);sample(43000,187000);sample(43300,187300)
 check(!w.pending && n==2 && errors==2)
 w.start("A",186200,50000,184700)
 check(w.displayPosition(50150,184850)==186200L)
 check(w.displayPosition(50700,185400)==185400L)
 sample(53250,187950)
 check(errors==3&&!w.pending)
 w.start("A",90000,60000,184700)
 sample(60550,90100)
 check(!w.pending&&errors==3)
 println("PASS: unchanged 1.5s seek is not labelled as success, transient stale position held")
 println("PASS: 3:04 to zero, immediate success, single 100ms retry, rejected seek")
 println("PASS: stale polls, retry limit, acknowledgement, paused seek, track change, rapid seeks, timeout and cancel")
}
