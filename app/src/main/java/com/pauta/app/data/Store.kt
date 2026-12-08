package com.pauta.app.data

import com.pauta.app.model.Block
import com.pauta.app.model.BlockType
import com.pauta.app.model.Mark
import com.pauta.app.model.MarkType
import com.pauta.app.model.Page
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Guarda todas as páginas num arquivo JSON dentro do armazenamento privado do app. */
class Store(private val file: File) {

    fun load(): List<Page> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map { pageFrom(arr.getJSONObject(it)) }
        } catch (e: Exception) {
            file.copyTo(File(file.parentFile, file.name + ".corrompido"), overwrite = true)
            emptyList()
        }
    }

    fun save(pages: List<Page>) {
        val arr = JSONArray()
        pages.forEach { arr.put(pageTo(it)) }
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(file)) {
            file.writeText(arr.toString())
            tmp.delete()
        }
    }

    fun exportJson(pages: List<Page>): String {
        val arr = JSONArray()
        pages.forEach { arr.put(pageTo(it)) }
        return arr.toString(2)
    }

    fun pageTo(p: Page): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("parentId", p.parentId ?: JSONObject.NULL)
        put("title", p.title)
        put("icon", p.icon)
        put("cover", p.cover)
        put("coverUrl", p.coverUrl ?: "")
        put("coverY", p.coverY)
        put("font", p.font)
        put("favorite", p.favorite)
        put("trashed", p.trashed)
        put("createdAt", p.createdAt)
        put("updatedAt", p.updatedAt)
        val blocks = JSONArray()
        p.blocks.forEach { blocks.put(blockTo(it)) }
        put("blocks", blocks)
    }

    private fun blockTo(b: Block): JSONObject = JSONObject().apply {
        put("id", b.id)
        put("type", b.type.name)
        put("text", b.text)
        put("checked", b.checked)
        put("collapsed", b.collapsed)
        put("indent", b.indent)
        put("pageId", b.pageId ?: JSONObject.NULL)
        put("emoji", b.emoji)
        put("bg", b.bg ?: "")
        put("color", b.color ?: "")
        if (b.type == BlockType.TABLE) {
            val rows = JSONArray()
            b.rows.forEach { r -> val a = JSONArray(); r.forEach { a.put(it) }; rows.put(a) }
            put("rows", rows)
            put("header", b.header)
        }
        val marks = JSONArray()
        b.marks.forEach { m ->
            marks.put(JSONObject().apply {
                put("t", m.type.name)
                put("s", m.start)
                put("e", m.end)
                put("c", m.color)
                if (m.hex != null) put("h", m.hex)
                if (m.value != null) put("v", m.value)
            })
        }
        put("marks", marks)
    }

    fun pageFrom(o: JSONObject): Page {
        val arr = o.optJSONArray("blocks") ?: JSONArray()
        val blocks = (0 until arr.length()).map { blockFrom(arr.getJSONObject(it)) }
        return Page(
            id = o.getString("id"),
            parentId = if (o.isNull("parentId")) null else o.optString("parentId"),
            title = o.optString("title"),
            icon = o.optString("icon"),
            cover = o.optInt("cover", -1),
            coverUrl = o.optString("coverUrl", "").ifEmpty { null },
            coverY = o.optInt("coverY", 50),
            font = o.optInt("font", 0),
            favorite = o.optBoolean("favorite"),
            trashed = o.optBoolean("trashed"),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            blocks = blocks.ifEmpty { listOf(Block()) },
        )
    }

    private fun blockFrom(o: JSONObject): Block {
        val arr = o.optJSONArray("marks") ?: JSONArray()
        val marks = (0 until arr.length()).mapNotNull {
            val m = arr.getJSONObject(it)
            val type = runCatching { MarkType.valueOf(m.getString("t")) }.getOrNull()
            type?.let { t ->
                Mark(
                    t, m.optInt("s"), m.optInt("e"), m.optInt("c"),
                    hex = if (m.has("h") && !m.isNull("h")) m.optString("h") else null,
                    value = if (m.has("v") && !m.isNull("v")) m.optString("v") else null,
                )
            }
        }
        val text = o.optString("text")
        return Block(
            id = o.optString("id"),
            type = runCatching { BlockType.valueOf(o.getString("type")) }.getOrDefault(BlockType.TEXT),
            text = text,
            marks = marks.filter { it.start >= 0 && it.end <= text.length && it.end > it.start },
            checked = o.optBoolean("checked"),
            collapsed = o.optBoolean("collapsed"),
            indent = o.optInt("indent"),
            pageId = if (o.isNull("pageId")) null else o.optString("pageId"),
            emoji = o.optString("emoji", "💡").ifEmpty { "💡" },
            bg = if (o.isNull("bg")) null else o.optString("bg").ifEmpty { null },
            color = if (o.isNull("color")) null else o.optString("color").ifEmpty { null },
            rows = o.optJSONArray("rows")?.let { arr ->
                (0 until arr.length()).map { i ->
                    val r = arr.optJSONArray(i) ?: JSONArray()
                    (0 until r.length()).map { j -> r.optString(j) }
                }
            }?.let { rows ->
                val w = rows.maxOfOrNull { it.size } ?: 0
                rows.map { r -> r + List(maxOf(0, w - r.size)) { "" } }
            } ?: emptyList(),
            header = o.optBoolean("header", true),
        )
    }
}
