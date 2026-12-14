package com.stephen.chess

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.UUID

class MainActivity : Activity() {

    companion object {
        const val MODE_AI_RED = 0      // 单机 · 我执红（电脑执黑）
        const val MODE_AI_BLACK = 1    // 单机 · 我执黑（电脑执红）
        const val MODE_PVP = 2         // 双人同屏
        const val MODE_BT_HOST = 3     // 蓝牙主机 · 执红先走
        const val MODE_BT_CLIENT = 4   // 蓝牙客户端 · 执黑

        val DIFF_DEPTH = intArrayOf(4, 6, 12)
        val DIFF_TIME = longArrayOf(300, 800, 5000)

        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        const val SPP_NAME = "ChineseChess"
        const val REQ_BT = 1001
    }

    private val engine = Engine()
    private var mode = MODE_AI_RED
    private var difficulty = 2 // 默认「困难」

    private var selected = -1
    private var targets = IntArray(0)
    private var lastMove = 0
    private var gameOver = false
    private var thinking = false
    private var statusOverride: String? = null

    private val undoStack = ArrayList<IntArray>()   // [mv, s, d, pc, cap]
    private val gameHashes = ArrayList<Int>()

    private var advScoreRed: Int? = null
    private var advHash = 0

    private var aiToken = 0
    private var aiThread: Thread? = null

    private lateinit var statusView: TextView
    private lateinit var chessView: ChessView
    private lateinit var advBar: AdvBarView
    private lateinit var modeSpinner: Spinner
    private lateinit var diffSpinner: Spinner
    private lateinit var btBtn: Button
    private lateinit var undoBtn: Button
    private lateinit var restartBtn: Button

    private var suppressModeEvent = false

