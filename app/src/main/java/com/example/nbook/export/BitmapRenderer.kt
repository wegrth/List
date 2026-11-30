package com.example.nbook.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.ceil
import kotlin.math.max

// 纯 Canvas 绘制器：先完成全部折行与纵向排版（得到精确高度），再创建唯一一张 Bitmap 绘制。
// 规格见 docs/接口契约.md §10.3 / §16.3：1080 宽、白底黑字、Days（日期分节）/ Groups（清单分组）两种版面，
// 条目标题下可渲染备注（灰色、0.75 字号、按宽度完整折行不截断），高自适应。

// 内边距与间距（px）
private const val PADDING_H = 64f          // 左右内边距
private const val PADDING_V = 64f          // 上下内边距
private const val GAP_TITLE_DATE = 16f     // 顶标题与首个日期分节间距（Days）
private const val GAP_DATE_LIST = 24f      // 分节内：日期与条目间距
private const val GAP_ITEM = 24f           // 条目之间的行距
private const val GAP_SECTION = 40f        // 日期分节之间的间距（Days）
private const val GAP_TITLE_GROUP = 32f    // 顶标题与首个清单分组间距（Groups）
private const val GAP_GROUP = 48f          // 清单分组之间的间距（Groups）
private const val GAP_GROUP_NAME_LIST = 16f // 分组名与条目间距（Groups）
private const val GAP_LIST_FOOTER = 48f    // 最后内容块与页脚间距

// 字号
private const val TITLE_TEXT_SIZE = 52f
private const val GROUP_TEXT_SIZE = 40f
private const val DATE_TEXT_SIZE = 34f
private const val ITEM_TEXT_SIZE = 36f
private const val NOTE_TEXT_SIZE = ITEM_TEXT_SIZE * 0.75f // 备注字号 = 标题 × 0.75（≈27px）
private const val FOOTER_TEXT_SIZE = 28f

// 勾选框（文字左侧 72px 区域）
private const val CHECKBOX_ZONE = 72f
private const val CHECKBOX_SIZE = 30f
private const val CHECKBOX_RADIUS = 8f
private const val CHECKBOX_STROKE = 2.5f

// 颜色
private val COLOR_BG = Color.WHITE
private val COLOR_TITLE = 0xFF111111.toInt()
private val COLOR_DATE = 0xFF666666.toInt()
private val COLOR_ITEM = 0xFF111111.toInt()
private val COLOR_ITEM_DONE = 0xFF999999.toInt()
private val COLOR_NOTE = 0xFF666666.toInt()
private val COLOR_NOTE_DONE = 0xFF999999.toInt()
private val COLOR_FOOTER = 0xFF999999.toInt()
private val COLOR_CHECK_BORDER = 0xFF999999.toInt()

private fun textPaint(size: Float, color: Int, typeface: Typeface, align: Paint.Align = Paint.Align.LEFT): Paint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        this.typeface = typeface
        textAlign = align
    }

private fun lineHeightOf(paint: Paint): Float = paint.descent() - paint.ascent()

/** 按可用宽度折行（不截断）；换行符分段，长英文尽量在空格处断开。 */
private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
    if (text.isEmpty()) return listOf("")
    val lines = ArrayList<String>()
    for (paragraph in text.split('\n')) {
        if (paragraph.isEmpty()) {
            lines.add("")
            continue
        }
        var start = 0
        while (start < paragraph.length) {
            val count = paint.breakText(paragraph, start, paragraph.length, true, maxWidth, null)
            if (count <= 0) {
                lines.add(paragraph.substring(start))
                break
            }
            var end = start + count
            if (end < paragraph.length && !paragraph[end].isWhitespace()) {
                val space = paragraph.lastIndexOf(' ', end - 1)
                if (space > start) end = space
            }
            lines.add(paragraph.substring(start, end))
            start = end
            while (start < paragraph.length && paragraph[start].isWhitespace()) start++
        }
    }
    return if (lines.isEmpty()) listOf("") else lines
}

