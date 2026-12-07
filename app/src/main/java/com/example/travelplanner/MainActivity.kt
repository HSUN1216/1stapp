package com.example.travelplanner

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

class Item(
    var day: Int,
    var time: String,
    var place: String,
    var note: String,
    var cost: Double,
    var done: Boolean,
    var mapUrl: String = ""
)

class Trip(var name: String, var date: String, val items: MutableList<Item> = mutableListOf())

class MainActivity : Activity() {

    private val trips = mutableListOf<Trip>()
    private var current = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        load()
        showTrips()
        if (savedInstanceState == null) handleShare(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent != null) {
            setIntent(intent)
            handleShare(intent)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (current >= 0) showTrips() else super.onBackPressed()
    }

    // ---------- 接收 Google 地圖分享 ----------

    private fun handleShare(i: Intent?) {
        if (i == null || i.action != Intent.ACTION_SEND) return
        val raw = i.getStringExtra(Intent.EXTRA_TEXT) ?: return
        i.action = null

        val url = Regex("https?://\\S+").find(raw)?.value ?: ""
        val name = raw.replace(url, "").lines().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: ""

        if (trips.isEmpty()) {
            Toast.makeText(this, "請先建立一趟旅程，再從地圖分享地點", Toast.LENGTH_LONG).show()
            return
        }
        if (current in trips.indices) {
            val ti = current
            editItem(ti, null, name, url)
        } else {
            val names = trips.map { it.name }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("加入哪一趟旅程？")
                .setItems(names) { _, which ->
                    showTrip(which)
                    editItem(which, null, name, url)
                }
                .show()
        }
    }

