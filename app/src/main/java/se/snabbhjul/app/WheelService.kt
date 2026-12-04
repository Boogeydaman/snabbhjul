package se.snabbhjul.app

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Toast

/**
 * Håller fliken i skärmkanten igång ovanpå alla appar och visar hjulet
 * när man drar från den.
 */
class WheelService : Service() {

    private lateinit var wm: WindowManager
    private var handle: HandleView? = null
    private var wheel: WheelView? = null
    private var items: List<ItemCfg> = emptyList()
    private val iconCache = HashMap<String, Bitmap?>()
    private val dp get() = resources.displayMetrics.density

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        startInForeground()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        Torch.watch(this)
        addHandle()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onDestroy() {
        removeWheel()
        handle?.let { runCatching { wm.removeView(it) } }
        handle = null
        Torch.unwatch(this)
        super.onDestroy()
    }

    private fun params(w: Int, h: Int, touchable: Boolean) = WindowManager.LayoutParams(
        w, h,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            (if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS),
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    @SuppressLint("ClickableViewAccessibility")
    private fun addHandle() {
        val v = HandleView(this)
        val p = params((26 * dp).toInt(), (100 * dp).toInt(), touchable = true).apply {
            x = 0
            y = (110 * dp).toInt()
        }
        // Ett tryck som börjar på fliken fortsätter att levereras hit även när
        // fingret lämnar den, så hela gesten hanteras här.
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> openWheel(view)
                MotionEvent.ACTION_MOVE -> wheel?.track(e.rawX, e.rawY)
                MotionEvent.ACTION_UP -> release()
                MotionEvent.ACTION_CANCEL -> removeWheel()
            }
            true
        }
        wm.addView(v, p)
        handle = v
    }

    private fun openWheel(h: View) {
        removeWheel()
        items = Config.load(this)
        if (items.isEmpty()) {
            Toast.makeText(this, "Hjulet är tomt. Lägg till appar i Snabbhjul.", Toast.LENGTH_SHORT).show()
            return
        }
        val icons = items.map { if (it.emoji.isEmpty() && it.pkg.isNotEmpty()) icon(it.pkg) else null }
        val loc = IntArray(2)
        h.getLocationOnScreen(loc)
        val m = resources.displayMetrics
        val k = WheelView.scaleFor(this)
        val reach = WheelView.REACH_DP * dp * k
        val cx = m.widthPixels / 2f
        val wanted = loc[1] + h.height / 2f + 230 * dp * k
        val cy = maxOf(reach, minOf(wanted, m.heightPixels - reach))

        val w = WheelView(this, items, icons, k)
        wm.addView(w, params(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, touchable = false))
        wheel = w
        w.start(cx, cy)
        handle?.active = true
        h.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    private fun release() {
        val w = wheel ?: return
        val a = w.activeApp
        val s = w.activeSub
        removeWheel()
        if (a < 0) return
        val item = items.getOrNull(a) ?: return
        if (s < 0 && item.isGroup) return // en grupp öppnar inget själv
        handle?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        val ok = try {
            if (s >= 0) Actions.run(this, item.shortcuts[s].act, item.pkg) else openPackage(item.pkg)
        } catch (e: Exception) {
            false
        }
        if (!ok) Toast.makeText(this, "Hittade ingen app för det här", Toast.LENGTH_SHORT).show()
    }

    /** Appens ikon som bild, sparad så att hjulet öppnas snabbt nästa gång. */
    private fun icon(pkg: String): Bitmap? = iconCache.getOrPut(pkg) {
        try {
            val d = packageManager.getApplicationIcon(pkg)
            val size = (64 * dp).toInt()
            Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
                d.setBounds(0, 0, size, size)
                d.draw(Canvas(it))
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun removeWheel() {
        wheel?.let { runCatching { wm.removeViewImmediate(it) } }
        wheel = null
        handle?.active = false
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Snabbhjul", NotificationManager.IMPORTANCE_MIN).apply {
                setShowBadge(false)
            }
        )
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Snabbhjulet är på")
            .setContentText("Dra från fliken i vänsterkanten")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    companion object {
        private const val CHANNEL = "wheel"

        fun start(context: Context) {
            context.startForegroundService(Intent(context, WheelService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WheelService::class.java))
        }
    }
}

/** Den lilla fliken som sticker ut från vänsterkanten. */
class HandleView(context: Context) : View(context) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 255, 255, 255) }
    private val rect = RectF()

    var active = false
        set(v) { field = v; invalidate() }

    override fun onDraw(c: Canvas) {
        val w = (if (active) 9 else 6) * dp
        paint.color = if (active) Color.rgb(140, 170, 255) else Color.argb(150, 255, 255, 255)
        rect.set(-w, height * 0.1f, w, height * 0.9f)
        c.drawRoundRect(rect, w, w, paint)
    }
}
