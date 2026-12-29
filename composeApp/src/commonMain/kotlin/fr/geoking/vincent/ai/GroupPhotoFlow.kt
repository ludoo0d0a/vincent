package fr.geoking.vincent.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.theme.VincentColors
import fr.geoking.vincent.ui.ColorTag
import fr.geoking.vincent.ui.VCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import vincent.composeapp.generated.resources.Res
import vincent.composeapp.generated.resources.add_group_add_frame
import vincent.composeapp.generated.resources.add_group_batch_title
import vincent.composeapp.generated.resources.add_group_resize
import vincent.composeapp.generated.resources.add_group_resize_hint
import vincent.composeapp.generated.resources.add_group_save_error
import vincent.composeapp.generated.resources.add_group_cap_message
import vincent.composeapp.generated.resources.add_group_cap_title
import vincent.composeapp.generated.resources.add_group_confirm_save
import vincent.composeapp.generated.resources.add_group_continue
import vincent.composeapp.generated.resources.add_group_correction_title
import vincent.composeapp.generated.resources.add_group_delete
import vincent.composeapp.generated.resources.add_group_duplicate_accept
import vincent.composeapp.generated.resources.add_group_duplicate_message
import vincent.composeapp.generated.resources.add_group_edit
import vincent.composeapp.generated.resources.add_group_merge
import vincent.composeapp.generated.resources.add_group_qty
import vincent.composeapp.generated.resources.add_group_remove
import vincent.composeapp.generated.resources.add_group_save_count
import vincent.composeapp.generated.resources.add_group_split
import vincent.composeapp.generated.resources.add_group_suggested_banner
import vincent.composeapp.generated.resources.add_group_to_check
import vincent.composeapp.generated.resources.add_ocr_partial_banner
import vincent.composeapp.generated.resources.back
import vincent.composeapp.generated.resources.cellar_action_cancel
import kotlin.math.max
import kotlin.math.min

/** Result of the multi-bottle group-photo flow (after user confirms save). */
data class GroupPhotoFlowResult(
    val bottles: List<Bottle>,
    /** Aligns 1:1 with [bottles] -- crop JPEG for each bottle label photo. */
    val cropJpegs: List<ByteArray?> = emptyList(),
)

/** Outcome of [GroupPhotoFlowScreen] save: close, keep the session, or show a persist error. */
enum class GroupPhotoSaveStatus { SAVED, KEPT_OPEN, FAILED }

private enum class GroupFlowPhase { CORRECTION, BATCH, EDIT, CAP_SELECT }

private val FramePalette = listOf(
    Color(0xFFE85D4C),
    Color(0xFF3D8BDB),
    Color(0xFF3E9A68),
    Color(0xFFD69A3C),
    Color(0xFF8E5CC7),
    Color(0xFF2A9D8F),
)

/**
 * Full-screen flow: correct bottle frames, batch review, free-tier selection, save.
 * Nothing is persisted until [onSaved] reports [GroupPhotoSaveStatus.SAVED];
 * the caller writes to [fr.geoking.vincent.data.Cellar].
 */
