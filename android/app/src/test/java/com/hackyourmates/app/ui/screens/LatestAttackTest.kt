package com.hackyourmates.app.ui.screens

import com.hackyourmates.app.data.AttackLogRow
import org.junit.Assert.assertEquals
import org.junit.Test

class LatestAttackTest {
    @Test
    fun selectsAllRecipientsFromTheLatestVisibleExercise() {
        val older = AttackLogRow(exerciseId = "old", recipientName = "Maya", createdAt = 10)
        val first = AttackLogRow(exerciseId = "new", recipientName = "Leo", createdAt = 20)
        val second = AttackLogRow(exerciseId = "new", recipientName = "Nina", createdAt = 20)

        assertEquals(listOf(first, second), latestVisibleAttack(listOf(older, first, second)))
        assertEquals(emptyList<AttackLogRow>(), latestVisibleAttack(emptyList()))
    }
}
