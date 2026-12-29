package app.bitbybit.ui.circuit

import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.PI
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.bitbybit.sim.Circuit
import app.bitbybit.sim.PartKind
import app.bitbybit.ui.palette.ChipGlyph
import app.bitbybit.ui.palette.PaletteItem
import app.bitbybit.ui.theme.Bb
import app.bitbybit.ui.theme.BbFonts
import app.bitbybit.ui.theme.BbType

// The design board in 3D (design/Board3D.dc.html): a dark PCB leaning back on a thick edge, with the circuit printed on it
// as right-angle copper traces (lit ones glow green with moving current, IN's are amber), gold solder pads, and parts drawn
// as solid parts seen from above at the board's angle. A transistor is a black part with its NPN symbol on top; its pins sit
// where the symbol's leads point (B left, C top, E bottom) and turn with it when it is rotated.

private object Pcb {
    val Board = Color(0xFF0B1210)
    val Edge = Color(0xFF1E2B24)
    val Wall = Color(0xFF16201B)
    val WallDark = Color(0xFF070C0A)
    val Dot = Color(0xFF1C2A23)
    val Copper = Color(0xFF2F3A33)
    val Lit = Color(0xFF2FA35A)
    val Gold = Color(0xFFC9A44C)
    val GoldEdge = Color(0xFF7A5F22)
    val Silk = Color(0xFF7E9A88)
    val FlowGreen = Color(0xFFC8F7D9)
    val FlowAmber = Color(0xFFFFE2A3)
    val Lead = Color(0xFFC5CCD6)
}

private val GAP = 6.dp
private val PAD = 8.dp
private val STUB = 12.dp

/** How far the board leans back, in degrees (around its bottom edge). */
private const val BOARD_TILT = 30f

/** The share of the board's height that the tilt leaves empty above it (trimmed from its layout). */
private const val TILT_GAP = 0.2f

/** Where a pin sits on its cell, and which way its trace leaves. */
private enum class Side { LEFT, RIGHT, TOP, BOTTOM }

private data class PinSpot(val x: Float, val y: Float, val side: Side)

/**
 * A transistor's pins in its own frame, in units where its square footprint runs from -34 to 34 (see [drawTransistor]):
 * B at the middle of the left edge, C and E where the symbol's collector and emitter leads leave the body.
 * Each is (x, y, direction x, direction y).
 */
private val TRANSISTOR_PINS = mapOf(
    "B" to floatArrayOf(-34f, 0f, -1f, 0f),
    "C" to floatArrayOf(8f, -34f, 0f, -1f),
    "E" to floatArrayOf(8f, 34f, 0f, 1f),
)

/** Turns (x, y) clockwise by [rotation] degrees (0, 90, 180 or 270), y pointing down. */
private fun turn(x: Float, y: Float, rotation: Int): Pair<Float, Float> = when (rotation) {
    90 -> -y to x
    180 -> -x to -y
    270 -> y to -x
    else -> x to y
}

private fun sideOf(dx: Float, dy: Float) = when {
    dx < 0 -> Side.LEFT
    dx > 0 -> Side.RIGHT
    dy < 0 -> Side.TOP
    else -> Side.BOTTOM
}

/**
 * Pin positions inside a cell of size [w]×[h] (relative to the cell's top-left).
 * A transistor follows its symbol (B left, C top, E bottom) and turns with [rotation]; it is drawn in the largest
 * square that fits the cell, so its pins sit on that square's edges.
 * Everything else: inputs on the left, outputs on the right, spread evenly.
 */
private fun pinSpot(kind: PartKind, output: Boolean, pin: Int, w: Float, h: Float, rotation: Int = 0): PinSpot {
    if (kind == PartKind.TRANSISTOR) {
        val p = TRANSISTOR_PINS.getValue(if (output) "E" else if (pin == 0) "B" else "C")
        val unit = minOf(w, h) / 68f
        val (x, y) = turn(p[0], p[1], rotation)
        val (dx, dy) = turn(p[2], p[3], rotation)
        return PinSpot(w / 2 + x * unit, h / 2 + y * unit, sideOf(dx, dy))
    }
    return if (output) PinSpot(w, h * (pin + 1) / (kind.outputs.size + 1), Side.RIGHT)
    else PinSpot(0f, h * (pin + 1) / (kind.inputs.size + 1), Side.LEFT)
}

