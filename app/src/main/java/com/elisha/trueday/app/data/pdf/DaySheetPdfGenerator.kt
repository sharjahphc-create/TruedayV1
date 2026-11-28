package com.elisha.trueday.app.data.pdf

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.elisha.trueday.app.domain.model.CapacityCalculator
import com.elisha.trueday.app.domain.model.DayCapacityMetrics
import com.elisha.trueday.app.domain.model.ItemType
import com.elisha.trueday.app.domain.model.PlannerItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Generates a crisp, high-contrast black-and-white 1-page printable PDF Day Sheet
 * using Android's native android.graphics.pdf.PdfDocument and SAF URI output.
 */
@Singleton
class DaySheetPdfGenerator @Inject constructor(
    @ApplicationContext private val context: Context
) {

    suspend fun exportDaySheetToUri(
        uri: Uri,
        date: LocalDate,
        metrics: DayCapacityMetrics,
        todayItems: List<PlannerItem>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val document = PdfDocument()
            try {
                // US Letter at 72 DPI: 612 x 792 pt
                val pageWidth = 612
                val pageHeight = 792
                val margin = 44f
                val contentWidth = pageWidth - (margin * 2)

                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas

                // Pure white paper background
                val bgPaint = Paint().apply { color = Color.WHITE }
                canvas.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), bgPaint)

                val blackInk = Color.parseColor("#0A0A0A")
                val midGrayInk = Color.parseColor("#525252")
                val lightBorder = Color.parseColor("#D4D4D4")
                val fillTrack = Color.parseColor("#EFEFEF")

                val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = blackInk
                    textSize = 22f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = midGrayInk
                    textSize = 11f
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                }
                val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = blackInk
                    textSize = 10f
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    letterSpacing = 0.08f
                }
                val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = blackInk
                    textSize = 11.5f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                }
                val bodyStrikePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = midGrayInk
                    textSize = 11.5f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                    isStrikeThruText = true
                }
                val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = midGrayInk
                    textSize = 9.5f
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                }
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = blackInk
                    style = Paint.Style.STROKE
                    strokeWidth = 1.2f
                }
                val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = lightBorder
                    strokeWidth = 0.8f
                }

                var y = margin + 18f

                // Header
                canvas.drawText("TRUEDAY", margin, y, brandPaint)
                val formattedDate = date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy"))
                val dateWidth = datePaint.measureText(formattedDate)
                canvas.drawText(formattedDate, pageWidth - margin - dateWidth, y - 2f, datePaint)

                y += 14f
                canvas.drawText("A calmer way to plan a realistic day.", margin, y, metaPaint)
                y += 12f
                canvas.drawLine(margin, y, pageWidth - margin, y, strokePaint)
                y += 20f

                // Capacity Summary Box
                val capBoxTop = y
                val capBoxHeight = 68f
                canvas.drawRect(margin, capBoxTop, pageWidth - margin, capBoxTop + capBoxHeight, strokePaint)

                val statusLabel = when {
                    metrics.roughDayModeEnabled -> "ROUGH DAY MODE (2H CAP)"
                    metrics.isOverloaded -> "OVER CAPACITY (+${CapacityCalculator.formatDurationCompact(metrics.overflowMinutes)})"
                    else -> "REALISTIC CAPACITY (${metrics.percentUsed}%)"
                }
                canvas.drawText(statusLabel, margin + 12f, capBoxTop + 18f, sectionPaint)

                val summaryLine = buildString {
                    append("${CapacityCalculator.formatDuration(metrics.availableMinutes)} free  |  ")
                    append("${CapacityCalculator.formatDuration(metrics.rawPlannedMinutes)} planned")
                    if (metrics.realityTaxEnabled && metrics.realityTaxMinutes > 0) {
                        append(" (${CapacityCalculator.formatDuration(metrics.effectivePlannedMinutes)} w/ +15% buffer)")
                    }
                }
                canvas.drawText(summaryLine, margin + 12f, capBoxTop + 36f, metaPaint)

                // Monochrome capacity bar
                val barLeft = margin + 12f
                val barRight = pageWidth - margin - 12f
                val barTop = capBoxTop + 46f
                val barBottom = barTop + 10f
                val trackPaint = Paint().apply { color = fillTrack }
                canvas.drawRect(barLeft, barTop, barRight, barBottom, trackPaint)

                val fillWidth = (barRight - barLeft) * metrics.effectiveFillFraction.coerceIn(0f, 1f)
                val fillPaint = Paint().apply { color = blackInk }
                canvas.drawRect(barLeft, barTop, barLeft + fillWidth, barBottom, fillPaint)
                canvas.drawRect(barLeft, barTop, barRight, barBottom, dividerPaint)

                y = capBoxTop + capBoxHeight + 22f

                // Top 3 Priorities Box (defensively excluding any soft-deleted items)
                val visibleItems = todayItems.filterNot { it.isDeleted }
                val top3 = visibleItems.filter { it.isPinnedTop3 }.take(3)
                canvas.drawText("TOP 3 PRIORITIES", margin, y, sectionPaint)
                y += 8f
                val topBoxHeight = 20f + (top3.size.coerceAtLeast(1) * 22f)
                canvas.drawRect(margin, y, pageWidth - margin, y + topBoxHeight, strokePaint)
                var topY = y + 20f
                if (top3.isEmpty()) {
                    canvas.drawText("No Top 3 anchors pinned for today.", margin + 12f, topY, metaPaint)
                } else {
                    top3.forEachIndexed { idx, item ->
                        drawChecklistRow(
                            canvas = canvas,
                            x = margin + 12f,
                            y = topY,
                            maxWidth = contentWidth - 24f,
                            item = item,
                            prefix = "${idx + 1}.",
                            bodyPaint = if (item.isCompleted) bodyStrikePaint else bodyPaint,
                            metaPaint = metaPaint,
                            strokePaint = strokePaint
                        )
                        topY += 22f
                    }
                }
                y += topBoxHeight + 22f

                val maxY = pageHeight - margin - 26f
                var omittedCount = 0

                // Remaining sections
                val events = visibleItems.filter { it.type == ItemType.EVENT && !it.isPinnedTop3 }
                val tasks = visibleItems.filter { it.type == ItemType.TASK && !it.isPinnedTop3 }
                val notes = visibleItems.filter { it.type == ItemType.NOTE && !it.isPinnedTop3 }

                fun renderSection(header: String, items: List<PlannerItem>) {
                    if (items.isEmpty()) return
                    if (y + 34f > maxY) {
                        omittedCount += items.size
                        return
                    }
                    canvas.drawText(header, margin, y, sectionPaint)
                    y += 6f
                    canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
                    y += 16f

                    for (item in items) {
                        if (y > maxY) {
                            omittedCount++
                            continue
                        }
                        drawChecklistRow(
                            canvas = canvas,
                            x = margin,
                            y = y,
                            maxWidth = contentWidth,
                            item = item,
                            prefix = null,
                            bodyPaint = if (item.isCompleted) bodyStrikePaint else bodyPaint,
                            metaPaint = metaPaint,
                            strokePaint = strokePaint
                        )
                        y += 20f
                    }
                    y += 10f
                }

                renderSection("FIXED EVENTS", events)
                renderSection("TASKS", tasks)
                renderSection("QUICK NOTES (0 MIN)", notes)

                if (omittedCount > 0) {
                    canvas.drawText(
                        "+ $omittedCount additional item(s) not shown on this 1-page sheet.",
                        margin,
                        pageHeight - margin - 14f,
                        metaPaint
                    )
                }

                // Footer
                val footerY = pageHeight - margin + 6f
                canvas.drawLine(margin, footerY - 12f, pageWidth - margin, footerY - 12f, dividerPaint)
                canvas.drawText("TrueDay Offline Planner — 100% Private Local Sheet", margin, footerY, metaPaint)

                document.finishPage(page)

                context.contentResolver.openOutputStream(uri)?.use { out ->
                    document.writeTo(out)
                    out.flush()
                } ?: error("Could not open PDF destination file.")
            } finally {
                document.close()
            }
        }
    }

    private fun drawChecklistRow(
        canvas: android.graphics.Canvas,
        x: Float,
        y: Float,
        maxWidth: Float,
        item: PlannerItem,
        prefix: String?,
        bodyPaint: Paint,
        metaPaint: Paint,
        strokePaint: Paint
    ) {
        val boxSize = 9f
        val boxTop = y - boxSize
        if (item.type == ItemType.NOTE) {
            canvas.drawText("—", x + 1f, y, bodyPaint)
        } else {
            canvas.drawRect(x, boxTop, x + boxSize, y, strokePaint)
            if (item.isCompleted) {
                canvas.drawLine(x + 1.5f, boxTop + 4.5f, x + 4f, y - 1.5f, strokePaint)
                canvas.drawLine(x + 4f, y - 1.5f, x + 8f, boxTop + 1.5f, strokePaint)
            }
        }

        val rightMeta = buildString {
            item.formattedTime()?.let { append("$it  ") }
            if (item.type != ItemType.NOTE) {
                append(CapacityCalculator.formatDurationCompact(item.effectiveMinutes))
                append("  ")
            }
            append(item.priority.label.uppercase())
            if (item.deferredCount > 0) {
                append("  ↻${item.deferredCount}")
            }
        }
        val metaWidth = metaPaint.measureText(rightMeta)
        val titleStart = x + 16f
        val maxTitleWidth = (maxWidth - 24f - metaWidth).coerceAtLeast(80f)
        val rawTitle = if (prefix != null) "$prefix ${item.title}" else item.title
        val ellipsized = ellipsizeText(rawTitle, bodyPaint, maxTitleWidth)

        canvas.drawText(ellipsized, titleStart, y, bodyPaint)
        canvas.drawText(rightMeta, x + maxWidth - metaWidth, y, metaPaint)
    }

    private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}
