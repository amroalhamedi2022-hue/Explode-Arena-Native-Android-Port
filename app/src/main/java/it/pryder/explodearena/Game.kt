package it.pryder.explodearena

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.abs
import kotlin.random.Random

enum class Mode { BATTLE, ADVENTURE }

/**
 * Opzioni della partita multiplayer, come nel menu originale:
 * modalità (deathmatch / ruba bandiera), numero di CPU, difficoltà (impostazione 0x65),
 * tempo in secondi (0 = infinito), coppe necessarie e limite punti Deathmatch.
 */
data class MatchOptions(
    val ctf: Boolean = false,
    val cpus: Int = 3,
    val difficulty: Int = 1,
    val timeLimit: Int = 180,
    val winsNeeded: Int = 3,
    /** Frequenza dei bonus (impostazione 0x6C): 0 pochi, 1 normali, 2 molti. */
    val bonusLevel: Int = 1,
    /** Ricrescita dei blocchi nelle arene (impostazione 0x6B): 0 veloce, 1 normale, 2 lenta. */
    val regrowLevel: Int = 1,
    /** Obiettivo Deathmatch, distinto dalle coppe CTF. 0 = nessun limite punti. */
    val scoreLimit: Int = 10,
    val domination: Boolean = false,
    val dominationLimit: Int = Original.DOMINATION_LIMIT,
    val lastManStanding: Boolean = false,
)

/** Persistent cups across rounds. A draw awards no cup; each result is counted once. */
class RoundSeries {
    enum class Continuation { NEXT_ROUND, REMATCH }

    private val cups = IntArray(4)
    var round = 1
        private set
    private var counted = false

    fun record(winner: Int): Boolean {
        if (counted || winner !in -1..cups.lastIndex) return false
        counted = true
        if (winner >= 0) cups[winner]++
        return true
    }

    fun cupsFor(id: Int): Int = cups.getOrElse(id) { 0 }
    fun champion(target: Int): Int? = cups.indices.firstOrNull { cups[it] >= target.coerceAtLeast(1) }
    fun continuation(target: Int): Continuation? = when {
        !counted -> null
        champion(target) != null -> Continuation.REMATCH
        else -> Continuation.NEXT_ROUND
    }

    fun advance(target: Int): Continuation? {
        val action = continuation(target)
        when (action) {
            Continuation.NEXT_ROUND -> { round++; counted = false }
            Continuation.REMATCH -> reset()
            null -> Unit
        }
        return action
    }

    fun reset() { cups.fill(0); round = 1; counted = false }
}

const val UP = 0
const val RIGHT = 1
const val DOWN = 2
const val LEFT = 3
val DX = intArrayOf(0, 1, 0, -1)
val DY = intArrayOf(-1, 0, 1, 0)

/**
 * Valori del motore originale CONFERMATI dal dossier di reverse engineering (rev. 1).
 * Le grandezze in secondi/pixel al secondo restano quelle del porting finché la frequenza
 * di aggiornamento originale non è verificata: qui si usano solo rapporti e conteggi certi.
 */
object Original {
    /** Guadagno posizionale ARM 0x10027108: coordinate fixed-point 24.8,
     *  attenuazione 3 per ogni 8 pixel di separazione su ciascun asse.
     *  Il mixer originale assegna lo stesso volume (0..64) a entrambi i canali.
     */
    fun positionalVolume(x: Float, y: Float, listenerX: Float, listenerY: Float): Float {
        fun fixed(v: Float) = (v * 256f).toInt().toLong()
        val dx = abs(fixed(x) - fixed(listenerX)) shr 11
        val dy = abs(fixed(y) - fixed(listenerY)) shr 11
        val attenuation = 3L * (dx + dy)
        return if (attenuation > 63L) 0f else (64L - attenuation).toFloat() / 64f
    }

    /** Vite iniziali in Avventura (0x10036cc8). */
    const val ADVENTURE_LIVES = 5
    /** Massimo di vite ottenibile con la collezione L-I-F-E (effetto bonus 9). */
    const val MAX_LIVES = 5
    /**
     * Cadenza della logica: 32 passi al secondo. Ricavata dalle tabelle del tempo di partita
     * (impostazione 0x6D: 0 = infinito, 1984/3904/5824 passi = (60/120/180 + 2) x 32,
     * contatore che scala di 1 per passo e aggiorna l'HUD ogni 32 passi; 0x18b70, 0x54c30).
     */
    const val TICKS_PER_SECOND = 1f / FixedArenaClock.STEP_SECONDS
    // Windows CE: 0x22d68-0x22da4, global counter & 15; 0x298d4-0x298dc.
    const val DOMINATION_TICKS = 16
    const val DOMINATION_LIMIT = 1000
    // Symbian 0x10037a88 / CE 0x2ad10: timer avviato dopo una cattura.
    const val CTF_END_TICKS = 90
    // Symbian 0x10037fb8 / CE 0x2b3d4: protezione inizializzata alla morte.
    const val CTF_DEATH_PROTECTION_TICKS = 160
    // State 0, character descriptor +0xc0: frames 0..8, wait 1. Special command not emulated.
    const val CTF_REAPPEAR_TICKS = 18
    const val CTF_REAPPEAR_SECONDS = CTF_REAPPEAR_TICKS / TICKS_PER_SECOND
    // Original lvl018: ground 0..7; carried UP 12..15, RIGHT 8..11, DOWN 4..7, LEFT 0..3; wait 2.
    fun ctfFlagFrame(seconds: Float, direction: Int? = null): Int {
        val tick = (seconds.coerceAtLeast(0f) * TICKS_PER_SECOND).toInt() / 3
        return if (direction == null) tick % 8 else intArrayOf(12,8,4,0)[direction.coerceIn(0,3)] + tick % 4
    }
    const val CTF_END_SECONDS = CTF_END_TICKS / TICKS_PER_SECOND
    const val CTF_DEATH_PROTECTION_SECONDS = CTF_DEATH_PROTECTION_TICKS / TICKS_PER_SECOND
    // Durata ricavata dai comandi dei frame con l'interprete attuale (non bit-perfect).
    fun ctfDeathSeconds(character: String): Float = OriginalCharacterMotion.death(character).frames.size / TICKS_PER_SECOND
    /** Miccia: 45 passi (record bomba di explode.nps, 0x1002f9c4). */
    const val FUSE_SECONDS = 45f / TICKS_PER_SECOND
    /** Symbian 0x10037dec–0x10037df4; blast reaches this many cells per arm. */
    const val INITIAL_RANGE = 1
    // Bomb descriptor +4 (10), copied into flame object +0x40; 0x10040b7c..0x10040bb8.
    const val FLAME_DAMAGE_TICKS = 10
    const val FLAME_DAMAGE_SECONDS = FLAME_DAMAGE_TICKS / TICKS_PER_SECOND
    /** Velocità base: 512 unità fisse = 2 px per passo. */
    const val BASE_SPEED = 2f * TICKS_PER_SECOND
    /** Bonus velocità (record 4, effetto 4): velocità ASSEGNATA 640/256 = 2,5 px per passo, non cumulativa. */
    const val SPEED_BONUS = 640f / 256f * TICKS_PER_SECOND
    /** Punti dei record bonus usati dal porting (campo +8 del record). */
    const val SCORE_FIRE = 1      // record 0, effetto 0: portata += 256 >> 8
    const val SCORE_BOMB = 1      // record 1, effetto 1: capacità += 256 >> 8
    const val SCORE_SPEED = 100   // record 4, effetto 4
    const val SCORE_LETTER = 1    // record 12-15, effetto 9 (lettera = value >> 8)

    /** Velocità dell'alieno verde (scheda 7 di explode.nps, animazione 22): 307/256 px per passo. */
    const val ALIEN_SPEED = 307f / 256f * TICKS_PER_SECOND

    /** Impostazione 0x6B -> passi prima che un blocco distrutto ricresca nelle arene (0x18aa8-0x18af8). */
    val REGROW_TICKS = intArrayOf(900, 1800, 2700)
    /** Casuale aggiunto alla ricrescita: 0..1023 passi (0x284b8-0x284e4). */
    const val REGROW_RANDOM = 1024
    /** Cella occupata alla scadenza: si riprova dopo 0..511 passi (0x29054-0x29078). */
    const val REGROW_RETRY = 512
    /** Negli ultimi 90 passi il blocco lampeggia, alternando ogni 8 passi (0x28f48-0x28f54). */
    const val REGROW_BLINK = 90

    fun regrowBlinkVisible(remaining: Float): Boolean {
        val ticks = kotlin.math.ceil(remaining).toInt()
        return ticks in 1..REGROW_BLINK && (ticks and 8) != 0
    }

    /** Impostazione 0x6C -> moltiplicatore della probabilità (0x18afc-0x18b44). */
    val BONUS_SETTING = intArrayOf(32, 64, 96)

    /** Pesi di comparsa dei 16 record bonus (campo u32 a +16 del record, letto da 0x20bc4). */
    val BONUS_WEIGHTS = intArrayOf(256, 256, 76, 128, 76, 25, 25, 25, 25, 25, 25, 25, 128, 128, 128, 128)

    /**
     * Esce un bonus da un blocco? (0x285f0-0x28618): casuale a 16 bit <= valore del livello
     * (intestazione lvl, offset 0x50) x impostazione 0x6C.
     */
    fun bonusDrops(roll16: Int, levelChance: Int, bonusLevel: Int): Boolean =
        roll16 <= levelChance * BONUS_SETTING[bonusLevel.coerceIn(0, 2)]

    /**
     * Quale record (0x27fb0-0x280a4 e 0x2861c-0x28664): pesi cumulativi normalizzati a 256,
     * primo record con peso non nullo e soglia >= casuale a 8 bit.
     */
    fun bonusRecord(roll8: Int): Int {
        val total = BONUS_WEIGHTS.sum()
        val scale = 0x1000000 / total
        var acc = 0
        for (i in BONUS_WEIGHTS.indices) {
            if (BONUS_WEIGHTS[i] == 0) continue
            acc += BONUS_WEIGHTS[i]
            if ((acc * scale) ushr 16 >= roll8) return i
        }
        return BONUS_WEIGHTS.lastIndex
    }

    /** Estrae soltanto record implementati, mantenendo i pesi relativi originali.
     * Scelta del porting: evita di perdere un drop riuscito per un effetto mancante.
     */
    fun playableBonusRecord(roll: Int, adventure: Boolean): Int {
        val records = BONUS_WEIGHTS.indices.filter { bonusType(it) != null && (adventure || it !in 12..15) }
        val total = records.sumOf { BONUS_WEIGHTS[it] }
        var remaining = roll.coerceIn(0, total - 1)
        for (i in records) {
            remaining -= BONUS_WEIGHTS[i]
            if (remaining < 0) return i
        }
        return records.last()
    }
    fun playableBonusWeight(adventure: Boolean): Int = BONUS_WEIGHTS.indices.filter {
        bonusType(it) != null && (adventure || it !in 12..15)
    }.sumOf { BONUS_WEIGHTS[it] }

