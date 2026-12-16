package com.stephen.chess

import kotlin.math.abs

// ============ 常量与棋子编码 ============
const val R_KING = 8
const val R_ADV = 9
const val R_ELE = 10
const val R_HORSE = 11
const val R_ROOK = 12
const val R_CANNON = 13
const val R_PAWN = 14
const val B_KING = 16
const val B_ADV = 17
const val B_ELE = 18
const val B_HORSE = 19
const val B_ROOK = 20
const val B_CANNON = 21
const val B_PAWN = 22
const val COLOR_RED = 8
const val COLOR_BLACK = 16
const val CONTEMPT = 40

const val MAX_MOVES = 128
const val MAX_PLY = 512

val PIECE_CHAR = intArrayOf(
    0, 0, 0, 0, 0, 0, 0, 0,
    '帥'.code, '仕'.code, '相'.code, '馬'.code, '車'.code, '炮'.code, '兵'.code, 0,
    '將'.code, '士'.code, '象'.code, '馬'.code, '車'.code, '炮'.code, '卒'.code
)

fun SRC(m: Int): Int = (m ushr 8) and 0xFF
fun DST(m: Int): Int = m and 0xFF
fun MOVE(s: Int, d: Int): Int = ((s and 0xFF) shl 8) or (d and 0xFF)

// ============ 预生成表（只算一次）============
object Tables {
    val VAL = IntArray(23)
    val PST_FLAT = IntArray(23 * 90)
    val ZOBRIST = IntArray(23 * 90)
    val ZOBRIST_SIDE: Int

    val RAY4: Array<Array<IntArray>>
    val HORSE_ATK: Array<IntArray>   // 每格 [from, leg, ...]
    val ELE_ATK: Array<IntArray>     // 每格 [from, eye, ...]
    val ADV_ATK: Array<IntArray>     // 每格 [from, ...]
    val MOB_HORSE: Array<IntArray>   // 每格 [to, leg, ...]

    val ELE_D = intArrayOf(-20, -16, 16, 20)
    val ELE_EYE = intArrayOf(-10, -8, 8, 10)
    val ELE_DR = intArrayOf(-2, -2, 2, 2)
    val ELE_DC = intArrayOf(-2, 2, -2, 2)
    val ADV_OFFS = intArrayOf(-10, -8, 8, 10)
    val KING_OFFS = intArrayOf(-9, 9, -1, 1)