private fun Side.dx() = when (this) { Side.LEFT -> -1f; Side.RIGHT -> 1f; else -> 0f }
private fun Side.dy() = when (this) { Side.TOP -> -1f; Side.BOTTOM -> 1f; else -> 0f }
private fun Side.vertical() = this == Side.TOP || this == Side.BOTTOM

/**
 * A right-angle trace from pin a to pin b: a short stub out of each pad, then at most two bends between them.
 * Points on a straight line through their neighbours are dropped, so a trace never runs back over itself.
 */
private fun trace(a: Offset, sa: Side, b: Offset, sb: Side, stub: Float): Path {
    val a1 = Offset(a.x + sa.dx() * stub, a.y + sa.dy() * stub)
    val b1 = Offset(b.x + sb.dx() * stub, b.y + sb.dy() * stub)
    val mid = when {
        !sa.vertical() && !sb.vertical() -> { val mx = (a1.x + b1.x) / 2; listOf(Offset(mx, a1.y), Offset(mx, b1.y)) }
        sa.vertical() && sb.vertical() -> { val my = (a1.y + b1.y) / 2; listOf(Offset(a1.x, my), Offset(b1.x, my)) }
        sa.vertical() -> listOf(Offset(a1.x, b1.y))
        else -> listOf(Offset(b1.x, a1.y))
    }
    val clean = mutableListOf<Offset>()
    fun same(p: Float, q: Float) = kotlin.math.abs(p - q) < 0.5f
    for (p in listOf(a, a1) + mid + listOf(b1, b)) {
        val last = clean.lastOrNull()
        if (last != null && same(last.x, p.x) && same(last.y, p.y)) continue
        if (clean.size >= 2) {
            val u = clean[clean.size - 2]; val v = clean.last()
            if ((same(u.x, v.x) && same(v.x, p.x)) || (same(u.y, v.y) && same(v.y, p.y))) clean.removeAt(clean.size - 1)
        }
        clean += p
    }
    return Path().apply { moveTo(clean[0].x, clean[0].y); clean.drop(1).forEach { lineTo(it.x, it.y) } }
}

