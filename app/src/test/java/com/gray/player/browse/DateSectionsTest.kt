package com.gray.player.browse

import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DateSectionsTest {
    /** The slower way: format every date, then group by the text. */
    private fun expected(items: List<Long>, pattern: String): List<Pair<String, List<Long>>> {
        val format = SimpleDateFormat(pattern, Locale.getDefault())
        return items.groupBy { format.format(Date(it)) }.toList().sortedByDescending { it.second.max() }
    }

    @Test fun `same sections as formatting every date`() {
        val hour = 3_600_000L
        val items = List(3000) { 1_600_000_000_000L + it * 7919 % 3000 * 17 * hour }
        assertEquals(expected(items, "MMMM yyyy"), dateSections(items, byDay = false) { it })
        assertEquals(expected(items, "EEE, d MMM yyyy"), dateSections(items, byDay = true) { it })
    }
}
