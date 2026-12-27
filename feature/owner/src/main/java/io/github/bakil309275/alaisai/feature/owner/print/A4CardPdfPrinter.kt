package io.github.bakil309275.alaisai.feature.owner.print

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import io.github.bakil309275.alaisai.core.network.model.EcoGeneratedCardDto
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.roundToInt

data class CardCellBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/**
 * Pure-JVM A4 sheet geometry helper (595 x 842 pt, 3x8 = 24 cards per page).
 * Matches `commerce.js` printable A4 voucher sheets with safe cut margins.
 */
object A4CardGridLayout {
    const val PAGE_WIDTH_PT = 595
    const val PAGE_HEIGHT_PT = 842
    const val MARGIN_PT = 24f
    const val HEADER_HEIGHT_PT = 36f
    const val GAP_PT = 10f
    const val COLS = 3
    const val ROWS = 8
    const val CARDS_PER_PAGE = COLS * ROWS

    fun pageCount(totalCards: Int): Int {
        if (totalCards <= 0) return 0
        return ceil(totalCards.toDouble() / CARDS_PER_PAGE).toInt()
    }

    fun slicePage(totalCards: Int, pageIndex: Int): IntRange {
        if (totalCards <= 0 || pageIndex < 0) return IntRange.EMPTY
        val start = pageIndex * CARDS_PER_PAGE
        if (start >= totalCards) return IntRange.EMPTY
        val endExclusive = (start + CARDS_PER_PAGE).coerceAtMost(totalCards)
        return start until endExclusive
    }

    fun cellBounds(indexOnPage: Int): CardCellBounds {
        require(indexOnPage in 0 until CARDS_PER_PAGE) { "indexOnPage out of range: $indexOnPage" }
        val col = indexOnPage % COLS
        val row = indexOnPage / COLS
        val usableW = PAGE_WIDTH_PT - (MARGIN_PT * 2f) - (GAP_PT * (COLS - 1))
        val usableH = PAGE_HEIGHT_PT - (MARGIN_PT * 2f) - HEADER_HEIGHT_PT - (GAP_PT * (ROWS - 1))
        val cardW = usableW / COLS
        val cardH = usableH / ROWS
        val left = MARGIN_PT + col * (cardW + GAP_PT)
        val top = MARGIN_PT + HEADER_HEIGHT_PT + row * (cardH + GAP_PT)
        return CardCellBounds(
            left = left,
            top = top,
            right = left + cardW,
            bottom = top + cardH,
        )
    }
}

/**
 * Native Android A4 PDF printer for generated recharge card batches using
 * `android.graphics.pdf.PdfDocument` and `PrintManager` (zero external dependencies).
 */
object A4CardPdfPrinter {

    fun printBatch(
        context: Context,
        cards: List<EcoGeneratedCardDto>,
        jobTitle: String = "Alaisai Recharge Cards A4",
    ): Boolean {
        if (cards.isEmpty()) return false
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
        val adapter = CardsPrintAdapter(cards.toList(), jobTitle)
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        return runCatching {
            printManager.print(jobTitle, adapter, attributes)
        }.isSuccess
    }

    private class CardsPrintAdapter(
        private val cards: List<EcoGeneratedCardDto>,
        private val jobTitle: String,
    ) : PrintDocumentAdapter() {

        private val totalPages = A4CardGridLayout.pageCount(cards.size).coerceAtLeast(1)

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback?,
            extras: Bundle?,
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback?.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder("$jobTitle.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(totalPages)
                .build()
            callback?.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor?,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback?,
        ) {
            val fd = destination ?: run {
                callback?.onWriteFailed("Missing output descriptor")
                return
            }
            val document = PdfDocument()
            try {
                for (pageIndex in 0 until totalPages) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback?.onWriteCancelled()
                        return
                    }
                    val pageInfo = PdfDocument.PageInfo.Builder(
                        A4CardGridLayout.PAGE_WIDTH_PT,
                        A4CardGridLayout.PAGE_HEIGHT_PT,
                        pageIndex + 1,
                    ).create()
                    val page = document.startPage(pageInfo)
                    drawPage(page.canvas, pageIndex, totalPages, cards)
                    document.finishPage(page)
                }
                FileOutputStream(fd.fileDescriptor).use { out ->
                    document.writeTo(out)
                }
                callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (err: Exception) {
                callback?.onWriteFailed(err.message ?: "PDF export failed")
            } finally {
                document.close()
            }
        }

        private fun drawPage(
            canvas: Canvas,
            pageIndex: Int,
            totalPages: Int,
            allCards: List<EcoGeneratedCardDto>,
        ) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(60, 72, 92)
                style = Paint.Style.STROKE
                strokeWidth = 1f
                pathEffect = DashPathEffect(floatArrayOf(5f, 3f), 0f)
            }
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 11f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 12f
                isFakeBoldText = true
                textAlign = Paint.Align.LEFT
            }
            val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 13f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.08f
            }
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(71, 85, 105)
                textSize = 8.5f
                textAlign = Paint.Align.CENTER
            }

            canvas.drawColor(Color.WHITE)
            canvas.drawText(
                "Alaisai OS Pro — Recharge Cards (A4)  |  Page ${pageIndex + 1}/$totalPages  |  Total: ${allCards.size}",
                A4CardGridLayout.MARGIN_PT,
                A4CardGridLayout.MARGIN_PT + 18f,
                headerPaint,
            )

            val range = A4CardGridLayout.slicePage(allCards.size, pageIndex)
            range.forEachIndexed { localIdx, cardIdx ->
                val card = allCards[cardIdx]
                val b = A4CardGridLayout.cellBounds(localIdx)
                val rect = RectF(b.left, b.top, b.right, b.bottom)
                canvas.drawRoundRect(rect, 8f, 8f, borderPaint)

                val cx = (b.left + b.right) / 2f
                val points = (card.price * 100.0).roundToInt()
                val label = card.pkgName.ifBlank { "Alaisai Card" }
                canvas.drawText(label, cx, b.top + 20f, titlePaint)
                canvas.drawText("${card.price}$ ($points pts)", cx, b.top + 34f, metaPaint)
                canvas.drawText(card.pin.ifBlank { "—" }, cx, b.top + 56f, pinPaint)
                canvas.drawText("Ref: ${card.ref.ifBlank { "-" }}", cx, b.bottom - 12f, metaPaint)
            }
        }
    }
}
