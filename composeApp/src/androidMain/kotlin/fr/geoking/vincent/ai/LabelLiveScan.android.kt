package fr.geoking.vincent.ai

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import android.util.Rational
import android.util.Size
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import fr.geoking.vincent.BuildConfig
import fr.geoking.vincent.data.Settings
import fr.geoking.vincent.getAppVersion
import fr.geoking.vincent.theme.VincentColors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource
import vincent.composeapp.generated.resources.Res
import vincent.composeapp.generated.resources.add_live_activity_analyzing
import vincent.composeapp.generated.resources.add_live_activity_blurry
import vincent.composeapp.generated.resources.add_live_activity_done
import vincent.composeapp.generated.resources.add_live_activity_no_text
import vincent.composeapp.generated.resources.add_live_camera_denied
import vincent.composeapp.generated.resources.add_live_camera_error
import vincent.composeapp.generated.resources.add_live_close
import vincent.composeapp.generated.resources.add_live_gallery
import vincent.composeapp.generated.resources.add_live_gallery_error
import vincent.composeapp.generated.resources.add_live_hint_cut_off
import vincent.composeapp.generated.resources.add_live_hint_glare
import vincent.composeapp.generated.resources.add_live_hint_hold_for_capture
import vincent.composeapp.generated.resources.add_live_hint_hold_steady
import vincent.composeapp.generated.resources.add_live_hint_too_close
import vincent.composeapp.generated.resources.add_live_hint_too_dark
import vincent.composeapp.generated.resources.add_live_hint_too_far
import vincent.composeapp.generated.resources.add_live_hint_turn_slowly
import vincent.composeapp.generated.resources.add_live_model_pending
import vincent.composeapp.generated.resources.add_live_progress_appellation
import vincent.composeapp.generated.resources.add_live_progress_cuvee
import vincent.composeapp.generated.resources.add_live_progress_domain
import vincent.composeapp.generated.resources.add_live_progress_ean
import vincent.composeapp.generated.resources.add_live_progress_grape
import vincent.composeapp.generated.resources.add_live_progress_vintage
import vincent.composeapp.generated.resources.add_live_status_searching
import vincent.composeapp.generated.resources.add_live_status_to_confirm
import vincent.composeapp.generated.resources.add_live_status_validated
import vincent.composeapp.generated.resources.add_live_still_error
import vincent.composeapp.generated.resources.add_live_still_photo
import vincent.composeapp.generated.resources.add_live_use_this
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

private const val TAG = "LabelLiveScan"
private const val OCR_MIN_INTERVAL_MS = 350L
private const val FLASH_MS = 160L
private const val CAPTURE_TIMEOUT_MS = 2500L
/** ImageCapture long-side target (~label photo, not full sensor). */
private const val CAPTURE_LONG_SIDE = 2400

