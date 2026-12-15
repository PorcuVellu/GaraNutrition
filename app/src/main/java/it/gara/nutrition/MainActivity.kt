package it.gara.nutrition

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class Item(val id: String, val name: String, val carbs: Int, val qty: Int)
class Slot(var off: Int, val ids: MutableList<String>)
class RunSlot(val off: Int, val label: String)

class MainActivity : Activity() {

    private val items = mutableListOf<Item>()
    private val slots = mutableListOf<Slot>()
    private var pH = 6
    private var pM = 0
    private var pG = 50
    private var pI = 30
    private var pF = 20

    private var runStart = 0L
    private val runSlots = mutableListOf<RunSlot>()
    private val done = mutableSetOf<Int>()

    private lateinit var prefs: SharedPreferences
    private val handler = Handler(Looper.getMainLooper())
    private var ticker: Runnable? = null

    private var etH: EditText? = null
    private var etM: EditText? = null
    private var etG: EditText? = null
    private var etI: EditText? = null
    private var etF: EditText? = null
    private var etName: EditText? = null
    private var etCarbs: EditText? = null
    private var etQty: EditText? = null
    private var elapsedTv: TextView? = null
    private var nextTv: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("gn", MODE_PRIVATE)
        load()
        build()
    }

    override fun onResume() {
        super.onResume()
        startTicker()
    }

    override fun onPause() {
        super.onPause()
        stopTicker()
    }

    // ---------- utilità ----------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    private fun tv(text: String, size: Float = 16f, bold: Boolean = false): TextView {
        val t = TextView(this)
        t.text = text
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        if (bold) t.setTypeface(null, Typeface.BOLD)
        return t
    }

    private fun btn(text: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = text
        b.setOnClickListener { onClick() }
        return b
    }

    private fun numEdit(hint: String, value: String): EditText {
        val e = EditText(this)
        e.hint = hint
        e.setText(value)
        e.inputType = InputType.TYPE_CLASS_NUMBER
        e.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        return e
    }

    private fun row(): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        return r
    }

    private fun item(id: String): Item? = items.firstOrNull { it.id == id }

    private fun slotCarbs(s: Slot): Int = s.ids.sumOf { item(it)?.carbs ?: 0 }

    private fun slotLabel(s: Slot): String {
        val n = s.ids.mapNotNull { id -> item(id)?.let { it.name + " " + it.carbs + " g" } }
        return if (n.isEmpty()) "Solo acqua" else n.joinToString(" + ")
    }

    private fun durMin(): Int = maxOf(1, pH * 60 + pM)

    private fun two(n: Int): String = if (n < 10) "0$n" else "$n"

    private fun hms(sec: Long): String {
        val s = maxOf(0L, sec)
        return (s / 3600).toString() + ":" + two((s % 3600 / 60).toInt()) + ":" + two((s % 60).toInt())
    }

    private fun mmss(sec: Long): String {
        val s = maxOf(0L, sec)
        return two((s / 60).toInt()) + ":" + two((s % 60).toInt())
    }

    private fun clock(ms: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))

    // ---------- persistenza ----------

    private fun save() {
        val o = JSONObject()
        val ia = JSONArray()
        items.forEach {
            ia.put(JSONObject().put("id", it.id).put("name", it.name).put("carbs", it.carbs).put("qty", it.qty))
        }
        o.put("items", ia)
        val sa = JSONArray()
        slots.forEach { s ->
            val ids = JSONArray()
            s.ids.forEach { ids.put(it) }
            sa.put(JSONObject().put("off", s.off).put("ids", ids))
        }
        o.put("slots", sa)
        o.put("h", pH).put("m", pM).put("g", pG).put("i", pI).put("f", pF)
        o.put("runStart", runStart)
        val ra = JSONArray()
        runSlots.forEach { ra.put(JSONObject().put("off", it.off).put("label", it.label)) }
        o.put("run", ra)
        val da = JSONArray()
        done.forEach { da.put(it) }
        o.put("done", da)
        prefs.edit().putString("state", o.toString()).apply()
    }

    private fun load() {
        val s = prefs.getString("state", null) ?: return
        try {
            val o = JSONObject(s)
            val ia = o.optJSONArray("items") ?: JSONArray()
            for (k in 0 until ia.length()) {
                val x = ia.getJSONObject(k)
                items.add(Item(x.getString("id"), x.getString("name"), x.getInt("carbs"), x.getInt("qty")))
            }
            val sa = o.optJSONArray("slots") ?: JSONArray()
            for (k in 0 until sa.length()) {
                val x = sa.getJSONObject(k)
                val ids = mutableListOf<String>()
                val ja = x.getJSONArray("ids")
                for (j in 0 until ja.length()) ids.add(ja.getString(j))
                slots.add(Slot(x.getInt("off"), ids))
            }
            pH = o.optInt("h", 6)
            pM = o.optInt("m", 0)
            pG = o.optInt("g", 50)
            pI = o.optInt("i", 30)
            pF = o.optInt("f", 20)
            runStart = o.optLong("runStart", 0L)
            val ra = o.optJSONArray("run") ?: JSONArray()
            for (k in 0 until ra.length()) {
                val x = ra.getJSONObject(k)
                runSlots.add(RunSlot(x.getInt("off"), x.getString("label")))
            }
            val da = o.optJSONArray("done") ?: JSONArray()
            for (k in 0 until da.length()) done.add(da.getInt(k))
        } catch (e: Exception) {
            // stato illeggibile: si riparte da zero
        }
    }

    // ---------- interfaccia ----------

    private fun build() {
        stopTicker()
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(32), dp(16), dp(48))
        sv.addView(col)
        setContentView(sv)
        if (runStart > 0L) buildRun(col) else buildPlan(col)
        startTicker()
    }

    private fun readParams() {
        pH = etH?.text?.toString()?.toIntOrNull() ?: pH
        pM = etM?.text?.toString()?.toIntOrNull() ?: pM
        pG = etG?.text?.toString()?.toIntOrNull() ?: pG
        pI = maxOf(5, etI?.text?.toString()?.toIntOrNull() ?: pI)
        pF = maxOf(1, etF?.text?.toString()?.toIntOrNull() ?: pF)
    }

    private fun buildPlan(col: LinearLayout) {
        col.addView(tv("Piano alimentare gara", 24f, true))

        // inventario
        col.addView(tv("1. Cosa porti", 18f, true).also { it.setPadding(0, dp(20), 0, dp(4)) })
        if (items.isEmpty()) col.addView(tv("Aggiungi i tuoi gel e le tue barrette.", 14f))
        items.toList().forEach { it0 ->
            val r = row()
            val t = tv(it0.name + " - " + it0.carbs + " g x " + it0.qty, 16f)
            t.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            r.addView(t)
            r.addView(btn("Elimina") {
                readParams()
                items.remove(it0)
                slots.forEach { s -> s.ids.remove(it0.id) }
                save()
                build()
            })
            col.addView(r)
        }
        val ar = row()
        etName = EditText(this)
        etName!!.hint = "Nome"
        etName!!.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f)
        etCarbs = numEdit("Carbo g", "")
        etQty = numEdit("Qtà", "")
        ar.addView(etName)
        ar.addView(etCarbs)
        ar.addView(etQty)
        col.addView(ar)
        col.addView(btn("Aggiungi prodotto") {
            val n = etName?.text?.toString()?.trim() ?: ""
            val c = etCarbs?.text?.toString()?.toIntOrNull() ?: 0
            val q = etQty?.text?.toString()?.toIntOrNull() ?: 0
            if (n.isEmpty() || c <= 0 || q <= 0) {
                toast("Inserisci nome, carboidrati e quantità")
            } else {
                readParams()
                items.add(Item(System.currentTimeMillis().toString(36) + items.size, n, c, q))
                save()
                build()
            }
        })

        // parametri
        col.addView(tv("2. Piano", 18f, true).also { it.setPadding(0, dp(20), 0, dp(4)) })
        val r1 = row()
        etH = numEdit("Ore", pH.toString())
        etM = numEdit("Minuti", pM.toString())
        etG = numEdit("g/ora", pG.toString())
        r1.addView(etH)
        r1.addView(etM)
        r1.addView(etG)
        col.addView(r1)
        col.addView(tv("Durata (ore, minuti) e carboidrati all'ora", 12f))
        val r2 = row()
        etI = numEdit("Ogni (min)", pI.toString())
        etF = numEdit("Primo dopo (min)", pF.toString())
        r2.addView(etI)
        r2.addView(etF)
        col.addView(r2)
        col.addView(tv("Intervallo tra gli avvisi e minuto del primo", 12f))
        col.addView(btn("Genera piano") {
            readParams()
            generate()
            save()
            build()
        })

        val sorted = slots.sortedBy { it.off }
        val total = sorted.sumOf { slotCarbs(it) }
        val hrs = durMin() / 60.0
        val summary = if (sorted.isEmpty()) "Nessun avviso: genera il piano o aggiungine uno."
        else sorted.size.toString() + " avvisi, " + total + " g in totale, media " +
            String.format(Locale.getDefault(), "%.0f", total / hrs) + " g/ora (obiettivo " + pG + ")"
        col.addView(tv(summary, 14f).also { it.setPadding(0, dp(8), 0, dp(8)) })

        val used = HashMap<String, Int>()
        sorted.forEach { s -> s.ids.forEach { used[it] = (used[it] ?: 0) + 1 } }
        items.forEach {
            if ((used[it.id] ?: 0) > it.qty) {
                col.addView(tv("Attenzione: usi " + used[it.id] + " di " + it.name + " ma ne hai " + it.qty, 13f))
            }
        }

        sorted.forEach { s ->
            val rr = row()
            val t = tv("min " + s.off + ": " + slotLabel(s), 15f)
            t.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            rr.addView(t)
            rr.addView(btn("-5") { readParams(); s.off = maxOf(1, s.off - 5); save(); build() })
            rr.addView(btn("+5") { readParams(); s.off += 5; save(); build() })
            rr.addView(btn("Cibo") { readParams(); pickFood(s) })
            rr.addView(btn("X") { readParams(); slots.remove(s); save(); build() })
            col.addView(rr)
        }
        col.addView(btn("+ Aggiungi avviso") {
            readParams()
            val last = slots.maxByOrNull { it.off }
            slots.add(Slot(if (last == null) pF else last.off + pI, mutableListOf()))
            save()
            build()
        })

        // partenza
        col.addView(tv("3. Si parte", 18f, true).also { it.setPadding(0, dp(20), 0, dp(4)) })
        val go = btn("PARTO") {
            readParams()
            AlertDialog.Builder(this)
                .setTitle("Parti adesso?")
                .setMessage("Programmo gli avvisi a partire da questo momento.")
                .setPositiveButton("Sì, parto") { _, _ -> startRun() }
                .setNegativeButton("No", null)
                .show()
        }
        go.isEnabled = slots.isNotEmpty()
        col.addView(go)
    }

    private fun pickFood(s: Slot) {
        if (items.isEmpty()) {
            toast("Aggiungi prima dei prodotti")
            return
        }
        val names = items.map { it.name + " (" + it.carbs + " g)" }.toTypedArray()
        val checked = BooleanArray(items.size) { s.ids.contains(items[it].id) }
        AlertDialog.Builder(this)
            .setTitle("Cosa mangi al minuto " + s.off)
            .setMultiChoiceItems(names, checked) { _, which, isChecked -> checked[which] = isChecked }
            .setPositiveButton("OK") { _, _ ->
                s.ids.clear()
                for (i in items.indices) if (checked[i]) s.ids.add(items[i].id)
                save()
                build()
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun generate() {
        val need = pG * pI / 60.0
        val rem = HashMap<String, Int>()
        items.forEach { rem[it.id] = it.qty }
        slots.clear()
        var last = listOf<String>()
        var off = pF
        while (off <= durMin() - 15) {
            val ids = mutableListOf<String>()
            var sum = 0
            var k = 0
            while (k < 3 && sum < need * 0.75) {
                var best: Item? = null
                var bs = Double.MAX_VALUE
                for (it in items) {
                    if ((rem[it.id] ?: 0) <= 0) continue
                    var sc = abs((need - sum) - it.carbs)
                    if (last.contains(it.id)) sc += 8.0
                    if (ids.contains(it.id)) sc += 4.0
                    if (sc < bs) {
                        bs = sc
                        best = it
                    }
                }
                if (best == null) break
                ids.add(best.id)
                rem[best.id] = (rem[best.id] ?: 0) - 1
                sum += best.carbs
                k++
            }
            last = ids.toList()
            slots.add(Slot(off, ids))
            off += pI
        }
    }

    // ---------- gara ----------

    private fun startRun() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            toast("Consenti le notifiche, poi premi di nuovo Parto")
            return
        }
        val start = System.currentTimeMillis()
        runStart = start
        runSlots.clear()
        done.clear()
        slots.sortedBy { it.off }.forEachIndexed { i, s ->
            val label = slotLabel(s)
            runSlots.add(RunSlot(s.off, label))
            schedule(i, start + s.off * 60000L, label)
        }
        save()
        build()
    }

    private fun alarmIntent(idx: Int): Intent = Intent(this, AlarmReceiver::class.java)

    private fun schedule(idx: Int, at: Long, label: String) {
        val am = getSystemService(ALARM_SERVICE) as AlarmManager
        val i = alarmIntent(idx).putExtra("label", label).putExtra("idx", idx)
        val pi = PendingIntent.getBroadcast(this, 2000 + idx, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val show = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi)
    }

    private fun stopRun() {
        val am = getSystemService(ALARM_SERVICE) as AlarmManager
        for (idx in runSlots.indices) {
            val pi = PendingIntent.getBroadcast(this, 2000 + idx, alarmIntent(idx), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            if (pi != null) {
                am.cancel(pi)
                pi.cancel()
            }
        }
        runStart = 0L
        runSlots.clear()
        done.clear()
        save()
        build()
    }

    private fun buildRun(col: LinearLayout) {
        col.addView(tv("Tempo di gara", 14f))
        elapsedTv = tv("0:00:00", 44f, true)
        elapsedTv!!.gravity = Gravity.CENTER
        col.addView(elapsedTv)
        nextTv = tv("", 18f, true)
        nextTv!!.gravity = Gravity.CENTER
        nextTv!!.setPadding(0, dp(12), 0, dp(12))
        col.addView(nextTv)

        runSlots.forEach { s ->
            val r = row()
            val isDone = done.contains(s.off)
            val t = tv(clock(runStart + s.off * 60000L) + "  " + s.label + if (isDone) "  (fatto)" else "", 15f)
            t.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            r.addView(t)
            r.addView(btn(if (isDone) "Annulla" else "Fatto") {
                if (isDone) done.remove(s.off) else done.add(s.off)
                save()
                build()
            })
            col.addView(r)
        }

        col.addView(tv("Gli avvisi sono già programmati nel sistema: puoi chiudere l'app e bloccare lo schermo.", 13f)
            .also { it.setPadding(0, dp(16), 0, dp(8)) })
        col.addView(btn("Termina e annulla gli avvisi rimasti") {
            AlertDialog.Builder(this)
                .setTitle("Terminare?")
                .setMessage("Gli avvisi non ancora scattati verranno annullati.")
                .setPositiveButton("Termina") { _, _ -> stopRun() }
                .setNegativeButton("No", null)
                .show()
        })
    }

    private fun startTicker() {
        stopTicker()
        if (runStart <= 0L) return
        val r = object : Runnable {
            override fun run() {
                tick()
                handler.postDelayed(this, 1000)
            }
        }
        ticker = r
        handler.post(r)
    }

    private fun stopTicker() {
        ticker?.let { handler.removeCallbacks(it) }
        ticker = null
    }

    private fun tick() {
        if (runStart <= 0L) return
        val now = System.currentTimeMillis()
        elapsedTv?.text = hms((now - runStart) / 1000)
        var next: RunSlot? = null
        for (s in runSlots) {
            val due = runStart + s.off * 60000L
            if (!done.contains(s.off) && due >= now - 120000L) {
                next = s
                break
            }
        }
        if (next == null) {
            nextTv?.text = "Nessun altro avviso in programma"
            return
        }
        val left = (runStart + next.off * 60000L - now) / 1000
        nextTv?.text = if (left <= 0) "ORA: " + next.label else "Prossimo tra " + mmss(left) + ": " + next.label
    }
}
