package com.goreecloud.memos.data

import android.content.Context
import androidx.core.content.edit
import com.goreecloud.memos.core.Consent
import com.goreecloud.memos.core.Day
import com.goreecloud.memos.core.Feature
import com.goreecloud.memos.core.KEPT_DAYS
import com.goreecloud.memos.core.NumbersFile
import com.goreecloud.memos.core.Speed
import com.goreecloud.memos.core.Trouble
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Numbers(val consent: Consent = Consent(), val days: List<Day> = emptyList())

/**
 * The numbers live beside the memos, not among them, so no backup can carry them.
 * Nothing is counted before somebody turned it on. Numbers older than a year go away by themselves.
 */
class NumberStore(context: Context, name: String = "numbers", private val today: () -> LocalDate = LocalDate::now) {
    private val stored = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val numbers: StateFlow<Numbers> = state

    init { dropOld() }

    private fun read(): Numbers {
        val all = stored.all
        return Numbers(NumbersFile.consent(all[CONSENT] as? String), all.keys.mapNotNull { key -> key.takeIf { it.startsWith(DAY) }?.let { NumbersFile.dayOf(it.removePrefix(DAY)) } }.sorted().map { NumbersFile.day(it, all["$DAY$it"] as? String) })
    }

    @Synchronized private fun write(now: Boolean = false, change: (Day) -> Day) {
        if (!state.value.consent.on) return
        val day = today()
        val days = state.value.days
        if (days.none { it.day == day }) dropOld()
        val next = change(days.firstOrNull { it.day == day } ?: Day(day))
        stored.edit(commit = now) { putString("$DAY$day", NumbersFile.write(next)) }
        state.value = state.value.copy(days = state.value.days.filter { it.day != day } + next)
    }

    fun counted(used: Map<Feature, Long>) { if (used.values.any { it > 0 }) write { it.count(used) } }
    fun counted(one: Feature) = counted(mapOf(one to 1L))
    fun timed(speed: Speed, ms: Double) = write { it.time(speed, ms) }

    /** With [now], it is on the disk before this returns. The app may be about to end. */
    fun failed(trouble: Trouble, now: Boolean = false) = write(now) { it.fail(trouble) }

    @Synchronized fun turn(on: Boolean) {
        val (consent, days) = state.value
        val next = when {
            on -> Consent(true, consent.since?.takeIf { days.isNotEmpty() } ?: today())
            days.isEmpty() -> Consent()
            else -> Consent(false, consent.since ?: days.first().day, today())
        }
        keep(next)
    }

    @Synchronized fun delete() {
        val on = state.value.consent.on
        stored.edit { clear() }
        state.value = Numbers()
        if (on) keep(Consent(true, today()))
    }

    private fun keep(consent: Consent) {
        stored.edit { if (consent.since == null) remove(CONSENT) else putString(CONSENT, NumbersFile.write(consent)) }
        state.value = state.value.copy(consent = consent)
    }

    @Synchronized private fun dropOld() {
        val last = today().minusDays(KEPT_DAYS)
        val (consent, days) = state.value
        val old = days.filter { it.day <= last }
        if (old.isEmpty()) return
        stored.edit { for (one in old) remove("$DAY${one.day}") }
        state.value = Numbers(consent, days - old.toSet())
        if (!consent.on && state.value.days.isEmpty()) keep(Consent())
        else if (consent.since != null && consent.since <= last) keep(consent.copy(since = last.plusDays(1)))
    }

    /** Reads again what is on the disk. Only tests write there past this store. */
    @androidx.annotation.VisibleForTesting fun again() { state.value = read() }

    private companion object { const val CONSENT = "consent"; const val DAY = "day-" }
}
