ROOT=~/Softv2HvH
cat > "$ROOT/app/src/main/java/ai/venice/so2/MainActivity.kt" <<'EOF'
package ai.venice.so2

import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import org.opencv.android.OpenCVLoader

class MainActivity : AppCompatActivity() {
    private val proj by lazy { getSystemService(MediaProjectionManager::class.java) }

    private val launcher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK && r.data != null) {
            ScreenService.start(this, r.resultCode, r.data!!)
        } else {
            Toast.makeText(this, "Захват не разрешён", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (!OpenCVLoader.initLocal()) {
            Toast.makeText(this, "OpenCV не загрузился", Toast.LENGTH_LONG).show()
        }

        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun add(t: String, a: () -> Unit) =
            box.addView(Button(this).apply { text = t; setOnClickListener { a() } })

        add("1. Разрешить оверлей") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        add("2. Включить спец. возможности") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        add("3. Запустить захват") {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Сначала разреши оверлей", Toast.LENGTH_SHORT).show()
            } else {
                launcher.launch(proj.createScreenCaptureIntent())
            }
        }
        add("Стоп") { stopService(Intent(this, ScreenService::class.java)) }

        setContentView(box)
    }
}
EOF