@Composable
actual fun LabelLiveScanScreen(
    onResult: (LabelLiveScanResult) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val onResultState by rememberUpdatedState(onResult)

    var permissionGranted by remember {
        mutableStateOf(
            context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf(LabelScanProgress()) }
    var debugSnapshot by remember { mutableStateOf<ScanDebugSnapshot?>(null) }
    var flashAlpha by remember { mutableFloatStateOf(0f) }
    val session = remember { LabelScanSession() }
    val smoother = remember { OverlaySmoother(clock = { System.currentTimeMillis() }) }
    val captureGate = remember { AutoCaptureGate.Tracker(clock = { System.currentTimeMillis() }) }
    val holdController = remember { CaptureHoldController() }
    val lastMotionSample = remember { AtomicReference<CaptureMotionSample?>(null) }
    val lastMotion = remember { AtomicReference(MotionMeasure(0f, geometric = true)) }
    val analyzing = remember { AtomicBoolean(false) }
    val liveEnabled = remember { AtomicBoolean(true) }
    val emitted = remember { AtomicBoolean(false) }
    val capturing = remember { AtomicBoolean(false) }
    val holding = remember { AtomicBoolean(false) }
    val lastOcrAt = remember { AtomicLong(0L) }
    val lastOcrMs = remember { AtomicLong(-1L) }
    val mutex = remember { Mutex() }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val cameraProviderRef = remember { AtomicReference<ProcessCameraProvider?>(null) }
    val imageCaptureRef = remember { AtomicReference<ImageCapture?>(null) }
    val previewViewRef = remember { AtomicReference<PreviewView?>(null) }
    val mappingRef = remember { AtomicReference<ScanViewMapping?>(null) }
    val outlineSourceRef = remember { AtomicReference(OutlineSource.NONE) }
    val captureDecisionRef = remember { AtomicReference(AutoCaptureDecision.WAIT_VALIDATION) }
    val viewPortApplied = remember { AtomicBoolean(false) }
    val cameraBindStarted = remember { AtomicBoolean(false) }
    var cameraBound by remember { mutableStateOf(false) }
    val showDebugOverlay = Settings.developerModeEnabled && Settings.debugScanOverlay
    val debugOverlayEnabled = remember { AtomicBoolean(false) }
    debugOverlayEnabled.set(showDebugOverlay)

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionGranted = granted
        if (!granted) cameraError = "denied"
        else if (cameraError == "denied") cameraError = null
    }

    LaunchedEffect(Unit) {
        WineLabelDictionary.load()
        if (!permissionGranted) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    DisposableEffect(Unit) {
        onDispose { LiveBarcodeScan.close() }
    }

    fun stopLiveAnalysis() {
        liveEnabled.set(false)
    }

    fun resumeLiveAnalysis() {
        if (!emitted.get() && !capturing.get()) {
            holding.set(false)
            holdController.reset()
            smoother.setHoldVisible(false)
            smoother.setCaptureProgress(0f)
            liveEnabled.set(true)
        }
    }

    fun emitResult(usedFallback: Boolean = false, alreadyFinished: Boolean = false) {
        if (!emitted.compareAndSet(false, true)) return
        stopLiveAnalysis()
        capturing.set(false)
        holding.set(false)
        holdController.reset()
        scope.launch(Dispatchers.Main) {
            val snapshot = mutex.withLock {
                val p = if (alreadyFinished) session.progress() else session.forceFinish()
                Triple(p, session.merged, session.bestFrameJpeg to p.reviewFields.ifEmpty { session.reviewFields() })
            }
            val p = snapshot.first
            val ean = p.ean ?: session.stableEan
            val identity = withContext(Dispatchers.Default) {
                ScanIdentityMatcher.match(
                    ocrText = snapshot.second.fullText,
                    ean = ean,
                    index = WineCatalog.indexFromCellar(),
                    parserFallback = p.fields,
                )
            }
            val fields = when {
                identity.matchedByBarcode && identity.candidates.isNotEmpty() ->
                    ScanIdentityMatcher.fieldsFromEntry(identity.candidates.first().entry)
                else -> p.fields
            }
            onResultState(
                LabelLiveScanResult(
                    ocr = snapshot.second,
                    fields = fields,
                    bestJpeg = snapshot.third.first,
                    usedFallback = usedFallback,
                    reviewFields = if (identity.matchedByBarcode) emptySet() else snapshot.third.second,
                    ean = identity.ean ?: ean,
                    matchCandidates = identity.candidates,
                    matchedFromCatalog = identity.matchedByBarcode,
                ),
            )
        }
    }

    fun runFlashThenEmit() {
        scope.launch(Dispatchers.Main) {
            flashAlpha = 0.85f
            delay(FLASH_MS)
            flashAlpha = 0f
            delay(80L)
            if (!emitted.get()) emitResult(usedFallback = false, alreadyFinished = true)
        }
    }

    fun cancelHoldAndResume() {
        holding.set(false)
        holdController.reset()
        smoother.setHoldVisible(false)
        smoother.setCaptureProgress(0f)
        resumeLiveAnalysis()
    }

    fun fireImageCapture() {
        if (!capturing.compareAndSet(false, true)) return
        stopLiveAnalysis()
        holding.set(false)
        holdController.reset()
        scope.launch(Dispatchers.Main) {
            val capture = imageCaptureRef.get()
            val mainExecutor = ContextCompat.getMainExecutor(context)
            suspend fun finishWith(jpeg: ByteArray?) {
                mutex.withLock {
                    session.markCaptureComplete(jpeg ?: session.bestFrameJpeg)
                }
                runFlashThenEmit()
            }
            if (capture != null) {
                val deferred = CompletableDeferred<ByteArray?>()
                capture.takePicture(
                    mainExecutor,
                    object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            val closed = AtomicBoolean(false)
                            fun closeOnce() {
                                if (closed.compareAndSet(false, true)) {
                                    runCatching { image.close() }
                                }
                            }
                            if (!scope.isActive) {
                                closeOnce()
                                deferred.complete(null)
                                return
                            }
                            try {
                                val job = scope.launch(Dispatchers.IO) {
                                    try {
                                        val jpeg = runCatching {
                                            FrameMetricsAndroid.imageProxyToJpegCapped(
                                                image,
                                                quality = 85,
                                                maxLongSide = CAPTURE_LONG_SIDE,
                                            )
                                        }.getOrNull()
                                        deferred.complete(jpeg)
                                    } finally {
                                        closeOnce()
                                    }
                                }
                                job.invokeOnCompletion { closeOnce() }
                            } catch (_: Exception) {
                                closeOnce()
                                deferred.complete(null)
                            }
                        }

                        override fun onError(exception: ImageCaptureException) {
                            Log.w(TAG, "ImageCapture failed: ${exception.message}")
                            deferred.complete(null)
                        }
                    },
                )
                val jpeg = withTimeoutOrNull(CAPTURE_TIMEOUT_MS) { deferred.await() }
                if (jpeg == null && !deferred.isCompleted) {
                    Log.w(TAG, "ImageCapture timed out — using best analysed frame")
                }
                finishWith(jpeg)
            } else {
                finishWith(null)
            }
        }
    }

    fun startHoldThenCapture() {
        if (holding.get() || capturing.get() || emitted.get()) return
        holding.set(true)
        holdController.start(System.currentTimeMillis())
        smoother.setHoldVisible(true)
        scope.launch(Dispatchers.Main) {
            while (holding.get() && !emitted.get()) {
                val now = System.currentTimeMillis()
                val moving = CaptureSteadiness.isMoving(lastMotion.get())
                val decision = captureDecisionRef.get()
                val steady = !moving &&
                    decision != AutoCaptureDecision.BLOCKED_BLUR &&
                    decision != AutoCaptureDecision.BLOCKED_GLARE &&
                    decision != AutoCaptureDecision.BLOCKED_MOTION &&
                    decision != AutoCaptureDecision.WAIT_VALIDATION
                when (holdController.onCheck(steady, now)) {
                    CaptureHoldEvent.CONTINUE -> {
                        smoother.setCaptureProgress(holdController.progress(now))
                        delay(32L)
                    }
                    CaptureHoldEvent.CANCEL -> {
                        cancelHoldAndResume()
                        return@launch
                    }
                    CaptureHoldEvent.FIRE -> {
                        smoother.setCaptureProgress(1f)
                        fireImageCapture()
                        return@launch
                    }
                }
            }
        }
    }

    fun handleStillJpeg(bytes: ByteArray) {
        stopLiveAnalysis()
        if (emitted.get()) return
        scope.launch(Dispatchers.IO) {
            try {
                WineLabelDictionary.load()
                val first = labelOcr().recognize(bytes)
                val ocr = labelOcr().recognizeWithEnhancement(bytes, first)
                withContext(Dispatchers.Main) {
                    if (emitted.get()) return@withContext
                    mutex.withLock {
                        session.reset()
                        session.acceptStill(ocr, bytes)
                    }
                    emitResult(usedFallback = true)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Still OCR failed: ${e.message}")
                withContext(Dispatchers.Main) {
                    if (!emitted.get()) {
                        resumeLiveAnalysis()
                        cameraError = "still"
                    }
                }
            }
        }
    }

    val stillCapture = rememberPhotoCapture { bytes -> handleStillJpeg(bytes) }
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        stopLiveAnalysis()
        scope.launch(Dispatchers.IO) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes == null) {
                    withContext(Dispatchers.Main) {
                        if (!emitted.get()) {
                            resumeLiveAnalysis()
                            cameraError = "gallery"
                        }
                    }
                    return@launch
                }
                withContext(Dispatchers.Main) { handleStillJpeg(bytes) }
            } catch (e: Exception) {
                Log.w(TAG, "Gallery read failed: ${e.message}")
                withContext(Dispatchers.Main) {
                    if (!emitted.get()) {
                        resumeLiveAnalysis()
                        cameraError = "gallery"
                    }
                }
            }
        }
    }

    BackHandler {
        stopLiveAnalysis()
        onDismiss()
    }

    DisposableEffect(Unit) {
        onDispose {
            stopLiveAnalysis()
            analyzing.set(true)
            capturing.set(true)
            val mainExecutor = ContextCompat.getMainExecutor(context)
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener(
                {
                    try {
                        val provider = cameraProviderRef.get() ?: if (future.isDone) future.get() else null
                        provider?.unbindAll()
                    } catch (e: Exception) {
                        Log.w(TAG, "Camera unbind on dispose: ${e.message}")
                    } finally {
                        cameraProviderRef.set(null)
                        imageCaptureRef.set(null)
                        analysisExecutor.shutdown()
                        runCatching {
                            runBlocking { mutex.withLock { session.reset() } }
                        }
                        smoother.reset()
                        captureGate.reset()
                        holdController.reset()
                        lastMotionSample.set(null)
                        cameraBound = false
                    }
                },
                mainExecutor,
            )
        }
    }

    val closeCd = stringResource(Res.string.add_live_close)
    val useThisCd = stringResource(Res.string.add_live_use_this)
    val stillCd = stringResource(Res.string.add_live_still_photo)
    val galleryCd = stringResource(Res.string.add_live_gallery)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding(),
    ) {
        if (permissionGranted && cameraError != "denied") {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        previewViewRef.set(this)
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { previewView ->
                    previewViewRef.set(previewView)
                    // Overlay state updates at ~60 fps recompose this AndroidView.
                    // Bind exactly once — re-registering listeners each frame caused flicker.
                    if (cameraBound || !cameraBindStarted.compareAndSet(false, true)) return@AndroidView
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    cameraProviderFuture.addListener(
                        {
                            try {
                                val cameraProvider = cameraProviderFuture.get()
                                cameraProviderRef.set(cameraProvider)
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val resolutionSelector = ResolutionSelector.Builder()
                                    .setResolutionStrategy(
                                        ResolutionStrategy(
                                            Size(1920, 1080),
                                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                                        ),
                                    )
                                    .build()
                                val analysis = ImageAnalysis.Builder()
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                                    .setResolutionSelector(resolutionSelector)
                                    .build()
                                analysis.setAnalyzer(analysisExecutor) { proxy ->
                                    analyzeFrame(
                                        proxy = proxy,
                                        session = session,
                                        analyzing = analyzing,
                                        liveEnabled = liveEnabled,
                                        capturing = capturing,
                                        lastOcrAt = lastOcrAt,
                                        lastOcrMs = lastOcrMs,
                                        mutex = mutex,
                                        debugOverlayEnabled = debugOverlayEnabled,
                                        previewViewRef = previewViewRef,
                                        mappingRef = mappingRef,
                                        outlineSourceRef = outlineSourceRef,
                                        lastMotionSample = lastMotionSample,
                                        lastMotion = lastMotion,
                                        onDetection = { detection ->
                                            scope.launch(Dispatchers.Main) {
                                                progress = detection.progress
                                                val decision = captureGate.onFrame(
                                                    detection.progress.validatedReady,
                                                    detection.metrics,
                                                    detection.motion,
                                                    detection.deliveredAtMs,
                                                )
                                                captureDecisionRef.set(decision)
                                                lastMotion.set(detection.motion)
                                                if (detection.outline != null || detection.lines.isNotEmpty()) {
                                                    smoother.submit(
                                                        outline = detection.outline,
                                                        lines = detection.lines,
                                                        nowMs = detection.deliveredAtMs,
                                                        moving = CaptureSteadiness.isMoving(detection.motion),
                                                        motionScore = detection.motion.amount,
                                                        previewWidth = detection.previewWidth,
                                                        previewHeight = detection.previewHeight,
                                                    )
                                                } else if (CaptureSteadiness.isMoving(detection.motion)) {
                                                    // Phone moved and this frame has no fresh geometry —
                                                    // clear stale boxes so they never sit on a moved image.
                                                    smoother.invalidateForMotion(detection.deliveredAtMs)
                                                }
                                                val debug = detection.debug
                                                if (debug != null) {
                                                    debugSnapshot = debug.copy(
                                                        autoCaptureDecision = decision.name,
                                                    )
                                                }
                                                if (detection.progress.validatedReady &&
                                                    decision == AutoCaptureDecision.READY &&
                                                    !holding.get() &&
                                                    !capturing.get() &&
                                                    !emitted.get()
                                                ) {
                                                    startHoldThenCapture()
                                                }
                                            }
                                        },
                                        onModelError = {
                                            scope.launch(Dispatchers.Main) {
                                                cameraError = "model"
                                            }
                                        },
                                        onOcrOk = {
                                            scope.launch(Dispatchers.Main) {
                                                if (cameraError == "model") cameraError = null
                                            }
                                        },
                                    )
                                }

                                val rotation = previewView.display?.rotation ?: Surface.ROTATION_0
                                fun bindWithCapture(includeCapture: Boolean): Boolean {
                                    return try {
                                        cameraProvider.unbindAll()
                                        val captureResolution = ResolutionSelector.Builder()
                                            .setResolutionStrategy(
                                                ResolutionStrategy(
                                                    Size(CAPTURE_LONG_SIDE, 1800),
                                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                                                ),
                                            )
                                            .build()
                                        val imageCapture = if (includeCapture) {
                                            ImageCapture.Builder()
                                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                                .setResolutionSelector(captureResolution)
                                                .build()
                                        } else {
                                            null
                                        }
                                        val vw = previewView.width.coerceAtLeast(1)
                                        val vh = previewView.height.coerceAtLeast(1)
                                        val viewPort = ViewPort.Builder(Rational(vw, vh), rotation)
                                            .setScaleType(ViewPort.FILL_CENTER)
                                            .build()
                                        val groupBuilder = UseCaseGroup.Builder()
                                            .setViewPort(viewPort)
                                            .addUseCase(preview)
                                            .addUseCase(analysis)
                                        if (imageCapture != null) groupBuilder.addUseCase(imageCapture)
                                        cameraProvider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            groupBuilder.build(),
                                        )
                                        imageCaptureRef.set(imageCapture)
                                        true
                                    } catch (e: Exception) {
                                        Log.w(TAG, "Bind includeCapture=$includeCapture failed: ${e.message}")
                                        false
                                    }
                                }

                                val bound = if (previewView.width > 0 && previewView.height > 0) {
                                    bindWithCapture(true) || bindWithCapture(false)
                                } else {
                                    // View not laid out yet — bind without ViewPort first, rebind on layout.
                                    try {
                                        cameraProvider.unbindAll()
                                        val imageCapture = ImageCapture.Builder()
                                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                            .setResolutionSelector(
                                                ResolutionSelector.Builder()
                                                    .setResolutionStrategy(
                                                        ResolutionStrategy(
                                                            Size(CAPTURE_LONG_SIDE, 1800),
                                                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                                                        ),
                                                    )
                                                    .build(),
                                            )
                                            .build()
                                        try {
                                            cameraProvider.bindToLifecycle(
                                                lifecycleOwner,
                                                CameraSelector.DEFAULT_BACK_CAMERA,
                                                preview,
                                                analysis,
                                                imageCapture,
                                            )
                                            imageCaptureRef.set(imageCapture)
                                            true
                                        } catch (_: Exception) {
                                            cameraProvider.unbindAll()
                                            cameraProvider.bindToLifecycle(
                                                lifecycleOwner,
                                                CameraSelector.DEFAULT_BACK_CAMERA,
                                                preview,
                                                analysis,
                                            )
                                            imageCaptureRef.set(null)
                                            true
                                        }
                                    } catch (e: Exception) {
                                        Log.e(TAG, "Camera bind failed: ${e.message}")
                                        false
                                    }.also { ok ->
                                        if (ok) {
                                            previewView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                                                if (!viewPortApplied.get() &&
                                                    previewView.width > 0 &&
                                                    previewView.height > 0 &&
                                                    viewPortApplied.compareAndSet(false, true)
                                                ) {
                                                    // Rebind once with shared ViewPort when size is known.
                                                    bindWithCapture(imageCaptureRef.get() != null) ||
                                                        bindWithCapture(false)
                                                }
                                            }
                                        }
                                    }
                                }

                                if (bound) {
                                    cameraBound = true
                                    if (cameraError == "error") cameraError = null
                                } else {
                                    cameraBindStarted.set(false)
                                    cameraError = "error"
                                }
                            } catch (e: Exception) {
                                Log.e(TAG, "Camera bind failed: ${e.message}")
                                cameraBindStarted.set(false)
                                cameraError = "error"
                            }
                        },
                        ContextCompat.getMainExecutor(context),
                    )
                },
            )

            // Overlay state lives in this child so 60 fps draws do not recompose
            // the camera AndroidView / top panel.
            IsolatedScanOverlay(
                smoother = smoother,
                flashAlpha = flashAlpha,
                animating = { !emitted.get() },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(Modifier.fillMaxSize().background(Color(0xFF1A1A20)))
        }

        val searchingCd = stringResource(Res.string.add_live_status_searching)
        val confirmCd = stringResource(Res.string.add_live_status_to_confirm)
        val validatedCd = stringResource(Res.string.add_live_status_validated)
        val domainLabel = stringResource(Res.string.add_live_progress_domain)
        val appellationLabel = stringResource(Res.string.add_live_progress_appellation)
        val vintageLabel = stringResource(Res.string.add_live_progress_vintage)
        val cuveeLabel = stringResource(Res.string.add_live_progress_cuvee)
        val grapeLabel = stringResource(Res.string.add_live_progress_grape)
        val eanLabel = stringResource(Res.string.add_live_progress_ean)

        Column(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        .semantics { contentDescription = closeCd }
                        .clickable {
                            stopLiveAnalysis()
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null, tint = Color.White)
                }
            }

            val topRows = listOf(
                domainLabel to progress.domain,
                appellationLabel to progress.appellation,
                vintageLabel to progress.vintage,
                cuveeLabel to progress.cuvee,
                grapeLabel to progress.grape,
            ).filter { it.second.hasValue }

            if (topRows.isNotEmpty() || !progress.ean.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.42f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    topRows.forEach { (label, reading) ->
                        TopFieldLine(
                            label = label,
                            reading = reading,
                            searchingCd = searchingCd,
                            confirmCd = confirmCd,
                            validatedCd = validatedCd,
                        )
                    }
                    progress.ean?.takeIf { it.isNotBlank() }?.let { code ->
                        TopFieldLine(
                            label = eanLabel,
                            reading = FieldReading(
                                status = FieldReadingStatus.VALIDATED,
                                value = code,
                            ),
                            searchingCd = searchingCd,
                            confirmCd = confirmCd,
                            validatedCd = validatedCd,
                        )
                    }
                }
            }

            if (showDebugOverlay) {
                Spacer(Modifier.height(8.dp))
                DebugScanOverlay(
                    snapshot = debugSnapshot,
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .heightIn(max = 220.dp),
                )
            }
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            val hintText = when (progress.hint) {
                ScanHint.GLARE -> stringResource(Res.string.add_live_hint_glare)
                ScanHint.TOO_FAR -> stringResource(Res.string.add_live_hint_too_far)
                ScanHint.TOO_CLOSE -> stringResource(Res.string.add_live_hint_too_close)
                ScanHint.TOO_DARK -> stringResource(Res.string.add_live_hint_too_dark)
                ScanHint.HOLD_STEADY -> stringResource(Res.string.add_live_hint_hold_steady)
                ScanHint.TURN_SLOWLY -> stringResource(Res.string.add_live_hint_turn_slowly)
                ScanHint.CUT_OFF -> stringResource(Res.string.add_live_hint_cut_off)
                ScanHint.HOLD_FOR_CAPTURE -> stringResource(Res.string.add_live_hint_hold_for_capture)
                ScanHint.NONE -> null
            }
            val activityText = when {
                progress.finished || capturing.get() || holding.get() ->
                    if (holding.get() && !progress.finished) {
                        stringResource(Res.string.add_live_hint_hold_for_capture)
                    } else {
                        stringResource(Res.string.add_live_activity_done)
                    }
                hintText != null -> null
                progress.activity == ScanActivity.SKIPPED_BLURRY ->
                    stringResource(Res.string.add_live_activity_blurry)
                progress.activity == ScanActivity.NO_TEXT ->
                    stringResource(Res.string.add_live_activity_no_text)
                progress.activity == ScanActivity.ANALYZING &&
                    progress.stableCount == 0 &&
                    listOf(progress.domain, progress.appellation, progress.vintage, progress.cuvee, progress.grape)
                        .none { it.hasValue } ->
                    stringResource(Res.string.add_live_activity_analyzing)
                else -> null
            }
            (hintText ?: activityText)?.let {
                Text(
                    it,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.W600,
                    modifier = Modifier
                        .padding(bottom = 10.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }

            when (cameraError) {
                "denied" -> Text(
                    stringResource(Res.string.add_live_camera_denied),
                    color = Color(0xFFFFB4B4),
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                "error" -> Text(
                    stringResource(Res.string.add_live_camera_error),
                    color = Color(0xFFFFB4B4),
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                "model" -> Text(
                    stringResource(Res.string.add_live_model_pending),
                    color = Color(0xFFFFE0A0),
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                "gallery" -> Text(
                    stringResource(Res.string.add_live_gallery_error),
                    color = Color(0xFFFFB4B4),
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                "still" -> Text(
                    stringResource(Res.string.add_live_still_error),
                    color = Color(0xFFFFB4B4),
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ProgressChip(domainLabel, progress.domain)
                ProgressChip(appellationLabel, progress.appellation)
                ProgressChip(vintageLabel, progress.vintage)
                ProgressChip(cuveeLabel, progress.cuvee)
                ProgressChip(grapeLabel, progress.grape)
            }

            Spacer(Modifier.height(12.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FallbackButton(
                    icon = { Icon(Icons.Filled.PhotoCamera, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                    label = stillCd,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        stopLiveAnalysis()
                        stillCapture()
                    },
                )
                FallbackButton(
                    icon = { Icon(Icons.Filled.Collections, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                    label = galleryCd,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        stopLiveAnalysis()
                        galleryLauncher.launch("image/*")
                    },
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(VincentColors.Accent, RoundedCornerShape(14.dp))
                    .semantics { contentDescription = useThisCd }
                    .clickable(onClick = { emitResult(usedFallback = false) }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    useThisCd,
                    color = Color.White,
                    fontWeight = FontWeight.W700,
                    fontSize = 14.sp,
                )
            }
        }
    }
}

@Composable
private fun TopFieldLine(
    label: String,
    reading: FieldReading,
    searchingCd: String,
    confirmCd: String,
    validatedCd: String,
) {
    val statusLabel = when (reading.status) {
        FieldReadingStatus.SEARCHING -> searchingCd
        FieldReadingStatus.TO_CONFIRM -> confirmCd
        FieldReadingStatus.VALIDATED -> validatedCd
    }
    val statusColor = when (reading.status) {
        FieldReadingStatus.SEARCHING -> Color.White.copy(alpha = 0.55f)
        FieldReadingStatus.TO_CONFIRM -> Color(0xFFFFC857)
        FieldReadingStatus.VALIDATED -> VincentColors.Green
    }
    val a11y = "$label : ${reading.value}, $statusLabel"
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 16.dp)
            .semantics(mergeDescendants = true) { contentDescription = a11y },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (reading.status == FieldReadingStatus.VALIDATED) {
            Icon(Icons.Filled.Check, null, tint = VincentColors.Green, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
        } else if (reading.status == FieldReadingStatus.TO_CONFIRM) {
            Text("!", color = statusColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(4.dp))
        }
        Text(
            "$label : ${reading.value}",
            color = Color.White,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.W600,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(statusLabel, color = statusColor, fontSize = 9.sp, fontWeight = FontWeight.W700)
    }
}

@Composable
private fun ProgressChip(label: String, reading: FieldReading) {
    val done = reading.isValidated
    val pending = reading.hasValue && !done
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(22.dp)
                .background(
                    when {
                        done -> VincentColors.Green
                        pending -> Color(0xFFFFC857).copy(alpha = 0.35f)
                        else -> Color.White.copy(alpha = 0.2f)
                    },
                    CircleShape,
                )
                .border(
                    1.dp,
                    when {
                        done -> VincentColors.Green
                        pending -> Color(0xFFFFC857)
                        else -> Color.White.copy(alpha = 0.35f)
                    },
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                done -> Icon(Icons.Filled.Check, contentDescription = label, tint = Color.White, modifier = Modifier.size(14.dp))
                pending -> Text("!", color = Color(0xFFFFC857), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            color = if (done || pending) Color.White else Color.White.copy(alpha = 0.7f),
            fontSize = 9.sp,
            fontWeight = FontWeight.W600,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Owns overlay animation state so camera PreviewView / panels are not recomposed
 * at display refresh. [ScanOverlayCanvas] reads [overlayState] during draw.
 */
@Composable
private fun IsolatedScanOverlay(
    smoother: OverlaySmoother,
    flashAlpha: Float,
    animating: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    val overlayState = remember { mutableStateOf(SmoothedOverlay()) }
    LaunchedEffect(smoother) {
        while (true) {
            withFrameNanos {
                if (!animating()) return@withFrameNanos
                val next = smoother.animate(System.currentTimeMillis())
                if (next != overlayState.value) {
                    overlayState.value = next
                }
            }
        }
    }
    ScanOverlayCanvas(
        overlayState = overlayState,
        flashAlpha = flashAlpha,
        modifier = modifier,
    )
}

@Composable
private fun DebugScanOverlay(snapshot: ScanDebugSnapshot?, modifier: Modifier = Modifier) {
    val text = buildString {
        appendLine("debug_scan_overlay")
        if (snapshot == null) {
            appendLine("(waiting…)")
            return@buildString
        }
        appendLine("frames ok=${snapshot.framesAnalysed} skipBlur=${snapshot.framesSkippedBlurry}")
        if (snapshot.ocrMs >= 0) appendLine("ocrMs=${snapshot.ocrMs}")
        appendLine(
            "sharp=${"%.2f".format(snapshot.sharpness)} bright=${"%.2f".format(snapshot.brightness)} glare=${"%.2f".format(snapshot.glare)} lines=${snapshot.lineCount}",
        )
        appendLine("dict=${if (snapshot.dictionaryLoaded) "loaded" else "missing"} reset=${snapshot.lastResetReason.ifBlank { "-" }}")
        appendLine("bottleStreak=${snapshot.bottleChangeStreak}")
        appendLine("outline=${snapshot.outlineSource} ready=${snapshot.validatedReady}")
        if (snapshot.autoCaptureDecision.isNotBlank()) {
            appendLine("capture=${snapshot.autoCaptureDecision}")
        }
        if (snapshot.appVersion.isNotBlank()) appendLine("app=${snapshot.appVersion}")
        if (snapshot.sensorRotation >= 0 || snapshot.bufferWidth > 0) {
            appendLine(
                "sensorRot=${snapshot.sensorRotation} buf=${snapshot.bufferWidth}x${snapshot.bufferHeight} " +
                    "crop=${snapshot.cropLeft},${snapshot.cropTop}-${snapshot.cropRight},${snapshot.cropBottom}",
            )
            appendLine(
                "uprightCrop=${snapshot.uprightCropWidth}x${snapshot.uprightCropHeight} " +
                    "preview=${snapshot.previewWidth}x${snapshot.previewHeight} scaleType=${snapshot.scaleType.ifBlank { "-" }}",
            )
            appendLine(
                "displayRot=${snapshot.displayRotation} ocrIn=${snapshot.ocrInputWidth}x${snapshot.ocrInputHeight} " +
                    "frameAgeMs=${snapshot.frameAgeMs} medAng=${"%.1f".format(snapshot.medianLineAngleDeg)} " +
                    "geomFix=${snapshot.geometryCorrected}",
            )
            if (snapshot.firstBoxRaw.isNotBlank()) appendLine("firstBoxRaw=${snapshot.firstBoxRaw}")
        }
        if (snapshot.mappingDebug.isNotBlank()) {
            appendLine(snapshot.mappingDebug)
        }
        appendLine("-- ocr --")
        snapshot.lastOcrLines.take(8).forEach { (t, c) ->
            appendLine("${"%.2f".format(c)} $t")
        }
        appendLine("-- fields --")
        snapshot.fields.forEach { (field, info) ->
            appendLine("${field.name} ${info.status} '${info.value}'")
            info.candidates.take(3).forEach { c ->
                appendLine("  ${c.votes}x ${c.folded}")
            }
            if (info.notValidatedReason.isNotBlank()) {
                appendLine("  why=${info.notValidatedReason}")
            }
        }
    }
    Text(
        text,
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
            .padding(8.dp)
            .verticalScroll(rememberScrollState()),
        color = Color(0xFFB8F5C5),
        fontSize = 9.sp,
        fontFamily = FontFamily.Monospace,
        lineHeight = 11.sp,
    )
}

@Composable
private fun FallbackButton(
    icon: @Composable () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .height(42.dp)
            .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
            .semantics { contentDescription = label }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        icon()
        Spacer(Modifier.width(6.dp))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.W600)
    }
}

/** Detection payload posted from the analysis thread to Main. */
private data class ScanDetection(
    val progress: LabelScanProgress,
    val debug: ScanDebugSnapshot?,
    val metrics: FrameMetrics,
    val motion: MotionMeasure,
    val outline: LabelOutline?,
    val lines: List<OverlayLineTarget>,
    val deliveredAtMs: Long,
    val previewWidth: Float = 0f,
    val previewHeight: Float = 0f,
)

private fun analyzeFrame(
    proxy: ImageProxy,
    session: LabelScanSession,
    analyzing: AtomicBoolean,
    liveEnabled: AtomicBoolean,
    capturing: AtomicBoolean,
    lastOcrAt: AtomicLong,
    lastOcrMs: AtomicLong = AtomicLong(-1L),
    mutex: Mutex,
    debugOverlayEnabled: AtomicBoolean = AtomicBoolean(false),
    previewViewRef: AtomicReference<PreviewView?>,
    mappingRef: AtomicReference<ScanViewMapping?>,
    outlineSourceRef: AtomicReference<OutlineSource>,
    lastMotionSample: AtomicReference<CaptureMotionSample?>,
    lastMotion: AtomicReference<MotionMeasure>,
    onDetection: (ScanDetection) -> Unit,
    onModelError: () -> Unit,
    onOcrOk: () -> Unit,
) {
    val startedAt = System.currentTimeMillis()
    if (!liveEnabled.get() || session.isFinished || capturing.get() ||
        startedAt - lastOcrAt.get() < OCR_MIN_INTERVAL_MS || analyzing.get()
    ) {
        proxy.close()
        return
    }
    if (!analyzing.compareAndSet(false, true)) {
        proxy.close()
        return
    }
    lastOcrAt.set(startedAt)

    val yPair = FrameMetricsAndroid.yPlane(proxy)
    val earlySharpness = yPair?.let { (luma, size) ->
        FrameMetricsAndroid.fromLuma(luma, size.first, size.second, OcrResult("")).sharpness
    } ?: 1f

    if (shouldSkipBlurry(
            FrameMetrics(sharpness = earlySharpness),
            priorLineCount = session.merged.lines.size,
        )
    ) {
        val delivered = System.currentTimeMillis()
        val motion = MotionMeasure(CaptureSteadiness.MAX_GEO_MOTION + 0.05f, geometric = true)
        lastMotion.set(motion)
        val detection = kotlinx.coroutines.runBlocking {
            mutex.withLock {
                val progress = session.noteBlurrySkip(nowMs = delivered)
                val metrics = FrameMetrics(sharpness = earlySharpness)
                val debug = if (debugOverlayEnabled.get()) {
                    session.debugSnapshot(
                        ocrMs = lastOcrMs.get(),
                        outlineSource = outlineSourceRef.get(),
                        mappingDebug = mappingRef.get()?.debugLine().orEmpty(),
                    )
                } else {
                    null
                }
                ScanDetection(progress, debug, metrics, motion, null, emptyList(), delivered)
            }
        }
        onDetection(detection)
        analyzing.set(false)
        proxy.close()
        return
    }

    val rotation = proxy.imageInfo.rotationDegrees
    val crop = proxy.cropRect
    val uprightCrop = ScanCoordinateMapper.rotateCropToUpright(
        left = crop.left,
        top = crop.top,
        right = crop.right,
        bottom = crop.bottom,
        bufferWidth = proxy.width,
        bufferHeight = proxy.height,
        rotationDegrees = rotation,
    )
    val uprightCropW = (uprightCrop.right - uprightCrop.left).toInt().coerceAtLeast(1)
    val uprightCropH = (uprightCrop.bottom - uprightCrop.top).toInt().coerceAtLeast(1)
    val displayRotation = previewViewRef.get()?.display?.rotation ?: -1
    val analysisStartedAt = startedAt

    // Crop to ViewPort FOV, then rotate — OCR coords = upright-crop space
    // (same FOV as PreviewView). Never OCR the full buffer: that is wider than
    // the preview and caused a regular ~full/crop scale misplacement on device.
    val uprightBitmap = FrameMetricsAndroid.imageProxyToUprightBitmap(proxy, maxLongSide = 0)

    kotlinx.coroutines.runBlocking {
        try {
            mutex.withLock {
                if (!liveEnabled.get() || session.isFinished || capturing.get()) return@withLock
                var ocrInputW = uprightCropW
                var ocrInputH = uprightCropH
                val rawMlKit = try {
                    if (uprightBitmap != null) {
                        ocrInputW = uprightBitmap.width
                        ocrInputH = uprightBitmap.height
                        // Offline bundled barcode pass (EAN/UPC) before OCR recycle.
                        if (session.stableEan == null) {
                            val rawEan = LiveBarcodeScan.scanBitmap(uprightBitmap)
                            session.acceptBarcode(rawEan)
                        }
                        MlKitLabelOcr.recognizeBitmap(uprightBitmap)
                    } else {
                        OcrResult("")
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "OCR frame failed: ${e.message}")
                    if (e.message?.contains("model", ignoreCase = true) == true ||
                        e.message?.contains("download", ignoreCase = true) == true
                    ) {
                        onModelError()
                    }
                    OcrResult("")
                } finally {
                    uprightBitmap?.recycle()
                }
                val rawFirstBox = rawMlKit.lines.firstOrNull()?.box
                // Display geometry stays in upright-crop OCR pixels (scale only if capped).
                val displayOcr = OcrUprightNormalizer.scaleToImageSize(
                    rawMlKit,
                    ocrInputW,
                    ocrInputH,
                )
                val readingOcr = OcrUprightNormalizer.forReading(displayOcr)
                val geometryCorrected = readingOcr.lines.size != displayOcr.lines.size ||
                    readingOcr.lines.map { it.text } != displayOcr.lines.map { it.text }
                val deliveredAt = System.currentTimeMillis()
                lastOcrMs.set(deliveredAt - startedAt)
                if (displayOcr.lines.isNotEmpty() || displayOcr.fullText.isNotBlank()) {
                    onOcrOk()
                }
                val metrics = yPair?.let { (luma, size) ->
                    FrameMetricsAndroid.fromLuma(luma, size.first, size.second, readingOcr)
                } ?: FrameMetrics(
                    sharpness = earlySharpness,
                    lineCount = readingOcr.lines.size,
                    meanRelativeHeight = readingOcr.lines.map { it.relativeHeight }.let {
                        if (it.isEmpty()) 0f else it.sum() / it.size
                    },
                )
                if (!liveEnabled.get() || session.isFinished || capturing.get()) return@withLock

                val previewView = previewViewRef.get()
                val viewW = (previewView?.width ?: 0).toFloat().coerceAtLeast(1f)
                val viewH = (previewView?.height ?: 0).toFloat().coerceAtLeast(1f)
                val mapping = ScanCoordinateMapper.compute(
                    ScanMappingInput(
                        bufferWidth = proxy.width,
                        bufferHeight = proxy.height,
                        rotationDegrees = rotation,
                        cropLeft = crop.left,
                        cropTop = crop.top,
                        cropRight = crop.right,
                        cropBottom = crop.bottom,
                        viewWidth = viewW,
                        viewHeight = viewH,
                        ocrSpace = OcrSpace.UPRIGHT_CROP,
                    ),
                )
                mappingRef.set(mapping)

                // Outline in upright-crop space (same as OCR boxes).
                val outlineUpright = if (displayOcr.lines.isNotEmpty()) {
                    LabelOutlineDetector.detect(
                        lines = displayOcr.lines,
                        imageWidth = ocrInputW,
                        imageHeight = ocrInputH,
                        luma = null, // luma is full-buffer; edge refine needs crop-space luma
                        lumaWidth = 0,
                        lumaHeight = 0,
                        rotationDegrees = 0,
                        bufferWidth = ocrInputW,
                        bufferHeight = ocrInputH,
                    )
                } else {
                    LabelOutline()
                }
                // Drop unreliable outlines (table / bottle base, not the label).
                val reliableOutline = if (
                    outlineUpright.isEmpty ||
                    !LabelOutlineDetector.isReliable(outlineUpright, displayOcr.lines, ocrInputW, ocrInputH)
                ) {
                    LabelOutline()
                } else {
                    outlineUpright
                }
                outlineSourceRef.set(reliableOutline.source)

                val sample = CaptureSteadiness.sample(reliableOutline, displayOcr.lines, displayOcr.fullText)
                val motion = CaptureSteadiness.measure(
                    lastMotionSample.get(),
                    sample,
                    ocrInputW,
                    ocrInputH,
                )
                lastMotionSample.set(sample)
                lastMotion.set(motion)

                var p = if (!shouldSkipBlurry(metrics, session.merged.lines.size) || readingOcr.lines.isNotEmpty()) {
                    val jpegProvider: (() -> ByteArray?)? =
                        if (readingOcr.lines.size >= 2 && metrics.sharpness >= 0.25f) {
                            { FrameMetricsAndroid.imageProxyToJpeg(proxy, quality = 65) }
                        } else {
                            null
                        }
                    session.acceptFrame(readingOcr, metrics, jpegProvider, nowMs = deliveredAt)
                } else {
                    session.progress()
                }

                val hold = p.validatedReady &&
                    metrics.sharpness >= AutoCaptureGate.MIN_SHARPNESS * 0.85f &&
                    !CaptureSteadiness.isMoving(motion)
                p = session.noteOverlayHints(
                    cutOff = reliableOutline.cutOff,
                    holdForCapture = hold && p.validatedReady,
                    nowMs = deliveredAt,
                )

                val readings = ScanOverlayLinker.readingsFromProgress(p)
                val styles = ScanOverlayLinker.link(displayOcr.lines, readings)
                val labels = ScanOverlayLinker.displayTexts(displayOcr.lines, styles, readings)
                val mappedOutline = if (!reliableOutline.isEmpty) {
                    reliableOutline.copy(points = mapping.mapCorners(reliableOutline.points))
                } else {
                    null
                }
                val lineTargets = displayOcr.lines.mapIndexed { i, line ->
                    val style = styles.getOrElse(i) { OverlayLineStyle(OverlayLineKind.NEUTRAL) }
                    OverlayLineTarget(
                        corners = mapping.mapCorners(ocrLineCorners(line)),
                        text = line.text,
                        kind = style.kind,
                        field = style.field,
                        displayText = labels.getOrElse(i) { line.text },
                    )
                }
                val frameAgeMs = deliveredAt - analysisStartedAt
                val debug = if (debugOverlayEnabled.get()) {
                    session.debugSnapshot(
                        ocrMs = lastOcrMs.get(),
                        outlineSource = reliableOutline.source,
                        mappingDebug = mapping.debugLine(),
                    ).copy(
                        sensorRotation = rotation,
                        bufferWidth = proxy.width,
                        bufferHeight = proxy.height,
                        cropLeft = crop.left,
                        cropTop = crop.top,
                        cropRight = crop.right,
                        cropBottom = crop.bottom,
                        displayRotation = displayRotation,
                        ocrInputWidth = ocrInputW,
                        ocrInputHeight = ocrInputH,
                        medianLineAngleDeg = OcrUprightNormalizer.medianLineAngleDegrees(rawMlKit.lines),
                        firstBoxRaw = rawFirstBox?.let {
                            "L${it.left.toInt()},T${it.top.toInt()},R${it.right.toInt()},B${it.bottom.toInt()}"
                        }.orEmpty(),
                        geometryCorrected = geometryCorrected,
                        appVersion = "${getAppVersion()} sha=${BuildConfig.GIT_SHA}",
                        previewWidth = viewW.toInt(),
                        previewHeight = viewH.toInt(),
                        scaleType = mapping.scaleType,
                        frameAgeMs = frameAgeMs,
                        uprightCropWidth = uprightCropW,
                        uprightCropHeight = uprightCropH,
                    )
                } else {
                    null
                }
                if (liveEnabled.get() || !capturing.get()) {
                    onDetection(
                        ScanDetection(
                            progress = p,
                            debug = debug,
                            metrics = metrics,
                            motion = motion,
                            outline = mappedOutline,
                            lines = lineTargets,
                            deliveredAtMs = deliveredAt,
                            previewWidth = viewW,
                            previewHeight = viewH,
                        ),
                    )
                }
            }
        } finally {
            analyzing.set(false)
            proxy.close()
        }
    }
}