    // 蓝牙状态
    private var btRole = 0              // 0 未连接，1 主机，2 客户端
    private var btSocket: BluetoothSocket? = null
    private var btServer: BluetoothServerSocket? = null
    private var btOut: OutputStream? = null
    private val btWriteLock = Any()
    private var hostCancelled = false
    private var pendingPermissionAction: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        startNewGame()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F5F2EC"))
            setPadding(dp(10), dp(12), dp(10), dp(10))
        }

        statusView = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 16f
            setTextColor(Color.parseColor("#4A4036"))
            setPadding(0, 0, 0, dp(4))
        }
        root.addView(statusView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        chessView = ChessView(this).apply {
            onCellTap = { idx -> onCellTap(idx) }
        }
        root.addView(chessView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        advBar = AdvBarView(this)
        root.addView(advBar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(40)))

        // ---- 控制行 1：模式 / 难度 ----
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, 0)
        }

        modeSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_item,
                arrayOf("单机 · 我执红", "单机 · 我执黑", "双人同屏")
            ).also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
            setSelection(mode)
        }
        modeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (suppressModeEvent) return
                if (btRole != 0 && position == MODE_PVP) return
                if (position == mode) return
                if (btRole != 0) disconnectBt(true)
                mode = position
                startNewGame()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        row1.addView(modeSpinner, LinearLayout.LayoutParams(0, dp(44), 1.3f))

        diffSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_item,
                arrayOf("简单", "中等", "困难")
            ).also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
            setSelection(difficulty)
        }
        diffSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                difficulty = position
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        row1.addView(diffSpinner, LinearLayout.LayoutParams(0, dp(44), 0.8f))
        root.addView(row1)

        // ---- 控制行 2：蓝牙 / 悔棋 / 重新开始 ----
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }

        btBtn = Button(this).apply {
            text = "蓝牙联机"
            textSize = 14f
            isAllCaps = false
            setOnClickListener { onBtButton() }
        }
        row2.addView(btBtn, LinearLayout.LayoutParams(0, dp(44), 1f).apply {
            setMargins(dp(2), 0, dp(2), 0)
        })

        undoBtn = Button(this).apply {
            text = "悔棋"
            textSize = 14f
            isAllCaps = false
            setOnClickListener { onUndo() }
        }
        row2.addView(undoBtn, LinearLayout.LayoutParams(0, dp(44), 1f).apply {
            setMargins(dp(2), 0, dp(2), 0)
        })

        restartBtn = Button(this).apply {
            text = "重新开始"
            textSize = 14f
            isAllCaps = false
            setOnClickListener { onRestartPressed() }
        }
        row2.addView(restartBtn, LinearLayout.LayoutParams(0, dp(44), 1f).apply {
            setMargins(dp(2), 0, dp(2), 0)
        })

        root.addView(row2)
        setContentView(root)
    }

    // ==================== 状态与渲染 ====================

    private fun isAiTurn(): Boolean = when (mode) {
        MODE_AI_RED -> engine.color == COLOR_BLACK
        MODE_AI_BLACK -> engine.color == COLOR_RED
        else -> false
    }

    private fun localTurnColor(): Int = when (mode) {
        MODE_AI_RED, MODE_BT_HOST -> COLOR_RED
        MODE_AI_BLACK, MODE_BT_CLIENT -> COLOR_BLACK
        else -> engine.color
    }

    private fun render() {
        chessView.board = engine.board.copyOf()
        chessView.selected = selected
        chessView.targets = targets
        chessView.lastMove = lastMove
        chessView.invalidate()
        updateAdvBar()
        updateStatus()
        val bt = mode == MODE_BT_HOST || mode == MODE_BT_CLIENT
        undoBtn.isEnabled = !thinking && undoStack.isNotEmpty() && !bt
    }

    private fun updateStatus() {
        val text: String
        var warn = false
        if (gameOver) {
            text = statusOverride ?: "对局结束"
        } else if (thinking) {
            text = "电脑思考中…"
        } else {
            val side = if (engine.color == COLOR_RED) "红方" else "黑方"
            val check = engine.inCheckNow()
            if (check) {
                text = "将军！${side}行棋"
                warn = true
            } else {
                text = "${side}行棋"
            }
        }
        statusView.text = text
        statusView.setTextColor(
            if (warn) Color.parseColor("#C0392B") else Color.parseColor("#4A4036")
        )
    }

    private fun updateAdvBar() {
        val cached = advScoreRed
        val diff: Int = if (cached != null && advHash == engine.getBoardHash()) {
            cached
        } else {
            val sc = engine.evaluate(false)
            if (engine.color == COLOR_RED) sc else -sc
        }
        advBar.diff = diff
    }

    // ==================== 对局逻辑 ====================

    // 取消正在跑的 AI 搜索并等它退出，避免和 UI 线程同时改引擎状态
    private fun stopAI() {
        aiToken++
        engine.stop = true
        val t = aiThread
        aiThread = null
        t?.interrupt()
        if (t != null && t.isAlive) {
            try {
                t.join(1000)
            } catch (_: InterruptedException) {
            }
        }
        thinking = false
    }

    private fun startNewGame() {
        stopAI()
        TT.clear()
        engine.setupInitial()
        gameHashes.clear()
        gameHashes.add(engine.getBoardHash())
        undoStack.clear()
        lastMove = 0
        selected = -1
        targets = IntArray(0)
        gameOver = false
        statusOverride = null
        advScoreRed = null
        advHash = 0
        render()
        if (isAiTurn()) scheduleAI()
    }

    private fun onCellTap(idx: Int) {
        if (gameOver || thinking) return
        if (engine.color != localTurnColor()) return

        if (selected >= 0 && targets.contains(idx)) {
            applyMoveInternal(MOVE(selected, idx), remote = false)
            return
        }
        val p = engine.board[idx]
        if (p != 0 && (p and engine.color) != 0) {
            selected = idx
            targets = legalTargetsFrom(idx)
        } else {
            selected = -1
            targets = IntArray(0)
        }
        render()
    }

    private fun legalTargetsFrom(src: Int): IntArray {
        val n = engine.generateMoves(false)
        val buf = engine.moveBufs[engine.ply]
        val out = ArrayList<Int>()
        for (i in 0 until n) {
            val m = buf[i]
            if (SRC(m) == src && engine.isLegalAfterMove(m)) out.add(DST(m))
        }
        return out.toIntArray()
    }

    private fun hasAnyLegalMove(): Boolean {
        val n = engine.generateMoves(false)
        val buf = engine.moveBufs[engine.ply]
        for (i in 0 until n) {
            if (engine.isLegalAfterMove(buf[i])) return true
        }
        return false
    }

    private fun findLegalMove(s: Int, d: Int): Int {
        val n = engine.generateMoves(false)
        val buf = engine.moveBufs[engine.ply]
        for (i in 0 until n) {
            val m = buf[i]
            if (SRC(m) == s && DST(m) == d && engine.isLegalAfterMove(m)) return m
        }
        return 0
    }

    private fun collectLegalMoves(): IntArray {
        val n = engine.generateMoves(false)
        val buf = engine.moveBufs[engine.ply]
        val out = ArrayList<Int>()
        for (i in 0 until n) {
            val m = buf[i]
            if (engine.isLegalAfterMove(m)) out.add(m)
        }
        return out.toIntArray()
    }

    private fun applyMoveInternal(mv: Int, remote: Boolean) {
        val s = SRC(mv)
        val d = DST(mv)
        val pc = engine.board[s]
        val cap = engine.board[d]

        engine.makeGameMove(mv)
        undoStack.add(intArrayOf(mv, s, d, pc, cap))
        gameHashes.add(engine.getBoardHash())
        lastMove = mv
        selected = -1
        targets = IntArray(0)

        if (!remote && (mode == MODE_BT_HOST || mode == MODE_BT_CLIENT)) {
            btSend("M:$s:$d")
        }

        // 吃王终局
        if (cap == R_KING || cap == B_KING) {
            gameOver = true
            val redWins = cap == B_KING
            advScoreRed = if (redWins) 19999 else -19999
            advHash = engine.getBoardHash()
            statusOverride = if (redWins) "🎯 红方胜！（将被吃）" else "🎯 黑方胜！（帅被吃）"
            render()
            return
        }
        // 无子可动终局
        if (!hasAnyLegalMove()) {
            gameOver = true
            val redToMove = engine.color == COLOR_RED
            advScoreRed = if (redToMove) -19999 else 19999
            advHash = engine.getBoardHash()
            statusOverride = if (redToMove) "🎯 黑方胜！（红方无子可动）" else "🎯 红方胜！（黑方无子可动）"
            render()
            return
        }

        render()
        if (!remote && isAiTurn()) scheduleAI()
    }

    private fun scheduleAI() {
        if (gameOver || !isAiTurn()) return
        thinking = true
        render()

        val token = ++aiToken
        val depth = DIFF_DEPTH[difficulty]
        val time = DIFF_TIME[difficulty]
        val sideIsRed = engine.color == COLOR_RED
        val gh = ArrayList<Int>()
        for (i in 0 until gameHashes.size - 1) gh.add(gameHashes[i])

        val th = Thread {
            try {
                Thread.sleep(350)
            } catch (_: InterruptedException) {
                return@Thread
            }
            if (token != aiToken) return@Thread
            engine.setGameHistory(gh)
            val res = engine.search(depth, time)
            runOnUiThread {
                if (token != aiToken) return@runOnUiThread
                thinking = false
                if (gameOver) {
                    render()
                    return@runOnUiThread
                }
                var mv = res.move
                val legal = collectLegalMoves()
                if (mv == 0 || !legal.contains(mv)) {
                    if (legal.isEmpty()) {
                        gameOver = true
                        val redToMove = engine.color == COLOR_RED
                        advScoreRed = if (redToMove) -19999 else 19999
                        advHash = engine.getBoardHash()
                        statusOverride = if (redToMove) "🎯 黑方胜！（红方无子可动）" else "🎯 红方胜！（黑方无子可动）"
                        render()
                        return@runOnUiThread
                    }
                    // 兜底：2 层扫描挑一个最稳妥的合法着法
                    var best = legal[0]
                    var bestScore = Int.MIN_VALUE
                    for (lm in legal) {
                        val s = SRC(lm)
                        val d = DST(lm)
                        val pc = engine.board[s]
                        val cap = engine.board[d]
                        engine.makeGameMove(lm)
                        val sc = -engine.negamax(2, -30000, 30000, true)
                        engine.undoGameMove(s, d, pc, cap)
                        if (sc > bestScore) {
                            bestScore = sc
                            best = lm
                        }
                    }
                    mv = best
                }

                // 缓存搜索分（换算成红方视角）
                advScoreRed = if (sideIsRed) res.score else -res.score
                applyMoveInternal(mv, remote = false)
                if (!gameOver) {
                    advHash = engine.getBoardHash()
                    updateAdvBar()
                }
            }
        }
        th.isDaemon = true
        aiThread = th
        th.start()
    }

    private fun onUndo() {
        if (thinking) return
        if (mode == MODE_BT_HOST || mode == MODE_BT_CLIENT) {
            toast("蓝牙对弈中不支持悔棋")
            return
        }
        if (undoStack.isEmpty()) return

        var n = 1
        if (mode == MODE_AI_RED || mode == MODE_AI_BLACK) {
            val playerCol = if (mode == MODE_AI_RED) COLOR_RED else COLOR_BLACK
            n = if (engine.color == playerCol) 2 else 1
            if (undoStack.size < n) n = undoStack.size
        }
        repeat(n) {
            val rec = undoStack.removeAt(undoStack.size - 1)
            engine.undoGameMove(rec[1], rec[2], rec[3], rec[4])
            if (gameHashes.isNotEmpty()) gameHashes.removeAt(gameHashes.size - 1)
        }
        lastMove = if (undoStack.isNotEmpty()) undoStack[undoStack.size - 1][0] else 0
        gameOver = false
        statusOverride = null
        selected = -1
        targets = IntArray(0)
        advScoreRed = null
        advHash = 0
        stopAI()
        render()
        if (isAiTurn()) scheduleAI()
    }

    private fun onRestartPressed() {
        if (mode == MODE_BT_HOST) {
            startNewGame()
            btSend("NEW")
        } else if (mode == MODE_BT_CLIENT) {
            btSend("NEWREQ")
            toast("已请对方重新开始")
        } else {
            startNewGame()
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    // ==================== 蓝牙 SPP ====================

    private fun btAdapter(): BluetoothAdapter? {
        val mgr = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return mgr?.adapter
    }

    private fun ensureBtPermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                pendingPermissionAction = action
                requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), REQ_BT)
                return
            }
        }
        action()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_BT) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                pendingPermissionAction?.invoke()
            } else {
                toast("需要蓝牙权限才能联机")
            }
            pendingPermissionAction = null
        }
    }

    private fun onBtButton() {
        if (btRole != 0) {
            AlertDialog.Builder(this)
                .setTitle("蓝牙联机")
                .setMessage("当前已连接。是否断开？")
                .setPositiveButton("断开") { _, _ -> disconnectBt(false) }
                .setNegativeButton("取消", null)
                .show()
            return
        }
        ensureBtPermission {
            val adapter = btAdapter()
            if (adapter == null) {
                toast("此设备不支持蓝牙")
                return@ensureBtPermission
            }
            val enabled = try {
                adapter.isEnabled
            } catch (e: SecurityException) {
                false
            }
            if (!enabled) {
                toast("请先打开蓝牙")
                try {
                    startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                } catch (_: Exception) {
                }
                return@ensureBtPermission
            }
            AlertDialog.Builder(this)
                .setTitle("蓝牙联机")
                .setItems(arrayOf("创建对局（我执红，先走）", "加入对局（我执黑）")) { _, which ->
                    if (which == 0) startHost() else chooseDevice(adapter)
                }
                .show()
        }
    }

    private fun chooseDevice(adapter: BluetoothAdapter) {
        val bonded: List<BluetoothDevice> = try {
            adapter.bondedDevices.toList()
        } catch (e: SecurityException) {
            emptyList()
        }
        if (bonded.isEmpty()) {
            toast("没有已配对的设备，请先在系统蓝牙设置里配对")
            return
        }
        val names = bonded.map { d ->
            val n = try {
                d.name
            } catch (e: SecurityException) {
                null
            }
            "${n ?: "未知设备"}\n${d.address}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("选择已配对的设备")
            .setItems(names) { _, i -> startClient(bonded[i]) }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun startHost() {
        val adapter = btAdapter() ?: return
        hostCancelled = false
        val dlg = AlertDialog.Builder(this)
            .setTitle("等待对方连接")
            .setMessage("请让对方打开本应用，点「蓝牙联机」→「加入对局」并选择本机。")
            .setNegativeButton("取消") { _, _ -> cancelHost() }
            .setCancelable(false)
            .show()
        Thread {
            try {
                val server = adapter.listenUsingRfcommWithServiceRecord(SPP_NAME, SPP_UUID)
                btServer = server
                val socket = server.accept()
                btServer = null
                try {
                    server.close()
                } catch (_: Exception) {
                }
                runOnUiThread {
                    try {
                        dlg.dismiss()
                    } catch (_: Exception) {
                    }
                    onBtConnected(socket, 1)
                }
            } catch (e: Exception) {
                btServer = null
                if (!hostCancelled) {
                    runOnUiThread {
                        try {
                            dlg.dismiss()
                        } catch (_: Exception) {
                        }
                        toast("连接失败：${e.message ?: e.javaClass.simpleName}")
                    }
                }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun cancelHost() {
        hostCancelled = true
        try {
            btServer?.close()
        } catch (_: Exception) {
        }
        btServer = null
    }

    private fun startClient(device: BluetoothDevice) {
        val dlg = AlertDialog.Builder(this)
            .setTitle("正在连接")
            .setMessage("正在连接 ${try { device.name } catch (e: Exception) { device.address }} …")
            .setCancelable(false)
            .show()
        Thread {
            try {
                val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                socket.connect()
                runOnUiThread {
                    try {
                        dlg.dismiss()
                    } catch (_: Exception) {
                    }
                    onBtConnected(socket, 2)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    try {
                        dlg.dismiss()
                    } catch (_: Exception) {
                    }
                    toast("连接失败：请确认对方已点「创建对局」")
                }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun onBtConnected(socket: BluetoothSocket, role: Int) {
        btRole = role
        btSocket = socket
        btOut = try {
            socket.outputStream
        } catch (e: Exception) {
            null
        }
        mode = if (role == 1) MODE_BT_HOST else MODE_BT_CLIENT
        suppressModeEvent = true
        modeSpinner.setSelection(MODE_PVP)
        suppressModeEvent = false
        startNewGame()
        toast(if (role == 1) "已连接：你执红，先走" else "已连接：你执黑")
        Thread {
            var reader: BufferedReader? = null
            try {
                reader = BufferedReader(InputStreamReader(socket.inputStream, Charsets.UTF_8))
                while (true) {
                    val line = reader.readLine() ?: break
                    runOnUiThread { handleBtLine(line) }
                }
            } catch (_: Exception) {
            } finally {
                try {
                    reader?.close()
                } catch (_: Exception) {
                }
                runOnUiThread { onBtDisconnected(false) }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun handleBtLine(line: String) {
        when {
            line == "NEW" -> startNewGame()
            line == "NEWREQ" -> {
                if (mode == MODE_BT_HOST) {
                    startNewGame()
                    btSend("NEW")
                }
            }
            line == "BYE" -> onBtDisconnected(false)
            line.startsWith("M:") -> {
                val parts = line.split(":")
                if (parts.size >= 3) {
                    val s = parts[1].toIntOrNull() ?: return
                    val d = parts[2].toIntOrNull() ?: return
                    handleRemoteMove(s, d)
                }
            }
        }
    }

    private fun handleRemoteMove(s: Int, d: Int) {
        if (gameOver) return
        if (mode != MODE_BT_HOST && mode != MODE_BT_CLIENT) return
        val myColor = if (mode == MODE_BT_HOST) COLOR_RED else COLOR_BLACK
        if (engine.color == myColor) return
        val mv = findLegalMove(s, d)
        if (mv == 0) return
        applyMoveInternal(mv, remote = true)
    }

    private fun btSend(msg: String) {
        val out = btOut ?: return
        Thread {
            try {
                synchronized(btWriteLock) {
                    out.write((msg + "\n").toByteArray(Charsets.UTF_8))
                    out.flush()
                }
            } catch (e: Exception) {
                runOnUiThread { onBtDisconnected(false) }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun disconnectBt(silent: Boolean) {
        if (btRole == 0) return
        try {
            btOut?.let { out ->
                synchronized(btWriteLock) {
                    out.write("BYE\n".toByteArray(Charsets.UTF_8))
                    out.flush()
                }
            }
        } catch (_: Exception) {
        }
        onBtDisconnected(silent)
    }

    private fun onBtDisconnected(silent: Boolean) {
        if (btRole == 0) return
        btRole = 0
        try {
            btSocket?.close()
        } catch (_: Exception) {
        }
        try {
            btServer?.close()
        } catch (_: Exception) {
        }
        btSocket = null
        btServer = null
        btOut = null
        if (!silent) toast("蓝牙连接已断开")
        mode = MODE_PVP
        suppressModeEvent = true
        modeSpinner.setSelection(MODE_PVP)
        suppressModeEvent = false
        render()
    }

    override fun onDestroy() {
        stopAI()
        try {
            btSocket?.close()
        } catch (_: Exception) {
        }
        try {
            btServer?.close()
        } catch (_: Exception) {
        }
        super.onDestroy()
    }
}
