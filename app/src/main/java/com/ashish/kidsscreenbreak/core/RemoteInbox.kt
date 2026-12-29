package com.ashish.kidsscreenbreak.core

data class RemoteTvMessage(
    val id: String,
    val title: String,
    val body: String,
    val sentAtMs: Long,
)

data class ParsedNtfy(
    val event: String,
    val id: String,
    val message: String,
    val title: String,
    val tags: List<String>,
    val timeSec: Long,
)

object RemoteInbox {
    const val OUT_TAG = "kidsscreenbreak_out"
    const val DEFAULT_TITLE = "Message from Parents"
    const val SEEN_CAP = 64
    const val EMPTY_NTFY_BODY = "triggered"

    fun parseLine(line: String): ParsedNtfy? {
        val fields = MiniJson.topLevel(line) ?: return null
        return ParsedNtfy(
            event = fields.strings["event"].orEmpty(),
            id = fields.strings["id"].orEmpty(),
            message = fields.strings["message"].orEmpty(),
            title = fields.strings["title"].orEmpty(),
            tags = fields.tags,
            timeSec = fields.timeSec,
        )
    }

    fun displayTitle(title: String): String =
        title.trim().ifBlank { DEFAULT_TITLE }

    fun remember(seen: LinkedHashSet<String>, id: String) {
        if (id.isBlank()) return
        seen.remove(id)
        seen.add(id)
        while (seen.size > SEEN_CAP) {
            val first = seen.first()
            seen.remove(first)
        }
    }
}

class RemoteInboxSession(
    seenIds: Collection<String> = emptyList(),
    var freshConnectStartedAtMs: Long? = null,
) {
    private val seen = LinkedHashSet<String>()

    init {
        seenIds.forEach { RemoteInbox.remember(seen, it) }
    }

    fun seenIds(): List<String> = seen.toList()

    fun lastSeenId(): String = seen.lastOrNull().orEmpty()

    fun consider(line: String): RemoteTvMessage? {
        val parsed = RemoteInbox.parseLine(line) ?: return null
        if (parsed.event != "message") return null
        if (parsed.id.isBlank()) return null
        val duplicate = parsed.id in seen
        RemoteInbox.remember(seen, parsed.id)
        if (duplicate) return null
        if (parsed.tags.any { it == RemoteInbox.OUT_TAG }) return null
        var title = parsed.title.trim()
        var body = parsed.message.trim()
        if (body.equals(RemoteInbox.EMPTY_NTFY_BODY, ignoreCase = true)) {
            // ntfy fills an empty post with "triggered"; keep a title-only message.
            body = title
            title = ""
        }
        if (body.isEmpty()) return null
        val startedAt = freshConnectStartedAtMs
        if (startedAt != null && parsed.timeSec > 0L) {
            val sentAtMs = parsed.timeSec * 1000L
            if (sentAtMs + 999L < startedAt) return null
        }
        return RemoteTvMessage(
            id = parsed.id,
            title = RemoteInbox.displayTitle(title),
            body = body,
            sentAtMs = if (parsed.timeSec > 0L) parsed.timeSec * 1000L else 0L,
        )
    }
}

class RemoteMessageQueue {
    private val pending = ArrayDeque<RemoteTvMessage>()

    var current: RemoteTvMessage? = null
        private set

    fun offer(message: RemoteTvMessage): RemoteTvMessage? {
        if (current == null) {
            current = message
            return message
        }
        pending.addLast(message)
        return null
    }

    fun acknowledge(): RemoteTvMessage? {
        current = pending.removeFirstOrNull()
        return current
    }

    fun clear() {
        pending.clear()
        current = null
    }
}

internal data class JsonFields(
    val strings: Map<String, String>,
    val tags: List<String>,
    val timeSec: Long,
)

