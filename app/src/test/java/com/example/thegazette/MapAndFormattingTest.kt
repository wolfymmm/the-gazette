package com.example.thegazette

import com.example.thegazette.data.local.joinParagraphs
import com.example.thegazette.data.local.splitParagraphs
import com.example.thegazette.data.model.AppLanguage
import com.example.thegazette.ui.map.MapGeometry
import com.example.thegazette.ui.util.DateFormats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapAndFormattingTest {

    @Test
    fun parsesAbsolutePathCommands() {
        val subPaths = MapGeometry.parseSubPaths("M0,0H10V10H0Z M20,20L30,20L30,30Z")
        assertEquals(2, subPaths.size)
        assertTrue(subPaths.all { it.closed })
        assertEquals(listOf(0f, 0f, 10f, 0f, 10f, 10f, 0f, 10f), subPaths[0].points.toList())
    }

    @Test
    fun openPolylineIsNotClosed() {
        val subPaths = MapGeometry.parseSubPaths("M0,0V10V20M5,0H6")
        assertEquals(2, subPaths.size)
        assertFalse(subPaths[0].closed)
    }

    @Test
    fun pointInPolygon() {
        val square = MapGeometry.parsePolygons("M0,0H10V10H0Z").single()
        assertTrue(MapGeometry.contains(square, 5f, 5f))
        assertFalse(MapGeometry.contains(square, 15f, 5f))
        assertEquals(100f, MapGeometry.area(square), 0.001f)
    }

    @Test
    fun relativeTimeIsLocalized() {
        val now = 1_800_000_000_000L
        assertEquals("5 min ago", DateFormats.relative(now - 5 * 60_000, AppLanguage.EN, now))
        assertEquals("5 хв тому", DateFormats.relative(now - 5 * 60_000, AppLanguage.UK, now))
        assertEquals("3 h ago", DateFormats.relative(now - 3 * 60 * 60_000, AppLanguage.EN, now))
        assertEquals("Щойно", DateFormats.relative(now, AppLanguage.UK, now))
    }

    @Test
    fun paragraphsRoundTrip() {
        val paragraphs = listOf("First paragraph.", "Second, with\nnew line.")
        assertEquals(paragraphs, paragraphs.joinParagraphs().splitParagraphs())
        assertEquals(emptyList<String>(), "".splitParagraphs())
    }
}