@Composable
fun GroupPhotoFlowScreen(
    session: GroupPhotoSession,
    currentBottleTotal: Int,
    isPro: Boolean,
    onSaved: suspend (GroupPhotoFlowResult) -> GroupPhotoSaveStatus,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var phase by rememberSaveable { mutableStateOf(GroupFlowPhase.CORRECTION.name) }
    var currentPhase by remember(phase) { mutableStateOf(GroupFlowPhase.valueOf(phase)) }
    var draftsTick by remember { mutableStateOf(0) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var mergeFirstId by remember { mutableStateOf<String?>(null) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var pendingDuplicate by remember { mutableStateOf<DuplicateSuggestion?>(null) }
    var capSelected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var drawingNew by remember { mutableStateOf(false) }
    var drawStart by remember { mutableStateOf<Offset?>(null) }
    var drawEnd by remember { mutableStateOf<Offset?>(null) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf(false) }
    var liveResize by remember { mutableStateOf<Pair<String, OcrBox>?>(null) }

    fun requestSave(result: GroupPhotoFlowResult) {
        if (saving || result.bottles.isEmpty()) return
        saving = true
        saveError = false
        scope.launch {
            val status = onSaved(result)
            saving = false
            saveError = status == GroupPhotoSaveStatus.FAILED
        }
    }

    fun refresh() { draftsTick++ }

    LaunchedEffect(Unit) {
        // Initial crop OCR for each group (second pass when weak).
        busy = true
        withContext(Dispatchers.IO) {
            val ocrEngine = groupPhotoOcr()
            for (d in session.drafts()) {
                val (cropOcr, cropJpeg) = ocrEngine.recognizeCrop(
                    jpeg = session.sourceJpeg,
                    frame = d.frame,
                    imageWidth = session.ocr.imageWidth,
                    imageHeight = session.ocr.imageHeight,
                )
                session.applyCropOcr(d.id, cropOcr, cropJpeg)
            }
        }
        busy = false
        refresh()
        pendingDuplicate = session.duplicateSuggestions().firstOrNull()
    }

    fun reOcrAffected(ids: List<String>) {
        scope.launch {
            busy = true
            withContext(Dispatchers.IO) {
                val ocrEngine = groupPhotoOcr()
                for (id in ids) {
                    val d = session.draft(id) ?: continue
                    val (cropOcr, cropJpeg) = ocrEngine.recognizeCrop(
                        jpeg = session.sourceJpeg,
                        frame = d.frame,
                        imageWidth = session.ocr.imageWidth,
                        imageHeight = session.ocr.imageHeight,
                    )
                    session.applyCropOcr(id, cropOcr, cropJpeg)
                }
            }
            busy = false
            refresh()
            pendingDuplicate = session.duplicateSuggestions().firstOrNull()
        }
    }

    val drafts = remember(draftsTick) { session.drafts() }
    val imgW = session.ocr.imageWidth.coerceAtLeast(1).toFloat()
    val imgH = session.ocr.imageHeight.coerceAtLeast(1).toFloat()

    Column(
        Modifier
            .fillMaxSize()
            .background(VincentColors.Bg)
            .imePadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(VincentColors.Surface2)
                    .border(1.dp, VincentColors.Border, RoundedCornerShape(12.dp))
                    .semantics { contentDescription = "Back" }
                    .clickable {
                        when (currentPhase) {
                            GroupFlowPhase.CORRECTION -> onDismiss()
                            GroupFlowPhase.BATCH -> {
                                currentPhase = GroupFlowPhase.CORRECTION
                                phase = currentPhase.name
                            }
                            GroupFlowPhase.EDIT -> {
                                currentPhase = GroupFlowPhase.BATCH
                                phase = currentPhase.name
                                editingId = null
                            }
                            GroupFlowPhase.CAP_SELECT -> {
                                currentPhase = GroupFlowPhase.BATCH
                                phase = currentPhase.name
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.back), tint = VincentColors.Fg, modifier = Modifier.size(18.dp))
            }
            Text(
                when (currentPhase) {
                    GroupFlowPhase.CORRECTION -> stringResource(Res.string.add_group_correction_title)
                    GroupFlowPhase.BATCH, GroupFlowPhase.EDIT -> stringResource(Res.string.add_group_batch_title)
                    GroupFlowPhase.CAP_SELECT -> stringResource(Res.string.add_group_cap_title)
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.W700,
                color = VincentColors.Fg,
            )
            Spacer(Modifier.width(44.dp))
        }

        if (busy || saving) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = VincentColors.Accent)
                Text(stringResource(Res.string.add_ocr_partial_banner), fontSize = 12.sp, color = VincentColors.Muted)
            }
        }
        if (saveError) {
            Text(
                stringResource(Res.string.add_group_save_error),
                fontSize = 12.sp,
                color = VincentColors.Red,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        when (currentPhase) {
            GroupFlowPhase.CORRECTION -> {
                if (session.decision == GroupingDecision.SUGGEST_MULTI) {
                    Text(
                        stringResource(Res.string.add_group_suggested_banner, drafts.size),
                        fontSize = 12.sp,
                        color = VincentColors.Muted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                if (session.capped) {
                    Text(
                        stringResource(Res.string.add_group_cap_message, BottleGrouper.MAX_GROUPS),
                        fontSize = 12.sp,
                        color = VincentColors.Red,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                if (selectedIds.size == 1) {
                    Text(
                        stringResource(Res.string.add_group_resize_hint),
                        fontSize = 12.sp,
                        color = VincentColors.Muted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }

                BoxWithConstraints(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(VincentColors.Surface2),
                ) {
                    val viewW = maxWidth
                    val viewH = maxHeight
                    val scale = min(viewW.value / imgW, viewH.value / imgH)
                    val drawW = imgW * scale
                    val drawH = imgH * scale
                    val offsetX = ((viewW.value - drawW) / 2f).dp
                    val offsetY = ((viewH.value - drawH) / 2f).dp

                    Box(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(drawingNew, draftsTick) {
                                if (!drawingNew) return@pointerInput
                                detectDragGestures(
                                    onDragStart = { drawStart = it; drawEnd = it },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        drawEnd = change.position
                                    },
                                    onDragEnd = {
                                        val a = drawStart
                                        val b = drawEnd
                                        drawStart = null
                                        drawEnd = null
                                        drawingNew = false
                                        if (a != null && b != null) {
                                            val leftPx = min(a.x, b.x)
                                            val topPx = min(a.y, b.y)
                                            val rightPx = max(a.x, b.x)
                                            val bottomPx = max(a.y, b.y)
                                            // Map view to image
                                            val ox = (viewW.value - drawW) / 2f
                                            val oy = (viewH.value - drawH) / 2f
                                            val box = OcrBox(
                                                left = ((leftPx - ox) / scale).coerceIn(0f, imgW),
                                                top = ((topPx - oy) / scale).coerceIn(0f, imgH),
                                                right = ((rightPx - ox) / scale).coerceIn(0f, imgW),
                                                bottom = ((bottomPx - oy) / scale).coerceIn(0f, imgH),
                                            )
                                            val added = session.addFrame(box)
                                            refresh()
                                            if (added != null) reOcrAffected(listOf(added.id))
                                        }
                                    },
                                )
                            },
                    ) {
                        JpegImage(
                            jpeg = session.sourceJpeg,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .width(drawW.dp)
                                .height(drawH.dp),
                            contentDescription = stringResource(Res.string.add_group_correction_title),
                            contentScale = ContentScale.FillBounds,
                        )
                        val density = LocalDensity.current
                        drafts.forEachIndexed { index, d ->
                            val color = FramePalette[index % FramePalette.size]
                            val frame = liveResize?.takeIf { it.first == d.id }?.second ?: d.frame
                            val left = offsetX + (frame.left * scale).dp
                            val top = offsetY + (frame.top * scale).dp
                            val w = (frame.width * scale).dp
                            val h = (frame.height * scale).dp
                            val selected = d.id in selectedIds || d.id == mergeFirstId
                            Box(
                                Modifier
                                    .padding(start = left, top = top)
                                    .size(w, h)
                                    .border(3.dp, if (selected) VincentColors.Accent else color, RoundedCornerShape(6.dp))
                                    .semantics {
                                        contentDescription = "Bottle ${index + 1}: ${d.displayTitle()}"
                                    }
                                    .clickable {
                                        selectedIds = if (d.id in selectedIds) selectedIds - d.id else selectedIds + d.id
                                    },
                            ) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopStart)
                                        .padding(4.dp)
                                        .size(28.dp)
                                        .background(color, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "${index + 1}",
                                        color = Color.White,
                                        fontWeight = FontWeight.W700,
                                        fontSize = 13.sp,
                                    )
                                }
                                Text(
                                    d.displayTitle(),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.W600,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(6.dp)
                                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            if (selectedIds.size == 1 && d.id in selectedIds && !drawingNew) {
                                ResizeHandles(
                                    frame = frame,
                                    offsetXDp = offsetX.value,
                                    offsetYDp = offsetY.value,
                                    scale = scale,
                                    density = density.density,
                                    imageWidth = imgW,
                                    imageHeight = imgH,
                                    onLive = { next -> liveResize = d.id to next },
                                    onCommit = { next ->
                                        liveResize = null
                                        session.resizeFrame(d.id, next)
                                        refresh()
                                        reOcrAffected(listOf(d.id))
                                    },
                                )
                            }
                        }
                        // Live draw preview
                        val a = drawStart
                        val b = drawEnd
                        if (a != null && b != null) {
                            val l = min(a.x, b.x)
                            val t = min(a.y, b.y)
                            val r = max(a.x, b.x)
                            val bt = max(a.y, b.y)
                            Box(
                                Modifier
                                    .padding(start = l.dp, top = t.dp)
                                    .size((r - l).dp, (bt - t).dp)
                                    .border(2.dp, VincentColors.Accent, RoundedCornerShape(4.dp)),
                            )
                        }
                    }
                }

                // Actions
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ActionChip(
                        icon = Icons.AutoMirrored.Filled.MergeType,
                        label = stringResource(Res.string.add_group_merge),
                        enabled = selectedIds.size == 2 || mergeFirstId != null,
                        onClick = {
                            val ids = selectedIds.toList()
                            when {
                                ids.size == 2 -> {
                                    val kept = session.merge(ids[0], ids[1])
                                    selectedIds = emptySet()
                                    mergeFirstId = null
                                    refresh()
                                    kept?.let { reOcrAffected(listOf(it.id)) }
                                }
                                mergeFirstId != null && selectedIds.size == 1 -> {
                                    val other = selectedIds.first()
                                    val kept = session.merge(mergeFirstId!!, other)
                                    selectedIds = emptySet()
                                    mergeFirstId = null
                                    refresh()
                                    kept?.let { reOcrAffected(listOf(it.id)) }
                                }
                                selectedIds.size == 1 -> mergeFirstId = selectedIds.first()
                            }
                        },
                    )
                    ActionChip(
                        icon = Icons.AutoMirrored.Filled.CallSplit,
                        label = stringResource(Res.string.add_group_split),
                        enabled = selectedIds.size == 1,
                        onClick = {
                            val id = selectedIds.firstOrNull() ?: return@ActionChip
                            val d = session.draft(id) ?: return@ActionChip
                            val cut = d.frame.centerX
                            val newId = session.split(id, cut)
                            selectedIds = emptySet()
                            refresh()
                            reOcrAffected(listOfNotNull(id, newId))
                        },
                    )
                    ActionChip(
                        icon = Icons.Filled.Delete,
                        label = stringResource(Res.string.add_group_delete),
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            selectedIds.forEach { session.removeDraft(it) }
                            selectedIds = emptySet()
                            refresh()
                        },
                    )
                    ActionChip(
                        icon = Icons.Filled.Add,
                        label = stringResource(Res.string.add_group_add_frame),
                        enabled = !drawingNew,
                        onClick = { drawingNew = true },
                    )
                    ActionChip(
                        icon = Icons.Filled.CropFree,
                        label = stringResource(Res.string.add_group_resize),
                        enabled = selectedIds.size == 1,
                        onClick = {
                            val id = selectedIds.firstOrNull() ?: return@ActionChip
                            val d = session.draft(id) ?: return@ActionChip
                            val margin = max(d.frame.width, d.frame.height) * 0.12f
                            val expanded = BottleGrouper.expandBounds(
                                d.frame,
                                margin = margin,
                                imageWidth = session.ocr.imageWidth,
                                imageHeight = session.ocr.imageHeight,
                            )
                            session.resizeFrame(id, expanded)
                            refresh()
                            reOcrAffected(listOf(id))
                        },
                    )
                }

                Button(
                    onClick = {
                        currentPhase = GroupFlowPhase.BATCH
                        phase = currentPhase.name
                        pendingDuplicate = session.duplicateSuggestions().firstOrNull()
                    },
                    enabled = drafts.isNotEmpty() && !busy,
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VincentColors.Accent, contentColor = Color.White),
                ) {
                    Text(stringResource(Res.string.add_group_continue), fontWeight = FontWeight.W700)
                }
            }

            GroupFlowPhase.BATCH -> {
                pendingDuplicate?.let { dup ->
                    AlertDialog(
                        onDismissRequest = { pendingDuplicate = null },
                        title = { Text(dup.label) },
                        text = {
                            Text(stringResource(Res.string.add_group_duplicate_message, dup.suggestedQuantity))
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                session.acceptDuplicateSuggestion(dup)
                                pendingDuplicate = session.duplicateSuggestions().firstOrNull()
                                refresh()
                            }) { Text(stringResource(Res.string.add_group_duplicate_accept)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingDuplicate = null }) {
                                Text(stringResource(Res.string.cellar_action_cancel))
                            }
                        },
                    )
                }

                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    session.includedDrafts().forEachIndexed { index, d ->
                        val color = FramePalette[index % FramePalette.size]
                        VCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier
                                            .size(28.dp)
                                            .background(color, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("${index + 1}", color = Color.White, fontWeight = FontWeight.W700, fontSize = 13.sp)
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(d.displayTitle(), fontWeight = FontWeight.W700, fontSize = 14.sp, color = VincentColors.Fg)
                                        if (d.needsCheck) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Filled.Warning, contentDescription = null, tint = VincentColors.Accent, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    stringResource(Res.string.add_group_to_check),
                                                    fontSize = 11.sp,
                                                    color = VincentColors.Accent,
                                                    fontWeight = FontWeight.W600,
                                                )
                                            }
                                        }
                                    }
                                    ColorTag(d.fields.let { colorOf(it.colorText()) })
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(stringResource(Res.string.add_group_qty), fontSize = 12.sp, color = VincentColors.Muted)
                                    TextButton(onClick = {
                                        session.setQuantity(d.id, (d.quantity - 1).coerceAtLeast(1))
                                        refresh()
                                    }) { Text("-", fontSize = 18.sp) }
                                    Text("${d.quantity}", fontWeight = FontWeight.W700, fontSize = 16.sp)
                                    TextButton(onClick = {
                                        session.setQuantity(d.id, d.quantity + 1)
                                        refresh()
                                    }) { Text("+", fontSize = 18.sp) }
                                    Spacer(Modifier.weight(1f))
                                    TextButton(onClick = {
                                        editingId = d.id
                                        currentPhase = GroupFlowPhase.EDIT
                                        phase = currentPhase.name
                                    }) {
                                        Icon(Icons.Filled.Edit, contentDescription = stringResource(Res.string.add_group_edit), modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(Res.string.add_group_edit))
                                    }
                                    TextButton(onClick = {
                                        session.setIncluded(d.id, false)
                                        refresh()
                                    }) {
                                        Text(stringResource(Res.string.add_group_remove), color = VincentColors.Red)
                                    }
                                }
                            }
                        }
                    }
                }

                val units = session.includedDrafts().sumOf { it.quantity }
                Button(
                    onClick = {
                        val plan = session.planSave(currentBottleTotal, isPro)
                        if (plan.exceedsCap) {
                            capSelected = session.selectFittingIds(currentBottleTotal, isPro)
                            currentPhase = GroupFlowPhase.CAP_SELECT
                            phase = currentPhase.name
                        } else {
                            val result = session.buildBottlesToSave(currentBottleTotal, isPro)
                            if (result.savedCount > 0) {
                                requestSave(
                                    GroupPhotoFlowResult(
                                        bottles = result.bottles,
                                        cropJpegs = session.cropJpegsFor(result.draftIds),
                                    ),
                                )
                            }
                        }
                    },
                    enabled = session.includedDrafts().isNotEmpty() && !busy && !saving,
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VincentColors.Accent, contentColor = Color.White),
                ) {
                    Text(
                        stringResource(Res.string.add_group_confirm_save, units),
                        fontWeight = FontWeight.W700,
                    )
                }
            }

            GroupFlowPhase.EDIT -> {
                val d = editingId?.let { session.draft(it) }
                if (d == null) {
                    currentPhase = GroupFlowPhase.BATCH
                    phase = currentPhase.name
                } else {
                    DraftEditForm(
                        draft = d,
                        onSave = { updated ->
                            session.updateDraft(d.id) { updated }
                            refresh()
                            editingId = null
                            currentPhase = GroupFlowPhase.BATCH
                            phase = currentPhase.name
                        },
                        onCancel = {
                            editingId = null
                            currentPhase = GroupFlowPhase.BATCH
                            phase = currentPhase.name
                        },
                    )
                }
            }

            GroupFlowPhase.CAP_SELECT -> {
                val plan = session.planSave(currentBottleTotal, isPro)
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        stringResource(Res.string.add_group_cap_message, plan.fittingUnits),
                        fontSize = 13.sp,
                        color = VincentColors.Fg,
                    )
                    session.includedDrafts().forEach { d ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(VincentColors.Surface2)
                                .clickable {
                                    capSelected = if (d.id in capSelected) capSelected - d.id else {
                                        val next = capSelected + d.id
                                        val units = session.includedDrafts()
                                            .filter { it.id in next }
                                            .sumOf { it.quantity }
                                        if (units <= plan.fittingUnits) next else capSelected
                                    }
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = d.id in capSelected,
                                onCheckedChange = null,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "${d.displayTitle()} ×${d.quantity}",
                                modifier = Modifier.weight(1f),
                                fontWeight = FontWeight.W600,
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        val result = session.buildBottlesToSave(
                            currentTotal = currentBottleTotal,
                            isPro = isPro,
                            selectedIds = capSelected,
                        )
                        if (result.savedCount > 0) {
                            requestSave(
                                GroupPhotoFlowResult(
                                    bottles = result.bottles,
                                    cropJpegs = session.cropJpegsFor(result.draftIds),
                                ),
                            )
                        }
                    },
                    enabled = capSelected.isNotEmpty() && !saving,
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VincentColors.Accent, contentColor = Color.White),
                ) {
                    val n = session.includedDrafts().filter { it.id in capSelected }.sumOf { it.quantity }
                    Text(stringResource(Res.string.add_group_save_count, n), fontWeight = FontWeight.W700)
                }
            }
        }
    }
}

