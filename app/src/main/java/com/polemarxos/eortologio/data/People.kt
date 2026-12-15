package com.polemarxos.eortologio.data

import java.time.LocalDate
import java.time.MonthDay
import java.time.Period

data class Person(
    /** "c:<contact id>" or "m:<uuid>" */
    val key: String,
    val name: String,
    /** First name used for the name day. */
    val given: String,
    val phone: String? = null,
    val birthday: MonthDay? = null,
    val birthYear: Int? = null,
    val fromContacts: Boolean = false,
    /** A calendar name chosen by the user when the first name is ambiguous or unusual. */
    val nameDay: String? = null,
)

enum class EventKind { NAMEDAY, BIRTHDAY }

data class PersonEvent(val person: Person, val kind: EventKind, val date: LocalDate, val detail: String, val age: Int? = null)

object Events {
    fun nameDayNames(cal: Eortologio, p: Person): Set<String> =
        p.nameDay?.let { setOf(it) } ?: cal.index.canonicalFor(p.given.ifBlank { p.name })

    fun birthdayIn(p: Person, year: Int): LocalDate? {
        val b = p.birthday ?: return null
        return if (b.monthValue == 2 && b.dayOfMonth == 29 && !java.time.Year.isLeap(year.toLong()))
            LocalDate.of(year, 2, 28) else b.atYear(year)
    }

    /** Name days and birthdays of [people] on [date]. */
    fun on(cal: Eortologio, people: List<Person>, date: LocalDate): List<PersonEvent> {
        val out = ArrayList<PersonEvent>()
        val names = cal.namesOf(date).toSet()
        for (p in people) {
            val mine = nameDayNames(cal, p)
            if (mine.any { it in names }) {
                val saint = cal.day(date).saints.firstOrNull { s -> s.names.any { it in mine } }?.title.orEmpty()
                out += PersonEvent(p, EventKind.NAMEDAY, date, saint)
            }
            if (birthdayIn(p, date.year) == date) {
                val age = p.birthYear?.let { Period.between(LocalDate.of(it, p.birthday!!.monthValue, 1), date.withDayOfMonth(1)).years }
                out += PersonEvent(p, EventKind.BIRTHDAY, date, if (age != null && age > 0) "Κλείνει τα $age" else "Γενέθλια", age)
            }
        }
        return out.sortedWith(compareBy({ it.kind }, { Names.plain(it.person.name) }))
    }

    /** Everything from [from] for [days] days, in date order. */
    fun upcoming(cal: Eortologio, people: List<Person>, from: LocalDate, days: Int): List<PersonEvent> =
        (0 until days).flatMap { on(cal, people, from.plusDays(it.toLong())) }
}

object Wishes {
    val nameDay = listOf(
        "Χρόνια πολλά {όνομα}! Να είσαι πάντα καλά, με υγεία και χαρά, και ο άγιος να σε φυλάει!",
        "Χρόνια πολλά για τη γιορτή σου {όνομα}! Υγεία, αγάπη και κάθε καλό!",
        "Να χαίρεσαι το όνομά σου {όνομα}! Ό,τι επιθυμείς να γίνεται πραγματικότητα. Χρόνια πολλά!",
        "Χρόνια πολλά {όνομα}, με υγεία και χαμόγελα! Φιλιά!",
    )
    val birthday = listOf(
        "Χρόνια πολλά {όνομα}! Να τα εκατοστήσεις, με υγεία και χαρά!",
        "Χαρούμενα γενέθλια {όνομα}! Να έχεις μια υπέροχη χρονιά γεμάτη αγάπη!",
        "Να τα χιλιάσεις {όνομα}! Ό,τι ποθεί η ψυχή σου. Χρόνια πολλά!",
    )

    fun fill(template: String, name: String) = template.replace("{όνομα}", name).replace("{name}", name)

    /** Vocative of a Greek first name, for greetings ("Γιώργο", "Κώστα", "Νίκο"). */
    fun vocative(first: String): String {
        val n = first.trim().split(' ').first()
        if (n.length < 3) return n
        val p = Names.plain(n)
        return when {
            p.endsWith("οσ") -> {
                // Two syllables → -ο ("Γιώργο", "Νίκο", "Σταύρο"); longer → -ε ("Κωνσταντίνε", "Νικόλαε")
                val groups = Regex("[αεηιουω]+").findAll(p.replace(Regex("^γι"), "γ")).count()
                if (groups <= 2) n.dropLast(1) else n.dropLast(2) + "ε"
            }
            p.endsWith("ασ") || p.endsWith("ησ") || p.endsWith("ουσ") -> n.dropLast(1)
            else -> n
        }
    }
}
