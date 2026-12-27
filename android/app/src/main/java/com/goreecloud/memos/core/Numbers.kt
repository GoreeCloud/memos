package com.goreecloud.memos.core

import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.ln
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

// Analytics that never leave the phone: how often a feature was used on a day, how long three things took, and how often
// something failed. Only numbers are kept. No text, name, label, search word, memo id or time of day ever gets in here.
// The same rules as core/analytics.ts of the web app.

enum class Feature(val id: String) { Memos("memos"), Ticked("ticked"), Searches("searches"), Checklists("checklists"), Pinned("pinned"), Links("links"), Files("files") }
enum class Speed(val id: String) { Opening("opening"), Saving("saving"), Searching("searching") }
enum class Trouble(val id: String) { Saving("saving"), Opening("opening"), Files("files"), Other("other") }
enum class Period(val days: Int, val label: String, val words: String) { Week(7, "Week", "in the last 7 days"), Month(28, "4 weeks", "in the last 4 weeks"), Year(364, "Year", "in the last 52 weeks") }

const val KEPT_DAYS = 365L
private const val MOST = 1_000_000_000L
private const val LAST_STEP = 80
private val STEP = ln(1.15)

data class Consent(val on: Boolean = false, val since: LocalDate? = null, val until: LocalDate? = null)

/** Times are kept as how many fell into each step. A day stays small, and a typical time can still be found. */
data class Day(val day: LocalDate, val counts: Map<Feature, Long> = emptyMap(), val times: Map<Speed, Map<Int, Long>> = emptyMap(), val troubles: Map<Trouble, Long> = emptyMap()) {
    fun count(used: Map<Feature, Long>) = copy(counts = Feature.entries.associateWith { plus(counts[it], used[it] ?: 0) }.filterValues { it > 0 })

    /** A minute is a sleeping phone, not a slow app. */
    fun time(speed: Speed, ms: Double): Day {
        if (!ms.isFinite() || ms < 0 || ms > 60_000) return this
        val step = ceil(ln(maxOf(ms, 1.0)) / STEP).toInt().coerceIn(0, LAST_STEP)
        val old = times[speed].orEmpty()
        return copy(times = times + (speed to old + (step to plus(old[step], 1))))
    }

    fun fail(trouble: Trouble) = copy(troubles = troubles + (trouble to plus(troubles[trouble], 1)))
}

private fun plus(a: Long?, b: Long) = minOf(MOST, (a ?: 0) + b)

