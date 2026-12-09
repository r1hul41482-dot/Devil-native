package com.rubel.devil
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : Activity() {
    val prefs by lazy { getSharedPreferences("devil", MODE_PRIVATE) }
    val msgs = mutableListOf<String>()
    lateinit var chatBox: LinearLayout
    lateinit var scroll: ScrollView
    lateinit var content: FrameLayout
    val models = listOf("gemini-3.8-flash","gemini-3.5-flash-lite","gemini-3.6-flash","gemini-2.5-flash-lite")

    fun cleanKey(k: String) = k.replace(Regex("[^A-Za-z0-9._-]"), "")
    fun tv(s: String, size: Float = 16f) = TextView(this).apply {
        text = s; textSize = size; setTextColor(Color.WHITE); setPadding(24,16,24,16) }
    fun btn(s: String, f: () -> Unit) = Button(this).apply {
        text = s; setOnClickListener { f() } }
    fun field(hint: String, value: String = "", pass: Boolean = false) = EditText(this).apply {
        this.hint = hint; setText(value); setTextColor(Color.WHITE)
        setHintTextColor(Color.GRAY)
        if (pass) inputType = 129 }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (!prefs.getBoolean("loggedIn", false)) welcome() else shell()
    }

    fun welcome() {
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER; setBackgroundColor(Color.BLACK); setPadding(48,48,48,48) }
        l.addView(tv("Welcome to Devil", 30f))
        l.addView(tv("Boss, ami DEVIL. Tor phone er vitorei achi."))
        l.addView(btn("START") { prefs.edit().putBoolean("loggedIn", true).apply(); shell() })
        setContentView(l)
    }

    fun shell() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK) }
        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        val nav = LinearLayout(this)
        listOf("HOME","CHAT","WORK","FUTURE","SETTING").forEach { name ->
            nav.addView(btn(name) { show(name) },
                LinearLayout.LayoutParams(0, -2, 1f)) }
        root.addView(nav); setContentView(root); show("CHAT")
    }

    fun show(name: String) {
        content.removeAllViews()
        when (name) {
            "CHAT" -> content.addView(chatView())
            "SETTING" -> content.addView(settingView())
            else -> content.addView(tv("$name\n\nBoss, ei page pore banabo.", 22f))
        }
    }

    fun loadMsgs() {
        msgs.clear()
        val s = prefs.getString("chatMsgs", null)
        if (s != null) { val a = JSONArray(s); for (i in 0 until a.length()) msgs.add(a.getString(i)) }
        if (msgs.isEmpty()) msgs.add("DEVIL: Boss, ami DEVIL. Bol boss, ki korbo?")
    }
    fun saveMsgs() {
        val a = JSONArray(); msgs.takeLast(200).forEach { a.put(it) }
        prefs.edit().putString("chatMsgs", a.toString()).apply()
    }
    fun render() {
        chatBox.removeAllViews()
        msgs.forEach { m ->
            val t = tv(m); t.gravity = if (m.startsWith("YOU:")) Gravity.END else Gravity.START
            chatBox.addView(t) }
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    fun chatView(): LinearLayout {
        loadMsgs()
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        l.addView(tv("Chat with Devil", 22f))
        scroll = ScrollView(this); chatBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(chatBox)
        l.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val row = LinearLayout(this)
        val input = field("Bol boss...")
        row.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(btn("SEND") {
            val text = input.text.toString().trim()
            if (text.isNotEmpty()) { input.setText(""); send(text) } })
        l.addView(row); render(); return l
    }

    fun send(text: String) {
        msgs.add("YOU: $text"); msgs.add("DEVIL: Thinking..."); render(); saveMsgs()
        Thread {
            val ans = reply(text)
            runOnUiThread { msgs[msgs.lastIndex] = "DEVIL: $ans"; render(); saveMsgs() }
        }.start()
    }

    fun reply(text: String): String {
        val lower = text.lowercase()
        val name = prefs.getString("firstName", "Rubel") ?: "Rubel"
        if (lower.contains("torch") || lower.contains("light")) return "Hoise boss, torch joltese"
        if (lower.contains("youtube")) return "Hoise boss, YouTube khule disi"
        if (lower == "hi" || lower.startsWith("hi ")) return "Hi $name, bolo ki korbo? Ami DEVIL."
        val key = cleanKey(prefs.getString("apiKey", "") ?: "")
        if (key.isEmpty()) return "Boss, offline mode e achi. Setting e API Key dile smart hobo."
        val memory = prefs.getString("memory", "") ?: ""
        val prompt = "You are DEVIL, Personal 2nd Brain AI. Speak Banglish, call user Boss, name $name. Memory: $memory. User: $text"
        val body = JSONObject().put("contents", JSONArray().put(JSONObject()
            .put("parts", JSONArray().put(JSONObject().put("text", prompt))))).toString()
        var lastErr = ""
        repeat(2) {
            for (m in models) {
                try {
                    val c = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent?key=$key")
                        .openConnection() as HttpURLConnection
                    c.requestMethod = "POST"; c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.connectTimeout = 20000; c.readTimeout = 30000
                    c.outputStream.use { it.write(body.toByteArray()) }
                    val code = c.responseCode
                    val resp = (if (code == 200) c.inputStream else c.errorStream)
                        ?.bufferedReader()?.readText() ?: ""
                    if (code == 200) return JSONObject(resp).getJSONArray("candidates")
                        .getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                        .getJSONObject(0).getString("text")
                    lastErr = "$m -> $code: ${resp.take(180)}"
                    if (code == 400 || code == 403) return "Boss API error: $lastErr"
                } catch (e: Exception) {
                    lastErr = "$m exception: ${e.message?.replace(key, "KEY_HIDDEN")}"
                }
            }
        }
        return "Boss API fail. Last error: $lastErr"
    }

    fun settingView(): ScrollView {
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32,32,32,32) }
        l.addView(tv("Setting", 24f))
        val nameF = field("First Name", prefs.getString("firstName", "Rubel") ?: "")
        val memF = field("Memory", prefs.getString("memory", "") ?: "")
        val keyF = field("Gemini API Key", prefs.getString("apiKey", "") ?: "", true)
        val status = tv("")
        l.addView(nameF); l.addView(memF); l.addView(keyF)
        l.addView(btn("SAVE") {
            prefs.edit().putString("firstName", nameF.text.toString().trim())
                .putString("memory", memF.text.toString())
                .putString("apiKey", cleanKey(keyF.text.toString())).apply()
            status.text = "Saved boss ✅" })
        l.addView(btn("CLEAR KEY") {
            prefs.edit().remove("apiKey").apply(); keyF.setText(""); status.text = "Key clear hoise" })
        l.addView(btn("TEST KEY") {
            status.text = "Testing..."
            val key = cleanKey(keyF.text.toString())
            Thread {
                val r = try {
                    val c = URL("https://generativelanguage.googleapis.com/v1beta/models?key=$key")
                        .openConnection() as HttpURLConnection
                    c.connectTimeout = 20000
                    if (c.responseCode == 200) "Key Working ✅" else "Key fail: ${c.responseCode}"
                } catch (e: Exception) { "Net fail: ${e.message?.replace(key, "KEY_HIDDEN")}" }
                runOnUiThread { status.text = r }
            }.start() })
        l.addView(status)
        return ScrollView(this).apply { addView(l) }
    }
}
