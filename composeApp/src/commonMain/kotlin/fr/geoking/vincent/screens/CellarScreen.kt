package fr.geoking.vincent.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocalBar
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.geoking.vincent.data.Cellar
import fr.geoking.vincent.data.Features
import fr.geoking.vincent.data.RackClipboard
import fr.geoking.vincent.data.RackClipboardEntry
import fr.geoking.vincent.data.RackClipboardMode
import fr.geoking.vincent.data.Racks
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.Rack
import fr.geoking.vincent.model.RackCell
import fr.geoking.vincent.model.RackFormat
import fr.geoking.vincent.model.RackMode
import fr.geoking.vincent.model.RackPlacement
import fr.geoking.vincent.model.WineColor
import fr.geoking.vincent.model.emptyRack
import fr.geoking.vincent.model.matchingBottle
import fr.geoking.vincent.model.rowLabel
import fr.geoking.vincent.theme.MonoNumber
import fr.geoking.vincent.theme.VincentColors
import fr.geoking.vincent.ui.BottleThumb
import fr.geoking.vincent.ui.ColorTag
import fr.geoking.vincent.ui.ScreenHeader
import fr.geoking.vincent.ui.Stars
import fr.geoking.vincent.ui.VCard
import fr.geoking.vincent.ui.WineBottle
import fr.geoking.vincent.ui.XBinGrid
import fr.geoking.vincent.ui.rackInteriorBase
import fr.geoking.vincent.ui.rackWineBorderColor
import fr.geoking.vincent.ui.rowShifted
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import vincent.composeapp.generated.resources.Res
import vincent.composeapp.generated.resources.ar_open
import vincent.composeapp.generated.resources.cellar_action_add
import vincent.composeapp.generated.resources.cellar_action_add_bottle
import vincent.composeapp.generated.resources.cellar_action_cancel
import vincent.composeapp.generated.resources.cellar_action_copy
import vincent.composeapp.generated.resources.cellar_action_drink
import vincent.composeapp.generated.resources.cellar_action_edit_short
import vincent.composeapp.generated.resources.cellar_action_move
import vincent.composeapp.generated.resources.cellar_action_paste
import vincent.composeapp.generated.resources.cellar_add_rack
import vincent.composeapp.generated.resources.cellar_case_badge
import vincent.composeapp.generated.resources.cellar_choose_rack
import vincent.composeapp.generated.resources.cellar_copy_pending
import vincent.composeapp.generated.resources.cellar_cut_pending
import vincent.composeapp.generated.resources.cellar_dismiss
import vincent.composeapp.generated.resources.cellar_drag_drop_hint
import vincent.composeapp.generated.resources.cellar_drag_manual_hint
import vincent.composeapp.generated.resources.cellar_edit_rack
import vincent.composeapp.generated.resources.cellar_empty_desc
import vincent.composeapp.generated.resources.cellar_empty_title
import vincent.composeapp.generated.resources.cellar_filter_matching_format
import vincent.composeapp.generated.resources.cellar_filter_section_category
import vincent.composeapp.generated.resources.cellar_filter_section_color
import vincent.composeapp.generated.resources.cellar_filter_section_price
import vincent.composeapp.generated.resources.cellar_filter_section_vintage
import vincent.composeapp.generated.resources.cellar_filters_chip
import vincent.composeapp.generated.resources.cellar_filters_reset
import vincent.composeapp.generated.resources.cellar_filters_title
import vincent.composeapp.generated.resources.cellar_free_spot_desc
import vincent.composeapp.generated.resources.cellar_free_spot_paste_desc
import vincent.composeapp.generated.resources.cellar_hint_category
import vincent.composeapp.generated.resources.cellar_hint_color
import vincent.composeapp.generated.resources.cellar_hint_price
import vincent.composeapp.generated.resources.cellar_hint_vintage
import vincent.composeapp.generated.resources.cellar_move_hint
import vincent.composeapp.generated.resources.cellar_move_target_hint
import vincent.composeapp.generated.resources.cellar_occupancy_format
import vincent.composeapp.generated.resources.cellar_open_full_sheet
import vincent.composeapp.generated.resources.cellar_paste_hint
import vincent.composeapp.generated.resources.cellar_rack_occupancy_format
import vincent.composeapp.generated.resources.cellar_rename_rack
import vincent.composeapp.generated.resources.cellar_spot_label
import vincent.composeapp.generated.resources.cellar_subtitle_format
import vincent.composeapp.generated.resources.cellar_title
import vincent.composeapp.generated.resources.cellar_view_chip
import vincent.composeapp.generated.resources.detail_qty
import vincent.composeapp.generated.resources.detail_value
import vincent.composeapp.generated.resources.import_action
import vincent.composeapp.generated.resources.add_default_domain

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CellarScreen(
    modifier: Modifier = Modifier,
    rackIdx: Int,
    onRackIdxChange: (Int) -> Unit,
    onOpenBottle: (Bottle) -> Unit,
    onEditBottle: (Bottle) -> Unit = {},
    onAddToCell: (RackPlacement) -> Unit = {},
    onOpenAr: (Int) -> Unit = {},
    onEditRack: (Int) -> Unit = {},
    onOpenDataManagement: () -> Unit = {},
) {
    if (Racks.all.isEmpty()) {
        CellarEmptyState(
            modifier = modifier,
            onAddRack = {
                Racks.add(emptyRack("Cave A", 4, 4, false))
                onRackIdxChange(0)
            },
            onOpenDataManagement = onOpenDataManagement,
        )
        return
    }

    val rack = Racks.all[rackIdx.coerceIn(0, Racks.all.lastIndex)]
    val filterCatalog = remember { rackFilterCatalog() }
    var mode by remember { mutableStateOf(RackMode.VINTAGE) }
    var activeFilterIds by remember { mutableStateOf(emptySet<String>()) }
    var selectedIdx by remember(rackIdx) { mutableStateOf<Int?>(null) }
    var showBottleSheet by remember(rackIdx) { mutableStateOf(false) }
    var showRackSheet by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showViewMenu by remember { mutableStateOf(false) }
    var moving by remember(rackIdx) { mutableStateOf<Int?>(null) }
    var dragFrom by remember(rackIdx) { mutableStateOf<Int?>(null) }
    var dragHover by remember(rackIdx) { mutableStateOf<Int?>(null) }
    var cellBounds by remember(rackIdx) { mutableStateOf<Map<Int, Rect>>(emptyMap()) }
    val clipboard = RackClipboard.entry

    fun findCellAt(offset: Offset): Int? =
        cellBounds.entries.firstOrNull { (_, bounds) -> bounds.contains(offset) }?.key

    fun finishDrag(from: Int?, to: Int?) {
        if (from != null && to != null && from != to) {
            val target = rack.cells.getOrNull(to)
            if (target != null && !target.occupied) {
                Racks.moveBetween(rackIdx, from, rackIdx, to)
                selectedIdx = to
            }
        }
        dragFrom = null
        dragHover = null
    }

    fun pasteAt(cellIdx: Int) {
        val clip = RackClipboard.entry ?: return
        val target = rack.cells.getOrNull(cellIdx) ?: return
        if (target.occupied) return
        val cutSource = if (clip.mode == RackClipboardMode.CUT) clip.rackIndex to clip.cellIndex else null
        if (Racks.pasteCell(rackIdx, cellIdx, clip.cell, cutSource)) {
            selectedIdx = cellIdx
            if (clip.mode == RackClipboardMode.CUT) RackClipboard.clear()
        }
    }

    val onCellTap: (Int) -> Unit = { i ->
        val c = rack.cells.getOrNull(i)
        val mv = moving
        when {
            mv != null -> {
                if (c != null && !c.occupied) {
                    Racks.moveBetween(rackIdx, mv, rackIdx, i)
                    selectedIdx = i
                }
                moving = null
            }
            c != null && c.occupied -> {
                selectedIdx = i
                showBottleSheet = true
            }
            clipboard != null -> {
                selectedIdx = i
                pasteAt(i)
            }
            else -> {
                selectedIdx = i
                onAddToCell(RackPlacement(rackIdx, i))
            }
        }
    }

    val targetMode = moving != null || clipboard != null

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            CompactRackHeader(
                rack = rack,
                onOpenRackPicker = { showRackSheet = true },
                onAddRack = {
                    Racks.add(emptyRack("Cave ${('A' + Racks.all.size)}", 4, 4, false))
                    onRackIdxChange(Racks.all.lastIndex)
                },
                onExport = onOpenDataManagement,
                onOpenAr = if (Features.arEnabled) {{ onOpenAr(rackIdx) }} else null,
            )

            Column(Modifier.padding(horizontal = 16.dp)) {
                ViewAndFiltersToolbar(
                    mode = mode,
                    showViewMenu = showViewMenu,
                    onShowViewMenu = { showViewMenu = it },
                    onMode = { mode = it },
                    activeFilterCount = activeFilterCount(activeFilterIds),
                    onOpenFilters = { showFilterSheet = true },
                )
                Spacer(Modifier.height(8.dp))

                val legend = rackLegendFilters(mode, filterCatalog)
                if (legend.isNotEmpty()) {
                    LegendRow(
                        items = legend,
                        activeIds = activeFilterIds,
                        onToggle = { id -> activeFilterIds = toggleFilterId(activeFilterIds, id) },
                    )
                    Spacer(Modifier.height(8.dp))
                }

                if (targetMode) {
                    TargetModeBanner(
                        moving = moving != null,
                        clipboard = clipboard,
                        onCancelMove = { moving = null },
                    )
                    Spacer(Modifier.height(8.dp))
                }

                RackGrid(
                    rack = rack,
                    rackIdx = rackIdx,
                    mode = mode,
                    activeFilterIds = activeFilterIds,
                    filterCatalog = filterCatalog,
                    selectedIdx = selectedIdx,
                    moving = moving,
                    dragFrom = dragFrom,
                    dragHover = dragHover,
                    clipboard = clipboard,
                    onCellTap = onCellTap,
                    onCellBounds = { idx, bounds ->
                        cellBounds = cellBounds.toMutableMap().also { it[idx] = bounds }
                    },
                    onDragStart = { idx ->
                        moving = null
                        dragFrom = idx
                        dragHover = null
                    },
                    onDragMove = { offset -> dragHover = findCellAt(offset) },
                    onDragEnd = { finishDrag(dragFrom, dragHover) },
                    onDragCancel = {
                        dragFrom = null
                        dragHover = null
                    },
                )
                Spacer(Modifier.height(24.dp))
            }
        }

        if (showRackSheet) {
            RackPickerSheet(
                racks = Racks.all,
                selected = rackIdx,
                onSelect = {
                    onRackIdxChange(it)
                    showRackSheet = false
                },
                onEditCurrent = {
                    showRackSheet = false
                    onEditRack(rackIdx)
                },
                onAdd = {
                    Racks.add(emptyRack("Cave ${('A' + Racks.all.size)}", 4, 4, false))
                    onRackIdxChange(Racks.all.lastIndex)
                    showRackSheet = false
                },
                onDismiss = { showRackSheet = false },
            )
        }

        if (showFilterSheet) {
            FiltersSheet(
                catalog = filterCatalog,
                activeIds = activeFilterIds,
                onToggle = { id -> activeFilterIds = toggleFilterId(activeFilterIds, id) },
                onReset = { activeFilterIds = emptySet() },
                onDismiss = { showFilterSheet = false },
            )
        }

        val sel = selectedIdx
        if (showBottleSheet && sel != null) {
            BottleDetailSheet(
                rack = rack,
                rackIdx = rackIdx,
                selectedIdx = sel,
                moving = moving == sel,
                clipboard = clipboard,
                onOpenBottle = {
                    showBottleSheet = false
                    onOpenBottle(it)
                },
                onEditBottle = {
                    showBottleSheet = false
                    onEditBottle(it)
                },
                onAddBottle = {
                    showBottleSheet = false
                    onAddToCell(RackPlacement(rackIdx, sel))
                },
                onDismiss = {
                    showBottleSheet = false
                    selectedIdx = null
                },
                onMove = {
                    moving = if (moving == sel) null else sel
                    showBottleSheet = false
                },
                onCopy = {
                    val cell = rack.cells.getOrNull(sel) ?: return@BottleDetailSheet
                    if (cell.occupied) RackClipboard.copy(rackIdx, sel, cell)
                    showBottleSheet = false
                },
                onPaste = {
                    pasteAt(sel)
                    showBottleSheet = false
                },
                onConsume = {
                    Racks.update(rackIdx, rack.replaceCell(sel, RackCell(rowLabel(sel / rack.cols), false)))
                    moving = null
                    showBottleSheet = false
                    selectedIdx = null
                },
            )
        }
    }
}

