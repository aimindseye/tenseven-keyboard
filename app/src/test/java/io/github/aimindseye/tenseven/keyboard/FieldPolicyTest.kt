package io.github.aimindseye.tenseven.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import io.github.aimindseye.tenseven.keyboard.ime.FieldPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldPolicyTest {
    private val text = InputType.TYPE_CLASS_TEXT

    private fun policy(
        type: Int,
        ime: Int = 0,
    ) = FieldPolicy.from(type, ime)

    @Test
    fun plainProseFieldGetsEverything() {
        val p = policy(text or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        assertTrue(p.predict && p.learn && p.substitute && p.doubleSpacePeriod && p.autoCapitalize)
        assertFalse(p.stealth)
        assertEquals(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, p.capsMode)
    }

    @Test
    fun emailAddressFieldIsTypedVerbatim() {
        // Mail compose To: and Cc: fields. Substitutions, double-space periods or learning here corrupt addresses.
        for (variation in listOf(
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_URI,
        )) {
            val p = policy(text or variation)
            assertFalse(p.substitute)
            assertFalse(p.doubleSpacePeriod)
            assertFalse(p.learn)
            assertFalse(p.predict)
            assertFalse(p.autoPair)
            assertFalse(p.autoCapitalize)
        }
    }

    @Test
    fun passwordFieldsAreStealthAndNeverLearn() {
        for (type in listOf(
            text or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD,
        )) {
            val p = policy(type)
            assertTrue(p.stealth)
            assertFalse(p.learn || p.predict || p.substitute)
        }
    }

    @Test
    fun incognitoAndNoSuggestionsDisableLearningAndPrediction() {
        val incognito = policy(text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)
        assertTrue(incognito.stealth)
        assertFalse(incognito.learn)
        val noSuggestions = policy(text or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        assertFalse(noSuggestions.learn)
        assertFalse(noSuggestions.predict)
        assertFalse(noSuggestions.stealth)
    }

    @Test
    fun searchBoxesAreNotRewritten() {
        val p = policy(text, EditorInfo.IME_ACTION_SEARCH)
        assertFalse(p.substitute)
        assertFalse(p.doubleSpacePeriod)
    }

    @Test
    fun typeNullIsInert() {
        val p = policy(InputType.TYPE_NULL)
        assertTrue(p === FieldPolicy.Inert)
    }

    @Test
    fun terminalAppsDeclareThemselvesEvenWithAPasswordLikeInputType() {
        val p =
            FieldPolicy.from(
                text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
                0,
                "foo=1;" + FieldPolicy.TERMINAL_OPTION + "=1",
            )
        assertTrue(p.terminal)
        assertTrue(p.autoPair)
        assertFalse(p.predict || p.learn || p.substitute || p.doubleSpacePeriod || p.autoCapitalize)
        assertTrue(p.stealth)
    }

    @Test
    fun withoutTheOptionAVisiblePasswordFieldIsStillStealth() {
        val p = FieldPolicy.from(text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, 0, null)
        assertFalse(p.terminal)
        assertFalse(p.autoPair)
    }
}
