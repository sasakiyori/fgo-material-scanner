package com.example.fgoscanner

import com.example.fgoscanner.analysis.GapAnalyzer
import com.example.fgoscanner.capture.MaterialProgress
import com.example.fgoscanner.data.FarmNodes
import com.example.fgoscanner.data.Materials
import com.example.fgoscanner.data.CellRead
import com.example.fgoscanner.data.GridGeometry
import com.example.fgoscanner.data.mergeCounts
import com.example.fgoscanner.data.reviewIds
import com.example.fgoscanner.data.ScanSnapshot
import com.example.fgoscanner.vision.InventoryPage
import com.example.fgoscanner.vision.InventoryViewport
import org.junit.Assert.*
import org.junit.Test

class InventoryTest {
    @Test fun detectQuantityBandsAtDifferentScales() {
        for (height in listOf(540, 720, 900, 1080, 1440)) {
            val column = IntArray(height)
            for (row in 0..3) {
                val top = ((.236f + .2f * row) * height).toInt()
                column.fill(0x4064a0, top, top + (.087f * height).toInt())
            }
            val bands = InventoryPage.findBands(column, false)
            val centers = InventoryPage.rowCenters(bands, height)
            assertEquals(4, centers.size)
            assertEquals(.20f * height, (centers.last() - centers.first()) / 3, 1f)
            assertTrue(InventoryPage.rowCenters(bands.filterIndexed { i, _ -> i != 1 }, height).isEmpty())
        }
    }

    @Test fun rejectBlackFramesAndShortHighlights() {
        val pixels = IntArray(720)
        assertTrue(InventoryPage.findBands(pixels, true).isEmpty())
        pixels.fill(0xffffff, 120, 132)
        pixels.fill(0xffffff, 636, 682)
        assertEquals(listOf(636..681), InventoryPage.findBands(pixels, true))
        assertTrue(InventoryPage.findBands(pixels, false).isEmpty())
    }

    @Test fun reviewUncertainCountsEvenAfterVoting() {
        val reads = listOf(
            CellRead(0, 0, "conflict", 11, 1f, true),
            CellRead(0, 0, "conflict", 1, 1f, true),
            CellRead(1, 0, "weak", 12, .79f, true),
            CellRead(1, 1, "unitless", 33, 1f),
            CellRead(0, 1, "confirmed", 87, .8f),
            CellRead(0, 1, "confirmed", 87, 1f, true),
            CellRead(1, 2, "missing", 0, 1f)
        )
        assertEquals(setOf("conflict", "weak", "unitless", "missing"), reviewIds(reads))
        val all = Materials.ALL.associate { it.id to 42 }
        val snapshot = ScanSnapshot(0, 1280, 800, emptyList(), all)
        assertTrue(snapshot.reviewNotes().isEmpty())
        val first = Materials.ALL.first()
        val last = Materials.ALL.last()
        val notes = snapshot.copy(counts = all - first.id, needsReview = setOf(last.id)).reviewNotes()
        assertTrue(notes.first().contains(last.name))
        assertTrue(notes.last().contains(first.name))
    }

    @Test fun tabletBordersShiftInventoryAndGesturesTogether() {
        val game = InventoryViewport(1280, 800)
        assertEquals(720, game.height)
        assertEquals(40, game.offsetY)
        assertEquals(1253, game.x(.851f))
        assertEquals(140.8f, game.screenY(.14f), .001f)
        assertEquals(157f / 800, game.gridY(117f), .0001f)
        assertEquals(760f / 800, game.gridY(730f), .0001f)
    }

    @Test fun wideScreensKeepFullHeightAndCenteredBar() {
        for (width in listOf(1920, 2400)) {
            val game = InventoryViewport(width, 1080)
            assertEquals(1080, game.height)
            assertEquals(0, game.offsetY)
            assertEquals(width / 2 + 919, game.x(.851f))
            assertEquals(.5f, game.gridY(540f), .0001f)
        }
    }