    init {
        VAL[R_KING] = 10000; VAL[R_ADV] = 120; VAL[R_ELE] = 120; VAL[R_HORSE] = 400
        VAL[R_ROOK] = 900; VAL[R_CANNON] = 450; VAL[R_PAWN] = 50
        VAL[B_KING] = 10000; VAL[B_ADV] = 120; VAL[B_ELE] = 120; VAL[B_HORSE] = 400
        VAL[B_ROOK] = 900; VAL[B_CANNON] = 450; VAL[B_PAWN] = 50

        val pstPawn = intArrayOf(
            9, 9, 9, 11, 13, 11, 9, 9, 9,
            19, 24, 34, 40, 40, 40, 34, 24, 19,
            7, 12, 16, 18, 18, 18, 16, 12, 7,
            7, 10, 13, 15, 15, 15, 13, 10, 7,
            5, 5, 5, 5, 5, 5, 5, 5, 5,
            0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0
        )
        val pstRook = intArrayOf(
            14, 14, 12, 18, 16, 18, 12, 14, 14,
            16, 20, 18, 24, 26, 24, 18, 20, 16,
            12, 12, 12, 18, 18, 18, 12, 12, 12,
            12, 18, 16, 22, 22, 22, 16, 18, 12,
            12, 14, 12, 18, 18, 18, 12, 14, 12,
            12, 16, 14, 20, 20, 20, 14, 16, 12,
            6, 10, 8, 14, 14, 14, 8, 10, 6,
            4, 8, 6, 14, 12, 14, 6, 8, 4,
            8, 4, 8, 16, 8, 16, 8, 4, 8,
            -2, 10, 6, 14, 12, 14, 6, 10, -2
        )
        val pstHorse = intArrayOf(
            4, 8, 16, 12, 4, 12, 16, 8, 4,
            4, 10, 28, 16, 8, 16, 28, 10, 4,
            12, 14, 16, 20, 18, 20, 16, 14, 12,
            8, 24, 18, 24, 20, 24, 18, 24, 8,
            6, 16, 14, 18, 16, 18, 14, 16, 6,
            4, 12, 16, 14, 12, 14, 16, 12, 4,
            2, 6, 8, 6, 10, 6, 8, 6, 2,
            4, 2, 6, 4, 4, 4, 6, 2, 4,
            0, 2, 4, 4, 4, 4, 4, 2, 0,
            0, -4, 0, 0, 0, 0, 0, -4, 0
        )
        val pstCannon = intArrayOf(
            6, 4, 0, -10, -12, -10, 0, 4, 6,
            2, 2, 0, -4, -14, -4, 0, 2, 2,
            2, 2, 0, -10, -8, -10, 0, 2, 2,
            0, 0, -2, 4, 10, 4, -2, 0, 0,
            0, 0, 0, 2, 4, 2, 0, 0, 0,
            -2, 0, 4, 2, 6, 2, 4, 0, -2,
            0, 0, 0, 2, 4, 2, 0, 0, 0,
            4, 0, 8, 6, 10, 6, 8, 0, 4,
            0, 2, 4, 6, 6, 6, 4, 2, 0,
            0, 0, 2, 6, 6, 6, 2, 0, 0
        )
        val pstAdv = IntArray(90)
        for (i in intArrayOf(76, 84, 86)) pstAdv[i] = 20
        val pstEle = IntArray(90)
        for (i in intArrayOf(47, 51, 63, 65, 67, 71, 83, 87)) pstEle[i] = 20
        val pstKing = IntArray(90)
        for (i in intArrayOf(84, 85, 86, 75, 76, 77)) pstKing[i] = 10

        val rps = intArrayOf(R_PAWN, R_ROOK, R_HORSE, R_CANNON, R_ADV, R_ELE, R_KING)
        val tbls = arrayOf(pstPawn, pstRook, pstHorse, pstCannon, pstAdv, pstEle, pstKing)
        for (ti in rps.indices) {
            val rp = rps[ti]
            val tbl = tbls[ti]
            for (i in 0 until 90) {
                PST_FLAT[rp * 90 + i] = tbl[i]
                PST_FLAT[(rp + 8) * 90 + i] = tbl[89 - i]
            }
        }

        val rng = java.util.Random(0x5EED1234L)
        for (i in ZOBRIST.indices) ZOBRIST[i] = rng.nextInt()
        ZOBRIST_SIDE = rng.nextInt()

        // 马的 8 个方向：d = 目标偏移，leg = 马腿偏移
        val horseSteps = intArrayOf(-19, -9, -17, -9, 17, 9, 19, 9, -11, -1, 7, -1, -7, 1, 11, 1)

        RAY4 = Array(90) { sq ->
            val r = sq / 9
            val c = sq % 9
            Array(4) { dir ->
                when (dir) {
                    0 -> IntArray(c) { k -> r * 9 + (c - 1 - k) }
                    1 -> IntArray(8 - c) { k -> r * 9 + (c + 1 + k) }
                    2 -> IntArray(r) { k -> (r - 1 - k) * 9 + c }
                    else -> IntArray(9 - r) { k -> (r + 1 + k) * 9 + c }
                }
            }
        }

        HORSE_ATK = Array(90) { sq ->
            val r = sq / 9
            val c = sq % 9
            val list = ArrayList<Int>(16)
            var i = 0
            while (i < horseSteps.size) {
                val d = horseSteps[i]
                val legOff = horseSteps[i + 1]
                val from = sq - d
                if (from in 0..89) {
                    val fr = from / 9
                    val fc = from % 9
                    val ok = (abs(fr - r) == 1 && abs(fc - c) == 2) || (abs(fr - r) == 2 && abs(fc - c) == 1)
                    if (ok) {
                        val leg = from + legOff
                        if (leg in 0..89) {
                            list.add(from); list.add(leg)
                        }
                    }
                }
                i += 2
            }
            list.toIntArray()
        }

        MOB_HORSE = Array(90) { sq ->
            val r = sq / 9
            val c = sq % 9
            val list = ArrayList<Int>(16)
            var i = 0
            while (i < horseSteps.size) {
                val d = horseSteps[i]
                val legOff = horseSteps[i + 1]
                val to = sq + d
                if (to in 0..89) {
                    val tr = to / 9
                    val tc = to % 9
                    val ok = (abs(tr - r) == 1 && abs(tc - c) == 2) || (abs(tr - r) == 2 && abs(tc - c) == 1)
                    if (ok) {
                        val leg = sq + legOff
                        if (leg in 0..89) {
                            list.add(to); list.add(leg)
                        }
                    }
                }
                i += 2
            }
            list.toIntArray()
        }

        ELE_ATK = Array(90) { sq ->
            val r = sq / 9
            val c = sq % 9
            val list = ArrayList<Int>(8)
            for (i in 0 until 4) {
                val from = sq - ELE_D[i]
                if (from !in 0..89) continue
                val fr = from / 9
                val fc = from % 9
                if (abs(fr - r) != 2 || abs(fc - c) != 2) continue
                val eye = sq - ELE_EYE[i]
                if (eye in 0..89) {
                    list.add(from); list.add(eye)
                }
            }
            list.toIntArray()
        }

        ADV_ATK = Array(90) { sq ->
            val r = sq / 9
            val c = sq % 9
            val list = ArrayList<Int>(4)
            for (o in ADV_OFFS) {
                val from = sq - o
                if (from !in 0..89) continue
                val fr = from / 9
                val fc = from % 9
                if (abs(fr - r) != 1 || abs(fc - c) != 1) continue
                list.add(from)
            }
            list.toIntArray()
        }
    }
}

// ============ 置换表（4 路组相联）============
object TT {
    const val BUCKET_COUNT = 1 shl 18
    const val SIZE = BUCKET_COUNT * 4
    const val NO_HIT = Int.MIN_VALUE
    const val FLAG_EXACT = 0
    const val FLAG_LOWER = 1
    const val FLAG_UPPER = 2

    val keys = IntArray(SIZE)
    val scores = IntArray(SIZE)
    val depths = ByteArray(SIZE)
    val flags = ByteArray(SIZE)
    val moves = IntArray(SIZE)

    fun clear() {
        keys.fill(0)
        depths.fill(0)
    }

    fun probe(hash: Int, depth: Int, alpha: Int, beta: Int): Int {
        val bucket = (hash and (BUCKET_COUNT - 1)) shl 2
        for (i in 0..3) {
            val idx = bucket + i
            if (keys[idx] == hash) {
                val d = depths[idx].toInt()
                if (d >= depth) {
                    val sc = scores[idx]
                    val f = flags[idx].toInt()
                    if (f == FLAG_EXACT) return sc
                    if (f == FLAG_LOWER && sc <= alpha) return alpha
                    if (f == FLAG_UPPER && sc >= beta) return beta
                }
                return NO_HIT
            }
        }
        return NO_HIT
    }

