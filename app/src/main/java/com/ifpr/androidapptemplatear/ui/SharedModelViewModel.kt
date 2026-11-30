
package com.ifpr.androidapptemplatear.ui

import android.os.CountDownTimer
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel

class SharedModelViewModel : ViewModel() {

    // Modelo atualmente selecionado
    private val _selectedModel = MutableLiveData<String>()
    val selectedModel: LiveData<String> = _selectedModel

    // Pontuação
    private val _pontuacao = MutableLiveData(0)
    val pontuacao: LiveData<Int> = _pontuacao

    // Tempo restante em segundos
    private val _tempoRestante = MutableLiveData(180)
    val tempoRestante: LiveData<Int> = _tempoRestante

    // Quantidade de acessórios encontrados
    private val _quantidadeEncontrada = MutableLiveData(0)
    val quantidadeEncontrada: LiveData<Int> = _quantidadeEncontrada

    // Estado da partida
    private val _partidaEncerrada = MutableLiveData(false)
    val partidaEncerrada: LiveData<Boolean> = _partidaEncerrada

    // Indica se o jogador venceu
    private val _venceu = MutableLiveData(false)
    val venceu: LiveData<Boolean> = _venceu

    // Lista dos quatro acessórios do jogo
    private val acessoriosValidos = listOf(
        "oculos_de_corrida.glb",
        "oakley_juliet_x_metal.glb",
        "fone_static.glb",
        "anel_de_diamantes_imperio.glb"
    )

    // Guarda os acessórios já encontrados
    private val encontrados = mutableSetOf<String>()

    private var cronometro: CountDownTimer? = null
    private var partidaIniciada = false

    // Seleciona o acessório atual
    fun selectModel(path: String) {
        _selectedModel.value = path
    }

    // Inicia o cronômetro de três minutos
    fun iniciarPartida() {

        if (partidaIniciada || _partidaEncerrada.value == true) {
            return
        }

        partidaIniciada = true

        cronometro = object : CountDownTimer(180_000L, 1_000L) {

            override fun onTick(millisUntilFinished: Long) {
                _tempoRestante.value =
                    ((millisUntilFinished + 999L) / 1_000L).toInt()
            }

            override fun onFinish() {
                _tempoRestante.value = 0

                if (encontrados.size < acessoriosValidos.size) {
                    encerrarPartida(venceu = false)
                }
            }

        }.start()
    }

    // Registra um acessório encontrado e soma os pontos
    fun registrarEncontro(nomeArquivo: String): Boolean {

        if (_partidaEncerrada.value == true) {
            return false
        }

        // Aceita tanto o nome quanto o caminho completo do arquivo
        val nomeNormalizado = nomeArquivo
            .substringAfterLast("/")
            .substringAfterLast("\\")

        // Verifica se o arquivo pertence ao jogo
        if (nomeNormalizado !in acessoriosValidos) {
            return false
        }

        // Impede que o mesmo acessório pontue novamente
        if (!encontrados.add(nomeNormalizado)) {
            return false
        }

        // Soma 10 pontos
        _pontuacao.value = (_pontuacao.value ?: 0) + 10

        // Atualiza a quantidade encontrada
        _quantidadeEncontrada.value = encontrados.size

        // Verifica se todos os acessórios foram encontrados
        if (encontrados.size == acessoriosValidos.size) {
            encerrarPartida(venceu = true)
        }

        return true
    }

    // Retorna o próximo acessório que ainda não foi encontrado
    fun proximoAcessorioNaoEncontrado(): String? {

        return acessoriosValidos.firstOrNull { arquivo ->
            arquivo !in encontrados
        }
    }

    // Verifica se um acessório já foi encontrado
    fun foiEncontrado(nomeArquivo: String): Boolean {

        val nomeNormalizado = nomeArquivo
            .substringAfterLast("/")
            .substringAfterLast("\\")

        return nomeNormalizado in encontrados
    }

    // Retorna a lista dos acessórios encontrados
    fun obterAcessoriosEncontrados(): Set<String> {
        return encontrados.toSet()
    }

    // Encerra a partida
    private fun encerrarPartida(venceu: Boolean) {

        if (_partidaEncerrada.value == true) {
            return
        }

        cronometro?.cancel()
        cronometro = null

        _venceu.value = venceu
        _partidaEncerrada.value = true
    }

    // Reinicia todos os dados da partida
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

    // Cancela o cronômetro quando o ViewModel é destruído
    override fun onCleared() {

        cronometro?.cancel()
        cronometro = null

        super.onCleared()
    }
}
