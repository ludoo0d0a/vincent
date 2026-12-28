package fr.geoking.vincent.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.geoking.vincent.FeatureFlags
import fr.geoking.vincent.data.Cellar
import fr.geoking.vincent.data.Producers
import fr.geoking.vincent.data.Racks
import fr.geoking.vincent.data.Regions
import fr.geoking.vincent.data.Grapes
import fr.geoking.vincent.data.Appellations
import fr.geoking.vincent.data.Suppliers
import fr.geoking.vincent.data.Tastings
import fr.geoking.vincent.data.PlocImport
import fr.geoking.vincent.data.ProEntitlementManager
import fr.geoking.vincent.data.PlocBundleResult
import fr.geoking.vincent.data.VincentBackup
import fr.geoking.vincent.data.VincentImportMode
import fr.geoking.vincent.data.VincentImportResult
import fr.geoking.vincent.data.VincentParsedBackup
import fr.geoking.vincent.data.readLocalBytes
import fr.geoking.vincent.data.rememberLabelImageSaver
import fr.geoking.vincent.data.rememberRackImageSaver
import fr.geoking.vincent.data.rememberPlocBundleImport
import fr.geoking.vincent.data.rememberVincentExport
import fr.geoking.vincent.data.rememberVincentImport
import fr.geoking.vincent.theme.VincentColors
import fr.geoking.vincent.ui.DataScreenHeader
import fr.geoking.vincent.ui.DataImportCard
import fr.geoking.vincent.ui.ImportBusyIndicator
import fr.geoking.vincent.ui.ImportStatusBanner
import fr.geoking.vincent.ui.RedImportButton
import fr.geoking.vincent.ui.SectionHeader
import fr.geoking.vincent.ui.VCard
import fr.geoking.vincent.ui.rememberBottleCapGate
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import vincent.composeapp.generated.resources.*

private sealed interface BackupUiStatus {
    data class ImportSuccess(val result: VincentImportResult) : BackupUiStatus
    data object ImportError : BackupUiStatus
    data object ExportSuccess : BackupUiStatus
    data object ExportCanceled : BackupUiStatus
    data object ResetSuccess : BackupUiStatus
    data object DemoImportSuccess : BackupUiStatus
}

private sealed interface PlocImportStatus {
    data class Success(val result: PlocBundleResult) : PlocImportStatus
    data object Empty : PlocImportStatus
}