    fun getMove(hash: Int): Int {
        val bucket = (hash and (BUCKET_COUNT - 1)) shl 2
        for (i in 0..3) if (keys[bucket + i] == hash) return moves[bucket + i]
        return 0
    }

    fun store(hash: Int, depth: Int, score: Int, flag: Int, move: Int) {
        val bucket = (hash and (BUCKET_COUNT - 1)) shl 2
        var replaceIdx = -1
        var minDepth = 1000
        for (i in 0..3) {
            val idx = bucket + i
            if (keys[idx] == hash) {
                if (depth >= depths[idx].toInt()) {
                    keys[idx] = hash
                    depths[idx] = depth.toByte()
                    scores[idx] = score
                    flags[idx] = flag.toByte()
                    moves[idx] = move
                }
                return
            }
            if (keys[idx] == 0) {
                replaceIdx = idx
                break
            }
            if (depths[idx].toInt() < minDepth) {
                minDepth = depths[idx].toInt()
                replaceIdx = idx
            }
        }
        if (replaceIdx != -1) {
            keys[replaceIdx] = hash
            depths[replaceIdx] = depth.toByte()
            scores[replaceIdx] = score
            flags[replaceIdx] = flag.toByte()
            moves[replaceIdx] = move
        }
    }
}

class SearchResult(val move: Int, val score: Int)

// ============ 引擎（标准象棋）============
class Engine {
    private val VAL = Tables.VAL
    private val PST_FLAT = Tables.PST_FLAT
    private val ZOBRIST = Tables.ZOBRIST
    private val ZOBRIST_SIDE = Tables.ZOBRIST_SIDE
    private val RAY4 = Tables.RAY4
    private val HORSE_ATK = Tables.HORSE_ATK
    private val ELE_ATK = Tables.ELE_ATK
    private val ADV_ATK = Tables.ADV_ATK
    private val MOB_HORSE = Tables.MOB_HORSE
    private val ELE_D = Tables.ELE_D
    private val ELE_EYE = Tables.ELE_EYE
    private val ELE_DR = Tables.ELE_DR
    private val ELE_DC = Tables.ELE_DC
    private val ADV_OFFS = Tables.ADV_OFFS
    private val KING_OFFS = Tables.KING_OFFS

    val board = IntArray(90)
    var color = COLOR_RED

    val killer = Array(256) { IntArray(2) }
    val history = IntArray(65536)

    val moveBufs = Array(MAX_PLY) { IntArray(MAX_MOVES) }
    val sortKeys = Array(MAX_PLY) { IntArray(MAX_MOVES) }
    val sortOrd = Array(MAX_PLY) { IntArray(MAX_MOVES) }

    // 搜索内部 undo 信息（按 ply 存放，仅搜索/试走使用；对局层 undo 由 UI 另存记录）
    private val uS = IntArray(MAX_PLY)
    private val uD = IntArray(MAX_PLY)
    private val uCap = IntArray(MAX_PLY)
    private val uPc = IntArray(MAX_PLY)

    var nodes = 0
    var timeLimit = 1000L
    var startTime = 0L
    var stop = false

    val hashHistory = IntArray(1024)
    var hhLen = 0
    val checkHistory = BooleanArray(1024)
    var chLen = 0

    var ply = 0
    var maxDepthReached = 0
    var currentHash = 0
    var currentRedScore = 0
    var currentBlackScore = 0
    var redKingPos = -1
    var blackKingPos = -1

    private var gameHistory: ArrayList<Int> = ArrayList()
    private var gameHashSet: HashSet<Int> = HashSet()

    // ---------- 初始局面 ----------
    fun setupInitial() {
        board.fill(0)
        val backB = intArrayOf(B_ROOK, B_HORSE, B_ELE, B_ADV, B_KING, B_ADV, B_ELE, B_HORSE, B_ROOK)
        val backR = intArrayOf(R_ROOK, R_HORSE, R_ELE, R_ADV, R_KING, R_ADV, R_ELE, R_HORSE, R_ROOK)
        for (c in 0..8) {
            board[c] = backB[c]
            board[81 + c] = backR[c]
        }
        board[2 * 9 + 1] = B_CANNON
        board[2 * 9 + 7] = B_CANNON
        board[7 * 9 + 1] = R_CANNON
        board[7 * 9 + 7] = R_CANNON
        var c = 0
        while (c < 9) {
            board[3 * 9 + c] = B_PAWN
            board[6 * 9 + c] = R_PAWN
            c += 2
        }
        color = COLOR_RED
        redKingPos = 85
        blackKingPos = 4
        currentHash = getHash()
        currentRedScore = 0
        currentBlackScore = 0
        for (i in 0 until 90) {
            val p = board[i]
            if (p != 0) {
                val v = VAL[p] + PST_FLAT[p * 90 + i]
                if ((p and COLOR_RED) != 0) currentRedScore += v else currentBlackScore += v
            }
        }
        hhLen = 0
        chLen = 0
        ply = 0
    }

    fun setGameHistory(history: List<Int>) {
        gameHistory = ArrayList(history)
        gameHashSet = HashSet(history)
    }

    fun getBoardHash(): Int = currentHash

    fun getHash(): Int {
        var h = 0
        if (color == COLOR_BLACK) h = h xor ZOBRIST_SIDE
        for (i in 0 until 90) {
            val p = board[i]
            if (p != 0) h = h xor ZOBRIST[p * 90 + i]
        }
        return h
    }

    fun getKingPos(col: Int): Int = if (col == COLOR_RED) redKingPos else blackKingPos