    /** Record con effetto confermato e implementato -> tipo di bonus del porting (null = non ancora). */
    fun bonusType(record: Int): String? = when (record) {
        0 -> "fire"; 1 -> "bomb"; 2 -> "remote"; 3 -> "kick"; 4 -> "speed"
        5 -> "reverse"; 6 -> "slow"; 7 -> "autobomb"; 8 -> "fast"; 9 -> "pierce"
        10 -> "superfire"; 11 -> "ghost"; in 12..15 -> "life"
        else -> null
    }
}

/** Selezione del porting, in attesa della tabella musicale originale. Mai menu in partita. */
object GameMusic {
    private val themes = listOf("tema1", "tema2", "tema3")
    fun track(mode: Mode, ctf: Boolean, levelMusic: Int, round: Int): String =
        if (mode == Mode.ADVENTURE) themes[when (levelMusic) { 1 -> 1; 2, 3 -> 2; else -> 0 }]
        else themes[((round.coerceAtLeast(1) - 1) % themes.size + if (ctf) 1 else 0) % themes.size]
}

val DEATH_SOUND = mapOf(
    "worker" to "worker_death", "girl" to "girl_death",
    "fatman" to "fatman_death", "skater" to "skater_death",
)

/** Qualunque cosa che cammina sulla griglia (giocatori e nemici). */
open class Walker(var cx: Int, var cy: Int, var speed: Float) {
    var x = cx * Level.CELL + 8f
    var y = cy * Level.CELL + 8f
    private var previousX = x
    private var previousY = y
    fun beginStep() { previousX = x; previousY = y }
    private fun jumped() = kotlin.math.abs(x - previousX) + kotlin.math.abs(y - previousY) >= Level.CELL / 2f
    fun renderX(t: Float) = if (jumped()) x else previousX + (x - previousX) * t
    fun renderY(t: Float) = if (jumped()) y else previousY + (y - previousY) * t
    var dir = DOWN
    var moving = false
    var tx = cx
    var ty = cy
    var animT = 0f
    private var visualSeconds = 0.0
    private var strideSeconds = 0.0
    // Only the boosted player gait tracks distance. Enemy waits stay on their
    // own recovered frame tables, regardless of display refresh.
    internal val footDustSampler = FootstepDust()
    val poseTime get() = if (this is Fighter && visualMoving) strideSeconds.toFloat() else visualT
    val visualT get() = visualSeconds.toFloat()
    private var visualDir = -1
    var visualMoving = false
        private set
    fun updateVisual(dt: Float, walking: Boolean = moving) {
        if (dir != visualDir || walking != visualMoving) {
            if (!walking || !visualMoving) strideSeconds = 0.0
            visualDir = dir; visualMoving = walking; visualSeconds = 0.0
        }
        strideSeconds += dt.toDouble() * speed / Original.BASE_SPEED
        visualSeconds += dt.toDouble()
    }
    fun resetVisual() { visualDir = -1; visualSeconds = 0.0; strideSeconds = 0.0; visualMoving = false }

    /** Cella "occupata" ai fini di esplosioni, bonus e bombe: quella più vicina. */
    val cellX get() = ((x - 8f) / Level.CELL + 0.5f).toInt()
    val cellY get() = ((y - 8f) / Level.CELL + 0.5f).toInt()

    /** Durante un passo entrambe le celle sono riservate: un blocco non può ricrescere sotto il personaggio. */
    fun occupiesCell(x: Int, y: Int): Boolean =
        (cx == x && cy == y) || (moving && tx == x && ty == y)

    // Sprite alti 24px con ancoraggio al centro (ay=12): piede a y+6, entro la cella.
    val spriteY get() = y - 6f

    fun startMove(d: Int) {
        dir = d; tx = cx + DX[d]; ty = cy + DY[d]; moving = true
    }

    /** Avanza verso la cella di destinazione; ritorna il tempo avanzato all'arrivo. */
    fun advance(dt: Float): Float {
        if (!moving) return 0f
        animT += dt
        val gx = tx * Level.CELL + 8f
        val gy = ty * Level.CELL + 8f
        val dist = abs(gx - x) + abs(gy - y)
        val step = speed * dt
        val walked = if (step >= dist) dist / speed else dt
        if (walked > 0f) updateVisual(walked, walking = true)
        return if (step >= dist) {
            x = gx; y = gy; cx = tx; cy = ty; moving = false
            (step - dist) / speed
        } else {
            x += DX[dir] * step; y += DY[dir] * step
            0f
        }
    }

    /** Inversione immediata a metà strada (come in Bomberman). */
    fun reverse() {
        val ox = cx; val oy = cy
        cx = tx; cy = ty; tx = ox; ty = oy
        dir = (dir + 2) % 4
    }
}

class Fighter(
    val id: Int, val character: String, val color: Int, val cpu: Boolean,
    cx: Int, cy: Int,
) : Walker(cx, cy, Original.BASE_SPEED) {
    val startX = cx
    val startY = cy
    var alive = true
    var reappearT = -1f
    var dyingT = -1f            // >=0 mentre si vede l'animazione di morte
    var invulnerable = 0f
    var lives = 3
    var score = 0
    var kills = 0
    var deaths = 0
    /** Punteggio Deathmatch: separato dai punti dei bonus dell'Avventura. */
    val deathmatchScore get() = kills - deaths
    var dominationScore = 0
    /** Collezione L-I-F-E (effetto 9): quattro flag, completata dà +1 vita fino a 5. */
    val letters = BooleanArray(4)
    var maxBombs = 1
    var range = Original.INITIAL_RANGE
    var activeBombs = 0
    var out = false             // eliminato definitivamente
    // input (umano o IA)
    // Preserve a down/up pair that falls entirely between simulation ticks.
    var pressedDirection = -1
    var alternateDirection = -1
    fun steer(direction: Int, alternate: Int = -1) {
        wantDir = direction
        alternateDirection = alternate
        if (direction >= 0 && !moving && alive) pressedDirection = direction
    }
    var wantDir = -1
    var wantBomb = false
    var wantDetonate = false
    var remote = false
    var kick = false
    var temporary: String? = null
    var temporaryLeft = 0f
    var ghostExit = false
    val ghost get() = temporary == "ghost" || ghostExit
    val piercing get() = temporary == "pierce"
    private var cruisingSpeed = Original.BASE_SPEED
    val hasSpeedPickup get() = cruisingSpeed > Original.BASE_SPEED
    private fun duration(type: String) = (if (type == "reverse") 120f else 180f) / Original.TICKS_PER_SECOND
    val remainingEffect get() = temporary?.let { (temporaryLeft/duration(it)).coerceIn(0f,1f) } ?: 0f
    fun collectSpeed() {
        cruisingSpeed = Original.SPEED_BONUS
        if (temporary != "slow" && temporary != "fast") speed = cruisingSpeed
    }
    fun resetSpeed() { cruisingSpeed = Original.BASE_SPEED; clearTemporary() }
    fun clearTemporary() { temporary = null; temporaryLeft = 0f; speed = cruisingSpeed }
    fun applyTemporary(type: String) {
        clearTemporary()
        temporary = type
        temporaryLeft = duration(type)
        speed = when (type) { "slow" -> 384f/256f*Original.TICKS_PER_SECOND; "fast" -> 768f/256f*Original.TICKS_PER_SECOND; else -> cruisingSpeed }
    }
    var thinkT = 0f
    var aiStall = 0
    val keys = mutableSetOf<Int>()
    var team = 0
    var carrying: Base? = null      // bandiera nemica trasportata (ruba bandiera)
}

internal enum class DeployedBombLook {
    FUSE, REMOTE, ROLLING;
    companion object {
        fun select(remote: Boolean, sliding: Boolean, keepRemoteMarker: Boolean) = when {
            remote && (!sliding || keepRemoteMarker) -> REMOTE
            sliding -> ROLLING
            else -> FUSE
        }
    }
}

class Bomb(var cx: Int, var cy: Int, val owner: Fighter?, val range: Int) {
    val remote = owner?.remote == true
    var timer = if (remote) Float.POSITIVE_INFINITY else Original.FUSE_SECONDS
    var animT = 0f
    var slideDir = -1
    var slideProgress = 0f
    val x get() = cx * Level.CELL + 8f + if (slideDir >= 0) DX[slideDir]*slideProgress else 0f
    val y get() = cy * Level.CELL + 8f + if (slideDir >= 0) DY[slideDir]*slideProgress else 0f
}

class Flame(val cx: Int, val cy: Int, val kind: String, val owner: Fighter? = null) {
    var t = 0f
    val damaging get() = t < Original.FLAME_DAMAGE_SECONDS
}

class Bonus(val cx: Int, val cy: Int, val type: String, val letter: Int = -1) { var t = 0f; var hidden = 0.6f }

class Effect(
    val anim: Anim, val x: Float, val y: Float,
    val fps: Float = 20f, private val frameSequence: List<Int>? = null,
) {
    var t = 0f
    private val step get() = (t * fps).toInt()
    val complete get() = step >= (frameSequence?.size ?: anim.frames)
    val frame get() = frameSequence?.get(step.coerceIn(0, frameSequence.lastIndex))
        ?: step.coerceIn(0, anim.frames - 1)
}

class Alien(cx: Int, cy: Int, val creatureType: Int = 7, val creatureVariant: Int = 0,
            val controller: Int = OriginalCharacterMotion.enemyController(creatureType),
            val resetPositionOnRestart: Boolean = false) : Walker(cx, cy, OriginalCharacterMotion.enemySpeed(creatureType)) {
    var alive = true
    var chasing = controller != 2
    var controllerLeft = 160f / Original.TICKS_PER_SECOND
    var bombCooldown = 0f
}

/** Cancello: si apre con la chiave dello stesso numero; uno per livello è l'uscita. */
class Door(val cx: Int, val cy: Int, val key: Int, val exit: Boolean, val horizontal: Boolean) {
    var open = false
    var openT = 0f
}

class KeyItem(val cx: Int, val cy: Int, val key: Int) { var taken = false; var t = 0f }

/** Bandiera mobile (oggetto originale 64, id 0/1 = squadra). */
class Base(var cx: Int, var cy: Int, val team: Int) {
    var t = 0f
    var carrier: Fighter? = null
    var lastDirection = -1
    val onGround get() = carrier == null
}

class Spinner(val x: Float, val y: Float) {
    var t = 0f
    val cx get() = x.toInt() / Level.CELL
    val cy get() = y.toInt() / Level.CELL
    var owner: Fighter? = null
}

