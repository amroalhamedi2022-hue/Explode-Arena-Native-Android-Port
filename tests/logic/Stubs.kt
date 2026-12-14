package it.pryder.explodearena
import android.graphics.*
class Anim(val frames:Int=32, val name:String="") { fun draw(c:Canvas,f:Int,x:Float,y:Float,p:Paint) { c.spriteCalls.add(name to p.xfermode?.mode); c.spriteSamples.add(Canvas.SpriteSample(name,f,x,y)) } }
class Obj(val kind:Int,val x:Int,val y:Int,val key:Int=0,val exit:Boolean=false,val id:Int=0,val enemyType:Int=7,val enemyVariant:Int=0,val enemyController:Int=0,val enemyResetPosition:Boolean=false) { val cx get()=x/16; val cy get()=y/16 }
class Level(val objects:List<Obj>, val gridW:Int=9,val gridH:Int=9, val bonusChance:Int=59) {
 val grid=IntArray(gridW*gridH){if(it%gridW==0 || it%gridW==gridW-1 || it/gridW==0 || it/gridW==gridH-1) WALL else FREE}
 fun isDustyFootContact(x:Float,y:Float)=false
 fun cell(x:Int,y:Int)=if(x in 0 until gridW && y in 0 until gridH) grid[y*gridW+x] else WALL
 fun setCell(x:Int,y:Int,v:Int){if(x in 0 until gridW && y in 0 until gridH)grid[y*gridW+x]=v}
 fun prerender(t:Any)=Bitmap()
 val drawnBricks = mutableListOf<Pair<Int,Int>>()
 fun drawBrick(c:Canvas,t:Any,x:Int,y:Int,p:Paint){drawnBricks += x to y}
 companion object { const val CELL=16; const val FREE=0; const val WALL=1; const val BRICK=2 }
}
class Assets(val fixture:Level, private val enemyAssets: Set<String>? = null) {
 val tiles=Any(); val playerPalettes=List(9){IntArray(16)}
 fun level(i:Int)=fixture
 fun stageFootDust(l:Level,m:Mode):Anim?=null
 fun arenaLighting(l:Level,m:Mode,authoredBackdrop:Boolean):ArenaLighting?=null
 fun backdrop(level:Level)=TestBackdrop(level.prerender(tiles))
 fun anim(n:String)=Anim(when(n){"shockwave"->5; "ctf_reappear"->9; "puff"->13; "respawn"->15; else->32},n)
 fun stageEffect(level:Level, mode:Mode, n:String)=anim(n)
 fun stageDoor(l:Level,m:Mode,horizontal:Boolean)=Anim(3,if(horizontal) "door_h" else "door_v")
 fun stageRespawn(l:Level,m:Mode)=anim("respawn")
 fun stageNormalBomb(l:Level,m:Mode)=anim("bomb")
 fun usesFaithfulArcadeArt(l:Level,m:Mode)=true
 fun pickup(l:Level,m:Mode,type:String)=anim("pickup/$type")
 fun usesFaithfulStageOne(l:Level,m:Mode)=false
 fun stageKey(l:Level,m:Mode)=anim("key")
 fun stageBonus(l:Level,m:Mode,n:String)=anim(n)
 fun stagePlacedBomb(l:Level,m:Mode,n:String)=anim(n)
 fun stageCreaturePuff(l:Level,m:Mode,a:Alien)=anim("puff")
 fun enemyAnim(n:String)=anim(OriginalCharacterMotion.enemyAtlas(n) { enemyAssets?.contains(it) ?: true })
 fun tintedAnim(n:String,c:Int)=Anim()
 fun fighterMovement(l:Level,m:Mode,f:Fighter,n:String)=tintedAnim(n,f.color)
 fun fighterDeath(l:Level,m:Mode,f:Fighter,n:String)=tintedAnim(n,f.color)
 fun stageEnemyMovement(l:Level,m:Mode,a:Alien,n:String)=enemyAnim(n)
 fun death(c:Int)=Anim()
 fun character(n:String,c:Int)=Anim()
 val playedSounds = mutableListOf<String>()
 val playedVolumes = mutableListOf<Pair<String,Float>>()
 val playedPriorities = mutableListOf<Pair<String,Int>>()
 fun play(n:String,volume:Float=1f,priority:Int=SoundCuePriority.forEffect(n)){
     playedSounds += n; playedVolumes += n to volume; playedPriorities += n to priority
 }
}

class TestBackdrop(private val bitmap: Bitmap) {
 val authored = false
 fun draw(c: Canvas, p: Paint) = c.drawBitmap(bitmap,0f,0f,p)
}

class ArenaLighting { fun ground(c:Canvas,g:Game) {}
 fun structureContact(c:Canvas,g:Game,x0:Int,y0:Int,x1:Int,y1:Int) {}
 fun liveContacts(c:Canvas, draw:()->Unit) { draw() }
 fun actorContact(c:Canvas,a:Anim,f:Int,x:Float,y:Float,fy:Float,rx:Float) {}
 val respondsToSteel = false
 fun drawBrick(c:Canvas,x:Int,y:Int,p:Paint,draw:(Paint)->Unit)=draw(p)
 fun illuminate(c:Canvas) {}
 fun embers(c:Canvas,flames:List<Flame>,offset:Float) {}
 internal fun aftermath(c:Canvas,history:BlastResidue,offset:Float) {}
 fun material(p:Paint,x:Float,y:Float):Paint=p
 fun propMaterial(p:Paint,x:Float,y:Float):Paint=p
 fun drawActor(c:Canvas,a:Anim,f:Int,x:Float,y:Float,wx:Float,wy:Float,p:Paint)=a.draw(c,f,x,y,p)
 fun drawGate(c:Canvas,a:Anim,f:Int,x:Float,y:Float,horizontal:Boolean,p:Paint)=a.draw(c,f,x,y,p)
 fun propContact(c:Canvas,x:Float,y:Float,rx:Float,ry:Float) {} }
