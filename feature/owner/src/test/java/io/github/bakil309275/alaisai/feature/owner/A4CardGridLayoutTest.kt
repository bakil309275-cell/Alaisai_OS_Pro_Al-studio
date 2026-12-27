package io.github.bakil309275.alaisai.feature.owner

import io.github.bakil309275.alaisai.feature.owner.print.A4CardGridLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM geometry test suite for native A4 PDF recharge card printing (CI Suite #27).
 */
class A4CardGridLayoutTest {

    @Test
    fun pageCount_computesExactA4SheetsFor24CardsPerPage() {
        assertEquals(0, A4CardGridLayout.pageCount(0))
        assertEquals(0, A4CardGridLayout.pageCount(-3))
        assertEquals(1, A4CardGridLayout.pageCount(1))
        assertEquals(1, A4CardGridLayout.pageCount(24))
        assertEquals(2, A4CardGridLayout.pageCount(25))
        assertEquals(5, A4CardGridLayout.pageCount(100))
    }

    @Test
    fun slicePage_splitsBatchesWithoutOverlapOrOverflow() {
        assertEquals(0 until 24, A4CardGridLayout.slicePage(30, 0))
        assertEquals(24 until 30, A4CardGridLayout.slicePage(30, 1))
        assertTrue(A4CardGridLayout.slicePage(30, 2).isEmpty())
        assertTrue(A4CardGridLayout.slicePage(0, 0).isEmpty())
        assertTrue(A4CardGridLayout.slicePage(10, -1).isEmpty())
    }

    @Test
    fun cellBounds_all24CellsStayStrictlyInsideA4MarginsAndNeverOverlap() {
        val cells = (0 until A4CardGridLayout.CARDS_PER_PAGE).map { A4CardGridLayout.cellBounds(it) }
        cells.forEach { c ->
            assertTrue(c.left >= A4CardGridLayout.MARGIN_PT - 0.01f)
            assertTrue(c.right <= A4CardGridLayout.PAGE_WIDTH_PT - A4CardGridLayout.MARGIN_PT + 0.01f)
            assertTrue(c.top >= A4CardGridLayout.MARGIN_PT + A4CardGridLayout.HEADER_HEIGHT_PT - 0.01f)
            assertTrue(c.bottom <= A4CardGridLayout.PAGE_HEIGHT_PT - A4CardGridLayout.MARGIN_PT + 0.01f)
            assertTrue(c.right > c.left)
            assertTrue(c.bottom > c.top)
        }
        // Adjacent cells in row 0 have positive gap
        assertTrue(cells[1].left > cells[0].right)
        assertTrue(cells[2].left > cells[1].right)
        // Row 1 starts strictly below row 0
        assertTrue(cells[3].top > cells[0].bottom)
    }

    @Test(expected = IllegalArgumentException::class)
    fun cellBounds_rejectsOutOfRangeIndex() {
        A4CardGridLayout.cellBounds(A4CardGridLayout.CARDS_PER_PAGE)
    }
}
