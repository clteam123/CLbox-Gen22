package cn.clbox.toolbox.model

data class LinkEntry(
    val name: String,
    val url: String,
    val category: String,
    val aliases: List<String>,
    val sources: List<String>
)
