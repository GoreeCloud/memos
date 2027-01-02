package com.goreecloud.memos.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.goreecloud.memos.Go
import com.goreecloud.memos.MemosApp
import com.goreecloud.memos.R
import com.goreecloud.memos.core.Block
import com.goreecloud.memos.core.Inline
import com.goreecloud.memos.core.Memo
import com.goreecloud.memos.core.NOT_AVAILABLE
import com.goreecloud.memos.core.Paper
import com.goreecloud.memos.core.Status
import com.goreecloud.memos.core.boardOrder
import com.goreecloud.memos.core.nearest
import com.goreecloud.memos.core.orderItems
import com.goreecloud.memos.core.parseMarkdown
import com.goreecloud.memos.core.plainNames
import com.goreecloud.memos.core.shades
import com.goreecloud.memos.count
import com.goreecloud.memos.data.Shown
import kotlin.math.roundToInt

/** What the widgets need to know. [memos] is null when they could not be read. */
class Known(val memos: List<Memo>?, val tickedLast: Boolean = true) {
    private val names = memos.orEmpty().filter { it.status != Status.Trashed }.associate { it.id to it.name }
    val titleOf: (String) -> String? = names::get
}

/**
 * Draws the three widgets. The home screen shows them, so they are made of plain layouts, and light and dark come from the phone.
 * Call [draw] in the lane of the app.
 */
object Widgets {
    fun draw(app: MemosApp) {
        val manager = AppWidgetManager.getInstance(app) ?: return
        val lists = manager.getAppWidgetIds(ComponentName(app, ListWidget::class.java))
        val boards = manager.getAppWidgetIds(ComponentName(app, BoardWidget::class.java))
        // The one for writing never shows a memo, so it has nothing to follow.
        if (lists.isEmpty() && boards.isEmpty()) return
        val known = read(app)
        for (id in lists) show(app, manager, id) { list(app, id, app.widgetChoices.list(id), known, it) }
        for (id in boards) show(app, manager, id) { board(app, id, app.widgetChoices.board(id), known, it) }
    }

    fun draw(app: MemosApp, manager: AppWidgetManager, provider: Class<*>, ids: IntArray) {
        val known = if (provider == WriteWidget::class.java) Known(emptyList()) else read(app)
        for (id in ids) show(app, manager, id) {
            when (provider) {
                ListWidget::class.java -> list(app, id, app.widgetChoices.list(id), known, it)
                BoardWidget::class.java -> board(app, id, app.widgetChoices.board(id), known, it)
                else -> write(app, it)
            }
        }
    }

    private fun read(app: MemosApp) = Known(try { app.store.all().sortedWith(boardOrder) } catch (_: Exception) { null }, app.choices.choices.value.tickedLast)

