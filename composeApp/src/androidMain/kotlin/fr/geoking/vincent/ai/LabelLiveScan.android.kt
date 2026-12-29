package fr.geoking.vincent.ai

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.font.FontFamily
import fr.geoking.vincent.data.Settings
import fr.geoking.vincent.theme.VincentColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
import vincent.composeapp.generated.resources.add_live_hint_glare
import vincent.composeapp.generated.resources.add_live_hint_hold_steady
import vincent.composeapp.generated.resources.add_live_hint_too_close
import vincent.composeapp.generated.resources.add_live_hint_too_dark
import vincent.composeapp.generated.resources.add_live_hint_too_far
import vincent.composeapp.generated.resources.add_live_hint_turn_slowly
import vincent.composeapp.generated.resources.add_live_model_pending
import vincent.composeapp.generated.resources.add_live_progress_appellation
import vincent.composeapp.generated.resources.add_live_progress_cuvee
import vincent.composeapp.generated.resources.add_live_progress_domain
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
/** Brief pause so the user sees the completed / validated panel before the form. */
private const val AUTO_FINISH_HOLD_MS = 650L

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
    val session = remember { LabelScanSession() }
    val analyzing = remember { AtomicBoolean(false) }
    val liveEnabled = remember { AtomicBoolean(true) }
    val emitted = remember { AtomicBoolean(false) }
    val lastOcrAt = remember { AtomicLong(0L) }
    val lastOcrMs = remember { AtomicLong(-1L) }
    val mutex = remember { Mutex() }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val cameraProviderRef = remember { AtomicReference<ProcessCameraProvider?>(null) }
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

    fun stopLiveAnalysis() {
        liveEnabled.set(false)
    }

    fun resumeLiveAnalysis() {
        if (!emitted.get()) {
            liveEnabled.set(true)
        }
    }

    fun emitResult(usedFallback: Boolean = false, alreadyFinished: Boolean = false) {
        if (!emitted.compareAndSet(false, true)) return
        stopLiveAnalysis()
        val p = if (alreadyFinished) session.progress() else session.forceFinish()
        onResultState(
            LabelLiveScanResult(
                ocr = session.merged,
                fields = p.fields,
                bestJpeg = session.bestFrameJpeg,
                usedFallback = usedFallback,
                reviewFields = p.reviewFields.ifEmpty { session.reviewFields() },
            ),
        )
    }

    fun emitAfterAutoFinish(p: LabelScanProgress) {
        if (emitted.get()) return
        scope.launch(Dispatchers.Main) {
            progress = p
            delay(AUTO_FINISH_HOLD_MS)
            if (!emitted.get()) emitResult(usedFallback = false, alreadyFinished = true)
        }
    }

    fun handleStillJpeg(bytes: ByteArray) {
        // Stop live frames first so they cannot merge into / auto-finish over the still.
        stopLiveAnalysis()
        if (emitted.get()) return
        scope.launch(Dispatchers.IO) {
            try {
                WineLabelDictionary.load()
                val first = labelOcr().recognize(bytes)
                val ocr = labelOcr().recognizeWithEnhancement(bytes, first)
                withContext(Dispatchers.Main) {
                    if (emitted.get()) return@withContext
                    session.reset()
                    session.acceptStill(ocr, bytes)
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
            // Flip flags synchronously; unbind camera without blocking this thread on Future.get().
            stopLiveAnalysis()
            analyzing.set(true)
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
                        analysisExecutor.shutdown()
                        session.reset()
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
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { previewView ->
                    if (cameraBound) return@AndroidView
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
                                        lastOcrAt = lastOcrAt,
                                        lastOcrMs = lastOcrMs,
                                        mutex = mutex,
                                        debugOverlayEnabled = debugOverlayEnabled,
                                        onProgress = { p, snap ->
                                            scope.launch(Dispatchers.Main) {
                                                progress = p
                                                if (snap != null) debugSnapshot = snap
                                                if (p.finished) emitAfterAutoFinish(p)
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
                                cameraProvider.unbindAll()
                                cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis,
                                )
                                cameraBound = true
                                if (cameraError == "error") cameraError = null
                            } catch (e: Exception) {
                                Log.e(TAG, "Camera bind failed: ${e.message}")
                                cameraError = "error"
                            }
                        },
                        ContextCompat.getMainExecutor(context),
                    )
                },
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

            if (topRows.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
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
                ScanHint.NONE -> null
            }
            val activityText = when {
                progress.finished -> stringResource(Res.string.add_live_activity_done)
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

            // Compact bottom indicators stay in sync with the top lines.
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
            .heightIn(min = 20.dp)
            .semantics(mergeDescendants = true) { contentDescription = a11y },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (reading.status == FieldReadingStatus.VALIDATED) {
            Icon(Icons.Filled.Check, null, tint = VincentColors.Green, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
        } else if (reading.status == FieldReadingStatus.TO_CONFIRM) {
            Text("!", color = statusColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
        }
        Text(
            "$label : ${reading.value}",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.W600,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(statusLabel, color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.W700)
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

private fun analyzeFrame(
    proxy: ImageProxy,
    session: LabelScanSession,
    analyzing: AtomicBoolean,
    liveEnabled: AtomicBoolean,
    lastOcrAt: AtomicLong,
    lastOcrMs: AtomicLong = AtomicLong(-1L),
    mutex: Mutex,
    debugOverlayEnabled: AtomicBoolean = AtomicBoolean(false),
    onProgress: (LabelScanProgress, ScanDebugSnapshot?) -> Unit,
    onModelError: () -> Unit,
    onOcrOk: () -> Unit,
) {
    val now = System.currentTimeMillis()
    if (!liveEnabled.get() || session.isFinished ||
        now - lastOcrAt.get() < OCR_MIN_INTERVAL_MS || analyzing.get()
    ) {
        proxy.close()
        return
    }
    if (!analyzing.compareAndSet(false, true)) {
        proxy.close()
        return
    }
    lastOcrAt.set(now)

    val yPair = FrameMetricsAndroid.yPlane(proxy)
    val earlySharpness = yPair?.let { (luma, size) ->
        FrameMetricsAndroid.fromLuma(luma, size.first, size.second, OcrResult("")).sharpness
    } ?: 1f

    if (shouldSkipBlurry(
            FrameMetrics(sharpness = earlySharpness),
            priorLineCount = session.merged.lines.size,
        )
    ) {
        val (p, snap) = kotlinx.coroutines.runBlocking {
            mutex.withLock {
                val progress = session.noteBlurrySkip(nowMs = now)
                val snapshot = if (debugOverlayEnabled.get()) {
                    session.debugSnapshot(ocrMs = lastOcrMs.get())
                } else {
                    null
                }
                progress to snapshot
            }
        }
        onProgress(p, snap)
        analyzing.set(false)
        proxy.close()
        return
    }

    runCatching {
        kotlinx.coroutines.runBlocking {
            mutex.withLock {
                val progress = session.noteAnalyzing()
                val snapshot = if (debugOverlayEnabled.get()) {
                    session.debugSnapshot(ocrMs = lastOcrMs.get())
                } else {
                    null
                }
                progress to snapshot
            }
        }
    }.onSuccess { (progress, snap) -> onProgress(progress, snap) }

    val rotation = proxy.imageInfo.rotationDegrees
    val mediaImage = proxy.image
    if (mediaImage == null) {
        analyzing.set(false)
        proxy.close()
        return
    }

    val input = try {
        InputImage.fromMediaImage(mediaImage, rotation)
    } catch (e: Exception) {
        Log.w(TAG, "InputImage failed: ${e.message}")
        analyzing.set(false)
        proxy.close()
        return
    }

    val w = if (rotation == 90 || rotation == 270) proxy.height else proxy.width
    val h = if (rotation == 90 || rotation == 270) proxy.width else proxy.height

    // Keep proxy open until OCR + optional best-frame JPEG encode finish.
    kotlinx.coroutines.runBlocking {
        try {
            mutex.withLock {
                if (!liveEnabled.get() || session.isFinished) return@withLock
                val ocrStarted = System.currentTimeMillis()
                val ocr = try {
                    MlKitLabelOcr.recognizeInputImage(input, w, h)
                } catch (e: Exception) {
                    Log.w(TAG, "OCR frame failed: ${e.message}")
                    if (e.message?.contains("model", ignoreCase = true) == true ||
                        e.message?.contains("download", ignoreCase = true) == true
                    ) {
                        onModelError()
                    }
                    OcrResult("")
                }
                lastOcrMs.set(System.currentTimeMillis() - ocrStarted)
                if (ocr.lines.isNotEmpty() || ocr.fullText.isNotBlank()) {
                    onOcrOk()
                }
                val metrics = yPair?.let { (luma, size) ->
                    FrameMetricsAndroid.fromLuma(luma, size.first, size.second, ocr)
                } ?: FrameMetrics(
                    sharpness = earlySharpness,
                    lineCount = ocr.lines.size,
                    meanRelativeHeight = ocr.lines.map { it.relativeHeight }.let {
                        if (it.isEmpty()) 0f else it.sum() / it.size
                    },
                )
                if (!liveEnabled.get() || session.isFinished) return@withLock
                if (!shouldSkipBlurry(metrics, session.merged.lines.size) || ocr.lines.isNotEmpty()) {
                    // Provider runs only inside acceptFrame when this frame wins best-photo score.
                    val jpegProvider: (() -> ByteArray?)? =
                        if (ocr.lines.size >= 2 && metrics.sharpness >= 0.25f) {
                            { FrameMetricsAndroid.imageProxyToJpeg(proxy, quality = 65) }
                        } else {
                            null
                        }
                    val p = session.acceptFrame(ocr, metrics, jpegProvider, nowMs = now)
                    val snap = if (debugOverlayEnabled.get()) {
                        session.debugSnapshot(ocrMs = lastOcrMs.get())
                    } else {
                        null
                    }
                    if (liveEnabled.get()) onProgress(p, snap)
                }
            }
        } finally {
            analyzing.set(false)
            proxy.close()
        }
    }
}