/** The board: PCB, traces, parts and pads. Tapping a cell calls [onTap]; what happens depends on the tool. */
@Composable
fun CircuitBoard(
    s: EditorState,
    byId: Map<String, PaletteItem>,
    onTap: (Int) -> Unit,
    modifier: Modifier,
    /** Drag and drop: null = tapping only. [onDrop] gets what was dropped and the target cell (null = off the board). */
    drag: DragState? = null,
    onDrop: (DragPayload, Int?) -> Unit = { _, _ -> },
) {
    val flow by rememberInfiniteTransition(label = "current").animateFloat(
        0f, 1f, infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Restart), label = "flow",
    )
    // Leaning back makes the board's top edge drop; give that empty strip back to the screen so the board sits under the tools.
    Column(
        Modifier.layout { m, c ->
            val p = m.measure(c)
            val cut = (p.height * TILT_GAP).toInt()
            layout(p.width, p.height - cut) { p.place(0, -cut) }
        }.then(modifier.fillMaxWidth()),
    ) {
    Box(Modifier.weight(1f).fillMaxWidth()) {
    BoxWithConstraints(
        Modifier.fillMaxSize()
            // Lean the board back in 3D around its bottom edge. Touch is handled by the flat layer below (see BoardTouch).
            .graphicsLayer { rotationX = BOARD_TILT; cameraDistance = CAMERA * density; transformOrigin = TransformOrigin(0.5f, 1f) }
            .clip(RoundedCornerShape(18.dp)).background(Pcb.Board)
            .border(1.5.dp, Pcb.Edge, RoundedCornerShape(18.dp)),
    ) {
        val cols = s.cols; val rows = s.rows
        val cellW: Dp = (maxWidth - PAD * 2 - GAP * (cols - 1)) / cols
        val cellH: Dp = (maxHeight - PAD * 2 - GAP * (rows - 1)) / rows
        fun x(c: Int) = PAD + (cellW + GAP) * c
        fun y(r: Int) = PAD + (cellH + GAP) * r
        val sim = s.sim
        val pending = s.pending
        val density = LocalDensity.current

        fun pinAt(cell: Int, kind: PartKind, output: Boolean, pin: Int): Pair<Offset, Side> = with(density) {
            val rotation = s.placed[cell]?.rotation ?: 0
            val spot = pinSpot(kind, output, pin, cellW.toPx(), cellH.toPx(), rotation)
            Offset(x(cell % cols).toPx() + spot.x, y(cell / cols).toPx() + spot.y) to spot.side
        }

        // 1 · PCB texture and copper traces (under the parts)
        Canvas(Modifier.fillMaxSize()) {
            val step = 14.dp.toPx()
            var yy = step / 2
            while (yy < size.height) {
                var xx = step / 2
                while (xx < size.width) { drawCircle(Pcb.Dot, 1.4.dp.toPx(), Offset(xx, yy)); xx += step }
                yy += step
            }
            for (w in s.wires) {
                val from = s.placed[w.fromPart]?.kind ?: continue
                val to = s.placed[w.toPart]?.kind ?: continue
                val (a, sa) = pinAt(w.fromPart, from, true, w.fromPin)
                val (b, sb) = pinAt(w.toPart, to, false, w.toPin)
                val path = trace(a, sa, b, sb, STUB.toPx())
                val on = sim?.output(w.fromPart, w.fromPin) == true
                val power = from == PartKind.POWER
                val base = when { power -> Bb.Accent; on -> Bb.High; else -> Pcb.Copper }
                if (on) drawPath(path, base.copy(alpha = 0.25f), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, base, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                if (on) {
                    val dash = 3.dp.toPx(); val gap = 9.dp.toPx()
                    drawPath(
                        path, if (power) Pcb.FlowAmber else Pcb.FlowGreen,
                        style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, gap), -flow * (dash + gap))),
                    )
                }
            }
        }

        val hover = drag?.hoverCell

        // 2 · Cells: invisible until they matter (drop target, selection, wire target)
        for (i in 0 until cols * rows) {
            val part = s.placed[i]
            val item = part?.let { byId[it.id] }
            val focused = s.focused == i || pending?.fromCell == i || pending?.targetCell == i
            val canDrop = part == null && s.tool != null && pending == null && s.mode == BoardTool.PLACE
            val canTarget = pending != null && part != null && part.kind?.inputs?.isNotEmpty() == true
            // While dragging: the cell under the finger turns green if free, red if taken (the dragged part's own cell counts as free).
            val dragOrigin = (drag?.payload as? DragPayload.Existing)?.fromCell
            val hoverFree = hover == i && (part == null || dragOrigin == i)
            val hoverTaken = hover == i && !hoverFree
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier.offset(x(i % cols), y(i / cols)).size(cellW, cellH).clip(shape)
                    .then(
                        when {
                            hoverFree -> Modifier.background(Bb.High.copy(alpha = 0.12f)).border(2.dp, Bb.High, shape)
                            hoverTaken -> Modifier.background(Bb.Error.copy(alpha = 0.10f)).border(2.dp, Bb.Error, shape)
                            dragOrigin == i -> Modifier.background(Bb.Bg.copy(alpha = 0.6f))
                            focused -> Modifier.background(Bb.Accent.copy(alpha = 0.10f)).border(1.5.dp, Bb.Accent, shape)
                            canTarget -> Modifier.border(1.5.dp, Bb.High.copy(alpha = 0.7f), shape)
                            canDrop -> Modifier.drawBehind {
                                drawRoundRect(
                                    Bb.AccentBorder, cornerRadius = CornerRadius(10.dp.toPx()),
                                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))),
                                )
                            }
                            else -> Modifier
                        },
                    )
                    // No touch handling here: the flat touch layer maps taps through the tilt. TalkBack still gets a click action.
                    .semantics {
                        contentDescription = cellDescription(s, i, part, item)
                        if (part != null || s.tool != null || pending != null) onClick { onTap(i); true }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (part != null && item != null) PartFace(part, item, i, sim)
            }
        }

        // 3 · Gold solder pads on every pin (above the parts)
        Canvas(Modifier.fillMaxSize()) {
            for ((cell, part) in s.placed) {
                val kind = part.kind ?: continue
                val pads = kind.inputs.indices.map { pinAt(cell, kind, false, it).first } +
                    kind.outputs.indices.map { pinAt(cell, kind, true, it).first }
                pads.forEach { p ->
                    drawCircle(Pcb.Gold, 4.5.dp.toPx(), p)
                    drawCircle(Pcb.GoldEdge, 4.5.dp.toPx(), p, style = Stroke(1.dp.toPx()))
                }
                if (pending?.fromCell == cell) {
                    val (p, _) = pinAt(cell, kind, true, pending.fromPin)
                    drawCircle(Bb.Accent, 7.dp.toPx(), p, style = Stroke(2.dp.toPx()))
                }
            }
        }
    }
    BoardTouch(s, byId, onTap, drag, onDrop)
    }
    // The board's thick front edge
    Box(
        Modifier.padding(horizontal = 6.dp).fillMaxWidth().height(14.dp)
            .clip(RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp))
            .background(Brush.verticalGradient(listOf(Pcb.Wall, Pcb.WallDark))),
    )
    }
}