    /** The same widget for every size it can have, for example with the phone on its side. */
    private fun show(app: MemosApp, manager: AppWidgetManager, id: Int, view: (SizeF) -> RemoteViews) {
        val options: Bundle = manager.getAppWidgetOptions(id)
        fun one(name: String, or: Int) = options.getInt(name).takeIf { it > 0 } ?: or
        val views = if (Build.VERSION.SDK_INT >= 31) {
            val sizes = (if (Build.VERSION.SDK_INT >= 33) options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java) else @Suppress("DEPRECATION") options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES))?.filter { it.width > 0 && it.height > 0 }?.distinct()?.take(8)
            if (sizes.isNullOrEmpty()) null else RemoteViews(sizes.associateWith(view))
        } else null
        manager.updateAppWidget(
            id,
            views ?: run {
                val own = manager.getAppWidgetInfo(id)
                val density = app.resources.displayMetrics.density
                val width = ((own?.minWidth ?: 0) / density).roundToInt().coerceAtLeast(40)
                val height = ((own?.minHeight ?: 0) / density).roundToInt().coerceAtLeast(40)
                val narrow = one(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width)
                val low = one(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
                val upright = SizeF(narrow.toFloat(), one(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, low).toFloat())
                val onItsSide = SizeF(one(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, narrow).toFloat(), low.toFloat())
                if (upright == onItsSide) view(upright) else RemoteViews(view(onItsSide), view(upright))
            },
        )
    }

    // Quick capture

    fun write(context: Context, size: SizeF): RemoteViews {
        val go = open(context, Go.sheet(context, false))
        if (size.width < 150) return RemoteViews(context.packageName, R.layout.widget_write_small).apply { setOnClickPendingIntent(R.id.write, go) }
        return RemoteViews(context.packageName, R.layout.widget_write).apply {
            // A pill, also where the home screen gives it more height.
            val spare = context.px(((size.height - 72) / 2).coerceAtLeast(0f)).toInt()
            setViewPadding(R.id.root, 0, spare, 0, spare)
            setTextViewText(R.id.words, context.getString(if (size.width < 250) R.string.write else R.string.write_a_memo))
            setOnClickPendingIntent(R.id.write, go)
            setOnClickPendingIntent(R.id.list, open(context, Go.sheet(context, true)))
        }
    }

    // Checklist

    fun list(context: Context, widget: Int, chosen: String?, known: Known, size: SizeF): RemoteViews {
        val choose = open(context, choose(context, widget, ListWidget::class.java))
        if (known.memos == null) return problem(context, size)
        if (chosen == null) return moment(context, size, R.drawable.art_private, "Private until you choose", null, "Choose a list", choose)
        val memo = known.memos.firstOrNull { it.id == chosen }
        if (memo == null || memo.status == Status.Trashed) return moment(context, size, R.drawable.art_gone, if (memo == null) "This list was deleted" else "This list is in the trash", null, "Choose another", choose)
        val look = open(context, Go.app(context, Go.MEMO, memo.id))
        if (memo.items.isEmpty()) return moment(context, size, R.drawable.art_gone, "${memo.name} has no items", null, "Open it", look, memo.color)
        val left = memo.items.size - memo.done
        if (size.width < 150 || size.height < 130) return count(context, memo.name, if (left == 0) "✓" else "$left", if (left == 0) "done" else "left", memo.color, look)
        if (left == 0) return moment(context, size, R.drawable.art_done, "All done", "${memo.items.size} of ${memo.items.size}", "Start again", act(context, WidgetActions.AGAIN, memo.id), memo.color)

        val views = RemoteViews(context.packageName, R.layout.widget_list)
        views.paint(R.id.root, memo.color, ::widgetPaper)
        views.setOnClickPendingIntent(R.id.root, look)
        views.setTextViewText(R.id.title, memo.name)
        views.setOnClickPendingIntent(R.id.add, open(context, Go.app(context, Go.ADD, memo.id)))
        views.setProgressBar(R.id.progress, memo.items.size, memo.done, false)
        views.setContentDescription(R.id.root, "${memo.name}, ${memo.done} of ${memo.items.size} done")
        val row = maxOf(40f, context.dp(context.high("Ag", 16f, 1000, 1)))
        val room = size.height - 17 - 36 - 22 - 12
        val fits = (room / row).toInt().coerceAtLeast(1)
        val items = orderItems(memo.items, known.tickedLast)
        // A last line says how many there are below. It takes the place of one item.
        val more = context.dp(context.high("Ag", 13.5f, 1000, 1)) + 4
        val most = if (items.size <= fits) items.size else ((room - more) / row).toInt().coerceAtLeast(1)
        views.removeAllViews(R.id.rows)
        for (item in items.take(most)) {
            val words = plainNames(item.text, known.titleOf)
            views.addView(R.id.rows, RemoteViews(context.packageName, if (item.done) R.layout.widget_row_done else R.layout.widget_row).apply {
                setTextViewText(R.id.words, if (item.done) SpannableString(words.take(120)).apply { setSpan(StrikethroughSpan(), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) } else words.take(120))
                setContentDescription(R.id.row, if (item.done) "$words, done. Tap to take the tick away." else "$words. Tap to tick it.")
                setOnClickPendingIntent(R.id.row, act(context, WidgetActions.TICK, memo.id, item.id, !item.done))
            })
        }
        if (items.size > most) {
            views.setViewVisibility(R.id.more, View.VISIBLE)
            views.setTextViewText(R.id.more, "${items.size - most} more in Memos")
        }
        return views
    }

    // Board

    fun board(context: Context, widget: Int, shown: Shown?, known: Known, size: SizeF): RemoteViews {
        val choose = open(context, choose(context, widget, BoardWidget::class.java))
        if (known.memos == null) return problem(context, size)
        if (shown == null) return moment(context, size, R.drawable.art_private, "Private until you choose", null, "Choose memos", choose)
        val memos = choice(shown, known.memos)
        val title = nameOf(shown)
        if (memos.isEmpty()) return moment(context, size, R.drawable.art_gone, when (shown) { Shown.Pinned -> "Nothing is pinned"; Shown.All -> "Your board is empty"; is Shown.Label -> "No memos in ${shown.name}" }, null, "Choose memos", choose)
        val home = open(context, Go.app(context, Intent.ACTION_MAIN))
        if (size.width < 150 || size.height < 130) return count(context, title, "${memos.size}", if (memos.size == 1) "memo" else "memos", Paper.Neutral, home)

        val views = RemoteViews(context.packageName, R.layout.widget_board)
        views.setTextViewText(R.id.title, title)
        views.setOnClickPendingIntent(R.id.root, home)
        views.setOnClickPendingIntent(R.id.write, open(context, Go.sheet(context, false)))
        val columns = if (size.width < 230) 1 else if (size.width < 480) 2 else 3
        val ids = listOf(R.id.column0, R.id.column1, R.id.column2)
        val width = (size.width - 24 - 8 * (columns - 1)) / columns
        val room = size.height - 14 - 36 - 12 - 12
        val used = FloatArray(columns)
        for (i in 0 until columns) { views.removeAllViews(ids[i]); views.setViewVisibility(ids[i], View.VISIBLE) }
        var placed = 0
        for (memo in memos.take(24)) {
            val tile = Tile(context, memo, known, width)
            val at = used.indices.minBy { used[it] }
            // The first one always shows, even if its end is cut off.
            if (placed > 0 && used[at] + tile.height > room) break
            views.addView(ids[at], tile.views())
            used[at] += tile.height + 8
            placed++
        }
        val left = memos.size - placed
        if (left > 0) {
            val at = used.indices.minBy { used[it] }
            if (used[at] + 4 + context.dp(context.high("Ag", 13.5f, 1000, 1)) <= room) views.addView(ids[at], RemoteViews(context.packageName, R.layout.widget_more).apply { setTextViewText(R.id.more, "$left more in Memos") })
            else { views.setViewVisibility(R.id.more, View.VISIBLE); views.setTextViewText(R.id.more, "$left more") }
        }
        return views
    }

    fun choice(shown: Shown, memos: List<Memo>) = memos.filter { it.status == Status.Active && when (shown) { Shown.Pinned -> it.pinned; Shown.All -> true; is Shown.Label -> shown.name in it.labels } }
    fun nameOf(shown: Shown) = when (shown) { Shown.Pinned -> "Pinned"; Shown.All -> "Memos"; is Shown.Label -> shown.name }

    /** One memo on the board. It is measured first, because a widget cannot say afterwards how high it became. */
    private class Tile(val context: Context, val memo: Memo, val known: Known, width: Float) {
        private val inside = context.px(width - 26).toInt()
        private val todo = memo.items.filter { !it.done }
        private val rows = todo.take(if (todo.size <= 4) 4 else 3)
        private val thought = memo.isShortThought
        private val words = if (memo.body.isBlank()) "" else styled(memo.body, known.titleOf)
        private val note = when {
            memo.items.isEmpty() -> null
            todo.isEmpty() -> "All ${memo.items.size} done"
            todo.size > rows.size -> "and ${todo.size - rows.size} more"
            memo.done > 0 -> "and ${memo.done} done"
            else -> null
        }
        private val row = maxOf(26f, context.dp(context.high("Ag", 14f, 1000, 1)))
        val height = 24 + context.dp(
            (if (memo.title.isEmpty()) 0 else context.high(memo.title, 15.5f, inside - context.px(18f).toInt(), 2, medium = true)) +
                when { words.isEmpty() -> 0; thought -> context.high(words, 16.5f, inside - context.px(14f).toInt(), 4, medium = true); else -> context.high(words, 14f, inside, 5, apart = 1.12f) + context.px(3f).toInt() } +
                (if (note == null) 0 else context.high(note, 12.5f, inside, 1) + context.px(3f).toInt()),
        ) + rows.size * row

        fun views() = RemoteViews(context.packageName, R.layout.widget_tile).apply {
            fun text(id: Int, value: CharSequence) { setViewVisibility(id, View.VISIBLE); setTextViewText(id, value) }
            paint(R.id.tile, memo.color, ::tilePaper)
            setOnClickPendingIntent(R.id.tile, open(context, Go.app(context, Go.MEMO, memo.id)))
            setContentDescription(R.id.tile, if (memo.items.isEmpty()) memo.name else "${memo.name}, ${memo.done} of ${memo.items.size} done")
            setViewVisibility(R.id.pin, if (memo.pinned) View.VISIBLE else View.GONE)
            if (memo.title.isNotEmpty()) text(R.id.title, memo.title)
            if (words.isNotEmpty()) text(if (thought) R.id.thought else R.id.words, words)
            removeAllViews(R.id.rows)
            for (item in rows) addView(R.id.rows, RemoteViews(context.packageName, R.layout.widget_tile_row).apply {
                val name = plainNames(item.text, known.titleOf)
                setTextViewText(R.id.words, name.take(90))
                setContentDescription(R.id.row, "$name. Tap to tick it.")
                setOnClickPendingIntent(R.id.row, act(context, WidgetActions.TICK, memo.id, item.id, true))
            })
            if (note != null) text(R.id.more, note)
        }
    }

    // Moments without a memo

    private fun count(context: Context, title: String, number: String, words: String, paper: Paper, go: PendingIntent) = RemoteViews(context.packageName, R.layout.widget_count).apply {
        paint(R.id.root, paper, ::widgetPaper)
        setTextViewText(R.id.title, title); setTextViewText(R.id.number, number); setTextViewText(R.id.words, words)
        setContentDescription(R.id.root, if (number == "✓") "$title, all done" else "$title, $number $words")
        setOnClickPendingIntent(R.id.root, go)
    }

    private fun problem(context: Context, size: SizeF) = moment(context, size, R.drawable.art_problem, "Could not open your memos", "Nothing was lost.", "Try again", act(context, WidgetActions.DRAW, "all"))

    /** Small sizes leave out the picture first, then the second line. The whole widget takes the tap, so nothing is lost without the button. */
    private fun moment(context: Context, size: SizeF, art: Int, title: String, words: String?, button: String, go: PendingIntent, paper: Paper? = null) = RemoteViews(context.packageName, R.layout.widget_moment).apply {
        fun part(id: Int, there: Boolean) = setViewVisibility(id, if (there) View.VISIBLE else View.GONE)
        val tiny = size.width < 150 || size.height < 100
        paint(R.id.root, paper, ::widgetPaper)
        setImageViewResource(R.id.art, art); part(R.id.art, size.height >= 190)
        setTextViewText(R.id.title, title); setTextViewTextSize(R.id.title, TypedValue.COMPLEX_UNIT_SP, if (tiny) 14f else if (size.width < 220) 16f else 18f)
        setTextViewText(R.id.words, words.orEmpty()); part(R.id.words, words != null && size.height >= 140)
        setTextViewText(R.id.button, button); part(R.id.button, !tiny)
        setContentDescription(R.id.root, listOfNotNull(title, words, button).joinToString(". "))
        setOnClickPendingIntent(R.id.root, go); setOnClickPendingIntent(R.id.button, go)
    }

    // Taps. None of them can be changed by another app.

    private fun open(context: Context, intent: Intent) = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun act(context: Context, action: String, memo: String, item: String? = null, done: Boolean = false) = PendingIntent.getBroadcast(
        context, 0, Intent(context, WidgetActions::class.java).setAction(action).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            .setData(Uri.Builder().scheme("memos").authority("widget").appendPath(memo).apply { if (item != null) appendPath(item).appendPath(if (done) "done" else "open") }.build()),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    fun choose(context: Context, widget: Int, provider: Class<*>): Intent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE, Uri.parse("memos://choose/$widget"), context, ChooseActivity::class.java)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, ComponentName(context, provider)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Gives a view the color of a memo. The home screen paints it again when it gets dark, so both shades go along. */
    private fun RemoteViews.paint(id: Int, paper: Paper?, picture: (Paper) -> Int) {
        // Before Android 12 the home screen can only show pictures, so a color of your own becomes the closest one.
        val own = if (Build.VERSION.SDK_INT >= 31) paper?.takeIf { it.shown.isOwn }?.shades else null
        setInt(id, "setBackgroundResource", if (paper == null) R.drawable.widget_canvas else if (own != null) picture(Paper.Neutral) else picture(paper.nearest()))
        // A view that is used again keeps its old tint until it gets another one.
        if (Build.VERSION.SDK_INT >= 31) setColorStateList(id, "setBackgroundTintList", own?.let { ColorStateList.valueOf(it.paper) }, own?.let { ColorStateList.valueOf(it.paperDark) })
    }
    private fun widgetPaper(paper: Paper) = when (paper) {
        Paper.Red -> R.drawable.widget_red; Paper.Coral -> R.drawable.widget_coral; Paper.Orange -> R.drawable.widget_orange; Paper.Amber -> R.drawable.widget_amber
        Paper.Yellow -> R.drawable.widget_yellow; Paper.Lime -> R.drawable.widget_lime; Paper.Green -> R.drawable.widget_green; Paper.Emerald -> R.drawable.widget_emerald
        Paper.Teal -> R.drawable.widget_teal; Paper.Cyan -> R.drawable.widget_cyan; Paper.Sky -> R.drawable.widget_sky; Paper.Blue -> R.drawable.widget_blue
        Paper.Indigo -> R.drawable.widget_indigo; Paper.Purple -> R.drawable.widget_purple; Paper.Lavender -> R.drawable.widget_lavender; Paper.Pink -> R.drawable.widget_pink
        Paper.Rose -> R.drawable.widget_rose; Paper.Sand -> R.drawable.widget_sand; Paper.Slate -> R.drawable.widget_slate; Paper.Gray -> R.drawable.widget_gray
        else -> R.drawable.widget_neutral
    }
    private fun tilePaper(paper: Paper) = when (paper) {
        Paper.Red -> R.drawable.tile_red; Paper.Coral -> R.drawable.tile_coral; Paper.Orange -> R.drawable.tile_orange; Paper.Amber -> R.drawable.tile_amber
        Paper.Yellow -> R.drawable.tile_yellow; Paper.Lime -> R.drawable.tile_lime; Paper.Green -> R.drawable.tile_green; Paper.Emerald -> R.drawable.tile_emerald
        Paper.Teal -> R.drawable.tile_teal; Paper.Cyan -> R.drawable.tile_cyan; Paper.Sky -> R.drawable.tile_sky; Paper.Blue -> R.drawable.tile_blue
        Paper.Indigo -> R.drawable.tile_indigo; Paper.Purple -> R.drawable.tile_purple; Paper.Lavender -> R.drawable.tile_lavender; Paper.Pink -> R.drawable.tile_pink
        Paper.Rose -> R.drawable.tile_rose; Paper.Sand -> R.drawable.tile_sand; Paper.Slate -> R.drawable.tile_slate; Paper.Gray -> R.drawable.tile_gray
        else -> R.drawable.tile_neutral
    }

    // Measuring

    private fun Context.px(dp: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)
    private fun Context.dp(px: Int) = px / resources.displayMetrics.density

    /** How many pixels a text takes. */
    private fun Context.high(text: CharSequence, size: Float, width: Int, lines: Int, medium: Boolean = false, apart: Float = 1f): Int {
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, resources.displayMetrics)
            if (medium) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL).let { if (Build.VERSION.SDK_INT >= 28) Typeface.create(it, 600, false) else it }
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1)).setMaxLines(lines).setLineSpacing(0f, apart).setEllipsize(TextUtils.TruncateAt.END).setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY).build().height
    }

    /** The beginning of a memo as it reads, with bold and italic words. */
    fun styled(source: String, titleOf: (String) -> String?): CharSequence {
        val text = SpannableStringBuilder()
        fun span(style: Any, add: () -> Unit) { val from = text.length; add(); if (text.length > from) text.setSpan(style, from, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        fun add(parts: List<Inline>) {
            for (part in parts) when (part) {
                is Inline.Text -> text.append(part.text)
                is Inline.Code -> text.append(part.text)
                is Inline.Strong -> span(StyleSpan(Typeface.BOLD)) { add(part.children) }
                is Inline.Emphasis -> span(StyleSpan(Typeface.ITALIC)) { add(part.children) }
                is Inline.Strike -> span(StrikethroughSpan()) { add(part.children) }
                is Inline.Web -> span(UnderlineSpan()) { text.append(part.text) }
                is Inline.ToMemo -> span(UnderlineSpan()) { text.append(titleOf(part.id) ?: NOT_AVAILABLE) }
            }
        }
        fun rows(rows: List<List<Inline>>) = rows.forEachIndexed { i, row -> if (i > 0) text.append('\n'); add(row) }
        for (block in parseMarkdown(source.take(700).replace(Regex("""\[\[memo:[^]]*]?$"""), ""))) {
            if (text.length > 320) break
            if (text.isNotEmpty()) text.append('\n')
            when (block) {
                is Block.Heading -> span(StyleSpan(Typeface.BOLD)) { add(block.children) }
                is Block.Paragraph -> rows(block.lines)
                is Block.Quote -> rows(block.lines)
                is Block.CodeBlock -> text.append(block.text)
                is Block.Bullets -> block.items.forEachIndexed { i, (_, words) -> if (i > 0) text.append('\n'); text.append(if (block.ordered) "${block.start + i}. " else "•  "); add(words) }
                Block.Rule -> Unit
            }
        }
        return text
    }
}