class Game(
    val assets: Assets, val mode: Mode, levelIndex: Int, val character: String, val color: Int,
    val options: MatchOptions = MatchOptions(),
    private val rnd: Random = Random(System.nanoTime()),
    bonusRandom: Random? = null,
    aiSessionRandom: OriginalRandom? = null,
) {
    // Stream separato dalle decisioni CPU, ricrescita e telecamera.
    private val lootRandom by lazy { bonusRandom ?: Random(rnd.nextLong()) }
    private val aiRandom by lazy { aiSessionRandom ?: OriginalRandom(rnd.nextInt()) }
    val level = assets.level(levelIndex)
    private val search = OriginalAi.Search(level.grid.size)
    private val routeFlags = IntArray(level.grid.size)
    private val routeBlocked = BooleanArray(level.grid.size)
    private val routeDanger = BooleanArray(level.grid.size)
    private val pursuitGoal = IntArray(1)

    // Build directly from the compact board, then overlay only occupied cells.
    // Rebuild for each decision so openings and newly placed bombs apply immediately.
    private fun navigation(pursuit: Boolean, ghost: Boolean = false, danger: BooleanArray? = null) {
        val w = level.gridW
        for (i in level.grid.indices) {
            val cell = level.grid[i]
            val tile = when(cell) {
                Level.WALL -> OriginalAi.SOLID
                Level.BRICK -> OriginalAi.BRICK
                else -> 0
            }
            routeFlags[i] = if (danger != null && danger[i]) tile or OriginalAi.PREDICTED else tile
            routeBlocked[i] = !pursuit && cell != Level.FREE && !(ghost && cell == Level.BRICK)
        }
        for (door in doors) if (!door.open && door.cx in 0 until w && door.cy in 0 until level.gridH) {
            val i = door.cy*w+door.cx
            routeBlocked[i] = true
            if (!pursuit) routeFlags[i] = routeFlags[i] or OriginalAi.SOLID
        }
        for (bomb in bombs) {
            val i = bomb.cy*w+bomb.cx
            routeFlags[i] = routeFlags[i] or OriginalAi.BOMB
            if (!pursuit) routeBlocked[i] = true
        }
        if (!pursuit) for (flame in flames) if (flame.damaging) {
            val i = flame.cy*w+flame.cx
            routeFlags[i] = routeFlags[i] or OriginalAi.FLAME
        }
    }
    private val background = assets.backdrop(level)
    private val drawOrder = ArrayList<Walker>()
    private val compareDrawY = compareBy<Walker> { it.y }
    private val lighting by lazy { assets.arenaLighting(level, mode, background.authored) }
    private data class DustPuff(val contact: FootstepDust.Contact, var age: Float = 0f)
    private val footDustArt by lazy { assets.stageFootDust(level, mode) }
    internal val residue = BlastResidue()
    private val dustPuffs = ArrayList<DustPuff>(8)
    private val footDustPaint by lazy { Paint().apply { isFilterBitmap = true } }
    internal val visibleFootDustCount: Int get() = dustPuffs.size
    private fun recordFootDust(f: Walker, fromX: Float, fromY: Float) {
        if (footDustArt == null) return
        val foot = if (f is Fighter) 4f else 1.5f
        f.footDustSampler.advance(fromX, fromY + foot, f.x, f.y + foot, level::isDustyFootContact) {
            if (dustPuffs.size == 24) dustPuffs.removeAt(0)
            dustPuffs.add(DustPuff(it))
        }
    }
    val fighters = mutableListOf<Fighter>()
    val bombs = mutableListOf<Bomb>()
    val flames = mutableListOf<Flame>()
    val bonuses = mutableListOf<Bonus>()
    val effects = mutableListOf<Effect>()
    val aliens = mutableListOf<Alien>()
    val doors = mutableListOf<Door>()
    val keyItems = mutableListOf<KeyItem>()
    val bases = mutableListOf<Base>()
    val ctf get() = mode == Mode.BATTLE && options.ctf && !options.domination && !options.lastManStanding && bases.any { it.team == 0 } && bases.any { it.team == 1 }
    val domination get() = mode == Mode.BATTLE && options.domination && !options.lastManStanding
    val lastManStanding get() = mode == Mode.BATTLE && options.lastManStanding
    val deathmatch get() = mode == Mode.BATTLE && !ctf && !domination && !lastManStanding
    val battleScore: (Fighter) -> Int = { if (domination) it.dominationScore else it.deathmatchScore }
    private val endlessRespawn get() = deathmatch || domination || ctf
    val captures = IntArray(2)
    var roundWinner = -1            // id del giocatore (deathmatch) o squadra (ruba bandiera), -1 = pareggio
    val timeLeft get() = if (options.timeLimit <= 0 || mode != Mode.BATTLE) -1f else maxOf(0f, options.timeLimit - time)
    val spinners = mutableListOf<Spinner>()
    val human: Fighter
    var time = 0f
    private var dominationClock = 0.0
    var paused = false
        private set
    private var pausedCamera: Fighter? = null

    fun setPaused(value: Boolean) {
        if (paused == value || (value && roundConcluded)) return
        pausedCamera = if (value) cameraTarget() else null
        paused = value
        cancelHumanInput()
    }

    /** Discard queued touch input when Android cancels the gesture or its surface. */
    internal fun cancelHumanInput() {
        human.steer(-1)
        human.pressedDirection = -1
        human.wantBomb = false
        human.wantDetonate = false
    }
    var finished = false
    var resultText = ""
    var won = false
    private var endTimer = -1f
    val roundConcluded get() = finished || endTimer >= 0f
    val acceptsCommands get() = !paused && !roundConcluded
    private var spectator: Fighter? = null
    private fun deathDuration(f: Fighter) = Original.ctfDeathSeconds(f.character)
    private fun showingDeath(f: Fighter) = !f.alive && f.dyingT >= 0f && f.dyingT < deathDuration(f)
    /** Attendi la fine della sequenza di morte prima di cambiare bersaglio. */
    fun cameraTarget(): Fighter {
        pausedCamera?.let { return it }
        if (mode != Mode.BATTLE || human.alive || showingDeath(human)) { spectator = null; return human }
        spectator?.let { if ((it.alive && !it.out) || showingDeath(it)) return it }
        val alive = fighters.filter { it !== human && it.alive && !it.out }
        val enemies = alive.filter { !(ctf || domination) || it.team != human.team }
        spectator = (enemies.ifEmpty { alive }).randomOrNull(rnd)
        return spectator ?: human
    }

    private val keepRemoteMarker = assets.usesFaithfulArcadeArt(level, mode)
    private val bombAnim = assets.stageNormalBomb(level, mode)
    private val shockwaveAnim = assets.anim("shockwave")
    // Dedicated paint: the visual-only ring must not alter the sprite paint.
    private val shockwavePaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        alpha = 255
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }
    private val smoke = assets.stageEffect(level, mode, "brick_smoke")
    private val respawn by lazy { assets.stageRespawn(level, mode) }
    private val ctfReappear = assets.anim("ctf_reappear")
    private val flameAnims = listOf("flame_center", "flame_up", "flame_v", "flame_down", "flame_left", "flame_h", "flame_right")
        .associateWith { assets.stageEffect(level, mode, it) }
    private val doorH = assets.stageDoor(level, mode, horizontal = true)
    private val doorV = assets.stageDoor(level, mode, horizontal = false)
    private val keyAnim = assets.stageKey(level, mode)
    private val neutralStation by lazy { assets.anim("station_neutral") }
    private val teamColor = intArrayOf(color, (color + 4) % 9)   // +4 come nel gioco originale
    private val sparkle = assets.anim("sparkle")
    private val remoteBombAnim by lazy { assets.stagePlacedBomb(level, mode, "bomb_cross") }
    private val kickedBombAnim by lazy { assets.stagePlacedBomb(level, mode, "bomb_kick") }
    // Same source of truth for the drop table, the visible icon and the award.
    internal fun rewardIcon(type: String) = bonusAnims.getValue(type)
    private val bonusAnims = (0..15).mapNotNull(Original::bonusType).distinct()
        .associateWith { assets.pickup(level, mode, it) }

    init {
        val starts = level.objects.filter { it.kind == 63 }
        val startCells = mutableListOf<Pair<Int, Int>>()
        for (st in starts) {
            val c = nearestOpen(st.cx, st.cy, startCells.toSet())
            startCells += c
        }
        if (startCells.isEmpty()) startCells += nearestOpen(0, 0, emptySet())

        // oggetti originali del livello
        for (o in level.objects) when (o.kind) {
            69 -> {
                // Out-of-bounds cells block movement but cannot be door jambs.
                val horizontal = (o.cx > 0 && level.cell(o.cx - 1, o.cy) == Level.WALL) ||
                    (o.cx + 1 < level.gridW && level.cell(o.cx + 1, o.cy) == Level.WALL)
                doors += Door(o.cx, o.cy, o.key, o.exit, horizontal)
                level.setCell(o.cx, o.cy, Level.FREE)      // il cancello occupa un varco del muro
            }
            68 -> keyItems += KeyItem(o.cx, o.cy, o.key)  // può essere nascosta sotto un blocco
            64 -> {
                bases += Base(o.cx, o.cy, if (o.id == 0) 0 else 1)
                level.setCell(o.cx, o.cy, Level.FREE)
            }
            71 -> if (domination) spinners += Spinner(o.x.toFloat(), o.y.toFloat())
        }

        if (domination) require(spinners.isNotEmpty()) { "Domination requires stations" }

        if (mode == Mode.BATTLE) {
            val others = listOf("worker", "girl", "fatman", "skater").filter { it != character }
            // colori dei CPU: come nell'originale, diversi dal tuo (9 colori disponibili)
            val n = assets.playerPalettes.size
            startCells.take(1 + options.cpus.coerceIn(1, 3)).forEachIndexed { i, (sx, sy) ->
                clearAround(sx, sy)
                val fighterColor = if (ctf || domination) teamColor[i % 2] else if (i == 0) color else (color + i * 2 + 1) % n
                val f = if (i == 0) Fighter(0, character, fighterColor, false, sx, sy)
                else Fighter(i, others[(i - 1) % 3], fighterColor, true, sx, sy)
                f.lives = if (ctf) Int.MAX_VALUE else if (lastManStanding) 1 else 0
                f.team = i % 2
                fighters += f
            }
            if (fighters.size < 2) {   // arena troppo piccola: almeno un avversario
                val (sx, sy) = nearestOpen(level.gridW - 1, level.gridH - 1, startCells.toSet())
                fighters += Fighter(1, others[0], if (ctf || domination) teamColor[1] else (color + 3) % n, true, sx, sy).also { it.lives = fighters[0].lives; it.team = 1 }
            }
        } else {
            val (sx, sy) = startCells[0]
            clearAround(sx, sy)
            fighters += Fighter(0, character, color, false, sx, sy).also { it.lives = Original.ADVENTURE_LIVES }
            for (o in level.objects.filter { it.kind == 66 }) {
                val c = nearestOpen(o.cx, o.cy, aliens.map { it.cx to it.cy }.toSet())
                if (level.cell(c.first, c.second) == Level.BRICK) level.setCell(c.first, c.second, Level.FREE)
                aliens += Alien(c.first, c.second, o.enemyType, o.enemyVariant,
                    o.enemyController.takeIf { it in 2..5 } ?: OriginalCharacterMotion.enemyController(o.enemyType), o.enemyResetPosition)
            }
        }
        // Resolve each outfit before the first live frame instead of stalling on a turn.
        for (player in fighters) assets.fighterMovement(level, mode, player,
            OriginalCharacterMotion.movement(player.character,player.dir,false).asset)
        for (alien in aliens) assets.stageEnemyMovement(level,mode,alien,
            OriginalCharacterMotion.enemyMovement(alien.creatureType,alien.dir,false).asset)
        human = fighters[0]
        human.invulnerable = 1.5f
    }

    // ---------------- griglia ----------------
    private fun bombAt(cx: Int, cy: Int) = bombs.firstOrNull { it.cx == cx && it.cy == cy }
    private fun canSlide(b: Bomb, d: Int): Boolean {
        val x = b.cx + DX[d]; val y = b.cy + DY[d]
        return walkable(x,y) && fighters.none { it.alive && (it.cellX==x && it.cellY==y || it.moving && it.tx==x && it.ty==y) }
    }
    private fun kickBomb(f: Fighter, d: Int) {
        if (!f.kick) return
        val b = bombAt(f.cx+DX[d], f.cy+DY[d]) ?: return
        if (b.slideDir < 0 && canSlide(b,d)) { b.slideDir=d; b.slideProgress=0f }
    }
    private fun slideBomb(b: Bomb, dt: Float) {
        val d=b.slideDir
        if (d<0) return
        var distance=dt*3f*Original.TICKS_PER_SECOND
        while (distance>0f) {
            if (!canSlide(b,d)) { b.slideDir=-1; b.slideProgress=0f; return }
            val step=minOf(distance,Level.CELL-b.slideProgress)
            b.slideProgress+=step; distance-=step
            if (b.slideProgress>=Level.CELL) {
                b.cx+=DX[d]; b.cy+=DY[d]; b.slideProgress=0f
                if (flameAt(b.cx,b.cy)) b.timer=minOf(b.timer,CHAIN_DELAY_SECONDS)
            }
        }
    }
    private fun walkableFor(f: Fighter, x: Int, y: Int) =
        (level.cell(x,y)==Level.FREE || f.ghost && level.cell(x,y)==Level.BRICK) && bombAt(x,y)==null && doorAt(x,y)?.open!=false


    private fun doorAt(cx: Int, cy: Int) = doors.firstOrNull { it.cx == cx && it.cy == cy }

    fun walkable(cx: Int, cy: Int) = level.cell(cx, cy) == Level.FREE && bombAt(cx, cy) == null &&
        doorAt(cx, cy)?.open != false

    private fun nearestOpen(x: Int, y: Int, avoid: Set<Pair<Int, Int>>): Pair<Int, Int> {
        var best = x.coerceIn(0, level.gridW - 1) to y.coerceIn(0, level.gridH - 1)
        var bestD = Int.MAX_VALUE
        for (cy in 0 until level.gridH) for (cx in 0 until level.gridW) {
            if (level.cell(cx, cy) == Level.WALL || (cx to cy) in avoid) continue
            // serve almeno una via d'uscita non murata
            val exits = (0..3).count { level.cell(cx + DX[it], cy + DY[it]) != Level.WALL }
            if (exits < 1) continue
            val d = abs(cx - x) + abs(cy - y)
            if (d < bestD) { bestD = d; best = cx to cy }
        }
        return best
    }

    /** Libera la cella di partenza e due vicine, così nessuno resta intrappolato. */
    private fun clearAround(cx: Int, cy: Int) {
        level.setCell(cx, cy, Level.FREE)
        var cleared = 0
        for (d in 0..3) {
            val nx = cx + DX[d]; val ny = cy + DY[d]
            if (level.cell(nx, ny) == Level.BRICK && cleared < 2) { level.setCell(nx, ny, Level.FREE); cleared++ }
            else if (level.cell(nx, ny) == Level.FREE) cleared++
        }
    }

    private fun randomFreeFar(px: Int, py: Int): Pair<Int, Int>? {
        val free = mutableListOf<Pair<Int, Int>>()
        for (cy in 0 until level.gridH) for (cx in 0 until level.gridW)
            if (level.cell(cx, cy) == Level.FREE && abs(cx - px) + abs(cy - py) >= 6 &&
                aliens.none { it.cx == cx && it.cy == cy }) free += cx to cy
        return if (free.isEmpty()) null else free[rnd.nextInt(free.size)]
    }

    // ---------------- aggiornamento ----------------
    /** Passi mancanti alla ricrescita di ogni cella (solo arene; 0 = nessun blocco in attesa). */
    private val regrow = FloatArray(level.gridW * level.gridH)

    private fun cellOccupied(cx: Int, cy: Int) =
        fighters.any { (it.alive || it.reappearT >= 0f) && it.occupiesCell(cx, cy) } ||
            aliens.any { it.alive && it.occupiesCell(cx, cy) } ||
            bombs.any { it.cx == cx && it.cy == cy } || bonuses.any { it.cx == cx && it.cy == cy } ||
            bases.any { it.onGround && it.cx == cx && it.cy == cy } ||
            (domination && spinners.any { it.cx == cx && it.cy == cy })

    /** Ricrescita dei blocchi come nel motore originale (0x28f34-0x29124). */
    private fun updateRegrow(dt: Float) {
        if (mode != Mode.BATTLE) return
        val ticks = dt * Original.TICKS_PER_SECOND
        for (i in regrow.indices) {
            if (regrow[i] <= 0f) continue
            regrow[i] -= ticks
            if (regrow[i] > 0f) continue
            val cx = i % level.gridW; val cy = i / level.gridW
            if (level.cell(cx, cy) != Level.FREE) { regrow[i] = 0f; continue }
            // Non ricrescere nelle fiamme o sotto un personaggio/bonus/bomba.
            if (cellOccupied(cx, cy) || flameAt(cx, cy)) {
                // Zero e' il sentinella: evitare di perdere il timer se il roll e' zero.
                regrow[i] = maxOf(1, rnd.nextInt(Original.REGROW_RETRY)).toFloat()
            } else { regrow[i] = 0f; level.setCell(cx, cy, Level.BRICK) }
        }
    }

    internal var simulationStep = 0L
        private set

    fun update(dt: Float) {
        if (finished || paused) return
        simulationStep++
        residue.advance(dt)
        fighters.forEach { it.beginStep() }
        aliens.forEach { it.beginStep() }
        if (dustPuffs.isNotEmpty()) {
            dustPuffs.forEach { it.age += dt }
            dustPuffs.removeAll { it.age >= .23f }
        }
        // Dopo il verdetto si animano solo gli effetti già in corso.
        if (endTimer >= 0f) {
            for (f in fighters) if (f.dyingT >= 0f) {
                f.dyingT += dt
                if (f.dyingT >= deathDuration(f)) { f.out = true; f.dyingT = -1f }
            }
            flames.forEach { it.t += dt }
            flames.removeAll { it.t >= FLAME_TIME }
            effects.forEach { it.t += dt }
            effects.removeAll { it.complete }
            checkEnd(dt)
            return
        }
        val scoringDt = if (domination && options.timeLimit > 0) minOf(dt, timeLeft) else dt
        time += dt
        // Age only visuals that existed before this update, before movement and damage.
        flames.forEach { it.t += dt }
        flames.removeAll { it.t >= FLAME_TIME }
        effects.forEach { it.t += dt }
        effects.removeAll { it.complete }
        updateRegrow(dt)
        // Visual clocks consume only the time spent in each movement segment.
        // Returning to spawn never enters the movement segment loop.
        for (f in fighters) updateFighter(f, dt)
        for (a in aliens) if (a.alive) updateAlien(a, dt)

        updateBombs(dt)
        bonuses.forEach { it.t += dt; it.hidden -= dt }
        doors.forEach { if (it.open) it.openT += dt }
        keyItems.forEach { it.t += dt }
        spinners.forEach { it.t += dt }
        // chiavi (visibili solo quando il blocco sopra è stato distrutto)
        for (k in keyItems) {
            if (k.taken || level.cell(k.cx, k.cy) == Level.BRICK) continue
            val f = fighters.firstOrNull { it.alive && !it.cpu && it.cellX == k.cx && it.cellY == k.cy } ?: continue
            k.taken = true; f.keys += k.key
            assets.play("key_collect")
        }
        bases.forEach { b ->
            val dir = b.carrier?.dir ?: -1
            if (dir != b.lastDirection) { b.lastDirection = dir; b.t = 0f } else b.t += dt
        }

        // danni
        for (f in fighters) {
            if (!f.alive || f.invulnerable > 0f) continue
            val flame = flames.firstOrNull { it.damaging && it.cx == f.cellX && it.cy == f.cellY }
            if (flame != null || aliens.any { it.alive && abs(it.x - f.x) + abs(it.y - f.y) < 11f }) kill(f, flame?.owner)
        }
        for (a in aliens) if (a.alive && flameAt(a.cellX, a.cellY)) {
            a.alive = false
            assets.play("alien_death")
            val clip = OriginalCharacterMotion.verifiedEnemyDeath(a.creatureType)
            effects += if (clip == null) Effect(assets.stageCreaturePuff(level, mode, a), a.x, a.y)
            else Effect(assets.anim(clip.asset), a.x, a.y - OriginalCharacterMotion.enemyYOffset(a.creatureType),
                Original.TICKS_PER_SECOND, clip.frames)
        }
        aliens.removeAll { !it.alive }
        // Risolvi i danni prima di consentire la consegna: niente catture da morti.
        if (ctf) updateFlags()
        // bonus raccolti / distrutti
        for (bn in bonuses.toList()) {
            if (bn.hidden > 0f) continue
            if (flameAt(bn.cx, bn.cy)) { if (bn.t > 1.5f) bonuses.remove(bn); continue }
            val f = fighters.firstOrNull { it.alive && it.cellX == bn.cx && it.cellY == bn.cy } ?: continue
            when (bn.type) {
                // limite 8 = scelta del porting (cap originale non accertato)
                "bomb" -> { f.maxBombs = minOf(f.maxBombs + 1, 8); f.score += Original.SCORE_BOMB }
                "fire" -> { f.range = minOf(f.range + 1, maxOf(8, f.range)); f.score += Original.SCORE_FIRE }
                // Record 10: +20 portata, 500 punti; la geometria resta quella del porting.
                "superfire" -> { f.range += 20; f.score += 500 }
                // velocità assegnata, non incrementata (dossier §4)
                "speed" -> { f.collectSpeed(); f.score += Original.SCORE_SPEED }
                "remote" -> { f.remote = true; f.score += 100 }
                "kick" -> { f.kick = true; f.score += 50 }
                "reverse", "slow", "autobomb", "fast", "pierce", "ghost" -> {
                    if (f.ghost && level.cell(f.cellX,f.cellY)==Level.BRICK) f.ghostExit=true
                    f.applyTemporary(bn.type)
                }
                "life" -> {
                    f.score += Original.SCORE_LETTER
                    if (bn.letter in 0..3) f.letters[bn.letter] = true
                    if (f.letters.all { it }) {
                        f.letters.fill(false)
                        if (f.lives < Original.MAX_LIVES) f.lives++
                    }
                }
            }
            playAt("bonus", bn.cx * Level.CELL + 8f, bn.cy * Level.CELL + 8f)
            bonuses.remove(bn)
        }
        if (domination) updateDomination(scoringDt)
        checkEnd(dt)
    }

    /** CE 0x2ac74-0x2ad2c: contatto con bandiera nemica = trasporto;
     * contatto con la propria bandiera mentre si trasporta quella nemica = coppa e fine round.
     * Le bandiere a terra sono mobili, non tornano alla posizione iniziale dopo una morte.
     */
    private fun updateFlags() {
        // Snapshot delle bandiere a terra: un portatore non costituisce una destinazione.
        for (f in fighters) {
            if (!f.alive) continue
            val own = bases.first { it.team == f.team }
            val enemy = bases.first { it.team != f.team }
            if (f.carrying != null && own.onGround && own.cx == f.cellX && own.cy == f.cellY) {
                // The original starts its round-end timer here; no immediate pickup cue.
                captures[f.team] = 1
                return // una sola consegna conclude il round
            }
            if (f.carrying == null && enemy.onGround && enemy.cx == f.cellX && enemy.cy == f.cellY) {
                enemy.carrier = f; f.carrying = enemy; enemy.t = 0f; enemy.lastDirection = f.dir
                // ARM 0x100379c0–0x10037a10: slot 12 at non-positional gain, priority 3.
                assets.play("key_collect", priority = SoundCuePriority.CTF_FLAG_PICKUP)
            }
        }
    }

    /** Original CE 0x22d48-0x22da4: one point per owned station on the
     * shared 16-tick pulse. Capture does not restart the clock. Contested
     * cells retain the port's deterministic sole-occupant rule. */
    private fun updateDomination(dt: Float) {
        for (station in spinners) {
            val entrant = fighters.singleOrNull { it.alive && it.cellX == station.cx && it.cellY == station.cy }
            if (entrant != null && station.owner?.team != entrant.team) {
                station.owner = entrant
                playAt("bonus", station.x, station.y)
            }
        }
        dominationClock += dt.toDouble()
        val interval = DOMINATION_POINT_SECONDS.toDouble()
        while (dominationClock + 1e-7 >= interval) {
            dominationClock = maxOf(0.0, dominationClock - interval)
            for (station in spinners) station.owner?.let { it.dominationScore++ }
        }
    }

    private fun flameAt(cx: Int, cy: Int) = flames.any { it.damaging && it.cx == cx && it.cy == cy }

    private fun updateFighter(f: Fighter, dt: Float) {
        if (f.invulnerable > 0f) f.invulnerable -= dt
        if (!f.alive) {
            f.footDustSampler.reset()
            if (ctf && f.reappearT >= 0f) {
                f.reappearT += dt
                if (f.reappearT >= Original.CTF_REAPPEAR_SECONDS) {
                    f.reappearT = -1f; f.alive = true; f.wantDir = -1; f.wantBomb = false; f.resetVisual()
                }
                return
            }
            if (f.dyingT >= 0f) {
                f.dyingT += dt
                val deathDuration = deathDuration(f)
                if (f.dyingT >= deathDuration) {
                    val spawn = if (ctf) ctfSpawn(f) else if (endlessRespawn) deathmatchSpawn(f) else f.startX to f.startY
                    // Se tutte le celle sono pericolose/occupate, attendi e riprova.
                    if (spawn == null) { f.dyingT = deathDuration; return }
                    f.dyingT = -1f
                    if (endlessRespawn || (f.lives > 0 && (mode == Mode.ADVENTURE || ctf))) {
                        f.cx = spawn.first; f.cy = spawn.second; f.tx = f.cx; f.ty = f.cy
                        if (endlessRespawn) { f.wantDir = -1; f.wantBomb = false; f.thinkT = 0f; f.out = false }
                        f.x = f.cx * Level.CELL + 8f; f.y = f.cy * Level.CELL + 8f
                        f.moving = false; f.alive = !ctf
                        if (!ctf) f.invulnerable = 2.5f
                        f.resetVisual()
                        if (ctf) f.reappearT = 0f else effects += Effect(respawn, f.x, f.y)
                        assets.play("hero_respawn")
                    } else f.out = true
                }
            }
            return
        }
        if (f.temporaryLeft > 0f) {
            f.temporaryLeft -= dt
            if (f.temporaryLeft <= 0f) {
                if (f.ghost && (level.cell(f.cellX,f.cellY)==Level.BRICK || f.moving && level.cell(f.tx,f.ty)==Level.BRICK)) f.ghostExit=true
                f.clearTemporary()
            }
        }
        if (f.ghostExit && !f.moving && level.cell(f.cx,f.cy)==Level.FREE) f.ghostExit=false
        if (f.cpu) think(f, dt)
        if (f.wantDetonate) { f.wantDetonate = false; detonate(f) }
        if (f.wantBomb || f.temporary == "autobomb") { f.wantBomb = false; placeBomb(f) }
        val primary = if (f.cpu || f.wantDir >= 0) f.wantDir else f.pressedDirection
        f.pressedDirection = -1
        val reversed = !f.cpu && f.temporary == "reverse"
        val desired = if (reversed && primary >= 0) (primary+2)%4 else primary
        val alternate = if (reversed && f.alternateDirection >= 0) (f.alternateDirection+2)%4 else f.alternateDirection

        var left = dt
        var guard = 0
        while (left > 0f && guard++ < 3) {
            if (f.moving) {
                if (desired >= 0 && desired == (f.dir + 2) % 4) f.reverse()
                val fromX = f.x
                val fromY = f.y
                left = f.advance(left)
                recordFootDust(f, fromX, fromY)
            } else {
                val d = if (f.cpu) f.wantDir else desired
                if (d < 0) { f.animT = 0f; f.updateVisual(left, walking = false); break }
                f.dir = d
                tryOpenDoor(f, f.cx + DX[d], f.cy + DY[d])
                if (walkableFor(f,f.cx + DX[d], f.cy + DY[d])) f.startMove(d) else {
                    // A deliberate diagonal can follow the free lane along a wall.
                    // Never substitute a direction for a door or kick command.
                    if (!f.cpu && alternate >= 0 && level.cell(f.cx+DX[d],f.cy+DY[d]) == Level.WALL &&
                        walkableFor(f,f.cx+DX[alternate],f.cy+DY[alternate])) {
                        f.startMove(alternate)
                    } else {
                        kickBomb(f,d); f.animT=0f; f.updateVisual(left, walking = false); break
                    }
                }
                if (f.cpu) f.wantDir = -1 // l'IA decide passo per passo
            }
        }
    }

    /** Symbian 0x1003765c: torna alle coordinate di spawn salvate.
     * Adattamento Android: attendi se la cella non e' praticabile, senza spostarla.
     * Una bandiera a terra non impedisce il respawn. */
    private fun ctfSpawn(f: Fighter): Pair<Int, Int>? {
        val x = f.startX; val y = f.startY
        if (!walkable(x, y) || fighters.any { it !== f && (it.alive || it.reappearT >= 0f) && it.occupiesCell(x, y) }) return null
        // La protezione residua permette di rinascere anche con fiamme vicine.
        if (f.invulnerable <= 0f && flameAt(x, y)) return null
        return x to y
    }

    /** Preferisce lo spawn originale, poi una cella libera vicina. Nessun mattone viene rimosso. */
    private fun deathmatchSpawn(f: Fighter): Pair<Int, Int>? {
        val candidates = mutableListOf<Pair<Int, Int>>()
        val danger = if (ctf) dangerMap() else null
        for (cy in 0 until level.gridH) for (cx in 0 until level.gridW) {
            if (!walkable(cx, cy) || flameAt(cx, cy)) continue
            if (danger?.get(cy * level.gridW + cx) == true) continue
            if (ctf && bases.any { it.onGround && it.cx == cx && it.cy == cy }) continue
            if (fighters.any { it !== f && it.alive && it.occupiesCell(cx, cy) }) continue
            candidates += cx to cy
        }
        return candidates.minByOrNull { (cx, cy) -> abs(cx - f.startX) + abs(cy - f.startY) }
    }

    private fun tryOpenDoor(f: Fighter, cx: Int, cy: Int) {
        val door = doorAt(cx, cy) ?: return
        if (door.open || door.key !in f.keys) return
        door.open = true                 // la chiave resta: apre tutti i cancelli con lo stesso numero
        assets.play("door_open")
    }

    private fun updateAlien(a: Alien, dt: Float) {
        // ARM 0x10002684: type 2 patrol; type 3 alternates; 4/5 pursue.
        if (a.controller == 3) {
            a.controllerLeft -= dt
            while (a.controllerLeft <= 0f) {
                a.chasing = !a.chasing
                a.controllerLeft += 160f / Original.TICKS_PER_SECOND
            }
        }
        a.bombCooldown = maxOf(0f, a.bombCooldown - dt)
        val target = fighters.filter { it.alive && !it.out }.minByOrNull {
            abs(it.cellX - a.cellX) + abs(it.cellY - a.cellY)
        }
        // Event 10 / 0x1002f01c: controller 5 only; 96 tick cooldown, no fighter owner.
        // Near-player trigger recovered; the full original event scheduler is not ported.
        if (a.controller == 5 && a.bombCooldown <= 0f && target != null &&
            abs(target.cellX - a.cellX) <= 1 && abs(target.cellY - a.cellY) <= 1) {
            a.bombCooldown = 96f / Original.TICKS_PER_SECOND
            if (walkable(a.cellX, a.cellY)) {
                bombs += Bomb(a.cellX, a.cellY, null, Original.INITIAL_RANGE)
                playAt("bomb_place", a.cellX * Level.CELL + 8f, a.cellY * Level.CELL + 8f)
            }
        }
        var left = dt
        var guard = 0
        while (left > 0f && guard++ < 3) {
            if (a.moving) {
                val x = a.x; val y = a.y
                left = a.advance(left)
                recordFootDust(a,x,y)
                continue
            }
            fun canMove(d: Int) = walkable(a.cx + DX[d], a.cy + DY[d])
            var d = -1
            if (a.chasing && target != null) {
                val w = level.gridW; val h = level.gridH
                navigation(pursuit=true)
                pursuitGoal[0] = target.cellY*w+target.cellX
                d = OriginalAi.firstStep(w,h,routeFlags,routeBlocked,a.cy*w+a.cx,
                    pursuitGoal, 7, actorMask=OriginalAi.NORMAL_ACTOR_MASK, search=search)
            }
            if (d < 0 || !canMove(d)) d = OriginalCharacterMotion.enemyPatrolDirection(a.dir, aiRandom.nextByte(), ::canMove)
            if (d < 0) { a.animT += dt; a.updateVisual(left, walking = false); break }
            a.startMove(d)
        }
    }

    /** L'ascoltatore segue il personaggio osservato in modalità spettatore. */
    private fun playAt(name: String, x: Float, y: Float) {
        val listener = cameraTarget()
        val volume = Original.positionalVolume(x, y, listener.x, listener.y)
        if (volume > 0f) assets.play(name, volume)
    }

    /** Original 0x10035e50: detonate all bombs owned by this fighter. */
    fun detonate(f: Fighter) {
        if (!acceptsCommands || !f.alive || !f.remote) return
        triggerOwnedBombs(f)
    }
    private fun triggerOwnedBombs(f: Fighter) {
        bombs.filter { it.owner === f }.forEach { it.timer=0f }
    }
    fun placeBomb(f: Fighter) {
        if (!acceptsCommands) return
        val cx = f.cellX; val cy = f.cellY
        if (!f.alive || f.out || f.activeBombs >= f.maxBombs || bombAt(cx, cy) != null || level.cell(cx, cy) != Level.FREE || doorAt(cx, cy)?.open == false) return
        bombs += Bomb(cx, cy, f, f.range)
        f.activeBombs++
        playAt("bomb_place", cx * Level.CELL + 8f, cy * Level.CELL + 8f)
    }

    private fun updateBombs(dt: Float) {
        // Advance the existing fuses first. A chain ignition created by one of
        // these explosions starts counting on the following tick, independent
        // of the ignited bomb's position in the list.
        val due = mutableListOf<Bomb>()
        for (bomb in bombs) {
            bomb.animT += dt
            slideBomb(bomb, dt)
            bomb.timer -= dt
            if (bomb.timer <= 0f) due += bomb
        }
        due.forEach(::explode)
    }

    private fun explode(b: Bomb) {
        if (!bombs.remove(b)) return
        b.owner?.let { it.activeBombs-- }
        // ARM 0x1002fadc: sound table slot 4 = bomb_explode2.wav.
        playAt("bomb_explode2", b.cx * Level.CELL + 8f, b.cy * Level.CELL + 8f)
        residue.ignite(b.cx,b.cy)
        flames += Flame(b.cx, b.cy, "flame_center", b.owner)
        // Effetto esclusivamente visivo, una volta per detonazione (anche a catena).
        // L'atlante proviene dall'animazione 34; cadenza/compositing sono provvisori.
        effects += Effect(shockwaveAnim, b.cx * Level.CELL + Level.CELL / 2f,
            b.cy * Level.CELL + Level.CELL / 2f, SHOCKWAVE_FPS)
        val ends = listOf("flame_up", "flame_right", "flame_down", "flame_left")
        val mids = listOf("flame_v", "flame_h", "flame_v", "flame_h")
        for (d in 0..3) {
            for (i in 1..b.range) {
                val cx = b.cx + DX[d] * i; val cy = b.cy + DY[d] * i
                val cell = level.cell(cx, cy)
                if (cell == Level.WALL || doorAt(cx, cy)?.open == false) break
                if (cell == Level.BRICK) {
                    level.setCell(cx, cy, Level.FREE)
                    // nelle arene il blocco ricrescerà (in Avventura il timer originale resta fermo)
                    if (mode == Mode.BATTLE) regrow[cy * level.gridW + cx] =
                        (Original.REGROW_TICKS[options.regrowLevel.coerceIn(0, 2)] + rnd.nextInt(Original.REGROW_RANDOM)).toFloat()
                    effects += Effect(smoke, cx * Level.CELL + 8f, cy * Level.CELL + 8f, 24f)
                    // Soglia originale confermata; nessun drop riuscito perso per record non implementati.
                    // Le lettere LIFE hanno senso soltanto in Avventura (scelta del porting).
                    if (Original.bonusDrops(lootRandom.nextInt(65536), level.bonusChance, options.bonusLevel)) {
                        val adventure = mode == Mode.ADVENTURE
                        val rec = Original.playableBonusRecord(lootRandom.nextInt(Original.playableBonusWeight(adventure)), adventure)
                        val type = Original.bonusType(rec)
                        if (type != null) bonuses += Bonus(cx, cy, type, if (type == "life") rec - 12 else -1)
                    }
                    flames += Flame(cx, cy, if (b.owner?.piercing == true && i<b.range) mids[d] else ends[d], b.owner)
                    if (b.owner?.piercing != true) break
                    continue
                }
                bombAt(cx, cy)?.let { it.timer = minOf(it.timer, CHAIN_DELAY_SECONDS) }   // reazione a catena
                flames += Flame(cx, cy, if (i == b.range) ends[d] else mids[d], b.owner)
            }
        }
    }

    private fun kill(f: Fighter, killer: Fighter? = null) {
        if (!f.alive) return
        if (deathmatch) {
            f.deaths++
            if (killer != null && killer !== f) killer.kills++
        }
        // CE 0x2b258-0x2b2cc: libera il puntatore e centra la bandiera nella cella del caduto.
        f.carrying?.let { flag ->
            flag.cx = f.cellX; flag.cy = f.cellY; flag.carrier = null; flag.t = 0f; flag.lastDirection = -1
        }
        f.carrying = null
        // Symbian CPU death callback 0x10039e84 -> controller vtable +0x10
        // -> 0x100003cc: consumes one byte even when stall is zero.
        if (f.cpu && OriginalAi.resetOnDecision(aiRandom.nextByte(), options.difficulty)) f.aiStall = 0
        if (f.remote) triggerOwnedBombs(f)
        f.alive = false
        f.wantBomb = false
        f.wantDetonate = false
        // Ripristino dei power-up alla morte (Symbian 0x10037e98 -> 0x10037dcc).
        // Le bombe remote sono già state innescate sopra. Non azzerare activeBombs:
        // le bombe ancora in arena conservano il proprietario e la portata di posa.
        f.maxBombs = 1
        f.range = Original.INITIAL_RANGE
        f.remote = false
        f.kick = false
        f.resetSpeed()
        f.pressedDirection = -1
        f.alternateDirection = -1
        f.ghostExit = false
        if (f.cpu || mode == Mode.BATTLE) f.wantDir = -1
        f.dyingT = 0f
        if (ctf) f.invulnerable = Original.CTF_DEATH_PROTECTION_SECONDS
        if (!endlessRespawn) f.lives--
        f.moving = false
        f.x = f.cellX * Level.CELL + 8f; f.y = f.cellY * Level.CELL + 8f
        f.cx = f.cellX; f.cy = f.cellY; f.tx = f.cx; f.ty = f.cy
        assets.play(DEATH_SOUND[f.character] ?: "worker_death")
    }

    private fun checkEnd(dt: Float) {
        if (finished) return
        if (endTimer >= 0f) {
            endTimer -= dt
            if (endTimer <= 0f) { endTimer = 0f; if (fighters.none { showingDeath(it) }) finished = true }
            return
        }
        if (mode == Mode.BATTLE) {
            val timeUp = options.timeLimit > 0 && time >= options.timeLimit
            if (lastManStanding) {
                // Original help: "The winner is the last player left." No respawn.
                val survivors = fighters.filter { it.alive && !it.out }
                if (survivors.size <= 1 || timeUp) {
                    roundWinner = survivors.singleOrNull()?.id ?: -1
                    won = roundWinner == human.id
                    resultText = when {
                        roundWinner == -1 -> "DRAW"
                        won -> "YOU WIN!"
                        else -> "${survivors.single().character.uppercase()} WINS!"
                    }
                    endTimer = 1.5f
                }
            } else if (ctf) {
                val goal = captures.indexOfFirst { it > 0 }
                if (goal >= 0 || timeUp) {
                    roundWinner = when {
                        goal >= 0 -> goal
                        else -> -1
                    }
                    won = roundWinner == human.team
                    resultText = when (roundWinner) { -1 -> "PAREGGIO"; human.team -> "LA TUA SQUADRA VINCE!"; else -> "VINCE LA SQUADRA AVVERSARIA" }
                    endTimer = if (goal >= 0) Original.CTF_END_SECONDS else 1.5f
                }
            } else {
                if (domination) {
                    val teamScores = IntArray(2)
                    fighters.forEach { teamScores[it.team and 1] += it.dominationScore }
                    val best = maxOf(teamScores[0], teamScores[1])
                    val limit = options.dominationLimit
                    val goal = limit > 0 && best >= limit
                    if (goal || timeUp) {
                        roundWinner = when {
                            teamScores[0] > teamScores[1] -> 0
                            teamScores[1] > teamScores[0] -> 1
                            else -> -1
                        }
                        won = roundWinner == human.team
                        resultText = when (roundWinner) {
                            -1 -> "PAREGGIO"
                            human.team -> "LA TUA SQUADRA VINCE!"
                            else -> "VINCE LA SQUADRA AVVERSARIA"
                        }
                        endTimer = 1.5f
                    }
                } else {
                    val best = fighters.maxOf(battleScore)
                    val limit = options.scoreLimit
                    val goal = limit > 0 && best >= limit
                    if (goal || timeUp) {
                        // Valuta tutti gli eventi del passo prima di decidere; anche i morti
                        // partecipano alla classifica. A parità il porting dichiara pareggio.
                        val leaders = fighters.filter { battleScore(it) == best }
                        roundWinner = leaders.singleOrNull()?.id ?: -1
                        won = roundWinner == human.id
                        resultText = when {
                            roundWinner == -1 -> "PAREGGIO"
                            won -> "HAI VINTO!"
                            else -> "VINCE ${leaders.single().character.uppercase()}"
                        }
                        endTimer = 1.5f
                    }
                }
            }
        } else {
            if (human.out) { resultText = "GAME OVER"; won = false; endTimer = 1.5f }
            else if (human.alive && !human.moving && doors.any { it.exit && it.open && it.cx == human.cx && it.cy == human.cy }) {
                resultText = "LIVELLO COMPLETATO!"; won = true; endTimer = 1.5f
            }
        }
    }

    // ---------------- intelligenza artificiale ----------------
    /** Celle che saranno colpite dalle bombe attuali (o già in fiamme). */
    private fun dangerMap(): BooleanArray {
        val danger = routeDanger
        danger.fill(false)
        for (flame in flames) if (flame.damaging) danger[flame.cy * level.gridW + flame.cx] = true
        for (bomb in bombs) visitBlastCells(bomb) { danger[it] = true }
        return danger
    }

    /** Weighted pathfinder. Physical blockers remain impassable. Original normal actor mask and player-slot penalty are active. */
    private fun pathDirection(f: Fighter, danger: BooleanArray, avoidDanger: Boolean, allowBrickPlan: Boolean = false, goal: (Int, Int) -> Boolean): Int {
        val w = level.gridW; val h = level.gridH
        val source = f.cy*w+f.cx
        navigation(false,f.ghost,danger)
        val flags = routeFlags
        val blocked = routeBlocked
        val candidates = search.first
        var count = 0
        for (i in blocked.indices) if (i != source && !blocked[i] && goal(i%w,i/w)) candidates[count++] = i
        val goals = candidates.copyOf(count)
        val mask = if (avoidDanger) OriginalAi.exclusion(f.aiStall) else 0x21
        var d = OriginalAi.firstStep(w,h,flags,blocked,source,goals,mask,actorMask=if(f.ghost) 0 else OriginalAi.NORMAL_ACTOR_MASK,directionPenalty=f.id,search=search)
        if (d < 0 && allowBrickPlan) {
            // Normal actor mask = 2: original primary brick cost is 8.
            // A brick may be planned through, never walked through.
            val planningBlocked = BooleanArray(w*h) { i -> blocked[i] &&
                !(level.cell(i%w,i/w)==Level.BRICK && doorAt(i%w,i/w)?.open!=false && bombAt(i%w,i/w)==null) }
            d = OriginalAi.firstStep(w,h,flags,planningBlocked,source,goals,mask,actorMask=if(f.ghost) 0 else OriginalAi.NORMAL_ACTOR_MASK,directionPenalty=f.id,search=search)
            if (d >= 0 && level.cell(f.cx+DX[d],f.cy+DY[d])==Level.BRICK) {
                if (f.activeBombs >= f.maxBombs || bombAt(f.cx,f.cy)!=null || level.cell(f.cx,f.cy)!=Level.FREE) return -1
                val test = Bomb(f.cx,f.cy,f,f.range)
                if (!usefulBomb(f,test)) return -1
                val escape = escapeDirection(f,test)
                if (escape < 0) return -1
                f.wantBomb = true
                return escape
            }
        }
        // Keep fuse-aware safety for the immediate step, even with relaxed mask.
        if (d >= 0 && danger[(f.cy+DY[d])*w+f.cx+DX[d]]) {
            val deadlines = forecast().deadlines
            val n = (f.cy+DY[d])*w+f.cx+DX[d]
            if (deadlines[n] <= 2f*Level.CELL/f.speed + .06f) return -1
        }
        return d
    }

    /** Shares wall, closed door and destructible-block rules across AI projections. */
    private inline fun visitBlastCells(bomb: Bomb, mark: (Int) -> Unit) {
        val width = level.gridW
        mark(bomb.cy * width + bomb.cx)
        for (d in 0..3) for (i in 1..bomb.range) {
            val x = bomb.cx + DX[d] * i
            val y = bomb.cy + DY[d] * i
            val cell = level.cell(x,y)
            if (cell == Level.WALL || doorAt(x,y)?.open == false) break
            mark(y * width + x)
            if (cell == Level.BRICK && bomb.owner?.piercing != true) break
        }
    }

    private fun blastCells(bomb: Bomb): Set<Int> = buildSet { visitBlastCells(bomb) { add(it) } }

    private fun forecast(extra: Bomb? = null): BlastForecast.Grid {
        val width = level.gridW
        val candidates = if (extra == null) bombs else bombs + extra
        val sources = candidates.map { BlastForecast.Source(it.cy * width + it.cx, it.timer, blastCells(it)) }
        val live = flames.filter { it.damaging }.map { it.cy * width + it.cx }.toIntArray()
        return BlastForecast.predict(width * level.gridH, sources, live, CHAIN_DELAY_SECONDS)
    }

    /** Percorso verso un rifugio fuori da tutte le esplosioni previste, prima della miccia.
     * Valuta anche una bomba ipotetica: permette di sfruttare più bombe senza ignorare il pericolo.
     * Conservativo: non pianifica di attraversare una fiamma già spenta.
     */
    internal fun escapeDirection(f: Fighter, extra: Bomb? = null): Int {
        val w = level.gridW
        val forecast = forecast(extra)
        val deadlines = forecast.deadlines
        val source = f.cy * w + f.cx
        val flags = IntArray(deadlines.size) { i ->
            val x = i%w; val y = i/w
            (if (level.cell(x,y)==Level.WALL || doorAt(x,y)?.open==false) OriginalAi.SOLID else 0) or
            (if (level.cell(x,y)==Level.BRICK) OriginalAi.BRICK else 0) or
            (if (forecast.bombCells[i]) OriginalAi.BOMB else 0) or
            (if (forecast.threatened[i]) OriginalAi.PREDICTED else 0) or
            (if (forecast.activeFlames[i]) OriginalAi.FLAME else 0)
        }
        val stepTime = Level.CELL / f.speed
        val maxSteps = minOf(deadlines.size, (Original.FUSE_SECONDS / stepTime).toInt()+2)
        return OriginalAi.escapeStep(w,level.gridH,flags,source,if(f.ghost) 0 else OriginalAi.NORMAL_ACTOR_MASK,f.id,maxSteps) { from,to,steps ->
            val arrival = steps * stepTime + .06f
            deadlines[from] > arrival && deadlines[to] > arrival
        }
    }

    private fun usefulBomb(f: Fighter, test: Bomb): Boolean {
        val w = level.gridW
        val hits = blastCells(test)
        val existing = bombs.flatMap { blastCells(it) }.toSet()
        // Evita di consumare bombe per distruggere le stesse casse già coperte.
        return hits.any { it !in existing && level.cell(it % w, it / w) == Level.BRICK } ||
            fighters.any { o -> o !== f && o.alive && (!(ctf || domination) || o.team != f.team) &&
                o.cellY * w + o.cellX in hits && o.cellY * w + o.cellX !in existing }
    }

    /** Symbian 0x100008b4..0x10000a88; CE 0x1175c..0x1197c. */
    internal fun ctfTarget(f: Fighter): Base = bases.first {
        it.team == (if (f.carrying == null) 1 - f.team else f.team)
    }

    /** Closest active enemy (Manhattan), then independently test both axes. */
    internal fun ctfNearEnemy(f: Fighter): Boolean {
        val enemy = fighters.filter { it !== f && it.alive && it.team != f.team }
            .minByOrNull { abs(it.cellX-f.cellX)+abs(it.cellY-f.cellY) } ?: return false
        return abs(enemy.cellX-f.cellX)<=1 && abs(enemy.cellY-f.cellY)<=1
    }

    /** Symbian 0x10002360; CE 0x135f8: row-major local search, radius 3. */
    internal fun ctfLocalBonus(f: Fighter): Bonus? {
        for (y in f.cellY-3..f.cellY+3) for (x in f.cellX-3..f.cellX+3) {
            if (x !in 0 until level.gridW || y !in 0 until level.gridH) continue
            bonuses.firstOrNull { it.cx == x && it.cy == y && it.hidden <= 0f }?.let { return it }
        }
        return null
    }

    /** Original objective selection, weighted A* and fuse safety check. */
    private fun thinkOriginalCtf(f: Fighter, danger: BooleanArray, canBomb: Boolean): Boolean {
        val target = ctfTarget(f)
        val carrier = target.carrier
        val local = if (carrier != null && carrier !== f) ctfLocalBonus(f) else null
        val nearCarrier = carrier != null && carrier !== f && local == null &&
            abs(carrier.cellX-f.cellX)<=1 && abs(carrier.cellY-f.cellY)<=1
        val onLocalBonus = local != null && local.cx == f.cellX && local.cy == f.cellY
        if (canBomb && (ctfNearEnemy(f) || nearCarrier || onLocalBonus)) {
            val escape = escapeDirection(f, Bomb(f.cx, f.cy, f, f.range))
            if (escape >= 0) { f.wantBomb = true; f.wantDir = escape; return true }
        }
        if (carrier === f) { f.wantDir = -1; return true }
        val tx = local?.cx ?: carrier?.cellX ?: target.cx
        val ty = local?.cy ?: carrier?.cellY ?: target.cy
        if (tx == f.cellX && ty == f.cellY) { f.wantDir = -1; return true }
        val d = pathDirection(f, danger, true, allowBrickPlan = true) { x, y -> x == tx && y == ty }
        if (d >= 0) { f.wantDir = d; return true }
        return false
    }

    private fun think(f: Fighter, dt: Float) {
        if (f.moving) return
        val danger = dangerMap()
        val wasDue = f.thinkT <= dt || danger[f.cy*level.gridW+f.cx]
        thinkDecision(f, dt, danger)
        if (!wasDue) return
        if (f.wantBomb) f.aiStall = 0
        else if (f.wantDir < 0) f.aiStall = OriginalAi.failed(f.aiStall)

    }

    private fun thinkDecision(f: Fighter, dt: Float, danger: BooleanArray) {
        if (f.moving) return
        // Remote bombs have no countdown. Trigger once the owner is outside the affected cells.
        if (f.remote) {
            val owned=bombs.filter { it.owner===f }
            val current=f.cellY*level.gridW+f.cellX
            if (owned.isNotEmpty() && !danger[current]) f.wantDetonate=true
        }
        f.thinkT -= dt
        val w = level.gridW
        val here = f.cy * w + f.cx
        val diff = options.difficulty
        val bombChance = when (diff) { 0 -> 0.45f; 2 -> 0.95f; else -> 0.8f }
        val focus = when (diff) { 0 -> 0.6f; 2 -> 0.97f; else -> 0.85f }
        val canBomb = f.activeBombs < f.maxBombs && bombAt(f.cx, f.cy) == null &&
            level.cell(f.cx, f.cy) == Level.FREE && doorAt(f.cx, f.cy)?.open != false

        if (danger[here]) {
            val escape = escapeDirection(f)
            // Durante la fuga si può piazzare un'altra bomba utile, ma solo se rimane
            // una via di fuga temporizzata anche considerando la reazione a catena.
            if (escape >= 0 && canBomb && f.activeBombs > 0) {
                val test = Bomb(f.cx, f.cy, f, f.range)
                if (usefulBomb(f, test)) {
                    val withBomb = escapeDirection(f, test)
                    if (withBomb >= 0) { f.wantBomb = true; f.wantDir = withBomb; return }
                }
            }
            f.wantDir = if (escape >= 0) escape else pathDirection(f, danger, false) { x, y -> !danger[y * w + x] }
            return
        }
        if (f.thinkT > 0f) { f.wantDir = -1; return }
        // Original controller returns to decision state at cell centre, not after a random delay.
        f.thinkT = 1f / Original.TICKS_PER_SECOND

        // Domination: seek an unowned or enemy station before generic targets.
        if (domination && aiRandom.nextFloat() < focus) {
            val stationDir = pathDirection(f, danger, true, allowBrickPlan = true) { x, y ->
                spinners.any { it.cx == x && it.cy == y && it.owner?.team != f.team }
            }
            if (stationDir >= 0) { f.wantDir = stationDir; return }
        }

        if (ctf && thinkOriginalCtf(f, danger, canBomb)) return

        // Prima cerca i bonus utili, non una cassa indistinta alla stessa distanza.
        if (f.carrying == null) {
            val bonusDir = pathDirection(f, danger, true) { x, y -> bonuses.any { b ->
                b.cx == x && b.cy == y && b.hidden <= 0f && when (b.type) {
                    "bomb" -> f.maxBombs < 8
                    "fire" -> f.range < 8
                    "speed" -> f.speed < Original.SPEED_BONUS
                    "superfire", "fast", "pierce", "ghost" -> true
                    "remote" -> !f.remote
                    "kick" -> !f.kick
                    else -> false
                }
            } }
            if (bonusDir >= 0) { f.wantDir = bonusDir; return }
        }

        // Attacco anche in CTF (prima il ritorno anticipato lo rendeva spesso impossibile).
        if (canBomb && aiRandom.nextFloat() < bombChance) {
            val test = Bomb(f.cx, f.cy, f, f.range)
            if (usefulBomb(f, test)) {
                val escape = escapeDirection(f, test)
                if (escape >= 0) { f.wantBomb = true; f.wantDir = escape; return }
            }
        }

        val target = pathDirection(f, danger, true) { x, y ->
            (0..3).any { level.cell(x + DX[it], y + DY[it]) == Level.BRICK } ||
                fighters.any { o -> o !== f && o.alive && (!(ctf || domination) || o.team != f.team) && abs(o.cellX - x) + abs(o.cellY - y) <= 1 }
        }
        f.wantDir = if (target >= 0 && aiRandom.nextFloat() < focus) target else {
            val safe = (0..3).filter { walkableFor(f,f.cx + DX[it], f.cy + DY[it]) && !danger[(f.cy + DY[it]) * w + f.cx + DX[it]] }
            if (safe.isEmpty()) {
                if (f.kick) (0..3).firstOrNull { d -> bombAt(f.cx+DX[d],f.cy+DY[d])?.let { canSlide(it,d) } == true } ?: -1 else -1
            } else safe[aiRandom.nextInt(safe.size)]
        }
    }

    /** The presentation predicate is shared by the sprite and its ground contact. */
    internal fun brickVisibleAt(cx: Int, cy: Int): Boolean =
        when (level.cell(cx, cy)) {
            Level.BRICK -> true
            Level.FREE -> Original.regrowBlinkVisible(regrow[cy * level.gridW + cx])
            else -> false
        }

    private fun fighterVisible(f: Fighter): Boolean =
        f.invulnerable <= 0f || (time * 10).toInt() % 2 != 0

    // ---------------- disegno ----------------
    fun draw(c: Canvas, p: Paint, lightingEnabled: Boolean = false, fraction: Float = 1f,
             viewX: Float = 0f, viewY: Float = 0f,
             viewWidth: Float = level.gridW*16f, viewHeight: Float = level.gridH*16f) {
        val x0 = (viewX.toInt()/16-1).coerceAtLeast(0)
        val y0 = (viewY.toInt()/16-1).coerceAtLeast(0)
        val x1 = ((viewX+viewWidth).toInt()/16+2).coerceAtMost(level.gridW)
        val y1 = ((viewY+viewHeight).toInt()/16+2).coerceAtMost(level.gridH)
        fun visible(w: Walker) = w.x >= viewX-32 && w.x <= viewX+viewWidth+32 &&
            w.y >= viewY-32 && w.y <= viewY+viewHeight+32
        background.draw(c, p)
        val light = if (lightingEnabled) lighting else null
        light?.ground(c, this)
        light?.structureContact(c, this, x0, y0, x1, y1)
        val steel = light?.takeIf { it.respondsToSteel }
        for (cy in y0 until y1) for (cx in x0 until x1) {
            if (!brickVisibleAt(cx, cy)) continue
            if (steel == null) level.drawBrick(c, assets.tiles, cx, cy, p)
            else steel.drawBrick(c, cx, cy, p) { level.drawBrick(c, assets.tiles, cx, cy, it) }
        }
        light?.illuminate(c)
        val offset = if (paused || finished) 0f else fraction * FixedArenaClock.STEP_SECONDS
        light?.liveContacts(c) {
            light.aftermath(c,residue,offset)
            for (b in bombs) light.propContact(c,b.x,b.y+5f,6.2f,2.5f)
            for (a in aliens) if (a.alive && visible(a)) {
                val clip = OriginalCharacterMotion.enemyMovement(a.creatureType, a.dir, a.visualMoving)
                light.actorContact(c,assets.stageEnemyMovement(level,mode,a,clip.asset),clip.at(a.visualT),
                    a.renderX(fraction),a.renderY(fraction)-OriginalCharacterMotion.enemyYOffset(a.creatureType),a.renderY(fraction)+1.5f,5f)
            }
            for (f in fighters) if (f.alive && !f.out && visible(f) && fighterVisible(f)) {
                val clip = OriginalCharacterMotion.movement(f.character, f.dir, f.visualMoving)
                light.actorContact(c,assets.fighterMovement(level,mode,f,clip.asset),clip.at(f.poseTime),
                    f.renderX(fraction),(f.renderY(fraction) - 6f),f.renderY(fraction)+4f,5.2f)
            }
            for (b in bonuses) if (b.hidden <= 0f) light.propContact(c,b.cx*16+8f,b.cy*16+12f,4.9f,2.1f)
            for (k in keyItems) if (!k.taken && level.cell(k.cx,k.cy)!=Level.BRICK)
                light.propContact(c,k.cx*16+8f,k.cy*16+12f,4.4f,1.9f)
        }
        if (dustPuffs.isNotEmpty()) {
            footDustArt?.let { art ->
                for (puff in dustPuffs) {
                    val c0 = puff.contact
                    val f = (1f - puff.age/.23f).coerceIn(0f, 1f)
                    footDustPaint.alpha = (106f * f * f).toInt()
                    val drift = puff.age * 7f
                    art.draw(c, 0, c0.x - c0.dx*drift, c0.y - c0.dy*drift, footDustPaint)
                }
            }
        }
        for (bn in bonuses) if (bn.hidden <= 0f && bn.cx in x0 until x1 && bn.cy in y0 until y1) {
            val a = bonusAnims[bn.type] ?: continue
            // le lettere usano un frame fisso dell'animazione L-I-F-E
            val frame = if (bn.letter >= 0) bn.letter else (bn.t * 6f).toInt()
            val x = bn.cx * Level.CELL + 8f; val y = bn.cy * Level.CELL + 8f
            a.draw(c, frame, x, y, light?.propMaterial(p,x,y) ?: p)
        }
        for (k in keyItems) if (!k.taken && level.cell(k.cx, k.cy) != Level.BRICK) {
            val x = k.cx * Level.CELL + 8f; val y = k.cy * Level.CELL + 8f
            keyAnim.draw(c, (k.t * 8f).toInt(), x, y, light?.propMaterial(p,x,y) ?: p)
        }
        for (b in bases) {
            if (!ctf || !b.onGround) continue
            val col = teamColor[b.team]
            assets.tintedAnim(if (b.team == 0) "base_a" else "base_b", col)
                .draw(c, Original.ctfFlagFrame(b.t), b.cx * Level.CELL + 8f, b.cy * Level.CELL + 8f, p)
        }
        if (domination) for (sp in spinners) {
            val stationArt = sp.owner?.let { assets.tintedAnim("spinner", it.color) } ?: neutralStation
            stationArt.draw(c, (sp.t * 10f).toInt(), sp.x, sp.y, p)
        }
        for (d in doors) {
            val a = if (d.horizontal) doorH else doorV
            val frame = if (d.open) minOf((d.openT * 8f).toInt(), a.frames - 1) else 0
            val x = d.cx * Level.CELL + 8f; val y = d.cy * Level.CELL + 8f
            if (light == null) a.draw(c, frame, x, y, p) else light.drawGate(c,a,frame,x,y,d.horizontal,p)
        }
        for (b in bombs) {
            val anim = when (DeployedBombLook.select(b.remote, b.slideDir >= 0, keepRemoteMarker)) {
                DeployedBombLook.FUSE -> bombAnim
                DeployedBombLook.REMOTE -> remoteBombAnim
                DeployedBombLook.ROLLING -> kickedBombAnim
            }
            anim.draw(c,(b.animT*10f).toInt(),b.x,b.y,light?.material(p,b.x,b.y) ?: p)
        }
        for (fl in flames) {
            val a = flameAnims[fl.kind] ?: continue
            // Only the visual frame advances between fixed damage ticks.
            val age = fl.t + offset
            a.draw(c, (age / FLAME_TIME * a.frames).toInt().coerceAtMost(a.frames - 1),
                fl.cx * Level.CELL + 8f, fl.cy * Level.CELL + 8f, p)
        }
        if (flames.isNotEmpty()) light?.embers(c, flames,offset)
        for (e in effects) {
            val frame = e.frame
            if (e.anim === shockwaveAnim) e.anim.draw(c, frame, e.x, e.y, shockwavePaint)
            else e.anim.draw(c, frame, e.x, e.y, p)
        }
        // personaggi ordinati per profondità
        drawOrder.clear()
        for (alien in aliens) if (visible(alien)) drawOrder.add(alien)
        for (fighter in fighters) if (!fighter.out && visible(fighter)) drawOrder.add(fighter)
        // Stable sorting preserves alien-first draw order for equal y.
        drawOrder.sortWith(compareDrawY)
        for (w in drawOrder) {
            if (w is Alien) {
                val clip = OriginalCharacterMotion.enemyMovement(w.creatureType, w.dir, w.visualMoving)
                val art = assets.stageEnemyMovement(level, mode, w, clip.asset)
                val frame = clip.at(w.poseTime)
                val spriteY = w.renderY(fraction) - OriginalCharacterMotion.enemyYOffset(w.creatureType)
                if (light == null) art.draw(c, frame, w.renderX(fraction), spriteY, p)
                else light.drawActor(c, art, frame, w.renderX(fraction), spriteY, w.renderX(fraction), w.renderY(fraction), p)
            } else if (w is Fighter) {
                if (!w.alive) {
                    if (ctf && w.reappearT >= 0f) {
                        ctfReappear.draw(c, (w.reappearT * Original.TICKS_PER_SECOND / 2).toInt().coerceAtMost(8), w.renderX(fraction), w.renderY(fraction) - 5f, p)
                    } else if (w.dyingT >= 0f) {
                        val clip = OriginalCharacterMotion.death(w.character)
                        assets.fighterDeath(level, mode, w, clip.asset).draw(c, clip.at(w.dyingT, false), w.renderX(fraction), (w.renderY(fraction) - 6f),
                            light?.propMaterial(p,w.renderX(fraction),w.renderY(fraction)) ?: p)
                    }
                    continue
                }
                if (fighterVisible(w)) {
                    val clip = OriginalCharacterMotion.movement(w.character, w.dir, w.visualMoving)
                    val art = assets.fighterMovement(level, mode, w, clip.asset)
                    val frame = clip.at(w.poseTime)
                    if (light == null) art.draw(c, frame, w.renderX(fraction), (w.renderY(fraction) - 6f), p)
                    else light.drawActor(c, art, frame, w.renderX(fraction), (w.renderY(fraction) - 6f), w.renderX(fraction), w.renderY(fraction), p)
                }
                w.carrying?.let { b -> assets.tintedAnim("flag", teamColor[b.team]).draw(c, Original.ctfFlagFrame(b.t, w.dir), w.renderX(fraction) + 4f, w.renderY(fraction) - 14f, p) }
            }
        }
    }

    companion object {
        const val DOMINATION_POINT_SECONDS = Original.DOMINATION_TICKS / Original.TICKS_PER_SECOND
        const val FLAME_TIME = 0.7f
        // Keep the port's existing delay; exact original chain delay is not yet evidenced.
        private const val CHAIN_DELAY_SECONDS = 0.05f
        const val SHOCKWAVE_FPS = 16f
    }
}