@Composable
private fun CompactRackHeader(
    rack: Rack,
    onOpenRackPicker: () -> Unit,
    onAddRack: () -> Unit,
    onExport: () -> Unit,
    onOpenAr: (() -> Unit)?,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenRackPicker)
                .padding(end = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    rack.name,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.W800,
                    color = VincentColors.Fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(VincentColors.AccentSoft)
                        .border(1.dp, VincentColors.Accent.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(Res.string.cellar_choose_rack),
                        tint = VincentColors.Accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Text(
                stringResource(Res.string.cellar_occupancy_format, rack.occupiedCount, rack.capacity),
                fontSize = 12.sp,
                fontWeight = FontWeight.W500,
                color = VincentColors.Muted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onOpenAr != null) {
                IconButtonBox(Icons.Filled.ViewInAr, stringResource(Res.string.ar_open), onOpenAr)
            }
            IconButtonBox(Icons.Filled.Add, stringResource(Res.string.cellar_add_rack), onAddRack)
            IconButtonBox(Icons.Filled.FileUpload, stringResource(Res.string.import_action), onExport)
        }
    }
}

@Composable
private fun ViewAndFiltersToolbar(
    mode: RackMode,
    showViewMenu: Boolean,
    onShowViewMenu: (Boolean) -> Unit,
    onMode: (RackMode) -> Unit,
    activeFilterCount: Int,
    onOpenFilters: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            ToolbarChip(
                label = stringResource(Res.string.cellar_view_chip, stringResource(mode.label)),
                highlighted = true,
                trailingChevron = true,
                onClick = { onShowViewMenu(true) },
                modifier = Modifier.fillMaxWidth(),
            )
            DropdownMenu(
                expanded = showViewMenu,
                onDismissRequest = { onShowViewMenu(false) },
            ) {
                RackMode.entries.forEach { m ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(m.label),
                                fontWeight = if (m == mode) FontWeight.W700 else FontWeight.W500,
                                color = if (m == mode) VincentColors.Accent else VincentColors.Fg,
                            )
                        },
                        onClick = {
                            onMode(m)
                            onShowViewMenu(false)
                        },
                    )
                }
            }
        }
        Box {
            ToolbarChip(
                label = stringResource(Res.string.cellar_filters_chip),
                highlighted = activeFilterCount > 0,
                trailingChevron = false,
                badge = activeFilterCount.takeIf { it > 0 },
                onClick = onOpenFilters,
            )
        }
    }
}

