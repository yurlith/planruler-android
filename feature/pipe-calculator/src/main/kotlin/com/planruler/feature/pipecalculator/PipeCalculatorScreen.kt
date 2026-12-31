package com.planruler.feature.pipecalculator

import com.planruler.designsystem.component.PipeLibraryScreen
import androidx.compose.material3.TextButton

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.planruler.designsystem.localization.localizedUi
import com.planruler.designsystem.localization.UiTextKey
import com.planruler.designsystem.localization.technicalMessage
import com.planruler.designsystem.localization.uiText
import com.planruler.designsystem.component.PlanRulerIconButton
import com.planruler.designsystem.icon.PlanRulerIcons
import com.planruler.designsystem.localization.measured
import com.planruler.designsystem.theme.Space
import com.planruler.fabrication3d.Fabrication3DEngine
import com.planruler.model.AppLanguage
import com.planruler.model.AppSettings
import com.planruler.model.IsoOffsetRequest
import com.planruler.project.api.ProjectRepository
import com.planruler.pipecalculator.ExpansionVesselInput
import com.planruler.pipecalculator.ExpansionVesselResult
import com.planruler.pipecalculator.ECCENTRIC_REDUCER_CATALOG
import com.planruler.pipecalculator.ELBOW_45_3D_CATALOG
import com.planruler.pipecalculator.EQUAL_TEE_CATALOG
import com.planruler.pipecalculator.WELD_NECK_FLANGE_TYPE11_CATALOG
import com.planruler.pipecalculator.FLANGE_CONNECTING_DIMENSIONS
import com.planruler.pipecalculator.HydraulicInput
import com.planruler.pipecalculator.HydraulicResult
import com.planruler.pipecalculator.MANUAL_INPUT_SOURCE
import com.planruler.pipecalculator.PIPE_INSTALLATION_SERIES
import com.planruler.pipecalculator.PipeDimensions
import com.planruler.pipecalculator.TwoElbowAssemblyInput
import com.planruler.pipecalculator.TwoElbowAssemblyResult
import com.planruler.pipecalculator.calculateExpansionVessel
import com.planruler.pipecalculator.catalogMatches
import com.planruler.pipecalculator.elbowDimensions
import com.planruler.pipecalculator.ElbowCatalogEntry
import com.planruler.pipecalculator.calculateHydraulics
import com.planruler.pipecalculator.calculateTwoElbowAssembly
import com.planruler.pipecalculator.dowfrostAt
import com.planruler.pipecalculator.manualFluid
import com.planruler.pipecalculator.straightSpoolCutLengthMm
import com.planruler.pipecalculator.theoreticalPipeMassKg
import com.planruler.pipecalculator.trueLength3dMm
import com.planruler.pipecalculator.waterAt
import java.util.Locale

