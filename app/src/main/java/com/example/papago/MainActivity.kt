package com.example.papago

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var sourceSpinner: Spinner
    private lateinit var targetSpinner: Spinner
    private lateinit var inputLabel: TextView
    private lateinit var outputLabel: TextView
    private lateinit var inputText: EditText
    private lateinit var resultText: TextView

    private lateinit var statusCard: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var statusBtnRow: LinearLayout
    private lateinit var retryBtn: Button
    private lateinit var cancelBtn: Button

    private var translator: Translator? = null
    private var tts: TextToSpeech? = null
    private var isModelReady = false
    private var isSwapping = false
    private var downloadToken = 0
    private var downloadSeconds = 0

    private val handler = Handler(Looper.getMainLooper())
    private val timerRunnable = object : Runnable {
        override fun run() {
            downloadSeconds++
            val src = languageNames[sourceSpinner.selectedItemPosition]
            val dst = languageNames[targetSpinner.selectedItemPosition]
            statusText.text = "$src → $dst 언어팩 확인·다운로드 중... (${downloadSeconds}초 경과)"
            handler.postDelayed(this, 1000)
        }
    }

    private val languageNames = arrayOf("한국어", "중국어", "영어", "일본어")
    private val languageCodes = arrayOf(
        TranslateLanguage.KOREAN,
        TranslateLanguage.CHINESE,
        TranslateLanguage.ENGLISH,
        TranslateLanguage.JAPANESE
    )
    private val speechLocales = arrayOf(
        "ko-KR",
        "zh-CN",
        "en-US",
        "ja-JP"
    )

    private val speechLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spokenText = matches?.firstOrNull()?.trim().orEmpty()
            if (spokenText.isNotEmpty()) {
                inputText.setText(spokenText)
                inputText.setSelection(spokenText.length)
                if (isModelReady) {
                    translateText(spokenText)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        val root = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F0F4F9"))
            isFillViewport = true
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(28))
        }

        // 1. 상단 타이틀 바
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(14))
        }

        val appTitle = TextView(this).apply {
            text = "오프라인 번역기"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val badge = TextView(this).apply {
            text = "한 · 중 · 영 · 일"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#047857"))
            background = roundBg("#D1FAE5", 999, "#A7F3D0")
            setPadding(dp(10), dp(5), dp(10), dp(5))
        }

        topBar.addView(appTitle)
        topBar.addView(badge)

        // 2. 언어 선택 카드
        val langCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundBg("#FFFFFF", 20, "#E2E8F0")
            elevation = dp(2).toFloat()
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        val spinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, languageNames)

        sourceSpinner = Spinner(this).apply {
            adapter = spinnerAdapter
            setSelection(1) // 기본: 중국어
            background = roundBg("#F8FAFC", 12, "#CBD5E1")
            setPadding(dp(8), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (!isSwapping) {
                        updateLabels()
                        setupTranslator()
                    }
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

        val swapBtn = TextView(this).apply {
            text = "⇄"
            textSize = 18f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg("#059669", 999, null)
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply {
                marginStart = dp(10)
                marginEnd = dp(10)
            }
            setOnClickListener {
                val srcPos = sourceSpinner.selectedItemPosition
                val dstPos = targetSpinner.selectedItemPosition
                isSwapping = true
                sourceSpinner.setSelection(dstPos)
                targetSpinner.setSelection(srcPos)
                isSwapping = false
                updateLabels()
                setupTranslator()
            }
        }

        targetSpinner = Spinner(this).apply {
            adapter = spinnerAdapter
            setSelection(0) // 기본: 한국어
            background = roundBg("#F8FAFC", 12, "#CBD5E1")
            setPadding(dp(8), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (!isSwapping) {
                        updateLabels()
                        setupTranslator()
                    }
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

        langCard.addView(sourceSpinner)
        langCard.addView(swapBtn)
        langCard.addView(targetSpinner)

        // 3. 상태 & 다운로드 진행 카드 (완료 시 자동 숨김)
        statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg("#FFFFFF", 16, "#E2E8F0")
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
            }
        }

        statusText = TextView(this).apply {
            text = "오프라인 언어팩 확인 중..."
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#334155"))
        }

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(8)
            ).apply { topMargin = dp(8) }
        }

        statusBtnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }

        cancelBtn = makePillButton("취소", "#F1F5F9", "#334155", "#CBD5E1").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            setOnClickListener {
                cancelDownload()
            }
        }

        retryBtn = makePillButton("다시 시도", "#059669", "#FFFFFF", null).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                setupTranslator()
            }
        }

        statusBtnRow.addView(cancelBtn)
        statusBtnRow.addView(retryBtn)

        statusCard.addView(statusText)
        statusCard.addView(progressBar)
        statusCard.addView(statusBtnRow)

        // 4. 입력 카드
        val inputCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg("#FFFFFF", 20, "#E2E8F0")
            elevation = dp(2).toFloat()
            setPadding(dp(18), dp(16), dp(18), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
            }
        }

        inputLabel = TextView(this).apply {
            text = "중국어 입력"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#059669"))
        }

        inputText = EditText(this).apply {
            hint = "번역할 문장을 입력하거나\n아래 '말하기' 버튼을 누르세요"
            textSize = 18f
            minLines = 4
            gravity = Gravity.TOP or Gravity.START
            background = null
            setTextColor(Color.parseColor("#0F172A"))
            setHintTextColor(Color.parseColor("#94A3B8"))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setPadding(0, dp(10), 0, dp(14))
        }

        val inputDivider = View(this).apply {
            setBackgroundColor(Color.parseColor("#E2E8F0"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply {
                bottomMargin = dp(12)
            }
        }

        val inputActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val micBtn = makePillButton("말하기", "#ECFDF5", "#047857", "#A7F3D0").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                startVoiceInput()
            }
        }

        val actionSpacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
        }

        val clearBtn = makePillButton("지우기", "#F1F5F9", "#334155", "#E2E8F0").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            setOnClickListener {
                inputText.text.clear()
                resultText.text = "여기에 번역 결과가 표시됩니다."
                resultText.setTextColor(Color.parseColor("#94A3B8"))
            }
        }

        val translateBtn = makePillButton("번역하기", "#059669", "#FFFFFF", null).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                val text = inputText.text.toString().trim()
                if (text.isEmpty()) {
                    Toast.makeText(this@MainActivity, "번역할 문장을 입력해 주세요.", Toast.LENGTH_SHORT).show()
                } else {
                    translateText(text)
                }
            }
        }

        inputActions.addView(micBtn)
        inputActions.addView(actionSpacer)
        inputActions.addView(clearBtn)
        inputActions.addView(translateBtn)
        inputCard.addView(inputLabel)
        inputCard.addView(inputText)
        inputCard.addView(inputDivider)
        inputCard.addView(inputActions)

        // 5. 결과 카드
        val outputCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg("#FFFFFF", 20, "#E2E8F0")
            elevation = dp(2).toFloat()
            setPadding(dp(18), dp(16), dp(18), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }

        outputLabel = TextView(this).apply {
            text = "한국어 번역 결과"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#2563EB"))
        }

        resultText = TextView(this).apply {
            text = "여기에 번역 결과가 표시됩니다."
            textSize = 19f
            minLines = 3
            setTextColor(Color.parseColor("#94A3B8"))
            setTextIsSelectable(true)
            setPadding(0, dp(10), 0, dp(14))
        }

        val outputDivider = View(this).apply {
            setBackgroundColor(Color.parseColor("#E2E8F0"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply {
                bottomMargin = dp(12)
            }
        }

        val outputActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        val copyBtn = makePillButton("복사", "#F1F5F9", "#334155", "#E2E8F0").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(10) }
            setOnClickListener {
                val translated = resultText.text.toString().trim()
                if (translated.isNotEmpty() && translated != "여기에 번역 결과가 표시됩니다.") {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("translation", translated))
                    Toast.makeText(this@MainActivity, "복사되었습니다.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val speakBtn = makePillButton("읽어주기", "#2563EB", "#FFFFFF", null).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                val translated = resultText.text.toString().trim()
                if (translated.isNotEmpty() && translated != "여기에 번역 결과가 표시됩니다.") {
                    val targetLangIndex = targetSpinner.selectedItemPosition
                    tts?.language = when (languageCodes[targetLangIndex]) {
                        TranslateLanguage.CHINESE -> Locale.SIMPLIFIED_CHINESE
                        TranslateLanguage.ENGLISH -> Locale.US
                        TranslateLanguage.JAPANESE -> Locale.JAPANESE
                        else -> Locale.KOREAN
                    }
                    tts?.speak(translated, TextToSpeech.QUEUE_FLUSH, null, null)
                }
            }
        }

        outputActions.addView(copyBtn)
        outputActions.addView(speakBtn)
        outputCard.addView(outputLabel)
        outputCard.addView(resultText)
        outputCard.addView(outputDivider)
        outputCard.addView(outputActions)

        container.addView(topBar)
        container.addView(langCard)
        container.addView(statusCard)
        container.addView(inputCard)
        container.addView(outputCard)
        root.addView(container)
        setContentView(root)

        updateLabels()
        setupTranslator()
    }

    private fun startVoiceInput() {
        val sourceIndex = sourceSpinner.selectedItemPosition
        val localeTag = speechLocales[sourceIndex]
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "${languageNames[sourceIndex]}로 말씀해 주세요")
        }
        try {
            speechLauncher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "이 기기에서 음성 인식을 지원하지 않습니다.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateLabels() {
        val srcName = languageNames[sourceSpinner.selectedItemPosition]
        val dstName = languageNames[targetSpinner.selectedItemPosition]
        inputLabel.text = "$srcName 입력"
        outputLabel.text = "$dstName 번역 결과"
    }

    private fun setupTranslator() {
        val sourceIndex = sourceSpinner.selectedItemPosition
        val targetIndex = targetSpinner.selectedItemPosition

        stopTimer()
        downloadToken++
        val currentToken = downloadToken

        if (sourceIndex == targetIndex) {
            isModelReady = false
            translator?.close()
            translator = null
            statusCard.visibility = View.VISIBLE
            statusCard.background = roundBg("#FEF3C7", 16, "#FCD34D")
            statusText.setTextColor(Color.parseColor("#92400E"))
            statusText.text = "서로 다른 언어를 선택해 주세요."
            progressBar.visibility = View.GONE
            statusBtnRow.visibility = View.GONE
            return
        }

        translator?.close()
        isModelReady = false

        val sourceLang = languageCodes[sourceIndex]
        val targetLang = languageCodes[targetIndex]
        val pairName = "${languageNames[sourceIndex]} → ${languageNames[targetIndex]}"

        statusCard.visibility = View.VISIBLE
        statusCard.background = roundBg("#EFF6FF", 16, "#BFDBFE")
        statusText.setTextColor(Color.parseColor("#1E40AF"))
        statusText.text = "$pairName 언어팩 확인·다운로드 중... (0초 경과)"
        progressBar.visibility = View.VISIBLE
        statusBtnRow.visibility = View.VISIBLE
        cancelBtn.visibility = View.VISIBLE
        retryBtn.visibility = View.GONE
        startTimer()

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceLang)
            .setTargetLanguage(targetLang)
            .build()

        val client = Translation.getClient(options)
        translator = client
        val conditions = DownloadConditions.Builder().build()

        client.downloadModelIfNeeded(conditions)
            .addOnSuccessListener {
                if (currentToken != downloadToken) return@addOnSuccessListener
                stopTimer()
                isModelReady = true
                progressBar.visibility = View.GONE
                statusBtnRow.visibility = View.GONE
                statusCard.visibility = View.GONE
                Toast.makeText(this, "✓ $pairName 준비 완료 (오프라인 사용 가능)", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                if (currentToken != downloadToken) return@addOnFailureListener
                stopTimer()
                isModelReady = false
                statusCard.visibility = View.VISIBLE
                statusCard.background = roundBg("#FEF2F2", 16, "#FECACA")
                statusText.setTextColor(Color.parseColor("#991B1B"))
                statusText.text = "다운로드 실패: ${e.localizedMessage ?: "네트워크를 확인해 주세요."}"
                progressBar.visibility = View.GONE
                statusBtnRow.visibility = View.VISIBLE
                cancelBtn.visibility = View.GONE
                retryBtn.visibility = View.VISIBLE
            }
    }

    private fun cancelDownload() {
        stopTimer()
        downloadToken++
        isModelReady = false
        translator?.close()
        translator = null

        statusCard.visibility = View.VISIBLE
        statusCard.background = roundBg("#F8FAFC", 16, "#CBD5E1")
        statusText.setTextColor(Color.parseColor("#334155"))
        statusText.text = "언어팩 다운로드가 취소되었습니다."
        progressBar.visibility = View.GONE
        statusBtnRow.visibility = View.VISIBLE
        cancelBtn.visibility = View.GONE
        retryBtn.visibility = View.VISIBLE
    }

    private fun translateText(text: String) {
        val translatorObj = translator
        if (translatorObj == null || !isModelReady) {
            Toast.makeText(this, "언어팩 준비가 완료된 뒤 다시 눌러 주세요.", Toast.LENGTH_SHORT).show()
            return
        }

        translatorObj.translate(text)
            .addOnSuccessListener { translated ->
                resultText.setTextColor(Color.parseColor("#0F172A"))
                resultText.text = translated
            }
            .addOnFailureListener { e ->
                resultText.setTextColor(Color.parseColor("#991B1B"))
                resultText.text = "번역 실패: ${e.localizedMessage}"
            }
    }

    private fun startTimer() {
        downloadSeconds = 0
        handler.postDelayed(timerRunnable, 1000)
    }

    private fun stopTimer() {
        handler.removeCallbacks(timerRunnable)
    }

    private fun makePillButton(label: String, bgHex: String, textHex: String, strokeHex: String?): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 15f
            includeFontPadding = false
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(textHex))
            background = roundBg(bgHex, 14, strokeHex)
            minWidth = 0
            minimumWidth = 0
            minHeight = dp(44)
            minimumHeight = dp(44)
            setPadding(dp(18), dp(12), dp(18), dp(12))
        }
    }

    private fun roundBg(hex: String, radiusDp: Int, strokeHex: String?): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(hex))
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeHex != null) {
                setStroke(dp(1), Color.parseColor(strokeHex))
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onInit(status: Int) {}

    override fun onDestroy() {
        stopTimer()
        translator?.close()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
