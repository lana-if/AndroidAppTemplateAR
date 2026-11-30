package com.ifpr.androidapptemplatear.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

import com.ifpr.androidapptemplatear.MainActivity

class GameOverActivity : Activity() {

    companion object {
        const val EXTRA_VENCEU = "extra_venceu"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val venceu = intent.getBooleanExtra(EXTRA_VENCEU, false)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.rgb(20, 24, 32))
        }

        val titulo = TextView(this).apply {
            text = if (venceu) "VOCÊ VENCEU!" else "GAME OVER"
            textSize = 32f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val mensagem = TextView(this).apply {
            text = if (venceu) {
                "Parabéns! Você encontrou os quatro acessórios."
            } else {
                "O tempo acabou antes de encontrar todos os acessórios."
            }

            textSize = 18f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 32)
        }

        val reiniciar = Button(this).apply {
            text = "Jogar novamente"

            setOnClickListener {
                val intent = Intent(
                    this@GameOverActivity,
                    MainActivity::class.java
                )

                intent.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK
                )

                startActivity(intent)
                finish()
            }
        }

        root.addView(titulo)
        root.addView(mensagem)
        root.addView(reiniciar)

        setContentView(root)
    }
}