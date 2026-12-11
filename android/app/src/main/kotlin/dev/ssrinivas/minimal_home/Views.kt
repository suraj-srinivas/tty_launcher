package dev.ssrinivas.minimal_home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextPaint
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewOutlineProvider
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.Space
import kotlin.math.roundToInt

// ---------------------------------------------------------------- metrics ---

fun Context.dp(value: Float): Float = value * resources.displayMetrics.density
fun Context.dpI(value: Float): Int = dp(value).roundToInt()

/** sp -> px, with the design's type scale and a 1.25 system-font clamp. */
fun Context.textPx(palette: Palette, sp: Float): Float {
    val metrics = resources.displayMetrics
    val scaledDensity = metrics.scaledDensity.coerceAtMost(metrics.density * 1.25f)
    return palette.scaled(sp) * scaledDensity
}

fun textPaint(palette: Palette, context: Context, sp: Float): TextPaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = context.textPx(palette, sp)
        typeface = palette.typeface(context)
        isSubpixelText = true
    }

/** A rounded terminal panel: surface fill, 1 px line frame, 10 dp radius. */
fun cardDrawable(context: Context, palette: Palette): GradientDrawable =
    GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = context.dp(10f)
        setColor(palette.surface)
        setStroke(context.dpI(1f), palette.line)
    }

fun searchDrawable(context: Context, palette: Palette, focused: Boolean): GradientDrawable =
    GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = context.dp(10f)
        setColor(Color.TRANSPARENT)
        setStroke(context.dpI(1f), if (focused) palette.fg else palette.line)
    }

// ------------------------------------------------------------------ icons ---

enum class Glyph(val asset: String, val semantic: String) {
    UP("icons/arrow_up.png", "up"),
    RIGHT("icons/arrow_right.png", "right"),
    DOWN("icons/arrow_down.png", "down"),
    LEFT("icons/arrow_left.png", "left"),
    ENTER("icons/enter.png", "enter"),
    PHONE("icons/phone.png", "phone"),
    CAMERA("icons/camera.png", "camera"),
    SETTINGS("icons/settings.png", "open settings"),
}

object Icons {
    private val cache = HashMap<Glyph, Bitmap>()

    @Synchronized
    fun bitmap(context: Context, glyph: Glyph): Bitmap {
        cache[glyph]?.let { return it }
        val loaded = context.assets.open(glyph.asset).use { BitmapFactory.decodeStream(it) }
        cache[glyph] = loaded
        return loaded
    }
}

// ----------------------------------------------------------------- keycaps ---

/**
 * One control key. A single rounded frame on a faint foreground wash, an icon
 * tinted to the accent, and raw press handling: up/down repeat after 350 ms and
 * then every 110 ms; enter and page keys fire on release. Returning true from
 * [onTouchEvent] also stops the home page's long-press-to-settings.
 */
