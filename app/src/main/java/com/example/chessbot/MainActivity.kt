package com.example.chessbot

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs
    private lateinit var tvStatus: TextView
    private lateinit var etPackage: EditText
    private lateinit var rgTimeControl: RadioGroup
    private lateinit var rgPlayMode: RadioGroup
    private lateinit var etLeft: EditText
    private lateinit var etTop: EditText
    private lateinit var etSize: EditText
    private lateinit var swWhite: Switch
    private lateinit var swDrag: Switch
    private lateinit var swMaxStrength: Switch
    private lateinit var tvEloLabel: TextView
    private lateinit var sbElo: SeekBar

    private val captureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val intent = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, result.data)
            }
            ContextCompat.startForegroundService(this, intent)
            Toast.makeText(this, "Screen capture started", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Screen capture denied", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = Prefs(this)
        tvStatus = findViewById(R.id.tvStatus)
        etPackage = findViewById(R.id.etPackageName)
        rgTimeControl = findViewById(R.id.rgTimeControl)
        rgPlayMode = findViewById(R.id.rgPlayMode)
        etLeft = findViewById(R.id.etLeft)
        etTop = findViewById(R.id.etTop)
        etSize = findViewById(R.id.etSize)
        swWhite = findViewById(R.id.swPlayingWhite)
        swDrag = findViewById(R.id.swUseDrag)
        swMaxStrength = findViewById(R.id.swMaxStrength)
        tvEloLabel = findViewById(R.id.tvEloLabel)
        sbElo = findViewById(R.id.sbElo)

        sbElo.max = Prefs.MAX_ELO - Prefs.MIN_ELO
        sbElo.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                updateEloLabel()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        swMaxStrength.setOnCheckedChangeListener { _, _ -> updateEloLabel() }
        rgPlayMode.setOnCheckedChangeListener { _, _ -> updateEloLabel() }

        loadSettings()

        findViewById<Button>(R.id.btnQuickSetup).setOnClickListener {
            showTimeControlDialog()
        }

        findViewById<Button>(R.id.btnSave).setOnClickListener {
            saveSettings()
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
            updateStatus()
        }

        findViewById<Button>(R.id.btnAccessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.btnOverlay).setOnClickListener {
            saveSettings()
            if (!Settings.canDrawOverlays(this)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
                Toast.makeText(this, "Allow overlay permission, then tap again", Toast.LENGTH_LONG).show()
            } else {
                startService(Intent(this, CalibrationOverlayService::class.java))
                Toast.makeText(this, "Open your chess game and tap Auto (OpenCV)", Toast.LENGTH_LONG).show()
            }
        }

        findViewById<Button>(R.id.btnCapture).setOnClickListener {
            val mpManager = getSystemService(MediaProjectionManager::class.java)
            captureLauncher.launch(mpManager.createScreenCaptureIntent())
        }

        findViewById<Button>(R.id.btnTestMove).setOnClickListener {
            saveSettings()
            if (prefs.targetPackage.isEmpty()) {
                Toast.makeText(this, "Enter the target game package name first", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            showTimeControlDialog(queueTestAfter = true)
        }
    }

    private fun showTimeControlDialog(queueTestAfter: Boolean = false) {
        val options = arrayOf("Bullet (Fast)", "Blitz (Medium)", "Rapid (Thoughtful)")
        val values = arrayOf(Prefs.TC_BULLET, Prefs.TC_BLITZ, Prefs.TC_RAPID)
        val currentIdx = values.indexOf(prefs.timeControl).coerceAtLeast(1)

        AlertDialog.Builder(this)
            .setTitle("1/3 Select Time Control")
            .setSingleChoiceItems(options, currentIdx) { dialog, which ->
                prefs.timeControl = values[which]
                dialog.dismiss()
                showModeDialog(queueTestAfter)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showModeDialog(queueTestAfter: Boolean) {
        val options = arrayOf("Stockfish Engine", "Random Legal Moves")
        val values = arrayOf(Prefs.MODE_STOCKFISH, Prefs.MODE_RANDOM)
        val currentIdx = values.indexOf(prefs.playMode).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle("2/3 Select Bot Mode")
            .setSingleChoiceItems(options, currentIdx) { dialog, which ->
                prefs.playMode = values[which]
                dialog.dismiss()
                if (prefs.playMode == Prefs.MODE_STOCKFISH) {
                    showEloDialog(queueTestAfter)
                } else {
                    loadSettings()
                    updateStatus()
                    if (queueTestAfter) queueTestMove()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEloDialog(queueTestAfter: Boolean) {
        val presets = arrayOf("1320 (Beginner)", "1600 (Club)", "1800 (Intermediate)", "2200 (Master)", "2600 (GM)", "MAX (Full Stockfish)")
        val elos = intArrayOf(1320, 1600, 1800, 2200, 2600, -1)

        AlertDialog.Builder(this)
            .setTitle("3/3 Select Bot Elo")
            .setItems(presets) { dialog, which ->
                if (elos[which] == -1) {
                    prefs.botMaxStrength = true
                } else {
                    prefs.botMaxStrength = false
                    prefs.botElo = elos[which]
                }
                dialog.dismiss()
                loadSettings()
                updateStatus()
                if (queueTestAfter) queueTestMove()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun queueTestMove() {
        BotAccessibilityService.pendingMove = "e2e4"
        Toast.makeText(
            this,
            "Ready (${prefs.timeControl} / ${prefs.playMode}). Queued e2->e4. Open ${prefs.targetPackage}",
            Toast.LENGTH_LONG
        ).show()
    }

    override fun onResume() {
        super.onResume()
        loadSettings()
        updateStatus()
    }

    private fun updateEloLabel() {
        val isRandom = rgPlayMode.checkedRadioButtonId == R.id.rbRandom
        val isMax = swMaxStrength.isChecked
        val elo = Prefs.MIN_ELO + sbElo.progress

        swMaxStrength.isEnabled = !isRandom
        sbElo.isEnabled = !isRandom && !isMax

        tvEloLabel.text = when {
            isRandom -> "Bot Elo: Disabled (Random Legal Moves Mode)"
            isMax -> "Bot Elo: MAX (Full Stockfish Strength)"
            else -> "Bot Elo: $elo (Range ${Prefs.MIN_ELO}-${Prefs.MAX_ELO})"
        }
    }

    private fun loadSettings() {
        etPackage.setText(prefs.targetPackage)
        when (prefs.timeControl) {
            Prefs.TC_BULLET -> rgTimeControl.check(R.id.rbBullet)
            Prefs.TC_RAPID -> rgTimeControl.check(R.id.rbRapid)
            else -> rgTimeControl.check(R.id.rbBlitz)
        }
        when (prefs.playMode) {
            Prefs.MODE_RANDOM -> rgPlayMode.check(R.id.rbRandom)
            else -> rgPlayMode.check(R.id.rbStockfish)
        }
        etLeft.setText(prefs.boardLeft.toInt().toString())
        etTop.setText(prefs.boardTop.toInt().toString())
        etSize.setText(prefs.boardSize.toInt().toString())
        swWhite.isChecked = prefs.playingAsWhite
        swDrag.isChecked = prefs.useDragGesture
        swMaxStrength.isChecked = prefs.botMaxStrength
        sbElo.progress = (prefs.botElo - Prefs.MIN_ELO).coerceIn(0, sbElo.max)
        updateEloLabel()
    }

    private fun saveSettings() {
        prefs.targetPackage = etPackage.text.toString()
        prefs.timeControl = when (rgTimeControl.checkedRadioButtonId) {
            R.id.rbBullet -> Prefs.TC_BULLET
            R.id.rbRapid -> Prefs.TC_RAPID
            else -> Prefs.TC_BLITZ
        }
        prefs.playMode = when (rgPlayMode.checkedRadioButtonId) {
            R.id.rbRandom -> Prefs.MODE_RANDOM
            else -> Prefs.MODE_STOCKFISH
        }
        prefs.boardLeft = etLeft.text.toString().toFloatOrNull() ?: 0f
        prefs.boardTop = etTop.text.toString().toFloatOrNull() ?: 400f
        prefs.boardSize = etSize.text.toString().toFloatOrNull() ?: 1080f
        prefs.playingAsWhite = swWhite.isChecked
        prefs.useDragGesture = swDrag.isChecked
        prefs.botMaxStrength = swMaxStrength.isChecked
        prefs.botElo = Prefs.MIN_ELO + sbElo.progress
    }

    private fun updateStatus() {
        val a11yOn = BotAccessibilityService.instance != null
        val engineReady = UciEngineClient(this).isAvailable()
        val tplCount = BoardRecognizer().loadTemplates(this)
        val strengthText = when {
            prefs.playMode == Prefs.MODE_RANDOM -> "Random Legal"
            prefs.botMaxStrength -> "MAX"
            else -> "${prefs.botElo} Elo"
        }
        tvStatus.text = buildString {
            append("Accessibility: ").append(if (a11yOn) "ON" else "OFF").append("
")
            append("Target app: ").append(prefs.targetPackage.ifEmpty { "(not set)" }).append("
")
            append("Mode: ").append(prefs.timeControl).append(" | ").append(strengthText).append("
")
            append("OpenCV: ").append(if (BoardDetector.ensureInit()) "Ready" else "Unavailable").append("
")
            append("Saved piece templates: ").append(tplCount).append("/13
")
            append("Stockfish binary: ").append(if (engineReady) "Found" else "Built via GitHub Actions")
        }
    }
}