    // ---------- 攻击判定 ----------
    fun isAttacked(sq: Int, enemy: Int): Boolean {
        val rays = RAY4[sq]
        for (ri in 0..3) {
            val ray = rays[ri]
            val len = ray.size
            var k = 0
            while (k < len && board[ray[k]] == 0) k++
            if (k >= len) continue
            val first = ray[k]
            val p = board[first]
            if ((p and enemy) != 0) {
                if (p == R_ROOK || p == B_ROOK) return true
            }
            k++
            while (k < len && board[ray[k]] == 0) k++
            if (k < len) {
                val second = ray[k]
                val p2 = board[second]
                if ((p2 and enemy) != 0) {
                    if (p2 == R_CANNON || p2 == B_CANNON) return true
                }
            }
        }
        val hs = HORSE_ATK[sq]
        var i = 0
        while (i < hs.size) {
            val from = hs[i]
            val leg = hs[i + 1]
            val p = board[from]
            if (p != 0 && (p and enemy) != 0 && board[leg] == 0) {
                if (p == R_HORSE || p == B_HORSE) return true
            }
            i += 2
        }
        val es = ELE_ATK[sq]
        i = 0
        while (i < es.size) {
            val from = es[i]
            val eye = es[i + 1]
            val p = board[from]
            if (p != 0 && (p and enemy) != 0 && board[eye] == 0) {
                if (p == R_ELE || p == B_ELE) return true
            }
            i += 2
        }
        val asArr = ADV_ATK[sq]
        for (j in asArr.indices) {
            val from = asArr[j]
            val p = board[from]
            if (p != 0 && (p and enemy) != 0) {
                if (p == R_ADV || p == B_ADV) return true
            }
        }
        val r = sq / 9
        val c = sq % 9
        if (enemy == COLOR_RED) {
            if (sq + 9 < 90 && board[sq + 9] == R_PAWN) return true
            if (r < 5) {
                if (c > 0 && board[sq - 1] == R_PAWN) return true
                if (c < 8 && board[sq + 1] == R_PAWN) return true
            }
        } else {
            if (sq - 9 >= 0 && board[sq - 9] == B_PAWN) return true
            if (r > 4) {
                if (c > 0 && board[sq - 1] == B_PAWN) return true
                if (c < 8 && board[sq + 1] == B_PAWN) return true
            }
        }
        return false
    }

    fun kingsFaceToFace(): Boolean {
        val k1 = redKingPos
        val k2 = blackKingPos
        if (k1 < 0 || k2 < 0) return false
        if ((k1 % 9) != (k2 % 9)) return false
        var i = minOf(k1, k2) + 9
        val end = maxOf(k1, k2)
        while (i < end) {
            if (board[i] != 0) return false
            i += 9
        }
        return true
    }

    fun inCheckNow(): Boolean {
        val k = getKingPos(color)
        val enemy = if (color == COLOR_RED) COLOR_BLACK else COLOR_RED
        return k >= 0 && isAttacked(k, enemy)
    }

    // ---------- 走法生成 ----------
    // 生成伪合法走子，返回数量；着法写在 moveBufs[ply] 中（用前先记下当时的 ply）
    fun generateMoves(onlyCaptures: Boolean = false): Int {
        val buf = moveBufs[ply]
        var n = 0
        val self = color
        val enemy = if (self == COLOR_RED) COLOR_BLACK else COLOR_RED

        for (src in 0 until 90) {
            val p = board[src]
            if (p == 0 || (p and self) == 0) continue
            val r = src / 9
            val c = src % 9
            when (p) {
                R_ROOK, B_ROOK -> {
                    val rays = RAY4[src]
                    for (ri in 0..3) {
                        val ray = rays[ri]
                        for (k in ray.indices) {
                            val dst = ray[k]
                            val t = board[dst]
                            if (t == 0) {
                                if (!onlyCaptures) buf[n++] = MOVE(src, dst)
                                continue
                            }
                            if ((t and enemy) != 0) buf[n++] = MOVE(src, dst)
                            break
                        }
                    }
                }
                R_CANNON, B_CANNON -> {
                    val rays = RAY4[src]
                    for (ri in 0..3) {
                        val ray = rays[ri]
                        var jump = false
                        for (k in ray.indices) {
                            val dst = ray[k]
                            val t = board[dst]
                            if (t == 0) {
                                if (!jump && !onlyCaptures) buf[n++] = MOVE(src, dst)
                                continue
                            }
                            if (jump) {
                                if ((t and enemy) != 0) buf[n++] = MOVE(src, dst)
                                break
                            }
                            jump = true
                        }
                    }
                }
                R_HORSE, B_HORSE -> {
                    val hm = MOB_HORSE[src]
                    var k = 0
                    while (k < hm.size) {
                        val to = hm[k]
                        val leg = hm[k + 1]
                        if (board[leg] == 0) {
                            val tgt = board[to]
                            if (tgt == 0) {
                                if (!onlyCaptures) buf[n++] = MOVE(src, to)
                            } else if ((tgt and enemy) != 0) {
                                buf[n++] = MOVE(src, to)
                            }
                        }
                        k += 2
                    }
                }
                R_ELE, B_ELE -> {
                    for (oi in 0..3) {
                        val tr = r + ELE_DR[oi]
                        val tc = c + ELE_DC[oi]
                        if (tr in 0..9 && tc in 0..8) {
                            if ((p == R_ELE && tr < 5) || (p == B_ELE && tr > 4)) continue
                            if (board[src + ELE_EYE[oi]] == 0) {
                                val dst = src + ELE_D[oi]
                                val tgt = board[dst]
                                if (tgt == 0) {
                                    if (!onlyCaptures) buf[n++] = MOVE(src, dst)
                                } else if ((tgt and enemy) != 0) {
                                    buf[n++] = MOVE(src, dst)
                                }
                            }
                        }
                    }
                }
                R_ADV, B_ADV -> {
                    for (oi in ADV_OFFS.indices) {
                        val o = ADV_OFFS[oi]
                        val dr2 = if (o < 0) -1 else 1
                        val dc2 = if (o == -8 || o == 10) 1 else -1
                        val tr = r + dr2
                        val tc = c + dc2
                        if (tr < 0 || tr > 9 || tc < 0 || tc > 8) continue
                        if (tc < 3 || tc > 5) continue
                        if ((p == R_ADV && tr < 7) || (p == B_ADV && tr > 2)) continue
                        val to = tr * 9 + tc
                        val tgt = board[to]
                        if (tgt == 0) {
                            if (!onlyCaptures) buf[n++] = MOVE(src, to)
                        } else if ((tgt and enemy) != 0) {
                            buf[n++] = MOVE(src, to)
                        }
                    }
                }
                R_KING, B_KING -> {
                    for (o in KING_OFFS) {
                        val to = src + o
                        if (to in 0..89 && abs((to % 9) - c) <= 1) {
                            val dr = to / 9
                            val dc = to % 9
                            if (dc < 3 || dc > 5) continue
                            if ((p == R_KING && dr < 7) || (p == B_KING && dr > 2)) continue
                            val tgt = board[to]
                            if (tgt == 0) {
                                if (!onlyCaptures) buf[n++] = MOVE(src, to)
                            } else if ((tgt and enemy) != 0) {
                                buf[n++] = MOVE(src, to)
                            }
                        }
                    }
                }
                R_PAWN, B_PAWN -> {
                    val forward = if ((p and COLOR_RED) != 0) -9 else 9
                    val to = src + forward
                    if (to in 0..89) {
                        val tgt = board[to]
                        if (tgt == 0) {
                            if (!onlyCaptures) buf[n++] = MOVE(src, to)
                        } else if ((tgt and enemy) != 0) {
                            buf[n++] = MOVE(src, to)
                        }
                    }
                    val crossed = if ((p and COLOR_RED) != 0) (r <= 4) else (r >= 5)
                    if (crossed) {
                        if (c > 0) {
                            val dst = src - 1
                            val tgt = board[dst]
                            if (tgt == 0) {
                                if (!onlyCaptures) buf[n++] = MOVE(src, dst)
                            } else if ((tgt and enemy) != 0) {
                                buf[n++] = MOVE(src, dst)
                            }
                        }
                        if (c < 8) {
                            val dst = src + 1
                            val tgt = board[dst]
                            if (tgt == 0) {
                                if (!onlyCaptures) buf[n++] = MOVE(src, dst)
                            } else if ((tgt and enemy) != 0) {
                                buf[n++] = MOVE(src, dst)
                            }
                        }
                    }
                }
            }
        }
        return n
    }

