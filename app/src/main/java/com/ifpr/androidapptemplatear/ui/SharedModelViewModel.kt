package com.ifpr.androidapptemplatear.ui

import android.os.CountDownTimer
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel

class SharedModelViewModel : ViewModel() {

    private val _selectedModel = MutableLiveData<String>()
    val selectedModel: LiveData<String> = _selectedModel

    private val _pontuacao = MutableLiveData(0)
    val pontuacao: LiveData<Int> = _pontuacao

    private val _tempoRestante = MutableLiveData(180)
    val tempoRestante: LiveData<Int> = _tempoRestante

    private val _quantidadeEncontrada = MutableLiveData(0)
    val quantidadeEncontrada: LiveData<Int> = _quantidadeEncontrada

    private val _partidaEncerrada = MutableLiveData(false)
    val partidaEncerrada: LiveData<Boolean> = _partidaEncerrada

    private val _venceu = MutableLiveData(false)
    val venceu: LiveData<Boolean> = _venceu

    private val acessoriosValidos = setOf(
        "oculos_de_corrida.glb",
        "oakley_juliet_x_metal.glb",
        "fone_static.glb",
        "anel_de_diamantes_imperio.glb"
    )

    private val encontrados = mutableSetOf<String>()

    private var cronometro: CountDownTimer? = null
    private var partidaIniciada = false

    fun selectModel(path: String) {
        _selectedModel.value = path
    }

    fun iniciarPartida() {
        if (partidaIniciada || _partidaEncerrada.value == true) return

        partidaIniciada = true

        cronometro = object : CountDownTimer(180_000L, 1_000L) {

            override fun onTick(millisUntilFinished: Long) {
                _tempoRestante.value =
                    ((millisUntilFinished + 999L) / 1_000L).toInt()
            }

            override fun onFinish() {
                _tempoRestante.value = 0

                if (_quantidadeEncontrada.value != 4) {
                    encerrarPartida(venceu = false)
                }
            }

        }.start()
    }

    fun registrarEncontro(nomeArquivo: String): Boolean {

        if (_partidaEncerrada.value == true) return false

        // Pega somente o nome do arquivo, mesmo que venha um caminho completo.
        val nomeNormalizado = nomeArquivo
            .substringAfterLast("/")
            .substringAfterLast("\\")

        if (nomeNormalizado !in acessoriosValidos) return false

        // Impede ganhar pontos duas vezes pelo mesmo acessório.
        if (!encontrados.add(nomeNormalizado)) return false

        // Cada acessório encontrado vale 10 pontos.
        _pontuacao.value = (_pontuacao.value ?: 0) + 10

        _quantidadeEncontrada.value = encontrados.size

        // Vence ao encontrar os quatro acessórios.
        if (encontrados.size == acessoriosValidos.size) {
            encerrarPartida(venceu = true)
        }

        return true
    }

    private fun encerrarPartida(venceu: Boolean) {
        if (_partidaEncerrada.value == true) return

        cronometro?.cancel()
        cronometro = null

        _venceu.value = venceu
        _partidaEncerrada.value = true
    }

    fun reiniciarPartida() {
        cronometro?.cancel()
        cronometro = null

        encontrados.clear()

        _pontuacao.value = 0
        _tempoRestante.value = 180
        _quantidadeEncontrada.value = 0
        _partidaEncerrada.value = false
        _venceu.value = false

        partidaIniciada = false

        iniciarPartida()
    }

    override fun onCleared() {
        cronometro?.cancel()
        cronometro = null
        super.onCleared()
    }
}