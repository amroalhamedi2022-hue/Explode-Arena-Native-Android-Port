package it.pryder.explodearena
fun obj(k:Int,x:Int,y:Int,key:Int=0,exit:Boolean=false,id:Int=0)=Obj(k,x*16+8,y*16+8,key,exit,id)
fun main(args: Array<String>){
    testPerformanceContracts()
    val interpolated = Walker(3, 3, 40f)
    interpolated.beginStep()
    interpolated.x += 2f
    check(interpolated.renderX(.5f) == 57f && interpolated.x == 58f)
    interpolated.y += 16f
    check(interpolated.renderX(.5f) == 58f && interpolated.renderY(.5f) == 72f)
 checkArenaLights()
 checkPaintedCostumes()
 val foot=SpriteFootprint.fromAlpha(16,24) { x,y -> x in 6..9 && y in 15..21 }
 check(foot!=null && foot.x==8f && foot.y in 21.5f..22f && foot.radius in 2.5f..3f)
 val shifted=SpriteFootprint.fromAlpha(16,24) { x,y -> x in 8..11 && y in 14..19 || x==15 && y==23 }
 check(shifted!=null && shifted.x==10f && shifted.y in 19.5f..20f)
 check(SpriteFootprint.fromAlpha(16,24){ _,y -> y<4 }==null)
 println("PASS living sprite contact follows padded silhouette without a stray pixel or empty-foot shadow")
 checkGatePresentation()
 val g=Game(Assets(Level(listOf(obj(63,2,2),obj(69,3,2,1,true)))),Mode.ADVENTURE,0,"worker",0)
 g.human.range=4; g.placeBomb(g.human); g.bombs.single().timer=0f; g.update(.01f)
 check(g.flames.none{it.cy==2&&it.cx>=3}); println("PASS closed door blocks explosion")
 g.doors.single().open=true; g.human.maxBombs=2; g.placeBomb(g.human); g.bombs.single().timer=0f; g.update(.01f)
 check(g.flames.any{it.cx==4&&it.cy==2}); println("PASS open door allows explosion")
 val d=Game(Assets(Level(listOf(obj(63,2,2),obj(63,6,6)))),Mode.BATTLE,0,"worker",0,MatchOptions(cpus=1,scoreLimit=1))
 d.human.kills=1; d.fighters[1].thinkT=100f; d.update(.01f); check(d.roundWinner==0)
 val time=d.time; d.human.wantBomb=true; d.human.wantDir=RIGHT; val x=d.human.x
 repeat(32){d.update(.05f)}; check(d.finished && d.time==time && d.bombs.isEmpty() && d.human.x==x); println("PASS round verdict freezes gameplay and finishes")
 val c=Game(Assets(Level(listOf(obj(63,2,2),obj(63,6,6),obj(63,2,6),obj(63,6,2),obj(64,2,1,id=0),obj(64,6,7,id=1)))),Mode.BATTLE,0,"worker",3,MatchOptions(ctf=true))
 check(c.fighters.all{it.color==if(it.team==0)3 else 7}); println("PASS team colours consistent")
 c.human.alive=false; c.placeBomb(c.human); check(c.bombs.isEmpty()); println("PASS dead fighter cannot place bomb")
 // --- meccaniche confermate dal dossier (rev. 1) ---
 fun give(g:Game,type:String,letter:Int=-1){ val f=g.human; g.bonuses+=Bonus(f.cx,f.cy,type,letter).also{it.hidden=0f}; g.update(.01f) }
 val a=Game(Assets(Level(listOf(obj(63,2,2),obj(69,7,2,1,true)))),Mode.ADVENTURE,0,"worker",0)
 check(a.human.lives==Original.ADVENTURE_LIVES); println("PASS adventure starts with 5 lives")
 give(a,"speed"); val s1=a.human.speed; give(a,"speed")
 check(s1==Original.SPEED_BONUS && a.human.speed==s1); println("PASS speed bonus is assigned, not stacked")
 check(a.human.score==2*Original.SCORE_SPEED); println("PASS bonus score added")
 a.human.lives=3; for(i in 0..3) give(a,"life",i)
 check(a.human.lives==4 && a.human.letters.none{it}); println("PASS L-I-F-E adds one life and resets letters")
 a.human.lives=5; for(i in 0..3) give(a,"life",i)
 check(a.human.lives==5); println("PASS life cap 5")
 give(a,"life",0); give(a,"life",0); check(a.human.letters[0] && a.human.letters.count{it}==1); println("PASS duplicate letter does not complete")
 // --- cadenza 32 Hz ---
 val b=Game(Assets(Level(listOf(obj(63,2,2),obj(69,7,2,1,true)))),Mode.ADVENTURE,0,"worker",0)
 b.placeBomb(b.human); check(b.bombs.single().timer==45f/32f); println("PASS fuse = 45 ticks at 32 Hz")
 check(b.human.speed==64f && Original.SPEED_BONUS==80f); println("PASS speeds 2 and 2.5 px per tick")
 // --- comparsa dei bonus come nell'originale ---
 check(Original.bonusDrops(3776, 59, 1) && !Original.bonusDrops(3777, 59, 1)); println("PASS bonus chance = level x setting / 65536")
 val counts=IntArray(16); for(r in 0..255) counts[Original.bonusRecord(r)]++
 check(counts[0]==45 && counts[1]==44 && counts[12]==22 && counts.sum()==256); println("PASS bonus record weights")
 check(Original.bonusType(0)=="fire" && Original.bonusType(1)=="bomb" && Original.bonusType(4)=="speed" && Original.bonusType(13)=="life" && Original.bonusType(2)=="remote" && Original.BONUS_WEIGHTS.indices.all { Original.bonusType(it)!=null }); println("PASS all sixteen bonus records mapped")
 check(Original.ALIEN_SPEED==38.375f); println("PASS alien speed 307/256 px per tick")
 // --- regressioni 0.13: blocchi e ancoraggio grafico ---
 val collision=Game(Assets(Level(listOf(obj(63,4,4),obj(69,7,7,1,true)))),Mode.ADVENTURE,0,"worker",0)
 val hero=collision.human
 for(dir in 0..3){
   val nx=hero.cx+DX[dir]; val ny=hero.cy+DY[dir]
   collision.level.setCell(nx,ny,Level.BRICK)
   val x0=hero.x; val y0=hero.y
   hero.wantDir=dir; repeat(10){collision.update(.05f)}
   check(hero.x==x0 && hero.y==y0 && !hero.moving)
   collision.level.setCell(nx,ny,Level.FREE)
 }
 println("PASS destructible tile blocks human movement in all 4 directions")
 val walker=Walker(4,4,64f)
 for(dir in 0..3){
   walker.startMove(dir)
   val tx=walker.tx; val ty=walker.ty
   check(walker.occupiesCell(walker.cx,walker.cy) && walker.occupiesCell(tx,ty))
   walker.advance(.1f)
   check(walker.occupiesCell(tx,ty))
   walker.reverse()
   check(walker.occupiesCell(tx,ty) && walker.occupiesCell(walker.tx,walker.ty))
   walker.advance(1f)
   check(!walker.occupiesCell(tx,ty) && walker.occupiesCell(walker.cx,walker.cy))
 }
 println("PASS moving and reversing walker reserves both cells")
 check(walker.spriteY+12f==walker.y+6f && walker.spriteY+12f < (walker.cy+1)*Level.CELL)
 println("PASS 24px sprite feet stay within the standing cell")
 // La ricrescita deve attendere anche se la destinazione non è ancora la cella più vicina.
 val reg=Game(Assets(Level(listOf(obj(63,2,2),obj(63,6,6)))),Mode.BATTLE,0,"worker",0,MatchOptions(cpus=1))
 val r=reg.human; r.wantDir=RIGHT; r.startMove(RIGHT); r.advance(.01f)
 val pending=reg.javaClass.getDeclaredField("regrow").apply{isAccessible=true}.get(reg) as FloatArray
 val target=r.ty*reg.level.gridW+r.tx
 pending[target]=.01f
 reg.update(.01f)
 check(reg.level.cell(3,2)==Level.FREE && pending[target]>0f)
 println("PASS regrowth cannot enter an occupied movement destination")
 // --- regressioni v0.14 ---
 for(ctf in listOf(false,true)) {
   val themes=(1..3).map { GameMusic.track(Mode.BATTLE,ctf,0,it) }
   check(themes.toSet().size==3 && "menu" !in themes)
 }
 check(GameMusic.track(Mode.BATTLE,false,0,1)!=GameMusic.track(Mode.BATTLE,true,0,1))
 check((0..3).all { GameMusic.track(Mode.ADVENTURE,false,it,1)!="menu" })
 println("PASS mode-specific themes rotate and menu never plays in game")
 for(adventure in listOf(false,true)) {
   val weights=IntArray(16)
   for(r in 0 until Original.playableBonusWeight(adventure)) weights[Original.playableBonusRecord(r,adventure)]++
   for(i in weights.indices) check(weights[i]==if(Original.bonusType(i)!=null && (adventure || i !in 12..15)) Original.BONUS_WEIGHTS[i] else 0)
 }
 println("PASS every successful drop selects a playable bonus with original relative weights")
 give(a,"superfire"); check(a.human.range==Original.INITIAL_RANGE+20); println("PASS superfire increases range by 20")
 val drop=Game(Assets(Level(listOf(obj(63,2,2),obj(69,7,7,1,true)),bonusChance=2048)),Mode.ADVENTURE,0,"worker",0,rnd=kotlin.random.Random(1))
 drop.level.setCell(3,2,Level.BRICK); drop.placeBomb(drop.human); drop.bombs.single().timer=0f; drop.update(.01f)
 check(drop.bonuses.size==1 && drop.bonuses.single().cx==3); println("PASS successful brick drop creates exactly one bonus")
 fun multiBomb(timer:Float):Game {
   val g=Game(Assets(Level(listOf(obj(63,1,7),obj(63,4,4)))),Mode.BATTLE,0,"worker",0,MatchOptions(cpus=1,difficulty=2),kotlin.random.Random(9))
   val bot=g.fighters[1]; bot.maxBombs=4; bot.activeBombs=2; bot.range=2
   g.level.setCell(5,4,Level.BRICK)
   g.bombs+=Bomb(4,2,bot,2).also{it.timer=timer}
   g.bombs+=Bomb(2,2,bot,1).also{it.timer=1.3f}
   return g
 }
 val multi=multiBomb(1.3f); multi.update(.01f)
 check(multi.fighters[1].activeBombs==3 && multi.bombs.any{it.cx==4&&it.cy==4}); println("PASS CPU uses a third simultaneous bomb when safe")
 val urgent=multiBomb(.1f); urgent.update(.01f)
 check(urgent.fighters[1].activeBombs==2); println("PASS CPU refuses extra bomb when existing fuse is too short")
 val spec=Game(Assets(Level(listOf(obj(63,2,2),obj(63,6,6),obj(63,2,6),obj(63,6,2)))),Mode.BATTLE,0,"worker",0,rnd=kotlin.random.Random(5))
 check(spec.cameraTarget()===spec.human); spec.human.alive=false
 val watched=spec.cameraTarget(); check(watched!==spec.human && watched.alive)
 repeat(20){check(spec.cameraTarget()===watched)}
 watched.alive=false; check(spec.cameraTarget()!==watched && spec.cameraTarget()!==spec.human)
 println("PASS spectator chooses a live opponent and switches only on death")
 c.human.alive=false; val enemy=c.cameraTarget(); check(enemy.team!=c.human.team && enemy.alive)
 c.human.alive=true; check(c.cameraTarget()===c.human); println("PASS CTF camera prefers enemies and returns on respawn")
 a.human.alive=false; check(a.cameraTarget()===a.human); println("PASS adventure camera remains on human")
 // Animations recovered from original character records.
 val chars = listOf("worker", "girl", "fatman", "skater", "alien")
 val sizes = mapOf("worker" to 32,"girl" to 32,"fatman" to 32,"skater" to 32,"alien" to 32,"death" to 11,
     "original_1" to 32,"original_6" to 8,"original_7" to 8,"original_8" to 8,"original_9" to 8,"original_10" to 16,
     "original_12" to 8,"original_13" to 8,"original_14" to 8,"original_15" to 8,"original_16" to 16,"original_18" to 32)
 for (ch in chars) {
   val clips = (0..3).flatMap { d -> listOf(OriginalCharacterMotion.movement(ch,d,false),OriginalCharacterMotion.movement(ch,d,true)) } + OriginalCharacterMotion.death(ch)
   for (clip in clips) {
     check(clip.frames.isNotEmpty() && clip.frames.all { it in 0 until sizes.getValue(clip.asset) })
     check(clip.at(0f)==clip.frames.first() && clip.at(1000f,false)==clip.frames.last())
   }
 }
 println("PASS 45 character animation clips stay inside original atlas bounds")
 check(listOf(UP,RIGHT,DOWN,LEFT).map { OriginalCharacterMotion.movement("worker",it,true).frames.first() } == listOf(24,0,8,16))
 check(listOf(UP,RIGHT,DOWN,LEFT).map { OriginalCharacterMotion.movement("girl",it,true).asset } == listOf("original_8","original_7","original_9","original_6"))
 check(listOf(UP,RIGHT,DOWN,LEFT).map { OriginalCharacterMotion.movement("fatman",it,true).asset } == listOf("original_14","original_13","original_15","original_12"))
 println("PASS direction-state mapping and distinct walk atlases")
 val clip = OriginalCharacterMotion.movement("worker",RIGHT,true)
 check(clip.at(2f/32)==0 && clip.at(3f/32)==1 && clip.at(24f/32)==0)
 check(OriginalCharacterMotion.movement("worker",RIGHT,false).at(0f)==0)
 check(OriginalCharacterMotion.death("girl").asset=="original_10" && OriginalCharacterMotion.death("fatman").asset=="original_16")
 println("PASS original frame waits, loop and unique death sheets")
 val vis=Walker(4,4,64f); vis.updateVisual(.1f,false); vis.updateVisual(.1f,false); check(vis.visualT==.2f)
 vis.startMove(RIGHT); vis.advance(.05f); check(vis.visualMoving && vis.visualT==.05f)
 vis.advance(.05f); check(vis.visualT==.1f); vis.reverse(); vis.advance(.05f); check(vis.visualT==.05f)
 println("PASS visual phase resets on direction change and counts the first moving interval")

 fun walkFixture() = Game(Assets(Level(listOf(obj(63,2,2),obj(69,7,7,1,true)))),
     Mode.ADVENTURE,0,"worker",0)
 val chunked = walkFixture(); val smooth = walkFixture()
 chunked.human.wantDir=RIGHT; smooth.human.wantDir=RIGHT
 listOf(.05f,.05f,.025f).forEach(chunked::update)
 repeat(5) { smooth.update(.025f) }
 check(kotlin.math.abs(chunked.human.x - 48f) < .0001f && kotlin.math.abs(smooth.human.x - 48f) < .0001f)
 check(clip.at(chunked.human.visualT) == 1 && clip.at(smooth.human.visualT) == 1) {
     "Equal walking time must select the same original atlas frame"
 }
 println("PASS equal 125 ms walking selects the same original frame at different cadences")

 val turn=walkFixture()
 turn.human.wantDir=RIGHT; repeat(4){turn.update(.05f)}
 turn.human.wantDir=DOWN; turn.update(.10f)
 check(turn.human.cx==3 && turn.human.cy==2 && turn.human.dir==DOWN && turn.human.visualMoving)
 check(kotlin.math.abs(turn.human.visualT - .05f) < .00001f)
 val stop=walkFixture()
 stop.human.wantDir=RIGHT; repeat(4){stop.update(.05f)}
 stop.human.wantDir=-1; stop.update(.10f)
 check(stop.human.cx==3 && !stop.human.moving && !stop.human.visualMoving)
 check(kotlin.math.abs(stop.human.visualT - .05f) < .00001f)
 val blockedMotion=walkFixture()
 blockedMotion.level.setCell(3,2,Level.WALL); blockedMotion.human.wantDir=RIGHT; blockedMotion.update(.05f)
 check(blockedMotion.human.dir==RIGHT && blockedMotion.human.x==40f && !blockedMotion.human.visualMoving && blockedMotion.human.visualT==.05f)
 println("PASS grid turns, release, and a wall spend only their actual visible phase time")

 fun enemyWalk() = Game(Assets(Level(listOf(obj(63,2,2),obj(69,7,7,1,true),Obj(66,72,72,enemyType=7)))),
     Mode.ADVENTURE,0,"worker",0).also { it.aliens.single().startMove(RIGHT) }
 val enemyA=enemyWalk(); val enemyB=enemyWalk()
 listOf(.05f,.05f,.025f).forEach(enemyA::update); repeat(5){enemyB.update(.025f)}
 val ea=enemyA.aliens.single(); val eb=enemyB.aliens.single()
 check(ea.visualT==.125f && eb.visualT==.125f && kotlin.math.abs(ea.x-eb.x)<.0001f)
 println("PASS creature walking keeps the same clock across different cadences")


 // Shockwave is spawned once per actual explosion, is visual-only and expires.
 val wave=Game(Assets(Level(listOf(obj(63,2,2),obj(69,7,7,1,true)))),Mode.ADVENTURE,0,"worker",0)
 wave.human.invulnerable=20f; wave.human.range=2; wave.placeBomb(wave.human)
 check(wave.effects.none{it.anim.name=="shockwave"})
 wave.bombs.single().timer=0f; wave.update(.01f)
 val e=wave.effects.single{it.anim.name=="shockwave"}
 check(e.x==40f && e.y==40f && e.fps==Game.SHOCKWAVE_FPS && wave.bombs.isEmpty())
 check(e.t==0f) { "New explosion effects must start at frame zero" }
 check(wave.flames.none{it.cx==3&&it.cy==3})
 println("PASS shockwave at bomb center, no diagonal damage")
 val waveCanvas=android.graphics.Canvas()
 wave.draw(waveCanvas,android.graphics.Paint()); check(waveCanvas.spriteCalls.any { it.first=="shockwave" && it.second==android.graphics.PorterDuff.Mode.ADD })
 check(waveCanvas.circles.isEmpty())
 println("PASS v038 additive shockwave without synthetic rim")
 repeat(8){wave.update(.05f)}
 check(wave.effects.none{it.anim.name=="shockwave"} && wave.flames.isNotEmpty())
 println("PASS shockwave expires independently of flame duration")
 val chain=Game(Assets(Level(listOf(obj(63,2,2),obj(69,7,7,1,true)))),Mode.ADVENTURE,0,"worker",0)
 chain.human.invulnerable=20f; chain.human.range=2; chain.human.activeBombs=2
 chain.bombs+=Bomb(2,2,chain.human,2).also{it.timer=0f}
 chain.bombs+=Bomb(3,2,chain.human,2).also{it.timer=1f}
 chain.update(.01f); chain.update(.05f)
 check(chain.effects.filter{it.anim.name=="shockwave"}.map{it.x to it.y}.toSet()==setOf(40f to 40f,56f to 40f))
 check(chain.bombs.isEmpty() && chain.human.activeBombs==0)
 println("PASS independent shockwaves for chain detonations")

 val shielded=Game(Assets(Level(listOf(obj(63,2,2),obj(69,7,7,1,true)))),Mode.ADVENTURE,0,"worker",0)
 shielded.human.invulnerable=30f
 shielded.level.setCell(3,2,Level.WALL)
 val wallSafe=Bomb(4,2,shielded.human,1).also{it.timer=1f}
 shielded.human.activeBombs=2
 shielded.bombs+=listOf(wallSafe,Bomb(2,2,shielded.human,3).also{it.timer=0f})
 shielded.update(FixedArenaClock.STEP_SECONDS)
 check(shielded.bombs.single()===wallSafe && wallSafe.timer==1f-FixedArenaClock.STEP_SECONDS)
 check(shielded.assets.playedSounds.count{it=="bomb_explode2"}==1)
 println("PASS walls block chain ignition without changing the protected fuse")

 val shortFuse=Game(Assets(Level(listOf(obj(63,2,2),obj(69,7,7,1,true)))),Mode.ADVENTURE,0,"worker",0)
 shortFuse.human.invulnerable=30f; shortFuse.human.activeBombs=2
 val nearExpiry=Bomb(3,2,shortFuse.human,1).also { it.timer=2*FixedArenaClock.STEP_SECONDS }
 shortFuse.bombs+=listOf(Bomb(2,2,shortFuse.human,1).also{it.timer=0f},nearExpiry)
 shortFuse.update(FixedArenaClock.STEP_SECONDS)
 check(shortFuse.bombs.single()===nearExpiry && nearExpiry.timer==FixedArenaClock.STEP_SECONDS)
 shortFuse.update(FixedArenaClock.STEP_SECONDS)
 check(shortFuse.bombs.isEmpty() && shortFuse.assets.playedSounds.count{it=="bomb_explode2"}==2)
 println("PASS a naturally shorter fuse is never extended by chain ignition")

 // The original ARM detonation selects slot 4, not a random sample.
 for(seed in 0..63) {
   val soundAssets=Assets(Level(listOf(obj(63,2,2),obj(69,7,7,1,true))))
   val soundGame=Game(soundAssets,Mode.ADVENTURE,0,"worker",0,rnd=kotlin.random.Random(seed))
   soundGame.human.invulnerable=20f
   soundGame.placeBomb(soundGame.human)
   soundGame.bombs.single().timer=0f; soundGame.update(.01f)
   check(soundAssets.playedSounds.filter{it.startsWith("bomb_explode")}==listOf("bomb_explode2"))
 }
 println("PASS all 64 seeded detonations use original sample slot 4")
 check(chain.assets.playedSounds.filter{it.startsWith("bomb_explode")}==listOf("bomb_explode2","bomb_explode2"))
 check(chain.assets.playedPriorities.count { it == ("bomb_explode2" to 5) }==2)
 println("PASS chain detonations use same original sample exactly once per bomb")

 // ARM positional volume: separately quantized axes, symmetric, cut off at step 22.
 fun vol(dx:Float,dy:Float)=Original.positionalVolume(dx,dy,0f,0f)
 check(vol(0f,0f)==1f && vol(7.99f,7.99f)==1f && vol(8f,0f)==61f/64)
 check(vol(16f,0f)==58f/64 && vol(16f,16f)==52f/64 && vol(-16f,-16f)==52f/64)
 println("PASS positional gain follows ARM quantization and symmetry")

 val started = mutableListOf<Triple<Int,Float,Int>>()
 val stopped = mutableListOf<Int>()
 var closed = 0
 var silenced = 0
 var stream = 100
 var clock = 0L
 val sfx = ForegroundSoundEffects({ id, gain, priority ->
     started += Triple(id,gain,priority)
     if (id == 9) 0 else ++stream
 }, stopped::add, { silenced++ }, { closed++ }, { clock })
 sfx.play(1,1f,1)
 check(started.isEmpty())
 sfx.setForeground(true)
 sfx.play(1,.5f,5); sfx.play(2,2f,3); sfx.play(3,1f,3)
 sfx.play(9,1f,5); sfx.play(0,1f,1); sfx.play(1,Float.NaN,1); sfx.play(3,1f,0)
 check(started == listOf(Triple(1,.5f,5),Triple(2,1f,3),Triple(3,1f,3),Triple(9,1f,5)))
 sfx.setForeground(false)
 check(stopped == listOf(101,102,103) && silenced == 1)
 sfx.play(2,1f,3); sfx.setForeground(false); sfx.setForeground(true)
 check(started.size == 4 && stopped.size == 3)
 sfx.play(4,1f,1)
 clock = 10_000L
 sfx.play(5,1f,3)
 sfx.release(); sfx.release()
 sfx.setForeground(true); sfx.play(4,1f,1)
 check(started.last() == Triple(5,1f,3) && started.size == 6 && stopped.last() == 105
     && 104 !in stopped && closed == 1 && silenced == 2)
 println("PASS priority forwarding and background stops include older non-evicted one-shots")
 val priorities=mapOf("bomb_place" to 3,"bonus" to 3,"door_open" to 4,"worker_death" to 4,
     "girl_death" to 4,"fatman_death" to 4,"skater_death" to 4,"bomb_explode2" to 5,"key_collect" to 5)
 check(priorities.all { (name, value) -> SoundCuePriority.forEffect(name) == value })
 check(SoundCuePriority.forEffect("menu_move")==1 && SoundCuePriority.forEffect("hero_respawn")==1)
 println("PASS ARM-evidenced gameplay priorities; unverified effects retain the baseline")

 val focus = MusicFocus()
 var denied = -1L
 check(!focus.acquire { denied=it; false })
 check(focus.receive(denied,MusicFocus.Signal.GAIN)==MusicFocus.Action.NONE && !focus.granted)
 var owner = -1L
 check(focus.acquire { owner=it; true } && focus.granted)
 check(focus.receive(owner,MusicFocus.Signal.TEMPORARY_LOSS)==MusicFocus.Action.PAUSE && !focus.granted)
 check(!focus.acquire { error("A temporary loss must wait for the same request") })
 check(focus.receive(owner,MusicFocus.Signal.TEMPORARY_LOSS)==MusicFocus.Action.NONE)
 check(focus.receive(owner,MusicFocus.Signal.GAIN)==MusicFocus.Action.RESUME && focus.granted)
 check(focus.receive(owner,MusicFocus.Signal.GAIN)==MusicFocus.Action.NONE)
 check(focus.receive(owner,MusicFocus.Signal.PERMANENT_LOSS)==MusicFocus.Action.STOP && !focus.granted)
 check(focus.receive(owner,MusicFocus.Signal.GAIN)==MusicFocus.Action.NONE)
 println("PASS music focus blocks denied playback, pauses transient loss, and ignores gain after permanent loss")
 var background = -1L
 check(focus.acquire { background=it; true })
 focus.receive(background,MusicFocus.Signal.TEMPORARY_LOSS)
 focus.clear()
 var resumed = -1L
 check(focus.acquire { resumed=it; true } && resumed!=background)
 check(focus.receive(background,MusicFocus.Signal.PERMANENT_LOSS)==MusicFocus.Action.NONE && focus.granted)
 check(focus.receive(resumed,MusicFocus.Signal.TEMPORARY_LOSS)==MusicFocus.Action.PAUSE)
 focus.clear()
 check(focus.receive(resumed,MusicFocus.Signal.GAIN)==MusicFocus.Action.NONE && !focus.granted)
 println("PASS pause and release invalidate stale Android focus callbacks")

 val pendingResult = ResultMusicCue()
 var resultOwner = 0L
 check(focus.acquire {resultOwner=it;true})
 check(focus.receive(resultOwner,MusicFocus.Signal.TEMPORARY_LOSS)==MusicFocus.Action.PAUSE && focus.temporarilyInterrupted)
 pendingResult.enqueue("vittoria")
 check(pendingResult.consume(focus.granted,focus.temporarilyInterrupted)==null)
 check(focus.receive(resultOwner,MusicFocus.Signal.GAIN)==MusicFocus.Action.RESUME && !focus.temporarilyInterrupted)
 check(pendingResult.consume(focus.granted,focus.temporarilyInterrupted)=="vittoria")
 check(pendingResult.consume(focus.granted,focus.temporarilyInterrupted)==null)
 pendingResult.enqueue("sconfitta")
 check(focus.receive(resultOwner,MusicFocus.Signal.TEMPORARY_LOSS)==MusicFocus.Action.PAUSE)
 check(pendingResult.consume(focus.granted,focus.temporarilyInterrupted)==null)
 pendingResult.clear()
 check(focus.receive(resultOwner,MusicFocus.Signal.GAIN)==MusicFocus.Action.RESUME)
 check(pendingResult.consume(focus.granted,focus.temporarilyInterrupted)==null)
 focus.clear()
 pendingResult.enqueue("vittoria")
 check(!focus.acquire { false } && !focus.temporarilyInterrupted)
 check(pendingResult.consume(focus.granted,focus.temporarilyInterrupted)==null)
 check(focus.acquire { true })
 check(pendingResult.consume(focus.granted,focus.temporarilyInterrupted)==null)
 focus.clear()
 println("PASS a result cue waits for returning Android audio focus once and never replays after cancellation or denial")



 check(vol(168f,0f)==1f/64 && vol(175.99f,0f)==1f/64 && vol(176f,0f)==0f)
 check(vol(88f,88f)==0f && vol(80f,88f)==1f/64)
 println("PASS original distance cutoff including diagonal axis sum")
 check(chain.assets.playedVolumes.filter{it.first=="bomb_explode2"}.map{it.second}==listOf(1f,58f/64))
 println("PASS chain explosions use independent spatial volumes")
 val spatial=Game(Assets(Level(listOf(obj(63,2,2),obj(69,7,7,1,true)),gridW=25,gridH=25)),Mode.ADVENTURE,0,"worker",0)
 spatial.human.invulnerable=20f
 spatial.human.activeBombs=2
 spatial.bombs+=Bomb(7,2,spatial.human,1).also{it.timer=0f}
 spatial.bombs+=Bomb(14,2,spatial.human,1).also{it.timer=0f}
 spatial.update(.01f)
 check(spatial.assets.playedVolumes.filter{it.first=="bomb_explode2"}.map{it.second}==listOf(34f/64))
 check(spatial.bombs.isEmpty() && spatial.human.activeBombs==0)
 println("PASS distant silent bomb still detonates and applies gameplay")
 val spatialCpu=Game(Assets(Level(listOf(obj(63,2,2),obj(63,6,2)))),Mode.BATTLE,0,"worker",0,MatchOptions(cpus=1),kotlin.random.Random(16))
 val cpu=spatialCpu.fighters[1]
 spatialCpu.placeBomb(cpu)
 check(spatialCpu.assets.playedVolumes.last()==("bomb_place" to 40f/64))
 check(spatialCpu.assets.playedPriorities.last()==("bomb_place" to 3))
 spatialCpu.bonuses+=Bonus(cpu.cx,cpu.cy,"speed").also{it.hidden=0f}
 cpu.thinkT=10f; spatialCpu.update(.01f)
 check(spatialCpu.assets.playedVolumes.any{it.first=="bonus" && it.second==40f/64})
 println("PASS enemy bomb placement and bonus pickup are audible with distance gain")
 spatialCpu.human.alive=false
 check(spatialCpu.cameraTarget()===cpu)
 spatialCpu.bombs.single().timer=0f; cpu.invulnerable=20f; spatialCpu.update(.01f)
 check(spatialCpu.assets.playedVolumes.last{it.first=="bomb_explode2"}.second==1f)
 println("PASS spectator listens from the viewed fighter")

 // Deathmatch v0.24: respawn and frag scoreboard, distinct from arcade points.
 fun dm(goal:Int=10, time:Int=180, cpus:Int=1):Game {
   val game=Game(Assets(Level(listOf(obj(63,2,2),obj(63,4,2),obj(63,6,6),obj(63,2,6)))),Mode.BATTLE,0,"worker",0,MatchOptions(cpus=cpus,scoreLimit=goal,timeLimit=time),kotlin.random.Random(17))
   game.fighters.forEach { it.thinkT=1000f; it.invulnerable=0f }
   return game
 }
 fun detonate(g:Game, owner:Fighter, x:Int, y:Int, range:Int=1) {
   owner.activeBombs++; g.bombs+=Bomb(x,y,owner,range).also{it.timer=0f}; g.update(.01f)
 }
 fun tick(g:Game,n:Int=48) { repeat(n) { g.update(.05f) } }
 val frag=dm(); val victim=frag.fighters[1]; frag.human.invulnerable=100f
 check(frag.fighters.all { it.deathmatchScore==0 })
 detonate(frag,frag.human,3,2)
 check(!victim.alive && victim.deaths==1 && victim.deathmatchScore== -1 && frag.human.kills==1 && frag.human.deathmatchScore==1)
 check(frag.roundWinner== -1 && !frag.finished)
 tick(frag); check(victim.alive && !victim.out && victim.deathmatchScore== -1 && victim.invulnerable>0)
 println("PASS deathmatch opponent kill scores +1/-1 and respawns without ending match")
 // Another death after respawn, and no repeated deduction while in flames.
 victim.invulnerable=0f; victim.thinkT=1000f
 detonate(frag,frag.human,victim.cx,victim.cy)
 tick(frag); check(victim.alive && victim.deaths==2 && victim.deathmatchScore== -2 && frag.human.kills==2)
 println("PASS repeated deaths below zero and no duplicate penalty during death animation")
 val suicide=dm(); val sh=suicide.human
 detonate(suicide,sh,sh.cx,sh.cy)
 check(!sh.alive && sh.deaths==1 && sh.kills==0 && sh.deathmatchScore== -1)
 check(suicide.cameraTarget()===sh); tick(suicide)
 check(sh.alive && suicide.cameraTarget()===sh && sh.deathmatchScore== -1)
 println("PASS suicide penalized once, spectator camera returns after respawn")
 val blocked=dm(); val bh=blocked.human; detonate(blocked,bh,bh.cx,bh.cy)
 blocked.level.setCell(bh.startX,bh.startY,Level.BRICK); tick(blocked)
 check(bh.alive && (bh.cx!=bh.startX || bh.cy!=bh.startY) && blocked.level.cell(bh.cx,bh.cy)==Level.FREE)
 check(blocked.level.cell(bh.startX,bh.startY)==Level.BRICK)
 println("PASS respawn avoids blocked starting cell without deleting bricks")
 val unavailable=dm(); val uh=unavailable.human; detonate(unavailable,uh,uh.cx,uh.cy)
 for(y in 0 until unavailable.level.gridH) for(x in 0 until unavailable.level.gridW) unavailable.level.setCell(x,y,Level.WALL)
 tick(unavailable); check(!uh.alive && !uh.out && uh.deaths==1)
 unavailable.level.setCell(2,2,Level.FREE); tick(unavailable,2); check(uh.alive && uh.deaths==1)
 println("PASS respawn waits if no safe cell exists")
 val bonusDm=dm(); give(bonusDm,"speed"); check(bonusDm.human.speed==Original.SPEED_BONUS && bonusDm.human.deathmatchScore==0)
 println("PASS collecting bonuses does not count as deathmatch frags")
 val goalDm=dm(goal=1); goalDm.human.invulnerable=100f; detonate(goalDm,goalDm.human,3,2)
 check(goalDm.won && goalDm.roundWinner==0); tick(goalDm); check(goalDm.finished && !goalDm.fighters[1].alive)
 println("PASS score threshold ends match and freezes respawns")
 val locked=dm(goal=1)
 locked.human.remote=true; locked.placeBomb(locked.human)
 val pendingBomb=locked.bombs.single()
 locked.human.kills=1; locked.update(.01f)
 check(locked.roundConcluded && !locked.finished && !locked.acceptsCommands)
 locked.setPaused(true)
 locked.placeBomb(locked.fighters[1]); locked.detonate(locked.human)
 check(!locked.paused && locked.bombs.single()===pendingBomb && pendingBomb.timer==Float.POSITIVE_INFINITY)
 tick(locked,60)
 check(locked.finished && locked.roundWinner==0)
 println("PASS result countdown cannot be stopped by pause, placement or remote detonation")

 val timed=dm(time=1); timed.human.kills=2; timed.fighters[1].kills=4; timed.fighters[1].deaths=1; timed.fighters[1].alive=false; timed.fighters[1].dyingT=0f
 timed.time=.99f; timed.update(.02f); check(timed.roundWinner==1 && !timed.won && timed.timeLeft==0f)
 tick(timed); check(timed.finished)
 println("PASS timeout awards highest net score even to a dead fighter")
 val tie=dm(time=1); tie.time=.99f; tie.update(.02f); check(tie.roundWinner== -1 && tie.resultText=="PAREGGIO"); tick(tie); check(tie.finished)
 println("PASS tied scores end in draw at timeout")
 val chainDm=dm(cpus=2); val a1=chainDm.fighters[1]; val a2=chainDm.fighters[2]; chainDm.human.invulnerable=100f; a1.invulnerable=100f
 // Bomb of fighter 1 triggers a bomb of the human at the third fighter's cell.
 a1.activeBombs++; chainDm.bombs+=Bomb(a2.cx-1,a2.cy,a1,1).also{it.timer=0f}
 chainDm.human.activeBombs++; chainDm.bombs+=Bomb(a2.cx,a2.cy,chainDm.human,2).also{it.timer=1f}
 // Victim in the secondary blast only.
 a2.cx++; a2.tx=a2.cx; a2.x=a2.cx*16+8f
 chainDm.update(.01f); chainDm.update(.06f)
 check(a2.deaths==1 && chainDm.human.kills==1 && a1.kills==0)
 println("PASS chain kill credited to owner of lethal bomb")
 val negative=dm(time=1); negative.human.deaths=2; negative.fighters[1].deaths=3; negative.time=.99f; negative.update(.02f)
 check(negative.roundWinner==0 && negative.won)
 println("PASS highest negative score can win at timeout")
 val mutual=dm(); val mh=mutual.human; val mb=mutual.fighters[1]
 mutual.flames+=Flame(mh.cx,mh.cy,"flame_center",mb)
 mutual.flames+=Flame(mb.cx,mb.cy,"flame_center",mh)
 mutual.update(.01f); check(mutual.fighters.all{it.kills==1&&it.deaths==1&&it.deathmatchScore==0&&!it.alive})
 tick(mutual); check(mutual.fighters.all{it.alive} && !mutual.finished)
 println("PASS mutual kills count for both, all-dead arena does not end match")

 val arcadeDeath=Game(Assets(Level(listOf(obj(63,2,2),obj(69,7,7,1,true)))),Mode.ADVENTURE,0,"worker",0)
 arcadeDeath.human.invulnerable=0f; detonate(arcadeDeath,arcadeDeath.human,2,2); check(arcadeDeath.human.lives==4 && arcadeDeath.human.deaths==0)
 tick(arcadeDeath); check(arcadeDeath.human.alive && arcadeDeath.human.lives==4)
 println("PASS adventure still loses a life and respawns using its own life counter")

 // Move away from the start before dying so the respawn changes screen coordinates.
 for (g in listOf(
     Game(Assets(Level(listOf(obj(63,2,2),obj(69,7,7,1,true)))),Mode.ADVENTURE,0,"worker",0),
     dm(),
 )) {
     val hero = g.human
     hero.invulnerable = 0f
     hero.wantDir = DOWN
     g.update(.25f)
     check(hero.cx == 2 && hero.cy == 3 && hero.visualMoving)
     hero.wantDir = -1
     detonate(g,hero,2,3)
     check(!hero.alive)
     g.flames.clear()
     repeat(240) { if (!hero.alive) g.update(1f/32) }
     check(hero.alive && hero.cx == hero.startX && hero.cy == hero.startY)
     check(!hero.moving && !hero.visualMoving && hero.visualT == 0f) {
         "Respawn relocation must not select the walking animation in ${g.mode}"
     }
     check(g.effects.single { it.anim.name == "respawn" }.t == 0f)
     hero.wantDir = DOWN
     g.update(1f/32)
     check(hero.moving && hero.visualMoving)
 }
 println("PASS Arcade and Deathmatch respawns start idle away from the death location")

 val flagGame=Game(Assets(Level(listOf(obj(63,2,2),obj(63,6,6),obj(64,2,1,id=0),obj(64,6,7,id=1)))),Mode.BATTLE,0,"worker",0,MatchOptions(ctf=true,cpus=1,winsNeeded=3,scoreLimit=1))
 flagGame.human.invulnerable=0f; flagGame.fighters[1].thinkT=100f; detonate(flagGame,flagGame.human,2,2)
 check(flagGame.ctf && !flagGame.deathmatch && flagGame.human.deaths==0); tick(flagGame,60); check(flagGame.human.alive && !flagGame.finished)
 flagGame.captures[0]=1; flagGame.update(.01f); tick(flagGame,60); check(flagGame.finished && flagGame.won)
 println("PASS CTF respawn and capture-based victory unaffected")

 // v0.25: ricrescita e drop indipendenti.
 check(Original.REGROW_TICKS.contentEquals(intArrayOf(900,1800,2700)) && Original.REGROW_RANDOM==1024)
 check(Original.REGROW_BLINK==90 && Original.TICKS_PER_SECOND==32f)
 println("PASS original regrowth settings and timing constants")
 check(!Original.regrowBlinkVisible(90.1f) && Original.regrowBlinkVisible(90f))
 check(Original.regrowBlinkVisible(88f) && !Original.regrowBlinkVisible(80f))
 check(Original.regrowBlinkVisible(8f) && !Original.regrowBlinkVisible(7f) && !Original.regrowBlinkVisible(0f))
 println("PASS blink warning lasts 90 ticks and alternates every 8 ticks")
 fun countdown(g:Game) = g.javaClass.getDeclaredField("regrow").apply{isAccessible=true}.get(g) as FloatArray
 for(setting in 0..2) {
   val g=Game(Assets(Level(listOf(obj(63,2,2),obj(63,6,6)),bonusChance=59)),Mode.BATTLE,0,"worker",0,
     MatchOptions(cpus=1,timeLimit=0,regrowLevel=setting,scoreLimit=0),kotlin.random.Random(100),kotlin.random.Random(200))
   g.fighters[1].thinkT=10000f; g.human.invulnerable=10000f; g.level.setCell(4,2,Level.BRICK)
   detonate(g,g.human,3,2)
   val idx=2*g.level.gridW+4; val left=countdown(g)[idx]
   check(left>=Original.REGROW_TICKS[setting] && left<Original.REGROW_TICKS[setting]+1024)
   check(g.level.cell(4,2)==Level.FREE && !g.brickVisibleAt(4,2))
   g.flames.clear(); g.bonuses.clear(); countdown(g)[idx]=.1f; g.update(.01f)
   check(g.level.cell(4,2)==Level.BRICK && countdown(g)[idx]==0f && g.brickVisibleAt(4,2))
 }
 println("PASS actual destruction schedules random regrowth for all three settings")
 val blink=dm(); val bx=blink.human.cx; val by=blink.human.cy; val bi=by*blink.level.gridW+bx
 countdown(blink)[bi]=90f; blink.level.drawnBricks.clear(); blink.draw(android.graphics.Canvas(),android.graphics.Paint())
 check((bx to by) in blink.level.drawnBricks && blink.level.cell(bx,by)==Level.FREE && blink.brickVisibleAt(bx,by))
 countdown(blink)[bi]=80f; blink.level.drawnBricks.clear(); blink.draw(android.graphics.Canvas(),android.graphics.Paint())
 check((bx to by) !in blink.level.drawnBricks && !blink.brickVisibleAt(bx,by))
 countdown(blink)[bi]=.1f; blink.update(.01f); check(blink.level.cell(bx,by)==Level.FREE && countdown(blink)[bi]>0)
 println("PASS actual rendering blinks even when occupied; collision waits until free")
 val hot=dm(); val hi=4*hot.level.gridW+4; countdown(hot)[hi]=.1f; hot.flames+=Flame(4,4,"flame_center")
 hot.update(.01f); check(hot.level.cell(4,4)==Level.FREE && countdown(hot)[hi]>0)
 hot.flames.clear(); countdown(hot)[hi]=.1f; hot.update(.01f); check(hot.level.cell(4,4)==Level.BRICK)
 println("PASS regrowth waits for active flame and then returns")
 val loot=Game(Assets(Level(listOf(obj(63,2,2),obj(63,6,6)),bonusChance=59)),Mode.BATTLE,0,"worker",0,
   MatchOptions(cpus=1,timeLimit=0,scoreLimit=0),kotlin.random.Random(5),kotlin.random.Random(6789))
 loot.human.invulnerable=10000f; loot.fighters[1].thinkT=10000f; loot.fighters[1].invulnerable=10000f
 val dropCells=listOf(3 to 4,4 to 4,5 to 4,6 to 4); val hits=IntArray(dropCells.size)
 repeat(1000) {
   for((i,cell) in dropCells.withIndex()) {
     val (x,y)=cell; loot.level.setCell(x,y,Level.BRICK)
     detonate(loot,loot.human,x,y-1)
     if(loot.bonuses.any{it.cx==x&&it.cy==y}) hits[i]++
     loot.bonuses.clear(); loot.flames.clear(); loot.effects.clear()
     countdown(loot)[y*loot.level.gridW+x]=.1f; loot.update(.01f)
     check(loot.level.cell(x,y)==Level.BRICK)
     loot.level.setCell(x,y,Level.FREE)
   }
 }
 check(hits.all{it in 25..95} && hits.sum() in 180..285) { hits.joinToString() }
 println("PASS 4000 actual brick destructions give fresh drops at all four coordinates: ${hits.joinToString()}")

 // v0.26 Domination: real station objects, independent timers and objective scoring.
 fun dom(goal:Int=Original.DOMINATION_LIMIT,time:Int=0):Game {
   val game=Game(Assets(Level(listOf(obj(63,2,2),obj(63,6,6),obj(71,3,2),obj(71,4,2)))),Mode.BATTLE,0,"worker",0,
     MatchOptions(cpus=1,timeLimit=time,scoreLimit=1,domination=true,dominationLimit=goal),kotlin.random.Random(17))
   game.fighters.forEach { it.thinkT=10000f; it.invulnerable=10000f }
   return game
 }
 fun moveTo(f:Fighter,x:Int,y:Int) { f.cx=x; f.cy=y; f.tx=x; f.ty=y; f.x=x*16+8f; f.y=y*16+8f; f.moving=false; f.wantDir=-1 }
 fun elapsed(g:Game,n:Int) { repeat(n) { g.update(.05f) } }
 val neutral=dom(); check(neutral.domination&&!neutral.deathmatch&&!neutral.ctf && neutral.spinners.size==2 && neutral.spinners.all{it.owner==null})
 elapsed(neutral,100); check(neutral.fighters.all{it.dominationScore==0}); println("PASS neutral stations yield no points")
 val conq=dom(); val h=conq.human; val bot=conq.fighters[1]; val s0=conq.spinners[0]; val stationTwo=conq.spinners[1]
 h.wantDir=RIGHT; elapsed(conq,6); h.wantDir=-1; check(s0.owner===h && h.dominationScore==0)
 moveTo(h,2,2); elapsed(conq,4); check(h.dominationScore==1); println("PASS walking over station captures it and earns points after leaving")
 moveTo(h,4,2); conq.update(.05f); check(stationTwo.owner===h); moveTo(h,2,2); val before=h.dominationScore
 elapsed(conq,10); check(h.dominationScore==before+2); println("PASS multiple owned stations generate points on shared pulse")
 moveTo(bot,3,2); conq.update(.05f); check(s0.owner===bot && bot.dominationScore==0)
 moveTo(bot,6,6); val before2=h.dominationScore; elapsed(conq,10); check(bot.dominationScore==1 && h.dominationScore==before2+1)
 println("PASS enemy capture changes owner without resetting shared clock")
 moveTo(h,3,2); moveTo(bot,3,2); conq.update(.05f); check(s0.owner===bot)
 moveTo(bot,6,6); conq.update(.05f); check(s0.owner===h); println("PASS contested station is stable until sole occupant remains")
 val resp=dom(); moveTo(resp.human,3,2); resp.update(.01f); resp.human.invulnerable=0f
 detonate(resp,resp.human,3,2); check(!resp.human.alive && resp.spinners[0].owner===resp.human && resp.human.dominationScore==0)
 elapsed(resp,44); check(resp.human.alive && resp.human.dominationScore>=4 && !resp.finished)
 println("PASS domination respawns with ownership and points retained")
 val goal=dom(goal=1); moveTo(goal.human,3,2); goal.update(.01f); moveTo(goal.human,2,2); elapsed(goal,40)
 check(goal.roundWinner==0 && goal.won); elapsed(goal,100); check(goal.finished && goal.human.dominationScore==1)
 println("PASS reaching domination target freezes scoring and awards victory")
 val timeout=dom(time=1); timeout.fighters[1].dominationScore=2; elapsed(timeout,60); check(timeout.finished && timeout.roundWinner==1)
 println("PASS optional time limit chooses highest domination score")
 val domTie=dom(goal=1); moveTo(domTie.human,3,2); moveTo(domTie.fighters[1],4,2); domTie.update(.01f); elapsed(domTie,40); elapsed(domTie,40)
 check(domTie.finished && domTie.roundWinner==-1 && domTie.fighters.all{it.dominationScore==1}); println("PASS simultaneous score limit tie is deterministic")
 val ai=dom(); ai.fighters[1].thinkT=0f; ai.fighters[1].invulnerable=1000f
 elapsed(ai,200); check(ai.spinners.any{it.owner===ai.fighters[1]}); println("PASS bot actively seeks and captures station")
 val regStation=dom(); val si=2*regStation.level.gridW+3; countdown(regStation)[si]=.1f; regStation.update(.01f)
 check(regStation.level.cell(3,2)==Level.FREE && countdown(regStation)[si]>0); println("PASS station cannot be obstructed by regrowth")
 val separate=dom(); separate.human.kills=100; separate.human.score=100; separate.update(.01f)
 check(!separate.finished && separate.human.dominationScore==0 && separate.battleScore(separate.human)==0)
 println("PASS kills and adventure bonus score do not affect domination")

 check(Original.DOMINATION_LIMIT==1000 && Game.DOMINATION_POINT_SECONDS==.5f && MatchOptions().dominationLimit==1000)
 println("PASS original domination constants")
 val phase=dom(); phase.update(.45f); moveTo(phase.human,3,2); phase.update(.025f)
 check(phase.human.dominationScore==0); phase.update(.025f); check(phase.human.dominationScore==1)
 println("PASS capture just before global pulse earns point without new delay")
 val thousand=dom(); thousand.human.dominationScore=999; moveTo(thousand.human,3,2); elapsed(thousand,9)
 check(thousand.human.dominationScore==999 && thousand.roundWinner==-1); elapsed(thousand,1)
 check(thousand.human.dominationScore==1000 && thousand.won); elapsed(thousand,40); check(thousand.finished)
 println("PASS original 1000 point goal")
 val paused=dom(time=60); moveTo(paused.human,3,2); paused.update(.25f); paused.placeBomb(paused.human)
 val bomb=paused.bombs.single(); val timer=bomb.timer; val gameTime=paused.time; val timeLeft=paused.timeLeft
 val botClock=paused.fighters[1].thinkT; val stationAge=paused.spinners[0].t
 val pauseReg=2*paused.level.gridW+5; countdown(paused)[pauseReg]=100f
 paused.human.wantDir=RIGHT; paused.human.wantBomb=true; paused.setPaused(true)
 check(paused.paused && paused.human.wantDir==-1 && !paused.human.wantBomb)
 repeat(200) { paused.update(.05f) }
 check(paused.time==gameTime && paused.timeLeft==timeLeft && paused.bombs.single()===bomb && bomb.timer==timer && paused.fighters[1].thinkT==botClock && paused.spinners[0].t==stationAge && countdown(paused)[pauseReg]==100f && paused.human.dominationScore==0)
 val cancelled = dom(time=60)
 val cancelledHuman = cancelled.human
 cancelledHuman.remote = true
 cancelledHuman.maxBombs = 2
 cancelled.placeBomb(cancelledHuman)
 val liveRemote = cancelled.bombs.single()
 cancelledHuman.wantDir = RIGHT
 cancelledHuman.wantBomb = true
 cancelledHuman.wantDetonate = true
 cancelled.cancelHumanInput()
 cancelled.update(FixedArenaClock.STEP_SECONDS)
 check(cancelled.bombs.single() === liveRemote && liveRemote.timer == Float.POSITIVE_INFINITY)
 check(cancelledHuman.activeBombs == 1 && !cancelledHuman.moving && cancelledHuman.wantDir < 0)
 check(!cancelledHuman.wantBomb && !cancelledHuman.wantDetonate)
 cancelledHuman.wantDetonate = true
 cancelled.update(FixedArenaClock.STEP_SECONDS)
 check(cancelled.bombs.isEmpty() && cancelledHuman.activeBombs == 0)
 println("PASS cancelled touch drops queued placement and detonation, but the next valid action still works")
 println("PASS pause freezes bombs, match clock, CPU, stations, regrowth and clears controls")
 paused.setPaused(false); paused.update(.25f); check(!paused.paused && paused.human.dominationScore==1 && paused.bombs.single().timer<timer && paused.timeLeft<timeLeft)
 println("PASS resume continues same match and original scoring phase")
 val pauseSpec=dom(); pauseSpec.human.alive=false; val pauseWatched=pauseSpec.cameraTarget(); pauseSpec.setPaused(true); check(pauseSpec.cameraTarget()===pauseWatched); repeat(10){pauseSpec.update(.05f)}; check(pauseSpec.cameraTarget()===pauseWatched)
 println("PASS paused spectator camera remains fixed")

 // v0.30 LMS
 fun lms(cpus:Int=3,time:Int=0):Game {
   val game=Game(Assets(Level(listOf(obj(63,2,2),obj(63,4,2),obj(63,6,6),obj(63,2,6)))),Mode.BATTLE,0,"worker",0,
     MatchOptions(cpus=cpus,timeLimit=time,lastManStanding=true),kotlin.random.Random(27))
   game.fighters.forEach{it.thinkT=10000f;it.invulnerable=0f}
   return game
 }
 val survivor=lms(); check(survivor.lastManStanding && !survivor.deathmatch && !survivor.ctf && !survivor.domination && survivor.fighters.all{it.lives==1})
 println("PASS LMS independent mode and one starting life")
 detonate(survivor,survivor.fighters[1],2,2); check(!survivor.human.alive && survivor.human.lives==0 && survivor.cameraTarget()===survivor.human)
 elapsed(survivor,80); check(!survivor.human.alive && survivor.human.out && !survivor.finished)
 println("PASS dead human stays eliminated and spectator continues until round end")
 detonate(survivor,survivor.fighters[2],4,2); survivor.flames.clear()
 detonate(survivor,survivor.fighters[2],2,6); elapsed(survivor,48)
 check(survivor.finished && survivor.roundWinner==2 && !survivor.won)
 println("PASS CPU wins as only surviving player")
 val humanLms=lms(cpus=1); detonate(humanLms,humanLms.human,4,2); elapsed(humanLms,48)
 check(humanLms.finished && humanLms.won && humanLms.roundWinner==0 && humanLms.fighters[1].out)
 println("PASS human wins and eliminated CPU cannot respawn")
 val mutualLms=lms(cpus=1); detonate(mutualLms,mutualLms.human,3,2); elapsed(mutualLms,48)
 check(mutualLms.finished && mutualLms.roundWinner==-1 && !mutualLms.won && mutualLms.fighters.none{it.alive})
 println("PASS simultaneous elimination results in draw")
 val timedLms=lms(cpus=1,time=1); elapsed(timedLms,60); check(timedLms.finished && timedLms.roundWinner==-1 && timedLms.fighters.all{it.alive})
 println("PASS timeout with multiple survivors is draw")
 val cups=RoundSeries(); cups.record(2); repeat(100){cups.record(2)}; check(cups.cupsFor(2)==1 && cups.champion(3)==null)
 check(cups.advance(3)==RoundSeries.Continuation.NEXT_ROUND)
 check(cups.advance(3)==null && !cups.record(99))
 check(cups.record(-1) && cups.cupsFor(2)==1 && cups.round==2)
 check(cups.advance(3)==RoundSeries.Continuation.NEXT_ROUND && cups.record(2))
 check(cups.advance(3)==RoundSeries.Continuation.NEXT_ROUND && cups.record(2))
 check(cups.champion(3)==2 && cups.cupsFor(2)==3 && cups.round==4)
 check(cups.advance(3)==RoundSeries.Continuation.REMATCH)
 check(cups.advance(3)==null && cups.round==1 && cups.champion(1)==null && cups.cupsFor(2)==0)
 println("PASS round trophies persist, count once, skip draws and reset on rematch")
 val teams=Game(Assets(Level(listOf(obj(63,2,2),obj(63,4,2),obj(63,6,6),obj(63,2,6),obj(71,3,2)))),Mode.BATTLE,0,"worker",0,
     MatchOptions(cpus=3,timeLimit=0,domination=true,dominationLimit=10),kotlin.random.Random(15))
 teams.fighters.forEach{it.thinkT=10000f;it.invulnerable=1000f}; check(teams.fighters.all{it.color==if(it.team==0)0 else 4})
 teams.human.dominationScore=5; teams.fighters[2].dominationScore=5; teams.update(.01f); elapsed(teams,40)
 check(teams.finished && teams.won && teams.roundWinner==0)
 println("PASS domination shared colors and cumulative team score goal")

 // v0.31 - CTF original capture is a round, flags remain where dropped.
 run {
 fun ctfFixture(time:Int=0):Game {
   val g=Game(Assets(Level(listOf(obj(63,2,2),obj(63,6,6),obj(63,2,6),obj(63,6,2),obj(64,2,1,id=0),obj(64,6,7,id=1)))),Mode.BATTLE,0,"worker",0,MatchOptions(ctf=true,cpus=3,timeLimit=time,winsNeeded=5),kotlin.random.Random(31))
   g.fighters.forEach { it.thinkT=10000f; it.invulnerable=10000f }; return g
 }
 val steal=ctfFixture(); val own=steal.bases.first{it.team==0}; val enemy=steal.bases.first{it.team==1}
 moveTo(steal.human,enemy.cx,enemy.cy); steal.update(.01f)
 check(steal.human.carrying===enemy && enemy.carrier===steal.human && !enemy.onGround && steal.captures.sum()==0)
 println("PASS CTF enemy flag picked up without scoring and disappears from ground")
 moveTo(steal.fighters[2],enemy.cx,enemy.cy); steal.update(.01f); check(steal.fighters[2].carrying==null && enemy.carrier===steal.human)
 println("PASS CTF flag cannot be duplicated by teammate")
 moveTo(steal.human,4,4); steal.human.invulnerable=0f; steal.flames+=Flame(4,4,"flame_center",steal.fighters[1]); steal.update(.01f)
 check(!steal.human.alive && steal.human.carrying==null && enemy.onGround && enemy.cx==4 && enemy.cy==4)
 println("PASS CTF carrier drops flag at death cell rather than starting position")
 steal.flames.clear(); moveTo(steal.fighters[2],4,4); steal.update(.01f); check(enemy.carrier===steal.fighters[2]);
 val soundsBeforeDelivery=steal.assets.playedSounds.toList()
 moveTo(steal.fighters[2],own.cx,own.cy); steal.update(.01f)
 check(steal.captures[0]==1 && steal.assets.playedSounds==soundsBeforeDelivery)
 println("PASS CTF delivery starts the verdict without an extra pickup cue")
 elapsed(steal,60)
 check(steal.finished && steal.won && steal.roundWinner==0 && steal.captures[0]==1)
 println("PASS CTF teammate recovers dropped enemy flag and one delivery wins round despite five cups target")
 val both=ctfFixture(); val home=both.bases.first{it.team==0}; val away=both.bases.first{it.team==1}; val foe=both.fighters[1]
 moveTo(both.human,away.cx,away.cy); moveTo(foe,home.cx,home.cy); both.update(.01f)
 check(both.assets.playedVolumes.filter { it.first == "key_collect" } ==
     listOf("key_collect" to 1f, "key_collect" to 1f))
 check(both.assets.playedPriorities.filter { it.first == "key_collect" } == List(2) { "key_collect" to 3 })
 moveTo(both.human,home.cx,home.cy); moveTo(foe,4,3); both.update(.01f)
 check(both.assets.playedSounds.count { it == "key_collect" } == 2)
 println("PASS CTF flag pickup plays once at original default gain for distant and local fighters")
 check(both.captures.sum()==0 && home.carrier===foe && away.carrier===both.human)
 println("PASS CTF returning to old flag position while own flag is carried does not score")
 foe.invulnerable=0f; both.flames+=Flame(4,3,"flame_center",both.human); both.update(.01f); both.flames.clear()
 check(home.onGround && home.cx==4 && home.cy==3); moveTo(both.human,4,3); both.update(.01f); elapsed(both,60)
 check(both.finished && both.won); println("PASS CTF can deliver to own flag at its new dropped position")
 val timeout=ctfFixture(1); elapsed(timeout,60); check(timeout.finished && timeout.roundWinner==-1 && !timeout.won)
 println("PASS CTF no capture at timeout yields no cup")
 val safe=ctfFixture(); safe.human.invulnerable=0f; safe.flames+=Flame(2,2,"flame_center",safe.fighters[1]); safe.update(.01f); safe.flames.clear()
 moveTo(safe.fighters[1],2,2); elapsed(safe,60); check(!safe.human.alive)
 moveTo(safe.fighters[1],3,2); elapsed(safe,2); check(!safe.human.alive && safe.human.reappearT >= 0f); elapsed(safe,13); check(safe.human.alive && safe.human.cellX==2 && safe.human.cellY==2)
 println("PASS CTF waits for original spawn if occupied")
 val timing=ctfFixture(); timing.human.invulnerable=0f; timing.flames+=Flame(2,2,"flame_center",timing.fighters[1]); timing.update(.01f); timing.flames.clear()
 check(timing.human.invulnerable==5f)
 elapsed(timing,24); check(!timing.human.alive)
 elapsed(timing,22); check(!timing.human.alive && timing.human.reappearT >= 0f)
 elapsed(timing,13); check(timing.human.alive && timing.human.invulnerable in 1.9f..2.2f)
 println("PASS CTF protection clock starts at death; separate reappearance phase")
 check((0..23).map { Original.ctfFlagFrame(it/32f) }.toSet()==(0..7).toSet())
 for (d in 0..3) check((0..11).map { Original.ctfFlagFrame(it/32f,d) }.toSet() == (intArrayOf(12,8,4,0)[d]..intArrayOf(15,11,7,3)[d]).toSet())
 println("PASS CTF flag directional scripts and ground animation")
 val delays=ctfFixture(); delays.captures[0]=1; delays.update(.01f); elapsed(delays,55); check(!delays.finished); elapsed(delays,2); check(delays.finished)
 println("PASS CTF capture waits 90 logical ticks at port 32 Hz")
 check(listOf("worker","girl","fatman","skater").map{Original.ctfDeathSeconds(it)*32}.map{it.toInt()}==listOf(69,71,70,33))
 println("PASS CTF per-character death clip lengths")
 val aiChoice=ctfFixture(); val bot=aiChoice.fighters[1]; val flag0=aiChoice.bases.first{it.team==0}; val flag1=aiChoice.bases.first{it.team==1}
 check(aiChoice.ctfTarget(bot)===flag0)
 flag1.carrier=aiChoice.human; aiChoice.human.carrying=flag1
 check(aiChoice.ctfTarget(bot)===flag0)
 bot.carrying=flag0; flag0.carrier=bot
 check(aiChoice.ctfTarget(bot)===flag1)
 println("PASS CTF original target selected by carried flag, not by own flag theft")
 val diagonal=ctfFixture(); val db=diagonal.fighters[1]; moveTo(db,4,4); moveTo(diagonal.human,5,5)
 check(diagonal.ctfNearEnemy(db)); moveTo(diagonal.human,6,4); check(!diagonal.ctfNearEnemy(db))
 moveTo(diagonal.fighters[3],4,5); check(!diagonal.ctfNearEnemy(db))
 println("PASS CTF original enemy proximity includes diagonals and excludes allies")
 moveTo(diagonal.human,5,5); db.thinkT=0f; diagonal.update(.01f)
 check(diagonal.bombs.any{it.owner===db}); println("PASS CTF nearby diagonal enemy triggers bomb before objective movement")
 val localGame=ctfFixture(); val lb=localGame.fighters[1]; moveTo(lb,4,4)
 localGame.bonuses+=Bonus(4,4,"fire").also{it.hidden=0f}
 localGame.bonuses+=Bonus(1,1,"bomb").also{it.hidden=0f}
 localGame.bonuses+=Bonus(0,1,"speed").also{it.hidden=0f}
 localGame.bonuses+=Bonus(2,1,"speed").also{it.hidden=0f}
 check(localGame.ctfLocalBonus(lb)?.let{it.cx==1 && it.cy==1}==true)
 localGame.bonuses[1].hidden=1f; check(localGame.ctfLocalBonus(lb)?.cx==2)
 println("PASS CTF local bonus scan uses original 7x7 row order and skips hidden bonuses")
 val aiFlag=ctfFixture(); val ai=aiFlag.fighters[1]; moveTo(aiFlag.human,1,7); moveTo(aiFlag.fighters[2],1,6); ai.thinkT=0f; elapsed(aiFlag,400)
 check(aiFlag.finished && aiFlag.roundWinner==1); println("PASS CTF bot retrieves flag and returns it for a round victory")
 // Original PRNG reference vectors and cell costs.
 val prng=OriginalRandom(1)
 check(List(5){prng.nextWord().toUInt().toString(16)}==listOf("7ea6","26ccb0e7","e30de494","e88f9b3d","c671df32"))
 println("PASS ARM PRNG reference words")
 for(flags in 0..255) for(mask in 0..255) {
   val expected=if(flags and 1!=0)100 else if(flags and mask!=0)8 else if(flags and 16!=0)10 else 1
   check(OriginalAi.cost(flags,mask)==expected)
 }
 for(flags in 0..255) check(OriginalAi.alternativeCost(flags)==if(flags and 1!=0)100 else if(flags and 2!=0)40 else if(flags and 16!=0)10 else 1)
 println("PASS original primary and alternative cost tables")
 check(OriginalAi.exclusion(90)==0x31 && OriginalAi.exclusion(91)==0x21 && OriginalAi.failed(154)==0)
 for(difficulty in 0..2) check((0..255).count{OriginalAi.resetOnDecision(it,difficulty)}==listOf(192,128,32)[difficulty])
 println("PASS original stall thresholds and reset probabilities")
 val flags=IntArray(49); val blocked=BooleanArray(49)
 val source=3*7+1; val goal=3*7+5
 fun step(start:Int=source,mask:Int=0x31)=OriginalAi.firstStep(7,7,flags,blocked,start,intArrayOf(goal),mask)
 check(step()==RIGHT)
 flags[3*7+3]=16; check(step()==RIGHT)
 check(step(3*7+2) in listOf(UP,DOWN))
 flags[3*7+3]=32; check(step(3*7+2,0x21) in listOf(UP,DOWN))
 // A one-cell corridor can only be planned through after the threshold.
 for(i in flags.indices) { flags[i]=0; blocked[i]=i/7!=3 }
 flags[3*7+3]=16
 check(step(mask=0x31)==-1 && step(mask=0x21)==RIGHT)
 flags[3*7+3]=32; check(step(mask=0x21)==-1)
 println("PASS weighted routes and relaxed predicted-danger mask never allows active flames")
 val brickFlags=IntArray(49); val physical=BooleanArray(49){it/7!=3}
 brickFlags[3*7+3]=2; physical[3*7+3]=true
 check(OriginalAi.firstStep(7,7,brickFlags,physical,source,intArrayOf(goal),0x31)==-1)
 physical[3*7+3]=false
 check(OriginalAi.firstStep(7,7,brickFlags,physical,source,intArrayOf(goal),0x31,alternative=true)==RIGHT)
 println("PASS alternative planning cost can route via destructible cell without changing collision grid")
 val barrier=Game(Assets(Level(listOf(obj(63,6,6),obj(63,3,4),obj(64,6,4,id=0),obj(64,2,7,id=1)))),Mode.BATTLE,0,"worker",0,MatchOptions(ctf=true,cpus=1,timeLimit=0),kotlin.random.Random(49))
 val breaker=barrier.fighters[1]; moveTo(breaker,3,4); moveTo(barrier.human,6,6)
 for(y in 1..7) barrier.level.setCell(4,y,Level.WALL)
 barrier.level.setCell(4,4,Level.BRICK)
 barrier.update(.01f)
 check(barrier.bombs.any{it.owner===breaker && it.cx==3 && it.cy==4} && barrier.level.cell(4,4)==Level.BRICK && !barrier.walkable(4,4))
 println("PASS CTF bot plans through brick, places bomb and does not walk through it")
 val stalled=dm(); val stuck=stalled.fighters[1]
 for(d in 0..3) stalled.level.setCell(stuck.cx+DX[d],stuck.cy+DY[d],Level.WALL)
 repeat(91){stuck.thinkT=0f;stalled.update(.01f)}; check(stuck.aiStall==91)
 repeat(64){stuck.thinkT=0f;stalled.update(.01f)}; check(stuck.aiStall==0)
 println("PASS live AI controller accumulates failed decisions and resets at 155")
 val oldFlame=dm(); val of=Flame(2,2,"flame_center",oldFlame.fighters[1]); of.t=Original.FLAME_DAMAGE_SECONDS
 oldFlame.flames+=of; oldFlame.update(.01f)
 check(oldFlame.human.alive && oldFlame.flames.contains(of) && !of.damaging)
 println("PASS visual flame tail cannot kill")
 val newFlame=dm(); newFlame.flames+=Flame(2,2,"flame_center",newFlame.fighters[1]); newFlame.update(.01f)
 check(!newFlame.human.alive && newFlame.human.deaths==1)
 println("PASS active flame still inflicts damage")
 val boundary=Flame(2,2,"flame_center"); boundary.t=9f/32f; check(boundary.damaging); boundary.t=10f/32f; check(!boundary.damaging)
 println("PASS flame damage boundary at ten original ticks")
 val deathCam=lms(); val dc=deathCam.human
 detonate(deathCam,deathCam.fighters[1],dc.cx,dc.cy); check(deathCam.cameraTarget()===dc)
 elapsed(deathCam,20); check(deathCam.cameraTarget()===dc)
 elapsed(deathCam,30); val next=deathCam.cameraTarget(); check(next!==dc && next.alive)
 detonate(deathCam,deathCam.fighters.first{it!==next && it.alive},next.cx,next.cy)
 check(!next.alive && deathCam.cameraTarget()===next)
 elapsed(deathCam,48); check(deathCam.cameraTarget()!==next)
 println("PASS spectator waits for both human and followed opponent death clips")

 // v0.37: station objects are instantiated only in Domination, even on reused maps.
 fun sharedMap()=Level(listOf(obj(63,2,2),obj(63,6,6),obj(71,4,4),obj(64,2,1,id=0),obj(64,6,7,id=1)))
 for (opts in listOf(MatchOptions(cpus=1),MatchOptions(cpus=1,ctf=true),MatchOptions(cpus=1,lastManStanding=true))) {
     val other=Game(Assets(sharedMap()),Mode.BATTLE,0,"worker",0,opts)
     check(other.spinners.isEmpty() && other.level.cell(4,4)==Level.FREE)
 }
 check(Game(Assets(sharedMap()),Mode.ADVENTURE,0,"worker",0).spinners.isEmpty())
 check(Game(Assets(sharedMap()),Mode.BATTLE,0,"worker",0,MatchOptions(cpus=1,domination=true)).spinners.size==1)
 println("PASS domination station objects excluded in every other mode")

 // v0.36: player slots rather than facing determine direction bias.
 check((0..3).map { OriginalAi.penaltyDirection(it) } == listOf(UP,DOWN,LEFT,RIGHT))
 check(OriginalAi.escapeExclusion(OriginalAi.NORMAL_ACTOR_MASK)==0x27)
 check(OriginalAi.cost(OriginalAi.BRICK,OriginalAi.NORMAL_ACTOR_MASK)==8)
 check(OriginalAi.cost(OriginalAi.BRICK,0)==1)
 println("PASS normal actor mask, bomb bit and player slot bias")
 val ef=IntArray(49){ OriginalAi.SOLID }
 for (x in 1..5) ef[3*7+x]=if(x==1||x==5)0 else OriginalAi.PREDICTED
 val es=3*7+3
 check(OriginalAi.escapeStep(7,7,ef,es,2,2,4){_,_,_->true}==RIGHT)
 check(OriginalAi.escapeStep(7,7,ef,es,2,3,4){_,_,_->true}==LEFT)
 ef[3*7+4]=OriginalAi.BOMB or OriginalAi.PREDICTED
 check(OriginalAi.escapeStep(7,7,ef,es,2,2,4){_,_,_->true}==LEFT)
 check(OriginalAi.escapeStep(7,7,ef,es,2,2,4){_,_,steps->steps<2}==-1)
 println("PASS weighted escape avoids bomb cells and honors player bias and deadline")
 val session=OriginalRandom(0)
 val deathReset=Game(Assets(Level(listOf(obj(63,2,2),obj(63,6,6)))),Mode.BATTLE,0,"worker",0,MatchOptions(cpus=1,difficulty=0),aiSessionRandom=session)
 val deadBot=deathReset.fighters[1]; deadBot.thinkT=100f; deadBot.aiStall=100
 val expectedSession=OriginalRandom(0); val reset=OriginalAi.resetOnDecision(expectedSession.nextByte(),0)
 deathReset.flames+=Flame(deadBot.cx,deadBot.cy,"flame_center",deathReset.human)
 deathReset.update(.01f)
 check(!deadBot.alive && session.state==expectedSession.state && deadBot.aiStall==(if(reset)0 else 100))
 println("PASS death callback consumes original PRNG byte and applies difficulty reset")

 // v0.39: original bonus records and their interactions.
 fun powerGame()=Game(Assets(Level(listOf(obj(63,2,2),obj(69,7,7,1,true)),gridW=11,gridH=11)),Mode.ADVENTURE,0,"worker",0)
 val pr=powerGame(); give(pr,"remote"); check(pr.human.remote && pr.human.score==100)
 pr.human.invulnerable=100f; pr.placeBomb(pr.human); val remote=pr.bombs.single()
 repeat(80){pr.update(.05f)}; check(remote in pr.bombs && remote.timer.isInfinite())
 pr.detonate(pr.human); pr.update(.01f); check(pr.bombs.isEmpty() && pr.flames.isNotEmpty()); println("PASS remote bomb waits indefinitely for manual command")
 val ownership=Game(Assets(Level(listOf(obj(63,2,2),obj(63,6,6)))),Mode.BATTLE,0,"worker",0,MatchOptions(cpus=1))
 ownership.human.remote=true; val other=ownership.fighters[1]; other.remote=true; other.thinkT=100f
 ownership.placeBomb(ownership.human); ownership.placeBomb(other); ownership.detonate(ownership.human)
 check(ownership.bombs.first{it.owner===ownership.human}.timer==0f && ownership.bombs.first{it.owner===other}.timer.isInfinite()); println("PASS manual detonation affects only owner's bombs")
 val rd=powerGame(); give(rd,"remote"); rd.placeBomb(rd.human); rd.human.invulnerable=0f; rd.flames+=Flame(rd.human.cx,rd.human.cy,"flame_center"); rd.update(.01f)
 check(!rd.human.alive && rd.bombs.single().timer==0f); rd.update(.01f); check(rd.bombs.isEmpty()); println("PASS remote bombs triggered on owner death")
 val kb=powerGame(); give(kb,"kick"); check(kb.human.kick && kb.human.score==50)
 val kicked=Bomb(3,2,kb.human,2);kb.bombs+=kicked;kb.human.activeBombs=1;kb.level.setCell(6,2,Level.WALL);kb.human.wantDir=RIGHT
 repeat(10){kb.update(.05f)}; check(kicked.cx==5 && kicked.cy==2 && kicked.slideDir==-1); println("PASS kick slides bomb until wall")
 val tm=powerGame(); give(tm,"slow"); check(tm.human.speed==48f && tm.human.temporaryLeft==180f/32f)
 give(tm,"fast"); check(tm.human.speed==96f && tm.human.temporary=="fast"); repeat(114){tm.update(.05f)};check(tm.human.temporary==null && tm.human.speed==64f);println("PASS temporary speed effects replace one another and expire")
 val rev=powerGame();give(rev,"reverse");check(rev.human.temporaryLeft==120f/32f);rev.human.wantDir=RIGHT;rev.update(.05f);check(rev.human.x<40f);println("PASS reversed horizontal input")
 val revY=powerGame();give(revY,"reverse");revY.human.wantDir=DOWN;revY.update(.05f);check(revY.human.y<40f);println("PASS reversed vertical input")
 val auto=powerGame();give(auto,"autobomb");auto.update(.01f);check(auto.bombs.size==1); repeat(5){auto.update(.01f)};check(auto.bombs.size==1);println("PASS automatic bomb placement obeys capacity")
 val pierce=powerGame();give(pierce,"pierce");pierce.human.invulnerable=100f;pierce.human.range=6;pierce.level.setCell(3,2,Level.BRICK);pierce.level.setCell(4,2,Level.BRICK);pierce.level.setCell(6,2,Level.WALL)
 pierce.placeBomb(pierce.human);pierce.bombs.single().timer=0f;pierce.update(.01f);check(pierce.level.cell(3,2)==Level.FREE && pierce.level.cell(4,2)==Level.FREE && pierce.flames.any{it.cx==5&&it.cy==2} && pierce.flames.none{it.cx>=6&&it.cy==2});println("PASS penetrating blast destroys multiple bricks and stops at solid wall")
 val ghost=powerGame();give(ghost,"ghost");ghost.level.setCell(3,2,Level.BRICK);ghost.level.setCell(4,2,Level.WALL);ghost.human.wantDir=RIGHT;repeat(9){ghost.update(.05f)};check(ghost.human.cellX==3 && ghost.level.cell(3,2)==Level.BRICK);ghost.human.temporaryLeft=.01f;ghost.update(.05f);check(ghost.human.ghostExit);ghost.human.wantDir=LEFT;repeat(12){ghost.update(.05f)};check(!ghost.human.ghostExit && ghost.human.cellX<=2);println("PASS ghost traverses bricks but not walls and can leave after expiration")
 // v0.40: exact original radius, including the final endpoint cell.
 val initial=powerGame(); check(initial.human.range==1 && initial.human.maxBombs==1)
 initial.human.invulnerable=100f
 initial.placeBomb(initial.human); check(initial.bombs.single().range==1)
 initial.bombs.single().timer=0f; initial.update(.01f)
 check(initial.flames.map { it.cx to it.cy }.toSet()==setOf(2 to 2,1 to 2,3 to 2,2 to 1,2 to 3))
 println("PASS initial blast is center plus one cell in each direction")
 val boosted=powerGame(); give(boosted,"fire"); check(boosted.human.range==2)
 boosted.human.invulnerable=100f; boosted.placeBomb(boosted.human); boosted.bombs.single().timer=0f; boosted.update(.01f)
 check(boosted.flames.any { it.cx==4 && it.cy==2 } && boosted.flames.none { it.cx==5 && it.cy==2 })
 println("PASS ordinary flame extends blast by one cell")
 val alley=powerGame(); alley.human.invulnerable=0f
 for(y in 1..3) { alley.level.setCell(1,y,Level.WALL); alley.level.setCell(3,y,Level.WALL) }
 alley.level.setCell(2,1,Level.WALL); alley.level.setCell(2,5,Level.BRICK)
 alley.placeBomb(alley.human); alley.human.wantDir=DOWN; repeat(31){alley.update(.05f)}
 check(alley.human.alive && alley.human.cellY>=4 && alley.bombs.isEmpty())
 println("PASS initial blast permits escape down a short straight corridor")
 val bots=Game(Assets(Level(listOf(obj(63,2,2),obj(63,6,6)))),Mode.BATTLE,0,"worker",0,MatchOptions(cpus=1))
 check(bots.fighters.all { it.range==1 }); println("PASS CPU starts with original radius")
 val red=powerGame();give(red,"superfire");check(red.human.range==Original.INITIAL_RANGE+20 && red.human.score==500);println("PASS original red flame adds twenty range units and 500 score")
 val cp=Game(Assets(Level(listOf(obj(63,2,2),obj(63,6,6)))),Mode.BATTLE,0,"worker",0,MatchOptions(cpus=1));val remoteBot=cp.fighters[1];remoteBot.remote=true;cp.placeBomb(remoteBot);val cb=cp.bombs.single();cb.cx=2;cb.cy=5;cp.update(.01f);check(cb !in cp.bombs);println("PASS CPU safely triggers remote bombs")

 val rc=powerGame(); rc.human.remote=true; rc.human.invulnerable=100f;rc.placeBomb(rc.human)
 rc.bombs+=Bomb(3,2,rc.human,2).also{it.timer=0f};rc.human.activeBombs++
 rc.update(.01f);rc.update(.05f);check(rc.bombs.isEmpty());println("PASS remote bomb still participates in chain reactions")
 val er=powerGame();er.human.remote=true;er.placeBomb(er.human);check(er.escapeDirection(er.human)>=0);println("PASS escape planner considers untimed remote bomb blast area")

 // v0.41: every death resets active power-ups, never transfers them.
 fun boost(f:Fighter) {
   f.maxBombs=5; f.range=21; f.remote=true; f.kick=true
   f.applyTemporary("ghost"); f.ghostExit=true; f.speed=Original.SPEED_BONUS
 }
 fun basePower(f:Fighter) = f.maxBombs==1 && f.range==Original.INITIAL_RANGE &&
   !f.remote && !f.kick && f.speed==Original.BASE_SPEED && f.temporary==null &&
   f.temporaryLeft==0f && !f.ghostExit
 for (game in listOf(dm(), dom(), ctfFixture(), lms(), powerGame())) {
   val f=game.human; boost(f); f.invulnerable=0f
   game.flames+=Flame(f.cellX,f.cellY,"flame_center"); game.update(.01f)
   check(!f.alive && basePower(f))
 }
 println("PASS death clears all active powerups in every mode")
 val loss=dm(); val slayer=loss.human; val dead=loss.fighters[1]
 boost(dead); dead.score=444; dead.invulnerable=0f; slayer.maxBombs=2; slayer.range=3
 loss.placeBomb(dead); val stored=loss.bombs.single(); check(stored.range==21 && stored.remote)
 loss.flames+=Flame(dead.cellX,dead.cellY,"flame_center",slayer); loss.update(.01f)
 check(basePower(dead) && dead.activeBombs==1 && stored.range==21 && stored.timer==0f)
 check(slayer.maxBombs==2 && slayer.range==3 && !slayer.remote && !slayer.kick && slayer.kills==1)
 check(dead.score==444 && dead.deaths==1 && loss.bonuses.isEmpty())
 slayer.invulnerable=100f; loss.update(.01f); check(dead.activeBombs==0)
 tick(loss,80); check(dead.alive && basePower(dead))
 println("PASS CPU loses upgrades without transfer or drop; remote bombs retain owner and range; respawn starts at base")
 val speedLoss=dm(); speedLoss.human.speed=Original.SPEED_BONUS
 speedLoss.flames+=Flame(speedLoss.human.cx,speedLoss.human.cy,"flame_center")
 speedLoss.update(.01f); check(!speedLoss.human.alive && basePower(speedLoss.human))
 println("PASS permanent speed resets even without a temporary effect")
 val dmSeries=RoundSeries()
 val firstRound=dm(goal=1); firstRound.human.kills=1; firstRound.update(.01f); tick(firstRound,40)
 check(firstRound.finished && firstRound.roundWinner==0); dmSeries.record(firstRound.roundWinner); dmSeries.record(firstRound.roundWinner)
 check(dmSeries.cupsFor(0)==1 && dmSeries.champion(3)==null)
 check(dmSeries.advance(3)==RoundSeries.Continuation.NEXT_ROUND); val nextRound=dm(goal=1); check(nextRound.fighters.all{it.deathmatchScore==0})
 nextRound.fighters[1].kills=1; nextRound.update(.01f); tick(nextRound,40); dmSeries.record(nextRound.roundWinner)
 check(dmSeries.round==2 && dmSeries.cupsFor(0)==1 && dmSeries.cupsFor(1)==1)
 println("PASS deathmatch points reset per round while cups accumulate once per winner")

 val originalEnemies=(4..11).mapIndexed { i, typ -> Obj(66,(i%4+2)*16+8,(i/4+4)*16+8,enemyType=typ,enemyVariant=3) }
 val creatures=Game(Assets(Level(listOf(obj(63,2,2))+originalEnemies)),Mode.ADVENTURE,0,"worker",0)
 check(creatures.aliens.map { it.creatureType } == (4..11).toList() && creatures.aliens.all { it.creatureVariant==3 })
 check(creatures.aliens.map { it.speed } == listOf(179,179,281,307,332,256,128,128).map { it/256f*Original.TICKS_PER_SECOND })
 println("PASS eight original arcade enemy IDs and fixed-point speeds")
 for(typ in 4..11) for(dir in 0..3) for(moving in listOf(false,true)) {
     val clip=OriginalCharacterMotion.enemyMovement(typ,dir,moving)
     check(clip.asset=="enemy_$typ" && clip.frames.isNotEmpty() && clip.frames.all { it in 0 until (if(typ>=10) 16 else 32) })
 }
 println("PASS all 64 original enemy idle and movement clips stay inside atlas")
 val scene=android.graphics.Canvas(); creatures.draw(scene,android.graphics.Paint())
 check((4..11).all { typ -> scene.spriteCalls.any { it.first=="enemy_$typ" } })
 println("PASS each original arcade enemy draws its own atlas")

 val bundledNames=setOf("worm", "alien", "alien_big", "beetle")
 val fallbackScene=android.graphics.Canvas()
 Game(Assets(Level(listOf(obj(63,2,2))+originalEnemies),bundledNames),Mode.ADVENTURE,0,"worker",0)
     .draw(fallbackScene,android.graphics.Paint())
 check(fallbackScene.spriteCalls.map{it.first}.filter{it in bundledNames}.groupingBy{it}.eachCount() ==
     mapOf("worm" to 2, "alien" to 3, "alien_big" to 1, "beetle" to 2))
 check(OriginalCharacterMotion.enemyAtlas("enemy_7") { it in bundledNames || it=="enemy_7" }=="enemy_7")
 check(runCatching { OriginalCharacterMotion.enemyAtlas("enemy_7") { false } }.isFailure)
 println("PASS Arcade draws all eight creatures when only the four shipped legacy atlases are present")


 check((4..11).map(OriginalCharacterMotion::enemyController)==listOf(2,2,3,3,5,3,4,4))
 check(OriginalCharacterMotion.enemyPatrolDirection(UP,200){true}==UP)
 check(OriginalCharacterMotion.enemyPatrolDirection(UP,63){true}==RIGHT)
 check(OriginalCharacterMotion.enemyPatrolDirection(UP,64){true}==LEFT)
 check(OriginalCharacterMotion.enemyPatrolDirection(UP,200){it==LEFT}==LEFT)
 check(OriginalCharacterMotion.enemyPatrolDirection(UP,200){false}==-1)
 println("PASS original creature controller mapping and patrol turn rule")
 fun enemyGame(typ:Int, controller:Int, cx:Int=3,cy:Int=3):Game = Game(Assets(Level(listOf(obj(63,2,2),Obj(66,cx*16+8,cy*16+8,enemyType=typ,enemyController=controller)))),Mode.ADVENTURE,0,"worker",0).also { it.human.invulnerable=100f }
 val chaser43=enemyGame(6,3,6,6); val enemy43=chaser43.aliens.single();check(enemy43.chasing); enemy43.controllerLeft=.005f;chaser43.update(.01f);check(!enemy43.chasing);enemy43.controllerLeft=.005f;chaser43.update(.01f);check(enemy43.chasing)
 println("PASS alternating creature controller switches between patrol and chase")
 val bomber43=enemyGame(8,5);bomber43.update(.01f);val alienBomb43=bomber43.bombs.single();check(alienBomb43.owner==null && alienBomb43.range==1 && !alienBomb43.remote);check(bomber43.human.activeBombs==0);alienBomb43.timer=0f;bomber43.update(.01f);check(alienBomb43 !in bomber43.bombs && bomber43.flames.isNotEmpty() && bomber43.human.activeBombs==0)
 println("PASS creature-owned bomb detonates without altering player bomb counters")
 val patrol43=enemyGame(4,2);patrol43.update(.01f);check(patrol43.bombs.isEmpty() && !patrol43.aliens.single().chasing)
 println("PASS patrol creatures do not place bombs")
 check((4..11).all { OriginalCharacterMotion.enemyYOffset(it)==4f })
 println("PASS original creature rendering Y offset")
 val enemyFall = enemyGame(8,5,6,6)
 val fallingEnemy = enemyFall.aliens.single()
 enemyFall.flames += Flame(6,6,"flame_center",enemyFall.human)
 enemyFall.update(FixedArenaClock.STEP_SECONDS)
 check(!fallingEnemy.alive && enemyFall.aliens.isEmpty()) // Immediately stops moving, attacking and colliding.
 check(enemyFall.assets.playedSounds.count { it=="alien_death" }==1)
 val fall = enemyFall.effects.single { it.anim.name=="ctf_reappear" }
 check(fall.x==fallingEnemy.x && fall.y==fallingEnemy.y-4f)
 repeat(18) { tick ->
     val rendered = android.graphics.Canvas()
     enemyFall.draw(rendered,android.graphics.Paint())
     val sprite = rendered.spriteSamples.single { it.name=="ctf_reappear" }
     check(sprite.frame==8-tick/2 && sprite.x==fall.x && sprite.y==fall.y)
     check(rendered.spriteSamples.none { it.name=="puff" || it.name=="enemy_8" })
     enemyFall.update(FixedArenaClock.STEP_SECONDS)
 }
 check(fall !in enemyFall.effects && enemyFall.assets.playedSounds.count { it=="alien_death" }==1)
 for (type in (4..11).filter { it!=8 }) {
     val fallback = enemyGame(type,2,6,6)
     fallback.flames += Flame(6,6,"flame_center",fallback.human)
     fallback.update(FixedArenaClock.STEP_SECONDS)
     check(fallback.effects.single().anim.name=="puff")
 }
 println("PASS Arcade type 8 draws the original nine-frame reverse death for exactly 18 ticks; other enemy graphics and single sound cue are unchanged")

 val bombStrip = SpriteStrip(16, 16, 3)
 check(bombStrip.density(48, 16) == 1 && bombStrip.density(384, 128) == 8)
 check(bombStrip.density(384, 64) == null && bombStrip.density(385, 128) == null)
 check(bombStrip.density(432, 144) == null && bombStrip.density(-1, -1) == null)
 check(listOf(-1, 0, 1, 2, 3, Int.MIN_VALUE).map(bombStrip::frame) == listOf(2, 0, 1, 2, 0, 1))
 println("PASS HD sprite density preserves stock frame layout and rejects malformed rasters")
 val levelDigest = ArenaRasterSpec.fingerprint("abc".toByteArray())
 check(levelDigest == "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
 val raster = ArenaRasterSpec(264, 320, levelDigest)
 check(raster.accepts(levelDigest, 528, 640) && raster.accepts(levelDigest, 1056, 1280))
 check(!raster.accepts(levelDigest, 264, 320) && !raster.accepts(levelDigest, 1056, 1279))
 check(!raster.accepts("f".repeat(64), 1056, 1280) && !raster.accepts(levelDigest.uppercase(), 1056, 1280))
 check(!raster.accepts(levelDigest, 1320, 1600) && !raster.accepts(levelDigest, Int.MAX_VALUE, Int.MAX_VALUE))
 val meadowRaster = ArenaRasterSpec(392,320,levelDigest)
 check(meadowRaster.accepts(levelDigest,2352,1920) && meadowRaster.accepts(levelDigest,3136,2560))
 check(meadowRaster.sampleSize(3136,2560,256L shl 20)==1)
 check(meadowRaster.sampleSize(3136,2560,64L shl 20)==2)
 check(meadowRaster.accepts(levelDigest,1568,1280))
 check(!meadowRaster.accepts(levelDigest,3136,2559))
 check(!ArenaRasterSpec(1024, 1024, levelDigest).accepts(levelDigest, 4096, 4096))
 check(ArenaRasterSpec.isLevelFilename("lvl000.json") && !ArenaRasterSpec.isLevelFilename("hd"))
 println("PASS map-wide HD backdrop uses exact level identity, dimensions and 6x/8x art, bounded 32 MiB decode and low-memory fallback")
 testBlastForecast()
 testArcadeProgress()
 testFixedArenaClock()
 testBundledMaps(args.single())

 }

}
