// SPDX-License-Identifier: AGPL-3.0-only
package me.him188.ani.app.ui.remote

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RemoteReviewSubjectTest {
    @Test
    fun rejectsMissingInvalidAndStaleSubjects() {
        for (value in listOf(null, "", "invalid", "0", "-1", "2147483648", "11")) {
            assertNull(RemoteReviewSubject.parse(value, 22), value)
        }
    }

    @Test
    fun capturesTheValidatedSubjectForTheEntireWrite() {
        var currentSubject = 11
        val submitted = RemoteReviewSubject.parse("11", currentSubject)
        currentSubject = 22
        assertEquals(11, submitted)
        assertNull(RemoteReviewSubject.parse("11", currentSubject))
        assertEquals(22, RemoteReviewSubject.parse("22", currentSubject))
    }
}
