package com.assanai.zeldatranslator

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class MainActivity : ComponentActivity() {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val translator = Translation.getClient(
        TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(TranslateLanguage.THAI)
            .build()
    )
    private val handler = Handler(Looper.getMainLooper())
    private val stabilizer = TextStabilizer()
    private val cache = LruCache<String, String>(500)

    private lateinit var preview: PreviewView
    private lateinit var regionView: RegionView
    private lateinit var thai: TextView
    private lateinit var english: TextView
    private lateinit var pauseButton: Button
    private var camera: Camera? = null
    private var modelReady = false
    private var paused = false
    private var busy = false
    private var latest = ""

    private val permission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera() else thai.text = "ต้องอนุญาตให้ใช้กล้องในการตั้งค่าแอพ"
        }

    private val tick = object : Runnable {
        override fun run() {
            scan()
            handler.postDelayed(this, 250)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        buildLayout()
        downloadModel()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) startCamera() else permission.launch(Manifest.permission.CAMERA)
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    override fun onDestroy() {
        recognizer.close()
        translator.close()
        super.onDestroy()
    }

    private fun buildLayout() {
        preview = PreviewView(this).apply {
            // COMPATIBLE ทำให้ดึงภาพที่เห็นบนจอมาอ่านได้ตรงกับกรอบ
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
        regionView = RegionView(this)
        val cameraArea = FrameLayout(this).apply {
            addView(preview, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(regionView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }

        thai = TextView(this).apply {
            textSize = 24f
            setTextColor(Color.WHITE)
            text = "กำลังเตรียมชุดภาษา..."
        }
        english = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.GRAY)
            setPadding(0, 24, 0, 0)
        }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(thai)
            addView(english)
        }
        val zoom = SeekBar(this).apply {
            max = 100
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    camera?.cameraControl?.setLinearZoom(value / 100f)
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        }
        pauseButton = Button(this).apply {
            text = "หยุดชั่วคราว"
            setOnClickListener {
                paused = !paused
                text = if (paused) "แปลต่อ" else "หยุดชั่วคราว"
                if (!paused) stabilizer.reset()
            }
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            addView(ScrollView(context).apply { addView(texts) }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(TextView(context).apply {
                text = "ซูม"
                setTextColor(Color.GRAY)
                gravity = Gravity.CENTER
            })
            addView(zoom, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(pauseButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.BLACK)
            addView(cameraArea, LinearLayout.LayoutParams(0, MATCH_PARENT, 3f))
            addView(panel, LinearLayout.LayoutParams(0, MATCH_PARENT, 2f))
        })
    }

    private fun downloadModel() {
        translator.downloadModelIfNeeded()
            .addOnSuccessListener {
                modelReady = true
                thai.text = "พร้อมแล้ว ลากกรอบครอบกล่องข้อความในเกม"
            }
            .addOnFailureListener {
                thai.text = "โหลดชุดภาษาไม่สำเร็จ ตรวจอินเทอร์เน็ต กำลังลองใหม่..."
                handler.postDelayed({ if (!isDestroyed) downloadModel() }, 5000)
            }
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = future.get()
            val use = Preview.Builder().build()
            use.setSurfaceProvider(preview.surfaceProvider)
            provider.unbindAll()
            camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, use)
        }, ContextCompat.getMainExecutor(this))
    }

    private fun scan() {
        if (!modelReady || paused || busy) return
        val frame = preview.bitmap ?: return
        val r = regionView.region
        val left = (r.left * frame.width).toInt()
        val top = (r.top * frame.height).toInt()
        val width = (r.width() * frame.width).toInt()
        val height = (r.height() * frame.height).toInt()
        // ML Kit ต้องการภาพอย่างน้อย 32x32
        if (width < 32 || height < 32) return
        val crop = Bitmap.createBitmap(frame, left, top, width, height)
        busy = true
        recognizer.process(InputImage.fromBitmap(crop, 0))
            .addOnSuccessListener { result ->
                val joined = result.textBlocks.joinToString(" ") { it.text }
                stabilizer.offer(joined)?.let { show(it) }
            }
            .addOnCompleteListener { busy = false }
    }

    private fun show(source: String) {
        latest = source
        english.text = source
        val known = cache.get(source)
        if (known != null) {
            thai.text = known
            return
        }
        translator.translate(source)
            .addOnSuccessListener { result ->
                cache.put(source, result)
                if (source == latest) thai.text = result
            }
            .addOnFailureListener { if (source == latest) thai.text = "แปลไม่สำเร็จ" }
    }
}
