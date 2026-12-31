package com.planruler.feature.workspace

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.planruler.designsystem.component.PipeLibraryScreen
import com.planruler.designsystem.component.PipeSizeCopy
import com.planruler.model.SwissPipeLibrary
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.Saver
import kotlinx.serialization.json.Json
import com.planruler.model.IsoGridStyle
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Switch
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.planruler.designsystem.component.PlanRulerIconButton
import com.planruler.designsystem.component.SheetHeader
import com.planruler.designsystem.component.ToolButton
import com.planruler.designsystem.icon.PlanRulerIcons
import com.planruler.designsystem.localization.measured
import com.planruler.designsystem.theme.Space
import com.planruler.isometric.IsoAxis
import com.planruler.isometric.IsometricEngine
import com.planruler.isometric.IsoGrid
import com.planruler.isometric.IsoHit
import com.planruler.isometric.IsoHitTester
import com.planruler.isometric.IsoNetwork
import com.planruler.isometric.IsoNodeDrag
import com.planruler.isometric.IsoProjection
import com.planruler.isometric.IsoRunPlanner
import com.planruler.isometric.IsoSelection
import com.planruler.isometric.IsoTakeoff
import com.planruler.isometric.P2
import com.planruler.isometric.RunPlan
import com.planruler.isometric.RunDirection
import com.planruler.isometric.RunPlanOptions
import com.planruler.isometric.RunStart
import com.planruler.isometric.Vec3
import com.planruler.isometric.toVec
import com.planruler.model.AppLanguage
import com.planruler.model.AppSettings
import com.planruler.model.IsoComponentId
import com.planruler.model.IsoComponentKind
import com.planruler.model.IsoNodeId
import com.planruler.model.IsoPipeId
import com.planruler.model.IsoOffsetRequest
import com.planruler.pipecalculator.ELBOW_45_3D_CATALOG
import com.planruler.model.IsoPipe
import com.planruler.model.IsoPipeSpec
import com.planruler.model.IsoPipeSystem
import com.planruler.model.IsoProjectionStyle
import com.planruler.model.IsometricSheet
import com.planruler.model.ViewportState
import kotlinx.coroutines.delay
import java.util.Locale

private enum class IsoTool { SELECT, PIPE, VALVE }

/** What the user picked on the sheet. */
private sealed interface IsoPick {
    data class Pipe(val id: IsoPipeId) : IsoPick
    data class Node(val id: IsoNodeId) : IsoPick
    data class Component(val id: IsoComponentId) : IsoPick
}

/** Where the next run of the chain starts. */
private data class ChainHead(val start: RunStart, val position: Vec3)

private val PipeSpecSaver = Saver<IsoPipeSpec, String>(
    save = { Json.encodeToString(IsoPipeSpec.serializer(), it) },
    restore = { Json.decodeFromString(IsoPipeSpec.serializer(), it) },
)

private val PickSaver = listSaver<IsoPick?, String>(
    save = { pick ->
        when (pick) {
            is IsoPick.Node -> listOf("node", pick.id.value)
            is IsoPick.Pipe -> listOf("pipe", pick.id.value)
            is IsoPick.Component -> listOf("component", pick.id.value)
            null -> emptyList()
        }
    },
    restore = {
        when (it.firstOrNull()) {
            "node" -> IsoPick.Node(IsoNodeId(it[1]))
            "pipe" -> IsoPick.Pipe(IsoPipeId(it[1]))
            "component" -> IsoPick.Component(IsoComponentId(it[1]))
            else -> null
        }
    },
)

private val ChainHeadSaver = listSaver<ChainHead?, Any>(
    save = { head -> head?.let {
        val start = it.start
        listOf(if (start is RunStart.Node) "node" else if (start is RunStart.OnPipe) "pipe" else "point",
            when (start) { is RunStart.Node -> start.id.value; is RunStart.OnPipe -> start.pipeId.value; else -> "" },
            (start as? RunStart.OnPipe)?.distanceMm ?: 0.0, it.position.x, it.position.y, it.position.z)
    } ?: emptyList() },
    restore = { values -> if (values.isEmpty()) null else {
        val point = Vec3(values[3] as Double, values[4] as Double, values[5] as Double)
        ChainHead(when (values[0]) {
            "node" -> RunStart.Node(IsoNodeId(values[1] as String))
            "pipe" -> RunStart.OnPipe(IsoPipeId(values[1] as String), values[2] as Double)
            else -> RunStart.Point(point)
        }, point)
    } },
)

private val PIPE_SIZES = listOf(15, 20, 25, 32, 40, 50, 65, 80, 100, 110, 160)
private val INLINE_KINDS = listOf(
    IsoComponentKind.BALL_VALVE,
    IsoComponentKind.GATE_VALVE,
    IsoComponentKind.CHECK_VALVE,
    IsoComponentKind.BALANCING_VALVE,
    IsoComponentKind.STRAINER,
    IsoComponentKind.PUMP,
    IsoComponentKind.METER,
)
private val TERMINAL_KINDS = listOf(
    IsoComponentKind.RADIATOR,
    IsoComponentKind.FIXTURE,
    IsoComponentKind.AIR_VENT,
    IsoComponentKind.DRAIN,
    IsoComponentKind.PLUG,
)
private const val VIEWPORT_SETTLE_MS = 300L

