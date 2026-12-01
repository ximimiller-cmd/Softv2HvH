ROOT=~/Softv2HvH
cat > "$ROOT/app/src/main/java/ai/venice/so2/ScreenService.kt" <<'EOF'
package ai.venice.so2

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.content.IntentCompat
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.hypot

class ScreenService : Service() {
    private lateinit var thread: HandlerThread
    private lateinit var h: Handler
    private var reader: ImageReader? = null
    private var vd: VirtualDisplay? = null
    private var overlay: OverlayView? = null
    private lateinit var wm: WindowManager
    private var W = 0
    private var H = 0
    private val scale = 0.5f
    private var lastAim = 0L
    private var lastFire = 0L
    private val ghosts = HashMap<Int, Pair<Box, Long>>()
    private var nextId = 0

    companion object {
        @Volatile var running = false
        const val FIRE_X = 0.88f
        const val FIRE_Y = 0.72f

        fun start(c: Context, code: Int, data: Intent) {
            val i = Intent(c, ScreenService::class.java)
                .putExtra("code", code)
                .putExtra("data", data)
            c.startForegroundService(i)
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WindowManager::class.java)
        thread = HandlerThread("cv").also { it.start() }
        h = Handler(thread.looper)
        OpenCVLoader.initLocal()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int): Int {
        createChannel()
        val n: Notification = Notification.Builder(this, "so2")
            .setContentTitle("SO2 Overlay")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, n)
        }

        val data = intent?.let { IntentCompat.getParcelableExtra(it, "data", Intent::class.java) }
            ?: return START_NOT_STICKY
        val code = intent.getIntExtra("code", -1)
        val mp = getSystemService(MediaProjectionManager::class.java)
            .getMediaProjection(code, data)
        setup(mp)
        showOverlay()
        running = true
        return START_STICKY
    }

    private fun createChannel() {
        val ch = NotificationChannel("so2", "SO2", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun setup(mp: MediaProjection) {
        val dm = resources.displayMetrics
        W = dm.widthPixels
        H = dm.heightPixels
        val w = (W * scale).toInt()
        val hh = (H * scale).toInt()
        val r = ImageReader.newInstance(w, hh, PixelFormat.RGBA_8888, 2)
        reader = r
        vd = mp.createVirtualDisplay(
            "so2", w, hh, DisplayMetrics.DENSITY_DEFAULT,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, h
        )
        r.setOnImageAvailableListener({ rd ->
            val img = rd.acquireLatestImage()
            if (img != null) {
                try { process(img) } catch (_: Throwable) {} finally { img.close() }
            }
        }, h)
    }

    private fun showOverlay() {
        val v = OverlayView(this)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        wm.addView(v, lp)
        overlay = v
    }

    private fun process(image: android.media.Image) {
        val bmp = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
        bmp.copyPixelsFromBuffer(image.planes[0].buffer)

        val rgba = Mat()
        Utils.bitmapToMat(bmp, rgba)
        val hsv = Mat()
        Imgproc.cvtColor(rgba, hsv, Imgproc.COLOR_RGB2HSV)

        val m = Mat()
        Core.inRange(hsv, Scalar(0.0, 125.0, 85.0), Scalar(12.0, 255.0, 255.0), m)
        val m2 = Mat()
        Core.inRange(hsv, Scalar(167.0, 125.0, 85.0), Scalar(180.0, 255.0, 255.0), m2)
        Core.bitwise_or(m, m2, m)
        val k = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(7.0, 7.0))
        Imgproc.morphologyEx(m, m, Imgproc.MORPH_CLOSE, k)
        Imgproc.morphologyEx(m, m, Imgproc.MORPH_OPEN, k)

        val cs = ArrayList<MatOfPoint>()
        Imgproc.findContours(m, cs, Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)

        val now = System.currentTimeMillis()
        val minArea = 0.0008 * image.width * image.height
        val back = 1f / scale
        val found = ArrayList<Box>()
        for (c in cs) {
            if (Imgproc.contourArea(c) < minArea) continue
            val r = Imgproc.boundingRect(c)
            if (r.height == 0 || r.width.toFloat() / r.height > 4f) continue
            found.add(
                Box(
                    (r.x * back).toInt(), (r.y * back).toInt(),
                    (r.width * back).toInt(), (r.height * back).toInt()
                )
            )
        }

        for (b in found) ghosts[nextId++] = b to now
        ghosts.entries.removeAll { now - it.value.second > 3000 }

        val cx = W / 2
        val cy = H / 2
        var tgt: Box? = null
        var best = Double.MAX_VALUE
        for (b in found) {
            val d = hypot((b.x + b.w / 2 - cx).toDouble(), (b.y + b.h / 3 - cy).toDouble())
            if (d < best) { best = d; tgt = b }
        }

        val out = ArrayList<Box>()
        for (b in found) out.add(b.copy(target = (b === tgt)))
        for (e in ghosts.values) {
            if (now - e.second > 400 && e.first !in found) out.add(e.first.copy(ghost = true))
        }

        overlay?.let {
            it.boxes = out
            it.cx = cx
            it.cy = cy
            it.postInvalidate()
        }

        val t = tgt ?: return
        val zone = 0.09 * W
        val hx = t.x + t.w / 2
        val hy = t.y + (t.h * 0.12).toInt()
        val on = abs(hx - cx) < zone && abs(hy - cy) < zone * 1.6

        if (!on && now - lastAim > 220) {
            val kk = 0.25
            AimAccessibility.swipe(cx, cy, (cx + (hx - cx) * kk).toInt(), (cy + (hy - cy) * kk).toInt())
            lastAim = now
        }
        if (on && now - lastFire > 140) {
            AimAccessibility.tap((W * FIRE_X).toInt(), (H * FIRE_Y).toInt())
            lastFire = now
        }
    }

    override fun onDestroy() {
        running = false
        reader?.close()
        vd?.release()
        overlay?.let { runCatching { wm.removeView(it) } }
        thread.quitSafely()
        super.onDestroy()
    }
}
EOF
