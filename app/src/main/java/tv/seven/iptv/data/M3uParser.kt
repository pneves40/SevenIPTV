package tv.seven.iptv.data

import tv.seven.iptv.domain.*

object M3uParser {
    private val attr = Regex("""([\w-]+)="([^"]*)"""")

    /** Preguiçoso: nunca carrega a playlist inteira em memória. */
    fun parse(lines: Sequence<String>): Sequence<Media> = sequence {
        var info: String? = null
        for (raw in lines) {
            val line = raw.trim()
            if (line.startsWith("#EXTINF")) info = line
            else if (line.isNotEmpty() && !line.startsWith("#")) {
                val i = info ?: continue
                val a = attr.findAll(i).associate { it.groupValues[1] to it.groupValues[2] }
                // o nome vem depois da primeira vírgula fora dos atributos
                val name = attr.replace(i, "").substringAfter(',', "").trim()
                val kind = when { "/movie/" in line -> Kind.MOVIE; "/series/" in line -> Kind.SERIES; else -> Kind.LIVE }
                yield(Media(line, name, kind, a["group-title"].orEmpty().ifBlank { "Sem categoria" },
                    a["tvg-logo"], line, a["tvg-id"]))
                info = null
            }
        }
    }
}
