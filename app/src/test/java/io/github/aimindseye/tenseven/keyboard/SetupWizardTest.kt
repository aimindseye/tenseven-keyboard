package io.github.aimindseye.tenseven.keyboard

import io.github.aimindseye.tenseven.keyboard.ui.ImeStatus
import io.github.aimindseye.tenseven.keyboard.ui.SetupStep
import io.github.aimindseye.tenseven.keyboard.ui.SetupWizard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupWizardTest {
    @Test
    fun walksForwardAndBackInOrder() {
        assertEquals(SetupStep.Choose, SetupWizard.next(SetupStep.Enable))
        assertEquals(SetupStep.Enable, SetupWizard.back(SetupStep.Choose))
        assertNull(SetupWizard.back(SetupStep.Enable))
        assertNull(SetupWizard.next(SetupStep.PrivacyTest))
        assertTrue(SetupWizard.isLast(SetupStep.PrivacyTest))
    }

    @Test
    fun startsWhereTheUserStillNeedsToAct() {
        assertEquals(SetupStep.Enable, SetupWizard.startStep(ImeStatus(enabled = false, selected = false)))
        assertEquals(SetupStep.Choose, SetupWizard.startStep(ImeStatus(enabled = true, selected = false)))
        assertEquals(SetupStep.Typing, SetupWizard.startStep(ImeStatus(enabled = true, selected = true)))
    }

    @Test
    fun missingHintsOnlyOnTheMatchingStep() {
        val none = ImeStatus(enabled = false, selected = false)
        assertTrue(SetupWizard.missingHint(SetupStep.Enable, none) != null)
        assertNull(SetupWizard.missingHint(SetupStep.Typing, none))
    }
}
