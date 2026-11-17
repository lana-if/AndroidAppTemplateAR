
package com.ifpr.androidapptemplatear.ui

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel

class SharedModelViewModel : ViewModel() {

    val selectedModel = MutableLiveData<String>()

    private val _pontuacao = MutableLiveData(0)
    val pontuacao: LiveData<Int> = _pontuacao

    private val _quantidadeEncontrada = MutableLiveData(0)
    val quantidadeEncontrada: LiveData<Int> = _quantidadeEncontrada

    private val modelosEncontrados = mutableSetOf<String>()

    private val acessorios = setOf(
        "oculos_de_corrida.glb",
        "oakley_juliet_x_metal.glb",
        "fone_static.glb",
        "anel_de_diamantes_imperio.glb"
    )

    private val _jogoEncerrado = MutableLiveData(false)
    val jogoEncerrado: LiveData<Boolean> = _jogoEncerrado

    fun selectModel(modelPath: String) {
        selectedModel.value = modelPath
    }

    fun registrarEncontro(arquivo: String): Boolean {
        if (_jogoEncerrado.value == true) return false
        if (arquivo !in acessorios) return false

        val novo = modelosEncontrados.add(arquivo)

        if (novo) {
            _pontuacao.value = (_pontuacao.value ?: 0) + 10
            _quantidadeEncontrada.value = modelosEncontrados.size
        }

        return novo
    }

    fun encerrarPartida() {
        _jogoEncerrado.value = true
    }

    fun reiniciarPartida() {
        modelosEncontrados.clear()
        _pontuacao.value = 0
        _quantidadeEncontrada.value = 0
        _jogoEncerrado.value = false
    }
}