    // ---------- 走子 / 悔子 ----------
    fun makeMoveRaw(move: Int) {
        val s = SRC(move)
        val d = DST(move)
        val cap = board[d]
        val pc = board[s]
        val p = ply
        uS[p] = s
        uD[p] = d
        uCap[p] = cap
        uPc[p] = pc

        currentHash = currentHash xor ZOBRIST[pc * 90 + s]
        if (cap != 0) currentHash = currentHash xor ZOBRIST[cap * 90 + d]
        currentHash = currentHash xor ZOBRIST[pc * 90 + d]
        currentHash = currentHash xor ZOBRIST_SIDE

        val valSrc = VAL[pc] + PST_FLAT[pc * 90 + s]
        if ((pc and COLOR_RED) != 0) currentRedScore -= valSrc else currentBlackScore -= valSrc
        if (cap != 0) {
            val valCap = VAL[cap] + PST_FLAT[cap * 90 + d]
            if ((cap and COLOR_RED) != 0) currentRedScore -= valCap else currentBlackScore -= valCap
        }
        val valDst = VAL[pc] + PST_FLAT[pc * 90 + d]
        if ((pc and COLOR_RED) != 0) currentRedScore += valDst else currentBlackScore += valDst

        board[d] = pc
        board[s] = 0
        if (pc == R_KING) redKingPos = d else if (pc == B_KING) blackKingPos = d
        color = if (color == COLOR_RED) COLOR_BLACK else COLOR_RED
        ply++
    }

    private fun undoFields(s: Int, d: Int, pc: Int, cap: Int) {
        currentHash = currentHash xor ZOBRIST_SIDE
        currentHash = currentHash xor ZOBRIST[pc * 90 + d]
        if (cap != 0) currentHash = currentHash xor ZOBRIST[cap * 90 + d]
        currentHash = currentHash xor ZOBRIST[pc * 90 + s]

        val valDst = VAL[pc] + PST_FLAT[pc * 90 + d]
        if ((pc and COLOR_RED) != 0) currentRedScore -= valDst else currentBlackScore -= valDst
        if (cap != 0) {
            val valCap = VAL[cap] + PST_FLAT[cap * 90 + d]
            if ((cap and COLOR_RED) != 0) currentRedScore += valCap else currentBlackScore += valCap
        }
        val valSrc = VAL[pc] + PST_FLAT[pc * 90 + s]
        if ((pc and COLOR_RED) != 0) currentRedScore += valSrc else currentBlackScore += valSrc

        board[s] = pc
        board[d] = cap
        if (pc == R_KING) redKingPos = s else if (pc == B_KING) blackKingPos = s
        color = if (color == COLOR_RED) COLOR_BLACK else COLOR_RED
        ply--
    }

    fun undoMoveRaw() {
        val p = ply - 1
        undoFields(uS[p], uD[p], uPc[p], uCap[p])
    }