class KeycapView(
    context: Context,
    private val palette: Palette,
    private val glyph: Glyph,
    private val boxed: Boolean = true,
    private val emphasized: Boolean = false,
    private val repeat: Boolean = false,
    private val actOnRelease: Boolean = false,
    private val iconSizeDp: Float = 24f,
    private val action: () -> Unit,
) : View(context) {
    private val handler = Handler(Looper.getMainLooper())
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isFilterBitmap = true
        isDither = true
    }
    private val icon: Bitmap = Icons.bitmap(context, glyph)
    private val corner = context.dp(8f)
    private val rect = RectF()
    private val iconRect = RectF()
    private val accentFilter = PorterDuffColorFilter(palette.accent, PorterDuff.Mode.SRC_IN)
    private val fgFilter = PorterDuffColorFilter(palette.fg, PorterDuff.Mode.SRC_IN)
    private val mutedFilter = PorterDuffColorFilter(palette.muted, PorterDuff.Mode.SRC_IN)
    private var pressed = false

    private val repeatRunnable = object : Runnable {
        override fun run() {
            if (!pressed) return
            action()
            handler.postDelayed(this, 110)
        }
    }

    init {
        setWillNotDraw(false)
        isClickable = true
        isFocusable = true
        contentDescription = glyph.semantic
        // A soft, fill-only keycap. Elevation gives a subtle ambient shadow
        // without drawing a frame; the terminal card keeps its own outline.
        elevation = context.dp(1.5f)
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, corner)
            }
        }
    }

    fun setPressedState(value: Boolean) {
        if (pressed == value) return
        pressed = value
        elevation = context.dp(if (value) 0.5f else 1.5f)
        invalidate()
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                handler.removeCallbacks(repeatRunnable)
                setPressedState(true)
                if (!actOnRelease) {
                    if (repeat) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    action()
                }
                if (repeat) handler.postDelayed(repeatRunnable, 350)
                return true
            }
            android.view.MotionEvent.ACTION_UP -> {
                val wasPressed = pressed
                setPressedState(false)
                handler.removeCallbacks(repeatRunnable)
                if (wasPressed && actOnRelease) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    action()
                }
                if (wasPressed) performClick()
                return true
            }
            android.view.MotionEvent.ACTION_CANCEL -> {
                setPressedState(false)
                handler.removeCallbacks(repeatRunnable)
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun performAccessibilityAction(actionId: Int, arguments: Bundle?): Boolean {
        // TalkBack activates a clickable View through ACTION_CLICK, which the
        // default implementation routes to performClick(). A key's action is
        // deliberately not tied to performClick(), because touch already fires
        // it on down/up; so handle the accessibility click explicitly.
        if (actionId == AccessibilityNodeInfo.ACTION_CLICK) {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            action()
            return true
        }
        return super.performAccessibilityAction(actionId, arguments)
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(repeatRunnable)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        rect.set(0f, 0f, w, h)
        val inset = context.dp(0.5f)
        rect.inset(inset, inset)

        // Keycaps are fill-only: no frame. The terminal card keeps its border.
        if (boxed) {
            val base = if (emphasized) palette.accent else palette.fg
            val alpha = when {
                pressed -> 0.16f
                emphasized -> 0.10f
                else -> 0.06f
            }
            fillPaint.color = Palette.withAlpha(base, alpha)
            canvas.drawRoundRect(rect, corner, corner, fillPaint)
        } else {
            fillPaint.color = if (pressed) Palette.withAlpha(palette.fg, 0.10f) else Color.TRANSPARENT
            canvas.drawRoundRect(rect, corner, corner, fillPaint)
        }

        val size = context.dp(iconSizeDp)
        val left = (w - size) / 2f
        val top = (h - size) / 2f
        iconPaint.colorFilter = when {
            boxed -> accentFilter
            pressed -> fgFilter
            else -> mutedFilter
        }
        iconRect.set(left, top, left + size, top + size)
        canvas.drawBitmap(icon, null, iconRect, iconPaint)
    }
}

// ------------------------------------------------------------- home drawer ---

/**
 * The boxed favourites card. Rows are drawn on one canvas: with the pad as the
 * only scroller there is no need for a view per row, and a cursor move repaints
 * just this card. The selected row is accent `> app`, idle rows have a leading
 * space.
 */
