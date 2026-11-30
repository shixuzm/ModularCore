package dev.modularcore.module.game2048

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random

class Game2048Activity : Activity() {
    private lateinit var scoreView: TextView
    private lateinit var boardView: BoardView
    private var bestScore = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xFFFAF8EF.toInt()
        window.navigationBarColor = 0xFFFAF8EF.toInt()
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            setBackgroundColor(0xFFFAF8EF.toInt())
        }
        val title = TextView(this).apply {
            text = "2048"
            textSize = 38f
            setTextColor(0xFF776E65.toInt())
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        root.addView(title, LinearLayout.LayoutParams(-1, dp(52)))

        scoreView = TextView(this).apply {
            textSize = 17f
            gravity = Gravity.CENTER
            setTextColor(0xFF776E65.toInt())
            text = "分数：0    最高：0"
        }
        root.addView(scoreView, LinearLayout.LayoutParams(-1, dp(42)))

        boardView = BoardView()
        root.addView(
            boardView,
            LinearLayout.LayoutParams(-1, 0, 1f).apply {
                gravity = Gravity.CENTER
                topMargin = dp(8)
                bottomMargin = dp(8)
            }
        )

        val hint = TextView(this).apply {
            text = "向上、下、左、右滑动，合并相同数字"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(0xFF8F877F.toInt())
        }
        root.addView(hint, LinearLayout.LayoutParams(-1, dp(32)))

        val restart = Button(this).apply {
            text = "新游戏"
            isAllCaps = false
            setOnClickListener { boardView.newGame() }
        }
        root.addView(restart, LinearLayout.LayoutParams(-1, dp(48)))
        setContentView(root)
        boardView.newGame()
    }

    private fun updateScore(score: Int) {
        bestScore = maxOf(bestScore, score)
        scoreView.text = "分数：$score    最高：$bestScore"
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private inner class BoardView : View(this@Game2048Activity) {
        private val board = Array(4) { IntArray(4) }
        private val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFBBADA0.toInt()
        }
        private var score = 0
        private var downX = 0f
        private var downY = 0f
        private var gameFinished = false

        fun newGame() {
            for (row in 0..3) board[row].fill(0)
            score = 0
            gameFinished = false
            addRandomTile()
            addRandomTile()
            updateScore(score)
            invalidate()
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            val height = MeasureSpec.getSize(heightMeasureSpec)
            val side = min(width, height)
            setMeasuredDimension(side, side)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val side = min(width, height).toFloat()
            val gap = side * 0.025f
            val cell = (side - gap * 5f) / 4f
            canvas.drawRoundRect(0f, 0f, side, side, side * 0.025f, side * 0.025f, backgroundPaint)

            for (row in 0..3) {
                for (col in 0..3) {
                    val left = gap + col * (cell + gap)
                    val top = gap + row * (cell + gap)
                    val value = board[row][col]
                    tilePaint.color = tileColor(value)
                    canvas.drawRoundRect(
                        RectF(left, top, left + cell, top + cell),
                        cell * 0.07f, cell * 0.07f, tilePaint
                    )
                    if (value != 0) {
                        textPaint.color = if (value <= 4) 0xFF776E65.toInt() else 0xFFF9F6F2.toInt()
                        textPaint.textSize = cell * when {
                            value >= 1024 -> 0.27f
                            value >= 128 -> 0.32f
                            else -> 0.39f
                        }
                        val baseline = top + cell / 2f - (textPaint.ascent() + textPaint.descent()) / 2f
                        canvas.drawText(value.toString(), left + cell / 2f, baseline, textPaint)
                    }
                }
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val dx = event.x - downX
                    val dy = event.y - downY
                    if (maxOf(abs(dx), abs(dy)) > dp(28) && !gameFinished) {
                        val direction = if (abs(dx) > abs(dy)) {
                            if (dx > 0) Direction.RIGHT else Direction.LEFT
                        } else {
                            if (dy > 0) Direction.DOWN else Direction.UP
                        }
                        move(direction)
                    }
                    return true
                }
            }
            return true
        }

        private fun move(direction: Direction) {
            val before = board.map { it.clone() }
            var gained = 0
            for (index in 0..3) {
                val line = IntArray(4) { offset ->
                    when (direction) {
                        Direction.LEFT -> board[index][offset]
                        Direction.RIGHT -> board[index][3 - offset]
                        Direction.UP -> board[offset][index]
                        Direction.DOWN -> board[3 - offset][index]
                    }
                }
                val compacted = line.filter { it != 0 }.toMutableList()
                val merged = mutableListOf<Int>()
                var i = 0
                while (i < compacted.size) {
                    if (i + 1 < compacted.size && compacted[i] == compacted[i + 1]) {
                        val value = compacted[i] * 2
                        merged.add(value)
                        gained += value
                        i += 2
                    } else {
                        merged.add(compacted[i])
                        i++
                    }
                }
                while (merged.size < 4) merged.add(0)
                for (offset in 0..3) {
                    val value = merged[offset]
                    when (direction) {
                        Direction.LEFT -> board[index][offset] = value
                        Direction.RIGHT -> board[index][3 - offset] = value
                        Direction.UP -> board[offset][index] = value
                        Direction.DOWN -> board[3 - offset][index] = value
                    }
                }
            }
            val changed = (0..3).any { row -> !(0..3).all { col -> before[row][col] == board[row][col] } }
            if (changed) {
                score += gained
                addRandomTile()
                updateScore(score)
                invalidate()
                if (board.any { row -> row.any { it == 2048 } }) {
                    gameFinished = true
                    AlertDialog.Builder(this@Game2048Activity)
                        .setTitle("恭喜你！")
                        .setMessage("成功合成 2048！要继续挑战更高分吗？")
                        .setNegativeButton("结束") { _, _ -> gameFinished = true }
                        .setPositiveButton("继续") { _, _ -> gameFinished = false }
                        .show()
                } else if (!hasMoves()) {
                    gameFinished = true
                    AlertDialog.Builder(this@Game2048Activity)
                        .setTitle("游戏结束")
                        .setMessage("没有可移动的位置了。最终分数：$score")
                        .setPositiveButton("再来一局") { _, _ -> newGame() }
                        .show()
                }
            }
        }

        private fun addRandomTile() {
            val empty = mutableListOf<Pair<Int, Int>>()
            for (r in 0..3) for (c in 0..3) if (board[r][c] == 0) empty.add(r to c)
            if (empty.isEmpty()) return
            val (r, c) = empty[Random.nextInt(empty.size)]
            board[r][c] = if (Random.nextInt(10) == 0) 4 else 2
        }

        private fun hasMoves(): Boolean {
            for (r in 0..3) for (c in 0..3) {
                if (board[r][c] == 0) return true
                if (r < 3 && board[r][c] == board[r + 1][c]) return true
                if (c < 3 && board[r][c] == board[r][c + 1]) return true
            }
            return false
        }

        private fun tileColor(value: Int): Int = when (value) {
            0 -> 0xFFCDC1B4.toInt()
            2 -> 0xFFEEE4DA.toInt()
            4 -> 0xFFEDE0C8.toInt()
            8 -> 0xFFF2B179.toInt()
            16 -> 0xFFF59563.toInt()
            32 -> 0xFFF67C5F.toInt()
            64 -> 0xFFF65E3B.toInt()
            128 -> 0xFFEDCF72.toInt()
            256 -> 0xFFEDCC61.toInt()
            512 -> 0xFFEDC850.toInt()
            1024 -> 0xFFEDC53F.toInt()
            else -> 0xFFEDC22E.toInt()
        }
    }

    private enum class Direction { LEFT, RIGHT, UP, DOWN }
}
