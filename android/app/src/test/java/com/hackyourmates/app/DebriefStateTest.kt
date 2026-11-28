package com.hackyourmates.app

import com.hackyourmates.app.data.DebriefState
import com.hackyourmates.app.data.defaultNextTimeQuestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DebriefStateTest {

    @Test
    fun redFlagTapsUnlockNextAtTwoOfThreeAndIgnoreDuplicates() {
        var state = DebriefState(step = 1, totalFlags = 3)
        assertFalse(state.canAdvanceFromFlags)

        // Tap a normal region -> count stays 0, helpful message shown
        state = state.applyFlagTap(
            regionId = "greeting",
            isRedFlag = false,
            reason = "That one is normal. Keep looking.",
        )
        assertEquals(0, state.foundFlagIds.size)
        assertFalse(state.lastFeedbackIsFlag)
        assertFalse(state.canAdvanceFromFlags)

        // Tap 1st red flag
        state = state.applyFlagTap(
            regionId = "sender",
            isRedFlag = true,
            reason = "The domain isn't the university's.",
        )
        assertEquals(1, state.foundFlagIds.size)
        assertTrue(state.lastFeedbackIsFlag)
        assertFalse(state.canAdvanceFromFlags)

        // Tap same red flag again -> still 1
        state = state.applyFlagTap(
            regionId = "sender",
            isRedFlag = true,
            reason = "The domain isn't the university's.",
        )
        assertEquals(1, state.foundFlagIds.size)
        assertFalse(state.canAdvanceFromFlags)

        // Tap 2nd red flag -> unlocks Next
        state = state.applyFlagTap(
            regionId = "urgency",
            isRedFlag = true,
            reason = "Urgency stops you from checking.",
        )
        assertEquals(2, state.foundFlagIds.size)
        assertTrue(state.canAdvanceFromFlags)
    }

    @Test
    fun nextTimeQuestionAllowsRetryOnWrongAnswerAndCompletesOnCorrect() {
        val question = defaultNextTimeQuestion()
        var state = DebriefState(step = 3)

        // Wrong option (0 = Open the link)
        state = state.submitNextTimeAnswer(0, question)
        assertFalse(state.nextTimeSolved)
        assertEquals(question.wrongExplanation, state.nextTimeFeedback)

        // Correct option (1 = Visit university site yourself...)
        state = state.submitNextTimeAnswer(1, question)
        assertTrue(state.nextTimeSolved)
        assertEquals(question.correctExplanation, state.nextTimeFeedback)
    }
}
