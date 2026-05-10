package com.minddump.service.overlay

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.minddump.service.sidebar.AddSmartSidebarSlotActivity
import com.minddump.service.sidebar.SmartSidebarLog
import com.minddump.service.sidebar.SmartSidebarSlot
/**
 * Minimal right-edge handle + sidebar panel overlay ([WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY]).
 * All attach/remove runs on the main thread.
 */
class SmartSidebarOverlayController(
    private val service: AccessibilityService,
) {
    private val windowManager: WindowManager =
        service.getSystemService(WindowManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var handleRoot: FrameLayout? = null
    private var panelRoot: FrameLayout? = null
    private var panelSlotGrid: LinearLayout? = null
    private var activePopup: PopupMenu? = null

    /** Mirrors settings; when false, overlays must not be visible. */
    private var desiredHandleVisible: Boolean = false

    /** True while the sidebar panel window is attached (handle is hidden). */
    private var panelShowing: Boolean = false

    private var latestSlots: List<SmartSidebarSlot> = emptyList()

    /** Callback invoked when the user requests to remove a slot. */
    var onRemoveSlot: ((SmartSidebarSlot) -> Unit)? = null

    fun onSlotsUpdated(slots: List<SmartSidebarSlot>) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { onSlotsUpdated(slots) }
            return
        }
        latestSlots = slots
        panelSlotGrid?.let { host ->
            populateSlotGrid(host, slots)
        }
    }

    fun setShowHandle(show: Boolean) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { setShowHandle(show) }
            return
        }
        desiredHandleVisible = show
        if (!show) {
            activePopup?.dismiss()
            activePopup = null
            removePanelInternal()
            removeHandleInternal()
            panelSlotGrid = null
            panelShowing = false
            return
        }
        if (!panelShowing) {
            attachHandleIfNeeded()
        }
    }

    fun dispose() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dispose() }
            return
        }
        desiredHandleVisible = false
        panelShowing = false
        panelSlotGrid = null
        activePopup?.dismiss()
        activePopup = null
        removePanelInternal()
        removeHandleInternal()
    }

    private fun attachHandleIfNeeded() {
        if (!desiredHandleVisible || panelShowing) return
        if (handleRoot != null) return

        val density = service.resources.displayMetrics.density
        fun dp(value: Float): Int = (value * density).toInt()

        val strip = FrameLayout(service).apply {
            val bg = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFFE8E8EE.toInt(), 0xFFD0D0DC.toInt()),
            ).apply {
                cornerRadius = dp(6f).toFloat()
            }
            background = bg
        }

        val stripLp = FrameLayout.LayoutParams(dp(HANDLE_VISUAL_WIDTH_DP), dp(HANDLE_HEIGHT_DP)).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        strip.layoutParams = stripLp

        val root = FrameLayout(service).apply {
            addView(strip)
            contentDescription = HANDLE_CD
            setOnClickListener { openPanel() }
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }

        val params = WindowManager.LayoutParams(
            dp(HANDLE_TOUCH_WIDTH_DP),
            dp(HANDLE_HEIGHT_DP),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = 0
            y = 0
        }

        try {
            windowManager.addView(root, params)
            handleRoot = root
        } catch (_: Exception) {
            handleRoot = null
        }
    }

    private fun openPanel() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { openPanel() }
            return
        }
        if (!desiredHandleVisible) return
        if (panelRoot != null) return
        panelShowing = true
        removeHandleInternal()

        val density = service.resources.displayMetrics.density
        fun dp(value: Float): Int = (value * density).toInt()

        val screenW = service.resources.displayMetrics.widthPixels
        val panelWidth = dp(PANEL_WIDTH_DP).coerceAtMost((screenW * 0.92f).toInt())

        val scrim = View(service).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            setBackgroundColor(SCRIM_COLOR)
            setOnClickListener { closePanel() }
        }

        val title = TextView(service).apply {
            text = PANEL_TITLE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTextColor(Color.BLACK)
        }

        val slotGrid = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
        }
        panelSlotGrid = slotGrid
        populateSlotGrid(slotGrid, latestSlots)

        val slotScroll = ScrollView(service).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            )
            isFillViewport = true
            addView(
                slotGrid,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
        }

        val addSlotBtn = Button(service).apply {
            text = ADD_SLOT_LABEL
            contentDescription = ADD_SLOT_CD
            setOnClickListener {
                closePanel()
                val intent = Intent(service, AddSmartSidebarSlotActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                try {
                    service.startActivity(intent)
                } catch (t: Exception) {
                    Log.w(SmartSidebarLog.TAG, "open_add_slot_picker_failed", t)
                    Toast.makeText(service, OPEN_PICKER_FAILED, Toast.LENGTH_SHORT).show()
                }
            }
        }

        val closeBtn = Button(service).apply {
            text = PANEL_CLOSE
            setOnClickListener { closePanel() }
        }

        val sidebarColumn = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(16f), dp(16f), dp(16f), dp(16f))
            addView(title)
            addView(slotScroll, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            ).apply { topMargin = dp(12f) })
            addView(addSlotBtn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(12f) })
            addView(closeBtn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(8f) })
            layoutParams = LinearLayout.LayoutParams(panelWidth, LinearLayout.LayoutParams.MATCH_PARENT)
        }

        val row = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
            addView(scrim)
            addView(sidebarColumn)
        }

        val root = FrameLayout(service).apply {
            addView(row)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        try {
            windowManager.addView(root, params)
            panelRoot = root
        } catch (_: Exception) {
            panelRoot = null
            panelSlotGrid = null
            panelShowing = false
            if (desiredHandleVisible) attachHandleIfNeeded()
        }
    }

    private fun populateSlotGrid(host: LinearLayout, slots: List<SmartSidebarSlot>) {
        host.removeAllViews()
        val density = service.resources.displayMetrics.density
        val toPx: (Float) -> Int = { (it * density).toInt() }

        if (slots.isEmpty()) {
            val empty = TextView(service).apply {
                text = SLOTS_EMPTY
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(0xFF444444.toInt())
            }
            host.addView(empty)
            return
        }

        val pairs = slots.chunked(2)
        for (pair in pairs) {
            val row = LinearLayout(service).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    topMargin = toPx(8f)
                }
            }
            for (slot in pair) {
                val cell = makeSlotCell(slot, toPx)
                row.addView(
                    cell,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = if (pair.size == 2 && slot == pair.first()) toPx(8f) else 0
                    },
                )
            }
            if (pair.size == 1) {
                val spacer = View(service).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
                }
                row.addView(spacer)
            }
            host.addView(row)
        }
    }

    private fun makeSlotCell(
        slot: SmartSidebarSlot,
        toPx: (Float) -> Int,
    ): TextView {
        val available = canLaunchSlot(slot)
        val fillColor = if (available) 0xFFF0F0F4.toInt() else 0xFFE8E8ED.toInt()
        val bg = GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = toPx(8f).toFloat()
        }
        return TextView(service).apply {
            text = slot.label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(if (available) Color.BLACK else 0xFF888888.toInt())
            if (!available) alpha = 0.65f
            setPadding(toPx(12f), toPx(14f), toPx(12f), toPx(14f))
            background = bg
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            isLongClickable = !slot.isBuiltinFlash
            setOnClickListener {
                if (!available) {
                    Toast.makeText(service, APP_UNAVAILABLE, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (slot.isBuiltinFlash) {
                    launchBuiltinFlashSlot()
                    closePanel()
                    return@setOnClickListener
                }
                launchSlot(slot)
                closePanel()
            }
            setOnLongClickListener { anchor ->
                if (slot.isBuiltinFlash) return@setOnLongClickListener false
                activePopup?.dismiss()
                val popup = PopupMenu(service, anchor).apply {
                    menu.add(0, MENU_REMOVE_SLOT, 0, REMOVE_SLOT_LABEL)
                    setOnMenuItemClickListener { item ->
                        if (item.itemId == MENU_REMOVE_SLOT) {
                            onRemoveSlot?.invoke(slot)
                            true
                        } else {
                            false
                        }
                    }
                    setOnDismissListener {
                        if (activePopup === this) {
                            activePopup = null
                        }
                    }
                }
                activePopup = popup
                try {
                    popup.show()
                } catch (t: Throwable) {
                    activePopup = null
                    Log.w(SmartSidebarLog.TAG, "show_remove_menu_failed", t)
                    if (!slot.isBuiltinFlash) {
                        onRemoveSlot?.invoke(slot)
                        Toast.makeText(service, SLOT_REMOVED, Toast.LENGTH_SHORT).show()
                    }
                }
                true
            }
        }
    }

    private fun canLaunchSlot(slot: SmartSidebarSlot): Boolean {
        if (slot.isBuiltinFlash) {
            // Always show built-in flash as available (handled by CapsuleOverlayController or app launch)
            return true
        }
        val pm = service.packageManager
        if (!slot.shortcutIntentUri.isNullOrBlank()) {
            val parsed = try {
                Intent.parseUri(
                    slot.shortcutIntentUri,
                    Intent.URI_INTENT_SCHEME or Intent.URI_ANDROID_APP_SCHEME,
                )
            } catch (_: Exception) {
                null
            }
            if (parsed != null && parsed.resolveActivity(pm) != null) {
                return true
            }
        }
        if (!slot.shortcutId.isNullOrBlank() &&
            Build.VERSION.SDK_INT >= 26 &&
            service.getSystemService(LauncherApps::class.java) != null
        ) {
            return true
        }
        val intent = resolveSlotLaunchIntent(slot) ?: return false
        return intent.resolveActivity(pm) != null
    }

    private fun resolveSlotLaunchIntent(slot: SmartSidebarSlot): Intent? {
        if (slot.isBuiltinFlash) {
            // Launch the app's main activity as fallback for built-in flash
            return service.packageManager.getLaunchIntentForPackage(service.packageName)
        }
        if (!slot.shortcutIntentUri.isNullOrBlank()) {
            return try {
                Intent.parseUri(slot.shortcutIntentUri, Intent.URI_INTENT_SCHEME or Intent.URI_ANDROID_APP_SCHEME)
            } catch (_: Exception) {
                null
            }
        }
        if (!slot.shortcutId.isNullOrBlank()) {
            return null
        }
        val pm = service.packageManager
        return try {
            if (!slot.className.isNullOrBlank()) {
                Intent().setComponent(ComponentName(slot.packageName, slot.className))
            } else {
                pm.getLaunchIntentForPackage(slot.packageName)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun launchBuiltinFlashSlot() {
        // Launch the app's main activity for built-in flash capture
        val intent = service.packageManager.getLaunchIntentForPackage(service.packageName) ?: run {
            Toast.makeText(service, LAUNCH_FAILED, Toast.LENGTH_SHORT).show()
            return
        }
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_SINGLE_TOP or
            Intent.FLAG_ACTIVITY_CLEAR_TOP
        try {
            service.startActivity(intent)
        } catch (t: Exception) {
            Log.w(SmartSidebarLog.TAG, "launch_builtin_flash_failed", t)
            Toast.makeText(service, LAUNCH_FAILED, Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchSlot(slot: SmartSidebarSlot) {
        if (!slot.shortcutIntentUri.isNullOrBlank()) {
            val parsed = try {
                Intent.parseUri(
                    slot.shortcutIntentUri,
                    Intent.URI_INTENT_SCHEME or Intent.URI_ANDROID_APP_SCHEME,
                )
            } catch (_: Exception) {
                null
            }
            if (parsed != null && parsed.resolveActivity(service.packageManager) != null) {
                try {
                    service.startActivity(parsed.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                    return
                } catch (t: Exception) {
                    Log.w(SmartSidebarLog.TAG, "launch_shortcut_uri_failed pkg=${slot.packageName}", t)
                }
            }
        }
        if (!slot.shortcutId.isNullOrBlank() && Build.VERSION.SDK_INT >= 26) {
            try {
                val la = service.getSystemService(LauncherApps::class.java) ?: run {
                    Toast.makeText(service, APP_UNAVAILABLE, Toast.LENGTH_SHORT).show()
                    return
                }
                la.startShortcut(
                    slot.packageName,
                    slot.shortcutId!!,
                    null,
                    null,
                    Process.myUserHandle(),
                )
                return
            } catch (t: Throwable) {
                Log.w(
                    SmartSidebarLog.TAG,
                    "launch_startShortcut_failed pkg=${slot.packageName} id=${slot.shortcutId}",
                    t,
                )
                Toast.makeText(service, LAUNCH_FAILED, Toast.LENGTH_SHORT).show()
                return
            }
        }
        val intent = resolveSlotLaunchIntent(slot)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: run {
            Toast.makeText(service, APP_UNAVAILABLE, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            service.startActivity(intent)
        } catch (t: Exception) {
            Log.w(SmartSidebarLog.TAG, "launch_slot_failed pkg=${slot.packageName} cls=${slot.className}", t)
            Toast.makeText(service, LAUNCH_FAILED, Toast.LENGTH_SHORT).show()
        }
    }

    private fun closePanel() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { closePanel() }
            return
        }
        panelShowing = false
        panelSlotGrid = null
        activePopup?.dismiss()
        activePopup = null
        removePanelInternal()
        if (desiredHandleVisible) {
            attachHandleIfNeeded()
        }
    }

    private fun removeHandleInternal() {
        val v = handleRoot ?: return
        handleRoot = null
        safeRemoveOverlay(v)
    }

    private fun removePanelInternal() {
        val v = panelRoot ?: return
        panelRoot = null
        safeRemoveOverlay(v)
    }

    private fun safeRemoveOverlay(view: View) {
        try {
            windowManager.removeViewImmediate(view)
        } catch (_: Exception) {
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        private const val HANDLE_VISUAL_WIDTH_DP = 12f
        private const val HANDLE_TOUCH_WIDTH_DP = 24f
        private const val HANDLE_HEIGHT_DP = 112f
        private const val PANEL_WIDTH_DP = 280f
        private const val SCRIM_COLOR = 0x66000000
        private const val MENU_REMOVE_SLOT = 1

        private const val HANDLE_CD = "智能侧边栏"
        private const val PANEL_TITLE = "快捷启动"
        private const val ADD_SLOT_LABEL = "添加快捷方式"
        private const val ADD_SLOT_CD = "添加"
        private const val OPEN_PICKER_FAILED = "启动失败"
        private const val PANEL_CLOSE = "关闭"
        private const val SLOTS_EMPTY = "暂无快捷方式"
        private const val APP_UNAVAILABLE = "应用不可用"
        private const val REMOVE_SLOT_LABEL = "移除"
        private const val LAUNCH_FAILED = "启动失败"
        private const val SLOT_REMOVED = "已移除"
    }
}