internal enum class ResizeHandle { TL, T, TR, R, BR, B, BL, L }

@Composable
private fun ResizeHandles(
    frame: OcrBox,
    offsetXDp: Float,
    offsetYDp: Float,
    scale: Float,
    density: Float,
    imageWidth: Float,
    imageHeight: Float,
    onLive: (OcrBox) -> Unit,
    onCommit: (OcrBox) -> Unit,
) {
    val handle = 28.dp
    val half = 14.dp
    fun posX(imgX: Float) = (offsetXDp + imgX * scale).dp - half
    fun posY(imgY: Float) = (offsetYDp + imgY * scale).dp - half
    val spots = listOf(
        ResizeHandle.TL to (frame.left to frame.top),
        ResizeHandle.T to (frame.centerX to frame.top),
        ResizeHandle.TR to (frame.right to frame.top),
        ResizeHandle.R to (frame.right to frame.centerY),
        ResizeHandle.BR to (frame.right to frame.bottom),
        ResizeHandle.B to (frame.centerX to frame.bottom),
        ResizeHandle.BL to (frame.left to frame.bottom),
        ResizeHandle.L to (frame.left to frame.centerY),
    )
    var startFrame by remember { mutableStateOf(frame) }
    var acc by remember { mutableStateOf(Offset.Zero) }
    spots.forEach { (kind, xy) ->
        Box(
            Modifier
                .padding(start = posX(xy.first), top = posY(xy.second))
                .size(handle)
                .background(VincentColors.Accent, CircleShape)
                .border(2.dp, Color.White, CircleShape)
                .semantics { contentDescription = "Resize ${kind.name}" }
                .pointerInput(kind) {
                    detectDragGestures(
                        onDragStart = {
                            startFrame = frame
                            acc = Offset.Zero
                        },
                        onDrag = { change, drag ->
                            change.consume()
                            acc += drag
                            val dx = acc.x / (scale * density).coerceAtLeast(0.01f)
                            val dy = acc.y / (scale * density).coerceAtLeast(0.01f)
                            onLive(resizeBox(startFrame, kind, dx, dy, imageWidth, imageHeight))
                        },
                        onDragEnd = {
                            val dx = acc.x / (scale * density).coerceAtLeast(0.01f)
                            val dy = acc.y / (scale * density).coerceAtLeast(0.01f)
                            onCommit(resizeBox(startFrame, kind, dx, dy, imageWidth, imageHeight))
                        },
                    )
                },
        )
    }
}

