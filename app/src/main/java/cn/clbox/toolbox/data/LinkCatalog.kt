package cn.clbox.toolbox.data

import android.content.Context
import cn.clbox.toolbox.model.LinkEntry
import org.json.JSONArray

class LinkCatalog(private val context: Context) {
    fun load(): List<LinkEntry> {
        return try {
            val raw = context.assets.open("link_catalog.json")
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            val array = JSONArray(raw)
            val result = ArrayList<LinkEntry>(array.length())
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val name = item.optString("name").trim()
                val url = item.optString("url").trim()
                if (name.isEmpty() || !(url.startsWith("https://") || url.startsWith("http://"))) {
                    continue
                }
                result += LinkEntry(
                    name = name,
                    url = url,
                    category = item.optString("category", "其他"),
                    aliases = item.optJSONArray("aliases").toStringList(),
                    sources = item.optJSONArray("sources").toStringList()
                )
            }
            result.distinctBy { it.url }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { index ->
            optString(index).takeIf { it.isNotBlank() }
        }
    }
}
