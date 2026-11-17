
package com.ifpr.androidapptemplatear.ui

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.ifpr.androidapptemplatear.MainActivity

class GameOverActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val motivo = intent.getStringExtra("motivo")
            ?: "O tempo acabou!"

        val pontos = intent.getIntExtra("pontos", 0)

        val venceu = intent.getBooleanExtra("venceu", false)

        val painel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(40, 40, 40, 40)
            setBackgroundColor(Color.rgb(235, 242, 248))
        }

        val titulo = TextView(this).apply {
            text = if (venceu) "VOCÊ VENCEU!" else "GAME OVER"
            textSize = 32f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.rgb(35, 75, 100))
            gravity = Gravity.CENTER
        }

        val mensagem = TextView(this).apply {
            text = motivo
            textSize = 20f
            setTextColor(Color.DKGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 30, 0, 20)
        }

        val resultado = TextView(this).apply {
            text = "Pontuação final: $pontos pontos"
            textSize = 22f
            setTextColor(Color.BLACK)
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 40)
        }

        val botao = Button(this).apply {
            text = "Jogar novamente"

            setOnClickListener {
                val intent = Intent(
                    this@GameOverActivity,
                    MainActivity::class.java
                )

                intent.flags =
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_NEW_TASK

                startActivity(intent)
                finish()
            }
        }

        painel.addView(titulo)
        painel.addView(mensagem)
        painel.addView(resultado)
        painel.addView(botao)

        setContentView(painel)
    }
}
