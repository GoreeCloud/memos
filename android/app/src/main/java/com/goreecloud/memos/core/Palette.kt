package com.goreecloud.memos.core

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// The same rules as core/palette.ts of the web app. Both answer color-examples.json, so they cannot drift apart.

/** What a color looks like: the paper of a memo and a stronger shade for labels, in light and dark. */
data class Shades(val paper: Int, val label: Int, val paperDark: Int, val labelDark: Int)

fun solid(rgb: Int) = rgb or (0xFF shl 24)
private val plain = Shades(solid(0xFFFFFF), solid(0xDEDACB), solid(0x22211A), solid(0x4A4739))
private val lightWords = listOf(0x23200F, 0x5D5847, 0x7D5700)
private val darkWords = listOf(0xF5F2E8, 0xC1BBA8, 0xFFCF4D)

private fun channels(rgb: Int) = listOf(rgb shr 16 and 255, rgb shr 8 and 255, rgb and 255)
private fun join(values: List<Double>) = values.fold(0) { all, value -> (all shl 8) or floor(value.coerceIn(0.0, 255.0) + .5).toInt() }
private fun linear(c: Double) = if (c <= .04045) c / 12.92 else ((c + .055) / 1.055).pow(2.4)
private fun curved(c: Double) = if (c <= .0031308) c * 12.92 else 1.055 * c.pow(1 / 2.4) - .055
private fun cube(c: Double) = c * c * c

// OKLab, Björn Ottosson, public domain: equal steps look equal to people.
private class Lab(val l: Double, val a: Double, val b: Double)

private fun lab(rgb: Int): Lab {
    val (r, g, b) = channels(rgb).map { linear(it / 255.0) }
    val l = cbrt(.4122214708 * r + .5363325363 * g + .0514459929 * b)
    val m = cbrt(.2119034982 * r + .6806995451 * g + .1073969566 * b)
    val s = cbrt(.0883024619 * r + .2817188376 * g + .6299787005 * b)
    return Lab(.2104542553 * l + .793617785 * m - .0040720468 * s, 1.9779984951 * l - 2.428592205 * m + .4505937099 * s, .0259040371 * l + .7827717662 * m - .808675766 * s)
}

private fun fromLch(lightness: Double, chroma: Double, hue: Double): Int {
    var c = chroma
    while (true) {
        val at = max(c, 0.0)
        val a = at * cos(hue)
        val b = at * sin(hue)
        val l = cube(lightness + .3963377774 * a + .2158037573 * b)
        val m = cube(lightness - .1055613458 * a - .0638541728 * b)
        val s = cube(lightness - .0894841775 * a - 1.291485548 * b)
        val rgb = listOf(4.0767416621 * l - 3.3077115913 * m + .2309699292 * s, -1.2684380046 * l + 2.6097574011 * m - .3413193965 * s, -.0041960863 * l - .7034186147 * m + 1.707614701 * s)
        if (c <= 0 || rgb.all { it in -.0005..1.0005 }) return join(rgb.map { 255 * curved(it.coerceIn(0.0, 1.0)) })
        c -= .002
    }
}

private fun luminance(rgb: Int): Double { val (r, g, b) = channels(rgb).map { linear(it / 255.0) }; return .2126 * r + .7152 * g + .0722 * b }
private fun contrast(a: Int, b: Int): Double { val x = luminance(a); val y = luminance(b); return (max(x, y) + .05) / (min(x, y) + .05) }

/** The lightness gives way until words can be read, so any color works. */
fun shade(source: Int): Shades {
    val from = lab(source)
    val chroma = hypot(from.a, from.b)
    val hue = atan2(from.b, from.a)
    val lift = (from.l - .74) * .22
    // Yellow turns green when it gets dark, so it leans a little towards orange there.
    val warm = hue - .17 * max(0.0, 1 - abs(hue * 180 / PI - 104) / 30)
    fun make(start: Double, c: Double, words: List<Int>, step: Double, angle: Double): Int {
        var at = start
        repeat(60) {
            val out = fromLch(at, c, angle)
            if (words.all { contrast(it, out) >= 4.5 }) return solid(out)
            at += step
        }
        return if (step > 0) plain.paper else plain.paperDark
    }
    return Shades(
        paper = make(min(.95, .912 + lift), min(max(chroma * .5, min(chroma, .024)), .066), lightWords, .004, hue),
        label = make(.82 + lift, min(chroma * .95, .125), lightWords.take(1), .004, hue),
        paperDark = make(.345 + lift * .6, min(chroma * .62, .072), darkWords, -.004, warm),
        labelDark = make(.5 + lift * .5, min(chroma * 1.05, .125), darkWords.take(1), -.004, warm),
    )
}

