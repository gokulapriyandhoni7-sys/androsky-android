package com.androsky.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.androsky.app.actions.ActionExecutor
import com.androsky.app.ai.AndroskyBrain
import com.androsky.app.ai.AndroskyPlan
import com.androsky.app.services.AndroskyAccessibilityService
import com.androsky.app.ui.LiveBackgroundView
import com.androsky.app.ui.OrbView
import com.androsky.app.ui.WaveformView
import kotlinx.coroutines.*
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var liveBgView: LiveBackgroundView
    private lateinit var orbView: OrbView
    private lateinit var waveformView: WaveformView
    private lateinit var txtModeBadge: TextView
    private lateinit var txtStatus: TextView
    private lateinit var txtSubStatus: TextView
    private lateinit var txtStepPill: TextView
    private lateinit var txtBgCount: TextView
    private lateinit var bgSearchesTray: LinearLayout
    private lateinit var edtCommand: EditText

    private val brain = AndroskyBrain()
    private lateinit var executor: ActionExecutor
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var searchCount = 0

    private val prefs by lazy { getSharedPreferences("androsky_prefs", Context.MODE_PRIVATE) }

    private val permsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* Permissions handled gracefully at action time */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        executor = ActionExecutor(this)
        tts = TextToSpeech(this, this)

        liveBgView = findViewById(R.id.liveBgView)
        orbView = findViewById(R.id.orbView)
        waveformView = findViewById(R.id.waveformView)
        txtModeBadge = findViewById(R.id.txtModeBadge)
        txtStatus = findViewById(R.id.txtStatus)
        txtSubStatus = findViewById(R.id.txtSubStatus)
        txtStepPill = findViewById(R.id.txtStepPill)
        txtBgCount = findViewById(R.id.txtBgCount)
        bgSearchesTray = findViewById(R.id.bgSearchesTray)
        edtCommand = findViewById(R.id.edtCommand)

        // Request core hands-free permissions
        permsLauncher.launch(
            arrayOf(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.CALL_PHONE
            )
        )

        updateModeBadge()
        seedBackgroundSearches()

        findViewById<View>(R.id.btnMenu).setOnClickListener { showControlCentre() }
        txtModeBadge.setOnClickListener { toggleAiMode() }
        findViewById<View>(R.id.btnVision).setOnClickListener { openAccessibilitySettings() }
        findViewById<View>(R.id.btnAccessibility).setOnClickListener { openAccessibilitySettings() }
        findViewById<View>(R.id.btnMic).setOnClickListener { startVoiceInput() }
        orbView.setOnClickListener { startVoiceInput() }
        findViewById<View>(R.id.btnFocusSearch).setOnClickListener { edtCommand.requestFocus() }

        findViewById<View>(R.id.btnRun).setOnClickListener { submitTypedCommand() }
        edtCommand.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                submitTypedCommand()
                true
            } else false
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.getDefault()
            ttsReady = true
        }
    }

    private fun speak(text: String) {
        if (ttsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "androsky_tts")
        }
    }

    private fun setUiState(state: String) {
        liveBgView.modeState = state
        orbView.modeState = state
        waveformView.modeState = state
    }

    private fun isGeminiEnabled(): Boolean = prefs.getBoolean("use_gemini", false)
    private fun getApiKey(): String = prefs.getString("gemini_api_key", "") ?: ""
    private fun isConfirmEnabled(): Boolean = prefs.getBoolean("confirm_actions", true)

    private fun updateModeBadge() {
        val usingGemini = isGeminiEnabled() && getApiKey().isNotBlank()
        if (usingGemini) {
            txtModeBadge.text = "● Gemini 3.1 Flash-Lite"
            txtModeBadge.setTextColor(Color.parseColor("#67E8F9"))
        } else {
            txtModeBadge.text = "● Offline • No API Key"
            txtModeBadge.setTextColor(Color.parseColor("#6EE7B7"))
        }
    }

    private fun toggleAiMode() {
        val next = !isGeminiEnabled()
        if (next && getApiKey().isBlank()) {
            showControlCentre()
            return
        }
        prefs.edit().putBoolean("use_gemini", next).apply()
        updateModeBadge()
        Toast.makeText(
            this,
            if (next) "Switched to Gemini 3.1 Flash-Lite" else "Switched to Offline (No API Key)",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun seedBackgroundSearches() {
        addBgSearchChip("Call Amma")
        addBgSearchChip("Send hi to 8248831280 via WhatsApp")
        addBgSearchChip("Open YouTube cardio beats")
    }

    private fun addBgSearchChip(label: String) {
        val chip = TextView(this).apply {
            text = "● ${if (label.length > 26) label.take(26) + "…" else label}"
            setTextColor(Color.parseColor("#E0F2FE"))
            textSize = 11f
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_chip_glass)
            setPadding(26, 14, 26, 14)
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = 12
            }
            setOnClickListener { runCommand(label) }
        }
        bgSearchesTray.addView(chip, 0)
        searchCount++
        txtBgCount.text = "$searchCount active"
    }

    private fun submitTypedCommand() {
        val cmd = edtCommand.text.toString().trim()
        if (cmd.isEmpty()) return
        edtCommand.setText("")
        runCommand(cmd)
    }

    private fun startVoiceInput() {
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        setUiState("listening")
                        txtStatus.text = "Listening to you..."
                        txtSubStatus.text = "Speak a command hands-free"
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        setUiState("thinking")
                    }
                    override fun onError(error: Int) {
                        setUiState("idle")
                        txtStatus.text = "Ready for your command"
                        txtSubStatus.text = "Tap mic or use the bottom search bar"
                    }
                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()
                        if (!text.isNullOrBlank()) {
                            runCommand(text)
                        } else {
                            setUiState("idle")
                        }
                    }
                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!partial.isNullOrBlank()) txtStatus.text = partial
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
        }
        speechRecognizer?.startListening(intent)
    }

    private fun runCommand(command: String) {
        addBgSearchChip(command)
        setUiState("thinking")
        txtStatus.text = "\"$command\""
        txtSubStatus.text = if (isGeminiEnabled() && getApiKey().isNotBlank()) {
            "Planning with Gemini 3.1 Flash-Lite..."
        } else {
            "Planning offline (No API Key)..."
        }
        txtStepPill.visibility = View.VISIBLE
        txtStepPill.text = "Step 1/2: Parsing intent..."

        scope.launch {
            val plan = brain.planCommand(command, getApiKey(), isGeminiEnabled())
            if (isConfirmEnabled() && (plan.action == "whatsapp" || plan.action == "call")) {
                showSafetyConfirmation(plan)
            } else {
                executePlan(plan)
            }
        }
    }

    private fun showSafetyConfirmation(plan: AndroskyPlan) {
        setUiState("idle")
        val title = if (plan.action == "whatsapp") "Confirm WhatsApp Message" else "Confirm Phone Call"
        val detail = if (plan.action == "whatsapp") {
            "Send \"${plan.message}\" to ${plan.target} via WhatsApp?"
        } else {
            "Call ${plan.target}?"
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(detail)
            .setPositiveButton("Approve & Run") { _, _ -> executePlan(plan) }
            .setNegativeButton("Cancel") { _, _ ->
                txtStepPill.text = "Cancelled by user"
                txtSubStatus.text = "Ready for next command"
            }
            .show()
    }

    private fun executePlan(plan: AndroskyPlan) {
        setUiState("acting")
        txtStepPill.text = "Step 2/2: Executing via ${plan.source}..."
        val result = executor.execute(plan)
        txtStatus.text = result
        txtSubStatus.text = plan.reply.ifBlank { "Task completed." }
        txtStepPill.text = "✓ Done (${plan.source})"
        speak(plan.reply.ifBlank { result })
        orbView.postDelayed({ setUiState("idle") }, 1800)
    }

    private fun openAccessibilitySettings() {
        val active = AndroskyAccessibilityService.instance != null
        val msg = if (active) {
            "Androsky Accessibility Service is ACTIVE for hands-free taps, swipes & WhatsApp auto-send."
        } else {
            "Enable \"Androsky Hands-Free Control\" in Android Accessibility Settings for zero-touch control."
        }
        AlertDialog.Builder(this)
            .setTitle("Hands-Free Screen Control")
            .setMessage(msg)
            .setPositiveButton("Open Settings") { _, _ ->
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showControlCentre() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(52, 32, 52, 16)
        }

        val switchGemini = Switch(this).apply {
            text = "Use Gemini 3.1 Flash-Lite API"
            isChecked = isGeminiEnabled()
        }
        val edtKey = EditText(this).apply {
            hint = "Gemini API Key (leave empty for Offline)"
            setText(getApiKey())
        }
        val switchConfirm = Switch(this).apply {
            text = "Confirm calls & WhatsApp sends"
            isChecked = isConfirmEnabled()
        }
        val btnAcc = Button(this).apply {
            text = "Accessibility: ${if (AndroskyAccessibilityService.instance != null) "ON" else "OFF (Tap to Enable)"}"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }

        container.addView(switchGemini)
        container.addView(edtKey)
        container.addView(switchConfirm)
        container.addView(btnAcc)

        AlertDialog.Builder(this)
            .setTitle("Androsky Control Centre")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                prefs.edit()
                    .putBoolean("use_gemini", switchGemini.isChecked)
                    .putString("gemini_api_key", edtKey.text.toString().trim())
                    .putBoolean("confirm_actions", switchConfirm.isChecked)
                    .apply()
                updateModeBadge()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroy() {
        scope.cancel()
        speechRecognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }
}