/** 备注折行：空备注返回空表；否则按宽度完整折行（无行数上限、不截断、不加省略号）。 */
private fun wrapNote(text: String, paint: Paint, maxWidth: Float): List<String> =
    if (text.isEmpty()) emptyList() else wrapText(text, paint, maxWidth)

/** 一条待办的折行结果：标题行 + 备注行 + 完成态。 */
private class ItemBlock(
    val titleLines: List<String>,
    val noteLines: List<String>,
    val done: Boolean,
)

/** 一个日期分节的折行结果（Days）。 */
private class SectionBlock(val dateLines: List<String>, val items: List<ItemBlock>)

/** 一个清单分组的折行结果（Groups）。 */
private class GroupBlock(val titleLines: List<String>, val items: List<ItemBlock>)

/** 已定位的多行文字块。 */
private class PlacedLines(
    val lines: List<String>,
    val paint: Paint,
    val lineHeight: Float,
    val top: Float,
    val left: Float,
)

/** 已定位的待办条目块。 */
private class PlacedItem(val block: ItemBlock, val top: Float)

internal object BitmapRenderer {

    /** 渲染整张导出图；条目总数为 0 时由上层返回 Empty，这里仍可安全渲染空图。 */
    fun render(request: ExportRequest): Bitmap = RenderSession(request).render()
}

/** 单次渲染会话：持有画笔与折行结果，先排版定高，再创建位图绘制。 */
private class RenderSession(private val request: ExportRequest) {

    private val titlePaint: Paint =
        textPaint(TITLE_TEXT_SIZE, COLOR_TITLE, Typeface.create(Typeface.DEFAULT, Typeface.BOLD))
    private val groupPaint: Paint =
        textPaint(GROUP_TEXT_SIZE, COLOR_TITLE, Typeface.create(Typeface.DEFAULT, Typeface.BOLD))
    private val datePaint: Paint = textPaint(DATE_TEXT_SIZE, COLOR_DATE, Typeface.DEFAULT)
    private val itemPaint: Paint = textPaint(ITEM_TEXT_SIZE, COLOR_ITEM, Typeface.DEFAULT)
    private val itemDonePaint: Paint = textPaint(ITEM_TEXT_SIZE, COLOR_ITEM_DONE, Typeface.DEFAULT)
    private val notePaint: Paint = textPaint(NOTE_TEXT_SIZE, COLOR_NOTE, Typeface.DEFAULT)
    private val noteDonePaint: Paint = textPaint(NOTE_TEXT_SIZE, COLOR_NOTE_DONE, Typeface.DEFAULT)
    private val footerPaint: Paint =
        textPaint(FOOTER_TEXT_SIZE, COLOR_FOOTER, Typeface.DEFAULT, Paint.Align.CENTER)

