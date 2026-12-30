package com.kaan.play.ui.settings

import com.kaan.play.data.sync.LocalProfileSummary
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfilePinRulesTest {
    private val open = LocalProfileSummary(id = "a", name = "A")
    private val locked = LocalProfileSummary(id = "b", name = "B", pinHash = "ozet")
    private val verify = { profile: LocalProfileSummary, pin: String -> profile.id == "b" && pin == "1234" }

    @Test
    fun profileWithoutPinIsNotAsked() {
        assertTrue(ProfilePinRules.allows(open, "", verify))
    }

    @Test
    fun protectedProfileNeedsItsOwnPin() {
        assertFalse(ProfilePinRules.allows(locked, "", verify))
        assertFalse(ProfilePinRules.allows(locked, "4321", verify))
        assertTrue(ProfilePinRules.allows(locked, "1234", verify))
    }

    @Test
    fun emptyPinIsRejectedEvenIfTheCheckerAcceptsIt() {
        assertFalse(ProfilePinRules.allows(locked, "", { _, _ -> true }))
    }
}