@Composable
private fun ToolbarChip(
    label: String,
    highlighted: Boolean,
    trailingChevron: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Int? = null,
) {
    Row(
        modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (highlighted) VincentColors.Accent else VincentColors.Surface)
            .border(1.dp, if (highlighted) VincentColors.Accent else VincentColors.Border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.W700,
            color = if (highlighted) Color.White else VincentColors.Fg,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailingChevron) {
            Icon(
                Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = if (highlighted) Color.White else VincentColors.Muted,
                modifier = Modifier.size(16.dp).padding(start = 2.dp),
            )
        }
        if (badge != null) {
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (highlighted) Color.White.copy(alpha = 0.22f) else VincentColors.Accent)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "$badge",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.W800,
                    color = if (highlighted) Color.White else Color.White,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun LegendRow(
    items: List<RackFilterDef>,
    activeIds: Set<String>,
    onToggle: (String) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            val on = item.id in activeIds
            val swatch = item.swatch ?: VincentColors.Muted
            Row(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (on) VincentColors.Fg else VincentColors.Surface)
                    .border(1.dp, if (on) VincentColors.Fg else VincentColors.Border, RoundedCornerShape(999.dp))
                    .clickable { onToggle(item.id) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(0.5.dp, VincentColors.Border, CircleShape),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    item.label,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.W600,
                    color = if (on) Color.White else VincentColors.Muted,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun TargetModeBanner(
    moving: Boolean,
    clipboard: RackClipboardEntry?,
    onCancelMove: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(VincentColors.AccentSoft)
            .border(1.dp, VincentColors.Accent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            when {
                moving -> stringResource(Res.string.cellar_move_target_hint)
                clipboard?.mode == RackClipboardMode.CUT -> stringResource(Res.string.cellar_cut_pending)
                clipboard != null -> stringResource(Res.string.cellar_copy_pending)
                else -> ""
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.W600,
            color = VincentColors.Accent,
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        if (moving) {
            Text(
                stringResource(Res.string.cellar_action_cancel),
                fontSize = 12.sp,
                fontWeight = FontWeight.W700,
                color = VincentColors.Accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onCancelMove)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun IconButtonBox(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(VincentColors.Surface)
            .border(1.dp, VincentColors.Border, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = desc, tint = VincentColors.Accent, modifier = Modifier.size(17.dp)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RackPickerSheet(
    racks: List<Rack>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onEditCurrent: () -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = VincentColors.Surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                stringResource(Res.string.cellar_choose_rack),
                fontSize = 15.sp,
                fontWeight = FontWeight.W800,
                color = VincentColors.Fg,
            )
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                racks.forEachIndexed { i, r ->
                    val on = i == selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (on) VincentColors.AccentSoft else Color.Transparent)
                            .clickable { onSelect(i) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                r.name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.W700,
                                color = VincentColors.Fg,
                                maxLines = 2,
                            )
                            Text(
                                stringResource(Res.string.cellar_rack_occupancy_format, r.occupiedCount, r.capacity),
                                fontSize = 11.5.sp,
                                color = VincentColors.Muted,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = VincentColors.Border)
            Spacer(Modifier.height(8.dp))
            SheetActionRow(Icons.Filled.Edit, stringResource(Res.string.cellar_rename_rack), onEditCurrent)
            SheetActionRow(Icons.Filled.Add, stringResource(Res.string.cellar_add_rack), onAdd)
        }
    }
}

@Composable
private fun SheetActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = VincentColors.Accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.W600, color = VincentColors.Fg, maxLines = 1, softWrap = false)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FiltersSheet(
    catalog: List<RackFilterDef>,
    activeIds: Set<String>,
    onToggle: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = VincentColors.Surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.cellar_filters_title),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.W800,
                    color = VincentColors.Fg,
                    modifier = Modifier.weight(1f),
                )
                if (activeIds.isNotEmpty()) {
                    Text(
                        stringResource(Res.string.cellar_filters_reset),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.W700,
                        color = VincentColors.Accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onReset)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                FilterSection(
                    title = stringResource(Res.string.cellar_filter_section_vintage),
                    items = catalog.filter { it.section == RackFilterSection.VINTAGE },
                    activeIds = activeIds,
                    onToggle = onToggle,
                )
                FilterSection(
                    title = stringResource(Res.string.cellar_filter_section_price),
                    items = catalog.filter { it.section == RackFilterSection.PRICE },
                    activeIds = activeIds,
                    onToggle = onToggle,
                )
                FilterSection(
                    title = stringResource(Res.string.cellar_filter_section_color),
                    items = catalog.filter { it.section == RackFilterSection.COLOR },
                    activeIds = activeIds,
                    onToggle = onToggle,
                )
                FilterSection(
                    title = stringResource(Res.string.cellar_filter_section_category),
                    items = catalog.filter { it.section == RackFilterSection.CATEGORY },
                    activeIds = activeIds,
                    onToggle = onToggle,
                )
            }
        }
    }
}

@Composable
private fun FilterSection(
    title: String,
    items: List<RackFilterDef>,
    activeIds: Set<String>,
    onToggle: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.W700, color = VincentColors.Muted)
        FlowWrapChips(items, activeIds, onToggle)
    }
}

