package com.polemarxos.eortologio.data

import java.text.Normalizer

/** Greek name matching: accents, final sigma, case, and Latin spellings (Giorgos, Yiannis, Christina…). */
object Names {
    private val marks = Regex("\\p{Mn}+")

    /** Lower case, no accents or dialytika, ς → σ. */
    fun plain(s: String): String =
        marks.replace(Normalizer.normalize(s.trim().lowercase(), Normalizer.Form.NFD), "").replace('ς', 'σ')

    private val greekPairs = listOf(
        "ου" to "u", "ευ" to "ev", "αυ" to "av", "αι" to "e", "ει" to "i", "οι" to "i", "υι" to "i",
        "μπ" to "b", "ντ" to "d", "γκ" to "g", "γγ" to "ng", "τζ" to "tz", "τσ" to "ts",
    )
    private val greekSingle = mapOf(
        'α' to "a", 'β' to "v", 'γ' to "g", 'δ' to "d", 'ε' to "e", 'ζ' to "z", 'η' to "i", 'θ' to "th",
        'ι' to "i", 'κ' to "k", 'λ' to "l", 'μ' to "m", 'ν' to "n", 'ξ' to "x", 'ο' to "o", 'π' to "p",
        'ρ' to "r", 'σ' to "s", 'τ' to "t", 'υ' to "i", 'φ' to "f", 'χ' to "ch", 'ψ' to "ps", 'ω' to "o",
    )

    private val latinPairs = listOf(
        "ph" to "f", "kh" to "ch", "ks" to "x", "ou" to "u", "oo" to "u", "ee" to "i", "y" to "i", "w" to "o",
        "eu" to "ev", "au" to "av", "ai" to "e", "ei" to "i", "oi" to "i", "mp" to "b", "nt" to "d", "gk" to "g",
        "ck" to "k",
    )

    /** A rough sound key shared by Greek and Latin spellings, used to compare names written either way. */
    fun sound(s: String): String {
        var t = plain(s)
        val greek = t.any { it in 'α'..'ω' }
        if (greek) {
            for ((a, b) in greekPairs) t = t.replace(a, b)
            t = t.map { greekSingle[it] ?: if (it.isLetter()) it.toString() else "" }.joinToString("")
        } else {
            t = t.filter { it.isLetter() }
            if (t.startsWith("y") && t.length > 1 && t[1] in "aeiou") t = "g" + t.substring(1)
            for ((a, b) in latinPairs) t = t.replace(a, b)
        }
        // Double letters and leftover h's: Giannis = Gianis, Thodoris = Todoris
        val sb = StringBuilder()
        for (ch in t) if (sb.isEmpty() || sb.last() != ch) sb.append(ch)
        return sb.toString().replace("h", "")
    }
}

/** Canonical names (from the calendar) with their everyday forms. */
class NameIndex(canonical: Collection<String>, variants: Map<String, List<String>>) {
    /** canonical → its everyday forms */
    val forms: Map<String, List<String>>
    private val byPlain = HashMap<String, MutableSet<String>>()
    private val bySound = HashMap<String, MutableSet<String>>()
    val all: List<String>

    init {
        val f = LinkedHashMap<String, List<String>>()
        for (c in canonical) f[c] = variants[c].orEmpty().filter { it != c }
        for ((c, v) in variants) if (c !in f) f[c] = v.filter { it != c }
        forms = f
        all = f.keys.sortedWith(compareBy { Names.plain(it) })
        for ((c, v) in f) for (n in listOf(c) + v) {
            byPlain.getOrPut(Names.plain(n)) { mutableSetOf() }.add(c)
            bySound.getOrPut(Names.sound(n)) { mutableSetOf() }.add(c)
        }
    }

    /** Canonical names a first name (Greek or Latin letters, any form) belongs to. */
    fun canonicalFor(firstName: String): Set<String> {
        val word = firstName.trim().split(Regex("[\\s\\-]+")).firstOrNull().orEmpty()
        if (word.length < 2) return emptySet()
        byPlain[Names.plain(word)]?.let { return it }
        return bySound[Names.sound(word)].orEmpty()
    }

    /** Search by the start of any form of the name. Exact matches first. */
    fun search(query: String): List<String> {
        val q = Names.plain(query)
        if (q.isEmpty()) return emptyList()
        val qs = Names.sound(query)
        val exact = LinkedHashSet<String>()
        val starts = LinkedHashSet<String>()
        for ((c, v) in forms) for (n in listOf(c) + v) {
            val p = Names.plain(n)
            if (p == q || Names.sound(n) == qs) exact += c
            else if (p.startsWith(q) || (qs.length >= 3 && Names.sound(n).startsWith(qs))) starts += c
        }
        return (exact + starts.sortedBy { Names.plain(it) }).toList()
    }
}
