package io.github.aimindseye.tenseven.keyboard.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo

/**
 * What TitanKey may do in the focused field. Pure data, so it can be unit tested.
 *
 * The rule of thumb: anything that rewrites or remembers what the user typed is only allowed in plain prose fields.
 * Email addresses, URLs, passwords, search/filter boxes and fields that ask for no suggestions are typed verbatim.
 * That is what broke the To: and Subject fields of mail compose screens in the prototype (substitutions, double-space
 * periods and learning ran on addresses).
 */
data class FieldPolicy(
    val stealth: Boolean,
    val predict: Boolean,
    val learn: Boolean,
    val substitute: Boolean,
    val doubleSpacePeriod: Boolean,
    val autoPair: Boolean,
    val autoCapitalize: Boolean,
    val capsMode: Int,
    /** The app declared itself a terminal (see [TERMINAL_OPTION]). */
    val terminal: Boolean = false,
) {
    companion object {
        /** Used while no field is focused: never act on anything. */
        val Inert =
            FieldPolicy(
                stealth = true,
                predict = false,
                learn = false,
                substitute = false,
                doubleSpacePeriod = false,
                autoPair = false,
                autoCapitalize = false,
                capsMode = 0,
            )

        /**
         * What a terminal app puts in `EditorInfo.privateImeOptions` (for example
         * `io.github.aimindseye.tenseven.keyboard.terminal=1`) to get terminal behaviour.
         */
        const val TERMINAL_OPTION = "io.github.aimindseye.tenseven.keyboard.terminal"

        /**
         * Terminal mode: keys are typed as pressed (no word bar, learning, shortcuts, capitals or full stops),
         * Ctrl/Esc/Tab pass through, brackets and quotes may auto-close, and no keyboard window is kept on screen.
         */
        val Terminal =
            FieldPolicy(
                stealth = true,
                predict = false,
                learn = false,
                substitute = false,
                doubleSpacePeriod = false,
                autoPair = true,
                autoCapitalize = false,
                capsMode = 0,
                terminal = true,
            )

        fun from(
            inputType: Int,
            imeOptions: Int,
            privateImeOptions: String? = null,
        ): FieldPolicy {
            val cls = inputType and InputType.TYPE_MASK_CLASS
            val variation = inputType and InputType.TYPE_MASK_VARIATION
            val flags = inputType and InputType.TYPE_MASK_FLAGS

            if (inputType == InputType.TYPE_NULL) return Inert

            // A terminal app says so itself. Terminals often report a "visible password" input type to stop
            // suggestions, which would otherwise be read as a password field.
            if (privateImeOptions?.contains(TERMINAL_OPTION) == true) return Terminal

            val password = isPassword(cls, variation)
            val verbatim = cls == InputType.TYPE_CLASS_TEXT && variation in VERBATIM_VARIATIONS
            val noSuggestions = flags and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0
            val incognito =
                imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0 ||
                    privateImeOptions?.contains("incognito", ignoreCase = true) == true
            val textClass = cls == InputType.TYPE_CLASS_TEXT
            val prose = textClass && !password && !verbatim
            val search = imeOptions and EditorInfo.IME_MASK_ACTION == EditorInfo.IME_ACTION_SEARCH

            return FieldPolicy(
                stealth = password || incognito,
                predict = prose && !noSuggestions && !incognito,
                learn = prose && !noSuggestions && !incognito,
                substitute = prose && !search,
                doubleSpacePeriod = prose && !search,
                autoPair = prose,
                autoCapitalize = textClass && !password && !verbatim,
                capsMode = capsModeFlags(flags),
            )
        }

        private val VERBATIM_VARIATIONS =
            setOf(
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_URI,
                InputType.TYPE_TEXT_VARIATION_FILTER,
                InputType.TYPE_TEXT_VARIATION_PERSON_NAME,
                InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT,
            )

        private fun isPassword(
            cls: Int,
            variation: Int,
        ): Boolean =
            when (cls) {
                InputType.TYPE_CLASS_TEXT -> {
                    variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                        variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                        variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                }

                InputType.TYPE_CLASS_NUMBER -> {
                    variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
                }

                else -> {
                    false
                }
            }

        private fun capsModeFlags(flags: Int): Int =
            flags and (
                InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
                    InputType.TYPE_TEXT_FLAG_CAP_WORDS or
                    InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            )
    }
}
