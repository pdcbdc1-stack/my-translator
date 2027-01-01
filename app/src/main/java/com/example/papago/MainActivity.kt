package com.example.papago

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var inputText: EditText
    private lateinit var resultText: TextView
    private lateinit var statusText: TextView
    private lateinit var directionLabel: TextView
    private lateinit var inputLangLabel: TextView
    private lateinit var outputLangLabel: TextView

    private var translator: Translator? = null
    private var tts: TextToSpeech? = null
    private var isKoToZh = true
    private var isModelReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        val root = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F4F6F8"))
            isFillViewport = true
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(24))
        }

        // 상단 헤더 (번역 방향 전환)
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = cardBg("#FFFFFF", 16)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }

        directionLabel = TextView(this).apply {
            text = "한국어  →  중국어"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#111827"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val switchBtn = Button(this).apply {
            text = "전환 ⇄"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = cardBg("#03C75A", 12)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener {
                isKoToZh = !isKoToZh
                updateLanguageLabels()
                setupTranslator()
            }
        }

        header.addView(directionLabel)
        header.addView(switchBtn)

        // 상태 표시줄
        statusText = TextView(this).apply {
            text = "오프라인 언어팩 확인 중..."
            textSize = 13f
            setTextColor(Color.parseColor("#4B5563"))
            setPadding(dp(4), dp(10), dp(4), dp(10))
        }

        // 입력 카드
        val inputCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg("#FFFFFF", 16)
            setPadding(dp(16), dp(16), dp(16), dp(12))
        }

        inputLangLabel = TextView(this).apply {
            text = "한국어 (입력창 → 키보드 마이크로 말하기)"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#03C75A"))
        }

        inputText = EditText(this).apply {
            hint = "번역할 문장을 입력하거나 키보드 마이크를 누르세요"
            textSize = 17f
            minLines = 4
            gravity = Gravity.TOP or Gravity.START
            background = null
            setTextColor(Color.parseColor("#111827"))
            setHintTextColor(Color.parseColor("#9CA3AF"))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setPadding(0, dp(10), 0, dp(12))
        }

        val inputActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        val clearBtn = Button(this).apply {
            text = "지우기"
            isAllCaps = false
            setTextColor(Color.parseColor("#374151"))
            background = cardBg("#E5E7EB", 10)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(40)
            ).apply { marginEnd = dp(8) }
            setOnClickListener {
                inputText.text.clear()
                resultText.text = ""
            }
        }

        val translateBtn = Button(this).apply {
            text = "번역하기"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = cardBg("#03C75A", 10)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(40)
            )
            setOnClickListener {
                val text = inputText.text.toString().trim()
                if (text.isEmpty()) {
                    Toast.makeText(this@MainActivity, "번역할 내용을 입력해 주세요.", Toast.LENGTH_SHORT).show()
                } else {
                    translateText(text)
                }
            }
        }

        inputActions.addView(clearBtn)
        inputActions.addView(translateBtn)
        inputCard.addView(inputLangLabel)
        inputCard.addView(inputText)
        inputCard.addView(inputActions)

        // 간격
        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(12))
        }

        // 결과 카드
        val outputCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg("#FFFFFF", 16)
            setPadding(dp(16), dp(16), dp(16), dp(12))
        }

        outputLangLabel = TextView(this).apply {
            text = "중국어 번역 결과"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#2563EB"))
        }

        resultText = TextView(this).apply {
            text = "여기에 번역 결과가 표시됩니다."
            textSize = 19f
            minLines = 3
            setTextColor(Color.parseColor("#111827"))
            setTextIsSelectable(true)
            setPadding(0, dp(12), 0, dp(14))
        }

        val outputActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        val copyBtn = Button(this).apply {
            text = "복사"
            isAllCaps = false
            setTextColor(Color.parseColor("#374151"))
            background = cardBg("#E5E7EB", 10)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(40)
            ).apply { marginEnd = dp(8) }
            setOnClickListener {
                val translated = resultText.text.toString().trim()
                if (translated.isNotEmpty() && translated != "여기에 번역 결과가 표시됩니다.") {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("translation", translated))
                    Toast.makeText(this@MainActivity, "복사되었습니다.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val speakBtn = Button(this).apply {
            text = "읽어주기"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = cardBg("#2563EB", 10)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(40)
            )
            setOnClickListener {
                val translated = resultText.text.toString().trim()
                if (translated.isNotEmpty() && translated != "여기에 번역 결과가 표시됩니다.") {
                    tts?.language = if (isKoToZh) Locale.SIMPLIFIED_CHINESE else Locale.KOREAN
                    tts?.speak(translated, TextToSpeech.QUEUE_FLUSH, null, null)
                }
            }
        }

        outputActions.addView(copyBtn)
        outputActions.addView(speakBtn)
        outputCard.addView(outputLangLabel)
        outputCard.addView(resultText)
        outputCard.addView(outputActions)

        container.addView(header)
        container.addView(statusText)
        container.addView(inputCard)
        container.addView(spacer)
        container.addView(outputCard)
        root.addView(container)
        setContentView(root)

        updateLanguageLabels()
        setupTranslator()
    }

    private fun updateLanguageLabels() {
        if (isKoToZh) {
            directionLabel.text = "한국어  →  중국어"
            inputLangLabel.text = "한국어 (입력창 → 키보드 마이크로 말하기)"
            outputLangLabel.text = "중국어 번역 결과"
        } else {
            directionLabel.text = "중국어  →  한국어"
            inputLangLabel.text = "중국어 (입력창 → 키보드 마이크로 말하기)"
            outputLangLabel.text = "한국어 번역 결과"
        }
    }

    private fun setupTranslator() {
        isModelReady = false
        translator?.close()

        val source = if (isKoToZh) TranslateLanguage.KOREAN else TranslateLanguage.CHINESE
        val target = if (isKoToZh) TranslateLanguage.CHINESE else TranslateLanguage.KOREAN
        statusText.text = "오프라인 언어팩 확인 중... (최초 1회 다운로드 필요)"

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(source)
            .setTargetLanguage(target)
            .build()

        translator = Translation.getClient(options)
        val conditions = DownloadConditions.Builder().build()

        translator?.downloadModelIfNeeded(conditions)
            ?.addOnSuccessListener {
                isModelReady = true
                statusText.text = "준비 완료 — 인터넷·VPN 없이 오프라인 번역 가능"
            }
            ?.addOnFailureListener { e ->
                isModelReady = false
                statusText.text = "언어팩 다운로드 실패 (최초 1회 VPN/인터넷 연결 후 앱을 다시 여세요): ${e.localizedMessage}"
            }
    }

    private fun translateText(text: String) {
        if (!isModelReady) {
            Toast.makeText(this, "언어팩이 아직 준비되지 않았습니다.", Toast.LENGTH_SHORT).show()
            setupTranslator()
            return
        }
        translator?.translate(text)
            ?.addOnSuccessListener { translated ->
                resultText.text = translated
            }
            ?.addOnFailureListener { e ->
                resultText.text = "번역 실패: ${e.localizedMessage}"
            }
    }

    private fun cardBg(hex: String, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(hex))
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onInit(status: Int) {}

    override fun onDestroy() {
        translator?.close()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
