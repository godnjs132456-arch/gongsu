package io.github.mimi.day

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** 앱을 열면: 처음엔 연결 화면, 그다음부터는 데이 앱(달력·할 일·소비) */
class MainActivity : Activity() {
    private var web: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#FFF4F8")
        if (Api.configured(this)) showWeb() else showSetup()
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    private fun showSetup() {
        web = null
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#FFF4F8"))
            setPadding(dp(24), dp(56), dp(24), dp(24))
            fitsSystemWindows = true
        }
        box.addView(TextView(this).apply {
            text = "♡ 데이 연결하기"
            textSize = 24f
            setTextColor(Color.parseColor("#8E72C8"))
            paint.isFakeBoldText = true
        })
        box.addView(TextView(this).apply {
            text = "\n1. 텔레그램 데이에게 /widget 을 보내요\n2. 맨 처음 온 긴 메시지를 꾹 눌러 [복사]해요 (통째로 복사해도 돼요)\n3. 이 앱으로 돌아오면 아래 칸에 자동으로 들어가요 → [연결하기]\n\n주소에는 미미님 전용 열쇠가 들어 있어서 이 폰에만 저장돼요."
            textSize = 15f
            setTextColor(Color.parseColor("#4E4160"))
            setLineSpacing(0f, 1.25f)
        })
        val input = EditText(this).apply {
            hint = "여기에 주소 붙여넣기"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
            textSize = 14f
        }
        runCatching {
            val clip = (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
            val t = clip?.getItemAt(0)?.text?.toString() ?: ""
            if ("api=" in t || "exec?key=" in t) input.setText(t)
        }
        box.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) })
        box.addView(Button(this).apply {
            text = "연결하기"
            setOnClickListener {
                if (Api.saveLink(this@MainActivity, input.text.toString())) {
                    Toast.makeText(this@MainActivity, "연결됐어요 ♡ 홈 화면에 '데이 위젯'을 추가해 보세요", Toast.LENGTH_LONG).show()
                    Sync.periodic(this@MainActivity)
                    Sync.now(this@MainActivity)
                    showWeb()
                } else {
                    Toast.makeText(this@MainActivity, "주소가 맞지 않아요. 데이가 보낸 주소 전체를 붙여넣어 주세요", Toast.LENGTH_LONG).show()
                }
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        setContentView(box)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun showWeb() {
        val root = FrameLayout(this).apply {
            fitsSystemWindows = true
            setBackgroundColor(Color.parseColor("#FFF4F8"))
        }
        val w = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            loadUrl(Api.siteUrl(this@MainActivity))
        }
        web = w
        root.addView(w, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(TextView(this).apply {
            text = "⚙"
            textSize = 15f
            setTextColor(Color.parseColor("#B9A6DB"))
            setPadding(dp(12), dp(4), dp(12), dp(4))
            setOnLongClickListener { showSetup(); true }
            setOnClickListener { Toast.makeText(this@MainActivity, "길게 누르면 연결을 다시 할 수 있어요", Toast.LENGTH_SHORT).show() }
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START))
        setContentView(root)
    }

    override fun onPause() {
        super.onPause()
        if (Api.configured(this)) Sync.now(this) // 앱에서 바꾼 것 → 위젯에도 바로
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val w = web
        if (w != null && w.canGoBack()) w.goBack() else super.onBackPressed()
    }
}