internal fun resizeBox(
    box: OcrBox,
    handle: ResizeHandle,
    dx: Float,
    dy: Float,
    imageWidth: Float,
    imageHeight: Float,
    minSize: Float = 12f,
): OcrBox {
    var left = box.left
    var top = box.top
    var right = box.right
    var bottom = box.bottom
    when (handle) {
        ResizeHandle.TL -> { left += dx; top += dy }
        ResizeHandle.T -> top += dy
        ResizeHandle.TR -> { right += dx; top += dy }
        ResizeHandle.R -> right += dx
        ResizeHandle.BR -> { right += dx; bottom += dy }
        ResizeHandle.B -> bottom += dy
        ResizeHandle.BL -> { left += dx; bottom += dy }
        ResizeHandle.L -> left += dx
    }
    left = left.coerceIn(0f, imageWidth)
    top = top.coerceIn(0f, imageHeight)
    right = right.coerceIn(0f, imageWidth)
    bottom = bottom.coerceIn(0f, imageHeight)
    if (right - left < minSize) {
        if (handle == ResizeHandle.L || handle == ResizeHandle.TL || handle == ResizeHandle.BL) {
            left = (right - minSize).coerceAtLeast(0f)
        } else {
            right = (left + minSize).coerceAtMost(imageWidth)
        }
    }
    if (bottom - top < minSize) {
        if (handle == ResizeHandle.T || handle == ResizeHandle.TL || handle == ResizeHandle.TR) {
            top = (bottom - minSize).coerceAtLeast(0f)
        } else {
            bottom = (top + minSize).coerceAtMost(imageHeight)
        }
    }
    return OcrBox(left, top, right, bottom)
}

