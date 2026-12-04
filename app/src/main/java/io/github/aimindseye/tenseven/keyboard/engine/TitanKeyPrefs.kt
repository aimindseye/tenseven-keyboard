package io.github.aimindseye.tenseven.keyboard.engine

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

class TitanKeyPrefs internal constructor(
    private val prefs: SharedPreferences,
) {
    constructor(context: Context) :
        this(context.applicationContext.getSharedPreferences("titankey_prefs", Context.MODE_PRIVATE))

    // Parsed once and refreshed whenever the list is saved, not re-parsed on every Space press.
    @Volatile
    private var substitutionCache: Map<String, String>? = null

    var showPredictionBar: Boolean
        get() = prefs.getBoolean("show_prediction_bar", true)
        set(value) = prefs.edit().putBoolean("show_prediction_bar", value).apply()

    var doubleSpacePeriod: Boolean
        get() = prefs.getBoolean("double_space_period", true)
        set(value) = prefs.edit().putBoolean("double_space_period", value).apply()

    var holdToCapitalize: Boolean
        get() = prefs.getBoolean("hold_to_capitalize", true)
        set(value) = prefs.edit().putBoolean("hold_to_capitalize", value).apply()

    var autoPairBrackets: Boolean
        get() = prefs.getBoolean("auto_pair_brackets", false)
        set(value) = prefs.edit().putBoolean("auto_pair_brackets", value).apply()

    /** Small fixes as you type: a lone "i" becomes "I", and a picked word's space goes before . , ! ? */
    var autoFix: Boolean
        get() = prefs.getBoolean("auto_fix", true)
        set(value) = prefs.edit().putBoolean("auto_fix", value).apply()

    var autoCapitalize: Boolean
        get() = prefs.getBoolean("auto_capitalize", true)
        set(value) = prefs.edit().putBoolean("auto_capitalize", value).apply()

    /**
     * Keyboard touch-surface gestures (flick up to pick a word, swipe left to delete a word). Android only delivers
     * the touch surface to a keyboard that has a window on screen, so turning this on keeps an invisible window up.
     */
    var touchpadGestures: Boolean
        get() = prefs.getBoolean("touchpad_gestures", false)
        set(value) = prefs.edit().putBoolean("touchpad_gestures", value).apply()

    /** Skin tone for emoji that take one: 0 is the default yellow, 1 (light) to 5 (dark). */
    var emojiSkinTone: Int
        get() = prefs.getInt("emoji_skin_tone", 0).coerceIn(0, EmojiIndex.TONES)
        set(value) = prefs.edit().putInt("emoji_skin_tone", value.coerceIn(0, EmojiIndex.TONES)).apply()

    /** Typing ":" then a word (":fire") offers matching emoji in the word bar. */
    var emojiShortcodes: Boolean
        get() = prefs.getBoolean("emoji_shortcodes", true)
        set(value) = prefs.edit().putBoolean("emoji_shortcodes", value).apply()

    /**
     * Word lists the word bar suggests from, as language codes from [LANGUAGES]. Never empty: English when nothing
     * valid is stored.
     */
    var languages: Set<String>
        get() = cleanLanguages(prefs.getStringSet(KEY_LANGUAGES, null))
        set(value) = prefs.edit().putStringSet(KEY_LANGUAGES, cleanLanguages(value)).apply()

    /** English suggestions use British spelling ("colour", "organise") instead of US spelling. */
    var britishSpelling: Boolean
        get() = prefs.getBoolean("british_spelling", false)
        set(value) = prefs.edit().putBoolean("british_spelling", value).apply()

    /** Off means TitanKey never remembers anything you type. */
    var learnWords: Boolean
        get() = prefs.getBoolean("learn_words", true)
        set(value) = prefs.edit().putBoolean("learn_words", value).apply()

    /** Bumped by Settings "Forget learned words"; the keyboard service clears its word list when it sees a new value. */
    var learnedResetToken: Int
        get() = prefs.getInt("learned_reset_token", 0)
        set(value) = prefs.edit().putInt("learned_reset_token", value).apply()

    /** True once the keyboard has opened the setup wizard by itself, so it does that only once. */
    var setupPrompted: Boolean
        get() = prefs.getBoolean("setup_prompted", false)
        set(value) = prefs.edit().putBoolean("setup_prompted", value).apply()

    var setupDone: Boolean
        get() = prefs.getBoolean("setup_done", false)
        set(value) = prefs.edit().putBoolean("setup_done", value).apply()

    fun getSubstitutions(): Map<String, String> {
        substitutionCache?.let { return it }
        val parsed = parseSubstitutions(prefs.getString(KEY_SUBS_JSON, null)) ?: DEFAULT_SUBSTITUTIONS
        substitutionCache = parsed
        return parsed
    }

    fun saveSubstitutions(map: Map<String, String>) {
        val clean = sanitize(map)
        prefs.edit().putString(KEY_SUBS_JSON, serializeSubstitutions(clean)).apply()
        substitutionCache = clean
    }

    fun putSubstitution(
        trigger: String,
        expansion: String,
    ) {
        val updated = getSubstitutions().toMutableMap()
        updated[trigger] = expansion
        saveSubstitutions(updated)
    }

    fun removeSubstitution(trigger: String) {
        val updated = getSubstitutions().toMutableMap()
        updated.remove(trigger.trim().lowercase())
        saveSubstitutions(updated)
    }

    companion object {
        const val KEY_LANGUAGES = "languages"

        /** Bundled word lists (`res/raw/words_<code>.tsv`), in the order the wizard lists them. */
        val LANGUAGES: Map<String, String> =
            linkedMapOf("en" to "English", "es" to "Español", "fr" to "Français", "de" to "Deutsch")

        /** Known codes from [codes], in [LANGUAGES] order; English if none are left. */
        fun cleanLanguages(codes: Set<String>?): Set<String> =
            LANGUAGES.keys.filterTo(LinkedHashSet()) { codes?.contains(it) == true }.ifEmpty { setOf("en") }

        private const val KEY_SUBS_JSON = "substitutions_json"
        const val MAX_TRIGGER = 16
        const val MAX_EXPANSION = 200
        const val MAX_SUBSTITUTIONS = 100

        val DEFAULT_SUBSTITUTIONS =
            mapOf(
                "br" to "{}",
                "sq" to "[]",
                "ar" to "->",
                "far" to "=>",
                "td" to "TODO: ",
                "omw" to "On my way!",
            )

        /** Triggers are lowercase letters/digits only; expansions are length capped. Bad entries are dropped. */
        fun sanitize(map: Map<String, String>): Map<String, String> {
            val out = LinkedHashMap<String, String>()
            for ((k, v) in map) {
                val trigger = k.trim().lowercase()
                if (trigger.isEmpty() || trigger.length > MAX_TRIGGER || !trigger.all { it.isLetterOrDigit() }) continue
                if (v.isEmpty()) continue
                out[trigger] = v.take(MAX_EXPANSION)
                if (out.size >= MAX_SUBSTITUTIONS) break
            }
            return out
        }

        fun serializeSubstitutions(map: Map<String, String>): String {
            val o = JSONObject()
            map.forEach { (k, v) -> o.put(k, v) }
            return o.toString()
        }

        fun parseSubstitutions(raw: String?): Map<String, String>? {
            if (raw == null) return null
            return runCatching {
                val o = JSONObject(raw)
                val m = LinkedHashMap<String, String>()
                o.keys().forEach { k -> m[k] = o.getString(k) }
                sanitize(m)
            }.getOrNull()
        }
    }
}
