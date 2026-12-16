package com.example.fgoscanner

import com.example.fgoscanner.analysis.GapAnalyzer
import com.example.fgoscanner.capture.MaterialProgress
import com.example.fgoscanner.data.FarmNodes
import com.example.fgoscanner.data.Materials
import com.example.fgoscanner.data.CellRead
import com.example.fgoscanner.data.GridGeometry
import com.example.fgoscanner.data.mergeCounts
import com.example.fgoscanner.vision.InventoryPage
import org.junit.Assert.*
import org.junit.Test

class InventoryTest {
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
