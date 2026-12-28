package com.shadowrunner.game

import android.content.res.Resources
import android.os.Bundle
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import kotlin.math.max

class MainActivity : AppCompatActivity() {

    private lateinit var gameView: GameView
    private var playerName: String = "Shadow"
    private var isGameOver: Boolean = false
    private var gameStartTime: Long = 0
    private var bestScore: Long = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Загрузить лучший счет
        bestScore = getSharedPreferences("shadow-runner", MODE_PRIVATE)
            .getLong("bestScore", 0).also { if (it > 0) {
                playerName = getSharedPreferences("shadow-runner", MODE_PRIVATE)
                    .getString("playerName", "Shadow") ?: "Shadow"
            }}

        gameView = GameView(this)
        setContentView(gameView)

        gameView.setOnMoveAction { dx, dy ->
            if (!isGameOver) {
                gameView.player.move(dx, dy)
            }
        }

        gameView.setOnFireAction {
            if (!isGameOver) {
                gameView.gameManager.fire()
            }
        }

        gameView.setOnJumpAction { isDouble ->
            if (!isGameOver) {
                gameView.gameManager.jump(isDouble)
            } else {
                restartGame()
            }
        }

        gameView.setOnButtonOverlayClick { x, y ->
            if (isGameOver) restartGame()
        }
    }

    fun restartGame() {
        isGameOver = false
        gameStartTime = System.currentTimeMillis()
        gameView.gameManager.reset()
        gameView.updateGameOver(false)
        Toast.makeText(this, "Игра началась!", Toast.LENGTH_SHORT).show()
    }

    fun gameOver(score: Long) {
        if (score > bestScore) {
            bestScore = score
            getSharedPreferences("shadow-runner", MODE_PRIVATE)
                .edit().putLong("bestScore", bestScore).apply()

            // Спросить имя
            showNameDialog()
        } else {
            showGameOverDialog(score)
        }
    }

    private fun showNameDialog() {
        val input = EditText(this)
        input.hint = "Введите ваше имя"
        input.setText(playerName)

        AlertDialog.Builder(this)
            .setTitle("Новый рекорд!")
            .setView(input)
            .setPositiveButton("Сохранить") { _, _ ->
                playerName = input.text.toString().takeIf { it.isNotBlank() } ?: "Shadow"
                getSharedPreferences("shadow-runner", MODE_PRIVATE)
                    .edit().putString("playerName", playerName).apply()
                showGameOverDialog(bestScore)
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showGameOverDialog(score: Long) {
        val time = if (score > 0) {
            ((score - gameStartTime) / 1000f).toInt()
        } else 0

        val text = if (time == 0) "Ничья" else "${time} сек"

        AlertDialog.Builder(this)
            .setTitle("Игра окончена")
            .setMessage(
                "Счёт: $score\n" +
                "Время: $text\n" +
                if (score >= bestScore && score > 0) "Новый рекорд: $bestScore!" else
                $"Лучший счёт: $bestScore"
            )
            .setPositiveButton("Играть снова") { _, _ ->
                restartGame()
            }
            .setNegativeButton("Выйти") { _, _ ->
                finish()
            }
            .setOnCancelListener {
                finish()
            }
            .show()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.repeatCount == 0) {
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_VOLUME_UP -> {
                    gameView.setOnMoveAction(10f, -10f)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    gameView.setOnMoveAction(10f, 10f)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    gameView.setOnMoveAction(-10f, 0f)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    gameView.setOnMoveAction(10f, 0f)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    gameView.setOnJumpAction(false)
                    return true
                }
                KeyEvent.KEYCODE_SPACE -> {
                    gameView.setOnFireAction()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: Boolean): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                gameView.setOnMoveAction(0f, 0f)
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                gameView.setOnJumpAction(null)
                return true
            }
            KeyEvent.KEYCODE_SPACE -> {
                gameView.setOnFireAction(null)
                return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun finish() {
        super.finish()
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}