    private val strikePaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = COLOR_ITEM_DONE
        strokeCap = Paint.Cap.ROUND
    }
    private val checkboxFillPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = COLOR_ITEM
    }
    private val checkboxStrokePaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = CHECKBOX_STROKE
        color = COLOR_CHECK_BORDER
    }
    private val checkMarkPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = CHECKBOX_SIZE * 0.11f
        color = Color.WHITE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val contentWidth: Float = TodoImageExporter.IMAGE_WIDTH.toFloat() - PADDING_H * 2f
    private val itemTextWidth: Float = contentWidth - CHECKBOX_ZONE

    // 全部折行结果：先测量一次，绘制阶段直接复用
    private val titleLines: List<String> = wrapText(request.title, titlePaint, contentWidth)
    private val footerLines: List<String> = wrapText(request.footerText, footerPaint, contentWidth)

    private val daysSections: List<SectionBlock> = when (val content = request.content) {
        is ExportContent.Days -> content.sections.map { section ->
            SectionBlock(
                dateLines = if (section.dateText.isEmpty()) {
                    emptyList()
                } else {
                    wrapText(section.dateText, datePaint, contentWidth)
                },
                items = section.items.map { item -> itemBlockOf(item) },
            )
        }

        is ExportContent.Groups -> emptyList()
    }

    private val groups: List<GroupBlock> = when (val content = request.content) {
        is ExportContent.Groups -> content.groups.map { group ->
            GroupBlock(
                titleLines = if (group.title.isEmpty()) {
                    emptyList()
                } else {
                    wrapText(group.title, groupPaint, contentWidth)
                },
                items = group.items.map { item -> itemBlockOf(item) },
            )
        }

        is ExportContent.Days -> emptyList()
    }

    private val titleLineHeight: Float = lineHeightOf(titlePaint)
    private val groupLineHeight: Float = lineHeightOf(groupPaint)
    private val dateLineHeight: Float = lineHeightOf(datePaint)
    private val itemLineHeight: Float = lineHeightOf(itemPaint)
    private val noteLineHeight: Float = lineHeightOf(notePaint)
    private val footerLineHeight: Float = lineHeightOf(footerPaint)

    /** 折行一条待办：标题 + 可选后缀小标签（同行拼接，不截断）+ 备注（完整折行，不截断）。 */
    private fun itemBlockOf(item: ExportItem): ItemBlock = ItemBlock(
        titleLines = wrapText(item.text + item.subtitle, itemPaint, itemTextWidth),
        noteLines = wrapNote(item.note, notePaint, itemTextWidth),
        done = item.done,
    )

    /** 条目块高度：标题行 + 备注行（无备注则无额外高度，保持旧输出不变）。 */
    private fun itemBlockHeight(block: ItemBlock): Float =
        block.titleLines.size * itemLineHeight + block.noteLines.size * noteLineHeight

    fun render(): Bitmap {
        // 1) 先完成纵向排版：得到每个块的精确 y 与整图高度（不绘制、不创建位图）
        val textBlocks = ArrayList<PlacedLines>()
        val itemBlocks = ArrayList<PlacedItem>()

        var top = PADDING_V
        // 顶标题
        textBlocks.add(PlacedLines(titleLines, titlePaint, titleLineHeight, top, PADDING_H))
        top += titleLines.size * titleLineHeight
        // 内容：按内容类型选择版面
        top = when (request.content) {
            is ExportContent.Days -> placeDays(top, textBlocks, itemBlocks)
            is ExportContent.Groups -> placeGroups(top, textBlocks, itemBlocks)
        }
        // 页脚：最后内容块后 48
        if (footerLines.isNotEmpty()) {
            top += GAP_LIST_FOOTER
            textBlocks.add(
                PlacedLines(
                    footerLines,
                    footerPaint,
                    footerLineHeight,
                    top,
                    TodoImageExporter.IMAGE_WIDTH / 2f,
                ),
            )
            top += footerLines.size * footerLineHeight
        }
        val height = max(1, ceil(top + PADDING_V).toInt())

        // 2) 再创建唯一一张位图并按已算好的位置绘制
        val bitmap = Bitmap.createBitmap(TodoImageExporter.IMAGE_WIDTH, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(COLOR_BG)
        for (block in textBlocks) {
            drawLines(canvas, block.lines, block.paint, block.lineHeight, block.top, block.left)
        }
        for (block in itemBlocks) {
            drawItem(canvas, block.block, block.top)
        }
        return bitmap
    }

    /** Days 版面：顶标题 → 16 → 各日期分节（日期 → 24 → 条目，分节之间 40）；与既有实现逐像素一致。 */
    private fun placeDays(
        startTop: Float,
        textBlocks: MutableList<PlacedLines>,
        itemBlocks: MutableList<PlacedItem>,
    ): Float {
        var top = startTop
        if (daysSections.isEmpty()) return top
        top += GAP_TITLE_DATE
        daysSections.forEachIndexed { index, section ->
            if (index > 0) top += GAP_SECTION
            if (section.dateLines.isNotEmpty()) {
                textBlocks.add(PlacedLines(section.dateLines, datePaint, dateLineHeight, top, PADDING_H))
                top += section.dateLines.size * dateLineHeight
                if (section.items.isNotEmpty()) top += GAP_DATE_LIST
            }
            section.items.forEachIndexed { itemIndex, item ->
                if (itemIndex > 0) top += GAP_ITEM
                itemBlocks.add(PlacedItem(item, top))
                top += itemBlockHeight(item)
            }
        }
        return top
    }

    /** Groups 版面：顶标题 → 32 → 各分组（分组名 → 16 → 条目，分组之间 48）。 */
    private fun placeGroups(
        startTop: Float,
        textBlocks: MutableList<PlacedLines>,
        itemBlocks: MutableList<PlacedItem>,
    ): Float {
        var top = startTop
        if (groups.isEmpty()) return top
        top += GAP_TITLE_GROUP
        groups.forEachIndexed { index, group ->
            if (index > 0) top += GAP_GROUP
            if (group.titleLines.isNotEmpty()) {
                textBlocks.add(PlacedLines(group.titleLines, groupPaint, groupLineHeight, top, PADDING_H))
                top += group.titleLines.size * groupLineHeight
                if (group.items.isNotEmpty()) top += GAP_GROUP_NAME_LIST
            }
            group.items.forEachIndexed { itemIndex, item ->
                if (itemIndex > 0) top += GAP_ITEM
                itemBlocks.add(PlacedItem(item, top))
                top += itemBlockHeight(item)
            }
        }
        return top
    }

    /** 逐行绘制（页脚按 paint.textAlign=CENTER 居中）。 */
    private fun drawLines(
        canvas: Canvas,
        lines: List<String>,
        paint: Paint,
        lineHeight: Float,
        top: Float,
        left: Float,
    ) {
        var y = top
        for (line in lines) {
            canvas.drawText(line, left, y - paint.ascent(), paint)
            y += lineHeight
        }
    }

    /** 绘制一条待办：勾选框 + 标题（完成项删除线）+ 标题下一行的备注。 */
    private fun drawItem(canvas: Canvas, block: ItemBlock, top: Float) {
        val paint = if (block.done) itemDonePaint else itemPaint
        val boxLeft = PADDING_H + (CHECKBOX_ZONE - CHECKBOX_SIZE) / 2f
        val boxTop = top + (itemLineHeight - CHECKBOX_SIZE) / 2f
        drawCheckbox(canvas, boxLeft, boxTop, block.done)

        val textLeft = PADDING_H + CHECKBOX_ZONE
        var y = top
        for (line in block.titleLines) {
            val baseline = y - paint.ascent()
            canvas.drawText(line, textLeft, baseline, paint)
            if (block.done && line.isNotEmpty()) {
                // 删除线画在文字视觉中线
                val strikeY = baseline + (paint.ascent() + paint.descent()) / 2f
                canvas.drawLine(textLeft, strikeY, textLeft + paint.measureText(line), strikeY, strikePaint)
            }
            y += itemLineHeight
        }
        // 备注：紧跟标题下一行，左对齐、无项目符号；完成项置灰
        if (block.noteLines.isNotEmpty()) {
            val paintNote = if (block.done) noteDonePaint else notePaint
            var noteY = y
            for (line in block.noteLines) {
                canvas.drawText(line, textLeft, noteY - paintNote.ascent(), paintNote)
                noteY += noteLineHeight
            }
        }
    }

    /** 勾选框：完成项实心 + 白色勾，未完成项灰色描边空框。 */
    private fun drawCheckbox(canvas: Canvas, left: Float, top: Float, done: Boolean) {
        val rect = RectF(left, top, left + CHECKBOX_SIZE, top + CHECKBOX_SIZE)
        if (done) {
            canvas.drawRoundRect(rect, CHECKBOX_RADIUS, CHECKBOX_RADIUS, checkboxFillPaint)
            val path = Path().apply {
                moveTo(left + CHECKBOX_SIZE * 0.26f, top + CHECKBOX_SIZE * 0.53f)
                lineTo(left + CHECKBOX_SIZE * 0.44f, top + CHECKBOX_SIZE * 0.72f)
                lineTo(left + CHECKBOX_SIZE * 0.76f, top + CHECKBOX_SIZE * 0.30f)
            }
            canvas.drawPath(path, checkMarkPaint)
        } else {
            canvas.drawRoundRect(rect, CHECKBOX_RADIUS, CHECKBOX_RADIUS, checkboxStrokePaint)
        }
    }
}
