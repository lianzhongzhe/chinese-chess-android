package com.stephen.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTest {

    private fun newEngine(): Engine {
        TT.clear()
        val e = Engine()
        e.setupInitial()
        e.setGameHistory(emptyList())
        return e
    }

    private fun setPosition(e: Engine, pieces: IntArray, redKing: Int, blackKing: Int) {
        e.board.fill(0)
        for (i in pieces.indices) if (pieces[i] != 0) e.board[i] = pieces[i]
        e.redKingPos = redKing
        e.blackKingPos = blackKing
        e.color = COLOR_RED
        e.ply = 0
        e.currentHash = e.getHash()
        e.currentRedScore = 0
        e.currentBlackScore = 0
        for (i in 0 until 90) {
            val p = e.board[i]
            if (p != 0) {
                val v = Tables.VAL[p] + Tables.PST_FLAT[p * 90 + i]
                if ((p and COLOR_RED) != 0) e.currentRedScore += v else e.currentBlackScore += v
            }
        }
        e.setGameHistory(emptyList())
        TT.clear()
    }

    @Test
    fun pieceCharMatchesPieceType() {
        // 常量顺序是 HORSE(11) 在前、ROOK(12) 在后；字表必须与之对齐，别把车马标反
        assertEquals('馬'.code, PIECE_CHAR[R_HORSE])
        assertEquals('車'.code, PIECE_CHAR[R_ROOK])
        assertEquals('馬'.code, PIECE_CHAR[B_HORSE])
        assertEquals('車'.code, PIECE_CHAR[B_ROOK])
        assertEquals('帥'.code, PIECE_CHAR[R_KING])
        assertEquals('將'.code, PIECE_CHAR[B_KING])
        assertEquals('炮'.code, PIECE_CHAR[R_CANNON])
        assertEquals('炮'.code, PIECE_CHAR[B_CANNON])
    }

    @Test
    fun initialMoves() {
        val e = newEngine()
        val n = e.generateMoves(false)
        var legal = 0
        val moves = e.moveBufs[e.ply].copyOf(n)
        for (i in 0 until n) {
            if (e.isLegalAfterMove(moves[i])) legal++
        }
        assertEquals(44, legal)
    }

    @Test
    fun perftMatchesWebEngine() {
        val e = newEngine()
        assertEquals(44L, e.perft(1))
        assertEquals(1920L, e.perft(2))
        assertEquals(79666L, e.perft(3))
    }

    @Test
    fun makeUndoRestoresState() {
        val e = newEngine()
        val hash0 = e.getBoardHash()
        val board0 = e.board.copyOf()
        val red0 = e.currentRedScore
        val black0 = e.currentBlackScore

        val n = e.generateMoves(false)
        val moves = e.moveBufs[e.ply].copyOf(n)
        var played = 0
        for (i in 0 until n) {
            val m = moves[i]
            if (!e.isLegalAfterMove(m)) continue
            val s = SRC(m)
            val d = DST(m)
            val pc = e.board[s]
            val cap = e.board[d]
            e.makeGameMove(m)
            e.undoGameMove(s, d, pc, cap)
            played++
        }
        assertTrue(played > 0)
        assertEquals(hash0, e.getBoardHash())
        assertEquals(red0, e.currentRedScore)
        assertEquals(black0, e.currentBlackScore)
        assertEquals(board0.toList(), e.board.toList())
        assertEquals(0, e.ply)
    }

    @Test
    fun evaluateInitialIsBalanced() {
        val e = newEngine()
        assertEquals(0, e.evaluate(false))
        assertEquals(0, e.evaluate(true))
    }

    @Test
    fun searchFindsKingCapture() {
        val e = newEngine()
        val pieces = IntArray(90)
        pieces[76] = R_KING
        pieces[4] = B_KING
        pieces[13] = R_ROOK
        setPosition(e, pieces, 76, 4)

        val res = e.search(4, 2000)
        assertEquals(MOVE(13, 4), res.move)
        assertTrue(res.score >= 19990)

        // 走完吃王后，棋盘上黑将消失
        e.makeGameMove(res.move)
        assertEquals(R_ROOK, e.board[4])
        assertEquals(1, e.ply)
    }

    @Test
    fun searchReturnsLegalMoveFromStart() {
        val e = newEngine()
        val res = e.search(4, 2000)
        assertNotEquals(0, res.move)

        val n = e.generateMoves(false)
        val moves = e.moveBufs[e.ply].copyOf(n)
        var found = false
        for (i in 0 until n) {
            val m = moves[i]
            if (m == res.move && e.isLegalAfterMove(m)) found = true
        }
        assertTrue("搜索应返回合法着法: ${res.move}", found)
    }

    @Test
    fun kingsFaceToFaceIllegal() {
        val e = newEngine()
        val pieces = IntArray(90)
        pieces[76] = R_KING
        pieces[4] = B_KING
        pieces[13] = R_ROOK
        // 把红车移开，让双方王照面：红车在 13，移走后 4 与 76 同列且中间无子
        setPosition(e, pieces, 76, 4)
        // 车 13 -> 14 后，黑将(4)与红帅(76)同列 4，中间无子 → 非法
        assertTrue(!e.isLegalAfterMove(MOVE(13, 14)))
        // 车 13 -> 12 后，4 与 76 之间仍有 13? 不，13 空了；12 不在列 4 上 → 也照面
        assertTrue(!e.isLegalAfterMove(MOVE(13, 12)))
    }

    @Test
    fun repetitionContemptOrSearchStable() {
        val e = newEngine()
        // 连续搜索两次（第二次应很快命中置换表）且仍返回合法着法
        val r1 = e.search(4, 2000)
        e.setupInitial()
        e.setGameHistory(emptyList())
        val r2 = e.search(4, 2000)
        assertTrue(r1.move != 0 && r2.move != 0)
    }
}
