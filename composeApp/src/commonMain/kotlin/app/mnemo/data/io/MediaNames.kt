package app.mnemo.data.io

import app.mnemo.platform.MediaFiles
import app.mnemo.platform.sha1

/**
 * Names for imported media in the one shared media folder. Anki files have names like
 * `paste-1.jpg` or `image.png` that many decks share, so writing them as they are replaced
 * the pictures of decks imported before. A file keeps its name when that name is free (or
 * holds the very same bytes); otherwise it gets a content suffix and the note fields that
 * point at it are rewritten.
 */
object MediaNames {
    /** The name to store [bytes] under, given they arrived as [name]. */
    fun storeName(
        name: String,
        bytes: ByteArray,
    ): String {
        val existing = MediaFiles.read(name) ?: return name
        if (existing.contentEquals(bytes)) return name
        val hash =
            sha1(bytes).take(5).joinToString("") { b ->
                (b.toInt() and 0xFF).toString(16).padStart(2, '0')
            }
        val dot = name.lastIndexOf('.')
        return if (dot > 0) "${name.substring(0, dot)}-$hash${name.substring(dot)}" else "$name-$hash"
    }

    /** Points every `src="…"` and `[sound:…]` reference in a field at the renamed file. */
    fun rewrite(
        field: String,
        renamed: Map<String, String>,
    ): String {
        if (renamed.isEmpty() || field.isEmpty()) return field
        var s = field
        for ((from, to) in renamed) {
            if (from !in s && from.htmlEscaped() !in s) continue
            for ((f, t) in listOf(from to to, from.htmlEscaped() to to.htmlEscaped()).distinct()) {
                s = s.replace("src=\"$f\"", "src=\"$t\"", ignoreCase = true)
                s = s.replace("src='$f'", "src='$t'", ignoreCase = true)
                s = s.replace("[sound:$f]", "[sound:$t]")
            }
        }
        return s
    }

    private fun String.htmlEscaped() = replace("&", "&amp;")
}