internal object MiniJson {
    fun topLevel(raw: String): JsonFields? {
        val s = raw.trim()
        if (s.isEmpty() || s[0] != '{') return null
        val strings = mutableMapOf<String, String>()
        val tags = mutableListOf<String>()
        var timeSec = 0L
        var i = 1
        try {
            while (i < s.length) {
                i = skipWs(s, i)
                if (i < s.length && s[i] == '}') break
                val keyRead = readString(s, i) ?: return null
                val key = keyRead.first
                i = skipWs(s, keyRead.second)
                if (i >= s.length || s[i] != ':') return null
                i = skipWs(s, i + 1)
                if (i >= s.length) return null
                when (s[i]) {
                    '"' -> {
                        val value = readString(s, i) ?: return null
                        strings[key] = value.first
                        i = value.second
                    }
                    '[' -> {
                        val arr = readStringArray(s, i) ?: return null
                        if (key == "tags") {
                            tags.clear()
                            tags.addAll(arr.first)
                        }
                        i = arr.second
                    }
                    '{', 't', 'f', 'n' -> i = skipValue(s, i) ?: return null
                    else -> {
                        val num = readNumber(s, i) ?: return null
                        if (key == "time") timeSec = num.first
                        i = num.second
                    }
                }
                i = skipWs(s, i)
                if (i < s.length && s[i] == ',') {
                    i++
                    continue
                }
                if (i < s.length && s[i] == '}') break
                return null
            }
        } catch (_: Exception) {
            return null
        }
        return JsonFields(strings, tags, timeSec)
    }

    private fun skipWs(s: String, start: Int): Int {
        var i = start
        while (i < s.length && s[i].isWhitespace()) i++
        return i
    }

    private fun readString(s: String, start: Int): Pair<String, Int>? {
        if (start >= s.length || s[start] != '"') return null
        val out = StringBuilder()
        var i = start + 1
        while (i < s.length) {
            val c = s[i]
            when {
                c == '"' -> return out.toString() to (i + 1)
                c == '\\' -> {
                    if (i + 1 >= s.length) return null
                    when (val n = s[i + 1]) {
                        '"', '\\', '/' -> out.append(n)
                        'b' -> out.append('\b')
                        'f' -> out.append('\u000C')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'u' -> {
                            if (i + 5 >= s.length) return null
                            val hex = s.substring(i + 2, i + 6)
                            out.append(hex.toInt(16).toChar())
                            i += 4
                        }
                        else -> out.append(n)
                    }
                    i += 2
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return null
    }

    private fun readStringArray(s: String, start: Int): Pair<List<String>, Int>? {
        if (start >= s.length || s[start] != '[') return null
        val out = mutableListOf<String>()
        var i = skipWs(s, start + 1)
        if (i < s.length && s[i] == ']') return out to (i + 1)
        while (i < s.length) {
            i = skipWs(s, i)
            if (i < s.length && s[i] == '"') {
                val value = readString(s, i) ?: return null
                out += value.first
                i = value.second
            } else {
                i = skipValue(s, i) ?: return null
            }
            i = skipWs(s, i)
            if (i < s.length && s[i] == ',') {
                i++
                continue
            }
            if (i < s.length && s[i] == ']') return out to (i + 1)
            return null
        }
        return null
    }

    private fun readNumber(s: String, start: Int): Pair<Long, Int>? {
        var i = start
        if (i < s.length && (s[i] == '-' || s[i] == '+')) i++
        val numStart = i
        while (i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == 'e' || s[i] == 'E' || s[i] == '+' || s[i] == '-')) {
            i++
        }
        if (i == numStart) return null
        val token = s.substring(start, i)
        val value = token.toLongOrNull() ?: token.toDoubleOrNull()?.toLong() ?: return null
        return value to i
    }

    private fun skipValue(s: String, start: Int): Int? {
        if (start >= s.length) return null
        return when (s[start]) {
            '"' -> readString(s, start)?.second
            '[' -> {
                var i = start + 1
                var depth = 1
                while (i < s.length && depth > 0) {
                    when (s[i]) {
                        '"' -> i = readString(s, i)?.second ?: return null
                        '[' -> {
                            depth++
                            i++
                        }
                        ']' -> {
                            depth--
                            i++
                        }
                        '{' -> {
                            i = skipValue(s, i) ?: return null
                        }
                        else -> i++
                    }
                }
                if (depth == 0) i else null
            }
            '{' -> {
                var i = start + 1
                var depth = 1
                while (i < s.length && depth > 0) {
                    when (s[i]) {
                        '"' -> i = readString(s, i)?.second ?: return null
                        '{' -> {
                            depth++
                            i++
                        }
                        '}' -> {
                            depth--
                            i++
                        }
                        else -> i++
                    }
                }
                if (depth == 0) i else null
            }
            else -> {
                var i = start
                while (i < s.length && s[i] != ',' && s[i] != '}' && s[i] != ']' && !s[i].isWhitespace()) i++
                i
            }
        }
    }
}