    private fun openMap(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            Toast.makeText(this, "無法開啟地圖", Toast.LENGTH_SHORT).show()
        }
    }

    private fun searchUrl(q: String): String =
        "https://www.google.com/maps/search/?api=1&query=" + Uri.encode(q)

    // ---------- 資料存取 ----------

    private fun save() {
        val arr = JSONArray()
        for (t in trips) {
            val o = JSONObject()
            o.put("name", t.name)
            o.put("date", t.date)
            val items = JSONArray()
            for (i in t.items) {
                val io = JSONObject()
                io.put("day", i.day)
                io.put("time", i.time)
                io.put("place", i.place)
                io.put("note", i.note)
                io.put("cost", i.cost)
                io.put("done", i.done)
                io.put("map", i.mapUrl)
                items.put(io)
            }
            o.put("items", items)
            arr.put(o)
        }
        getSharedPreferences("data", Context.MODE_PRIVATE)
            .edit().putString("trips", arr.toString()).apply()
    }

    private fun load() {
        val s = getSharedPreferences("data", Context.MODE_PRIVATE)
            .getString("trips", null) ?: return
        try {
            val arr = JSONArray(s)
            for (k in 0 until arr.length()) {
                val o = arr.getJSONObject(k)
                val t = Trip(o.getString("name"), o.getString("date"))
                val items = o.getJSONArray("items")
                for (j in 0 until items.length()) {
                    val io = items.getJSONObject(j)
                    t.items.add(
                        Item(
                            io.getInt("day"),
                            io.getString("time"),
                            io.getString("place"),
                            io.getString("note"),
                            io.getDouble("cost"),
                            io.getBoolean("done"),
                            io.optString("map", "")
                        )
                    )
                }
                trips.add(t)
            }
        } catch (e: Exception) {
            // 資料壞掉就忽略
        }
    }

    // ---------- 畫面 ----------

    private fun showTrips() {
        current = -1
        screen("我的旅程") {
            addView(button("＋ 新增旅程") { editTrip(null) })
            if (trips.isEmpty()) {
                addView(text("還沒有旅程，點上面的按鈕新增吧！", 16))
            }
            trips.forEachIndexed { idx, t ->
                addView(card("${t.name}\n${t.date}　共 ${t.items.size} 個行程") { showTrip(idx) })
            }
        }
    }

    private fun showTrip(idx: Int) {
        current = idx
        val t = trips[idx]
        screen(t.name) {
            val total = t.items.sumOf { it.cost }
            addView(text("${t.date}　總花費：${fmt(total)} 元", 16))
            addView(button("🗺 開啟 Google 地圖找地點") { openMap("https://www.google.com/maps") })
            addView(button("＋ 手動新增行程項目") { editItem(idx, null) })
            addView(button("編輯旅程名稱／日期") { editTrip(idx) })
            val days = t.items.map { it.day }.distinct().sorted()
            for (d in days) {
                addView(text("第 $d 天", 20, true))
                t.items.filter { it.day == d }.sortedBy { it.time }.forEach { item ->
                    val mark = if (item.done) "✅" else "⬜"
                    var s = "$mark ${item.time}　${item.place}"
                    if (item.mapUrl.isNotEmpty()) s += "\n📍 已附地圖連結"
                    if (item.cost > 0) s += "\n💰 ${fmt(item.cost)} 元"
                    if (item.note.isNotEmpty()) s += "\n📝 ${item.note}"
                    addView(card(s) { editItem(idx, item) })
                }
            }
        }
    }

    // ---------- 對話框 ----------

    private fun editTrip(idx: Int?) {
        val t = if (idx != null) trips[idx] else null
        val name = field("旅程名稱（例如：東京五日遊）", t?.name ?: "")
        val date = field("日期（例如：2027/01/10 ~ 01/14）", t?.date ?: "")
        val b = AlertDialog.Builder(this)
            .setTitle(if (t == null) "新增旅程" else "編輯旅程")
            .setView(form(name, date))
            .setPositiveButton("儲存") { _, _ ->
                val n = name.text.toString().trim()
                if (n.isNotEmpty()) {
                    if (t == null) {
                        trips.add(Trip(n, date.text.toString().trim()))
                    } else {
                        t.name = n
                        t.date = date.text.toString().trim()
                    }
                    save()
                    if (idx == null) showTrips() else showTrip(idx)
                }
            }
            .setNegativeButton("取消", null)
        if (idx != null) {
            b.setNeutralButton("刪除旅程") { _, _ ->
                confirm("確定要刪除這趟旅程嗎？") {
                    trips.removeAt(idx)
                    save()
                    showTrips()
                }
            }
        }
        b.show()
    }

    private fun editItem(ti: Int, item: Item?, preName: String = "", preUrl: String = "") {
        val t = trips[ti]
        val mapUrl = item?.mapUrl ?: preUrl
        val day = field("第幾天（數字）", (item?.day ?: 1).toString(), true)
        val time = field("時間（例如 09:30）", item?.time ?: "")
        val place = field("地點／活動", item?.place ?: preName)
        val mapBtn = button("🗺 在 Google 地圖開啟／搜尋") {
            if (mapUrl.isNotEmpty()) {
                openMap(mapUrl)
            } else {
                val q = place.text.toString().trim()
                openMap(if (q.isEmpty()) "https://www.google.com/maps" else searchUrl(q))
            }
        }
        val cost = field("花費（元）", if (item != null && item.cost > 0) fmt(item.cost) else "", true)
        val note = field("備註／心得記錄", item?.note ?: "")
        val done = CheckBox(this)
        done.text = "已完成"
        done.isChecked = item?.done ?: false

        val b = AlertDialog.Builder(this)
            .setTitle(if (item == null) "新增行程項目" else "編輯行程項目")
            .setView(form(day, time, place, mapBtn, cost, note, done))
            .setPositiveButton("儲存") { _, _ ->
                val p = place.text.toString().trim()
                if (p.isNotEmpty()) {
                    val d = day.text.toString().toDoubleOrNull()?.toInt() ?: 1
                    val c = cost.text.toString().toDoubleOrNull() ?: 0.0
                    if (item == null) {
                        t.items.add(
                            Item(d, time.text.toString().trim(), p, note.text.toString().trim(), c, done.isChecked, mapUrl)
                        )
                    } else {
                        item.day = d
                        item.time = time.text.toString().trim()
                        item.place = p
                        item.note = note.text.toString().trim()
                        item.cost = c
                        item.done = done.isChecked
                    }
                    save()
                    showTrip(ti)
                }
            }
            .setNegativeButton("取消", null)
        if (item != null) {
            b.setNeutralButton("刪除") { _, _ ->
                t.items.remove(item)
                save()
                showTrip(ti)
            }
        }
        b.show()
    }

    private fun confirm(msg: String, action: () -> Unit) {
        AlertDialog.Builder(this)
            .setMessage(msg)
            .setPositiveButton("確定") { _, _ -> action() }
            .setNegativeButton("取消", null)
            .show()
    }

    // ---------- 小工具 ----------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun fmt(d: Double): String =
        if (d == d.toLong().toDouble()) d.toLong().toString() else String.format("%.1f", d)

    private fun screen(title: String, build: LinearLayout.() -> Unit) {
        val scroll = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(16), dp(16), dp(16), dp(16))
        box.build()
        scroll.addView(box)
        setContentView(scroll)
        this.title = title
    }

    private fun text(s: String, size: Int, bold: Boolean = false): TextView {
        val tv = TextView(this)
        tv.text = s
        tv.textSize = size.toFloat()
        if (bold) tv.setTypeface(null, Typeface.BOLD)
        tv.setPadding(0, dp(8), 0, dp(4))
        return tv
    }

    private fun button(label: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = label
        b.setOnClickListener { onClick() }
        return b
    }

    private fun card(s: String, onClick: () -> Unit): TextView {
        val tv = TextView(this)
        tv.text = s
        tv.textSize = 16f
        tv.setTextColor(Color.BLACK)
        tv.setBackgroundColor(Color.parseColor("#EEEEEE"))
        tv.setPadding(dp(14), dp(12), dp(14), dp(12))
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(0, dp(6), 0, dp(6))
        tv.layoutParams = lp
        tv.setOnClickListener { onClick() }
        return tv
    }

    private fun field(hint: String, value: String, number: Boolean = false): EditText {
        val e = EditText(this)
        e.hint = hint
        e.setText(value)
        if (number) {
            e.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        return e
    }

    private fun form(vararg views: View): LinearLayout {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), dp(8))
        for (v in views) box.addView(v)
        return box
    }
}
