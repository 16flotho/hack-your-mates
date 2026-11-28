package com.hackyourmates.app

import com.hackyourmates.app.data.BitesFormatter
import com.hackyourmates.app.data.LiveRecipientStatus
import com.hackyourmates.app.data.LiveResultsResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BitesFormattingTest {

    @Test
    fun headlineFormatsSingularAndPluralCounts() {
        assertEquals("0 of 5 friends fell for it", BitesFormatter.headline(0, 5))
        assertEquals("2 of 5 friends fell for it", BitesFormatter.headline(2, 5))
        assertEquals("1 of 1 friend fell for it", BitesFormatter.headline(1, 1))
    }

    @Test
    fun spottedSubtitleHidesZeroAndShowsPositiveCount() {
        assertNull(BitesFormatter.spottedSubtitle(0))
        assertEquals("1 spotted it", BitesFormatter.spottedSubtitle(1))
        assertEquals("3 spotted it", BitesFormatter.spottedSubtitle(3))
    }

    @Test
    fun pollingStopsWhenAllFinalOrNoPendingRecipients() {
        val pending = LiveResultsResponse(
            allFinal = false,
            recipients = listOf(
                LiveRecipientStatus(accountId = "1", name = "Paul", outcome = "clicked"),
                LiveRecipientStatus(accountId = "2", name = "Maya", outcome = "pending"),
            ),
        )
        assertTrue(BitesFormatter.shouldContinuePolling(pending))

        val finishedByFlag = pending.copy(allFinal = true)
        assertFalse(BitesFormatter.shouldContinuePolling(finishedByFlag))

        val finishedByOutcomes = LiveResultsResponse(
            allFinal = false,
            recipients = listOf(
                LiveRecipientStatus(accountId = "1", name = "Paul", outcome = "clicked"),
                LiveRecipientStatus(accountId = "2", name = "Maya", outcome = "reported"),
            ),
        )
        assertFalse(BitesFormatter.shouldContinuePolling(finishedByOutcomes))
    }
}