object PipeCalculatorTags {
    const val OffsetModePicker = "pipe_offset_mode_picker"
    const val OffsetElbows = "pipe_offset_elbows"
    const val OffsetGeometry = "pipe_offset_geometry"
    const val OffsetWelded = "pipe_offset_welded"
    const val OffsetManual = "pipe_offset_manual"
    const val OffsetDetails = "pipe_offset_details"
    const val OffsetToDrawing = "quick-offset-to-drawing"
    const val OffsetTravel = "pipe_offset_travel"
    const val OffsetConfirm = "pipe_offset_confirm"
    const val Root = "pipe_calculator_root"
    const val OffsetTab = "pipe_tab_offset"
    const val WorkshopTab = "pipe_tab_workshop"
    const val CatalogTab = "pipe_tab_catalog"
    const val OffsetPage = "pipe_offset_page"
    const val InstallerSiteWeldHint = "installer_site_weld_hint"
    const val InstallerCutList = "installer_cut_list"
    const val OffsetHeight = "pipe_offset_height"
    const val OffsetSecond = "pipe_offset_second"
    const val OffsetAdvance = "pipe_offset_advance"
    const val OffsetCustomAngle = "pipe_offset_custom_angle"
    const val OffsetTakeout = "pipe_offset_takeout"
    const val OffsetGap = "pipe_offset_gap"
    const val OffsetResult = "pipe_offset_result"
    const val OffsetCutLength = "pipe_offset_cut_length"
    const val OffsetSketch = "pipe_offset_sketch"
    fun offsetMode(mode: String) = "pipe_offset_mode_${mode.lowercase()}"
    fun offsetAngle(angle: String) = "pipe_offset_angle_$angle"
    fun offsetDn(dn: Int) = "pipe_offset_dn_$dn"
    const val HydraulicsList = "pipe_hydraulics_list"
    const val ExpansionList = "pipe_expansion_list"
    const val CalculateHydraulics = "pipe_calculate_hydraulics"
    const val HydraulicResults = "pipe_hydraulic_results"
    const val CalculateExpansion = "pipe_calculate_expansion"
    const val ExpansionResults = "pipe_expansion_results"
    const val CatalogList = "pipe_catalog_list"
    const val CatalogSections = "pipe_catalog_sections"
    const val ElbowAnimation = "pipe_elbow_animation"
    const val FlangeAnimation = "pipe_flange_animation"
    const val InstallationList = "pipe_installation_list"
    const val InstallerWizard = "pipe_installer_wizard"
    const val InstallerTaskPrefix = "pipe_installer_task_"
    const val InstallerBasicMode = "pipe_installer_basic_mode"
    const val InstallerAdvancedMode = "pipe_installer_advanced_mode"
    const val InstallerStartReference = "pipe_installer_start_reference"
    const val InstallerEndReference = "pipe_installer_end_reference"
    const val InstallerAlong = "pipe_installer_along"
    const val InstallerLateral = "pipe_installer_lateral"
    const val InstallerVertical = "pipe_installer_vertical"
    const val InstallerEndDirection = "pipe_installer_end_direction"
    const val InstallerOffsetLead = "pipe_installer_offset_lead"
    const val InstallerSetOut = "pipe_installer_set_out"
    const val InstallerOffsetAdvice = "pipe_installer_offset_advice"
    fun installerPlacement(placement: String) = "pipe_installer_placement_${placement.lowercase()}"
    fun installerFlatDirection(direction: String) = "pipe_installer_flat_${direction.lowercase()}"
    fun installerAngle(angle: String) = "pipe_installer_angle_$angle"
    const val CalculateOffsetAssembly = "pipe_calculate_offset_assembly"
    const val OffsetDiagram = "pipe_offset_diagram"
    const val Assembly3D = "pipe_assembly_3d"
    const val Assembly3DCanvas = "pipe_assembly_3d_canvas"
    const val AssemblyDrawing = "pipe_assembly_drawing"
    const val AssemblyDrawingCanvas = "pipe_assembly_drawing_canvas"
    const val AssemblyDrawingPdf = "pipe_assembly_drawing_pdf"
    const val AssemblyDrawingImage = "pipe_assembly_drawing_image"
    const val AssemblyDrawingCsv = "pipe_assembly_drawing_csv"
    const val AssemblyDrawingFieldPack = "pipe_assembly_drawing_field_pack"
    const val AssemblyDrawingCheckedBy = "pipe_assembly_drawing_checked_by"
    const val AssemblyDrawingCheck = "pipe_assembly_drawing_check"
    const val AssemblyDrawingChecked = "pipe_assembly_drawing_checked"
    const val AssemblyDrawingViewPrefix = "pipe_assembly_drawing_view_"
    const val AssemblyDrawingPartsSchedule = "pipe_assembly_drawing_parts_schedule"
    const val AssemblyDrawingPartsRow = "pipe_assembly_drawing_parts_row"
    const val AssemblyDrawingPartPrefix = "pipe_assembly_drawing_part_"
    const val AssemblyDrawingSelectedPart = "pipe_assembly_drawing_selected_part"
    const val AssemblyDrawingMaterialsSummary = "pipe_assembly_drawing_materials_summary"
    const val FieldSunlight = "pipe_field_sunlight"
    const val FieldGloves = "pipe_field_gloves"
    const val FieldKeepAwake = "pipe_field_keep_awake"
    const val Assembly3DSelection = "pipe_assembly_3d_selection"
    const val Assembly3DDimensions = "pipe_assembly_3d_dimensions"
    const val Assembly3DFieldCheck = "pipe_assembly_3d_field_check"
    const val Assembly3DElbowSizeField = "pipe_assembly_3d_elbow_size"
    fun assembly3DElbowSizing(mode: String) = "pipe_assembly_3d_elbow_sizing_$mode"
    const val Assembly3DSummary = "pipe_assembly_3d_summary"
    const val Assembly3DLengthHandle = "pipe_assembly_3d_length_handle"
    const val Assembly3DAngleHandle = "pipe_assembly_3d_angle_handle"
    const val Assembly3DRollHandle = "pipe_assembly_3d_roll_handle"
    const val Assembly3DStartXHandle = "pipe_assembly_3d_start_x_handle"
    const val Assembly3DStartYHandle = "pipe_assembly_3d_start_y_handle"
    const val Assembly3DStartZHandle = "pipe_assembly_3d_start_z_handle"
    const val Assembly3DDirectValue = "pipe_assembly_3d_direct_value"
    const val Assembly3DControlHint = "pipe_assembly_3d_control_hint"
    const val Assembly3DSceneAdd = "pipe_assembly_3d_scene_add"
    const val Assembly3DSceneRemove = "pipe_assembly_3d_scene_remove"
    const val Assembly3DManualMode = "pipe_assembly_3d_manual_mode"
    const val Assembly3DAutoMode = "pipe_assembly_3d_auto_mode"
    const val Assembly3DAddPipe = "pipe_assembly_3d_add_pipe"
    const val Assembly3DAddElbow = "pipe_assembly_3d_add_elbow"
    const val Assembly3DUndo = "pipe_assembly_3d_undo"
    const val Assembly3DRedo = "pipe_assembly_3d_redo"
    const val Assembly3DSolve = "pipe_assembly_3d_solve"
    const val Assembly3DSolverResult = "pipe_assembly_3d_solver_result"
    const val Assembly3DParametersMode = "pipe_assembly_3d_parameters_mode"
    const val Assembly3DInspector = "pipe_assembly_3d_inspector"
    const val Assembly3DInspectorValue = "pipe_assembly_3d_inspector_value"
    const val Assembly3DInspectorApply = "pipe_assembly_3d_inspector_apply"
    const val Assembly3DInspectorRemove = "pipe_assembly_3d_inspector_remove"
    const val Assembly3DElbowLimit = "pipe_assembly_3d_elbow_limit"
    const val Assembly3DRadiusMode = "pipe_assembly_3d_radius_mode"
    const val Assembly3DWeldGap = "pipe_assembly_3d_weld_gap"
    const val Assembly3DQuality = "pipe_assembly_3d_quality"
    const val Assembly3DStartFrame = "pipe_assembly_3d_start_frame"
    const val Assembly3DTargetDirection = "pipe_assembly_3d_target_direction"
    const val Assembly3DSendToManual = "pipe_assembly_3d_send_to_manual"
    const val Assembly3DMessage = "pipe_assembly_3d_message"
    const val Assembly3DCollisionWarning = "pipe_assembly_3d_collision_warning"
    const val Assembly3DMassSummary = "pipe_assembly_3d_mass_summary"
    const val Assembly3DTargetX = "pipe_assembly_3d_target_x"
    const val Assembly3DTargetY = "pipe_assembly_3d_target_y"
    const val Assembly3DTargetZ = "pipe_assembly_3d_target_z"
    const val Assembly3DDirectionX = "pipe_assembly_3d_direction_x"
    const val Assembly3DDirectionY = "pipe_assembly_3d_direction_y"
    const val Assembly3DDirectionZ = "pipe_assembly_3d_direction_z"
    const val Assembly3DPipeLength = "pipe_assembly_3d_pipe_length"
    const val Assembly3DAngleField = "pipe_assembly_3d_angle_field"
    const val Assembly3DEffectiveRadius = "pipe_assembly_3d_effective_radius"
    const val Assembly3DVerifiedMode = "pipe_assembly_3d_verified_mode"
    const val Assembly3DFlangeSummary = "pipe_assembly_3d_flange_summary"
    const val Assembly3DFlangeCatalog = "pipe_assembly_3d_flange_catalog"
    const val Assembly3DFlangeOutside = "pipe_assembly_3d_flange_outside"
    const val Assembly3DFlangeBoltCount = "pipe_assembly_3d_flange_bolt_count"
    const val Assembly3DEditVerified = "pipe_assembly_3d_edit_verified"
    const val Assembly3DAddTee = "pipe_assembly_3d_add_tee"
    const val Assembly3DAddReducer = "pipe_assembly_3d_add_reducer"
    const val Assembly3DAddCap = "pipe_assembly_3d_add_cap"
    const val Assembly3DActionsRow = "pipe_assembly_3d_actions_row"
    const val Assembly3DReducerFields = "pipe_assembly_3d_reducer_fields"
    const val Assembly3DReducerSmallDn = "pipe_assembly_3d_reducer_small_dn"
    const val Assembly3DBranch = "pipe_assembly_3d_branch"
    const val OffsetAssemblyResults = "pipe_offset_assembly_results"
    const val WorkshopFlange = "pipe_workshop_flange"
    const val WorkshopStockPlan = "pipe_workshop_stock_plan"
}

internal enum class CalculatorTool { OFFSET, HYDRAULICS, HEATING, INSTALLATION, EXPANSION, CATALOG, GAS_CH }

private enum class FluidMode { WATER, DOWFROST, MANUAL }