    @Test fun stopOnLastDistinctCountWithoutAnotherSwipe() {
        val progress = MaterialProgress()
        val ids = Materials.BY_ID.keys.toList().reversed()
        assertFalse(progress.finished(ids.drop(1).toSet(), emptySet()))
        repeat(12) { assertFalse(progress.finished(setOf(ids.last()), emptySet())) }
        assertTrue(progress.finished(setOf(ids.first()), emptySet()))
    }

    @Test fun missingMaterialsNeedConfirmedBoundaryAfterEnteringMaterials() {
        val progress = MaterialProgress()
        val pieces = setOf("剑阶银棋", "术阶金像")
        assertFalse(progress.finished(emptySet(), pieces))
        assertFalse(progress.finished(setOf(Materials.ALL.first().id), emptySet()))
        repeat(20) { assertFalse(progress.finished(emptySet(), setOf("剑阶银棋"))) }
        assertTrue(progress.finished(emptySet(), pieces))
    }

    private fun page(vararg values: Int) = InventoryPage(
        GridGeometry(rows = values.size), 0f, 0f, false, false,
        values.map { value -> IntArray(16) { value } }
    )

    @Test fun nearTopWithPartialFirstRowIsNotTop() {
        assertTrue(InventoryPage.isAtTop(205, 1260, .163f))
        assertFalse(InventoryPage.isAtTop(207, 1260, .33f))
        assertFalse(InventoryPage.isAtTop(300, 1260, .163f))
    }

    @Test fun matchSuffixToPrefixEvenWhenRowsLookSimilar() {
        val before = page(40, 45, 49, 54)
        assertEquals(2, before.overlap(page(49, 54, 56)))
        assertEquals(0, before.overlap(page(100, 130, 150)))
        assertEquals(4, before.overlap(before))
    }

    @Test fun longInventoryWithNoTargetItemsStillOverlaps() {
        for (i in 0..100) {
            assertEquals(1, page(i, i + 1, i + 2).overlap(page(i + 2, i + 3, i + 4)))
        }
    }

    @Test fun preferCompleteQuantitiesAndIgnoreUnknownItems() {
        val reads = listOf(
            CellRead(1, 0, "pot", 91, 1f),
            CellRead(1, 2, "pot", 9, .82f, true),
            CellRead(0, 1, null, 42, 0f),
            CellRead(0, 2, "lamp", 571, .9f),
            CellRead(0, 1, "missing", 0, 1f)
        )
        assertEquals(mapOf("pot" to 9, "lamp" to 571), mergeCounts(reads))
    }

    @Test fun missingItemsAndShuffledCellsKeepTheirOwnCounts() {
        val all = Materials.ALL.mapIndexed { i, item -> item.id to (i + 1) }
        for (seed in 0..15) {
            val stock = all.shuffled(kotlin.random.Random(seed)).drop(seed)
            val reads = stock.mapIndexed { i, (id, count) ->
                CellRead(i % 2, (i / 2) % 4, id, count, 1f)
            }
            assertEquals(stock.toMap(), mergeCounts(reads + reads.take(3)))
            val result = GapAnalyzer.analyze(mergeCounts(reads), emptyMap(), FarmNodes.ALL)
            result.gaps.forEach { assertEquals(stock.toMap()[it.material.id] ?: 0, it.current) }
        }
    }

    @Test fun noRecommendationForCompletedTargetsOrDisabledNodes() {
        val full = Materials.ALL.associate { it.id to 300 }
        val complete = GapAnalyzer.analyze(full, full, FarmNodes.ALL)
        assertNull(complete.preferred)
        assertNull(complete.dominant)
        assertTrue(complete.topNodes.isEmpty())
        val disabled = GapAnalyzer.analyze(emptyMap(), full, emptyList())
        assertNull(disabled.preferred)
        assertTrue(disabled.topNodes.isEmpty())
    }

    @Test fun topThreeShowOnlyNodesThatCoverDeficits() {
        val stock = Materials.ALL.associate { it.id to 300 }
        val item = FarmNodes.ALL.first().materialIds.first()
        val result = GapAnalyzer.analyze(stock + (item to 40), stock, FarmNodes.ALL)
        assertEquals(1, result.topNodes.size)
        assertEquals(result.preferred, result.topNodes.first())
        assertEquals(260, result.deficitsFor(result.topNodes.first()).single().deficit)
    }
}