@Composable
private fun ActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) VincentColors.Surface2 else VincentColors.Surface2.copy(alpha = 0.5f))
            .border(1.dp, VincentColors.Border, RoundedCornerShape(10.dp))
            .semantics { contentDescription = label }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = label, tint = if (enabled) VincentColors.Accent else VincentColors.Faint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.W600, color = if (enabled) VincentColors.Fg else VincentColors.Faint)
    }
}

@Composable
private fun DraftEditForm(
    draft: GroupBottleDraft,
    onSave: (GroupBottleDraft) -> Unit,
    onCancel: () -> Unit,
) {
    var domain by rememberSaveable(draft.id) { mutableStateOf(draft.fields.domain.value) }
    var appellation by rememberSaveable(draft.id) { mutableStateOf(draft.fields.appellation.value) }
    var cuvee by rememberSaveable(draft.id) { mutableStateOf(draft.fields.cuvee.value) }
    var vintage by rememberSaveable(draft.id) { mutableStateOf(draft.fields.vintage.value.takeIf { it != "NM" }.orEmpty()) }
    var qty by rememberSaveable(draft.id) { mutableStateOf(draft.quantity) }
    val review = draft.reviewFields

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (review.isNotEmpty()) {
            Text(stringResource(Res.string.add_ocr_partial_banner), fontSize = 12.sp, color = VincentColors.Accent)
        }
        LabeledField("Domaine", domain, "domain" in review) { domain = it }
        LabeledField("Cuvée", cuvee, "cuvee" in review) { cuvee = it }
        LabeledField("Appellation", appellation, "appellation" in review) { appellation = it }
        LabeledField("Millésime", vintage, "vintage" in review) { vintage = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.add_group_qty), Modifier.weight(1f))
            TextButton(onClick = { qty = (qty - 1).coerceAtLeast(1) }) { Text("-") }
            Text("$qty", fontWeight = FontWeight.W700)
            TextButton(onClick = { qty += 1 }) { Text("+") }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val fields = draft.fields.copy(
                    domain = draft.fields.domain.copy(value = domain, confidence = FieldConfidence.HIGH),
                    cuvee = draft.fields.cuvee.copy(value = cuvee, confidence = FieldConfidence.HIGH),
                    appellation = draft.fields.appellation.copy(value = appellation, confidence = FieldConfidence.HIGH),
                    vintage = draft.fields.vintage.copy(
                        value = vintage.ifBlank { "NM" },
                        confidence = FieldConfidence.HIGH,
                    ),
                )
                onSave(draft.copy(fields = fields, quantity = qty))
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = VincentColors.Accent, contentColor = Color.White),
        ) {
            Icon(Icons.Filled.Check, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.add_group_edit), fontWeight = FontWeight.W700)
        }
        TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(Res.string.cellar_action_cancel))
        }
    }
}

@Composable
private fun LabeledField(label: String, value: String, needsReview: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label)
                if (needsReview) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Filled.Warning, contentDescription = stringResource(Res.string.add_group_to_check), tint = VincentColors.Accent, modifier = Modifier.size(14.dp))
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
}
