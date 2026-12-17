package app.golemail.data

object Addresses {
    fun split(header: String?): List<String> {
        if (header.isNullOrBlank()) return emptyList()
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var quoted = false
        var angle = false
        for (char in header) {
            when {
                char == '"' -> { quoted = !quoted; current.append(char) }
                char == '<' && !quoted -> { angle = true; current.append(char) }
                char == '>' && !quoted -> { angle = false; current.append(char) }
                (char == ',' || char == ';') && !quoted && !angle -> {
                    current.toString().trim().takeIf { it.isNotEmpty() }?.let(result::add)
                    current.clear()
                }
                else -> current.append(char)
            }
        }
        current.toString().trim().takeIf { it.isNotEmpty() }?.let(result::add)
        return result
    }

    fun email(address: String): String {
        val start = address.lastIndexOf('<')
        val end = address.lastIndexOf('>')
        val raw = if (start >= 0 && end > start) address.substring(start + 1, end) else address
        return raw.trim().trim('"').lowercase()
    }

    fun name(address: String): String {
        val start = address.lastIndexOf('<')
        val name = if (start > 0) address.substring(0, start).trim().trim('"').trim() else ""
        return name.ifEmpty { email(address) }
    }

    fun parseInput(input: String): List<String> =
        split(input).map(::email).filter { it.contains('@') }.distinct()
}