class HomeCardView(context: Context, private val palette: Palette) : View(context) {
    private val paint = textPaint(palette, context, 16f)
    private val boldPaint = textPaint(palette, context, 16f).apply {
        typeface = palette.typeface(context, bold = true)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val clipPath = Path()
    private val cardRect = RectF()
    private val clipRect = RectF()
    private var rowHeight = context.textPx(palette, 16f) * 1.6f

    private var rows: List<FavoriteRow> = emptyList()
    private var selected = 0
    private var offset = 0f
    private var animator: android.animation.ValueAnimator? = null

    init {
        setWillNotDraw(false)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }

    private fun updateAccessibility() {
        val label = rows.getOrNull(selected)?.let { palette.label(it.label) }
        contentDescription = if (label == null) {
            "Favourites. No apps."
        } else {
            "Favourites. $label selected. ${rows.size} apps. Use the arrow keys to move and Enter to open."
        }
    }

    fun setContent(rows: List<FavoriteRow>, selected: Int) {
        this.rows = rows
        this.selected = selected.coerceIn(0, (rows.size - 1).coerceAtLeast(0))
        offset = revealOffset(this.selected)
        updateAccessibility()
        invalidate()
    }

    fun setSelected(index: Int, animate: Boolean = true) {
        val next = index.coerceIn(0, (rows.size - 1).coerceAtLeast(0))
        selected = next
        updateAccessibility()
        if (height == 0) {
            // Called while the page is being rebuilt, before layout. Don't guess
            // a viewport from 0; reveal once the card has a real height.
            offset = 0f
            invalidate()
            post { if (height > 0) setSelected(next, animate = false) }
            return
        }
        val target = revealOffset(next)
        if (!animate || target == offset) {
            offset = target
            invalidate()
            return
        }
        animator?.cancel()
        animator = android.animation.ValueAnimator.ofFloat(offset, target).apply {
            duration = 140
            interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener {
                offset = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun viewportHeight(): Float =
        (height.toFloat() - context.dp(14f) - context.dp(12f) - context.dp(2f)).coerceAtLeast(0f)

    private fun revealOffset(index: Int): Float {
        if (rows.isEmpty()) return 0f
        val viewport = viewportHeight()
        val maxOffset = (rows.size * rowHeight - viewport).coerceAtLeast(0f)
        val rowTop = index * rowHeight
        var target = offset
        if (rowTop < target) target = rowTop
        if (rowTop + rowHeight > target + viewport) target = rowTop + rowHeight - viewport
        return target.coerceIn(0f, maxOffset)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        cardRect.set(0f, 0f, w, h)
        fillPaint.color = palette.surface
        canvas.drawRoundRect(cardRect, context.dp(10f), context.dp(10f), fillPaint)

        val inset = context.dp(0.5f)
        cardRect.inset(inset, inset)
        framePaint.strokeWidth = context.dp(1f)
        framePaint.color = palette.line
        canvas.drawRoundRect(cardRect, context.dp(10f), context.dp(10f), framePaint)

        clipPath.reset()
        clipRect.set(0f, 0f, w, h)
        clipPath.addRoundRect(clipRect, context.dp(9f), context.dp(9f), Path.Direction.CW)
        val saved = canvas.save()
        canvas.clipPath(clipPath)

        if (rows.isNotEmpty()) {
            val padX = context.dp(18f)
            val padTop = context.dp(14f)
            val viewportBottom = (h - context.dp(12f) - context.dp(1f)).coerceAtLeast(padTop)
            val fm = paint.fontMetrics
            for (i in rows.indices) {
                val rowTop = padTop + i * rowHeight - offset
                if (rowTop + rowHeight <= padTop - 0.5f || rowTop >= viewportBottom) continue
                val isSelected = i == selected
                val p = if (isSelected) boldPaint else paint
                p.color = if (isSelected) palette.accent else palette.fg
                val prefix = if (isSelected) "> " else "  "
                val baseline = rowTop + rowHeight / 2f - (p.ascent() + p.descent()) / 2f
                canvas.save()
                canvas.clipRect(0f, padTop, w, viewportBottom)
                canvas.drawText(prefix, padX, baseline, p)
                val prefixWidth = p.measureText(prefix)
                val available = w - padX * 2f - prefixWidth
                val label = palette.label(rows[i].label)
                val text = TextUtils.ellipsize(label, p, available, TextUtils.TruncateAt.END)
                canvas.drawText(text, 0, text.length, padX + prefixWidth, baseline, p)
                canvas.restore()
            }
        }
        canvas.restoreToCount(saved)
    }
}

// ------------------------------------------------------------------ header ---

/** Label-free battery bar: brackets, ten cells, optional charging bolt. */
class BatteryMeterView(context: Context, private val palette: Palette) : View(context) {
    private val text = textPaint(palette, context, 14f).apply { color = palette.headerMuted }
    private val cellFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bolt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accent }
    private val boltPath = Path()
    private var level = 0
    private var charging = false

    fun setReading(level: Int, charging: Boolean) {
        if (this.level == level && this.charging == charging) return
        this.level = level.coerceIn(0, 100)
        this.charging = charging
        contentDescription = "Battery ${this.level} percent" + if (charging) ", charging" else ""
        // The meter's width depends on the percentage digits and the bolt.
        requestLayout()
        invalidate()
    }

    private val cellWidth = context.dp(palette.scaled(7f))
    private val cellHeight = context.dp(palette.scaled(12f))
    private val cellGap = context.dp(palette.scaled(1.5f))
    private val boltSpace = context.dp(palette.scaled(7f)) + context.dp(10f)
    private val boltHeight = context.dp(16f)

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val textHeight = text.fontMetrics.let { it.descent - it.ascent }
        val pctWidth = text.measureText(" 100%")
        val width = text.measureText("[") + cellWidth * 10f + cellGap * 10f +
            text.measureText("]") + pctWidth + if (charging) boltSpace else 0f
        val height = maxOf(textHeight, cellHeight, if (charging) boltHeight else 0f).toInt()
        setMeasuredDimension(width.roundToInt() + 1, height)
    }

    override fun onDraw(canvas: Canvas) {
        val cy = height / 2f
        val baseline = cy - (text.ascent() + text.descent()) / 2f
        var x = 0f
        canvas.drawText("[", x, baseline, text)
        x += text.measureText("[")

        val filled = (level / 10f).roundToInt().coerceIn(0, 10)
        val top = cy - cellHeight / 2f
        for (i in 0 until 10) {
            cellFill.color = if (i < filled) palette.fg else Palette.withAlpha(palette.muted, 0.30f)
            canvas.drawRect(x, top, x + cellWidth, top + cellHeight, cellFill)
            x += cellWidth + cellGap
        }
        canvas.drawText("]", x, baseline, text)
        x += text.measureText("]")
        canvas.drawText(" ${level.coerceIn(0, 100)}%", x, baseline, text)

        if (charging) {
            x += text.measureText(" ${level.coerceIn(0, 100)}%") + context.dp(palette.scaled(7f))
            val w = context.dp(10f)
            val h = boltHeight
            val t = cy - h / 2f
            boltPath.reset()
            boltPath.moveTo(x + w * 0.58f, t)
            boltPath.lineTo(x, t + h * 0.58f)
            boltPath.lineTo(x + w * 0.42f, t + h * 0.58f)
            boltPath.lineTo(x + w * 0.30f, t + h)
            boltPath.lineTo(x + w, t + h * 0.40f)
            boltPath.lineTo(x + w * 0.55f, t + h * 0.40f)
            boltPath.close()
            canvas.drawPath(boltPath, bolt)
        }
    }
}

/** Faint CRT scanlines over the whole page, only for the phosphor presets. */
class ScanlineView(context: Context) : View(context) {
    private val paint = Paint().apply { color = 0x18000000 }

    init {
        setWillNotDraw(false)
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        val step = context.dp(3f)
        var y = 0f
        while (y < height) {
            canvas.drawRect(0f, y, width.toFloat(), y + context.dp(1f), paint)
            y += step
        }
    }
}

// ------------------------------------------------------------------- pads ---

fun spacer(context: Context, heightDp: Float): Space = Space(context).apply {
    layoutParams = LinearLayout.LayoutParams(1, context.dpI(heightDp))
}

fun keycap(
    context: Context,
    palette: Palette,
    glyph: Glyph,
    widthDp: Float,
    heightDp: Float,
    iconSizeDp: Float,
    boxed: Boolean = true,
    emphasized: Boolean = false,
    repeat: Boolean = false,
    actOnRelease: Boolean = false,
    action: () -> Unit,
): KeycapView = KeycapView(
    context = context,
    palette = palette,
    glyph = glyph,
    boxed = boxed,
    emphasized = emphasized,
    repeat = repeat,
    actOnRelease = actOnRelease,
    iconSizeDp = iconSizeDp,
    action = action,
).apply {
    layoutParams = LinearLayout.LayoutParams(context.dpI(widthDp), context.dpI(heightDp))
}

/**
 * The control column: up, enter, down, then an optional left/right page key.
 * Home uses 62x60 keys with a boxed right key; the apps page uses 74x56 keys,
 * a boxed left key and 48 dp of empty space below.
 */
fun navPad(
    context: Context,
    palette: Palette,
    keyWidthDp: Float = 74f,
    keyHeightDp: Float = 56f,
    iconSizeDp: Float = 24f,
    gapDp: Float = 12f,
    pageGapDp: Float = 20f,
    bottomPadDp: Float = 0f,
    emphasizeEnter: Boolean = false,
    onUp: () -> Unit,
    onEnter: () -> Unit,
    onDown: () -> Unit,
    onLeft: (() -> Unit)? = null,
    onRight: (() -> Unit)? = null,
): LinearLayout {
    val pad = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        clipChildren = false
        clipToPadding = false
    }
    pad.addView(
        keycap(context, palette, Glyph.UP, keyWidthDp, keyHeightDp, iconSizeDp, repeat = true, action = onUp),
    )
    pad.addView(spacer(context, gapDp))
    pad.addView(
        keycap(
            context, palette, Glyph.ENTER, keyWidthDp, keyHeightDp, iconSizeDp,
            emphasized = emphasizeEnter, actOnRelease = true, action = onEnter,
        ),
    )
    pad.addView(spacer(context, gapDp))
    pad.addView(
        keycap(context, palette, Glyph.DOWN, keyWidthDp, keyHeightDp, iconSizeDp, repeat = true, action = onDown),
    )
    if (onLeft != null || onRight != null) {
        pad.addView(spacer(context, pageGapDp))
        if (onLeft != null) {
            pad.addView(
                keycap(
                    context, palette, Glyph.LEFT, keyWidthDp, keyHeightDp, iconSizeDp,
                    boxed = true, actOnRelease = true, action = onLeft,
                ),
            )
        }
        if (onLeft != null && onRight != null) pad.addView(spacer(context, gapDp))
        if (onRight != null) {
            pad.addView(
                keycap(
                    context, palette, Glyph.RIGHT, keyWidthDp, keyHeightDp, iconSizeDp,
                    boxed = true, actOnRelease = true, action = onRight,
                ),
            )
        }
    }
    if (bottomPadDp > 0f) pad.addView(spacer(context, bottomPadDp))
    return pad
}

/** Clip a card's children (the app ListView) to its rounded outline. */
private val cardOutline = object : ViewOutlineProvider() {
    override fun getOutline(view: View, outline: Outline) {
        outline.setRoundRect(0, 0, view.width, view.height, view.context.dp(10f))
    }
}

fun roundedFrame(context: Context, palette: Palette): android.widget.FrameLayout =
    android.widget.FrameLayout(context).apply {
        background = cardDrawable(context, palette)
        clipToOutline = true
        outlineProvider = cardOutline
    }
