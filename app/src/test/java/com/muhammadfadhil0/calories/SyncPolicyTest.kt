package com.muhammadfadhil0.calories

import com.muhammadfadhil0.calories.data.sync.shouldResetForUser
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncPolicyTest {
    @Test
    fun firstRunKeepsLocalData() {
        // Upgrading from a build without last_uid must not look like an account switch.
        assertFalse(shouldResetForUser(lastUid = null, uid = "user-a"))
    }

    @Test
    fun sameAccountKeepsCache() {
        assertFalse(shouldResetForUser(lastUid = "user-a", uid = "user-a"))
    }

    @Test
    fun differentAccountClearsCache() {
        assertTrue(shouldResetForUser(lastUid = "user-a", uid = "user-b"))
    }
}