@Composable
private fun FlowWrapChips(
    items: List<RackFilterDef>,
    activeIds: Set<String>,
    onToggle: (String) -> Unit,
) {
    // Simple wrapping rows without a FlowRow dependency: chunk into rows of ~3.
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { item ->
                    val on = item.id in activeIds
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (on) VincentColors.Fg else VincentColors.Surface2)
                            .border(1.dp, if (on) VincentColors.Fg else VincentColors.Border, RoundedCornerShape(999.dp))
                            .clickable { onToggle(item.id) }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            item.label,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.W600,
                            color = if (on) Color.White else VincentColors.Muted,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun RackGrid(
    rack: Rack,
    rackIdx: Int,
    mode: RackMode,
    activeFilterIds: Set<String>,
    filterCatalog: List<RackFilterDef>,
    selectedIdx: Int?,
    moving: Int?,
    dragFrom: Int?,
    dragHover: Int?,
    clipboard: RackClipboardEntry?,
    onCellTap: (Int) -> Unit,
    onCellBounds: (Int, Rect) -> Unit,
    onDragStart: (Int) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val moveActive = moving != null
    val dragActive = dragFrom != null
    val matching = rack.cells.count {
        it.occupied && cellMatchesActiveFilters(it, activeFilterIds, filterCatalog)
    }
    val cutSource = clipboard?.takeIf { it.mode == RackClipboardMode.CUT }
    val hint = when (mode) {
        RackMode.COLOR -> stringResource(Res.string.cellar_hint_color)
        RackMode.PRICE -> stringResource(Res.string.cellar_hint_price)
        RackMode.VINTAGE -> stringResource(Res.string.cellar_hint_vintage)
        RackMode.CATEGORY -> stringResource(Res.string.cellar_hint_category)
    }
    @Composable
    fun cellAt(gi: Int, cell: RackCell, cellModifier: Modifier) {
        Cell(
            cell = cell,
            mode = mode,
            matches = cellMatchesActiveFilters(cell, activeFilterIds, filterCatalog),
            selected = gi == selectedIdx,
            moving = gi == moving,
            dragging = gi == dragFrom,
            cutMarked = cutSource?.rackIndex == rackIdx && cutSource.cellIndex == gi,
            dropTarget = when {
                dragActive -> !cell.occupied && gi == dragHover
                moveActive -> !cell.occupied
                else -> false
            },
            pasteTarget = clipboard != null && !cell.occupied && !moveActive && !dragActive,
            onClick = { onCellTap(gi) },
            onBoundsChanged = { onCellBounds(gi, it) },
            onDragStart = { onDragStart(gi) },
            onDragMove = onDragMove,
            onDragEnd = onDragEnd,
            onDragCancel = onDragCancel,
            modifier = cellModifier,
        )
    }
    VCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(
                hint,
                fontSize = 10.5.sp,
                color = VincentColors.Faint,
                fontWeight = FontWeight.W500,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            if (rack.format == RackFormat.X) {
                XBinGrid(rack) { gi, cell, m -> cellAt(gi, cell, m) }
            } else {
                rack.cells.chunked(rack.cols).forEachIndexed { rowIndex, rowCells ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            rowLabel(rowIndex),
                            fontSize = 10.sp,
                            color = VincentColors.Faint,
                            modifier = Modifier.width(14.dp),
                        )
                        val shiftRight = rack.rowShifted(rowIndex)
                        if (shiftRight) Spacer(Modifier.weight(0.5f))
                        rowCells.forEachIndexed { colIndex, cell ->
                            val gi = rowIndex * rack.cols + colIndex
                            cellAt(gi, cell, Modifier.weight(1f))
                        }
                        if (rack.staggered && !shiftRight) Spacer(Modifier.weight(0.5f))
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    when {
                        dragActive -> stringResource(Res.string.cellar_drag_drop_hint)
                        moveActive -> stringResource(Res.string.cellar_move_hint)
                        clipboard != null -> stringResource(Res.string.cellar_paste_hint)
                        activeFilterIds.isEmpty() -> stringResource(Res.string.cellar_drag_manual_hint)
                        else -> pluralStringResource(Res.plurals.cellar_filter_matching_format, matching, matching)
                    },
                    fontSize = 11.sp,
                    color = if (dragActive || moveActive || clipboard != null) VincentColors.Accent else VincentColors.Muted,
                    fontWeight = FontWeight.W500,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${(rack.occupiedCount * 100 / rack.capacity.coerceAtLeast(1))}%",
                    style = MonoNumber, color = VincentColors.Muted,
                )
            }
        }
    }
}