/**
 * Pipe isometric editor: an isometric (or frontal) grid, runs drawn along the axes with
 * snapped lengths, typed true lengths, valves and devices, and a live bill of materials.
 * Everything is stored with the project; the plan workspace stays underneath.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IsometricEditorScreen(
    viewModel: WorkspaceViewModel,
    initialOffset: IsoOffsetRequest?,
    onOffsetHandled: () -> Unit,
    settings: AppSettings,
    snackbar: SnackbarHostState,
    onClose: () -> Unit,
    onExport: (IsometricExportFormat) -> Unit,
) {
    val text = remember(settings.language) { Wt(settings.language) }
    val words = remember(settings.language) { IsoWorkbenchText(settings.language) }
    val sizeText = remember(settings.language) { PipeSizeCopy(settings.language) }
    val cutText = remember(settings.language) { IsoCutText(settings.language) }
    val labeler = remember(settings.language) { IsometricLabeler(settings.language) }
    val state by viewModel.isometric.state.collectAsState()
    val sheets by viewModel.isometric.sheets.collectAsState()
    val sheet = state.sheet
    val projection = IsoProjection.of(sheet.projection)
    val density = LocalDensity.current
    val view = LocalView.current
    val focus = LocalFocusManager.current
    var editingLength by remember { mutableStateOf(false) }

    var tool by rememberSaveable(sheet.id.value) { mutableStateOf(if (sheet.pipes.isEmpty()) IsoTool.PIPE else IsoTool.SELECT) }
    var spec by rememberSaveable(sheet.id.value, stateSaver = PipeSpecSaver) {
        val requested = SwissPipeLibrary.entry(initialOffset?.pipeKey)?.let { SwissPipeLibrary.spec(it, IsoPipeSystem.OTHER) }
            ?: initialOffset?.let { request ->
            val elbow = ELBOW_45_3D_CATALOG.firstOrNull { it.dn == request.weldedDn }
            IsoPipeSpec(nominalDiameter = request.weldedDn, libraryFamilyId = elbow?.let { "steel" },
                outsideDiameterMm = elbow?.outsideDiameterMm)
        }
        mutableStateOf(sheet.pipes.lastOrNull()?.spec ?: requested ?: IsoPipeSpec(IsoPipeSystem.HEATING_SUPPLY, 20))
    }
    var componentKind by remember { mutableStateOf(IsoComponentKind.BALL_VALVE) }
    var allowOffsets by rememberSaveable(sheet.id.value) { mutableStateOf(false) }
    var panOnly by rememberSaveable(sheet.id.value) { mutableStateOf(false) }
    var showNext by rememberSaveable(sheet.id.value) { mutableStateOf(false) }
    var connectExisting by rememberSaveable(sheet.id.value) { mutableStateOf(true) }
    var placingNewRun by rememberSaveable(sheet.id.value) { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var viewport by remember(sheet.id) { mutableStateOf(sheet.viewport ?: ViewportState(0.1, 0.0, 0.0)) }
    var fitted by remember(sheet.id) { mutableStateOf(sheet.viewport != null) }
    var pick by rememberSaveable(sheet.id.value, stateSaver = PickSaver) { mutableStateOf<IsoPick?>(null) }
    var branchAnchor by rememberSaveable(sheet.id.value, stateSaver = ChainHeadSaver) { mutableStateOf<ChainHead?>(null) }
    var selectedStart by rememberSaveable(sheet.id.value) { mutableStateOf(false) }
    var head by rememberSaveable(sheet.id.value, stateSaver = ChainHeadSaver) { mutableStateOf<ChainHead?>(null) }
    var dragOrigin by remember(sheet.id) { mutableStateOf<ChainHead?>(null) }
    var dragGrip by remember(sheet.id) { mutableStateOf(P2.ZERO) }
    var preview by remember(sheet.id) { mutableStateOf<RunPlan?>(null) }
    var nodeDrag by remember(sheet.id) { mutableStateOf<IsoNodeDrag?>(null) }
    var nodeTarget by remember(sheet.id) { mutableStateOf<Vec3?>(null) }
    var menu by remember { mutableStateOf(false) }
    var lengthEdit by rememberSaveable(sheet.id.value) { mutableStateOf<String?>(null) }
    var gridEdit by remember { mutableStateOf(false) }
    var renameEdit by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showBom by remember { mutableStateOf(false) }
    var showSheets by remember { mutableStateOf(false) }
    var showOffset by rememberSaveable(sheet.id.value) { mutableStateOf(initialOffset != null && sheet.pipes.isEmpty()) }
    var showSpec by remember { mutableStateOf(false) }
    var showLibrary by remember { mutableStateOf(false) }
    var showGrid by remember { mutableStateOf(false) }
    var showComponents by remember { mutableStateOf(false) }
    var showSelection by remember { mutableStateOf(false) }
    var cutEnd by rememberSaveable(sheet.id.value) { mutableStateOf<String?>(null) }
    var typedLength by rememberSaveable(sheet.id.value) { mutableStateOf("1000") }
    var typedAxis by rememberSaveable(sheet.id.value) { mutableStateOf(IsoAxis.EAST) }

    fun finishRun() {
        head = null
        pick = null
        branchAnchor = null
        preview = null
        showNext = false
        panOnly = false
        placingNewRun = false
        tool = IsoTool.SELECT
    }

    fun haptic() {
        if (settings.haptics) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    BackHandler {
        when {
            showLibrary -> showLibrary = false
            editingLength -> focus.clearFocus()
            panOnly -> panOnly = false
            tool == IsoTool.PIPE && (head != null || placingNewRun) -> finishRun()
            pick != null -> pick = null
            else -> onClose()
        }
    }
    LaunchedEffect(sheet.id, canvasSize) {
        if (!fitted && canvasSize.width > 0) {
            viewport = isoFitViewport(sheet, canvasSize)
            fitted = true
        }
    }
    LaunchedEffect(viewport) {
        delay(VIEWPORT_SETTLE_MS)
        if (fitted) viewModel.updateIsometricViewport(viewport)
    }

    val zoom = viewport.zoom.coerceIn(ISO_MIN_ZOOM, ISO_MAX_ZOOM)
    // The visible paper can be coarser than the requested millimetre increment.
    val grid = IsoGrid.spec(sheet.gridStepMm, zoom, with(density) { 8.dp.toPx().toDouble() })
    // Coarsen only the printed lines at low zoom. Never coarsen the actual snap increment.
    val gridStep = sheet.gridStepMm
    val toleranceMm = with(density) { 22.dp.toPx() } / zoom
    val network = remember(sheet) { IsoNetwork(sheet) }
    val bom = remember(sheet) { IsoTakeoff.of(sheet) }

    fun position(id: IsoNodeId): Vec3? = network.position(id)

    /** Start of a run under the finger: a joint, a point on a run, or a grid node on paper. */
    fun startAt(point: P2, joinExisting: Boolean = connectExisting && !placingNewRun): ChainHead? {
        if (!joinExisting) return IsoGrid.modelPointOnBase(projection, point, gridStep, sheet.workingLevelMm)
            ?.let { ChainHead(RunStart.Point(it), it) }
        return when (val hit = IsoHitTester.hit(sheet, point, toleranceMm)) {
            is IsoHit.Node -> position(hit.id)?.let { ChainHead(RunStart.Node(hit.id), it) }
            is IsoHit.Pipe -> {
                val pipe = network.pipesById[hit.id]
                val a = pipe?.let { position(it.from) }
                val b = pipe?.let { position(it.to) }
                if (pipe == null || a == null || b == null) {
                    null
                } else {
                    val length = a.distanceTo(b)
                    val along = (Math.round(hit.distanceAlongMm / gridStep) * gridStep).coerceIn(0.0, length)
                    ChainHead(RunStart.OnPipe(hit.id, along), a + (b - a) / length * along)
                }
            }
            is IsoHit.Component -> null
            null -> IsoGrid.modelPointOnBase(projection, point, gridStep, sheet.workingLevelMm)
                ?.let { ChainHead(RunStart.Point(it), it) }
        }
    }

    fun planTo(from: Vec3, point: P2, previousAxis: IsoAxis? = null): RunPlan? = IsoRunPlanner.plan(
        sheet,
        projection,
        from,
        point,
        RunPlanOptions(
            lengthStepMm = gridStep, allowOffsets = allowOffsets,
            joinToleranceMm = if (connectExisting) toleranceMm else 0.0,
            previousAxis = previousAxis,
        ),
    )

    fun addRun(from: ChainHead, delta: Vec3, typed: Boolean = false) {
        val added = viewModel.isoEdit { addRun(from.start, delta, spec, connectExisting, separateStart = placingNewRun) } ?: return
        val end = viewModel.isometric.engine.sheet.nodes.firstOrNull { it.id == added.endNodeId } ?: return
        head = ChainHead(RunStart.Node(added.endNodeId), end.position.toVec())
        if (!typed) typedLength = labeler.editableLength(from.position.distanceTo(end.position.toVec()))
        pick = null
        showNext = false
        IsoAxis.of(delta)?.let { typedAxis = it }
        placingNewRun = false
        haptic()
    }

    fun currentOrigin(): ChainHead = head ?: (pick as? IsoPick.Node)?.id?.let { id ->
        position(id)?.let { ChainHead(RunStart.Node(id), it) }
    } ?: (pick as? IsoPick.Pipe)?.id?.let { network.pipesById[it] }?.let { if (selectedStart) it.from else it.to }?.let { id ->
        position(id)?.let { ChainHead(RunStart.Node(id), it) }
    } ?: sheet.pipes.lastOrNull()?.takeUnless { placingNewRun }?.to?.let { id ->
        position(id)?.let { ChainHead(RunStart.Node(id), it) }
    } ?: Vec3(0.0, 0.0, sheet.workingLevelMm).let { ChainHead(RunStart.Point(it), it) }

    fun pickAt(point: P2): IsoPick? = when (val hit = IsoHitTester.hit(sheet, point, toleranceMm)) {
        // Open ends are part of the pipe; selecting one must not hide pipe editing actions.
        is IsoHit.Node -> network.incident[hit.id]?.singleOrNull()?.let { IsoPick.Pipe(it.id) } ?: IsoPick.Node(hit.id)
        is IsoHit.Pipe -> IsoPick.Pipe(hit.id)
        is IsoHit.Component -> IsoPick.Component(hit.id)
        null -> null
    }

    fun newRun() {
        focus.clearFocus()
        panOnly = false; showNext = false; branchAnchor = null
        dragOrigin = null; nodeDrag = null; nodeTarget = null
        head = null; pick = null; preview = null; tool = IsoTool.PIPE; placingNewRun = true
    }

    fun outward(pipe: IsoPipe, start: Boolean): IsoAxis {
        val a = position(pipe.from) ?: return typedAxis
        val b = position(pipe.to) ?: return typedAxis
        val delta = if (start) a - b else b - a
        return IsoAxis.of(delta) ?: IsoAxis.entries.maxBy { it.unit.dot(delta) }
    }

    fun selectAt(point: P2) {
        val selection = pickAt(point)
        finishRun()
        pick = selection
        branchAnchor = if (selection is IsoPick.Pipe) startAt(point, true) else null
        val pipe = (selection as? IsoPick.Pipe)?.let { network.pipesById[it.id] } ?: return
        val a = position(pipe.from) ?: return
        val b = position(pipe.to) ?: return
        selectedStart = projection.project(a).distanceTo(point) + 1e-6 < projection.project(b).distanceTo(point)
        spec = pipe.spec
        typedAxis = outward(pipe, selectedStart)
        haptic()
    }

    fun continueFrom(pipe: IsoPipe, start: Boolean) {
        val id = if (start) pipe.from else pipe.to
        val origin = position(id) ?: return
        finishRun()
        spec = pipe.spec
        typedAxis = outward(pipe, start)
        head = ChainHead(RunStart.Node(id), origin)
        tool = IsoTool.PIPE
        showSelection = false
        showNext = true
    }

    fun branchFrom(pipe: IsoPipe, anchor: ChainHead) {
        finishRun()
        head = anchor
        spec = pipe.spec
        connectExisting = true
        typedAxis = if (outward(pipe, false).vertical) IsoAxis.EAST else IsoAxis.UP
        tool = IsoTool.PIPE
        showNext = true
        showSelection = false
    }

    val selected = (pick as? IsoPick.Pipe)?.let { network.pipesById[it.id] }
    val activeNode = (pick as? IsoPick.Node)?.id ?: (head?.start as? RunStart.Node)?.id
    val cutPipe = selected ?: activeNode?.let { network.incident[it]?.lastOrNull() }
    val canStart = !placingNewRun || head != null
    val typedPreview = if (tool == IsoTool.PIPE && canStart && showNext && !panOnly && dragOrigin == null) {
        isometricTypedLength(typedLength)?.let { length ->
            val origin = currentOrigin().position
            val axis = typedAxis.unit
            RunPlan(origin, RunDirection(axis, typedAxis, projection.project(axis)), length, origin + axis * length)
        }
    } else null

    // The input preview follows the real scale. Fit only when editing would put it off paper.
    LaunchedEffect(typedPreview, canvasSize) {
        val plan = typedPreview ?: return@LaunchedEffect
        if (canvasSize.width == 0 || canvasSize.height == 0) return@LaunchedEffect
        viewport = isoRevealRun(plan, projection, canvasSize, viewport)
    }

    fun deleteSelection() {
        when (val current = pick) {
            is IsoPick.Pipe -> viewModel.isoEdit { deletePipe(current.id) }
            is IsoPick.Node -> viewModel.isoEdit { deleteNode(current.id) }
            is IsoPick.Component -> viewModel.isoEdit { removeComponent(current.id) }
            null -> return
        }
        pick = null; head = null; showSelection = false; tool = IsoTool.SELECT
        haptic()
    }

    fun placeComponent(point: P2) {
        when (val hit = IsoHitTester.hit(sheet, point, toleranceMm)) {
            is IsoHit.Pipe -> {
                val pipe = network.pipesById[hit.id] ?: return
                val length = network.length(pipe).coerceAtLeast(1.0)
                if (componentKind in INLINE_KINDS) {
                    viewModel.isoEdit { addComponent(componentKind, hit.id, hit.distanceAlongMm / length) }
                } else {
                    // A device goes on the run end nearest to the finger.
                    val node = if (hit.distanceAlongMm < length / 2) pipe.from else pipe.to
                    viewModel.isoEdit { addComponentAtNode(componentKind, node) }
                }
                haptic()
            }
            is IsoHit.Node -> {
                if (componentKind in TERMINAL_KINDS) {
                    viewModel.isoEdit { addComponentAtNode(componentKind, hit.id) }
                    haptic()
                }
            }
            is IsoHit.Component -> pick = IsoPick.Component(hit.id)
            null -> Unit
        }
    }

    val selection = when (val current = pick) {
        is IsoPick.Pipe -> IsoSelection(pipeIds = setOf(current.id))
        is IsoPick.Node -> IsoSelection(nodeIds = setOf(current.id))
        is IsoPick.Component -> IsoSelection(componentIds = setOf(current.id))
        null -> IsoSelection()
    }

    if (showLibrary) {
        Surface(Modifier.fillMaxSize()) {
            PipeLibraryScreen(settings.language, Modifier.statusBarsPadding().navigationBarsPadding(), current = spec,
                onSelect = { chosen ->
                    spec = chosen
                    (pick as? IsoPick.Pipe)?.takeIf { tool == IsoTool.SELECT }?.let { selected -> viewModel.isoEdit { setPipeSpec(listOf(selected.id), chosen) } }
                    showLibrary = false
                }, onClose = { showLibrary = false }, onStandardDimensions = { showLibrary = false; showSpec = true })
        }
        return
    }

    cutEnd?.let { end ->
        if (cutPipe != null) IsoCutPanel(settings.language, network, cutPipe, end,
            onSet = { node, plan ->
                if (viewModel.isoEdit { setFitting(node, plan) } != null) {
                    if (plan?.pipeChanges?.containsKey(cutPipe.id) == true) {
                        spec = viewModel.isometric.engine.sheet.pipes.first { it.id == cutPipe.id }.spec
                    }
                    cutEnd = null
                    haptic()
                }
            },
            onPipe = {
                cutEnd = null
                finishRun()
                pick = IsoPick.Pipe(cutPipe.id)
                spec = cutPipe.spec
                showLibrary = true
            },
            onWholeLine = { if (viewModel.isoEdit { applyProductToLine(cutPipe.id) } != null) haptic() },
            onWeldGap = { mm -> viewModel.isoEdit { setWeldGap(mm) } },
            onClose = { cutEnd = null })
    }

    // Compact the dock as soon as length entry starts, including hardware keyboards
    // and hosts that resize the window without reporting Compose IME insets.
    val keyboardVisible = editingLength || WindowInsets.ime.getBottom(density) > 0
    Box(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Space.x1),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlanRulerIconButton(PlanRulerIcons.Back, text.back, onClose)
                    Column(
                        Modifier
                            .weight(1f)
                            .clickable { showSheets = true }
                            .padding(horizontal = Space.x2, vertical = Space.x1),
                    ) {
                        Text(text.isometric, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    }
                    PlanRulerIconButton(
                        PlanRulerIcons.Undo,
                        text.undo,
                        { viewModel.isoEdit { undo() }; finishRun() },
                        enabled = state.canUndo,
                    )
                    PlanRulerIconButton(
                        PlanRulerIcons.Redo,
                        text.redo,
                        { viewModel.isoEdit { redo() }; finishRun() },
                        enabled = state.canRedo,
                    )
                    PlanRulerIconButton(PlanRulerIcons.Target, text.isoFit, {
                        focus.clearFocus()
                        showNext = false
                        viewport = isoFitViewport(sheet, canvasSize)
                    }, Modifier.testTag("iso-fit"))
                    Box {
                        PlanRulerIconButton(PlanRulerIcons.More, text.more, { menu = true })

                    }
                }
            }

            HorizontalDivider()
            if (!keyboardVisible) Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton({ showLibrary = true }, Modifier.weight(1f).testTag("iso-pipe-settings"),
                    shape = androidx.compose.ui.graphics.RectangleShape, // a rounded one clips the first letters
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)) {
                    val family = SwissPipeLibrary.family(spec.libraryFamilyId)
                    val sizeLabel = spec.outsideDiameterMm?.let { "Ø${sizeText.number(it)}" } ?: "DN ${spec.nominalDiameter ?: "—"}"
                    // Name above size: side by side the name was cut to "Nussb…" on a phone.
                    Column(Modifier.weight(1f)) {
                        Text(family?.let { sizeText.family(it.id) } ?: text.isoSystemName(spec.system),
                            style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("$sizeLabel ⌄", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
                PlanRulerIconButton(PlanRulerIcons.Grid, words.grid + " · " + words.grid(sheet.gridStyle),
                    { showGrid = true }, Modifier.testTag("iso-grid-settings"))
                FilterChip(
                    selected = placingNewRun && !panOnly, onClick = { newRun() },
                    label = { Text("+ " + words.newPipe, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                    modifier = Modifier.testTag("iso-new-run").padding(end = 6.dp),
                )
                FilterChip(
                    selected = panOnly, onClick = {
                        focus.clearFocus()
                        showNext = false
                        panOnly = !panOnly
                    },
                    leadingIcon = { Icon(PlanRulerIcons.Hand, null, Modifier.width(18.dp)) },
                    label = { Text(words.move, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                    modifier = Modifier.testTag("iso-pan").semantics { contentDescription = words.pan },
                )
            }
            HorizontalDivider()
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val landscape = maxWidth >= 480.dp && maxWidth > maxHeight
                val controlsWidth = minOf(280.dp, maxWidth * .48f)
                val drawing: @Composable (Modifier) -> Unit = { area ->
                    Box(area) {
                        IsometricCanvas(
                            sheet = sheet,
                            grid = grid,
                            panOnly = panOnly,
                            showAxes = tool == IsoTool.PIPE && !allowOffsets,
                            viewport = viewport,
                            selection = selection,
                            preview = preview ?: typedPreview,
                            selectedStart = if (selected != null) selectedStart else null,
                            cutPipeId = cutPipe?.id,
                            onDimension = if (tool == IsoTool.SELECT && !panOnly) { id ->
                                network.pipesById[id]?.let { pipe ->
                                    finishRun()
                                    pick = IsoPick.Pipe(id)
                                    selectedStart = false
                                    spec = pipe.spec
                                    typedAxis = outward(pipe, false)
                                    lengthEdit = id.value
                                }
                            } else null,
                            branchPosition = branchAnchor?.takeIf { it.start is RunStart.OnPipe && selected != null }?.position,
                            chainStart = if (tool == IsoTool.PIPE) (dragOrigin ?: head)?.position else null,
                            labeler = labeler,
                            description = text.isometric,
                            onSize = { next ->
                                // Changing between the drawing dock and selection actions must not
                                // make the pipe jump away from the finger.
                                if (canvasSize.width == next.width && canvasSize.height > 0) {
                                    viewport = viewport.copy(centerY = viewport.centerY + (next.height - canvasSize.height) / (2 * zoom))
                                }
                                canvasSize = next
                            },
                            onViewport = { viewport = it },
                            onNavigationEnd = { view ->
                                if (fitted && view != sheet.viewport) viewModel.updateIsometricViewport(view)
                            },
                            canLongPress = { point ->
                                val green = head?.let { projection.project(it.position) }
                                !placingNewRun && (green == null || green.distanceTo(point) > toleranceMm) &&
                                    pickAt(point) != null
                            },
                            onTap = { point, double ->
                                focus.clearFocus()
                                if (!panOnly) when (tool) {
                                    IsoTool.SELECT -> selectAt(point)
                                    IsoTool.VALVE -> placeComponent(point)
                                    IsoTool.PIPE -> {
                                        val from = head
                                        val touched = pickAt(point)
                                        val plan = from?.let { planTo(it.position, point) }
                                        when {
                                            from == null && (placingNewRun || touched == null) -> {
                                                startAt(point)?.let { head = it; showNext = false; haptic() }
                                            }
                                            double && from != null && projection.project(from.position).distanceTo(point) <= toleranceMm -> finishRun()
                                            from != null && plan != null && (plan.joinNodeId != null || plan.joinPipeId != null) ->
                                                addRun(from, plan.delta)
                                            touched != null -> selectAt(point)
                                            from != null && plan != null -> addRun(from, plan.delta)
                                        }
                                    }
                                }
                            },
                            onLongPress = { point ->
                                if (!panOnly && pickAt(point) != null) {
                                    selectAt(point)
                                    showSelection = pick is IsoPick.Pipe
                                }
                            },
                            onDragStart = { point ->
                                if (panOnly) false else if (tool == IsoTool.SELECT) {
                                    val node = (IsoHitTester.hit(sheet, point, toleranceMm) as? IsoHit.Node)?.id
                                    nodeDrag = node?.let { id -> position(id)?.let { IsoNodeDrag(id, it, point) } }
                                    nodeTarget = nodeDrag?.origin
                                    if (node != null) pick = IsoPick.Node(node)
                                    nodeDrag != null
                                } else if (tool != IsoTool.PIPE) {
                                    false
                                } else {
                                    val current = head
                                    val origin = when {
                                        current == null -> startAt(point)
                                        projection.project(current.position).distanceTo(point) <= toleranceMm -> current
                                        else -> null // Dragging the paper must not create a disconnected run.
                                    }
                                    dragOrigin = origin
                                    dragGrip = origin?.let { projection.project(it.position) - point } ?: P2.ZERO
                                    if (origin != null) showNext = false
                                    preview = null
                                    origin != null
                                }
                            },
                            onDrag = { point ->
                                nodeDrag?.let { nodeTarget = it.target(point, projection, gridStep) }
                                dragOrigin?.let { origin ->
                                    preview = planTo(origin.position, point + dragGrip, preview?.direction?.axis)
                                }
                            },
                            onDragEnd = {
                                val moving = nodeDrag
                                val target = nodeTarget
                                nodeDrag = null
                                nodeTarget = null
                                if (moving != null && target != null && target != moving.origin) {
                                    viewModel.isoEdit { stretchAtJoint(moving, target) }
                                }
                                val origin = dragOrigin
                                val plan = preview
                                dragOrigin = null
                                preview = null
                                if (origin != null && plan != null) addRun(origin, plan.delta)
                            },
                            onDragCancel = {
                                nodeDrag = null
                                nodeTarget = null
                                dragOrigin = null
                                preview = null
                            },
                            movingSheet = nodeDrag?.let { moving -> nodeTarget?.let { moving.preview(sheet, it) } },
                        )

                        val pending = preview ?: typedPreview
                        val hint = when {
                            panOnly -> words.panHint
                            pending != null -> "${if (pending.joinNodeId != null || pending.joinPipeId != null) "✓ " else ""}${labeler.editableLength(pending.lengthMm)} ${sizeText.mm}"
                            cutPipe != null && head != null && sheet.pipes.size <= 1 &&
                                canvasSize.height >= with(density) { 300.dp.toPx() } -> words.continueHint
                            else -> null
                        }
                        if (hint != null && (!keyboardVisible || pending != null)) {
                            // Unlike a Material Surface, a drawing-only Box lets the canvas receive touches through the hint.
                            val shape = RoundedCornerShape(12.dp)
                            Box(Modifier.align(Alignment.BottomStart).padding(8.dp)
                                .background(Color(0xEFF3F8FF), shape).border(1.dp, Color(0xFFC3DBF9), shape)) {
                                Text(hint, Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    .then(if (pending != null) Modifier.testTag("iso-run-preview") else Modifier),
                                    color = Color(0xFF184E80), style = MaterialTheme.typography.labelMedium, maxLines = 2)
                            }
                        }
                    }
                }
                val controls: @Composable (Modifier) -> Unit = { area ->
                    Surface(modifier = area, color = MaterialTheme.colorScheme.surface) {
                        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
                            if (cutPipe != null && !keyboardVisible && tool != IsoTool.VALVE) {
                                IsoCutDock(settings.language, network, cutPipe) { cutEnd = it }
                            } else if (!keyboardVisible && tool == IsoTool.PIPE) {
                                // Keep the canvas and its touch coordinates stable as the first pipe is created.
                                Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.CenterStart) {
                                    Text(when {
                                        head != null -> words.continueHint
                                        placingNewRun -> words.startHint
                                        else -> words.drawHint
                                    }, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (tool == IsoTool.PIPE) {
                                if (!keyboardVisible) Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    FilterChip(!allowOffsets, { allowOffsets = false }, {
                                        Text(words.axes, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                    }, Modifier.testTag("iso-snap-axes"))
                                    FilterChip(allowOffsets, { allowOffsets = !allowOffsets }, { Text("45°") },
                                        Modifier.testTag("iso-snap-offsets").semantics { contentDescription = text.isoOffsets })
                                    IsoStepMenu(gridStep, words, sizeText, { viewModel.isoEdit { setGridStep(it) } },
                                        { gridEdit = true })
                                    FilterChip(!connectExisting, { connectExisting = !connectExisting },
                                        { Text((if (!connectExisting) "✓ " else "") + words.crossing,
                                            maxLines = 2, style = MaterialTheme.typography.labelMedium) },
                                        Modifier.weight(1f).testTag("iso-cross-no-join").semantics { contentDescription = words.crossNoJoin })
                                }
                                IsoDrawingDock(settings.language, projection, preview?.direction?.axis ?: typedAxis, { typedAxis = it; showNext = true; panOnly = false }, typedLength,
                                    { typedLength = it; showNext = true; panOnly = false },
                                    onAdd = {
                                        isometricTypedLength(typedLength)?.let { addRun(currentOrigin(), typedAxis.unit * it, typed = true) }
                                        head?.let { end ->
                                            val transform = isoTransform(canvasSize.width.toDouble(), canvasSize.height.toDouble(), viewport)
                                            val point = transform.toScreen(projection.project(end.position))
                                            val margin = with(density) { 64.dp.toPx() }
                                            if (point.x < margin || point.x > canvasSize.width - margin ||
                                                point.y < margin || point.y > canvasSize.height - margin) {
                                                viewport = isoFitViewport(viewModel.isometric.engine.sheet, canvasSize)
                                            }
                                        }
                                    },
                                    onFinish = { finishRun() }, hasHead = head != null,
                                    canAdd = canStart && !panOnly,
                                    onLengthFocus = { editingLength = it; if (it) { showNext = true; panOnly = false } })
                            } else {
                                val selectedPipe = selected
                                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (selectedPipe != null) {
                                        TextButton({ lengthEdit = selectedPipe.id.value }, Modifier.weight(1f).testTag("iso-edit-length"),
                                            contentPadding = PaddingValues(horizontal = 4.dp)) {
                                            Text("✎  ${labeler.editableLength(network.length(selectedPipe))} ${sizeText.mm}", maxLines = 1)
                                        }
                                        branchAnchor?.takeIf { (it.start as? RunStart.OnPipe)?.pipeId == selectedPipe.id }?.let { anchor ->
                                            TextButton({ branchFrom(selectedPipe, anchor) }, Modifier.testTag("iso-branch-direct"),
                                                contentPadding = PaddingValues(horizontal = 4.dp)) { Text(words.branch, maxLines = 1) }
                                        }
                                        PlanRulerIconButton(PlanRulerIcons.Delete, text.delete, { deleteSelection() })
                                        PlanRulerIconButton(PlanRulerIcons.More, words.selected, { showSelection = true })
                                    } else if (pick is IsoPick.Node) {
                                        TextButton({ head = currentOrigin(); pick = null; tool = IsoTool.PIPE }, Modifier.weight(1f)) { Text(text.isoContinue) }
                                        PlanRulerIconButton(PlanRulerIcons.Delete, text.delete, { deleteSelection() })
                                        PlanRulerIconButton(PlanRulerIcons.More, text.more, { showSelection = true })
                                    } else if (pick is IsoPick.Component) {
                                        TextButton({ showSelection = true }, Modifier.weight(1f)) { Text(text.isoValves) }
                                        PlanRulerIconButton(PlanRulerIcons.Delete, text.delete, { deleteSelection() })
                                    } else {
                                        Text(if (tool == IsoTool.VALVE) text.isoValveHint else words.selectHint,
                                            Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                if (selectedPipe != null) Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(true, false).forEach { start ->
                                        val end = if (start) "A" else "B"
                                        OutlinedButton({ continueFrom(selectedPipe, start) },
                                            Modifier.weight(1f).testTag(if (start) "iso-continue-from" else "iso-continue-to")
                                                .semantics { contentDescription = if (start) words.fromStart else words.fromEnd },
                                            contentPadding = PaddingValues(horizontal = 4.dp)) {
                                            Text("${words.continuePipe}  $end", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                            HorizontalDivider()
                            if (!keyboardVisible) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                                ToolButton(PlanRulerIcons.Polyline, text.isoPipe, tool == IsoTool.PIPE && !panOnly, {
                                    if (selected != null) continueFrom(selected, selectedStart)
                                    else {
                                        if (head == null && sheet.pipes.isNotEmpty() && !placingNewRun) head = currentOrigin()
                                        pick = null; panOnly = false; tool = IsoTool.PIPE
                                    }
                                }, Modifier.weight(1f))
                                ToolButton(PlanRulerIcons.Cursor, text.isoSelect, tool == IsoTool.SELECT, { finishRun() }, Modifier.weight(1f))
                                ToolButton(PlanRulerIcons.Angle, words.offset, false, { showOffset = true }, Modifier.weight(1f), enabled = canStart)
                                ToolButton(PlanRulerIcons.Valve, text.isoValves, tool == IsoTool.VALVE, { showComponents = true }, Modifier.weight(1f))
                                ToolButton(PlanRulerIcons.Schedule, words.parts, false, { showBom = true }, Modifier.weight(1f))
                            }
                        }
                    }
                }
                if (landscape) Row(Modifier.fillMaxSize()) {
                    drawing(Modifier.weight(1f).fillMaxHeight())
                    controls(Modifier.width(controlsWidth).fillMaxHeight().verticalScroll(rememberScrollState()))
                } else Column(Modifier.fillMaxSize()) {
                    drawing(Modifier.weight(1f).fillMaxWidth())
                    controls(Modifier.fillMaxWidth())
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp))

    }

    lengthEdit?.let { id -> network.pipesById[IsoPipeId(id)] }?.let { pipe ->
        var keepStart by rememberSaveable(pipe.id.value) { mutableStateOf(true) }
        val original = labeler.editableLength(network.length(pipe))
        IsoValueDialog(
            title = text.isoLengthMm,
            label = text.isoLengthMm,
            initial = original,
            numeric = true,
            text = text,
            options = {
                Text(words.fixedEnd, style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("A", "B").forEach { end ->
                        FilterChip(selected = keepStart == (end == "A"), onClick = { keepStart = end == "A" },
                            label = { Text(end) }, modifier = Modifier.weight(1f).testTag("iso-fixed-$end"))
                    }
                }
            },
            onDismiss = { lengthEdit = null },
            onApply = { value ->
                isometricTypedLength(value)?.let { mm ->
                    val anchor = if (keepStart) pipe.from else pipe.to
                    if (mm == isoDecimal(original) || viewModel.isoEdit { setPipeLength(pipe.id, mm, anchor) } != null) {
                        lengthEdit = null
                        branchAnchor = null
                    }
                }
            },
        )
    }
    if (gridEdit) {
        IsoValueDialog(
            title = text.isoGridStep,
            label = text.isoGridStep,
            initial = labeler.editableLength(sheet.gridStepMm),
            numeric = true,
            maxMm = IsometricEngine.MAX_GRID_MM,
            text = text,
            onDismiss = { gridEdit = false },
            onApply = { value ->
                value.replace(',', '.').toDoubleOrNull()?.let { mm ->
                    if (viewModel.isoEdit { setGridStep(mm) } != null) gridEdit = false
                }
            },
        )
    }
    if (renameEdit) {
        IsoValueDialog(
            title = text.isoRename,
            label = text.isoSheetName,
            initial = sheet.name,
            numeric = false,
            text = text,
            onDismiss = { renameEdit = false },
            onApply = { value -> if (viewModel.isoEdit { rename(value) } != null) renameEdit = false },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(text.isoDeleteSheet) },
            text = { Text(text.isoDeleteSheetBody) },
            confirmButton = {
                TextButton({
                    confirmDelete = false
                    viewModel.deleteIsometricSheet(sheet.id)
                    if (viewModel.isometric.active.value == null) onClose()
                }) { Text(text.delete, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton({ confirmDelete = false }) { Text(text.cancel) } },
        )
    }
    if (menu) ModalBottomSheet({ menu = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp).testTag("iso-actions-sheet"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(words.actions, style = MaterialTheme.typography.titleLarge)
            val actions = listOf<Pair<String, () -> Unit>>(
                words.newRun to { newRun() },
                words.pipeSettings to { showLibrary = true },
                words.service to { showSpec = true },
                text.isoFit to { viewport = isoFitViewport(sheet, canvasSize) },
                words.grid to { showGrid = true },
                words.offset to { showOffset = true },
                text.isoValves to { showComponents = true },
                words.parts to { showBom = true },
                text.isoSheets to { showSheets = true },
                text.isoRename to { renameEdit = true },
            )
            actions.chunked(2).forEach { pair -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (label, action) -> OutlinedButton({ menu = false; action() },
                    Modifier.weight(1f).heightIn(min = 48.dp), enabled = canStart || label != words.offset,
                    shape = MaterialTheme.shapes.medium) { Text(label) } }
            } }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(words.crossNoJoin, Modifier.weight(1f))
                Switch(!connectExisting, { connectExisting = !it })
            }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(IsometricExportFormat.PDF, IsometricExportFormat.SVG, IsometricExportFormat.DXF).forEach { format ->
                    OutlinedButton({ menu = false; onExport(format) }, Modifier.weight(1f), shape = MaterialTheme.shapes.medium) { Text(format.name) }
                }
            }
            TextButton({ menu = false; if (viewModel.generateIsometricFromPlan(text.isoFromPlanName)) { head = null; pick = null; tool = IsoTool.SELECT } }) { Text(text.isoFromPlan) }
            TextButton({ menu = false; confirmDelete = true }) { Text(text.isoDeleteSheet, color = MaterialTheme.colorScheme.error) }
        }
    }
    if (showBom) {
        IsoBomSheet(
            lines = isoBomLines(bom, text, settings.language),
            text = text,
            onExportCsv = { showBom = false; onExport(IsometricExportFormat.CSV) },
            onDismiss = { showBom = false },
        )
    }
    if (showSheets) {
        IsoSheetsSheet(
            sheets = sheets,
            activeId = sheet.id,
            text = text,
            onSelect = { id ->
                viewModel.selectIsometricSheet(id)
                showSheets = false
            },
            onNew = {
                viewModel.newIsometricSheet(text.isometric)
                tool = IsoTool.PIPE
                showSheets = false
            },
            onFromPlan = {
                showSheets = false
                if (viewModel.generateIsometricFromPlan(text.isoFromPlanName)) tool = IsoTool.SELECT
            },
            onDismiss = { showSheets = false },
        )
    }
    if (showOffset && canStart) IsoOffsetSheet(settings.language, selected?.spec ?: spec,
        selected?.let { outward(it, selectedStart) } ?: typedAxis, onAdd = { plan, actualSpec ->
        val added = viewModel.isoEdit { addPath(currentOrigin().start, plan.deltas, actualSpec, connectExisting) }
        if (added != null) {
            val last = added.last()
            val end = viewModel.isometric.engine.sheet.nodes.first { it.id == last.endNodeId }.position.toVec()
            head = ChainHead(RunStart.Node(last.endNodeId), end)
            pick = null; showNext = false; panOnly = false; placingNewRun = false; spec = actualSpec
            typedAxis = IsoAxis.entries.maxBy { it.unit.dot(plan.deltas.last()) }
            tool = IsoTool.PIPE
            viewport = isoFitViewport(viewModel.isometric.engine.sheet, canvasSize)
            haptic()
        }
        added != null
    }, onDismiss = {
        showOffset = false
        if (initialOffset != null) onOffsetHandled()
    }, initial = initialOffset)
    if (showGrid) ModalBottomSheet({ showGrid = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(words.grid, style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IsoGridStyle.entries.forEach { style ->
                    FilterChip(sheet.gridStyle == style, { viewModel.isoChange { setGridStyle(style) } }, { Text(words.grid(style)) }, Modifier.testTag("iso-grid-${style.name}"))
                }
            }
            Text("${words.snap}, ${sizeText.mm}", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                isoStepChoices.forEach { step ->
                    FilterChip(sheet.gridStepMm == step, { viewModel.isoEdit { setGridStep(step) } }, { Text(isoWorkbenchNumber(step)) })
                }
                TextButton({ showGrid = false; gridEdit = true }) { Text(text.isoGridStep) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IsoProjectionStyle.entries.forEach { style ->
                    FilterChip(sheet.projection == style, {
                        viewModel.isoChange { setProjection(style) }
                        viewport = isoFitViewport(viewModel.isometric.engine.sheet, canvasSize)
                    }, { Text(projectionName(style, text)) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text.isoDimensions, Modifier.weight(1f)); Switch(sheet.showDimensions, { viewModel.isoChange { setDisplay(dimensions = it) } })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(cutText.takeouts, Modifier.weight(1f)); Switch(sheet.showTakeouts, { viewModel.isoChange { setDisplay(takeouts = it) } },
                    Modifier.testTag("iso-show-z"))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text.isoLevels, Modifier.weight(1f)); Switch(sheet.showElevations, { viewModel.isoChange { setDisplay(elevations = it) } })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text.isoSystemCodes, Modifier.weight(1f)); Switch(sheet.showSystemCodes, { viewModel.isoChange { setDisplay(systemCodes = it) } })
            }
        }
    }
    if (showSpec) ModalBottomSheet({ showSpec = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(words.pipeSettings, style = MaterialTheme.typography.titleLarge)
            PipeCatalogButton(text) { entry ->
                spec = IsoPipeSpec(system = spec.system, nominalDiameter = entry.dn, material = "${entry.material} · Ø${entry.outsideDiameterMm} × ${entry.wallThicknessMm} ${sizeText.mm}", outsideDiameterMm = entry.outsideDiameterMm, wallThicknessMm = entry.wallThicknessMm)
                showSpec = false
            }
            IsoPipeSystem.entries.chunked(2).forEach { systems ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    systems.forEach { system -> FilterChip(spec.system == system, {
                        spec = spec.copy(system = system)
                        (pick as? IsoPick.Pipe)?.takeIf { tool == IsoTool.SELECT }?.let { selected ->
                            network.pipesById[selected.id]?.let { pipe -> viewModel.isoEdit { setPipeSpec(listOf(pipe.id), pipe.spec.copy(system = system)) } }
                        }
                    },
                        { Text(text.isoSystemName(system), maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.weight(1f)) }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PIPE_SIZES.forEach { size -> FilterChip(spec.nominalDiameter == size, { spec = IsoPipeSpec(system = spec.system, nominalDiameter = size) }, { Text("DN $size") }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text.isoOffsets, Modifier.weight(1f)); Switch(allowOffsets, { allowOffsets = it })
            }
            Button({ showSpec = false }, Modifier.fillMaxWidth()) { Text(text.isoDone) }
        }
    }
    if (showComponents) ModalBottomSheet({ showComponents = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp)) {
            Text(text.isoValves, style = MaterialTheme.typography.titleLarge)
            (INLINE_KINDS + TERMINAL_KINDS).chunked(2).forEach { kinds ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    kinds.forEach { kind -> OutlinedButton({ componentKind = kind; tool = IsoTool.VALVE; head = null; showComponents = false }, Modifier.weight(1f)) { Text(text.isoComponent(kind)) } }
                }
            }
        }
    }
    if (showSelection) ModalBottomSheet({ showSelection = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(words.selected, style = MaterialTheme.typography.titleLarge)
            when (val current = pick) {
                is IsoPick.Pipe -> network.pipesById[current.id]?.let { pipe ->
                    Text(pipe.spec.material?.let(sizeText::material) ?: text.isoSystemName(pipe.spec.system), style = MaterialTheme.typography.bodySmall)
                    TextButton({ showSelection = false; lengthEdit = pipe.id.value }) { Text("L ${labeler.editableLength(network.length(pipe))} ${sizeText.mm}") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(pipe.from to words.fromStart, pipe.to to words.fromEnd).forEach { (id, label) ->
                            OutlinedButton({
                                continueFrom(pipe, id == pipe.from)
                            }, Modifier.weight(1f)) { Text(label) }
                        }
                    }
                    TextButton({ spec = pipe.spec; showSelection = false; showLibrary = true }) { Text(words.pipeSettings) }
                    branchAnchor?.takeIf { (it.start as? RunStart.OnPipe)?.pipeId == pipe.id }?.let { anchor ->
                        OutlinedButton({
                            branchFrom(pipe, anchor)
                        }, Modifier.fillMaxWidth().testTag("iso-branch-here")) { Text(words.branchHere) }
                    }
                    TextButton({
                        viewModel.isoEdit { splitPipe(pipe.id, network.length(pipe) / 2) }?.let { pick = IsoPick.Node(it) }
                        showSelection = false
                    }) { Text(text.isoSplit) }
                    OutlinedButton({ deleteSelection() }, Modifier.fillMaxWidth()) { Text(text.delete, color = MaterialTheme.colorScheme.error) }
                }
                is IsoPick.Node -> TextButton({ viewModel.isoEdit { deleteNode(current.id) }; pick = null; head = null; showSelection = false }) { Text(text.delete, color = MaterialTheme.colorScheme.error) }
                is IsoPick.Component -> TextButton({ viewModel.isoEdit { removeComponent(current.id) }; pick = null; showSelection = false }) { Text(text.delete, color = MaterialTheme.colorScheme.error) }
                null -> Unit
            }
        }
    }
}

private fun checked(label: String, on: Boolean) = if (on) "✓ $label" else label

private fun projectionName(style: IsoProjectionStyle, text: Wt) = when (style) {
    IsoProjectionStyle.ISOMETRIC -> text.isoProjectionIsometric
    IsoProjectionStyle.FRONTAL -> text.isoProjectionFrontal
}

@Composable
private fun IsoValueDialog(
    title: String,
    label: String,
    initial: String,
    numeric: Boolean,
    text: Wt,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit,
    maxMm: Double = 500_000.0,
    options: @Composable () -> Unit = {},
) {
    var value by rememberSaveable(initial) { mutableStateOf(initial) }
    val valid = if (numeric) isometricTypedLength(value)?.let { it <= maxMm } == true else value.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (numeric) {
                    IsoNumberField(value, { value = it }, label, "iso-edit-mm", Modifier.fillMaxWidth(), invalid = !valid)
                    if (!valid) Text(measured("1 – ${maxMm.toInt()} mm"), color = MaterialTheme.colorScheme.error)
                } else {
                    OutlinedTextField(value, { value = it.take(120) }, label = { Text(label) },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                options()
            }
        },
        confirmButton = { Button({ onApply(value) }, enabled = valid) { Text(text.apply) } },
        dismissButton = { TextButton(onDismiss) { Text(text.cancel) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IsoBomSheet(
    lines: List<IsoBomLine>,
    text: Wt,
    onExportCsv: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = Space.x6),
        ) {
            SheetHeader(text.isoBom)
            if (lines.isEmpty()) {
                Text(text.isoBomEmpty, Modifier.padding(horizontal = Space.x5, vertical = Space.x3))
            }
            lines.groupBy { it.section }.forEach { (section, group) ->
                Text(
                    section,
                    Modifier.padding(start = Space.x5, end = Space.x5, top = Space.x3, bottom = Space.x1),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                group.forEach { line ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Space.x5, vertical = Space.x1),
                        horizontalArrangement = Arrangement.spacedBy(Space.x3),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(line.item, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                listOf(line.system, line.size, line.material).filter { it.isNotBlank() && it != "—" }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text("${line.quantity} ${line.unit}", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            if (lines.isNotEmpty()) {
                OutlinedButton(onExportCsv, Modifier.padding(horizontal = Space.x5, vertical = Space.x3)) {
                    Text(text.isoExportCsv)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IsoSheetsSheet(
    sheets: List<IsometricSheet>,
    activeId: com.planruler.model.IsometricSheetId,
    text: Wt,
    onSelect: (com.planruler.model.IsometricSheetId) -> Unit,
    onNew: () -> Unit,
    onFromPlan: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = Space.x6),
        ) {
            SheetHeader(text.isoSheets)
            sheets.forEach { candidate ->
                val total = IsoTakeoff.of(candidate).totalLengthMm / 1_000.0
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(candidate.id) }
                        .padding(horizontal = Space.x5, vertical = Space.x3),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        checked(candidate.name, candidate.id == activeId),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(measured(String.format(Locale.US, "%.1f m", total)), style = MaterialTheme.typography.labelMedium)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = Space.x2))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Space.x5),
                horizontalArrangement = Arrangement.spacedBy(Space.x2),
            ) {
                OutlinedButton(onNew) { Text(text.isoNewSheet) }
                Button(onFromPlan) { Text(text.isoFromPlan) }
            }
        }
    }
}