object NumbersFile {
    fun dayOf(text: String?): LocalDate? = text?.takeIf { it.length == 10 }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    private fun parse(source: String?) = source?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: JsonObject(emptyMap())
    private fun JsonElement?.text() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonElement?.whole() = (this as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull?.takeIf { it > 0 }?.coerceAtMost(MOST) ?: 0

    /** Anything but a clear, complete yes means no. */
    fun consent(source: String?): Consent {
        val row = parse(source)
        val since = dayOf(row["since"].text()) ?: return Consent()
        return Consent((row["on"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true, since, dayOf(row["until"].text()))
    }

    fun write(consent: Consent): String = JsonObject(
        buildMap {
            put("on", JsonPrimitive(consent.on))
            consent.since?.let { put("since", JsonPrimitive("$it")) }
            consent.until?.let { put("until", JsonPrimitive("$it")) }
        },
    ).toString()

    private fun <K> known(keys: List<K>, id: (K) -> String, value: JsonElement?): Map<K, Long> = (value as? JsonObject).orEmpty().let { row -> keys.associateWith { row[id(it)].whole() }.filterValues { it > 0 } }

    /** What is not known is dropped, also when something else wrote it. */
    fun day(day: LocalDate, source: String?): Day {
        val row = parse(source)
        val times = (row["times"] as? JsonObject).orEmpty()
        return Day(day, known(Feature.entries, { it.id }, row["counts"]), Speed.entries.associateWith { known((0..LAST_STEP).toList(), { "$it" }, times[it.id]) }.filterValues { it.isNotEmpty() }, known(Trouble.entries, { it.id }, row["problems"]))
    }

    fun write(day: Day): String {
        fun numbers(all: Map<String, Long>) = JsonObject(all.mapValues { JsonPrimitive(it.value) })
        return JsonObject(
            mapOf(
                "counts" to numbers(day.counts.mapKeys { it.key.id }), "times" to JsonObject(day.times.entries.associate { (speed, steps) -> speed.id to numbers(steps.mapKeys { "${it.key}" }) }),
                "problems" to numbers(day.troubles.mapKeys { it.key.id }),
            ),
        ).toString()
    }
}

/** What one change did, seen from the memo before and after it. Imported and restored memos are never given to this. */
fun usedIn(old: Memo?, memo: Memo): Map<Feature, Long> {
    if (old == null && memo.revision != 1L) return emptyMap()
    val ticked = old?.items.orEmpty().filter { it.done }.mapTo(HashSet()) { it.id }
    val linked = old?.let { referencesIn(it.body) }.orEmpty().toSet() + memo.id
    return mapOf(
        Feature.Memos to if (old == null) 1L else 0L,
        Feature.Checklists to if (memo.items.isNotEmpty() && old?.items.isNullOrEmpty()) 1L else 0L,
        Feature.Pinned to if (memo.pinned && old?.pinned != true) 1L else 0L,
        Feature.Ticked to memo.items.count { it.done && it.id !in ticked }.toLong(),
        Feature.Links to if (memo.body == old?.body) 0L else referencesIn(memo.body).count { it !in linked }.toLong(),
    ).filterValues { it > 0 }
}

data class Bar(val from: LocalDate, val to: LocalDate, val count: Long)
data class Summary(val from: LocalDate, val bars: List<Bar>, val counts: Map<Feature, Long>, val typical: Map<Speed, Double?>, val troubles: Map<Trouble, Long>)

fun summarize(days: List<Day>, period: Period, today: LocalDate): Summary {
    val from = today.minusDays(period.days - 1L)
    val size = if (period == Period.Year) 7 else 1
    val within = days.filter { it.day in from..today }
    val byDay = within.associateBy { it.day }
    val bars = List(period.days / size) { i ->
        val first = from.plusDays(i * size.toLong())
        Bar(first, first.plusDays(size - 1L), (0L until size).sumOf { byDay[first.plusDays(it)]?.counts?.get(Feature.Memos) ?: 0 })
    }
    return Summary(
        from, bars, Feature.entries.associateWith { one -> within.sumOf { it.counts[one] ?: 0 } }, Speed.entries.associateWith { speed -> middle(within.mapNotNull { it.times[speed] }) },
        Trouble.entries.associateWith { one -> within.sumOf { it.troubles[one] ?: 0 } }.filterValues { it > 0 },
    )
}

/** Half were quicker, half were slower. */
private fun middle(all: List<Map<Int, Long>>): Double? {
    val totals = LongArray(LAST_STEP + 1)
    for (times in all) for ((step, count) in times) totals[step] += count
    val total = totals.sum()
    if (total == 0L) return null
    var seen = 0L
    for (step in totals.indices) { seen += totals[step]; if (seen * 2 >= total) return exp((step - .5) * STEP) }
    return null
}

private val table: List<Pair<String, (Day) -> Double?>> = listOf(
    "Memos written" to Feature.Memos, "Items ticked off" to Feature.Ticked, "Searches" to Feature.Searches, "Checklists made" to Feature.Checklists, "Memos pinned" to Feature.Pinned, "Links added" to Feature.Links, "Exports and backups" to Feature.Files,
).map { (name, one) -> name to { day: Day -> (day.counts[one] ?: 0).toDouble() } } + listOf("Typical opening in ms" to Speed.Opening, "Typical saving in ms" to Speed.Saving, "Typical searching in ms" to Speed.Searching)
    .map { (name, one) -> name to { day: Day -> middle(listOfNotNull(day.times[one])) } } + listOf("Problems while saving" to Trouble.Saving, "Problems while opening" to Trouble.Opening, "Problems with files" to Trouble.Files, "Other problems" to Trouble.Other)
    .map { (name, one) -> name to { day: Day -> (day.troubles[one] ?: 0).toDouble() } }

/** A plain table that every spreadsheet opens. It holds days and numbers, nothing else. */
fun toTable(days: List<Day>): String =
    (listOf(listOf("Day") + table.map { it.first }) + days.sortedBy { it.day }.map { day -> listOf("${day.day}") + table.map { (_, read) -> read(day)?.let { "${Math.round(it)}" }.orEmpty() } }).joinToString("") { it.joinToString(",") + "\r\n" }
