package dev.personal.sovago.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import dev.personal.sovago.alertsdb.AlertType
import kotlin.math.abs

/**
 * Bong bóng nổi (Overlay) đè lên Google Maps / ứng dụng khác.
 * - Dùng `FLAG_NOT_FOCUSABLE` nên không chặn vùng chạm bên ngoài.
 * - Kéo thả tự do, tự hít cạnh trái/phải và nhớ vị trí cuối cùng.
 * - Có nút `+` mở nhanh bảng chọn 1 chạm lưu điểm cảnh báo cá nhân.
 */
class FloatingAlertOverlay(
    private val context: Context,
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val prefs = context.getSharedPreferences("sova_overlay_pos", Context.MODE_PRIVATE)

    private var rootView: LinearLayout? = null
    private var speedText: TextView? = null
    private var limitText: TextView? = null
    private var infoText: TextView? = null
    private var quickPicker: GridLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var isAdded = false

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (isAdded || !Settings.canDrawOverlays(context)) return

        val screenWidth = context.resources.displayMetrics.widthPixels
        val savedX = prefs.getInt("x", 24)
        val savedY = prefs.getInt("y", 280)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = savedX
            y = savedY
        }
        layoutParams = params

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(Color.parseColor("#E6111827"), dp(18), strokeColor = Color.parseColor("#334155"), strokePx = dp(1))
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        // Vòng tròn biển tốc độ (-- khi chưa có dữ liệu)
        val limitBadge = TextView(context).apply {
            text = "--"
            setTextColor(Color.BLACK)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = circleBg(Color.WHITE, Color.parseColor("#DC2626"), dp(4))
            val size = dp(44)
            layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(10) }
        }
        limitText = limitBadge

        // Tốc độ hiện tại
        val speedCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val spdView = TextView(context).apply {
            text = "0"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
        }
        val unitView = TextView(context).apply {
            text = "km/h"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        }
        speedCol.addView(spdView)
        speedCol.addView(unitView)
        speedText = spdView

        // Nút Lưu nhanh 1 chạm (+)
        val addBtn = TextView(context).apply {
            text = "+"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = circleBg(Color.parseColor("#0284C7"), Color.TRANSPARENT, 0)
            val size = dp(32)
            layoutParams = LinearLayout.LayoutParams(size, size).apply { marginStart = dp(10) }
            setOnClickListener {
                val picker = quickPicker ?: return@setOnClickListener
                picker.visibility = if (picker.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
        }

        topRow.addView(limitBadge)
        topRow.addView(speedCol)
        topRow.addView(addBtn)

        val alertInfo = TextView(context).apply {
            text = "SOVA Go sẵn sàng"
            setTextColor(Color.parseColor("#38BDF8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxWidth = dp(190)
            setPadding(0, dp(4), 0, 0)
            visibility = View.GONE
        }
        infoText = alertInfo

        val picker = buildQuickPicker()
        quickPicker = picker

        root.addView(topRow)
        root.addView(alertInfo)
        root.addView(picker)

        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var downTime = 0L
        var moved = false

        root.setOnTouchListener { _, event ->
            val p = layoutParams ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = p.x
                    startY = p.y
                    downTime = System.currentTimeMillis()
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    p.x = (startX + dx).coerceAtLeast(0)
                    p.y = (startY + dy).coerceAtLeast(dp(24))
                    runCatching { windowManager.updateViewLayout(root, p) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        if (System.currentTimeMillis() - downTime >= 450L) {
                            openMainApp()
                        } else {
                            picker.visibility = if (picker.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                        }
                    } else {
                        // Tự hít cạnh trái/phải
                        val targetX = if (p.x + root.width / 2 < screenWidth / 2) dp(8) else (screenWidth - root.width - dp(8)).coerceAtLeast(dp(8))
                        p.x = targetX
                        runCatching { windowManager.updateViewLayout(root, p) }
                        prefs.edit().putInt("x", p.x).putInt("y", p.y).apply()
                    }
                    true
                }
                else -> false
            }
        }

        rootView = root
        runCatching {
            windowManager.addView(root, params)
            isAdded = true
            render(OverlayBridge.snapshot.value)
        }
    }

    fun render(snapshot: OverlaySnapshot) {
        val root = rootView ?: return
        root.alpha = snapshot.overlayOpacity.coerceIn(0.4f, 1f)
        speedText?.text = snapshot.speedKmh.toString()
        speedText?.setTextColor(if (snapshot.isOverspeed) Color.parseColor("#FCA5A5") else Color.WHITE)
        limitText?.text = snapshot.limitKmh?.toString() ?: "--"
        root.background = roundedBg(
            fillColor = if (snapshot.isOverspeed) Color.parseColor("#EC7F1D1D") else Color.parseColor("#E6111827"),
            radiusPx = dp(18),
            strokeColor = if (snapshot.isOverspeed) Color.parseColor("#EF4444") else Color.parseColor("#334155"),
            strokePx = dp(1),
        )

        val message = when {
            snapshot.upcomingTitle != null && snapshot.upcomingDistanceMeters != null ->
                "${snapshot.upcomingTitle} • ${snapshot.upcomingDistanceMeters} m"
            !snapshot.nextTurnText.isNullOrBlank() -> snapshot.nextTurnText
            else -> null
        }
        infoText?.apply {
            if (message != null) {
                text = message
                visibility = View.VISIBLE
            } else {
                visibility = View.GONE
            }
        }
    }

    fun hide() {
        val view = rootView ?: return
        if (isAdded) {
            runCatching { windowManager.removeView(view) }
        }
        rootView = null
        isAdded = false
    }

    private fun buildQuickPicker(): GridLayout {
        val items = listOf(
            Triple("50", AlertType.SPEED_LIMIT, 50),
            Triple("60", AlertType.SPEED_LIMIT, 60),
            Triple("80", AlertType.SPEED_LIMIT, 80),
            Triple("90", AlertType.SPEED_LIMIT, 90),
            Triple("100", AlertType.SPEED_LIMIT, 100),
            Triple("120", AlertType.SPEED_LIMIT, 120),
            Triple("CAM", AlertType.SPEED_CAMERA, null),
            Triple("KDC", AlertType.RESIDENTIAL_START, null),
            Triple("Chú ý", AlertType.HAZARD_CUSTOM, null),
        )
        return GridLayout(context).apply {
            columnCount = 3
            visibility = View.GONE
            setPadding(0, dp(8), 0, 0)
            for ((label, type, limit) in items) {
                val btn = TextView(context).apply {
                    text = label
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    background = roundedBg(
                        fillColor = if (type == AlertType.SPEED_CAMERA) Color.parseColor("#B91C1C") else Color.parseColor("#1E293B"),
                        radiusPx = dp(8),
                        strokeColor = Color.parseColor("#475569"),
                        strokePx = dp(1),
                    )
                    val lp = GridLayout.LayoutParams().apply {
                        width = dp(52)
                        height = dp(34)
                        setMargins(dp(3), dp(3), dp(3), dp(3))
                    }
                    layoutParams = lp
                    setOnClickListener {
                        OverlayBridge.onQuickPin?.invoke(type, limit)
                        Toast.makeText(context, "Đã lưu: $label", Toast.LENGTH_SHORT).show()
                        visibility = View.GONE
                    }
                }
                addView(btn)
            }
        }
    }

    private fun openMainApp() {
        val clsName = OverlayBridge.openAppClassName ?: return
        runCatching {
            val intent = Intent().apply {
                setClassName(context.packageName, clsName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            context.startActivity(intent)
        }
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        context.resources.displayMetrics,
    ).toInt()

    private fun roundedBg(fillColor: Int, radiusPx: Int, strokeColor: Int, strokePx: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx.toFloat()
            setColor(fillColor)
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }

    private fun circleBg(fillColor: Int, strokeColor: Int, strokePx: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fillColor)
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }
}