    // 搜索内部：带重复历史
    fun makeMove(move: Int) {
        val before = currentHash
        makeMoveRaw(move)
        if (hhLen < hashHistory.size) {
            hashHistory[hhLen++] = before
            checkHistory[chLen++] = false
        }
    }

    fun undoMove() {
        undoMoveRaw()
        if (hhLen > 0) hhLen--
        if (chLen > 0) chLen--
    }

    // 对局层：makeMoveRaw 即可；undo 由 UI 保存的 (s,d,pc,cap) 调用此函数
    fun makeGameMove(move: Int) = makeMoveRaw(move)

    fun undoGameMove(s: Int, d: Int, pc: Int, cap: Int) = undoFields(s, d, pc, cap)

    fun isLegalAfterMove(move: Int): Boolean {
        val dCap = board[DST(move)]
        val capturesKing = dCap == R_KING || dCap == B_KING
        makeMoveRaw(move)
        val kingsFace = kingsFaceToFace()
        val myKingPos = if (color == COLOR_RED) blackKingPos else redKingPos
        val inCheck = isAttacked(myKingPos, color)
        undoMoveRaw()
        if (!capturesKing && kingsFace) return false
        return !inCheck
    }

    // ---------- 评估 ----------
    fun evaluate(light: Boolean = false): Int {
        var redScore = currentRedScore
        var blackScore = currentBlackScore
        var rAdv = 0
        var rEle = 0
        var bAdv = 0
        var bEle = 0
        var rAttackingUnits = 0
        var bAttackingUnits = 0

        for (i in 0 until 90) {
            val p = board[i]
            if (p == 0) continue
            if ((p and COLOR_RED) != 0) {
                if (p == R_ADV) rAdv++
                if (p == R_ELE) rEle++
                if (i < 45 && (p == R_ROOK || p == R_HORSE || p == R_CANNON)) rAttackingUnits++

                if (!light) {
                    if (p == R_ROOK) {
                        val rays = RAY4[i]
                        for (ri in 0..3) {
                            val ray = rays[ri]
                            for (k in ray.indices) {
                                redScore += 1
                                if (board[ray[k]] != 0) break
                            }
                        }
                    } else if (p == R_HORSE) {
                        val hm = MOB_HORSE[i]
                        var k = 0
                        while (k < hm.size) {
                            if (board[hm[k + 1]] == 0) redScore += 12
                            k += 2
                        }
                    }
                }
                if (p == R_PAWN) {
                    val c = i % 9
                    if (c > 0 && board[i - 1] == R_PAWN) redScore += 20
                    if (c < 8 && board[i + 1] == R_PAWN) redScore += 20
                    if (i < 27 && c in 3..5) redScore += 30
                }
            } else {
                if (p == B_ADV) bAdv++
                if (p == B_ELE) bEle++
                if (i > 44 && (p == B_ROOK || p == B_HORSE || p == B_CANNON)) bAttackingUnits++

                if (!light) {
                    if (p == B_ROOK) {
                        val rays = RAY4[i]
                        for (ri in 0..3) {
                            val ray = rays[ri]
                            for (k in ray.indices) {
                                blackScore += 1
                                if (board[ray[k]] != 0) break
                            }
                        }
                    } else if (p == B_HORSE) {
                        val hm = MOB_HORSE[i]
                        var k = 0
                        while (k < hm.size) {
                            if (board[hm[k + 1]] == 0) blackScore += 12
                            k += 2
                        }
                    }
                }
                if (p == B_PAWN) {
                    val c = i % 9
                    if (c > 0 && board[i - 1] == B_PAWN) blackScore += 20
                    if (c < 8 && board[i + 1] == B_PAWN) blackScore += 20
                    if (i > 62 && c in 3..5) blackScore += 30
                }
            }
        }

        redScore += rAdv * 20 + rEle * 20
        blackScore += bAdv * 20 + bEle * 20

        val rDeficit = (2 - rAdv) * 2 + (2 - rEle)
        val bDeficit = (2 - bAdv) * 2 + (2 - bEle)
        if (bAttackingUnits > 0) redScore -= rDeficit * 40
        if (rAttackingUnits > 0) blackScore -= bDeficit * 40

        val score = redScore - blackScore
        return if (color == COLOR_RED) score else -score
    }

    // ---------- 开局库 ----------
    fun getOpeningMove(): Int {
        var cand = 0
        if (gameHistory.size == 0 && color == COLOR_RED) {
            val moves = intArrayOf(MOVE(70, 67), MOVE(64, 67), MOVE(82, 65), MOVE(88, 69), MOVE(83, 67), MOVE(87, 67))
            cand = moves[(Math.random() * moves.size).toInt()]
        } else if (gameHistory.size == 1 && color == COLOR_BLACK) {
            if (board[67] == R_CANNON) {
                val moves = intArrayOf(MOVE(7, 24), MOVE(1, 20), MOVE(25, 22), MOVE(19, 22))
                cand = moves[(Math.random() * moves.size).toInt()]
            } else if (board[65] == R_HORSE || board[69] == R_HORSE) {
                val moves = intArrayOf(MOVE(7, 24), MOVE(1, 20), MOVE(25, 22))
                cand = moves[(Math.random() * moves.size).toInt()]
            } else {
                val moves = intArrayOf(MOVE(7, 24), MOVE(1, 20))
                cand = moves[(Math.random() * moves.size).toInt()]
            }
        }
        if (cand != 0) {
            val n = generateMoves(false)
            val buf = moveBufs[ply]
            for (i in 0 until n) {
                if (buf[i] == cand && isLegalAfterMove(cand)) return cand
            }
        }
        return 0
    }

