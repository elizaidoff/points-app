package com.elizaidoff.daata

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Changes the user made to an item: a new name, new level names, or a split into parts. */
data class Custom(val name: String? = null, val levelNames: List<String> = emptyList(), val parts: List<Part> = emptyList())

/** Everything lives in one JSON file on the phone. */
class Store(private val ctx: Context) {
    private val file = File(ctx.filesDir, "daata.json")

    var name: String = ""
    var lock: Boolean = false
    var first: Long = Days.today()
    val marks = HashMap<Long, HashMap<String, Int>>()
    val custom = HashMap<String, Custom>()

    init { load() }

    fun load() {
        marks.clear(); custom.clear()
        if (!file.exists()) { first = Days.today(); save(); return }
        runCatching { fromJson(JSONObject(file.readText())) }
    }

    private fun fromJson(o: JSONObject) {
        marks.clear(); custom.clear()
        name = o.optString("name", "")
        lock = o.optBoolean("lock", false)
        first = o.optLong("first", Days.today())
        o.optJSONObject("marks")?.let { m ->
            for (k in m.keys()) {
                val day = k.toLongOrNull() ?: continue
                val dm = m.getJSONObject(k)
                val map = HashMap<String, Int>()
                for (id in dm.keys()) map[id] = dm.getInt(id)
                if (map.isNotEmpty()) marks[day] = map
            }
        }
        o.optJSONObject("custom")?.let { c ->
            for (id in c.keys()) {
                val x = c.getJSONObject(id)
                val ln = x.optJSONArray("levels")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
                val ps = x.optJSONArray("parts")?.let { a ->
                    (0 until a.length()).map { val p = a.getJSONObject(it); Part(p.getString("n"), p.getInt("v")) }
                }.orEmpty()
                custom[id] = Custom(x.optString("name").ifBlank { null }, ln, ps)
            }
        }
    }

    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("app", "daata").put("v", 1)
        o.put("name", name).put("lock", lock).put("first", first)
        val m = JSONObject()
        for ((d, map) in marks) if (map.isNotEmpty()) {
            val dm = JSONObject(); for ((k, v) in map) dm.put(k, v); m.put(d.toString(), dm)
        }
        o.put("marks", m)
        val c = JSONObject()
        for ((id, x) in custom) {
            val j = JSONObject()
            x.name?.let { j.put("name", it) }
            if (x.levelNames.isNotEmpty()) j.put("levels", JSONArray(x.levelNames))
            if (x.parts.isNotEmpty()) j.put("parts", JSONArray().also { a -> x.parts.forEach { p -> a.put(JSONObject().put("n", p.name).put("v", p.pts)) } })
            c.put(id, j)
        }
        o.put("custom", c)
        return o
    }

    fun save() { runCatching { file.writeText(toJson().toString()) } }

    fun restore(text: String): Boolean = runCatching {
        val o = JSONObject(text)
        if (o.optString("app") != "daata") return false
        fromJson(o); save(); true
    }.getOrDefault(false)

    /** The items with the user's names and splits applied. */
    fun items(): List<Item> = Defaults.items.map { base ->
        val c = custom[base.id] ?: return@map base
        val lv = if (c.levelNames.isEmpty()) base.levels else base.levels.mapValues { (_, list) ->
            val wk = base.levels[DayKind.WEEKDAY] ?: list
            list.map { l ->
                // rename by the level's place in the weekday list (Shabbat lists keep matching places)
                val pos = if (list.size == wk.size) list.indexOf(l) else wk.indexOfFirst { it.rank == l.rank }
                val n = c.levelNames.getOrNull(pos)
                if (n.isNullOrBlank()) l else l.copy(name = n)
            }
        }
        base.copy(
            name = c.name ?: base.name,
            levels = lv,
            dayNames = if (c.name != null) emptyMap() else base.dayNames,
            parts = c.parts
        )
    }

    fun marksOf(d: Long): Map<String, Int> = marks[d].orEmpty()

    fun set(d: Long, key: String, level: Int?) {
        val m = marks.getOrPut(d) { HashMap() }
        if (level == null) m.remove(key) else m[key] = level
        if (m.isEmpty()) marks.remove(d)
        if (d < first) first = d
        save()
    }

    fun setCustom(id: String, c: Custom?) {
        val old = custom[id]
        if (c == null) custom.remove(id) else custom[id] = c
        // when splitting or merging, move the day's mark to the new form
        val wasSplit = old?.parts?.isNotEmpty() == true
        val isSplit = c?.parts?.isNotEmpty() == true
        if (wasSplit != isSplit) for ((_, m) in marks) {
            if (isSplit) { if (m.remove(id) != null) c!!.parts.indices.forEach { m["$id#$it"] = 0 } }
            else { val had = m.keys.filter { it.startsWith("$id#") }; had.forEach { m.remove(it) }; if (had.isNotEmpty()) m[id] = 0 }
        } else if (isSplit) for ((_, m) in marks) {
            m.keys.filter { it.startsWith("$id#") && (it.substringAfter('#').toIntOrNull() ?: 99) >= c!!.parts.size }.forEach { m.remove(it) }
        }
        marks.entries.removeAll { it.value.isEmpty() }
        save()
    }

    fun firstDay(): Long = minOf(first, marks.keys.minOrNull() ?: first)

    companion object {
        @Volatile private var inst: Store? = null
        fun get(ctx: Context) = inst ?: synchronized(this) { inst ?: Store(ctx.applicationContext).also { inst = it } }
    }
}