/** Camera distance for the board's tilt, as passed to graphicsLayer (× density). */
private const val CAMERA = 9f

/** Android places a layer's 3D camera in 1/72-inch units, so the drawn camera sits CAMERA × density × 72 px away. */
private const val CAMERA_PX_PER_UNIT = 72f

/**
 * Turns a point on the flat (untilted) board area into the board's own coordinates, undoing the tilt and perspective exactly
 * as the board is drawn: rotation [BOARD_TILT] around the bottom edge, with the camera centred on that edge.
 * Returns null outside the board. Compose's own hit testing does not match the drawn perspective, so the board does its own.
 */
internal fun untilt(p: Offset, w: Float, h: Float, density: Float): Offset? {
    val a = BOARD_TILT * PI / 180
    val cos = cos(a).toFloat(); val sin = sin(a).toFloat()
    val d = CAMERA * density * CAMERA_PX_PER_UNIT
    val dy = p.y - h
    val den = cos * d + dy * sin
    if (den <= 0f) return null
    val yl = dy * d / den                 // distance from the bottom edge along the board (negative = farther away)
    val k = d / (d - yl * sin)            // how much perspective shrank that row
    val x = w / 2 + (p.x - w / 2) / k
    val y = h + yl
    return if (x < 0 || y < 0 || x > w || y > h) null else Offset(x, y)
}

/**
 * The board's touch layer: flat, on top of the tilted board. Taps and long-press drags are turned into cells through
 * [untilt], and the drop target for drag and drop uses the same mapping, so everything lands on the cell you see.
 */