private enum class CatalogSection { PIPES, ELBOWS, TEES, REDUCERS, FLANGES }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PipeCalculatorScreen(
    language: AppLanguage,
    fabrication3d: Fabrication3DEngine,
    onDrawOffset: (IsoOffsetRequest) -> Unit,
    modifier: Modifier = Modifier,
    projectRepository: ProjectRepository? = null,
    onProjectsChanged: () -> Unit = {},
    settings: AppSettings = AppSettings(language = language),
    onSettings: (AppSettings) -> Unit = {},
) {
    val text = CalculatorText(language)
    var tool by rememberSaveable { mutableStateOf(CalculatorTool.OFFSET) }
    var showStandards by rememberSaveable { mutableStateOf(false) }
    val tabState = rememberSaveableStateHolder()
    Column(modifier.fillMaxSize().testTag(PipeCalculatorTags.Root)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable
            fun tab(target: CalculatorTool, title: String, tag: String) {
                val selected = target == tool
                val colors = MaterialTheme.colorScheme
                Surface(selected = selected, onClick = { tool = target },
                    modifier = Modifier.weight(if (target == CalculatorTool.INSTALLATION) .55f else 1f)
                        .testTag(tag),
                    color = if (selected) colors.secondaryContainer else colors.surface,
                    contentColor = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    border = if (selected) null else BorderStroke(1.dp, colors.outline)) {
                    Box(Modifier.heightIn(min = 42.dp).padding(horizontal = 3.dp), contentAlignment = Alignment.Center) {
                        Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            tab(CalculatorTool.OFFSET, localizedUi(language, "Отступ", "Offset"), PipeCalculatorTags.OffsetTab)
            tab(CalculatorTool.INSTALLATION, "3D", PipeCalculatorTags.WorkshopTab)
            tab(CalculatorTool.CATALOG, text.catalogShort, PipeCalculatorTags.CatalogTab)
        }
        tabState.SaveableStateProvider(tool.name) {
            when (tool) {
                CalculatorTool.OFFSET -> OffsetCalculatorPage(language, onDrawOffset)
                CalculatorTool.CATALOG -> if (showStandards) {
                    Column {
                        TextButton({ showStandards = false }) { Text("‹ " + text.catalogShort) }
                        CatalogPage(text)
                    }
                } else PipeLibraryScreen(language, onStandardDimensions = { showStandards = true })
                else -> FabricationWorkshop(language, fabrication3d, projectRepository = projectRepository,
                    onProjectsChanged = onProjectsChanged, settings = settings, onSettings = onSettings)
            }
        }
    }
}

@Composable
private fun HydraulicsPage(text: CalculatorText, onCriticalCircuit: (HydraulicInput) -> Unit) {
    var power by rememberSaveable { mutableStateOf("50") }
    var deltaT by rememberSaveable { mutableStateOf("20") }
    var outside by rememberSaveable { mutableStateOf("60.3") }
    var wall by rememberSaveable { mutableStateOf("2.9") }
    var roughness by rememberSaveable { mutableStateOf("0.05") }
    var length by rememberSaveable { mutableStateOf("25") }
    var localLoss by rememberSaveable { mutableStateOf("4") }
    var temperature by rememberSaveable { mutableStateOf("60") }
    var fluidMode by rememberSaveable { mutableStateOf(FluidMode.WATER) }
    var concentration by rememberSaveable { mutableStateOf("40") }
    var density by rememberSaveable { mutableStateOf("1035") }
    var heatCapacity by rememberSaveable { mutableStateOf("3.75") }
    var viscosity by rememberSaveable { mutableStateOf("0.0018") }
    var useCatalogPipe by rememberSaveable { mutableStateOf(true) }
    var catalogPipeId by rememberSaveable { mutableStateOf("en10220-dn50-60.3x2.9") }
    var result by remember { mutableStateOf<HydraulicResult?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(
        Modifier.fillMaxSize().testTag(PipeCalculatorTags.HydraulicsList),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PageHeading(text.hydraulicsTitle, text.hydraulicsBody) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = fluidMode == FluidMode.WATER,
                    onClick = { fluidMode = FluidMode.WATER },
                    label = { Text(text.water) },
                )
                FilterChip(
                    selected = fluidMode == FluidMode.DOWFROST,
                    onClick = { fluidMode = FluidMode.DOWFROST },
                    label = { Text("DOWFROST") },
                )
                FilterChip(
                    selected = fluidMode == FluidMode.MANUAL,
                    onClick = { fluidMode = FluidMode.MANUAL },
                    label = { Text(text.manual) },
                )
            }
        }
        item { NumericField(power, { power = it }, text.power) }
        item { NumericField(deltaT, { deltaT = it }, text.deltaT) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = useCatalogPipe,
                    onClick = { useCatalogPipe = true },
                    label = { Text(text.pipeCatalog) },
                )
                FilterChip(
                    selected = !useCatalogPipe,
                    onClick = { useCatalogPipe = false },
                    label = { Text(text.manual) },
                )
            }
        }
        if (useCatalogPipe) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PIPE_INSTALLATION_SERIES, key = { it.id }) { pipe ->
                        FilterChip(
                            selected = catalogPipeId == pipe.id,
                            onClick = {
                                catalogPipeId = pipe.id
                                outside = format(pipe.outsideDiameterMm, 1)
                                wall = format(pipe.wallThicknessMm, 1)
                            },
                            label = { Text("DN ${pipe.dn}") },
                        )
                    }
                }
            }
            item {
                val selectedPipe = PIPE_INSTALLATION_SERIES.single { it.id == catalogPipeId }
                Advisory(
                    measured("DN ${selectedPipe.dn}: Ø ${format(selectedPipe.outsideDiameterMm, 1)} × ") +
                        measured("${format(selectedPipe.wallThicknessMm, 1)} mm · ${text.massPerMeter} ") +
                        measured("${format(selectedPipe.theoreticalMassKgM, 3)} kg/m"),
                )
            }
        } else {
            item { NumericField(outside, { outside = it }, text.outsideDiameter) }
            item { NumericField(wall, { wall = it }, text.wallThickness) }
        }
        item { NumericField(roughness, { roughness = it }, text.roughness) }
        item { NumericField(length, { length = it }, text.circuitLength) }
        item { NumericField(localLoss, { localLoss = it }, text.localCoefficient) }
        item { NumericField(temperature, { temperature = it }, text.fluidTemperature) }
        if (fluidMode != FluidMode.WATER) {
            item { NumericField(concentration, { concentration = it }, text.glycolConcentration) }
        }
        if (fluidMode == FluidMode.MANUAL) {
            item { NumericField(density, { density = it }, text.density) }
            item { NumericField(heatCapacity, { heatCapacity = it }, text.heatCapacity) }
            item { NumericField(viscosity, { viscosity = it }, text.viscosity) }
            item { Advisory(text.glycolWarning) }
        } else if (fluidMode == FluidMode.DOWFROST) {
            item { Advisory(text.dowfrostWarning) }
        }
        item {
            Button(
                onClick = {
                    runCatching {
                        val fluid = when (fluidMode) {
                            FluidMode.WATER -> waterAt(number(temperature))
                            FluidMode.DOWFROST -> dowfrostAt(
                                number(temperature),
                                number(concentration),
                            )
                            FluidMode.MANUAL -> manualFluid(
                                name = "Glycol ${number(concentration)} %",
                                temperatureC = number(temperature),
                                densityKgM3 = number(density),
                                specificHeatKjKgK = number(heatCapacity),
                                dynamicViscosityPaS = number(viscosity),
                            )
                        }
                        val pipeSource = if (useCatalogPipe) {
                            PIPE_INSTALLATION_SERIES.single { it.id == catalogPipeId }.source
                        } else MANUAL_INPUT_SOURCE
                        val input = HydraulicInput(
                                powerKw = number(power),
                                deltaTK = number(deltaT),
                                pipe = PipeDimensions(
                                    number(outside),
                                    number(wall),
                                    number(roughness),
                                    pipeSource,
                                ),
                                lengthM = number(length),
                                localLossCoefficient = number(localLoss),
                                fluid = fluid,
                            )
                        calculateHydraulics(input) to input
                    }.onSuccess {
                        result = it.first
                        onCriticalCircuit(it.second)
                        error = null
                    }
                        .onFailure { result = null; error = text.invalidInput(it.message) }
                },
                modifier = Modifier.fillMaxWidth().testTag(PipeCalculatorTags.CalculateHydraulics),
            ) { Text(text.calculateCircuit) }
        }
        error?.let { item { ErrorCard(it) } }
        result?.let { value -> item { HydraulicResultCard(value, text) } }
        item {
            Advisory(if (useCatalogPipe) text.manufacturerCatalogWarning else text.manualDimensionsWarning)
        }
    }
}

