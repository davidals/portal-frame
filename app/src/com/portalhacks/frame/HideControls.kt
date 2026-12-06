package com.portalhacks.frame

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The trash icon in the top-left corner of the screensaver. A tap hides the photo on screen,
 * and a "Photo hidden · Undo" message shows for a few seconds. On a pair, a tap first asks
 * which photo (Left/Right, or Top/Bottom on a portrait screen).
 *
 * The views go on top of the slideshow's touch overlay, so a tap on them does not close the
 * screensaver. A tap anywhere else works as before.
 *
 * @param canHide true for a photo that this control can hide (Dropbox photos).
 * @param onHide hide the photo for good (save it in the hidden list).
 * @param onUndo take back [onHide].
 */
internal class HideControls(
    private val context: Context,
    root: FrameLayout,
    private val controller: SlideshowController,
    private val canHide: (String) -> Boolean,
    private val onHide: (Slide) -> Unit,
    private val onUndo: (Slide) -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val icon = iconView()
    private val choice = LinearLayout(context)
    private val first = pill("")
    private val second = pill("")
    private val toast = LinearLayout(context)
    private var lastHidden: Slide? = null
    private var lastPosition = -1

    private val hideChoice = Runnable { choice.visibility = View.GONE }
    private val hideToast = Runnable { toast.visibility = View.GONE }

    init {
        val edge = Ui.dp(context, EDGE_DP)
        root.addView(
            icon,
            FrameLayout.LayoutParams(Ui.dp(context, ICON_DP), Ui.dp(context, ICON_DP)).apply {
                gravity = Gravity.TOP or Gravity.START
                leftMargin = edge
                topMargin = edge
            },
        )
        icon.setOnClickListener { onIconTap() }

        choice.orientation = LinearLayout.HORIZONTAL
        choice.addView(first)
        choice.addView(second, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = Ui.dp(context, 8f) })
        choice.visibility = View.GONE
        root.addView(
            choice,
            FrameLayout.LayoutParams(-2, Ui.dp(context, ICON_DP)).apply {
                gravity = Gravity.TOP or Gravity.START
                leftMargin = edge + Ui.dp(context, ICON_DP) + Ui.dp(context, 8f)
                topMargin = edge
            },
        )

        toast.orientation = LinearLayout.HORIZONTAL
        toast.gravity = Gravity.CENTER_VERTICAL
        toast.background = round(SCRIM)
        val pad = Ui.dp(context, 18f)
        toast.setPadding(pad, Ui.dp(context, 10f), Ui.dp(context, 8f), Ui.dp(context, 10f))
        toast.addView(label("Photo hidden", Color.WHITE))
        val undo = label("Undo", Ui.BLUE)
        undo.setPadding(pad, Ui.dp(context, 4f), pad, Ui.dp(context, 4f))
        undo.setOnClickListener { undoLast() }
        toast.addView(undo)
        toast.visibility = View.GONE
        root.addView(
            toast,
            FrameLayout.LayoutParams(-2, -2).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                topMargin = edge
            },
        )
        update()
    }

    /** Show the icon only when a photo that can be hidden is on screen. */
    fun update() {
        val show = controller.currentPhotos().any { canHide(it.id) }
        icon.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) choice.visibility = View.GONE
    }

    private fun onIconTap() {
        val photos = controller.currentPhotos().filter { canHide(it.id) }
        when {
            photos.isEmpty() -> return
            photos.size == 1 -> hide(photos[0])
            else -> askWhich(photos[0], photos[1])
        }
    }

    private fun askWhich(
        a: Slide,
        b: Slide,
    ) {
        val portrait = controller.isScreenPortrait()
        first.text = if (portrait) "Top" else "Left"
        second.text = if (portrait) "Bottom" else "Right"
        first.setOnClickListener { hide(a) }
        second.setOnClickListener { hide(b) }
        choice.visibility = View.VISIBLE
        handler.removeCallbacks(hideChoice)
        handler.postDelayed(hideChoice, MESSAGE_MS)
    }

    private fun hide(slide: Slide) {
        choice.visibility = View.GONE
        onHide(slide)
        lastHidden = slide
        lastPosition = controller.removePhoto(slide.id)
        toast.visibility = View.VISIBLE
        handler.removeCallbacks(hideToast)
        handler.postDelayed(hideToast, MESSAGE_MS)
    }

    private fun undoLast() {
        val slide = lastHidden ?: return
        lastHidden = null
        toast.visibility = View.GONE
        onUndo(slide)
        if (lastPosition >= 0) controller.restorePhoto(slide, lastPosition)
    }

    private fun iconView(): TextView {
        val t = TextView(context)
        t.text = "🗑"
        t.gravity = Gravity.CENTER
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, GLYPH_SP)
        t.background =
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(SCRIM)
            }
        t.contentDescription = "Hide this photo"
        return t
    }

    private fun pill(text: String): TextView {
        val t = label(text, Color.WHITE)
        t.gravity = Gravity.CENTER
        t.background = round(SCRIM)
        val pad = Ui.dp(context, 16f)
        t.setPadding(pad, 0, pad, 0)
        t.height = Ui.dp(context, ICON_DP)
        return t
    }

    private fun label(
        text: String,
        color: Int,
    ): TextView {
        val t = TextView(context)
        t.text = text
        t.setTextColor(color)
        t.typeface = Ui.medium(context)
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
        return t
    }

    private fun round(color: Int) =
        GradientDrawable().apply {
            cornerRadius = Ui.dp(context, CORNER_DP).toFloat()
            setColor(color)
        }

    private companion object {
        const val ICON_DP = 48
        const val EDGE_DP = 20f
        const val CORNER_DP = 24f
        const val GLYPH_SP = 22f
        const val TEXT_SP = 16f
        const val MESSAGE_MS = 5000L
        const val SCRIM = 0x66000000
    }
}