@Composable
private fun BoardTouch(
    s: EditorState,
    byId: Map<String, PaletteItem>,
    onTap: (Int) -> Unit,
    drag: DragState?,
    onDrop: (DragPayload, Int?) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val state = rememberUpdatedState(s)
    val tap = rememberUpdatedState(onTap)
    val drop = rememberUpdatedState(onDrop)
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }

    fun cellAt(local: Offset, size: IntSize): Int? {
        val b = untilt(local, size.width.toFloat(), size.height.toFloat(), density.density) ?: return null
        val st = state.value
        val pad = with(density) { PAD.toPx() }; val gap = with(density) { GAP.toPx() }
        val cw = (size.width - pad * 2 - gap * (st.cols - 1)) / st.cols
        val ch = (size.height - pad * 2 - gap * (st.rows - 1)) / st.rows
        val c = ((b.x - pad + gap / 2) / (cw + gap)).toInt()
        val r = ((b.y - pad + gap / 2) / (ch + gap)).toInt()
        return if (b.x < pad - gap || b.y < pad - gap || c !in 0 until st.cols || r !in 0 until st.rows) null else r * st.cols + c
    }

    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned { c ->
                origin = c.positionInRoot()
                val size = c.size
                if (drag != null) drag.board = BoardGeometry(c.boundsInRoot()) { root -> cellAt(root - c.positionInRoot(), size) }
            }
            .pointerInput(Unit) {
                detectTapGestures { p ->
                    val cell = cellAt(p, size) ?: return@detectTapGestures
                    val st = state.value
                    if (cell in st.placed || st.tool != null || st.pending != null) tap.value(cell)
                }
            }
            .then(
                // Press any part and drag it to move it: every part, fixed ones too (switches, IN, LEDs). No long press needed.
                // A drag that starts on an empty spot is left alone, so it still scrolls the screen. Dropping a part off the
                // board removes it, unless it is fixed.
                if (drag == null) Modifier else Modifier.pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val cell = cellAt(down.position, size) ?: return@awaitEachGesture
                        val part = state.value.placed[cell] ?: return@awaitEachGesture
                        // Wait until the finger really moves; a plain tap stays a tap (select, flip a switch).
                        val moved = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        drag.start(DragPayload.Existing(cell, byId[part.id]?.symbol ?: part.label, fixed = part.fixed), origin + moved.position)
                        val ended = drag(moved.id) { change ->
                            // Read the movement before consuming it: a consumed change reports no movement.
                            val delta = change.positionChange()
                            change.consume()
                            drag.moveBy(delta)
                        }
                        if (ended) drag.finish()?.let { (p, c) -> drop.value(p, c) } else drag.cancel()
                    }
                },
            ),
    )
}
@Composable
private fun PartFace(part: PlacedPart, item: PaletteItem, cell: Int, sim: Circuit.Result?) {
    if (part.id == "TRANSISTOR") {
        // The transistor fills its cell so its leads reach the pins (see pinSpot); its name is printed on its front edge.
        Transistor3D(
            label = part.label, rotation = part.rotation,
            base = sim?.input(cell, 0) == true, collector = sim?.input(cell, 1) == true, emitter = sim?.output(cell, 0) == true,
        )
        return
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        when (part.id) {
            "SWITCH" -> SlideSwitch(part.switchOn)
            "POWER" -> PowerTerminal()
            "LED" -> Led(sim?.input(cell, 0) == true)
            else -> ChipGlyph(item.symbol, lit = part.kind != null, Modifier.padding(horizontal = 4.dp), compact = true)
        }
        if (part.id != "POWER") {
            Text(
                part.label, fontFamily = BbFonts.Mono, fontSize = 10.sp, maxLines = 1,
                color = if (part.fixed) Bb.Text else Pcb.Silk, fontWeight = if (part.fixed) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}

/** How tall parts stand off the board: the top is drawn this much higher, with a darker side below it. */
private val LIFT = 5.dp

/** A 3D slide switch seen from above: a dark base with a side, and a knob that slides (back and green = 1). */
@Composable
private fun SlideSwitch(on: Boolean) {
    Canvas(Modifier.size(28.dp, 44.dp)) {
        val lift = LIFT.toPx(); val r = CornerRadius(6.dp.toPx())
        val w = size.width; val h = size.height - lift
        drawRoundRect(Color(0x66000000), Offset(3.dp.toPx(), lift + 3.dp.toPx()), Size(w - 2.dp.toPx(), h), r)       // shadow
        drawRoundRect(Color(0xFF12161C), Offset(0f, lift), Size(w, h), r)                                             // side
        drawRoundRect(Color(0xFF20262F), Offset.Zero, Size(w, h), r)                                                  // top
        drawRoundRect(Color(0xFF3A4352), Offset.Zero, Size(w, h), r, style = Stroke(1.dp.toPx()))
        val kw = w - 8.dp.toPx(); val kh = h * 0.42f
        val ky = if (on) 4.dp.toPx() else h - kh - 4.dp.toPx() - 3.dp.toPx()
        drawRoundRect(if (on) Color(0xFF25A04B) else Color(0xFF3A4352), Offset(4.dp.toPx(), ky + 3.dp.toPx()), Size(kw, kh), CornerRadius(4.dp.toPx()))
        drawRoundRect(
            Brush.linearGradient(if (on) listOf(Color(0xFF7CF29A), Color(0xFF3FCF6A)) else listOf(Color(0xFF8A94A3), Color(0xFF5B6575))),
            Offset(4.dp.toPx(), ky), Size(kw, kh), CornerRadius(4.dp.toPx()),
        )
    }
}

/** The permanent power input: an amber screw terminal with a side, always live. */
@Composable
private fun PowerTerminal() {
    Column(
        Modifier.background(Color(0xFFB9821F), RoundedCornerShape(7.dp)).padding(bottom = LIFT)
            .background(Brush.linearGradient(listOf(Color(0xFFFFD27A), Bb.Accent)), RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(2) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(Brush.radialGradient(listOf(Color(0xFFE8ECF2), Color(0xFF8A94A3)))))
            }
        }
        Text("IN +5V", fontFamily = BbFonts.Mono, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = Bb.OnAccent)
    }
}

/** A round 5 mm LED seen from above at the board's angle: a rim, then the lens on top; it glows green when lit. */
@Composable
private fun Led(lit: Boolean) {
    Canvas(Modifier.size(38.dp)) {
        val c = Offset(size.width / 2, size.height / 2 + 2.dp.toPx())
        val lift = LIFT.toPx()
        if (lit) drawCircle(Brush.radialGradient(listOf(Bb.High.copy(alpha = 0.45f), Color.Transparent), c, size.minDimension / 2), size.minDimension / 2, c)
        drawCircle(Color(0x66000000), 13.dp.toPx(), c + Offset(2.dp.toPx(), 3.dp.toPx()))                            // shadow
        drawCircle(if (lit) Color(0xFF1F7A43) else Color(0xFF3A4352), 13.dp.toPx(), c)                               // rim
        val top = c - Offset(0f, lift)
        drawCircle(if (lit) Color(0xFF25A04B) else Color(0xFF141C17), 10.dp.toPx(), c - Offset(0f, lift / 2))      // lens side
        drawCircle(
            Brush.radialGradient(
                if (lit) listOf(Color(0xFFF0FFF4), Bb.High, Color(0xFF25A04B)) else listOf(Color(0xFF6B7A70), Color(0xFF2A3B31), Color(0xFF18221C)),
                top - Offset(3.dp.toPx(), 3.dp.toPx()), 13.dp.toPx(),
            ),
            10.dp.toPx(), top,
        )
        drawCircle(Color.White.copy(alpha = if (lit) 0.85f else 0.3f), 2.5.dp.toPx(), top - Offset(3.5.dp.toPx(), 3.5.dp.toPx()))
    }
}

/**
 * A transistor seen from above at the board's angle: a low black part with its NPN symbol printed on top and silver leads
 * out of three sides. B, C and E leave where the symbol's leads point (B left, C top, E bottom) and turn with [rotation];
 * the part's side stays at the front, because that is where the board shows thickness. Each lead lights up with a 1.
 */
@Composable
private fun Transistor3D(label: String, rotation: Int, base: Boolean, collector: Boolean, emitter: Boolean) {
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.fillMaxSize()) {
        val m = minOf(size.width, size.height)
        val u = m / 68f                                  // footprint runs from -34 to 34 units, like TRANSISTOR_PINS
        val c = Offset(size.width / 2, size.height / 2)
        val lift = LIFT.toPx()
        fun p(x: Float, y: Float) = Offset(c.x + x * u, c.y + y * u)
        val lit = { on: Boolean -> if (on) Bb.High else Pcb.Lead }
        // silver leads on the board, turned with the part
        rotate(rotation.toFloat(), c) {
            drawLine(lit(base), p(-34f, 0f), p(-24f, 0f), 4.dp.toPx(), cap = StrokeCap.Round)
            drawLine(lit(collector), p(8f, -34f), p(8f, -24f), 4.dp.toPx(), cap = StrokeCap.Round)
            drawLine(lit(emitter), p(8f, 34f), p(8f, 24f), 4.dp.toPx(), cap = StrokeCap.Round)
        }
        // body: shadow, side (front), top
        val half = 26f * u
        val r = CornerRadius(6.dp.toPx())
        drawRoundRect(Color(0x77000000), Offset(c.x - half + 3.dp.toPx(), c.y - half + 4.dp.toPx()), Size(half * 2, half * 2), r)
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF2A2F39), Color(0xFF111419))), Offset(c.x - half, c.y - half), Size(half * 2, half * 2), r)
        val top = Offset(c.x - half, c.y - half - lift)
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFF4A5262), Color(0xFF2B303A)), top, top + Offset(half * 2, half * 2)), top, Size(half * 2, half * 2), r)
        drawRoundRect(Color(0xFF6B7484), top, Size(half * 2, half * 2), r, style = Stroke(1.dp.toPx()))
        // the NPN symbol printed on top, turned with the part
        val tc = Offset(c.x, c.y - lift)
        fun q(x: Float, y: Float) = Offset(tc.x + x * u, tc.y + y * u)
        val sw = 1.8.dp.toPx()
        rotate(rotation.toFloat(), tc) {
            drawCircle(Color(0xFFC5CCD6), 12f * u, tc, style = Stroke(1.2.dp.toPx()))
            drawLine(lit(base), q(-26f, 0f), q(-6f, 0f), sw)
            drawLine(Color(0xFFE8ECF2), q(-6f, -8.5f), q(-6f, 8.5f), 2.4.dp.toPx())
            drawLine(lit(collector), q(-6f, -4f), q(8f, -12f), sw); drawLine(lit(collector), q(8f, -12f), q(8f, -26f), sw)
            drawLine(lit(emitter), q(-6f, 4f), q(8f, 12f), sw); drawLine(lit(emitter), q(8f, 12f), q(8f, 26f), sw)
            drawPath(Path().apply { moveTo(q(8f, 12f).x, q(8f, 12f).y); lineTo(q(2.2f, 11.7f).x, q(2.2f, 11.7f).y); lineTo(q(4.8f, 7.2f).x, q(4.8f, 7.2f).y); close() }, lit(emitter))
        }
        // the part's name on its front edge
        val name = measurer.measure(label, TextStyle(color = Color(0xFF8A94A3), fontFamily = BbFonts.Mono, fontWeight = FontWeight.Bold, fontSize = 8.sp))
        drawText(name, topLeft = Offset(c.x - name.size.width / 2f, c.y + half - name.size.height - 1.dp.toPx()))
    }
}