    // ---------- 排序辅助 ----------
    private fun sortDesc(ord: IntArray, keys: IntArray, n: Int) {
        for (i in 1 until n) {
            val x = ord[i]
            val kx = keys[x]
            var j = i - 1
            while (j >= 0 && keys[ord[j]] < kx) {
                ord[j + 1] = ord[j]
                j--
            }
            ord[j + 1] = x
        }
    }

    // ---------- 静态搜索 ----------
    fun quiescence(alphaIn: Int, beta: Int): Int {
        var alpha = alphaIn
        if (stop) return alpha
        nodes++
        if ((nodes and 65535) == 0) {
            if (System.currentTimeMillis() - startTime > timeLimit) stop = true
        }
        if (nodes > 20000000) stop = true
        if (stop) return alpha
        if (ply > 100) return evaluate(true)

        val stand = evaluate(true)
        if (stand >= beta) return beta
        if (stand < alpha - 900) return alpha
        if (stand > alpha) alpha = stand

        val plyHere = ply
        val moves = moveBufs[plyHere]
        val nMv = generateMoves(true)
        val sKeys = sortKeys[plyHere]
        val sOrd = sortOrd[plyHere]
        for (i in 0 until nMv) {
            val mv = moves[i]
            val dst = DST(mv)
            sKeys[i] = VAL[board[dst]] * 10 - VAL[board[SRC(mv)]]
            sOrd[i] = i
        }
        if (nMv > 1) sortDesc(sOrd, sKeys, nMv)

        for (oi in 0 until nMv) {
            val mv = moves[sOrd[oi]]
            val dst = DST(mv)
            val cap = board[dst]
            if (cap != R_KING && cap != B_KING && stand + VAL[cap] + 150 <= alpha) continue
            makeMove(mv)
            val kingSq = if (color == COLOR_RED) blackKingPos else redKingPos
            if (!(cap == R_KING || cap == B_KING) &&
                (kingsFaceToFace() || isAttacked(kingSq, color))
            ) {
                undoMove()
                continue
            }
            val score = -quiescence(-beta, -alpha)
            undoMove()
            if (stop) return alpha
            if (score >= beta) return beta
            if (score > alpha) alpha = score
        }
        return alpha
    }

    // ---------- 主搜索 ----------
    fun negamax(depth: Int, alphaIn: Int, betaIn: Int, allowNullIn: Boolean = true): Int {
        var alpha = alphaIn
        var beta = betaIn
        var allowNull = allowNullIn
        if (stop) return 0
        if (ply > 100) return evaluate(false)

        if (ply > 0) {
            val mateVal = 20000 - ply
            if (alpha < -mateVal) alpha = -mateVal
            if (beta > mateVal) beta = mateVal
            if (alpha >= beta) return alpha
        }

        nodes++
        if ((nodes and 65535) == 0) {
            if (System.currentTimeMillis() - startTime > timeLimit) stop = true
        }
        if (nodes > 20000000) stop = true
        if (stop) return 0

        if (depth <= 0) return quiescence(alpha, beta)

        val hash = currentHash
        val ttHit = TT.probe(hash, depth, alpha, beta)
        if (ttHit != TT.NO_HIT) return ttHit

        // 重复局面（隔位扫描）+ 长将判负
        var hi = hhLen - 2
        while (hi >= 0) {
            if (hashHistory[hi] == hash) {
                var perpetual = true
                var j = hi
                while (j < hhLen) {
                    if (!checkHistory[j]) {
                        perpetual = false
                        break
                    }
                    j += 2
                }
                return if (perpetual) -(20000 - ply) else CONTEMPT
            }
            hi -= 2
        }
        if (gameHashSet.contains(currentHash)) return CONTEMPT

        val myKing = getKingPos(color)
        val inCheck = isAttacked(myKing, if (color == COLOR_RED) COLOR_BLACK else COLOR_RED)
        if (chLen > 0) checkHistory[chLen - 1] = inCheck
        var newDepth = depth
        if (inCheck) {
            newDepth++
            allowNull = false
        }

        var staticEval = -30000
        if (!inCheck) staticEval = evaluate(false)

        // Razoring
        if (!inCheck && newDepth <= 3 && staticEval + 400 * newDepth < alpha) {
            val v = quiescence(alpha, beta)
            if (v < alpha) return v
        }

        // Reverse Futility Pruning
        if (!inCheck && newDepth <= 4 && allowNull) {
            val margin = 150 * newDepth
            if (staticEval - margin >= beta) return staticEval - margin
        }

        // Null-move pruning
        if (allowNull && !inCheck && newDepth >= 3) {
            if (staticEval >= beta - 400) {
                currentHash = currentHash xor ZOBRIST_SIDE
                color = if (color == COLOR_RED) COLOR_BLACK else COLOR_RED
                ply++
                val R = 2 + if (newDepth > 6) 1 else 0
                val savedChk = if (chLen > 0) checkHistory[chLen - 1] else false
                val score = -negamax(newDepth - 1 - R, -beta, -beta + 1, false)
                if (chLen > 0) checkHistory[chLen - 1] = savedChk
                ply--
                color = if (color == COLOR_RED) COLOR_BLACK else COLOR_RED
                currentHash = currentHash xor ZOBRIST_SIDE
                if (score >= beta) return beta
            }
        }

        // Internal Iterative Deepening
        var ttMove = TT.getMove(hash)
        if (ttMove == 0 && newDepth >= 4) {
            negamax(newDepth - 2, alpha, beta, allowNull)
            ttMove = TT.getMove(hash)
        }

        val plyHere = ply
        val moves = moveBufs[plyHere]
        val nMv = generateMoves(false)
        if (nMv == 0) return -20000 + ply

        val sKeys = sortKeys[plyHere]
        val sOrd = sortOrd[plyHere]
        val k1 = if (plyHere < 256) killer[plyHere][0] else 0
        val k2 = if (plyHere < 256) killer[plyHere][1] else 0
        for (i in 0 until nMv) {
            val mv = moves[i]
            sOrd[i] = i
            if (mv == ttMove) {
                sKeys[i] = 50_000_000
                continue
            }
            val dst = DST(mv)
            val cap = board[dst]
            if (cap != 0) {
                val diff = VAL[cap] * 10 - VAL[board[SRC(mv)]]
                sKeys[i] = if (diff >= 0) 30_000_000 + diff else 10_000_000 + diff
            } else if (mv == k1) sKeys[i] = 20_000_001
            else if (mv == k2) sKeys[i] = 20_000_000
            else sKeys[i] = history[mv]
        }
        if (nMv > 1) sortDesc(sOrd, sKeys, nMv)

        var best = 0
        var value = -1_000_000_000
        var flag = TT.FLAG_UPPER
        var movesSearched = 0
        var legalMoveCount = 0

        for (oi in 0 until nMv) {
            val mv = moves[sOrd[oi]]
            val dstSq = DST(mv)
            val capPc = board[dstSq]
            val isCapture = capPc != 0

            if (!inCheck && !isCapture && newDepth <= 2 && staticEval + 200 * newDepth < alpha) {
                if (movesSearched > 0) continue
            }
            if (!inCheck && !isCapture && newDepth < 4) {
                val lmpCount = 5 + newDepth * 3
                if (movesSearched > lmpCount) continue
            }

            var score: Int
            makeMove(mv)
            val kingSq = if (color == COLOR_RED) blackKingPos else redKingPos
            if (!(capPc == R_KING || capPc == B_KING) &&
                (kingsFaceToFace() || isAttacked(kingSq, color))
            ) {
                undoMove()
                continue
            }
            legalMoveCount++

            if (movesSearched == 0) {
                score = -negamax(newDepth - 1, -beta, -alpha, true)
            } else {
                var reduction = 0
                if (movesSearched >= 4 && newDepth >= 2 && !isCapture && !inCheck) {
                    reduction = 1
                    if (movesSearched > 10 || newDepth > 4) reduction = 2
                    if (movesSearched > 20) reduction = 3
                }
                score = -negamax(newDepth - 1 - reduction, -alpha - 1, -alpha, true)
                if (score > alpha) {
                    if (reduction > 0) score = -negamax(newDepth - 1, -alpha - 1, -alpha, true)
                    if (score > alpha && score < beta) score = -negamax(newDepth - 1, -beta, -alpha, true)
                }
            }

            undoMove()
            if (stop) return 0
            movesSearched++

            if (score >= beta) {
                if (!isCapture && ply < 256) {
                    val pk = ply
                    killer[pk][1] = killer[pk][0]
                    killer[pk][0] = mv
                    history[mv] += newDepth * newDepth
                    if (history[mv] > 10_000_000) {
                        for (h in history.indices) history[h] = history[h] shr 1
                    }
                }
                TT.store(hash, depth, beta, TT.FLAG_LOWER, mv)
                return beta
            }
            if (score > value) {
                value = score
                best = mv
            }
            if (score > alpha) {
                alpha = score
                flag = TT.FLAG_EXACT
            }
        }

        if (legalMoveCount == 0) return -20000 + ply
        TT.store(hash, depth, value, flag, best)
        return value
    }