private val made = ConcurrentHashMap<Int, Shades>()

/** The shades of any color, also of one that somebody made. What this version does not know is plain. */
val Paper.shades: Shades
    get() {
        val source = shown.source ?: return plain
        if (made.size > 500) made.clear()
        return made.getOrPut(source) { shade(source) }
    }

/** The color of the list that comes closest, for places that can only show those. */
fun Paper.nearest(): Paper {
    if (!shown.isOwn) return shown
    val wanted = lab(shown.source!!)
    return Paper.entries.filter { it.source != null }.minBy { paper -> lab(paper.source!!).let { hypot(hypot(it.l - wanted.l, it.a - wanted.a), it.b - wanted.b) } }
}

private val usual = listOf(Paper.Neutral, Paper.Coral, Paper.Sky, Paper.Lavender, Paper.Green)
const val MAX_RECENT = 8

/** The first circles in a menu: the color of the memo, then what was used last. */
fun nearby(value: Paper?, recent: List<Paper>, most: Int = 5) = (listOfNotNull(value?.now) + recent.map { it.now } + usual).distinct().take(most)
fun remember(color: Paper, recent: List<Paper>) = (listOf(color.now) + recent.map { it.now }).distinct().take(MAX_RECENT)

// What a person can type or drag.

/** Hue in degrees, strength and brightness from 0 to 1. */
data class Hsv(val h: Double, val s: Double, val v: Double)

fun toHsv(rgb: Int): Hsv {
    val (r, g, b) = channels(rgb).map { it / 255.0 }
    val v = max(r, max(g, b))
    val d = v - min(r, min(g, b))
    val h = if (d == 0.0) 0.0 else if (v == r) ((g - b) / d + 6) % 6 else if (v == g) (b - r) / d + 2 else (r - g) / d + 4
    return Hsv(h * 60, if (v > 0) d / v else 0.0, v)
}

fun fromHsv(color: Hsv): Int {
    fun part(n: Int): Double { val k = (n + color.h / 60) % 6; return 255 * (color.v - color.v * color.s * max(0.0, minOf(k, 4 - k, 1.0))) }
    return join(listOf(part(5), part(3), part(1)))
}

fun hex(rgb: Int) = "#%06x".format(Locale.ROOT, rgb and 0xFFFFFF)

enum class Way(val hint: String) { HEX("Write it like #3E8FB0"), RGB("Write it like 62, 143, 176"), HSL("Write it like 197, 48%, 47%") }

fun written(rgb: Int, way: Way): String = when (way) {
    Way.HEX -> hex(rgb).uppercase(Locale.ROOT)
    Way.RGB -> channels(rgb).joinToString(", ")
    Way.HSL -> {
        fun near(value: Double) = floor(value + .5).toInt()
        val (h, s, v) = toHsv(rgb)
        val l = v * (1 - s / 2)
        val t = if (l == 0.0 || l == 1.0) 0.0 else (v - l) / min(l, 1 - l)
        "${near(h) % 360}, ${near(t * 100)}%, ${near(l * 100)}%"
    }
}

private val hexes = Regex("""\s*#?([0-9a-fA-F]{6}|[0-9a-fA-F]{3})\s*""")
private val numbers = Regex("""\s*(?:rgb|hsl)?\(?\s*(\d{1,3})(?:°|deg)?[\s,]+(\d{1,3})%?[\s,]+(\d{1,3})%?\s*\)?\s*""", RegexOption.IGNORE_CASE)

/** Null while it is not a color yet. */
fun readColor(text: String, way: Way): Int? {
    if (way == Way.HEX) {
        val found = hexes.matchEntire(text)?.groupValues?.get(1) ?: return null
        return (if (found.length == 3) found.map { "$it$it" }.joinToString("") else found).toInt(16)
    }
    val (a, b, c) = numbers.matchEntire(text)?.groupValues?.drop(1)?.map { it.toInt() } ?: return null
    if (way == Way.RGB) return if (max(a, max(b, c)) > 255) null else (a shl 16) or (b shl 8) or c
    if (a > 360 || b > 100 || c > 100) return null
    val l = c / 100.0
    val v = l + b / 100.0 * min(l, 1 - l)
    return fromHsv(Hsv(a % 360.0, if (v > 0) 2 * (1 - l / v) else 0.0, v))
}