private fun cellDescription(s: EditorState, i: Int, part: PlacedPart?, item: PaletteItem?): String {
    if (part == null) return "Cell ${s.cellName(i)}: empty"
    val state = when (part.id) {
        "SWITCH" -> if (part.switchOn) ", on" else ", off"
        "LED" -> if (s.sim?.input(i, 0) == true) ", lit" else ", dark"
        "TRANSISTOR" -> if (s.sim?.output(i, 0) == true) ", conducting" else ", off"
        "POWER" -> ", +5V"
        else -> ""
    }
    return "Cell ${s.cellName(i)}: ${part.label}, ${item?.name ?: part.id}$state"
}

/** Place / Wire / Probe / Erase: what a tap on the board does. */
@Composable
fun BoardToolBar(mode: BoardTool, onMode: (BoardTool) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Bb.SurfaceSunken)
            .border(1.dp, Bb.BorderSubtle, RoundedCornerShape(12.dp)).padding(4.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BoardTool.entries.forEach { t ->
            val on = t == mode
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(9.dp))
                    .background(if (on) Bb.AccentBg else Color.Transparent)
                    .then(if (on) Modifier.border(1.5.dp, Bb.Accent, RoundedCornerShape(9.dp)) else Modifier)
                    .selectable(selected = on, role = Role.RadioButton) { onMode(t) },
                contentAlignment = Alignment.Center,
            ) { Text(t.label, color = if (on) Bb.Accent else Bb.TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** Context actions under the board. Buttons scroll sideways if they don't fit. */
@Composable
fun EditorActionBar(s: EditorState, actions: EditorActions, emptyHint: String, idleHint: String) {
    val focused = s.focused?.let { s.placed[it] }
    val pending = s.pending
    Column(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val (line, color) = when {
            pending?.targetCell != null ->
                "Connect ${Editor.pinLabel(s, pending.fromCell, pending.fromPin)} to which input of ${s.placed[pending.targetCell]?.label}?" to Bb.Accent
            pending != null -> "Wiring from ${Editor.pinLabel(s, pending.fromCell, pending.fromPin)}: tap the part to connect to" to Bb.Accent
            s.message != null -> s.message to Bb.TextSecondary
            s.mode == BoardTool.WIRE -> "Wire: tap the part the wire starts from." to Bb.TextMuted
            s.mode == BoardTool.PROBE -> "Probe: tap a part to read its pins." to Bb.TextMuted
            s.mode == BoardTool.ERASE -> "Erase: tap a part to remove it and its wires." to Bb.TextMuted
            focused != null && focused.kind == null -> "${focused.label} can't be wired yet." to Bb.TextMuted
            focused != null -> ("${focused.label} selected" + (if (focused.id == "SWITCH") " · tap it to flip" else "")) to Bb.Text
            s.tool != null -> "Placing ${s.tool.lowercase().replaceFirstChar { it.uppercase() }}: tap an empty cell" to Bb.Accent
            s.placed.values.none { !it.fixed } -> emptyHint to Bb.TextMuted
            else -> idleHint to Bb.TextMuted
        }
        Text(line, style = BbType.Body.copy(color = color), maxLines = 2)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                pending?.targetCell != null -> {
                    s.placed[pending.targetCell]?.kind?.inputs?.forEachIndexed { pin, name ->
                        SmallAction("Input $name", accent = true) { actions.chooseTargetPin(pin) }
                    }
                    SmallAction("Cancel", onClick = actions.cancelWire)
                }
                pending != null -> SmallAction("Cancel wire", onClick = actions.cancelWire)
                focused != null && s.mode != BoardTool.PROBE -> {
                    focused.kind?.outputs?.let { outs ->
                        outs.forEachIndexed { pin, name ->
                            SmallAction(if (outs.size == 1) "Start wire" else "Wire from $name", accent = true) { actions.startWire(pin) }
                        }
                    }
                    if (focused.id == "TRANSISTOR") SmallAction("Rotate 90°", onClick = actions.rotate)
                    if (s.wires.any { it.fromPart == s.focused || it.toPart == s.focused }) SmallAction("Unwire", onClick = actions.unwire)
                    if (!focused.fixed) SmallAction("Remove", danger = true, onClick = actions.remove)
                }
                s.tool != null -> SmallAction("Done placing", onClick = actions.donePlacing)
            }
        }
    }
}

@Composable
fun SmallAction(text: String, danger: Boolean = false, accent: Boolean = false, onClick: () -> Unit) {
    val (bg, border, fg) = when {
        danger -> Triple(Bb.ErrorBg, Bb.ErrorBorder, Bb.ErrorText)
        accent -> Triple(Bb.AccentBg, Bb.Accent, Bb.Accent)
        else -> Triple(Bb.Surface, Bb.Border, Bb.Text)
    }
    Box(
        Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}