@Composable
private fun HydraulicResultCard(result: HydraulicResult, text: CalculatorText) {
    ResultCard(text.results, Modifier.testTag(PipeCalculatorTags.HydraulicResults)) {
        Metric(text.volumeFlow, format(result.volumeFlowM3H, 3) + " m³/h")
        Metric(text.velocity, format(result.velocityMS, 3) + " m/s")
        Metric(text.innerDiameter, measured(format(result.innerDiameterMm, 2) + " mm"))
        Metric("Reynolds", format(result.reynolds, 0))
        Metric(text.totalPressureLoss, format(result.totalLossPa, 0) + " Pa")
        Metric(text.pipeVolume, format(result.pipeVolumeLitres, 2) + " l")
        if (result.trace.warnings.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            result.trace.warnings.forEach { Text("• ${text.warning(it)}", style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun InstallationPage(text: CalculatorText) {
    var overall by rememberSaveable { mutableStateOf("2000") }
    var takeoutA by rememberSaveable { mutableStateOf("76") }
    var takeoutB by rememberSaveable { mutableStateOf("76") }
    var weldGap by rememberSaveable { mutableStateOf("2") }
    var cut by rememberSaveable { mutableStateOf<Double?>(null) }
    var offset by rememberSaveable { mutableStateOf("500") }
    var angle by rememberSaveable { mutableStateOf("45") }
    var elbowTakeout by rememberSaveable { mutableStateOf("31.5") }
    var selectedElbowId by rememberSaveable { mutableStateOf("heco-nb45-dn50-60.3x2.9") }
    var offsetWeldGap by rememberSaveable { mutableStateOf("2") }
    var insertQuantity by rememberSaveable { mutableStateOf("1") }
    var stockLengthMm by rememberSaveable { mutableStateOf(6_000) }
    var sawKerf by rememberSaveable { mutableStateOf("3") }
    var offsetResult by remember { mutableStateOf<TwoElbowAssemblyResult?>(null) }
    var x by rememberSaveable { mutableStateOf("300") }
    var y by rememberSaveable { mutableStateOf("400") }
    var z by rememberSaveable { mutableStateOf("1200") }
    var trueLength by rememberSaveable { mutableStateOf<Double?>(null) }
    var od by rememberSaveable { mutableStateOf("60.3") }
    var wall by rememberSaveable { mutableStateOf("2.9") }
    var pipeLength by rememberSaveable { mutableStateOf("1") }
    var mass by rememberSaveable { mutableStateOf<Double?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(
        Modifier.fillMaxSize().testTag(PipeCalculatorTags.InstallationList),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PageHeading(text.installationTitle, text.installationBody) }
        item { SectionTitle(text.elbowCatalog) }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ELBOW_45_3D_CATALOG, key = { it.id }) { elbow ->
                    FilterChip(
                        selected = selectedElbowId == elbow.id,
                        onClick = {
                            selectedElbowId = elbow.id
                            angle = format(elbow.angleDeg, 0)
                            elbowTakeout = format(elbow.centerToEndMm, 1)
                            val pipe = PIPE_INSTALLATION_SERIES.single { it.dn == elbow.dn }
                            od = format(pipe.outsideDiameterMm, 1)
                            wall = format(pipe.wallThicknessMm, 1)
                        },
                        label = { Text("DN ${elbow.dn}") },
                    )
                }
            }
        }
        item {
            val elbow = ELBOW_45_3D_CATALOG.single { it.id == selectedElbowId }
            val pipe = PIPE_INSTALLATION_SERIES.single { it.dn == elbow.dn }
            Advisory(
                measured("45° · R ${format(elbow.centerlineRadiusMm, 1)} mm · ") +
                    measured("A ${format(elbow.centerToEndMm, 1)} mm · ") +
                    measured("DN ${pipe.dn} Ø ${format(pipe.outsideDiameterMm, 1)} × ${format(pipe.wallThicknessMm, 1)} mm"),
            )
        }
        item { SectionTitle(text.spoolCut) }
        item { NumericField(overall, { overall = it }, text.overallLength) }
        item { NumericField(takeoutA, { takeoutA = it }, text.takeoutA) }
        item { NumericField(takeoutB, { takeoutB = it }, text.takeoutB) }
        item { NumericField(weldGap, { weldGap = it }, text.weldGapEach) }
        item {
            CalculateButton(text.calculate) {
                runCatching {
                    straightSpoolCutLengthMm(
                        number(overall),
                        listOf(number(takeoutA), number(takeoutB)),
                        listOf(number(weldGap), number(weldGap)),
                    )
                }.onSuccess { cut = it; error = null }.onFailure { error = text.invalidInput(it.message) }
            }
        }
        cut?.let { item { ResultCard(text.cutLength) { Metric(text.cutLength, measured(format(it, 1) + " mm")) } } }
        item { SectionTitle(text.twoElbowOffset) }
        item { NumericField(offset, { offset = it }, text.targetHeight) }
        item { NumericField(angle, { angle = it }, text.angle) }
        item { NumericField(elbowTakeout, { elbowTakeout = it }, text.elbowTakeout) }
        item { NumericField(offsetWeldGap, { offsetWeldGap = it }, text.weldGapEach) }
        item { NumericField(insertQuantity, { insertQuantity = it }, text.insertQuantity) }
        item {
            Text(text.stockLength, style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(3_000, 6_000, 12_000)) { length ->
                    FilterChip(
                        selected = stockLengthMm == length,
                        onClick = { stockLengthMm = length },
                        label = { Text(measured("${length / 1_000} m")) },
                    )
                }
            }
        }
        item { NumericField(sawKerf, { sawKerf = it }, text.sawKerf) }
        item {
            Button(
                onClick = {
                    runCatching {
                        val elbow = ELBOW_45_3D_CATALOG.single { it.id == selectedElbowId }
                        val pipe = PIPE_INSTALLATION_SERIES.single { it.dn == elbow.dn }
                        calculateTwoElbowAssembly(
                            TwoElbowAssemblyInput(
                                targetHeightMm = number(offset),
                                angleDeg = number(angle),
                                elbowTakeoutEachMm = number(elbowTakeout),
                                weldGapEachMm = number(offsetWeldGap),
                                pipe = pipe.dimensions(),
                                quantity = wholeNumber(insertQuantity),
                                stockLengthMm = stockLengthMm.toDouble(),
                                sawKerfMm = number(sawKerf),
                            ),
                        )
                    }
                    .onSuccess { offsetResult = it; error = null }
                    .onFailure { error = text.invalidInput(it.message) }
                },
                modifier = Modifier.fillMaxWidth().testTag(PipeCalculatorTags.CalculateOffsetAssembly),
            ) { Text(text.calculateInsert) }
        }
        offsetResult?.let {
            val elbow = ELBOW_45_3D_CATALOG.single { item -> item.id == selectedElbowId }
            val pipe = PIPE_INSTALLATION_SERIES.single { item -> item.dn == elbow.dn }
            item {
                DimensionedOffsetPreview(
                    result = it,
                    dn = pipe.dn,
                    outsideDiameterMm = pipe.outsideDiameterMm,
                    wallThicknessMm = pipe.wallThicknessMm,
                    description = text.offsetDiagramDescription,
                    cutPipeLabel = text.cutPipeLabel,
                    betweenCutMarksLabel = text.betweenCutMarks,
                    centerToCenterLabel = text.centerToCenter,
                    faceToFaceLabel = text.faceToFace,
                    pointLegend = text.offsetPointLegend,
                    face1Mark = text.face1Mark,
                    face2Mark = text.face2Mark,
                )
            }
            item {
                ResultCard(text.insertCutPlan, Modifier.testTag(PipeCalculatorTags.OffsetAssemblyResults)) {
                    Metric(text.targetHeight, measured(format(it.targetHeightMm, 1) + " mm"))
                    Metric(text.centerTravel, measured(format(it.centerTravelMm, 1) + " mm"))
                    Metric(text.advance, measured(format(it.horizontalAdvanceMm, 1) + " mm"))
                    Metric(text.faceToFace, measured(format(it.fittingFaceDistanceMm, 1) + " mm"))
                    Metric(text.insertCutLength, measured(format(it.insertCutLengthMm, 1) + " mm"))
                    Metric(text.pipeSelection, measured("DN ${pipe.dn} · Ø ${format(pipe.outsideDiameterMm, 1)} × ${format(pipe.wallThicknessMm, 1)} mm"))
                    Metric(text.massEach, measured(format(it.pipeMassEachKg, 3) + " kg"))
                    Metric(text.totalNetLength, measured(format(it.totalNetPipeLengthMm / 1_000.0, 3) + " m"))
                    Metric(text.piecesPerStock, it.piecesPerStock.toString())
                    Metric(text.stockBars, measured("${it.stockBarsRequired} × ${format(it.stockLengthMm / 1_000.0, 0)} m"))
                    Metric(text.estimatedKerf, measured(format(it.estimatedKerfLossMm, 1) + " mm"))
                    Metric(text.estimatedOffcut, measured(format(it.estimatedOffcutMm, 1) + " mm"))
                }
            }
            item { Advisory(text.offsetFormulaWarning) }
        }
        item { SectionTitle(text.trueLengthAndMass) }
        item { NumericField(x, { x = it }, "X, mm") }
        item { NumericField(y, { y = it }, "Y, mm") }
        item { NumericField(z, { z = it }, "Z, mm") }
        item {
            CalculateButton(text.calculateTrueLength) {
                runCatching { trueLength3dMm(number(x), number(y), number(z)) }
                    .onSuccess { trueLength = it; error = null }
                    .onFailure { error = text.invalidInput(it.message) }
            }
        }
        trueLength?.let { item { ResultCard(text.trueLength) { Metric(text.trueLength, measured(format(it, 1) + " mm")) } } }
        item { NumericField(od, { od = it }, text.outsideDiameter) }
        item { NumericField(wall, { wall = it }, text.wallThickness) }
        item { NumericField(pipeLength, { pipeLength = it }, text.lengthM) }
        item {
            CalculateButton(text.calculateMass) {
                runCatching { theoreticalPipeMassKg(number(od), number(wall), number(pipeLength)) }
                    .onSuccess { mass = it; error = null }
                    .onFailure { error = text.invalidInput(it.message) }
            }
        }
        mass?.let { item { ResultCard(text.theoreticalMass) { Metric(text.theoreticalMass, measured(format(it, 3) + " kg")) } } }
        error?.let { item { ErrorCard(it) } }
        item { Advisory(text.takeoutWarning) }
    }
}

@Composable
private fun CatalogPage(text: CalculatorText) {
    val unit = text.sizes.mm
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var section by rememberSaveable { mutableStateOf(CatalogSection.PIPES) }
    var selectedPn by rememberSaveable { mutableStateOf(16) }
    var selectedElbowId by rememberSaveable { mutableStateOf("heco-nb45-dn50-60.3x2.9") }
    var selectedFlangeDn by rememberSaveable { mutableStateOf(50) }
    val visibleElbows = remember(query) {
        ELBOW_45_3D_CATALOG.filter { catalogMatches(query, "DN${it.dn}", it.outsideDiameterMm.toString(), it.material) }
    }
    val selectedElbow = visibleElbows.firstOrNull { it.id == selectedElbowId } ?: visibleElbows.firstOrNull()

    LazyColumn(
        Modifier.fillMaxSize().testTag(PipeCalculatorTags.CatalogList),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Text(text.catalogTitle, style = MaterialTheme.typography.titleMedium) }
        item {
            OutlinedTextField(query, { query = it.take(80) }, label = { Text(text.catalogSearch) }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().testTag("catalog-search"))
        }
        item {
            LazyRow(
                Modifier.testTag(PipeCalculatorTags.CatalogSections),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(CatalogSection.entries) { item ->
                    FilterChip(
                        selected = section == item,
                        onClick = { focus.clearFocus(); section = item },
                        label = { Text(text.catalogSection(item)) },
                    )
                }
            }
        }
        if (section == CatalogSection.ELBOWS) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(visibleElbows, key = { it.id }) { elbow ->
                        FilterChip(
                            selected = selectedElbow?.id == elbow.id,
                            onClick = { selectedElbowId = elbow.id },
                            label = { Text("DN ${elbow.dn}") },
                        )
                    }
                }
            }
        }
        if (section == CatalogSection.FLANGES) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(6, 10, 16, 25, 40)) { pn ->
                        FilterChip(
                            selected = selectedPn == pn,
                            onClick = { selectedPn = pn },
                            label = { Text("PN $pn") },
                        )
                    }
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(FLANGE_CONNECTING_DIMENSIONS.map { it.dn }.distinct()) { dn ->
                        FilterChip(
                            selected = selectedFlangeDn == dn,
                            onClick = { selectedFlangeDn = dn },
                            label = { Text("DN $dn") },
                        )
                    }
                }
            }
        }
        when (section) {
            CatalogSection.PIPES -> {
                items(PIPE_INSTALLATION_SERIES.filter {
                    catalogMatches(query, "DN${it.dn}", it.outsideDiameterMm.toString(), it.wallThicknessMm.toString(), it.material)
                }, key = { it.id }) { pipe ->
                    CatalogRow(
                        measured("DN ${pipe.dn} · Ø ${format(pipe.outsideDiameterMm, 1)} × ${format(pipe.wallThicknessMm, 1)} $unit"),
                        measured("Øi ${format(pipe.innerDiameterMm, 1)} $unit · ${format(pipe.theoreticalMassKgM, 3)} ${text.sizes.massPerMetre}"),
                    )
                }
                item { CatalogSource(text, PIPE_INSTALLATION_SERIES.first().source.organisation, PIPE_INSTALLATION_SERIES.first().source.document) }
            }
            CatalogSection.ELBOWS -> {
                selectedElbow?.let { selected ->
                    item { ElbowSizingCard(selected, text) }
                    item { AnimatedElbowPreview(selected, text.elbowAnimationDescription, unit) }
                }
                items(visibleElbows, key = { it.id }) { elbow ->
                    CatalogRow(
                        measured("DN ${elbow.dn} · Ø ${format(elbow.outsideDiameterMm, 1)} × ${format(elbow.wallThicknessMm, 1)} $unit"),
                        measured("45° · R ${format(elbow.centerlineRadiusMm, 1)} ± ${format(elbow.radiusToleranceMm, 1)} $unit · A ${format(elbow.centerToEndMm, 1)} $unit"),
                    )
                }
                item { CatalogSource(text, ELBOW_45_3D_CATALOG.first().source.organisation, ELBOW_45_3D_CATALOG.first().source.document) }
            }
            CatalogSection.TEES -> {
                items(EQUAL_TEE_CATALOG.filter {
                    catalogMatches(query, "DN${it.dn}", it.outsideDiameterMm.toString(), it.material)
                }, key = { it.id }) { tee ->
                    CatalogRow(
                        measured("DN ${tee.dn} · Ø ${format(tee.outsideDiameterMm, 1)} × ${format(tee.wallThicknessMm, 1)} $unit"),
                        measured("L ${format(tee.overallRunMm, 0)} $unit · A ${format(tee.centerToEndMm, 0)} $unit"),
                    )
                }
                item { CatalogSource(text, EQUAL_TEE_CATALOG.first().source.organisation, EQUAL_TEE_CATALOG.first().source.document) }
            }
            CatalogSection.REDUCERS -> {
                items(ECCENTRIC_REDUCER_CATALOG.filter {
                    catalogMatches(query, "DN${it.largeDn}", "DN${it.smallDn}", it.largeOutsideDiameterMm.toString(), it.material)
                }, key = { it.id }) { reducer ->
                    CatalogRow(
                        "DN ${reducer.largeDn} → DN ${reducer.smallDn}",
                        measured("Ø ${format(reducer.largeOutsideDiameterMm, 1)} → ${format(reducer.smallOutsideDiameterMm, 1)} $unit · L ${format(reducer.lengthMm, 0)} $unit"),
                    )
                }
                item { CatalogSource(text, ECCENTRIC_REDUCER_CATALOG.first().source.organisation, ECCENTRIC_REDUCER_CATALOG.first().source.document) }
            }
            CatalogSection.FLANGES -> {
                item { Text(text.flangeLengthHint, style = MaterialTheme.typography.bodyMedium) }
                item {
                    AnimatedFlangePreview(
                        FLANGE_CONNECTING_DIMENSIONS.single { it.pn == selectedPn && it.dn == selectedFlangeDn },
                        text.flangeAnimationDescription,
                        text.frontView,
                        text.profileByType,
                        unit,
                    )
                }
                items(
                    FLANGE_CONNECTING_DIMENSIONS.filter { it.pn == selectedPn && catalogMatches(query, "DN${it.dn}", "PN${it.pn}", it.outsideDiameterMm.toString()) },
                    key = { it.id },
                ) { flange ->
                    val axial = WELD_NECK_FLANGE_TYPE11_CATALOG.firstOrNull { it.dn == flange.dn && it.pn == flange.pn }
                    CatalogRow(
                        "DN ${flange.dn} · PN ${flange.pn} · L ${axial?.faceToWeldMm?.let { format(it, 1) } ?: "—"} ${text.sizes.mm} · ${text.sizes.type11}",
                        measured("D ${format(flange.outsideDiameterMm, 0)} · k ${format(flange.boltCircleDiameterMm, 0)} $unit · ${flange.boltHoleCount} × Ø ${format(flange.boltHoleDiameterMm, 0)} $unit"),
                    )
                }
                item { CatalogSource(text, FLANGE_CONNECTING_DIMENSIONS.first().source.organisation, FLANGE_CONNECTING_DIMENSIONS.first().source.document) }
            }
        }
        item { Text(text.catalogBody, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun ElbowSizingCard(elbow: ElbowCatalogEntry, text: CalculatorText) {
    var radius by remember(elbow.id) { mutableStateOf(elbow.centerlineRadiusMm.toString()) }
    var angle by remember(elbow.id) { mutableStateOf(elbow.angleDeg.toString()) }
    val result = remember(radius, angle, elbow.id) {
        runCatching { elbowDimensions(number(radius), elbow.outsideDiameterMm, number(angle)) }.getOrNull()
    }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text.elbowDimensions, style = MaterialTheme.typography.titleMedium)
            Text(measured("DN${elbow.dn} · Ø${format(elbow.outsideDiameterMm, 1)} mm"))
            NumericField(radius, { radius = it }, text.elbowRadius)
            NumericField(angle, { angle = it }, text.angle)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(30, 45, 60, 90)) { degrees ->
                    FilterChip(angle.toDoubleOrNull() == degrees.toDouble(), { angle = degrees.toString() }, { Text("$degrees°") })
                }
            }
            if (result == null) {
                Text(text.elbowDimensionsInvalid, color = MaterialTheme.colorScheme.error)
            } else {
                Metric("A", measured("${format(result.centerToEndMm, 1)} mm"))
                Metric(text.elbowCenterArc, measured("${format(result.centerlineArcMm, 1)} mm"))
                Metric(text.elbowInnerOuter, measured("${format(result.insideArcMm, 1)} / ${format(result.outsideArcMm, 1)} mm"))
            }
            Text(text.elbowGeometryHint, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CatalogRow(title: String, details: String) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CatalogSource(text: CalculatorText, organisation: String, document: String) =
    Advisory("${text.source}: $organisation · $document. ${text.manufacturerCatalogWarning}")

@Composable
private fun ExpansionPage(text: CalculatorText) {
    var systemVolume by rememberSaveable { mutableStateOf("500") }
    var densityMin by rememberSaveable { mutableStateOf("998.2") }
    var densityMax by rememberSaveable { mutableStateOf("958.4") }
    var reserve by rememberSaveable { mutableStateOf("5") }
    var precharge by rememberSaveable { mutableStateOf("1.0") }
    var finalPressure by rememberSaveable { mutableStateOf("2.5") }
    var safetyPressure by rememberSaveable { mutableStateOf("3.0") }
    var result by remember { mutableStateOf<ExpansionVesselResult?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(
        Modifier.fillMaxSize().testTag(PipeCalculatorTags.ExpansionList),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PageHeading(text.expansionTitle, text.expansionBody) }
        item { NumericField(systemVolume, { systemVolume = it }, text.systemVolume) }
        item { NumericField(densityMin, { densityMin = it }, text.densityMinimum) }
        item { NumericField(densityMax, { densityMax = it }, text.densityMaximum) }
        item { NumericField(reserve, { reserve = it }, text.reserveVolume) }
        item { NumericField(precharge, { precharge = it }, text.precharge) }
        item { NumericField(finalPressure, { finalPressure = it }, text.finalPressure) }
        item { NumericField(safetyPressure, { safetyPressure = it }, text.safetyValve) }
        item {
            Button(
                onClick = {
                    runCatching {
                        calculateExpansionVessel(
                            ExpansionVesselInput(
                                number(systemVolume),
                                number(densityMin),
                                number(densityMax),
                                number(reserve),
                                number(precharge),
                                number(finalPressure),
                                number(safetyPressure),
                            ),
                        )
                    }.onSuccess { result = it; error = null }
                        .onFailure { result = null; error = text.invalidInput(it.message) }
                },
                modifier = Modifier.fillMaxWidth().testTag(PipeCalculatorTags.CalculateExpansion),
            ) { Text(text.calculateVessel) }
        }
        error?.let { item { ErrorCard(it) } }
        result?.let {
            item {
                ResultCard(text.results, Modifier.testTag(PipeCalculatorTags.ExpansionResults)) {
                    Metric(text.expansionVolume, format(it.expansionVolumeLitres, 2) + " l")
                    Metric(text.acceptanceVolume, format(it.requiredAcceptanceLitres, 2) + " l")
                    Metric(text.minimumNominalVolume, format(it.minimumNominalVesselLitres, 2) + " l")
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    it.trace.warnings.forEach { warning ->
                        Text("• ${text.warning(warning)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item { Advisory(text.expansionWarning) }
    }
}

@Composable
private fun GasGuardPage(text: CalculatorText) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PageHeading(text.gasTitle, text.gasBody) }
        item {
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text.locked, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                    Text(text.gasLicense)
                    Text("SVGW G1:2026 · H-Gas · ≤ 5 bar", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun NumericField(value: String, onValueChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = { next -> onValueChange(next.filter { it.isDigit() || it in ".,-" }.replace(',', '.')) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PageHeading(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionTitle(title: String) = Text(
    title,
    style = MaterialTheme.typography.titleMedium,
    fontWeight = FontWeight.SemiBold,
    modifier = Modifier.padding(top = 8.dp),
)

@Composable
private fun CalculateButton(label: String, onClick: () -> Unit) =
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(label) }

@Composable
private fun ResultCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    OutlinedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ErrorCard(message: String) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Text(message, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun Advisory(message: String) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Text(message, Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
    }
}

private fun number(value: String): Double = value.replace(',', '.').toDoubleOrNull()
    ?: throw IllegalArgumentException("Invalid number")

private fun wholeNumber(value: String): Int {
    val number = number(value)
    if (number <= 0.0 || number % 1.0 != 0.0 || number > Int.MAX_VALUE) {
        throw IllegalArgumentException("Quantity must be a positive whole number")
    }
    return number.toInt()
}

private fun format(value: Double, decimals: Int): String =
    String.format(Locale.getDefault(), "%.${decimals}f", value)

private class CalculatorText(private val language: AppLanguage) {
    val sizes = com.planruler.designsystem.component.PipeSizeCopy(language)
    val catalogSearch get() = t("Поиск DN, диаметра, материала", "Search DN, diameter, material")
    val elbowDimensions get() = t("Размеры отвода по радиусу и углу", "Elbow dimensions by radius and angle")
    val elbowRadius get() = t("Радиус по оси R, мм", "Centerline radius R, mm")
    val elbowCenterArc get() = t("Длина дуги по оси", "Centerline arc length")
    val elbowInnerOuter get() = t("Внутренняя / наружная дуга", "Inside / outside arc")
    val elbowDimensionsInvalid get() = t("Нужны R > Ø/2 и угол от 0 до 180°", "Use R > Ø/2 and an angle between 0 and 180°")
    val elbowGeometryHint get() = t("A — от пересечения осей до торца. Расчёт геометрии не включает припуски на гибку и сварку; заготовку вставки рассчитывайте в разделе «Монтаж».", "A is the center-to-end distance. Geometry excludes forming and weld allowances; calculate the insert cut length in Installation.")
    private fun t(russian: String, english: String) = localizedUi(language, russian, english)
    fun tab(tab: CalculatorTool) = when (tab) {
        CalculatorTool.OFFSET -> uiText(language, UiTextKey.TOOL_OFFSET)
        CalculatorTool.HYDRAULICS -> t("Гидравлика", "Hydraulics")
        CalculatorTool.HEATING -> t("Теплорасчёт", "Heat design")
        CalculatorTool.INSTALLATION -> t("Монтаж", "Installation")
        CalculatorTool.EXPANSION -> t("Расширительный бак", "Expansion vessel")
        CalculatorTool.CATALOG -> t("Таблицы DN/PN", "DN/PN tables")
        CalculatorTool.GAS_CH -> t("Газ CH", "Gas CH")
    }
    val hydraulicsTitle get() = t("Расчёт контура", "Circuit calculation")
    val hydraulicsBody get() = t("Расход, скорость, число Рейнольдса, потери и объём трубы.", "Flow, velocity, Reynolds number, pressure loss and pipe volume.")
    val water get() = t("Вода", "Water")
    val glycolManual get() = t("Гликоль вручную", "Manual glycol")
    val manual get() = t("Вручную", "Manual")
    val pipeCatalog get() = t("Каталог DN", "DN catalog")
    val massPerMeter get() = t("масса", "mass")
    val power get() = t("Тепловая мощность, kW", "Thermal power, kW")
    val deltaT get() = t("Перепад температуры, K", "Temperature difference, K")
    val outsideDiameter get() = t("Наружный диаметр, mm", "Outside diameter, mm")
    val wallThickness get() = t("Толщина стенки, mm", "Wall thickness, mm")
    val roughness get() = t("Шероховатость, mm", "Roughness, mm")
    val circuitLength get() = t("Длина контура, m", "Circuit length, m")
    val localCoefficient get() = t("Сумма местных коэффициентов ζ", "Sum of local coefficients ζ")
    val fluidTemperature get() = t("Температура жидкости, °C", "Fluid temperature, °C")
    val glycolConcentration get() = t("Концентрация гликоля, %", "Glycol concentration, %")
    val density get() = t("Плотность, kg/m³", "Density, kg/m³")
    val heatCapacity get() = t("Теплоёмкость, kJ/(kg·K)", "Specific heat, kJ/(kg·K)")
    val viscosity get() = t("Динамическая вязкость, Pa·s", "Dynamic viscosity, Pa·s")
    val calculateCircuit get() = t("Рассчитать контур", "Calculate circuit")
    val results get() = t("Результаты", "Results")
    val volumeFlow get() = t("Объёмный расход", "Volume flow")
    val velocity get() = t("Скорость", "Velocity")
    val innerDiameter get() = t("Внутренний диаметр", "Inner diameter")
    val totalPressureLoss get() = t("Общие потери давления", "Total pressure loss")
    val pipeVolume get() = t("Объём жидкости в трубе", "Fluid volume in pipe")
    val glycolWarning get() = t("Введите свойства из актуального паспорта производителя для концентрации и температуры.", "Enter properties from the current manufacturer datasheet for the actual concentration and temperature.")
    val dowfrostWarning get() = t(
        "Таблица DOWFROST: 30–50 об.% и 10–120 °C. Между опубликованными точками применяется билинейная интерполяция; экстраполяция запрещена.",
        "DOWFROST table: 30–50 vol% and 10–120 °C. Bilinear interpolation is used between published nodes; extrapolation is rejected.",
    )
    val manualDimensionsWarning get() = t("Размеры вводятся вручную: защищённые таблицы EN/DIN не вшиты без лицензии.", "Dimensions are manual: protected EN/DIN tables are not bundled without a distribution licence.")
    val manufacturerCatalogWarning get() = t(
        "Это открытые каталожные данные производителя, относящиеся к EN/DIN, а не полный текст стандарта. Перед заказом проверьте фактический материал, исполнение и актуальный паспорт изделия.",
        "These are open manufacturer catalog data associated with EN/DIN, not the full standard. Verify the actual material, execution and current product datasheet before ordering.",
    )
    val installationTitle get() = t("Монтажная геометрия", "Installation geometry")
    val installationBody get() = t("Заготовка, отступ из двух отводов, 3D-длина и масса.", "Spool cut, two-elbow offset, 3D true length and theoretical mass.")
    val elbowCatalog get() = t("Каталожный отвод 45° 3D", "Catalog 45° 3D elbow")
    val elbowAnimationDescription get() = t(
        "Технический контур отвода с внутренней и наружной дугой, сварными торцами, осевой линией и размерами α, R, A, ØD и s.",
        "Technical elbow contour with inner/outer arcs, weld ends, centerline and α, R, A, ØD and s dimensions.",
    )
    val spoolCut get() = t("Длина заготовки", "Spool cut length")
    val overallLength get() = t("Общая длина, mm", "Overall length, mm")
    val takeoutA get() = t("Монтажный размер A, mm", "Take-out A, mm")
    val takeoutB get() = t("Монтажный размер B, mm", "Take-out B, mm")
    val weldGapEach get() = t("Сварочный зазор на шов, mm", "Weld gap each, mm")
    val calculate get() = t("Рассчитать", "Calculate")
    val cutLength get() = t("Отрезная длина", "Cut length")
    val twoElbowOffset get() = t("Отступ из двух отводов", "Offset with two elbows")
    val offset get() = t("Смещение, mm", "Offset, mm")
    val targetHeight get() = t("Требуемая высота H, mm", "Required height H, mm")
    val angle get() = t("Угол, градусы", "Angle, degrees")
    val elbowTakeout get() = t("Монтажный размер отвода, mm", "Elbow take-out, mm")
    val insertQuantity get() = t("Количество одинаковых вставок", "Number of identical inserts")
    val stockLength get() = t("Длина исходного хлыста", "Source stock length")
    val sawKerf get() = t("Ширина реза, mm", "Saw kerf, mm")
    val calculateInsert get() = t("Рассчитать вставку и раскрой", "Calculate insert and cutting plan")
    val insertCutPlan get() = t("Вставка и раскрой трубы", "Pipe insert and cutting plan")
    val insertCutLength get() = t("Длина вставки C для резки", "Insert cut length C")
    val cutPipeLabel get() = t("ОТРЕЗАТЬ ТРУБУ", "CUT PIPE")
    val betweenCutMarks get() = t("между метками реза 2–3", "between cut marks 2–3")
    val centerToCenter get() = t("между центрами", "center to center")
    val faceToFace get() = t("Между сварными торцами F", "Between weld faces F")
    val face1Mark get() = t("Т1", "F1")
    val face2Mark get() = t("Т2", "F2")
    val offsetPointLegend get() = t(
        "1 — вход отвода 1; Т1 — его сварной торец; 2–3 — труба C для резки; Т2 — сварной торец отвода 2; 4 — конец отвода 2.",
        "1 — elbow 1 inlet; F1 — its weld face; 2–3 — pipe C to cut; F2 — elbow 2 weld face; 4 — elbow 2 outlet.",
    )
    val pipeSelection get() = t("Подобранная труба", "Selected pipe")
    val massEach get() = t("Масса одной вставки", "Mass per insert")
    val totalNetLength get() = t("Чистая длина трубы", "Net pipe length")
    val piecesPerStock get() = t("Вставок из одного хлыста", "Inserts per stock")
    val stockBars get() = t("Требуется хлыстов", "Stock bars required")
    val estimatedKerf get() = t("Потери на рез", "Estimated kerf loss")
    val estimatedOffcut get() = t("Расчётный остаток", "Estimated offcut")
    val offsetDiagramDescription get() = t(
        "Размерная схема пары отводов: L — между центрами, F — между сварными торцами, C — фактическая длина трубы между метками реза 2–3.",
        "Dimensioned two-elbow diagram: L is center to center, F is weld-face to weld-face and C is the actual pipe length between cut marks 2–3.",
    )
    val offsetFormulaWarning get() = t(
        "Формула C = H / sin(α) − 2A − 2g. Раскрой предполагает один рез на вставку; перед резкой проверьте фактические монтажные размеры обоих отводов и технологию сварки.",
        "Formula C = H / sin(α) − 2A − 2g. The stock plan assumes one cut per insert; verify both actual elbow take-outs and the welding procedure before cutting.",
    )
    val centerTravel get() = t("Между центрами отводов L", "Elbow center travel L")
    val advance get() = t("Продвижение", "Advance")
    val straightBetween get() = t("Прямая между отводами", "Straight between fittings")
    val trueLengthAndMass get() = t("3D-длина и масса", "3D length and mass")
    val calculateTrueLength get() = t("Рассчитать 3D-длину", "Calculate 3D length")
    val trueLength get() = t("Истинная длина", "True length")
    val lengthM get() = t("Длина, m", "Length, m")
    val calculateMass get() = t("Рассчитать массу", "Calculate mass")
    val theoreticalMass get() = t("Теоретическая масса", "Theoretical mass")
    val takeoutWarning get() = t("Монтажные размеры берите из лицензированного стандарта или каталога фактического изделия.", "Take-outs must come from a licensed standard or the datasheet of the actual fitting.")
    val catalogShort get() = t("Каталог", "Catalog")
    val flangeLengthHint get() = t("L — полный осевой размер фланца типа 11: от уплотнительной поверхности до конца приварной шейки. Прочерк — размер отсутствует в каталоге.", "L is the full axial length of a type 11 flange, from the sealing face to the weld end. A dash means no catalog dimension is available.")
    val catalogTitle get() = t("Таблицы сварных трубных элементов", "Welded pipe-element tables")
    val catalogBody get() = t(
        "Выборочные открытые ряды DN для труб и EN 10253-4/A, а также присоединительные размеры фланцев PN 6–40 по DIN EN 1092-1.",
        "Selected open DN series for pipes and EN 10253-4/A fittings, plus PN 6–40 flange connecting dimensions according to DIN EN 1092-1.",
    )
    val source get() = t("Источник", "Source")
    val flangeAnimationDescription get() = t(
        "Технический контур фланца: точные D, болтовой круг k, число и диаметр отверстий d₂. Боковой профиль показан схематически.",
        "Technical flange contour: exact D, bolt circle k, hole count and d₂. The side profile is schematic.",
    )
    val frontView get() = t("вид спереди", "front view")
    val profileByType get() = t("профиль — по типу", "profile — by flange type")
    fun catalogSection(section: CatalogSection) = when (section) {
        CatalogSection.PIPES -> t("Трубы", "Pipes")
        CatalogSection.ELBOWS -> t("Отводы", "Elbows")
        CatalogSection.TEES -> t("Тройники", "Tees")
        CatalogSection.REDUCERS -> t("Переходы", "Reducers")
        CatalogSection.FLANGES -> t("Фланцы", "Flanges")
    }
    val expansionTitle get() = t("Расширительный бак", "Expansion vessel")
    val expansionBody get() = t("Предварительный подбор для закрытой системы отопления.", "Preliminary sizing for a closed heating system.")
    val systemVolume get() = t("Объём системы, l", "System volume, l")
    val densityMinimum get() = t("Плотность при Tmin, kg/m³", "Density at Tmin, kg/m³")
    val densityMaximum get() = t("Плотность при Tmax, kg/m³", "Density at Tmax, kg/m³")
    val reserveVolume get() = t("Резерв, l", "Reserve volume, l")
    val precharge get() = t("Предварительное давление, bar(g)", "Pre-charge pressure, bar(g)")
    val finalPressure get() = t("Конечное давление, bar(g)", "Final pressure, bar(g)")
    val safetyValve get() = t("Клапан безопасности, bar(g)", "Safety valve, bar(g)")
    val calculateVessel get() = t("Рассчитать бак", "Calculate vessel")
    val expansionVolume get() = t("Объём расширения", "Expansion volume")
    val acceptanceVolume get() = t("Нужный принимаемый объём", "Required acceptance volume")
    val minimumNominalVolume get() = t("Минимальный номинальный объём", "Minimum nominal volume")
    val expansionWarning get() = t("Результат предварительный: нужна проверка по лицензированным EN 12828 и SIA 384/1.", "This is a preliminary result; verify against licensed EN 12828 and SIA 384/1.")
    val gasTitle get() = t("Газовые установки — Швейцария", "Gas installations — Switzerland")
    val gasBody get() = t("Модуль не выдаёт расчёты до лицензирования и экспертной приёмки.", "The module does not produce results until licensing and expert acceptance are complete.")
    val locked get() = t("Расчёт заблокирован", "Calculation locked")
    val gasLicense get() = t("Таблицы и алгоритмы SVGW нельзя переносить в сторонний IT-инструмент без отдельного разрешения.", "SVGW tables and algorithms require separate permission before implementation in a third-party IT tool.")
    fun invalidInput(message: String?) = t("Проверьте введённые данные", "Check the entered values") + technicalMessage(language, message)?.let { ": $it" }.orEmpty()
    fun warning(english: String) = when (english) {
        "Transition flow regime: friction has increased uncertainty." -> t("Переходный режим: коэффициент трения имеет повышенную неопределённость.", english)
        "Velocity exceeds 2 m/s; verify noise, erosion and project limits." -> t("Скорость выше 2 m/s: проверьте шум, эрозию и проектные ограничения.", english)
        "Fluid properties are advisory and require project-specific verification." -> t("Свойства теплоносителя имеют справочный статус и требуют проектной проверки.", english)
        "Preliminary result: verify against the licensed EN 12828 and SIA 384/1 editions." -> t("Проверьте результат по лицензированным EN 12828 и SIA 384/1.", english)
        "Select the next suitable vessel and verify its pressure/temperature limits separately." -> t("Выберите следующий подходящий бак и отдельно проверьте давление/температуру.", english)
        else -> english
    }
}
