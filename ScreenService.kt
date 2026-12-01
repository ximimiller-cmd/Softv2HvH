package ai.venice.so2

import android.app.*
import android.content.*
import android.graphics.*
import android.hardware.display.*
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.*
import android.util.DisplayMetrics
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.*

class ScreenService : Service() {
    private lateinit var handlerThread: HandlerThread
    private lateinit var h: Handler
    private var reader: ImageReader? = null
    private var vd: VirtualDisplay? = null
    private var overlay: OverlayView? = null
    private lateinit var wm: WindowManager
    private var W = 0; private var H = 0
    private val scale = 0.5f
    private var lastAim = 0L
    private var lastSeen = HashMap<Int, Pair<Box, Long>>()
    private var nextId = 0

    companion object {
        var running = false
        fun start(c: Context, code: Int, data: Intent) {
            val i = Intent(c, ScreenService::class.java).putExtra("code", code).putExtra("data", data)
            c.startForegroundService(i)
        }
    }

    override fun onBind(i: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WindowManager::class.java)
        handlerThread = HandlerThread("cv").also { it.start() }
        h = Handler(handlerThread.looper)
        System.loadLibrary("opencv_java4")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int): Int {
        val n = Notification.Builder(this, "so2").setContentTitle("SO2 Overlay").setSmallIcon(android.R.drawable.ic_menu_view).build()
        createChannel(); startForeground(1, n)
        val data = intent?.getParcelableExtra<Intent>("data") ?: return START_NOT_STICKY
        val mp = getSystemService(MediaProjectionManager::class.java).getMediaProjection(intent.getIntExtra("code", -1), data)
        setupProjection(mp); showOverlay()
        running = true
        return START_STICKY
    }

    private fun createChannel() {
        val ch = NotificationChannel("so2", "SO2", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun setupProjection(mp: MediaProjection) {
        val dm = resources.displayMetrics
        W = dm.widthPixels; H = dm.heightPixels
        val w = (W * scale).toInt(); val hh = (H * scale).toInt()
        reader = ImageReader.newInstance(w, hh, PixelFormat.RGBA_8888, 2)
        vd = mp.createVirtualDisplay("so2", w, hh, DisplayMetrics.DENSITY_DEFAULT,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader!!.surface, null, h)
        reader!!.setOnImageAvailableListener({ r ->
            val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
            try { process(img) } catch (_: Exception) {} finally { img.close() }
        }, h)
    }

    private fun showOverlay() {
        val v = OverlayView(this)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        wm.addView(v, lp); overlay = v
        AimAccessibility.overlay = v
    }

    private fun process(image: android.media.Image) {
        val plane = image.planes[0]
        val bmp = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
        bmp.copyPixelsFromBuffer(plane.buffer)
        val rgba = Mat(); Utils.bitmapToMat(bmp, rgba)
        val hsv = Mat(); Imgproc.cvtColor(rgba, hsv, Imgproc.COLOR_RGB2HSV)
        val m = Mat()
        Core.inRange(hsv, Scalar(0.0, 125.0, 85.0), Scalar(12.0, 255.0, 255.0), m)
        val m2 = Mat(); Core.inRange(hsv, Scalar(167.0, 125.0, 85.0), Scalar(180.0, 255.0, 255.0), m2)
        Core.bitwise_or(m, m2, m)
        Imgproc.morphologyEx(m, m, Imgproc.MORPH_CLOSE, Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(7.0, 7.0)))
        val cs = ArrayList<MatOfPoint>()
        Imgproc.findContours(m, cs, Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)

        val now = System.currentTimeMillis()
        val minArea = 0.0008 * image.width * image.height
        val found = ArrayList<Box>()
        for (c in cs) {
            val a = Imgproc.contourArea(c)
            if (a < minArea) continue
            val r = Imgproc.boundingRect(c)
            if (r.height == 0 || r.width.toFloat() / r.height > 4f) continue
            found.add(Box(r.x, r.y, r.width, r.height, false, false))
        }
        val k = (1f / scale)
        val scaled = found.map { Box((it.x * k).toInt(), (it.y * k).toInt(), (it.w * k).toInt(), (it.h * k).toInt(), false, false) }
        for (b in scaled) lastSeen[nextId++] = b to now
        lastSeen.entries.removeAll { now - it.value.second > 3000 }

        val ghosts = lastSeen.values.filter { now - it.second > 400 }.map { it.first.copy(ghost = true) }
        val cx = W / 2; val cy = H / 2
        var tgt: Box? = null; var bd = Double.MAX_VALUE
        for (b in scaled) {
            val d = hypot((b.x + b.w / 2 - cx).toDouble(), (b.y + b.h / 3 - cy).toDouble())
            if (d < bd) { bd = d; tgt = b }
        }
        tgt?.let { lastSeen.entries.firstOrNull { e -> e.value.first == it }?.let { e -> scaled[scaled.indexOf(it)] = it.copy(target = true) } }

        val all = scaled + ghosts
        overlay?.let { v -> v.boxes = all; v.cx = cx; v.cy = cy; v.postInvalidate() }

        if (tgt != null) {
            val zone = 0.09 * W
            val hx = tgt.x + tgt.w / 2; val hy = tgt.y + tgt.h * 0.12
            val on = abs(hx - cx) < zone && abs(hy - cy) < zone * 1.6
            if (!on && now - lastAim > 220) {
                val k2 = 0.25
                AimAccessibility.swipe(cx, cy, (cx + (hx - cx) * k2).toInt(), (cy + (hy - cy) * k2).toInt())
                lastAim = now
            }
        }
    }

    override fun onDestroy() {
        running = false
        reader?.close(); vd?.release()
        overlay?.let { runCatching { wm.removeView(it) } }
        handlerThread.quitSafely()
        super.onDestroy()
    }
}
