package io.github.aimindseye.tenseven.keyboard.ime

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.aimindseye.tenseven.keyboard.R
import io.github.aimindseye.tenseven.keyboard.engine.Lexicon
import io.github.aimindseye.tenseven.keyboard.engine.PredictionEngine
import io.github.aimindseye.tenseven.keyboard.engine.SymAndEmojiCatalog
import io.github.aimindseye.tenseven.keyboard.engine.TitanKeyPrefs
import io.github.aimindseye.tenseven.keyboard.ui.HudUiState
import io.github.aimindseye.tenseven.keyboard.ui.SettingsActivity
import io.github.aimindseye.tenseven.keyboard.ui.TitanKeyHud
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs

class TitanKeyImeService :
    InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private lateinit var prefs: TitanKeyPrefs
    private lateinit var predictor: PredictionEngine
    private val ioExecutor = Executors.newSingleThreadExecutor { r -> Thread(r, "TitanKey-io") }

    private val mods = ModifierStateMachine()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var hudState by mutableStateOf(HudUiState())

    /** What this field allows. Re-derived on every focus change; [FieldPolicy.Inert] until a field is focused. */
    private var policy: FieldPolicy = FieldPolicy.Inert
    private var inputTypeRaw = 0

    private var lastSpaceTime = 0L
    private var lastCommittedChar: Char? = null
    private var heldLetterKeyCode: Int = KeyEvent.KEYCODE_UNKNOWN
    private var pendingLongPressRunnable: Runnable? = null

    // SYM: hold it and press a key to type the symbol blind (the sheet never shows); tap it to open the sheet.
    private val pad = TouchpadGestureRecognizer()

    private var symHeld = false
    private var symUsed = false
    private var seenResetToken = 0
    private var loadedLists: List<Int> = emptyList()

    private val currentWordBuffer = StringBuilder()

    /** True after a ":" that starts an emoji shortcode; the letters typed after it search emoji. */
    private var shortcodeActive = false

    // Tracks last substitution for single-Backspace undo
    private var lastSubstitutionTrigger: String? = null
    private var lastSubstitutionExpansion: String? = null

    // True after Backspace undid a capital-I fix, so the next space leaves the small i alone.
    private var autoFixUndone = false

    private val doubleSpaceWindowMs = 350L
    private val wordLookback = 64
    private val holdToCapDelayMs = 240L

    private val vibrator: Vibrator? by lazy { getSystemService(VibratorManager::class.java)?.defaultVibrator }

    // Titan 2 Alt layer. Matches the device's own key map (TitanKey-A71.kcm) and the printed keycap legends.
    private val titanAltMap =
        mapOf(
            KeyEvent.KEYCODE_Q to "0",
            KeyEvent.KEYCODE_W to "1",
            KeyEvent.KEYCODE_E to "2",
            KeyEvent.KEYCODE_R to "3",
            KeyEvent.KEYCODE_T to "(",
            KeyEvent.KEYCODE_Y to ")",
            KeyEvent.KEYCODE_U to "-",
            KeyEvent.KEYCODE_I to "_",
            KeyEvent.KEYCODE_O to "/",
            KeyEvent.KEYCODE_P to ":",
            KeyEvent.KEYCODE_A to "@",
            KeyEvent.KEYCODE_S to "4",
            KeyEvent.KEYCODE_D to "5",
            KeyEvent.KEYCODE_F to "6",
            KeyEvent.KEYCODE_G to "*",
            KeyEvent.KEYCODE_H to "#",
            KeyEvent.KEYCODE_J to "+",
            KeyEvent.KEYCODE_K to "\"",
            KeyEvent.KEYCODE_L to "'",
            KeyEvent.KEYCODE_Z to "!",
            KeyEvent.KEYCODE_X to "7",
            KeyEvent.KEYCODE_C to "8",
            KeyEvent.KEYCODE_V to "9",
            KeyEvent.KEYCODE_B to ".",
            KeyEvent.KEYCODE_N to ",",
            KeyEvent.KEYCODE_M to "?",
        )

    private val autoPairs = mapOf("{" to "}", "[" to "]", "(" to ")", "\"" to "\"", "'" to "'", "`" to "`")

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        prefs = TitanKeyPrefs(this)
        predictor = PredictionEngine(File(filesDir, "user_words.tsv"), ioExecutor)
        loadWordList()
        SymAndEmojiCatalog.init(this, ioExecutor)
        seenResetToken = prefs.learnedResetToken
        // Android starts this service the moment the keyboard is selected: open the wizard right away.
        openSetupOnce()
    }

    override fun onDestroy() {
        predictor.persist()
        ioExecutor.shutdown()
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        window?.window?.let { w ->
            // With nothing to show the keyboard window must not paint anything: that empty strip at the bottom of the
            // screen is what other keyboards get complaints about. The word bar and SYM sheet draw their own background.
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            @Suppress("DEPRECATION")
            w.navigationBarColor = Color.TRANSPARENT
            w.isNavigationBarContrastEnforced = false
            w.decorView.let { decorView ->
                decorView.setViewTreeLifecycleOwner(this)
                decorView.setViewTreeViewModelStoreOwner(this)
                decorView.setViewTreeSavedStateRegistryOwner(this)
                // The Titan keyboard's touch surface reaches the keyboard window as generic-motion events.
                decorView.setOnGenericMotionListener { _, event -> onPadMotion(event) }
            }
        }

        return ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@TitanKeyImeService)
            setViewTreeViewModelStoreOwner(this@TitanKeyImeService)
            setViewTreeSavedStateRegistryOwner(this@TitanKeyImeService)
            setContent {
                TitanKeyHud(
                    state = hudState,
                    onSuggestionClick = { chosen -> applySuggestion(chosen) },
                    onSymbolClick = { sym -> commitSymbolAndClose(sym) },
                    onEmojiClick = { emoji -> commitEmojiAndClose(emoji) },
                    onToggleSymSheet = { toggleSymSheet() },
                    onToggleEmojiTab = { toggleEmojiTab() },
                    onOpenSettings = { openSettingsActivity() },
                )
            }
        }
    }

    /**
     * The keyboard window exists only when there is something to show: the SYM sheet, the word bar in a normal text
     * field, or (if touchpad gestures are on) because Android delivers the touch surface only to a keyboard with a
     * window. Never in password / private fields, and never with no field focused, so Stealth leaves no bar.
     */
    private fun wantsWindow(): Boolean =
        hudState.symSheetOpen ||
            (
                policy !== FieldPolicy.Inert && !policy.stealth &&
                    (prefs.touchpadGestures || (policy.predict && prefs.showPredictionBar))
            )

    @Suppress("MissingSuperCall")
    override fun onEvaluateInputViewShown(): Boolean = wantsWindow()

    private var windowWasWanted = false

    /** Re-evaluate whether the window should exist, and hide it when it no longer should. */
    private fun applyWindowState() {
        val want = wantsWindow()
        updateInputViewShown()
        if (windowWasWanted && !want) requestHideSelf(0)
        windowWasWanted = want
    }

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        if (!shouldShowHud()) {
            outInsets.contentTopInsets = outInsets.visibleTopInsets
            outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_CONTENT
        }
    }

    override fun onStartInput(
        attribute: EditorInfo?,
        restarting: Boolean,
    ) {
        super.onStartInput(attribute, restarting)
        cancelPendingHold()
        clearWordTracking()
        lastCommittedChar = null
        lastSpaceTime = 0L
        symHeld = false
        symUsed = false

        if (prefs.learnedResetToken != seenResetToken) {
            seenResetToken = prefs.learnedResetToken
            predictor.clearLearned()
        }
        loadWordList()
        inputTypeRaw = attribute?.inputType ?: 0
        policy =
            if (attribute == null) {
                FieldPolicy.Inert
            } else {
                FieldPolicy.from(attribute.inputType, attribute.imeOptions, attribute.privateImeOptions)
            }
        applyWindowState()
        syncHudState()
    }

    override fun onStartInputView(
        info: EditorInfo?,
        restarting: Boolean,
    ) {
        super.onStartInputView(info, restarting)
        SymAndEmojiCatalog.skinTone = prefs.emojiSkinTone
        ensureComposeResumed()
        openSetupOnce()
        if (prefs.touchpadGestures && wantsWindow()) {
            @Suppress("DEPRECATION")
            showWindow(true)
        }
    }

    /**
     * Right after the user selects the keyboard (and again on the first field focus if that start was blocked) open
     * the setup wizard, like the launcher does when it becomes the home app. It stops once the wizard has opened.
     * Android may refuse a background activity start; then nothing happens and the app icon still opens it.
     */
    private fun openSetupOnce() {
        // The wizard itself sets setupPrompted when it really opens, so a start that Android silently blocks
        // is simply tried again the next time a field is focused.
        if (prefs.setupDone || prefs.setupPrompted) return
        val intent = Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
    }

    override fun onFinishInput() {
        super.onFinishInput()
        predictor.persist()
        policy = FieldPolicy.Inert
        pad.onCancel()
        applyWindowState()
        cancelPendingHold()
        clearWordTracking()
        mods.resetAll()
        symHeld = false
        hudState =
            hudState.copy(
                visible = false,
                symSheetOpen = false,
                emojiTabActive = false,
                emojiQuery = "",
            )
    }

    /**
     * The app moved the cursor (tap, arrow keys, autocomplete in the To: field, rich-text editors rewriting the
     * text). Our own idea of "the word being typed" is then stale, so forget it instead of editing the wrong text.
     */
    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        val jumped = newSelStart != newSelEnd || abs(newSelStart - oldSelStart) > 1
        if (jumped && currentWordBuffer.isNotEmpty()) {
            clearWordTracking()
            lastCommittedChar = null
            syncHudState()
        }
    }

    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        if (isTouchPadNoise(keyCode, event)) return true
        pad.onKey(SystemClock.uptimeMillis())

        // No usable editor (TYPE_NULL, no connection): never swallow keys, the app handles them itself.
        val ic = currentInputConnection ?: return super.onKeyDown(keyCode, event)
        if (policy === FieldPolicy.Inert) return super.onKeyDown(keyCode, event)

        if (isSymKey(keyCode, event)) {
            if (event.repeatCount == 0) {
                symHeld = true
                symUsed = false
                cancelPendingHold()
            }
            return true
        }

        if (hudState.symSheetOpen) {
            handleSymSheetKeyDown(keyCode, event)
            return true
        }

        if (symHeld) {
            symUsed = true
            return handleSymChord(keyCode, event, ic)
        }

        if (mods.onModifierDown(keyCode, event.repeatCount)) {
            cancelPendingHold()
            syncHudState()
            if (event.repeatCount == 0) tickHaptic(45L)
            return true
        }

        val altActive = mods.altState != KeyModState.OFF || event.isAltPressed
        if (keyCode == KeyEvent.KEYCODE_SPACE && altActive) {
            // Titan 2 firmware turns Alt+Space into U+EE01; swallow it.
            cancelPendingHold()
            mods.consumeActiveOneShots()
            syncHudState()
            return true
        }

        if (event.isCtrlPressed) {
            cancelPendingHold()
            return super.onKeyDown(keyCode, event)
        }

        if (altActive && handleAltLayerKey(keyCode, event)) {
            return true
        }

        return dispatchStandardKey(keyCode, event, ic)
    }

    override fun onKeyUp(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        if (isTouchPadNoise(keyCode, event)) return true
        if (isSymKey(keyCode, event)) {
            val tapped = symHeld && !symUsed
            symHeld = false
            symUsed = false
            if (tapped && policy !== FieldPolicy.Inert) {
                toggleSymSheet()
                tickHaptic(45L)
            }
            return true
        }
        if (keyCode == heldLetterKeyCode) {
            cancelPendingHold()
        }
        if (mods.onModifierUp(keyCode)) {
            syncHudState()
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    /** Titan 2 touchPad sensor emits stray scan code 404; drop it so it never types or steals focus. */
    private fun isTouchPadNoise(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean = keyCode == 404 || event.scanCode == 404

    private fun isSymKey(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean = keyCode == KeyEvent.KEYCODE_SYM || event.scanCode == 253

    /** SYM held + key: type the symbol straight away without ever showing the sheet. */
    private fun handleSymChord(
        keyCode: Int,
        event: KeyEvent,
        ic: InputConnection,
    ): Boolean {
        if (event.repeatCount > 0) return true
        when (keyCode) {
            KeyEvent.KEYCODE_SPACE -> {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_TAB)
            }

            KeyEvent.KEYCODE_DEL -> {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_ESCAPE)
            }

            else -> {
                SymAndEmojiCatalog.keyCodeToSymbol[keyCode]?.let { sym ->
                    commitPunctuation(sym, ic)
                    lastCommittedChar = null
                    syncHudState()
                }
            }
        }
        return true
    }

    private fun handleAltLayerKey(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        val altChar = titanAltMap[keyCode] ?: return false
        cancelPendingHold()
        if (event.repeatCount == 0) {
            commitPunctuation(altChar)
            lastCommittedChar = null
            mods.consumeActiveOneShots()
            syncHudState()
        }
        return true
    }

    private fun dispatchStandardKey(
        keyCode: Int,
        event: KeyEvent,
        ic: InputConnection,
    ): Boolean =
        when {
            keyCode == KeyEvent.KEYCODE_SPACE && event.repeatCount == 0 -> {
                handleSpaceKey(ic)
                true
            }

            keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> {
                handleLetterKey(keyCode, event, ic)
                true
            }

            keyCode == KeyEvent.KEYCODE_DEL -> {
                handleBackspaceKey(keyCode, event)
            }

            keyCode == KeyEvent.KEYCODE_ENTER -> {
                cancelPendingHold()
                finalizeWordBeforeBoundary()
                lastCommittedChar = null
                lastSpaceTime = 0L
                syncHudState()
                super.onKeyDown(keyCode, event)
            }

            else -> {
                cancelPendingHold()
                super.onKeyDown(keyCode, event)
            }
        }

    private fun handleSpaceKey(ic: InputConnection) {
        cancelPendingHold()
        clearUndoStates()

        val fixed = fixCapitalI(ic)
        if (tryApplyWordSubstitution(ic)) return
        if (tryApplyDoubleSpacePeriod(ic)) return

        lastSpaceTime = SystemClock.uptimeMillis()
        ic.commitText(" ", 1)
        clearWordTracking()
        if (fixed != null) {
            // Backspace right away puts the small i back.
            lastSubstitutionTrigger = fixed.first
            lastSubstitutionExpansion = fixed.second + " "
            autoFixUndone = false
        }
        mods.consumeActiveOneShots()
        syncHudState()
    }

    /**
     * Turns a lone "i" (or "i'm" and the like) that was just typed into "I". Returns (typed, fixed) when it did.
     * Only for English, in fields that allow word shortcuts, and not right after Backspace undid the same fix.
     */
    private fun fixCapitalI(ic: InputConnection): Pair<String, String>? {
        val typed = currentWordBuffer.toString()
        val undone = autoFixUndone
        autoFixUndone = false
        val fixed = WordEdit.capitalI(typed)?.takeIf { !undone && autoFixAllowed() && fieldEndsWith(ic, typed) }
        if (fixed == null) return null
        ic.beginBatchEdit()
        ic.deleteSurroundingText(typed.length, 0)
        ic.commitText(fixed, 1)
        ic.endBatchEdit()
        currentWordBuffer.clear()
        currentWordBuffer.append(fixed)
        return typed to fixed
    }

    private fun autoFixAllowed(): Boolean {
        val field = policy.substitute && !shortcodeActive
        return field && prefs.autoFix && "en" in prefs.languages
    }

    /** Removes the space a picked word left before . , ! or ? */
    private fun dropSpaceBeforePunctuation(
        symbol: String,
        ic: InputConnection,
    ) {
        if (!policy.substitute || !prefs.autoFix || currentWordBuffer.isNotEmpty()) return
        val french = "fr" in prefs.languages
        if (WordEdit.dropsSpaceBefore(symbol, ic.getTextBeforeCursor(2, 0), french)) ic.deleteSurroundingText(1, 0)
    }

    private fun tryApplyWordSubstitution(ic: InputConnection): Boolean {
        val typedWord = currentWordBuffer.toString()
        if (typedWord.isEmpty() || !policy.substitute || shortcodeActive) return false

        val sub = prefs.getSubstitutions()[typedWord.lowercase()]
        if (sub == null) {
            learn(typedWord)
            return false
        }
        // Only expand if the field really ends with the word we think we typed.
        if (!fieldEndsWith(ic, typedWord)) return false

        ic.beginBatchEdit()
        ic.deleteSurroundingText(typedWord.length, 0)
        ic.commitText(sub, 1)
        ic.endBatchEdit()
        lastSubstitutionTrigger = typedWord
        lastSubstitutionExpansion = sub
        clearWordTracking(keepUndo = true)
        lastCommittedChar = null
        lastSpaceTime = SystemClock.uptimeMillis()
        mods.consumeActiveOneShots()
        syncHudState()
        tickHaptic(45L)
        return true
    }

    private fun tryApplyDoubleSpacePeriod(ic: InputConnection): Boolean {
        val now = SystemClock.uptimeMillis()
        val prev = lastCommittedChar
        val eligible =
            policy.doubleSpacePeriod && prefs.doubleSpacePeriod &&
                now - lastSpaceTime <= doubleSpaceWindowMs &&
                prev != null && prev.isLetterOrDigit()
        if (!eligible) return false

        // Check the field itself: "<letter or digit><space>" must be right before the cursor.
        val before = ic.getTextBeforeCursor(2, 0)?.toString() ?: return false
        if (before.length != 2 || before[1] != ' ' || !before[0].isLetterOrDigit()) return false

        ic.beginBatchEdit()
        ic.deleteSurroundingText(1, 0)
        ic.commitText(". ", 1)
        ic.endBatchEdit()
        mods.armOneShotShift()
        lastSpaceTime = 0L
        lastCommittedChar = null
        clearWordTracking()
        syncHudState()
        tickHaptic(45L)
        return true
    }

    private fun handleLetterKey(
        keyCode: Int,
        event: KeyEvent,
        ic: InputConnection,
    ) {
        if (event.repeatCount != 0) return

        cancelPendingHold()
        clearUndoStates()
        val baseChar = ('a' + (keyCode - KeyEvent.KEYCODE_A))
        var upper = mods.shiftState != KeyModState.OFF || event.isShiftPressed
        if (!upper && shouldAutoCapitalize()) {
            upper = ic.getCursorCapsMode(inputTypeRaw) != 0
        }
        val outChar = if (upper) baseChar.uppercaseChar() else baseChar

        ic.commitText(outChar.toString(), 1)
        lastCommittedChar = outChar
        currentWordBuffer.append(outChar)

        mods.consumeActiveOneShots()
        syncHudState()

        if (prefs.holdToCapitalize) {
            scheduleHoldToCapitalize(keyCode, baseChar)
        }
    }

    private fun shouldAutoCapitalize(): Boolean =
        prefs.autoCapitalize && policy.autoCapitalize && policy.capsMode != 0 && currentWordBuffer.isEmpty()

    private fun handleBackspaceKey(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        cancelPendingHold()

        val trigger = lastSubstitutionTrigger
        val expansion = lastSubstitutionExpansion
        val ic = currentInputConnection
        if (trigger != null && expansion != null && ic != null && fieldEndsWith(ic, expansion)) {
            ic.beginBatchEdit()
            ic.deleteSurroundingText(expansion.length, 0)
            ic.commitText(trigger, 1)
            ic.endBatchEdit()
            clearUndoStates()
            currentWordBuffer.clear()
            currentWordBuffer.append(trigger)
            autoFixUndone = true
            syncHudState()
            return true
        }
        clearUndoStates()

        if (currentWordBuffer.isNotEmpty()) {
            currentWordBuffer.deleteCharAt(currentWordBuffer.length - 1)
            syncHudState()
        } else if (shortcodeActive) {
            // Deleting the colon itself ends the shortcode.
            shortcodeActive = false
        }
        lastCommittedChar = null
        lastSpaceTime = 0L
        return super.onKeyDown(keyCode, event)
    }

    private fun handleSymSheetKeyDown(
        keyCode: Int,
        event: KeyEvent,
    ) {
        if (event.repeatCount > 0) return

        if (hudState.emojiTabActive) {
            handleEmojiTabKey(keyCode, event)
        } else {
            handleSymGridKey(keyCode)
        }
    }

    private fun handleEmojiTabKey(
        keyCode: Int,
        event: KeyEvent,
    ) {
        if (mods.onModifierDown(keyCode, event.repeatCount)) {
            syncHudState()
            return
        }

        val altActive = mods.altState != KeyModState.OFF || event.isAltPressed

        when {
            altActive && keyCode in SymAndEmojiCatalog.topRowKeyCodes -> {
                val slotIdx = SymAndEmojiCatalog.topRowKeyCodes.indexOf(keyCode)
                val picked = hudState.emojiResults.getOrNull(slotIdx)
                mods.consumeActiveOneShots()
                if (picked != null) commitEmojiAndClose(picked)
            }

            keyCode == KeyEvent.KEYCODE_SPACE -> {
                handleEmojiSpaceKey()
            }

            keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> {
                val ch = ('a' + (keyCode - KeyEvent.KEYCODE_A))
                updateEmojiQuery(hudState.emojiQuery + ch)
            }

            keyCode == KeyEvent.KEYCODE_DEL -> {
                handleEmojiBackspaceKey()
            }

            keyCode == KeyEvent.KEYCODE_ENTER -> {
                hudState.emojiResults.firstOrNull()?.let { topEmoji ->
                    mods.resetAll()
                    commitEmojiAndClose(topEmoji)
                }
            }

            keyCode == KeyEvent.KEYCODE_BACK -> {
                mods.resetAll()
                closeSymSheet()
            }
        }
    }

    private fun handleEmojiSpaceKey() {
        if (hudState.emojiQuery.isNotEmpty() && !hudState.emojiQuery.endsWith(' ')) {
            hudState = hudState.copy(emojiQuery = hudState.emojiQuery + " ")
        } else {
            mods.resetAll()
            toggleEmojiTab()
        }
    }

    private fun handleEmojiBackspaceKey() {
        if (hudState.emojiQuery.isNotEmpty()) {
            updateEmojiQuery(hudState.emojiQuery.dropLast(1))
        } else {
            mods.resetAll()
            closeSymSheet()
        }
    }

    private fun updateEmojiQuery(nextQuery: String) {
        hudState =
            hudState.copy(
                emojiQuery = nextQuery,
                emojiResults = SymAndEmojiCatalog.searchEmojis(nextQuery),
            )
    }

    private fun handleSymGridKey(keyCode: Int) {
        if (keyCode == KeyEvent.KEYCODE_SPACE) {
            toggleEmojiTab()
            return
        }
        val sym = SymAndEmojiCatalog.keyCodeToSymbol[keyCode]
        if (sym != null) {
            commitSymbolAndClose(sym)
            return
        }
        if (keyCode == KeyEvent.KEYCODE_DEL || keyCode == KeyEvent.KEYCODE_BACK ||
            keyCode == KeyEvent.KEYCODE_ENTER
        ) {
            closeSymSheet()
        }
    }

    private fun commitSymbolAndClose(symbol: String) {
        commitPunctuation(symbol)
        lastCommittedChar = null
        closeSymSheet()
    }

    private fun commitEmojiAndClose(emoji: String) {
        finalizeWordBeforeBoundary()
        if (!policy.stealth) SymAndEmojiCatalog.recordEmojiUsed(emoji)
        currentInputConnection?.commitText(emoji, 1)
        lastCommittedChar = null
        closeSymSheet()
    }

    /**
     * Types a symbol from the Alt layer, a SYM chord or the sheet. An apostrophe inside a word stays part of the word
     * ("don't" is one word, and is never auto-closed); a colon after a space starts an emoji shortcode (":fire").
     */
    private fun commitPunctuation(
        symbol: String,
        ic: InputConnection? = currentInputConnection,
    ) {
        if (ic == null) return
        when {
            symbol == "'" && continuesWord() -> {
                ic.commitText(symbol, 1)
                currentWordBuffer.append('\'')
            }

            symbol == ":" && startsShortcode(ic) -> {
                finalizeWordBeforeBoundary()
                ic.commitText(symbol, 1)
                shortcodeActive = true
            }

            else -> {
                fixCapitalI(ic)
                dropSpaceBeforePunctuation(symbol, ic)
                finalizeWordBeforeBoundary()
                commitTextWithOptionalPair(symbol, ic)
            }
        }
    }

    private fun continuesWord(): Boolean = currentWordBuffer.isNotEmpty() && !shortcodeActive && policy.predict

    private fun startsShortcode(ic: InputConnection): Boolean {
        val enabled = policy.predict && prefs.emojiShortcodes && prefs.showPredictionBar && currentWordBuffer.isEmpty()
        val before = if (enabled) ic.getTextBeforeCursor(1, 0) else null
        return before != null && (before.isEmpty() || before[0].isWhitespace())
    }

    private fun commitTextWithOptionalPair(
        text: String,
        ic: InputConnection,
    ) {
        val closing = if (policy.autoPair && prefs.autoPairBrackets) autoPairs[text] else null
        if (closing != null) {
            ic.beginBatchEdit()
            ic.commitText(text + closing, 1)
            ic.endBatchEdit()
            // getExtractedText is not supported by WebView editors, so step back with a key event instead.
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
        } else {
            ic.commitText(text, 1)
        }
    }

    private fun applySuggestion(chosen: String) {
        val ic = currentInputConnection ?: return
        val typed = currentWordBuffer.toString()
        if (shortcodeActive) {
            applyEmojiShortcode(ic, chosen)
        } else if (typed.isNotEmpty() && !fieldEndsWith(ic, typed)) {
            // The field no longer matches what we think was typed: do nothing rather than edit the wrong text.
            clearWordTracking()
            syncHudState()
        } else {
            ic.beginBatchEdit()
            if (typed.isNotEmpty()) ic.deleteSurroundingText(typed.length, 0)
            ic.commitText("$chosen ", 1)
            ic.endBatchEdit()
            learn(chosen)
            clearWordTracking()
            lastCommittedChar = null
            lastSpaceTime = SystemClock.uptimeMillis()
            syncHudState()
        }
    }

    /** Replaces ":word" with the chosen emoji. */
    private fun applyEmojiShortcode(
        ic: InputConnection,
        emoji: String,
    ) {
        val typed = ":" + currentWordBuffer
        if (fieldEndsWith(ic, typed)) {
            ic.beginBatchEdit()
            ic.deleteSurroundingText(typed.length, 0)
            ic.commitText(emoji, 1)
            ic.endBatchEdit()
            if (!policy.stealth) SymAndEmojiCatalog.recordEmojiUsed(emoji)
        }
        clearWordTracking()
        lastCommittedChar = null
        syncHudState()
    }

    /** True only if the text right before the cursor is exactly [text]. Unreadable fields never match. */
    private fun fieldEndsWith(
        ic: InputConnection,
        text: String,
    ): Boolean = ic.getTextBeforeCursor(text.length, 0)?.toString() == text

    private fun learn(word: String) {
        if (!policy.learn || !prefs.learnWords) return
        val before = currentInputConnection?.getTextBeforeCursor(CONTEXT_CHARS, 0)?.toString()
        // The word is already in the field (finalize runs before the space; a suggestion was just committed).
        val previous = before?.let { WordEdit.previousWord(it.trimEnd(' '), word) }
        predictor.learnWord(word, previous)
    }

    /**
     * Parses the word lists of the chosen languages on the I/O thread, then installs them on the main thread. Runs
     * again when the choice changes in Settings.
     */
    private fun loadWordList() {
        val british = prefs.britishSpelling
        val ids = prefs.languages.mapNotNull { if (it == "en" && british) R.raw.words_en_gb else WORD_LISTS[it] }
        if (ids == loadedLists) return
        loadedLists = ids
        val res = resources
        ioExecutor.execute {
            val lexicon =
                runCatching {
                    val readers = ids.map { res.openRawResource(it).bufferedReader() }
                    try {
                        val lines = readers.asSequence().flatMap { it.lineSequence() }
                        Lexicon.parse(lines, extra = PredictionEngine.CORE_WORDS)
                    } finally {
                        readers.forEach { it.close() }
                    }
                }.getOrNull() ?: return@execute
            mainHandler.post { if (loadedLists == ids) predictor.setBase(lexicon) }
        }
    }

    private fun toggleSymSheet() {
        if (hudState.symSheetOpen) {
            closeSymSheet()
        } else {
            ensureComposeResumed()
            hudState =
                hudState.copy(
                    visible = true,
                    symSheetOpen = true,
                    emojiTabActive = false,
                    emojiQuery = "",
                    emojiResults = SymAndEmojiCatalog.quickEmojis,
                )
            @Suppress("DEPRECATION")
            showWindow(true)
        }
    }

    private fun closeSymSheet() {
        hudState =
            hudState.copy(
                symSheetOpen = false,
                emojiTabActive = false,
                emojiQuery = "",
            )
        syncHudState()
        applyWindowState()
    }

    private fun toggleEmojiTab() {
        val nextEmoji = !hudState.emojiTabActive
        hudState =
            hudState.copy(
                emojiTabActive = nextEmoji,
                emojiQuery = "",
                emojiResults = SymAndEmojiCatalog.quickEmojis,
            )
    }

    private fun openSettingsActivity() {
        closeSymSheet()
        val intent =
            Intent(this, SettingsActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        startActivity(intent)
    }

    private fun shouldShowHud(): Boolean {
        if (hudState.symSheetOpen) return true
        if (policy.stealth || !policy.predict || !prefs.showPredictionBar) return false
        val hasActiveMod = mods.shiftState != KeyModState.OFF || mods.altState != KeyModState.OFF
        return currentWordBuffer.isNotEmpty() || hasActiveMod
    }

    private fun ensureComposeResumed() {
        if (!lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
    }

    private fun syncHudState() {
        val prefix = currentWordBuffer.toString()
        val suggestions =
            if (policy.predict && prefs.showPredictionBar && prefix.isNotEmpty()) {
                if (shortcodeActive) {
                    barOrder(SymAndEmojiCatalog.searchEmojis(prefix, limit = BAR_SLOTS))
                } else {
                    predictor.predict(prefix, preserveCaseOf = prefix, previous = previousWord(prefix))
                }
            } else {
                emptyList()
            }

        val show = shouldShowHud()
        if (show && !hudState.visible) {
            ensureComposeResumed()
            @Suppress("DEPRECATION")
            showWindow(true)
        }
        // hudState is compared structurally by Compose, so an unchanged value does not recompose.
        hudState =
            hudState.copy(
                visible = show,
                suggestions = suggestions,
                mods = mods.snapshot(),
            )
    }

    private fun previousWord(current: String): String? {
        val before = currentInputConnection?.getTextBeforeCursor(CONTEXT_CHARS, 0)?.toString() ?: return null
        return WordEdit.previousWord(before, current)
    }

    private fun finalizeWordBeforeBoundary() {
        val w = currentWordBuffer.toString().trimEnd('\'')
        if (w.length >= 2 && !shortcodeActive) learn(w)
        clearWordTracking()
    }

    /** [best, second, third] as the bar shows them: [second, best, third]. */
    private fun barOrder(ranked: List<String>): List<String> =
        when (ranked.size) {
            0 -> emptyList()
            1 -> listOf("", ranked[0], "")
            2 -> listOf(ranked[1], ranked[0], "")
            else -> listOf(ranked[1], ranked[0], ranked[2])
        }

    private fun clearWordTracking(keepUndo: Boolean = false) {
        currentWordBuffer.clear()
        shortcodeActive = false
        if (!keepUndo) clearUndoStates()
    }

    private fun clearUndoStates() {
        lastSubstitutionTrigger = null
        lastSubstitutionExpansion = null
    }

    private fun scheduleHoldToCapitalize(
        keyCode: Int,
        baseChar: Char,
    ) {
        heldLetterKeyCode = keyCode
        val runnable =
            Runnable {
                val ic = currentInputConnection ?: return@Runnable
                val prev = lastCommittedChar ?: return@Runnable
                if (heldLetterKeyCode == keyCode && prev.equals(baseChar, ignoreCase = true) &&
                    fieldEndsWith(ic, prev.toString())
                ) {
                    val toggled = if (prev.isLowerCase()) prev.uppercaseChar() else prev.lowercaseChar()
                    ic.beginBatchEdit()
                    ic.deleteSurroundingText(1, 0)
                    ic.commitText(toggled.toString(), 1)
                    ic.endBatchEdit()
                    lastCommittedChar = toggled
                    if (currentWordBuffer.isNotEmpty()) {
                        currentWordBuffer.setCharAt(currentWordBuffer.length - 1, toggled)
                    }
                    syncHudState()
                    tickHaptic(55L)
                }
                heldLetterKeyCode = KeyEvent.KEYCODE_UNKNOWN
            }
        pendingLongPressRunnable = runnable
        mainHandler.postDelayed(runnable, holdToCapDelayMs)
    }

    private fun cancelPendingHold() {
        pendingLongPressRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingLongPressRunnable = null
        heldLetterKeyCode = KeyEvent.KEYCODE_UNKNOWN
    }

    /**
     * Touch-surface samples. Returns true (consumes the stream) only while a gesture could pick a suggestion, so
     * normal scrolling and pointer behaviour are untouched the rest of the time.
     */
    private fun onPadMotion(event: MotionEvent): Boolean {
        if (event.source != InputDevice.SOURCE_TOUCHPAD) return false
        TouchpadProbe.record(event)
        if (!prefs.touchpadGestures || policy === FieldPolicy.Inert || policy.stealth) return false

        val range = event.device
        val rx = range?.getMotionRange(MotionEvent.AXIS_X, InputDevice.SOURCE_TOUCHPAD)
        val ry = range?.getMotionRange(MotionEvent.AXIS_Y, InputDevice.SOURCE_TOUCHPAD)
        val view = window?.window?.decorView
        val minX = rx?.min ?: 0f
        val spanX = (rx?.range ?: (view?.width ?: 0).toFloat()).takeIf { it > 0f } ?: return false
        val minY = ry?.min ?: 0f
        val spanY = (ry?.range ?: (view?.height ?: 0).toFloat()).takeIf { it > 0f } ?: return false
        val nx = ((event.x - minX) / spanX).coerceIn(0f, 1f)
        val ny = ((event.y - minY) / spanY).coerceIn(0f, 1f)

        val gesture =
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    pad.onDown(nx, ny, event.eventTime)
                    null
                }

                MotionEvent.ACTION_MOVE -> {
                    pad.onMove(nx, ny)
                    null
                }

                MotionEvent.ACTION_UP -> {
                    pad.onUp(nx, ny, event.eventTime)
                }

                MotionEvent.ACTION_CANCEL -> {
                    pad.onCancel()
                    null
                }

                else -> {
                    null
                }
            }
        when (gesture) {
            is PadGesture.FlickUp -> flickPick(gesture.zone)
            PadGesture.SwipeLeft -> deleteWordBeforeCursor()
            null -> Unit
        }
        return gesture != null || (pad.inGesture && hudState.suggestions.any { it.isNotEmpty() })
    }

    private fun flickPick(zone: PadZone) {
        val s = hudState.suggestions
        val slot =
            when (zone) {
                PadZone.LEFT -> 0
                PadZone.CENTER -> 1
                PadZone.RIGHT -> 2
            }
        val chosen =
            s.getOrNull(slot)?.takeIf { it.isNotEmpty() }
                ?: s.getOrNull(1)?.takeIf { it.isNotEmpty() }
                ?: s.firstOrNull { it.isNotEmpty() }
                ?: return
        applySuggestion(chosen)
        tickHaptic(45L)
    }

    private fun deleteWordBeforeCursor() {
        val ic = currentInputConnection ?: return
        cancelPendingHold()
        val before = ic.getTextBeforeCursor(wordLookback, 0)?.toString() ?: return
        val len = WordEdit.lengthOfWordBeforeCursor(before)
        if (len <= 0) return
        ic.deleteSurroundingText(len, 0)
        clearWordTracking()
        lastCommittedChar = null
        syncHudState()
        tickHaptic(50L)
    }

    private fun tickHaptic(durationMs: Long = 50L) {
        val v = vibrator
        if (v != null && v.hasVibrator()) {
            val pulseMs = maxOf(durationMs, 45L)
            val effect = VibrationEffect.createOneShot(pulseMs, VibrationEffect.DEFAULT_AMPLITUDE)
            val attrs =
                VibrationAttributes
                    .Builder()
                    .setUsage(VibrationAttributes.USAGE_MEDIA)
                    .build()
            v.vibrate(effect, attrs)
            return
        }
        @Suppress("DEPRECATION")
        window?.window?.decorView?.performHapticFeedback(
            HapticFeedbackConstants.LONG_PRESS,
            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING,
        )
    }
}

/** How much text before the cursor is read to find the previous word. */
private const val CONTEXT_CHARS = 64

/** The bundled word list for each language code in `TitanKeyPrefs.LANGUAGES`. */
private val WORD_LISTS =
    mapOf("en" to R.raw.words_en, "es" to R.raw.words_es, "fr" to R.raw.words_fr, "de" to R.raw.words_de)

/** Slots in the word bar. */
private const val BAR_SLOTS = 3
