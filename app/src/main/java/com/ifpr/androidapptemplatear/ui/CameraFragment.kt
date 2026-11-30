
package com.ifpr.androidapptemplatear.ui

import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.graphics.Color
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.HitResult
import com.google.ar.core.Plane
import com.google.ar.core.TrackingState
import com.ifpr.androidapptemplatear.R
import io.github.sceneview.SceneView
import io.github.sceneview.ar.ARSceneView
import io.github.sceneview.ar.node.AnchorNode
import io.github.sceneview.math.Position
import io.github.sceneview.node.ModelNode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class CameraFragment : Fragment() {

    private val CAMERA_PERMISSION_CODE = 1001

    private var mediaPlayer: MediaPlayer? = null

    private val accessories = listOf(
        "oculos_de_corrida.glb",
        "oakley_juliet_x_metal.glb",
        "fone_static.glb",
        "anel_de_diamantes_imperio.glb"
    )

    private var accessoryIndex = 0
    private var modelLoaded = false

    private enum class Mode {
        CHECKING,
        AR,
        CAMERA,
        STATIC
    }

    companion object {
        private const val AVAILABILITY_TIMEOUT_MS = 4000L
        private const val AR_TIMEOUT_MS = 15000L
        private const val CAMERA_TIMEOUT_MS = 8000L
    }

    private val localizacaoController = LocalizacaoController(this)

    private var mode = Mode.CHECKING

    private var container: FrameLayout? = null
    private var placeButton: ExtendedFloatingActionButton? = null
    private var changeButton: ExtendedFloatingActionButton? = null
    private var statusText: TextView? = null
    private var overlay: View? = null

    private var sceneView: SceneView? = null
    private var arView: ARSceneView? = null

    private var modelNode: ModelNode? = null
    private var anchorNode: AnchorNode? = null
    private var placementHit: HitResult? = null

    private var cameraProvider: ProcessCameraProvider? = null
    private var cameraPreview: Preview? = null

    private var loadJob: Job? = null
    private var availabilityJob: Job? = null
    private var arWatchdogJob: Job? = null
    private var cameraWatchdogJob: Job? = null

    private var generation = 0
    private var modelGeneration = 0
    private var pendingAr = false

    private var arTracking = false
    private var cameraStreaming = false

    private var currentModelFile = "oculos_de_corrida.glb"

    private lateinit var sharedViewModel: SharedModelViewModel
    private var gameOverScreenOpened = false

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (container != null) {
                when {
                    !granted -> startPreview(useCamera = false)
                    pendingAr -> startAr()
                    else -> startPreview(useCamera = true)
                }
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        parent: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(
            R.layout.fragment_camera,
            parent,
            false
        )

        sharedViewModel = ViewModelProvider(requireActivity())[
            SharedModelViewModel::class.java
        ]

        placeButton = view.findViewById(R.id.place)
        changeButton = view.findViewById(R.id.changeAccessory)

        return view
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)

        container = view.findViewById(R.id.sceneContainer)
        placeButton = view.findViewById(R.id.place)
        changeButton = view.findViewById(R.id.changeAccessory)

        createControls()

        sharedViewModel =
            ViewModelProvider(requireActivity())[
                SharedModelViewModel::class.java
            ]

        sharedViewModel.iniciarPartida()

        observarEstadoDaPartida()
        iniciarMusica()

        val primeiroNaoEncontrado =
            sharedViewModel.proximoAcessorioNaoEncontrado()

        if (primeiroNaoEncontrado != null) {
            currentModelFile = primeiroNaoEncontrado
            accessoryIndex = accessories.indexOf(primeiroNaoEncontrado)

            sharedViewModel.selectModel(primeiroNaoEncontrado)
        }

        sharedViewModel.selectedModel.observe(viewLifecycleOwner) { path ->
            if (!path.isNullOrBlank() && path != currentModelFile) {
                currentModelFile = path
                accessoryIndex = accessories.indexOf(path)
                loadModel()
            }
        }

        placeButton?.setOnClickListener {
            when (mode) {
                Mode.AR -> placeModel()

                Mode.CAMERA,
                Mode.STATIC -> {
                    startPreview(useCamera = mode == Mode.CAMERA)
                }

                Mode.CHECKING -> Unit
            }
        }

        changeButton?.setOnClickListener {
            changeAccessory()
        }

        checkAvailability()

        val parent = container?.parent as? ViewGroup

        if (parent != null) {
            localizacaoController.conectar(parent) { }

            placeButton?.bringToFront()
            changeButton?.bringToFront()
        }
    }

    private fun observarEstadoDaPartida() {

        sharedViewModel.pontuacao.observe(viewLifecycleOwner) { pontos ->
            view?.findViewById<TextView>(R.id.textPontuacao)?.text =
                "Pontos: $pontos"
        }

        sharedViewModel.tempoRestante.observe(viewLifecycleOwner) { segundos ->
            val minutos = segundos / 60
            val resto = segundos % 60

            view?.findViewById<TextView>(R.id.textTempo)?.text =
                "Tempo: %02d:%02d".format(minutos, resto)
        }

        sharedViewModel.quantidadeEncontrada.observe(viewLifecycleOwner) { quantidade ->
            view?.findViewById<TextView>(R.id.textEncontrados)?.text =
                "Acessórios: $quantidade/4"
        }

        sharedViewModel.partidaEncerrada.observe(viewLifecycleOwner) { encerrada ->

            if (encerrada && !gameOverScreenOpened && isAdded) {
                gameOverScreenOpened = true

                pararMusica()

                placeButton?.isEnabled = false
                changeButton?.isEnabled = false

                val intent = Intent(
                    requireContext(),
                    GameOverActivity::class.java
                )

                intent.putExtra(
                    GameOverActivity.EXTRA_VENCEU,
                    sharedViewModel.venceu.value == true
                )

                startActivity(intent)
            }
        }
    }

    private fun iniciarMusica() {
        if (mediaPlayer != null) return

        mediaPlayer = MediaPlayer.create(
            requireContext(),
            R.raw.peao
        )?.apply {
            isLooping = true

            setOnErrorListener { player, _, _ ->
                runCatching { player.release() }
                mediaPlayer = null
                true
            }

            start()
        }
    }

    private fun pararMusica() {
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
            }

            runCatching {
                player.release()
            }
        }

        mediaPlayer = null
    }

    private fun createControls() {
        val parent = container?.parent as? ViewGroup ?: return

        val layer = FrameLayout(requireContext())

        val panel = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(Color.argb(190, 25, 30, 35))
        }

        statusText = TextView(requireContext()).apply {
            text = "Preparando visualização..."
            textSize = 13f
            setTextColor(Color.WHITE)
        }

        panel.addView(statusText)

        layer.addView(
            panel,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply {
                leftMargin = dp(12)
                rightMargin = dp(12)
                bottomMargin = dp(145)
            }
        )

        parent.addView(
            layer,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        overlay = layer

        parent.findViewById<View>(R.id.titleImage)?.bringToFront()
        placeButton?.bringToFront()
        changeButton?.bringToFront()
    }

    private fun isEmulator(): Boolean {
        return Build.FINGERPRINT.startsWith("generic") ||
                Build.FINGERPRINT.startsWith("unknown") ||
                Build.MODEL.contains("google_sdk", ignoreCase = true) ||
                Build.MODEL.contains("Emulator", ignoreCase = true) ||
                Build.MODEL.contains(
                    "Android SDK built for",
                    ignoreCase = true
                ) ||
                Build.PRODUCT.contains("sdk", ignoreCase = true) ||
                Build.HARDWARE.contains("goldfish", ignoreCase = true) ||
                Build.HARDWARE.contains("ranchu", ignoreCase = true)
    }

    private fun checkAvailability() {
        availabilityJob?.cancel()

        if (isEmulator()) {
            requestMode(useAr = false)
            return
        }

        val expected = generation
        var resolved = false

        availabilityJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(AVAILABILITY_TIMEOUT_MS)

            if (
                !resolved &&
                container != null &&
                expected == generation
            ) {
                resolved = true
                requestMode(useAr = false)
            }
        }

        try {
            ArCoreApk.getInstance()
                .checkAvailabilityAsync(requireContext()) { availability ->

                    activity?.runOnUiThread {
                        if (
                            !resolved &&
                            container != null &&
                            expected == generation
                        ) {
                            resolved = true

                            availabilityJob?.cancel()
                            availabilityJob = null

                            val installed =
                                availability ==
                                        ArCoreApk.Availability.SUPPORTED_INSTALLED

                            requestMode(useAr = installed)
                        }
                    }
                }

        } catch (_: Exception) {

            if (
                !resolved &&
                container != null &&
                expected == generation
            ) {
                resolved = true

                availabilityJob?.cancel()
                availabilityJob = null

                requestMode(useAr = false)
            }
        }
    }

    private fun requestMode(useAr: Boolean) {
        pendingAr = useAr

        val permitted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        when {
            !permitted -> {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }

            useAr -> startAr()

            else -> startPreview(useCamera = true)
        }
    }

    private fun startAr() {
        val host = container ?: return

        clearScene()
        mode = Mode.AR

        val expected = generation

        statusText?.text =
            "Aponte para uma mesa ou para o chão."

        placeButton?.apply {
            text = "Posicionar"
            isEnabled = false
        }

        try {
            val ar = ARSceneView(requireContext())

            arView = ar
            sceneView = ar

            ar.configureSession { _, config ->
                config.planeFindingMode =
                    Config.PlaneFindingMode.HORIZONTAL

                config.lightEstimationMode =
                    Config.LightEstimationMode.DISABLED
            }

            ar.onSessionFailed = {
                host.post {
                    if (
                        container != null &&
                        expected == generation &&
                        mode == Mode.AR
                    ) {
                        startPreview(useCamera = true)
                    }
                }
            }

            ar.onSessionUpdated = { _, frame ->

                if (
                    expected == generation &&
                    mode == Mode.AR
                ) {

                    arTracking =
                        frame.camera.trackingState ==
                                TrackingState.TRACKING

                    if (anchorNode == null) {

                        placementHit =
                            if (
                                arTracking &&
                                ar.width > 0 &&
                                ar.height > 0
                            ) {
                                frame.hitTest(
                                    ar.width / 2f,
                                    ar.height / 2f
                                ).firstOrNull { hit ->

                                    val plane =
                                        hit.trackable as? Plane

                                    plane != null &&
                                            plane.type ==
                                            Plane.Type.HORIZONTAL_UPWARD_FACING &&
                                            plane.isPoseInPolygon(hit.hitPose)
                                }
                            } else {
                                null
                            }

                        val hit = placementHit
                        val model = modelNode

                        if (
                            hit != null &&
                            modelLoaded &&
                            model != null
                        ) {

                            try {
                                // Cria uma âncora na superfície detectada.
                                val anchor = AnchorNode(
                                    engine = ar.engine,
                                    anchor = hit.createAnchor()
                                )

                                // Posiciona o acessório um pouco acima
                                // da superfície para evitar sobreposição.
                                model.position = Position(0f, 0.05f, 0f)

                                // Adiciona o modelo à âncora e a âncora
                                // à cena AR.
                                anchor.addChildNode(model)
                                ar.addChildNode(anchor)

                                anchorNode = anchor

                                placeButton?.isEnabled =
                                    sharedViewModel.partidaEncerrada.value != true

                                statusText?.text =
                                    "Acessório encontrado! Toque em Posicionar."

                            } catch (e: Exception) {

                                statusText?.text =
                                    "Erro ao exibir acessório: ${e.message}"
                            }

                        } else {

                            placeButton?.isEnabled = false

                            statusText?.text = when {
                                !arTracking ->
                                    "Mova o aparelho devagar sobre uma superfície."

                                !modelLoaded ->
                                    "Carregando acessório..."

                                else ->
                                    "Procure uma superfície para encontrar o acessório."
                            }
                        }
                    }
                }
            }

            ar.lifecycle = viewLifecycleOwner.lifecycle

            host.addView(ar, fullSize())

            startArWatchdog(expected)
            loadModel()

        } catch (_: Exception) {
            startPreview(useCamera = true)
        }
    }

    private fun startArWatchdog(expected: Int) {
        arWatchdogJob?.cancel()

        arWatchdogJob = viewLifecycleOwner.lifecycleScope.launch {

            var withoutTrackingMs = 0L
            var lastTime = SystemClock.elapsedRealtime()

            while (isActive) {
                delay(500L)

                if (
                    container == null ||
                    expected != generation ||
                    mode != Mode.AR
                ) {
                    return@launch
                }

                val now = SystemClock.elapsedRealtime()
                val elapsed = now - lastTime

                lastTime = now

                val resumed = viewLifecycleOwner.lifecycle
                    .currentState.isAtLeast(Lifecycle.State.RESUMED)

                if (!resumed || arTracking) {
                    withoutTrackingMs = 0L
                } else {
                    withoutTrackingMs += elapsed
                }

                if (withoutTrackingMs >= AR_TIMEOUT_MS) {
                    startPreview(useCamera = true)
                    return@launch
                }
            }
        }
    }

    private fun startPreview(useCamera: Boolean) {
        val host = container ?: return

        clearScene()

        mode = if (useCamera) Mode.CAMERA else Mode.STATIC

        placeButton?.apply {
            text = "Centralizar"
            isEnabled = false
        }

        statusText?.text = if (useCamera) {
            "Modelo sobre a câmera, sem fixação no ambiente."
        } else {
            "Visualização 3D sem câmera."
        }

        host.setBackgroundColor(Color.rgb(45, 55, 65))

        val cameraView = if (useCamera) {

            PreviewView(requireContext()).apply {
                implementationMode =
                    PreviewView.ImplementationMode.COMPATIBLE

                scaleType = PreviewView.ScaleType.FILL_CENTER

                host.addView(this, fullSize())
            }

        } else {
            null
        }

        try {
            val scene = SceneView(
                context = requireContext(),
                isOpaque = !useCamera
            )

            scene.lifecycle = viewLifecycleOwner.lifecycle

            scene.cameraNode.position =
                Position(0f, 0f, 3f)

            scene.cameraNode.lookAt(
                Position(0f, 0f, 0f)
            )

            sceneView = scene

            host.addView(scene, fullSize())

            loadModel()

            if (cameraView != null) {
                openCamera(cameraView)
            }

        } catch (_: Exception) {
            statusText?.text =
                "Não foi possível iniciar a cena 3D."
        }
    }

    private fun openCamera(previewView: PreviewView) {
        val context = context ?: return

        val expected = generation
        val owner = viewLifecycleOwner

        startCameraWatchdog(expected)

        try {
            val future =
                ProcessCameraProvider.getInstance(context)

            future.addListener({

                if (
                    container == null ||
                    expected != generation ||
                    mode != Mode.CAMERA
                ) {
                    return@addListener
                }

                try {
                    val provider = future.get()

                    val selector = when {

                        provider.hasCamera(
                            CameraSelector.DEFAULT_BACK_CAMERA
                        ) -> CameraSelector.DEFAULT_BACK_CAMERA

                        provider.hasCamera(
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        ) -> CameraSelector.DEFAULT_FRONT_CAMERA

                        else -> {
                            startPreview(useCamera = false)
                            return@addListener
                        }
                    }

                    val preview = Preview.Builder().build()

                    preview.setSurfaceProvider(
                        previewView.surfaceProvider
                    )

                    cameraProvider = provider
                    cameraPreview = preview

                    previewView.previewStreamState.observe(owner) { state ->

                        if (
                            expected == generation &&
                            mode == Mode.CAMERA
                        ) {
                            cameraStreaming =
                                state == PreviewView.StreamState.STREAMING
                        }
                    }

                    provider.bindToLifecycle(
                        owner,
                        selector,
                        preview
                    )

                } catch (_: Exception) {

                    if (
                        expected == generation &&
                        container != null
                    ) {
                        startPreview(useCamera = false)
                    }
                }

            }, ContextCompat.getMainExecutor(context))

        } catch (_: Exception) {

            if (
                expected == generation &&
                container != null
            ) {
                startPreview(useCamera = false)
            }
        }
    }

    private fun startCameraWatchdog(expected: Int) {
        cameraWatchdogJob?.cancel()

        cameraWatchdogJob = viewLifecycleOwner.lifecycleScope.launch {

            var withoutCameraMs = 0L
            var lastTime = SystemClock.elapsedRealtime()

            while (isActive) {
                delay(500L)

                if (
                    container == null ||
                    expected != generation ||
                    mode != Mode.CAMERA
                ) {
                    return@launch
                }

                val now = SystemClock.elapsedRealtime()
                val elapsed = now - lastTime

                lastTime = now

                val resumed = viewLifecycleOwner.lifecycle
                    .currentState.isAtLeast(Lifecycle.State.RESUMED)

                if (!resumed || cameraStreaming) {
                    withoutCameraMs = 0L
                } else {
                    withoutCameraMs += elapsed
                }

                if (withoutCameraMs >= CAMERA_TIMEOUT_MS) {
                    startPreview(useCamera = false)
                    return@launch
                }
            }
        }
    }

    private fun loadModel() {
        val scene = sceneView ?: return
        val location = modelLocation(currentModelFile)

        if (location == null) {
            statusText?.text =
                "Modelo não encontrado: $currentModelFile"

            placeButton?.isEnabled = false
            return
        }

        loadJob?.cancel()
        removeModel()

        val expected = generation
        val expectedModel = ++modelGeneration
        val isAr = mode == Mode.AR
        val fileName = currentModelFile

        modelLoaded = false

        placeButton?.isEnabled = false
        changeButton?.isEnabled = false

        statusText?.text = "Carregando acessório..."

        loadJob = viewLifecycleOwner.lifecycleScope.launch {

            try {
                val instance =
                    scene.modelLoader.loadModelInstance(location)

                if (
                    !isAdded ||
                    expected != generation ||
                    expectedModel != modelGeneration ||
                    sceneView !== scene
                ) {
                    return@launch
                }

                if (instance == null) {
                    statusText?.text =
                        "Não foi possível abrir: $fileName"
                    return@launch
                }

                // Define um tamanho adequado para cada acessório.
                val tamanho = when {
                    fileName.contains("anel", ignoreCase = true) -> 0.06f
                    fileName.contains("fone", ignoreCase = true) -> 0.22f
                    else -> 0.18f
                }

                val node = ModelNode(
                    modelInstance = instance,
                    scaleToUnits = tamanho,
                    centerOrigin = Position(0f, 0f, 0f)
                ).apply {
                    isEditable = true
                    isScaleEditable = false
                }

                modelNode = node

                // Na cena de visualização normal, adiciona diretamente.
                // No AR, o modelo será adicionado à âncora quando
                // uma superfície for detectada.
                if (!isAr) {
                    scene.addChildNode(node)
                }

                modelLoaded = true

                changeButton?.isEnabled =
                    sharedViewModel.partidaEncerrada.value != true

                if (isAr) {
                    statusText?.text =
                        "Acessório carregado. Procure uma superfície."
                } else {
                    statusText?.text = "Acessório carregado."

                    placeButton?.isEnabled =
                        sharedViewModel.partidaEncerrada.value != true
                }

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {

                if (
                    expected == generation &&
                    expectedModel == modelGeneration
                ) {
                    statusText?.text =
                        "Erro ao carregar $fileName: ${e.message}"
                }
            }
        }
    }

    private fun placeModel() {
        if (sharedViewModel.partidaEncerrada.value == true) return

        if (
            !modelLoaded ||
            anchorNode == null ||
            modelNode == null
        ) {
            Toast.makeText(
                requireContext(),
                "Aguarde o acessório aparecer!",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        try {
            val registrado =
                sharedViewModel.registrarEncontro(currentModelFile)

            // Remove o objeto da cena depois de contabilizar.
            removeModel()

            if (!registrado) {
                statusText?.text =
                    "Esse acessório já foi encontrado."

                val proximo =
                    sharedViewModel.proximoAcessorioNaoEncontrado()

                if (proximo != null) {
                    selecionarAcessorio(proximo)
                }

                return
            }

            if (sharedViewModel.partidaEncerrada.value == true) {
                statusText?.text =
                    "Parabéns! Você encontrou todos os acessórios!"

                placeButton?.isEnabled = false
                changeButton?.isEnabled = false

                return
            }

            val proximo =
                sharedViewModel.proximoAcessorioNaoEncontrado()

            if (proximo != null) {
                statusText?.text =
                    "Acessório encontrado! +10 pontos. Procurando o próximo..."

                selecionarAcessorio(proximo)
            }

        } catch (e: Exception) {
            statusText?.text =
                "Erro ao encontrar acessório: ${e.message}"
        }
    }

    private fun selecionarAcessorio(nomeArquivo: String) {
        if (sharedViewModel.partidaEncerrada.value == true) return

        if (sharedViewModel.foiEncontrado(nomeArquivo)) return

        removeModel()

        currentModelFile = nomeArquivo
        accessoryIndex = accessories.indexOf(nomeArquivo)

        sharedViewModel.selectModel(nomeArquivo)

        placeButton?.apply {
            text = "Posicionar"
            isEnabled = false
        }

        loadModel()
    }

    private fun changeAccessory() {
        if (sharedViewModel.partidaEncerrada.value == true) return

        val proximoIndice = (1..accessories.size)
            .map { (accessoryIndex + it) % accessories.size }
            .firstOrNull { indice ->
                !sharedViewModel.foiEncontrado(accessories[indice])
            }

        if (proximoIndice == null) return

        val proximo = accessories[proximoIndice]

        selecionarAcessorio(proximo)
    }

    private fun checkCameraPermission() {
        if (
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.CAMERA
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                requireActivity(),
                arrayOf(Manifest.permission.CAMERA),
                CAMERA_PERMISSION_CODE
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (
            requestCode == CAMERA_PERMISSION_CODE &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            checkAvailability()

        } else if (requestCode == CAMERA_PERMISSION_CODE) {

            Toast.makeText(
                requireContext(),
                "Permissão de câmera negada",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun modelLocation(fileName: String): String? {
        val context = context ?: return null

        try {
            context.assets.open(fileName).use { }
            return fileName

        } catch (_: Exception) {
            // Procura no armazenamento interno.
        }

        val file = File(context.filesDir, fileName)

        return if (file.isFile) {
            file.absolutePath
        } else {
            null
        }
    }

    private fun removeModel() {
        val scene = sceneView

        modelNode?.let { model ->
            runCatching {
                arView?.cameraNode?.removeChildNode(model)
                anchorNode?.removeChildNode(model)
                scene?.removeChildNode(model)
                model.destroy()
            }
        }

        modelNode = null
        modelLoaded = false

        anchorNode?.let { anchor ->
            runCatching {
                scene?.removeChildNode(anchor)
                anchor.anchor.detach()
                anchor.destroy()
            }
        }

        anchorNode = null
        placementHit = null

        if (mode == Mode.AR) {
            placeButton?.text = "Posicionar"
            placeButton?.isEnabled = false
        }
    }

    private fun clearScene() {
        generation++
        modelGeneration++

        arWatchdogJob?.cancel()
        arWatchdogJob = null

        cameraWatchdogJob?.cancel()
        cameraWatchdogJob = null

        loadJob?.cancel()
        loadJob = null

        cameraPreview?.let { preview ->
            runCatching {
                cameraProvider?.unbind(preview)
            }
        }

        cameraPreview = null
        cameraProvider = null

        arTracking = false
        cameraStreaming = false

        removeModel()

        sceneView?.let { scene ->
            runCatching {
                scene.lifecycle = null
                scene.destroy()
            }
        }

        sceneView = null
        arView = null

        container?.removeAllViews()
    }

    private fun fullSize() = FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
    )

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    override fun onDestroyView() {
        pararMusica()

        availabilityJob?.cancel()
        availabilityJob = null

        clearScene()

        overlay?.let {
            (it.parent as? ViewGroup)?.removeView(it)
        }

        overlay = null
        statusText = null
        placeButton = null
        changeButton = null
        container = null

        pendingAr = false
        mode = Mode.CHECKING

        super.onDestroyView()
    }
}