    // ---------- 迭代加深 + 期望窗口 ----------
    fun search(maxDepth: Int, timeLimit: Long): SearchResult {
        stop = false
        startTime = System.currentTimeMillis()
        if (timeLimit > 0) this.timeLimit = timeLimit
        nodes = 0
        hhLen = 0
        chLen = 0
        gameHashSet = HashSet(gameHistory)
        val savedPly = ply
        ply = 0

        // 能直接吃掉对方将/帅：立即取胜
        val n0 = generateMoves(false)
        val buf0 = moveBufs[0]
        var kingCap = 0
        for (i in 0 until n0) {
            val m = buf0[i]
            val cap = board[DST(m)]
            if ((cap == R_KING || cap == B_KING) && isLegalAfterMove(m)) {
                kingCap = m
                break
            }
        }
        if (kingCap != 0) {
            ply = savedPly
            return SearchResult(kingCap, 20000 - savedPly)
        }

        var bestMove = 0
        var guess = 0
        for (i in history.indices) history[i] = history[i] shr 1

        val bookMove = getOpeningMove()
        if (bookMove != 0) {
            ply = savedPly
            return SearchResult(bookMove, 0)
        }

        for (d in 1..maxDepth) {
            maxDepthReached = d
            var alpha = -30000
            var beta = 30000
            if (d > 1) {
                alpha = guess - 50
                beta = guess + 50
            }
            var score = negamax(d, alpha, beta, true)
            if (stop) break
            if (score <= alpha || score >= beta) {
                score = negamax(d, -30000, 30000, true)
            }
            if (stop) break

            val h = currentHash
            val mv = TT.getMove(h)
            if (mv != 0) bestMove = mv
            guess = score
        }

        ply = savedPly
        return SearchResult(bestMove, guess)
    }

    // 测试用：perft（只统计合法走法）
    fun perft(depth: Int): Long {
        if (depth == 0) return 1L
        val n = generateMoves(false)
        val moves = moveBufs[ply].copyOf(n)
        var total = 0L
        for (i in 0 until n) {
            val m = moves[i]
            if (!isLegalAfterMove(m)) continue
            val s = SRC(m)
            val d = DST(m)
            val pc = board[s]
            val cap = board[d]
            makeMoveRaw(m)
            total += perft(depth - 1)
            undoFields(s, d, pc, cap)
        }
        return total
    }
}
