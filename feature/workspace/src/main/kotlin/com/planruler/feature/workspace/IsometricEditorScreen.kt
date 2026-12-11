package com.planruler.feature.workspace

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import com.planruler.designsystem.component.PipeLibraryScreen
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import com.planruler.model.IsoGridStyle
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.planruler.designsystem.component.PlanRulerIconButton
import com.planruler.designsystem.component.SheetHeader
import com.planruler.designsystem.component.ToolButton
import com.planruler.designsystem.icon.PlanRulerIcons
import com.planruler.designsystem.theme.Space
import com.planruler.isometric.IsoAxis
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
import com.planruler.model.IsoPipeSpec
import com.planruler.model.IsoPipeSystem
import com.planruler.model.IsoProjectionStyle
import com.planruler.model.IsometricSheet
import com.planruler.model.ViewportState
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

private enum class IsoTool { SELECT, PIPE, VALVE, PAN }

/** What the user picked on the sheet. */
private sealed interface IsoPick {
    data class Pipe(val id: IsoPipeId) : IsoPick
    data class Node(val id: IsoNodeId) : IsoPick
    data class Component(val id: IsoComponentId) : IsoPick
}

/** Where the next run of the chain starts. */
private data class ChainHead(val start: RunStart, val position: Vec3)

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
    settings: AppSettings,
    snackbar: SnackbarHostState,
    onClose: () -> Unit,
    onExport: (IsometricExportFormat) -> Unit,
) {
    val text = remember(settings.language) { Wt(settings.language) }
    val words = remember(settings.language) { IsoWorkbenchText(settings.language) }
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
    var spec by remember(sheet.id) { mutableStateOf(sheet.pipes.lastOrNull()?.spec ?: IsoPipeSpec(IsoPipeSystem.HEATING_SUPPLY, 20)) }
    var componentKind by remember { mutableStateOf(IsoComponentKind.BALL_VALVE) }
    var allowOffsets by remember { mutableStateOf(true) }
    var connectExisting by rememberSaveable(sheet.id.value) { mutableStateOf(true) }
    var placingNewRun by rememberSaveable(sheet.id.value) { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var viewport by remember(sheet.id) { mutableStateOf(sheet.viewport ?: ViewportState(0.1, 0.0, 0.0)) }
    var fitted by remember(sheet.id) { mutableStateOf(sheet.viewport != null) }
    var pick by remember(sheet.id) { mutableStateOf<IsoPick?>(null) }
    var branchAnchor by remember(sheet.id) { mutableStateOf<ChainHead?>(null) }
    var head by rememberSaveable(sheet.id.value, stateSaver = ChainHeadSaver) { mutableStateOf<ChainHead?>(null) }
    var dragOrigin by remember(sheet.id) { mutableStateOf<ChainHead?>(null) }
    var preview by remember(sheet.id) { mutableStateOf<RunPlan?>(null) }
    var nodeDrag by remember(sheet.id) { mutableStateOf<IsoNodeDrag?>(null) }
    var nodeTarget by remember(sheet.id) { mutableStateOf<Vec3?>(null) }
    var menu by remember { mutableStateOf(false) }
    var lengthEdit by remember { mutableStateOf<IsoPipeId?>(null) }
    var gridEdit by remember { mutableStateOf(false) }
    var renameEdit by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showBom by remember { mutableStateOf(false) }
    var showSheets by remember { mutableStateOf(false) }
    var showOffset by remember { mutableStateOf(false) }
    var showSpec by remember { mutableStateOf(false) }
    var showLibrary by remember { mutableStateOf(false) }
    var showGrid by remember { mutableStateOf(false) }
    var showComponents by remember { mutableStateOf(false) }
    var showSelection by remember { mutableStateOf(false) }
    var typedLength by rememberSaveable { mutableStateOf("1000") }
    var typedAxis by rememberSaveable { mutableStateOf(IsoAxis.EAST) }

    fun haptic() {
        if (settings.haptics) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    BackHandler {
        when {
            showLibrary -> showLibrary = false
            editingLength -> focus.clearFocus()
            head != null -> head = null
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
    // Zoom changes the paper density, never the physical snap or the entered length.
    val gridStep = sheet.gridStepMm
    val toleranceMm = with(density) { 22.dp.toPx() } / zoom
    val network = remember(sheet) { IsoNetwork(sheet) }
    val bom = remember(sheet) { IsoTakeoff.of(sheet) }

    fun position(id: IsoNodeId): Vec3? = network.position(id)

    /** Start of a run under the finger: a joint, a point on a run, or a grid node on paper. */
    fun startAt(point: P2, joinExisting: Boolean = connectExisting): ChainHead? {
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

    fun planTo(from: Vec3, point: P2): RunPlan? = IsoRunPlanner.plan(
        sheet,
        projection,
        from,
        point,
        RunPlanOptions(lengthStepMm = gridStep, allowOffsets = allowOffsets, joinToleranceMm = if (connectExisting) toleranceMm else 0.0),
    )

    fun addRun(from: ChainHead, delta: Vec3) {
        val added = viewModel.isoEdit { addRun(from.start, delta, spec, connectExisting) } ?: return
        val end = viewModel.isometric.engine.sheet.nodes.firstOrNull { it.id == added.endNodeId } ?: return
        head = ChainHead(RunStart.Node(added.endNodeId), end.position.toVec())
        pick = IsoPick.Pipe(added.pipeId)
        placingNewRun = false
        haptic()
    }

    fun currentOrigin(): ChainHead = head ?: (pick as? IsoPick.Node)?.id?.let { id ->
        position(id)?.let { ChainHead(RunStart.Node(id), it) }
    } ?: (pick as? IsoPick.Pipe)?.id?.let { network.pipesById[it]?.to }?.let { id ->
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
        head = null; pick = null; preview = null; tool = IsoTool.PIPE; placingNewRun = true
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
                        { viewModel.isoEdit { undo() }; head = null; pick = null; tool = IsoTool.SELECT },
                        enabled = state.canUndo,
                    )
                    PlanRulerIconButton(
                        PlanRulerIcons.Redo,
                        text.redo,
                        { viewModel.isoEdit { redo() }; head = null; pick = null; tool = IsoTool.SELECT },
                        enabled = state.canRedo,
                    )
                    Box {
                        PlanRulerIconButton(PlanRulerIcons.More, text.more, { menu = true })

                    }
                }
            }

            HorizontalDivider()
            if (!keyboardVisible) Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton({ showLibrary = true }, Modifier.weight(1f).testTag("iso-pipe-settings")) {
                    val family = SwissPipeLibrary.family(spec.libraryFamilyId)
                    val sizeLabel = spec.outsideDiameterMm?.let { "Ø${isoWorkbenchNumber(it)}" } ?: "DN ${spec.nominalDiameter ?: "—"}"
                    Text("${family?.name ?: text.isoSystemName(spec.system)} · $sizeLabel ⌄", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton({ showGrid = true }, Modifier.testTag("iso-grid-settings")) { Text(words.grid(sheet.gridStyle) + " ⌄", style = MaterialTheme.typography.labelMedium) }
            }
            HorizontalDivider()
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val landscape = maxWidth >= 480.dp && maxWidth > maxHeight
                val controlsWidth = minOf(280.dp, maxWidth * .48f)
                val drawing: @Composable (Modifier) -> Unit = { area -> Box(area) {
                IsometricCanvas(
                    sheet = sheet,
                    viewport = viewport,
                    selection = selection,
                    preview = preview,
                    chainStart = if (tool == IsoTool.PIPE) head?.position else null,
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
                    onTap = { point, double ->
                        focus.clearFocus()
                        when (tool) {
                            IsoTool.PAN -> Unit
                            IsoTool.SELECT -> { pick = pickAt(point); branchAnchor = startAt(point, true) }
                            IsoTool.VALVE -> placeComponent(point)
                            IsoTool.PIPE -> {
                                val from = head
                                val touched = pickAt(point)
                                when {
                                    double -> { head = null; pick = null; tool = IsoTool.SELECT }
                                    placingNewRun || (from == null && touched == null) -> { head = startAt(point); placingNewRun = false }
                                    touched != null -> { pick = touched; branchAnchor = startAt(point, true); head = null; tool = IsoTool.SELECT; haptic() }
                                    from != null -> planTo(from.position, point)?.let { plan -> addRun(from, plan.delta) }
                                }
                            }
                        }
                    },
                    onLongPress = { point ->
                        if (tool != IsoTool.PAN) when (val picked = pickAt(point)) {
                            is IsoPick.Pipe -> {
                                pick = picked
                                branchAnchor = startAt(point, true)
                                head = null; tool = IsoTool.SELECT; showSelection = true
                            }
                            else -> pick = picked
                        }
                    },
                    onDragStart = { point ->
                        if (tool == IsoTool.SELECT) {
                            val node = (IsoHitTester.hit(sheet, point, toleranceMm) as? IsoHit.Node)?.id
                            nodeDrag = node?.let { id -> position(id)?.let { IsoNodeDrag(id, it, point) } }
                            nodeTarget = nodeDrag?.origin
                            if (node != null) pick = IsoPick.Node(node)
                            nodeDrag != null
                        } else if (tool != IsoTool.PIPE) {
                            false
                        } else {
                            val current = head
                            val origin = if (current != null && projection.project(current.position).distanceTo(point) <= toleranceMm) {
                                current
                            } else {
                                startAt(point)
                            }
                            dragOrigin = origin
                            preview = null
                            origin != null
                        }
                    },
                    onDrag = { point ->
                        nodeDrag?.let { nodeTarget = it.target(point, projection, gridStep) }
                        dragOrigin?.let { origin -> preview = planTo(origin.position, point) }
                    },
                    onDragEnd = {
                        val moving = nodeDrag
                        val target = nodeTarget
                        nodeDrag = null
                        nodeTarget = null
                        if (moving != null && target != null && target != moving.origin) {
                            viewModel.isoEdit { moveNode(moving.nodeId, target) }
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

                Row(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                    PlanRulerIconButton(PlanRulerIcons.Target, text.isoFit, { viewport = isoFitViewport(sheet, canvasSize) })
                    PlanRulerIconButton(PlanRulerIcons.Hand, words.pan, { tool = if (tool == IsoTool.PAN) IsoTool.PIPE else IsoTool.PAN; head = null })
                }
                if (sheet.pipes.isEmpty() || placingNewRun) {
                    Text(if (placingNewRun) words.startHint else words.drawHint, Modifier.align(Alignment.BottomStart).padding(16.dp),
                        color = androidx.compose.ui.graphics.Color(0xFF52677C), style = MaterialTheme.typography.bodySmall)
                }
            } }
                val controls: @Composable (Modifier) -> Unit = { area -> Surface(modifier = area, color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
                    if (tool == IsoTool.PIPE) {
                        if (!keyboardVisible) Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton({ newRun() }, Modifier.testTag("iso-new-run")) { Text(words.newRun) }
                            FilterChip(!connectExisting, { connectExisting = !connectExisting },
                                { Text(words.crossNoJoin, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                                Modifier.weight(1f).testTag("iso-cross-no-join"))
                        }
                        IsoDrawingDock(settings.language, projection, typedAxis, { typedAxis = it }, typedLength,
                            { typedLength = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(10) },
                            onAdd = {
                                isometricTypedLength(typedLength)?.let { addRun(currentOrigin(), typedAxis.unit * it) }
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
                            onFinish = { head = null; pick = null; tool = IsoTool.SELECT }, hasHead = head != null,
                            canAdd = !placingNewRun || head != null,
                            onLengthFocus = { editingLength = it })
                    } else {
                        val selectedPipe = (pick as? IsoPick.Pipe)?.id?.let { network.pipesById[it] }
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (selectedPipe != null) {
                                TextButton({ lengthEdit = selectedPipe.id }, Modifier.weight(1f).testTag("iso-edit-length")) { Text("L ${labeler.length(network.length(selectedPipe))} mm") }
                                TextButton({
                                    position(selectedPipe.to)?.let { head = ChainHead(RunStart.Node(selectedPipe.to), it) }
                                    spec = selectedPipe.spec
                                    pick = null; tool = IsoTool.PIPE
                                }) { Text(words.continuePipe, maxLines = 1) }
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
                                TextButton({ newRun() }, Modifier.testTag("iso-new-run")) { Text(words.newRun) }
                            }
                        }
                    }
                    HorizontalDivider()
                    if (!keyboardVisible) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        ToolButton(PlanRulerIcons.Polyline, text.isoPipe, tool == IsoTool.PIPE, {
                            if (head == null && sheet.pipes.isNotEmpty() && !placingNewRun) head = currentOrigin()
                            tool = IsoTool.PIPE
                        })
                        ToolButton(PlanRulerIcons.Cursor, text.isoSelect, tool == IsoTool.SELECT, { tool = IsoTool.SELECT; head = null })
                        ToolButton(PlanRulerIcons.Angle, words.offset, false, { showOffset = true })
                        ToolButton(PlanRulerIcons.Valve, text.isoValves, tool == IsoTool.VALVE, { showComponents = true })
                        ToolButton(PlanRulerIcons.Schedule, words.parts, false, { showBom = true })
                    }
                }
            } }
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

    lengthEdit?.let { id -> network.pipesById[id] }?.let { pipe ->
        IsoValueDialog(
            title = text.isoLengthMm,
            label = text.isoLengthMm,
            initial = labeler.length(network.length(pipe)),
            numeric = true,
            text = text,
            onDismiss = { lengthEdit = null },
            onApply = { value ->
                value.replace(',', '.').toDoubleOrNull()?.let { mm ->
                    if (viewModel.isoEdit { setPipeLength(pipe.id, mm) } != null) lengthEdit = null
                }
            },
        )
    }
    if (gridEdit) {
        IsoValueDialog(
            title = text.isoGridStep,
            label = text.isoGridStep,
            initial = sheet.gridStepMm.roundToInt().toString(),
            numeric = true,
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
                pair.forEach { (label, action) -> OutlinedButton({ menu = false; action() }, Modifier.weight(1f).heightIn(min = 48.dp), shape = MaterialTheme.shapes.medium) { Text(label) } }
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
    if (showOffset) IsoOffsetSheet(settings.language, spec.nominalDiameter, typedAxis, onAdd = { plan ->
        val added = viewModel.isoEdit { addPath(currentOrigin().start, plan.deltas, spec, connectExisting) }
        if (added != null) {
            val last = added.last()
            val end = viewModel.isometric.engine.sheet.nodes.first { it.id == last.endNodeId }.position.toVec()
            head = ChainHead(RunStart.Node(last.endNodeId), end)
            pick = IsoPick.Pipe(last.pipeId)
            typedAxis = IsoAxis.entries.maxBy { it.unit.dot(plan.deltas.last()) }
            tool = IsoTool.PIPE
            viewport = isoFitViewport(viewModel.isometric.engine.sheet, canvasSize)
            haptic()
        }
        added != null
    }, onDismiss = { showOffset = false })
    if (showGrid) ModalBottomSheet({ showGrid = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(words.grid, style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IsoGridStyle.entries.forEach { style ->
                    FilterChip(sheet.gridStyle == style, { viewModel.isoChange { setGridStyle(style) } }, { Text(words.grid(style)) }, Modifier.testTag("iso-grid-${style.name}"))
                }
            }
            Text("${words.snap}, mm", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(10.0, 50.0, 100.0, 250.0, 500.0).forEach { step ->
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
                spec = IsoPipeSpec(system = spec.system, nominalDiameter = entry.dn, material = "${entry.material} · Ø${entry.outsideDiameterMm} × ${entry.wallThicknessMm} mm", outsideDiameterMm = entry.outsideDiameterMm, wallThicknessMm = entry.wallThicknessMm)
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
                    Text(pipe.spec.material ?: text.isoSystemName(pipe.spec.system), style = MaterialTheme.typography.bodySmall)
                    TextButton({ showSelection = false; lengthEdit = pipe.id }) { Text("L ${labeler.length(network.length(pipe))} mm") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(pipe.from to words.fromStart, pipe.to to words.fromEnd).forEach { (id, label) ->
                            OutlinedButton({
                                position(id)?.let { head = ChainHead(RunStart.Node(id), it) }
                                spec = pipe.spec; pick = null; tool = IsoTool.PIPE; showSelection = false
                            }, Modifier.weight(1f)) { Text(label) }
                        }
                    }
                    TextButton({ spec = pipe.spec; showSelection = false; showLibrary = true }) { Text(words.pipeSettings) }
                    branchAnchor?.takeIf { (it.start as? RunStart.OnPipe)?.pipeId == pipe.id }?.let { anchor ->
                        OutlinedButton({
                            head = anchor; spec = pipe.spec; pick = null; connectExisting = true
                            tool = IsoTool.PIPE; showSelection = false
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
) {
    var value by remember(initial) { mutableStateOf(initial) }
    val valid = if (numeric) value.replace(',', '.').toDoubleOrNull()?.let { it > 0.0 } == true else value.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value,
                { next ->
                    value = if (numeric) next.filter { it.isDigit() || it == '.' || it == ',' }.take(9) else next.take(120)
                },
                label = { Text(label) },
                keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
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
                    Text(String.format(Locale.US, "%.1f m", total), style = MaterialTheme.typography.labelMedium)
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
