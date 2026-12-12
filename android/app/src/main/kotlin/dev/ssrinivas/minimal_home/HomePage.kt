package dev.ssrinivas.minimal_home

import android.content.Context
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Screen 1: centred clock/date/battery, the boxed favourites card with the
 * control pad beside it, and phone/camera keycaps at the bottom.
 *
 * The page is built once and kept in the activity's view tree while screen 2 is
 * showing, so returning home never re-inflates the keys.
 */
class HomePage(
    context: Context,
    palette: Palette,
    private val onUp: () -> Unit,
    private val onDown: () -> Unit,
    private val onEnter: () -> Unit,
    private val onMenu: () -> Unit,
    private val onSettings: () -> Unit,
    private val onPhone: () -> Unit,
    private val onCamera: () -> Unit,
) : FrameLayout(context) {

    private val clock = TextView(context)
    private val date = TextView(context)
    private val battery = BatteryMeterView(context, palette)
    val card = HomeCardView(context, palette)
    private val reorderHint = TextView(context).apply {
        text = "(use arrows to move, enter to confirm)"
        typeface = palette.typeface(context)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, context.textPx(palette, 10f))
        setTextColor(Palette.withAlpha(palette.muted, 0.40f))
        includeFontPadding = false
        setPadding(context.dpI(18f), 0, 0, 0)
        visibility = View.GONE
    }

    private var selected = 0
    private val longPressMs = 600L

    // Long-press-to-settings is deliberately detected on release, not with
    // View.setOnLongClickListener. A slow swipe can sit still long enough to
    // trip the platform's 500 ms long-press timer before its first move; this
    // version only opens settings when the whole touch stayed inside touch
    // slop, so a swipe can never open the sheet.
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var touchDownAt = 0L
    private var touchDownX = 0f
    private var touchDownY = 0f
    private var touchMoved = false
    private var touchTracking = false

    init {
        setBackgroundColor(palette.bg)

        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        column.setPadding(context.dpI(16f), 0, context.dpI(16f), context.dpI(8f))
        addView(
            column,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )

        column.addView(View(context), LinearLayout.LayoutParams(1, context.dpI(56f)))

        // Header: 56 sp clock, 14 sp date and the battery meter, all centred.
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        clock.apply {
            gravity = Gravity.CENTER
            typeface = palette.typeface(context, bold = true)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, context.textPx(palette, 56f))
            setTextColor(palette.fg)
            includeFontPadding = false
            setLineSpacing(0f, 1.1f)
        }
        date.apply {
            gravity = Gravity.CENTER
            typeface = palette.typeface(context)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, context.textPx(palette, 14f))
            setTextColor(palette.headerMuted)
            includeFontPadding = false
            setLineSpacing(0f, 1.25f)
        }
        header.addView(clock, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        header.addView(View(context), LinearLayout.LayoutParams(1, context.dpI(4f)))
        header.addView(date, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        header.addView(View(context), LinearLayout.LayoutParams(1, context.dpI(8f)))
        val batteryWrap = FrameLayout(context)
        batteryWrap.addView(battery, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        header.addView(
            batteryWrap,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )
        column.addView(
            header,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )

        // Middle: card + pad, centred between the header and the bottom keys.
        val middleWrap = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
            setPadding(0, context.dpI(28f), 0, context.dpI(12f))
        }
        val middle = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val cardLp = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        middle.addView(card, cardLp)
        val gap = View(context)
        middle.addView(gap, LinearLayout.LayoutParams(context.dpI(12f), 1))
        val pad = navPad(
            context,
            palette,
            keyWidthDp = 62f,
            keyHeightDp = 60f,
            iconSizeDp = 26f,
            gapDp = 12f,
            emphasizeEnter = true,
            onUp = onUp,
            onEnter = onEnter,
            onDown = onDown,
            onMenu = onMenu,
        )
        middle.addView(pad, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        middleWrap.addView(
            middle,
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        // A faint caption floating just above the card's top edge. Its
        // position follows the centred card, so it works at any page height.
        middleWrap.addView(
            reorderHint,
            FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START),
        )
        middleWrap.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            // The hint's layout top already includes the wrapper padding, so
            // offset from its own top to float it above the card.
            val above = middle.top + card.top - reorderHint.top
            reorderHint.translationY = (above - reorderHint.height - context.dp(6f)).toFloat()
        }
        column.addView(
            middleWrap,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f),
        )

        // Bottom: phone and camera split the full width, 12 dp apart.
        val bottom = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val phone = keycap(context, palette, Glyph.PHONE, 158f, 60f, 24f, action = onPhone)
        bottom.addView(phone, LinearLayout.LayoutParams(0, context.dpI(60f), 1f))
        bottom.addView(View(context), LinearLayout.LayoutParams(context.dpI(12f), 1))
        val camera = keycap(context, palette, Glyph.CAMERA, 158f, 60f, 24f, action = onCamera)
        bottom.addView(camera, LinearLayout.LayoutParams(0, context.dpI(60f), 1f))
        column.addView(bottom, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, context.dpI(60f)))

        column.addView(View(context), LinearLayout.LayoutParams(1, context.dpI(16f)))
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchTracking = true
                touchMoved = false
                touchDownAt = SystemClock.uptimeMillis()
                touchDownX = event.x
                touchDownY = event.y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (touchTracking && !touchMoved) {
                    val dx = event.x - touchDownX
                    val dy = event.y - touchDownY
                    if (dx * dx + dy * dy > touchSlop * touchSlop) touchMoved = true
                }
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                touchMoved = true
                return true
            }
            MotionEvent.ACTION_UP -> {
                val held = SystemClock.uptimeMillis() - touchDownAt
                val wasTracking = touchTracking
                touchTracking = false
                if (!touchMoved) {
                    val dx = event.x - touchDownX
                    val dy = event.y - touchDownY
                    if (dx * dx + dy * dy > touchSlop * touchSlop) touchMoved = true
                }
                if (wasTracking && !touchMoved && held >= longPressMs) {
                    performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    onSettings()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                touchTracking = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    fun setFavorites(rows: List<FavoriteRow>) {
        card.setContent(rows, selected)
    }

    fun setSelected(index: Int) {
        selected = index
        card.setSelected(index)
    }

    fun selection(): Int = selected

    /** Enter long-press reorder mode: arrows move the app, enter confirms. */
    fun setReorderMode(on: Boolean) {
        card.setReorderMode(on)
        reorderHint.visibility = if (on) View.VISIBLE else View.GONE
    }

    /** Package under the cursor, for the enter long-press menu. */
    fun selectedPackage(): String? = card.selectedPackage()

    fun setTime(value: String) {
        if (clock.text.toString() != value) clock.text = value
    }

    fun setDate(value: String) {
        if (date.text.toString() != value) date.text = value
    }

    fun setBattery(level: Int, charging: Boolean) = battery.setReading(level, charging)
}
