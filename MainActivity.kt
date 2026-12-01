package ai.venice.so2

import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private val proj by lazy { getSystemService(MediaProjectionManager::class.java) }
    private var code = 0
    private var data: Intent? = null

    private val launcher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK && r.data != null) {
            code = r.resultCode; data = r.data
            ScreenService.start(this, code, data!!)
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun add(t: String, a: () -> Unit) = box.addView(Button(this).apply { text = t; setOnClickListener { a() } })

        add("1. Разрешить оверлей") { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)) }
        add("2. Включить спец. возможности") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        add("3. Запустить захват") { launcher.launch(proj.createScreenCaptureIntent()) }
        add("Стоп") { stopService(Intent(this, ScreenService::class.java)) }

        setContentView(box)
    }
}
