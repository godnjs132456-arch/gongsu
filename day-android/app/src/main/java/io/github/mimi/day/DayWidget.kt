package io.github.mimi.day

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.view.View
import android.widget.RemoteViews
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

class DayWidget : AppWidgetProvider() {

    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) {
        render(c)
        Sync.periodic(c)
        Sync.now(c)
    }

    override fun onEnabled(c: Context) { Sync.periodic(c) }

    override fun onReceive(c: Context, intent: Intent) {
        super.onReceive(c, intent)
        when (intent.action) {
            ACTION_TOGGLE -> {
                val i = intent.getIntExtra("i", 0)
                val checked = intent.getBooleanExtra(RemoteViews.EXTRA_CHECKED, false)
                // 먼저 화면에 바로 반영하고, 서버 저장은 뒤에서
                Api.cache(c)?.let { j ->
                    val todos = j.optJSONArray("todos") ?: JSONArray()
                    for (n in 0 until todos.length()) {
                        val t = todos.getJSONObject(n)
                        if (t.optInt("i") == i) t.put("done", if (checked) 1 else 0)
                    }
                    Api.saveCache(c, j)
                }
                render(c)
                if (i > 0) Sync.now(c, JSONObject().put("action", "todo_set").put("i", i).put("done", checked))
            }
            ACTION_REFRESH -> {
                Api.prefs(c).edit().putBoolean("loading", true).apply()
                render(c)
                Api.prefs(c).edit().putBoolean("loading", false).apply()
                Sync.now(c)
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE = "io.github.mimi.day.TOGGLE"
        const val ACTION_REFRESH = "io.github.mimi.day.REFRESH"
        private val CELLS = intArrayOf(R.id.w0, R.id.w1, R.id.w2, R.id.w3, R.id.w4, R.id.w5, R.id.w6)
        private val TODOS = intArrayOf(R.id.t0, R.id.t1, R.id.t2, R.id.t3, R.id.t4, R.id.t5)
        private val WD = arrayOf("일", "월", "화", "수", "목", "금", "토")
        private const val INK = 0xFF4E4160.toInt()
        private const val SUB = 0xFFA99BBB.toInt()
        private const val PINK = 0xFFE57FA3.toInt()
        private const val BLUE = 0xFF7FA6E0.toInt()

        private fun won(n: Long) = NumberFormat.getNumberInstance(Locale.KOREA).format(n) + "원"

        private fun broadcast(c: Context, action: String, code: Int, mutable: Boolean, extra: ((Intent) -> Unit)? = null): PendingIntent {
            val it = Intent(c, DayWidget::class.java).setAction(action)
            extra?.invoke(it)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE)
            return PendingIntent.getBroadcast(c, code, it, flags)
        }

        fun render(c: Context) {
            val mgr = AppWidgetManager.getInstance(c)
            val ids = mgr.getAppWidgetIds(ComponentName(c, DayWidget::class.java))
            if (ids.isEmpty()) return
            val v = RemoteViews(c.packageName, R.layout.widget_day)
            val openApp = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.date, openApp)
            v.setOnClickPendingIntent(R.id.calCard, openApp)
            v.setOnClickPendingIntent(R.id.add, openApp)
            v.setOnClickPendingIntent(R.id.money, openApp)
            v.setOnClickPendingIntent(R.id.upd, broadcast(c, ACTION_REFRESH, 1, false))

            val j = Api.cache(c)
            if (!Api.configured(c) || j == null) {
                v.setTextViewText(R.id.date, "♡ 데이")
                v.setTextViewText(R.id.money, "")
                v.setTextViewText(R.id.events, if (Api.configured(c)) "불러오는 중이에요…" else "여기를 눌러 데이 앱에서 연결해 주세요 ♡")
                v.setViewVisibility(R.id.empty, View.GONE)
                TODOS.forEach { v.setViewVisibility(it, View.GONE) }
                mgr.updateAppWidget(ids, v)
                return
            }

            // 날짜 · 소비
            val today = LocalDate.parse(j.optString("today", LocalDate.now().toString()))
            v.setTextViewText(R.id.date, "${today.monthValue}월 ${today.dayOfMonth}일 ${WD[today.dayOfWeek.value % 7]}요일 ✦")
            val money = j.optJSONObject("money") ?: JSONObject()
            // 오른쪽 위 용돈: 문구는 데이(서버)가 만들어 보냄 → 문구 바꿀 때 앱 재설치 필요 없음
            val mw = money.optString("w").ifEmpty { "💸 오늘 " + won(money.optLong("today")) + "\n이번 달 " + won(money.optLong("month")) }
            val lvl = money.optString("lvl", "none")
            val msp = SpannableString(mw)
            val firstEnd = mw.indexOf('\n').let { if (it < 0) mw.length else it }
            msp.setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, firstEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            v.setTextViewText(R.id.money, msp)
            v.setTextColor(R.id.money, when (lvl) { "ok" -> 0xFF8E72C8.toInt(); "low" -> PINK; "over" -> 0xFFD9534F.toInt(); else -> SUB })
            v.setInt(R.id.money, "setBackgroundResource", when (lvl) { "low" -> R.drawable.money_low_bg; "over" -> R.drawable.money_over_bg; else -> R.drawable.money_bg })

            // 이번 주 (일~토) + 일정 있는 날 점
            val sched = j.optJSONArray("sched") ?: JSONArray()
            val byDay = HashMap<String, MutableList<JSONObject>>()
            for (n in 0 until sched.length()) {
                val e = sched.getJSONObject(n)
                byDay.getOrPut(e.optString("d")) { mutableListOf() }.add(e)
            }
            val sunday = today.minusDays((today.dayOfWeek.value % 7).toLong())
            for (n in 0 until 7) {
                val d = sunday.plusDays(n.toLong())
                val dot = if (byDay.containsKey(d.toString())) "•" else " "
                v.setTextViewText(CELLS[n], WD[n] + "\n" + d.dayOfMonth + "\n" + dot)
                v.setTextColor(CELLS[n], if (d == today) INK else if (n == 0) PINK else if (n == 6) BLUE else INK)
                v.setInt(CELLS[n], "setBackgroundResource", if (d == today) R.drawable.today_bg else R.drawable.none_bg)
            }

            // 다가오는 일정 3개
            val upcoming = (0 until sched.length()).map { sched.getJSONObject(it) }
                .filter { it.optString("d") >= today.toString() }
                .sortedWith(compareBy({ it.optString("d") }, { it.optString("t").ifEmpty { "99" } }))
                .take(3)
            v.setTextViewText(R.id.events, if (upcoming.isEmpty()) "📅 다가오는 일정 없음 ☁️" else upcoming.joinToString("\n") { e ->
                val d = LocalDate.parse(e.optString("d"))
                val day = when (d) {
                    today -> "오늘"
                    today.plusDays(1) -> "내일"
                    else -> "${d.monthValue}/${d.dayOfMonth}(${WD[d.dayOfWeek.value % 7]})"
                }
                "📅 $day " + (if (e.optString("t").isNotEmpty()) e.optString("t") + " " else "") + e.optString("title")
            })

            // 할 일 (안 한 것 먼저, 최대 6개) — 위젯에서 바로 체크
            val all = j.optJSONArray("todos") ?: JSONArray()
            val list = (0 until all.length()).map { all.getJSONObject(it) }
            val undone = list.filter { it.optInt("done") == 0 }
            val shown = (undone + list.filter { it.optInt("done") != 0 }).take(TODOS.size)
            v.setTextViewText(R.id.todoHead, if (undone.isEmpty()) "✅ 할 일" else "✅ 할 일 · ${undone.size}개 남음")
            if (list.isEmpty()) {
                v.setViewVisibility(R.id.empty, View.VISIBLE)
                v.setTextViewText(R.id.empty, "할 일 없음 🙌  ＋ 적기를 눌러 추가해요")
            } else if (undone.isEmpty()) {
                v.setViewVisibility(R.id.empty, View.VISIBLE)
                v.setTextViewText(R.id.empty, "다 끝냈어요! 최고예요 🎉")
            } else v.setViewVisibility(R.id.empty, View.GONE)
            for (n in TODOS.indices) {
                val id = TODOS[n]
                if (n >= shown.size) { v.setViewVisibility(id, View.GONE); continue }
                val t = shown[n]
                val done = t.optInt("done") != 0
                val pn = t.optInt("pn")
                val label = t.optString("text") + (if (!done && pn > 0) "  · 미룸 $pn" else "")
                val sp = SpannableString(label)
                if (done) {
                    sp.setSpan(StrikethroughSpan(), 0, t.optString("text").length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sp.setSpan(ForegroundColorSpan(SUB), 0, label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                } else if (pn > 0) {
                    sp.setSpan(ForegroundColorSpan(0xFFC98A2E.toInt()), t.optString("text").length, label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                v.setViewVisibility(id, View.VISIBLE)
                v.setTextViewText(id, sp)
                v.setCompoundButtonChecked(id, done)
                val tid = t.optInt("i")
                v.setOnCheckedChangeResponse(id, RemoteViews.RemoteResponse.fromPendingIntent(
                    broadcast(c, ACTION_TOGGLE, 100 + n, true) { it.putExtra("i", tid) }))
            }

            // 마지막 새로고침 시각
            val p = Api.prefs(c)
            val at = p.getLong("at", 0L)
            val hm = if (at > 0) SimpleDateFormat("HH:mm", Locale.KOREA).format(Date(at)) else "--:--"
            v.setTextViewText(R.id.upd, when {
                p.getBoolean("loading", false) -> "새로고침 중… ↻"
                p.getString("err", null) != null -> "⚠ 연결이 잠깐 안 됐어요 · $hm 기준  ↻"
                else -> "$hm 기준 ♡  ↻"
            })
            mgr.updateAppWidget(ids, v)
        }
    }
}