@Composable
private fun Cell(
    cell: RackCell,
    mode: RackMode,
    matches: Boolean,
    selected: Boolean,
    moving: Boolean,
    dragging: Boolean,
    cutMarked: Boolean,
    dropTarget: Boolean,
    pasteTarget: Boolean,
    onClick: () -> Unit,
    onBoundsChanged: (Rect) -> Unit,
    onDragStart: () -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var cellCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val boundsMod = modifier
        .onGloballyPositioned {
            cellCoords = it
            onBoundsChanged(it.boundsInRoot())
        }

    if (!cell.occupied) {
        Box(
            boundsMod
                .aspectRatio(1f)
                .clip(RoundedCornerShape(7.dp))
                .background(
                    when {
                        dropTarget -> VincentColors.AccentSoft
                        pasteTarget -> VincentColors.AccentSoft.copy(alpha = 0.45f)
                        else -> VincentColors.Surface2
                    },
                )
                .border(
                    1.dp,
                    when {
                        dropTarget -> VincentColors.Accent
                        pasteTarget -> VincentColors.Accent.copy(alpha = 0.55f)
                        else -> VincentColors.Border
                    },
                    RoundedCornerShape(7.dp),
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (pasteTarget && !dropTarget) Icons.Filled.ContentPaste else Icons.Filled.Add,
                contentDescription = when {
                    dropTarget -> stringResource(Res.string.cellar_action_move)
                    pasteTarget -> stringResource(Res.string.cellar_action_paste)
                    else -> stringResource(Res.string.cellar_action_add)
                },
                tint = if (dropTarget || pasteTarget) VincentColors.Accent else VincentColors.Faint,
                modifier = Modifier.size(if (pasteTarget && !dropTarget) 14.dp else 16.dp),
            )
        }
        return
    }
    val tint = if (mode == RackMode.COLOR) {
        RackNeutralFill
    } else {
        rackFillFromHue(rackInteriorBase(cell, mode))
    }
    val wineBorder = rackWineBorderColor(cell)
    val label = when (mode) {
        RackMode.COLOR -> ""
        RackMode.PRICE -> "${cell.price}€"
        RackMode.VINTAGE -> cell.vintage.orEmpty()
        RackMode.CATEGORY -> cell.category?.short.orEmpty()
    }
    Box(
        boundsMod
            .aspectRatio(1f)
            .alpha(if (dragging || moving) 0.5f else if (matches) 1f else 0.32f)
            .clip(RoundedCornerShape(8.dp))
            .pointerInput(cell.occupied) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { onDragStart() },
                    onDrag = { change, _ ->
                        val root = cellCoords?.localToRoot(change.position) ?: change.position
                        onDragMove(root)
                    },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragCancel() },
                )
            }
            .clickable(onClick = onClick)
            .background(tint)
            .border(
                if (selected || moving || dragging || cutMarked) 4.dp else 3.dp,
                when {
                    cutMarked -> VincentColors.Accent
                    else -> wineBorder
                },
                RoundedCornerShape(8.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected || moving || dragging) {
            Box(
                Modifier.matchParentSize().padding(3.dp)
                    .border(1.5.dp, VincentColors.Accent, RoundedCornerShape(5.dp)),
            )
        }
        if (label.isNotEmpty()) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.White.copy(alpha = 0.88f))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                Text(
                    label,
                    style = MonoNumber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.W800,
                    color = Color(0xFF2A1717),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BottleDetailSheet(
    rack: Rack,
    rackIdx: Int,
    selectedIdx: Int,
    moving: Boolean,
    clipboard: RackClipboardEntry?,
    onOpenBottle: (Bottle) -> Unit,
    onEditBottle: (Bottle) -> Unit,
    onAddBottle: () -> Unit,
    onDismiss: () -> Unit,
    onMove: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onConsume: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cell = rack.cells.getOrNull(selectedIdx)
    val spot = RackPlacement(rackIdx, selectedIdx).spotLabel(rack.cols)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = VincentColors.Surface,
    ) {
        if (cell == null || !cell.occupied) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(Res.string.cellar_spot_label, spot),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.W700,
                            color = VincentColors.Fg,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            if (clipboard != null) stringResource(Res.string.cellar_free_spot_paste_desc)
                            else stringResource(Res.string.cellar_free_spot_desc),
                            fontSize = 12.sp,
                            color = VincentColors.Muted,
                            modifier = Modifier.padding(top = 4.dp),
                            maxLines = 2,
                        )
                    }
                    IconButtonBox(Icons.Filled.Close, stringResource(Res.string.cellar_dismiss), onDismiss)
                }
                Spacer(Modifier.height(14.dp))
                if (clipboard != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PeekAction(stringResource(Res.string.cellar_action_paste), Icons.Filled.ContentPaste, onPaste, Modifier.weight(1f))
                        PeekAction(stringResource(Res.string.cellar_action_add), Icons.Filled.Add, onAddBottle, Modifier.weight(1f))
                    }
                } else {
                    PeekAction(stringResource(Res.string.cellar_action_add_bottle), Icons.Filled.Add, onAddBottle, Modifier.fillMaxWidth())
                }
            }
            return@ModalBottomSheet
        }

        val match = cell.matchingBottle(Cellar.bottles)
        if (match != null) {
            val qty = match.quantity
            val title = match.domain.takeIf { it.isNotBlank() }
                ?: stringResource(Res.string.add_default_domain)
            val subtitle = listOfNotNull(
                match.appellation.takeIf { it.isNotBlank() && it.trim() != match.domain.trim() },
                match.provenance.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    BottleThumb(match, Modifier.size(width = 46.dp, height = 92.dp).clip(RoundedCornerShape(10.dp)))
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        ) {
                            ColorTag(match.color, label = stringResource(match.color.label))
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(VincentColors.Surface2)
                                    .border(1.dp, VincentColors.Border, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    stringResource(match.category.label),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.W600,
                                    color = VincentColors.Muted,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(VincentColors.AccentSoft)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    stringResource(Res.string.cellar_case_badge, spot),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.W700,
                                    color = VincentColors.Accent,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.W800,
                            color = VincentColors.Fg,
                            maxLines = 2,
                        )
                        if (subtitle.isNotBlank()) {
                            Text(
                                subtitle,
                                fontSize = 12.sp,
                                color = VincentColors.Muted,
                                maxLines = 2,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(top = 8.dp),
                        ) {
                            Stars(match.rating)
                            if (match.vintage.isNotBlank() && match.vintage != "NM") {
                                Text(match.vintage, style = MonoNumber, color = VincentColors.Muted, maxLines = 1, softWrap = false)
                            }
                            if (qty > 0) {
                                Text("×$qty", style = MonoNumber, color = VincentColors.Muted, maxLines = 1, softWrap = false)
                            }
                        }
                        if (qty > 1 || match.price > 0) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                                if (qty > 1) HeroBadge(stringResource(Res.string.detail_qty), "×$qty")
                                if (match.price > 0) HeroBadge(stringResource(Res.string.detail_value), "${match.price * qty} €")
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButtonBox(Icons.Filled.LocalBar, stringResource(Res.string.cellar_action_drink), onConsume)
                        Spacer(Modifier.height(4.dp))
                        IconButtonBox(Icons.Filled.Close, stringResource(Res.string.cellar_dismiss), onDismiss)
                    }
                }

                if (moving) {
                    Spacer(Modifier.height(12.dp))
                    TargetModeBanner(moving = true, clipboard = null, onCancelMove = onMove)
                } else if (clipboard != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (clipboard.mode == RackClipboardMode.CUT) stringResource(Res.string.cellar_cut_pending)
                        else stringResource(Res.string.cellar_copy_pending),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.W600,
                        color = VincentColors.Accent,
                        maxLines = 2,
                    )
                } else {
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PeekAction(stringResource(Res.string.cellar_action_edit_short), Icons.Filled.Edit, { onEditBottle(match) }, Modifier.weight(1f))
                        PeekAction(stringResource(Res.string.cellar_action_move), Icons.Filled.SwapHoriz, onMove, Modifier.weight(1f))
                        PeekAction(stringResource(Res.string.cellar_action_copy), Icons.Filled.ContentCopy, onCopy, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(Res.string.cellar_open_full_sheet),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.W700,
                        color = VincentColors.Accent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenBottle(match) }
                            .padding(vertical = 10.dp),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            return@ModalBottomSheet
        }

        // No matching bottle: cell metadata only.
        val categoryLabel = cell.category?.let { stringResource(it.label) }
        val colorLabel = cell.color?.let { stringResource(it.label) }
        val title = categoryLabel ?: colorLabel ?: stringResource(Res.string.cellar_spot_label, spot)
        val subtitle = buildString {
            cell.vintage?.takeIf { it.isNotBlank() }?.let { append(it) }
            cell.price?.let { if (isNotEmpty()) append(" · "); append("$it €") }
        }
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WineBottle(cell.color ?: WineColor.RED, Modifier.size(width = 26.dp, height = 40.dp))
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(Res.string.cellar_case_badge, spot), fontSize = 11.sp, color = VincentColors.Accent, fontWeight = FontWeight.W700)
                    Text(title, fontSize = 14.sp, fontWeight = FontWeight.W800, color = VincentColors.Fg, maxLines = 2)
                    if (subtitle.isNotBlank()) {
                        Text(subtitle, fontSize = 11.sp, color = VincentColors.Muted, maxLines = 1, softWrap = false)
                    }
                }
                IconButtonBox(Icons.Filled.LocalBar, stringResource(Res.string.cellar_action_drink), onConsume)
                IconButtonBox(Icons.Filled.Close, stringResource(Res.string.cellar_dismiss), onDismiss)
            }
            if (moving) {
                Spacer(Modifier.height(12.dp))
                TargetModeBanner(moving = true, clipboard = null, onCancelMove = onMove)
            } else if (clipboard != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    if (clipboard.mode == RackClipboardMode.CUT) stringResource(Res.string.cellar_cut_pending)
                    else stringResource(Res.string.cellar_copy_pending),
                    fontSize = 12.sp, fontWeight = FontWeight.W600, color = VincentColors.Accent, maxLines = 2,
                )
            } else {
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PeekAction(stringResource(Res.string.cellar_action_move), Icons.Filled.SwapHoriz, onMove, Modifier.weight(1f))
                    PeekAction(stringResource(Res.string.cellar_action_copy), Icons.Filled.ContentCopy, onCopy, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PeekAction(
    label: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(VincentColors.Surface2)
            .border(1.dp, VincentColors.Border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = VincentColors.Accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(4.dp))
        }
        Text(
            label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.W700,
            color = VincentColors.Fg,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CellarEmptyState(
    modifier: Modifier = Modifier,
    onAddRack: () -> Unit,
    onOpenDataManagement: () -> Unit,
) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader(
            title = stringResource(Res.string.cellar_title),
            subtitle = stringResource(Res.string.cellar_subtitle_format, 0, 0),
        )

        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(40.dp))
            VCard(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.GridView,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = VincentColors.Faint,
                    )

                    Text(
                        text = stringResource(Res.string.cellar_empty_title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.W800,
                        color = VincentColors.Fg,
                        textAlign = TextAlign.Center,
                    )

                    Text(
                        text = stringResource(Res.string.cellar_empty_desc),
                        fontSize = 13.5.sp,
                        color = VincentColors.Muted,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(8.dp))

                    Button(
                        onClick = onAddRack,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = VincentColors.Accent),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(Res.string.cellar_add_rack),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.W700,
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenDataManagement,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FileUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = VincentColors.Accent,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(Res.string.import_action),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.W700,
                            color = VincentColors.Accent,
                        )
                    }
                }
            }
        }
    }
}