@Composable
fun DataManagementScreen(
    onBack: () -> Unit,
    onOpenWines: () -> Unit,
    onOpenRacks: () -> Unit,
    onOpenTastings: () -> Unit,
    onOpenProducers: () -> Unit,
    onOpenSuppliers: () -> Unit,
    onOpenRegions: () -> Unit,
    onOpenGrapes: () -> Unit,
    onOpenAppellations: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val labelSaver = rememberLabelImageSaver()
    val rackSaver = rememberRackImageSaver()
    var busy by remember { mutableStateOf(false) }
    var includePhotos by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<BackupUiStatus?>(null) }
    var plocImportStatus by remember { mutableStateOf<PlocImportStatus?>(null) }
    var pendingImport by remember { mutableStateOf<VincentParsedBackup?>(null) }
    var importMode by remember { mutableStateOf(VincentImportMode.MERGE) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showDemoDialog by remember { mutableStateOf(false) }
    val allowAdding = rememberBottleCapGate()

    val exportSummary = stringResource(
        Res.string.vincent_backup_export_summary,
        Cellar.bottles.size,
        Racks.all.size,
        Tastings.all.size,
        Producers.all.size,
        Suppliers.all.size,
        Regions.all.size,
    )

    val importBackup = rememberVincentImport(onLoading = { busy = it }) { bytes ->
        status = null
        plocImportStatus = null
        runCatching { VincentBackup.parseImport(bytes) }
            .onSuccess { pendingImport = it }
            .onFailure { status = BackupUiStatus.ImportError }
    }

    val importPlocBundle = rememberPlocBundleImport(onLoading = { busy = it }) { files ->
        status = null
        if (!ProEntitlementManager.hasProAccess() && !allowAdding(PlocImport.bundleBottleDelta(files))) {
            plocImportStatus = null
            return@rememberPlocBundleImport
        }
        val result = PlocImport.applyBundle(files)
        plocImportStatus = if (result.isEmpty) PlocImportStatus.Empty else PlocImportStatus.Success(result)
    }

    val exportBackup = rememberVincentExport(
        includePhotos = includePhotos,
        content = { VincentBackup.buildExport(includePhotos, ::readLocalBytes) },
        onResult = { ok ->
            status = if (ok) BackupUiStatus.ExportSuccess else BackupUiStatus.ExportCanceled
        },
    )

    pendingImport?.let { parsed ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(stringResource(Res.string.vincent_backup_import_mode_title)) },
            text = {
                Column {
                    ImportModeRow(
                        selected = importMode == VincentImportMode.MERGE,
                        label = stringResource(Res.string.vincent_backup_import_mode_merge),
                        onClick = { importMode = VincentImportMode.MERGE },
                    )
                    ImportModeRow(
                        selected = importMode == VincentImportMode.REPLACE,
                        label = stringResource(Res.string.vincent_backup_import_mode_replace),
                        onClick = { importMode = VincentImportMode.REPLACE },
                    )
                    if (importMode == VincentImportMode.REPLACE) {
                        Text(
                            stringResource(Res.string.vincent_backup_import_mode_replace_warning),
                            fontSize = 12.sp,
                            color = VincentColors.Red,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val backup = parsed
                        pendingImport = null
                        busy = true
                        scope.launch {
                            runCatching {
                                VincentBackup.applyImport(backup, importMode, labelSaver, rackSaver)
                            }.onSuccess { result ->
                                status = BackupUiStatus.ImportSuccess(result)
                            }.onFailure {
                                status = BackupUiStatus.ImportError
                            }
                            busy = false
                        }
                    },
                ) {
                    Text(stringResource(Res.string.vincent_backup_import_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null }) {
                    Text(stringResource(Res.string.cellar_action_cancel))
                }
            },
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(Res.string.data_management_reset_dialog_title)) },
            text = {
                Text(
                    stringResource(Res.string.data_management_reset_dialog_message),
                    fontSize = 13.sp,
                    color = VincentColors.Fg,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        busy = true
                        status = null
                        scope.launch {
                            runCatching { VincentBackup.clearAll() }
                                .onSuccess {
                                    status = BackupUiStatus.ResetSuccess
                                    fr.geoking.vincent.data.Settings.setDemoDataSeeded(true)
                                }
                                .onFailure { status = BackupUiStatus.ImportError }
                            busy = false
                        }
                    },
                ) {
                    Text(stringResource(Res.string.data_management_reset_confirm), color = VincentColors.Red)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(Res.string.cellar_action_cancel))
                }
            },
        )
    }

    if (showDemoDialog) {
        AlertDialog(
            onDismissRequest = { showDemoDialog = false },
            title = { Text(stringResource(Res.string.settings_insert_demo_data_confirm_title)) },
            text = {
                Text(
                    stringResource(Res.string.settings_insert_demo_data_confirm_message),
                    fontSize = 13.sp,
                    color = VincentColors.Fg,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDemoDialog = false
                        busy = true
                        status = null
                        scope.launch {
                            runCatching {
                                Cellar.seedDemoData()
                                Racks.seedDemoData()
                                fr.geoking.vincent.data.Settings.setDemoDataSeeded(true)
                            }
                                .onSuccess { status = BackupUiStatus.DemoImportSuccess }
                                .onFailure { status = BackupUiStatus.ImportError }
                            busy = false
                        }
                    },
                ) {
                    Text(stringResource(Res.string.data_management_demo_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDemoDialog = false }) {
                    Text(stringResource(Res.string.cellar_action_cancel))
                }
            },
        )
    }

    Column(Modifier.fillMaxSize().background(VincentColors.Bg).verticalScroll(rememberScrollState())) {
        DataScreenHeader(
            title = stringResource(Res.string.data_management_title),
            subtitle = stringResource(Res.string.data_management_subtitle),
            onBack = onBack,
        )

        Column(Modifier.padding(horizontal = 16.dp)) {
            SectionHeader(stringResource(Res.string.data_management_section_transfer))

            VCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        exportSummary,
                        fontSize = 11.5.sp,
                        color = VincentColors.Muted,
                        lineHeight = 16.sp,
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Switch(
                            checked = includePhotos,
                            onCheckedChange = { includePhotos = it },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(Res.string.vincent_backup_include_photos),
                            fontSize = 13.sp,
                            color = VincentColors.Fg,
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TransferButton(
                            label = stringResource(Res.string.vincent_backup_import_button),
                            icon = Icons.Filled.FileUpload,
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                            onClick = importBackup,
                        )
                        TransferButton(
                            label = stringResource(Res.string.vincent_backup_export_button),
                            icon = Icons.Filled.FileDownload,
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                            onClick = exportBackup,
                        )
                    }
                    if (busy) {
                        Spacer(Modifier.height(10.dp))
                        ImportBusyIndicator()
                    }
                }
            }

            status?.let { s ->
                Spacer(Modifier.height(14.dp))
                ImportStatusBanner(
                    when (s) {
                        is BackupUiStatus.ImportSuccess -> stringResource(
                            Res.string.vincent_backup_import_success,
                            s.result.bottles,
                            s.result.racks,
                            s.result.tastings,
                            s.result.photosRestored,
                        )
                        BackupUiStatus.ImportError -> stringResource(Res.string.vincent_backup_import_error)
                        BackupUiStatus.ExportSuccess -> stringResource(Res.string.vincent_backup_export_success)
                        BackupUiStatus.ExportCanceled -> stringResource(Res.string.vincent_backup_export_canceled)
                        BackupUiStatus.ResetSuccess -> stringResource(Res.string.data_management_reset_success)
                        BackupUiStatus.DemoImportSuccess -> stringResource(Res.string.settings_insert_demo_data_success_message)
                    },
                )
            }

            Spacer(Modifier.height(24.dp))
            SectionHeader(stringResource(Res.string.ploc_data_title))
            DataImportCard(
                title = stringResource(Res.string.ploc_import_all_title),
                description = stringResource(Res.string.ploc_import_all_desc),
                busy = busy,
            ) {
                RedImportButton(
                    stringResource(Res.string.ploc_import_all_button),
                    enabled = !busy,
                    onClick = importPlocBundle,
                )
            }

            plocImportStatus?.let { s ->
                Spacer(Modifier.height(14.dp))
                ImportStatusBanner(
                    when (s) {
                        is PlocImportStatus.Success -> stringResource(
                            Res.string.ploc_import_all_success,
                            s.result.bottles,
                            s.result.racks,
                            s.result.tastings,
                            s.result.producers,
                            s.result.suppliers,
                            s.result.filesImported,
                        )
                        PlocImportStatus.Empty -> stringResource(Res.string.ploc_import_all_empty)
                    },
                )
            }

            Spacer(Modifier.height(24.dp))
            SectionHeader(stringResource(Res.string.data_management_section_data))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DataLink(
                    label = stringResource(Res.string.data_management_wines),
                    sublabel = stringResource(Res.string.data_management_wines_subtitle, Cellar.totalBottles()),
                    onClick = onOpenWines,
                )
                DataLink(
                    label = stringResource(Res.string.data_management_racks),
                    sublabel = stringResource(Res.string.data_management_racks_subtitle, Racks.all.size),
                    onClick = onOpenRacks,
                )
                DataLink(
                    label = stringResource(Res.string.data_management_tastings),
                    sublabel = pluralStringResource(Res.plurals.tastings_subtitle, Tastings.all.size, Tastings.all.size),
                    onClick = onOpenTastings,
                )
                DataLink(
                    label = stringResource(Res.string.data_management_producers),
                    sublabel = stringResource(Res.string.data_management_producers_subtitle, Producers.all.size),
                    onClick = onOpenProducers,
                )
                DataLink(
                    label = stringResource(Res.string.data_management_suppliers),
                    sublabel = stringResource(Res.string.data_management_suppliers_subtitle, Suppliers.all.size),
                    onClick = onOpenSuppliers,
                )
                if (FeatureFlags.REFERENCE_CATALOGS_ENABLED) {
                    DataLink(
                        label = stringResource(Res.string.data_management_regions),
                        sublabel = pluralStringResource(Res.plurals.regions_management_subtitle, Regions.all.size, Regions.all.size),
                        onClick = onOpenRegions,
                    )
                    DataLink(
                        label = stringResource(Res.string.data_management_grapes),
                        sublabel = pluralStringResource(Res.plurals.grapes_management_subtitle, Grapes.all.size, Grapes.all.size),
                        onClick = onOpenGrapes,
                    )
                    DataLink(
                        label = stringResource(Res.string.data_management_appellations),
                        sublabel = pluralStringResource(Res.plurals.appellations_management_subtitle, Appellations.all.size, Appellations.all.size),
                        onClick = onOpenAppellations,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            SectionHeader(stringResource(Res.string.data_management_section_maintenance))
            VCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        stringResource(Res.string.data_management_demo_desc),
                        fontSize = 11.5.sp,
                        color = VincentColors.Muted,
                        lineHeight = 16.sp,
                    )
                    Button(
                        onClick = { showDemoDialog = true },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = VincentColors.Accent, contentColor = Color.White),
                    ) {
                        Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(Res.string.data_management_demo_button),
                            fontWeight = FontWeight.W700,
                            fontSize = 12.5.sp,
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(Res.string.data_management_reset_desc),
                        fontSize = 11.5.sp,
                        color = VincentColors.Muted,
                        lineHeight = 16.sp,
                    )
                    Button(
                        onClick = { showResetDialog = true },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = VincentColors.Red, contentColor = Color.White),
                    ) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(Res.string.data_management_reset_button),
                            fontWeight = FontWeight.W700,
                            fontSize = 12.5.sp,
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ImportModeRow(selected: Boolean, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, fontSize = 13.sp, color = VincentColors.Fg)
    }
}

@Composable
private fun TransferButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = VincentColors.Accent, contentColor = Color.White),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontWeight = FontWeight.W700, fontSize = 12.5.sp)
    }
}

@Composable
private fun DataLink(label: String, onClick: () -> Unit, sublabel: String? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(VincentColors.Surface).border(1.dp, VincentColors.Border, RoundedCornerShape(13.dp)).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.W600, color = VincentColors.Fg)
            if (sublabel != null) {
                Text(sublabel, fontSize = 11.sp, color = VincentColors.Muted)
            }
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = null, tint = VincentColors.Faint, modifier = Modifier.size(13.dp))
    }
}
