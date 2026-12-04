package io.github.aimindseye.tenseven.keyboard.ui

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.aimindseye.tenseven.keyboard.engine.EmojiIndex
import io.github.aimindseye.tenseven.keyboard.engine.TitanKeyPrefs
import io.github.aimindseye.tenseven.keyboard.ime.TouchpadProbe

/**
 * Setup and settings in one wizard: Enable, Choose, Typing, Shortcuts, Privacy and test.
 * Back and Next move between steps; nothing is changed without the user pressing something.
 */
class SettingsActivity : ComponentActivity() {
    private val resume = mutableIntStateOf(0)
    private val padSample = mutableStateOf("")

    // The touch surface of the keyboard reaches an app window as ordinary pointer events; show the last one so the
    // user can see whether this phone delivers it.
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        capturePad(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        capturePad(ev)
        return super.dispatchGenericMotionEvent(ev)
    }

    private fun capturePad(ev: MotionEvent) {
        val name = ev.device?.name.orEmpty()
        if (TouchpadProbe.isTouchSurface(ev.source) || name.contains("touchpad", ignoreCase = true)) {
            padSample.value = TouchpadProbe.describe(name, ev.source, ev.actionMasked, ev.x, ev.y)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = TitanKeyPrefs(this)
        // The keyboard opens this screen by itself until it has really been shown once.
        prefs.setupPrompted = true

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    // Reading the counter re-reads the system status every time the user comes back from a system page.
                    val status = remember(resume.intValue) { readStatus() }
                    SetupScreen(
                        prefs = prefs,
                        status = status,
                        padSample = padSample.value,
                        onOpenImeSettings = { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                        onShowPicker = { imm()?.showInputMethodPicker() },
                        onFinish = {
                            prefs.setupDone = true
                            finish()
                        },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resume.intValue++
    }

    private fun imm(): InputMethodManager? = getSystemService(InputMethodManager::class.java)

    private fun readStatus(): ImeStatus {
        val enabled = imm()?.enabledInputMethodList?.any { it.packageName == packageName } == true
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
        return ImeStatus(enabled = enabled, selected = current.startsWith("$packageName/"))
    }
}

@Composable
private fun SetupScreen(
    prefs: TitanKeyPrefs,
    status: ImeStatus,
    padSample: String,
    onOpenImeSettings: () -> Unit,
    onShowPicker: () -> Unit,
    onFinish: () -> Unit,
) {
    var step by remember { mutableStateOf(SetupWizard.startStep(status)) }

    // Coming back from Android's keyboard settings or the picker: move on once that step is done.
    LaunchedEffect(status) {
        val moved = SetupWizard.advanceWhenDone(step, status)
        if (moved != step) step = moved
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "TenSeven Keyboard  ·  Step ${SetupWizard.position(step)} of ${SetupWizard.steps.size}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (step) {
                SetupStep.Enable -> EnableStep(status, onOpenImeSettings)
                SetupStep.Choose -> ChooseStep(status, onShowPicker)
                SetupStep.Typing -> TypingStep(prefs)
                SetupStep.Shortcuts -> ShortcutsStep(prefs)
                SetupStep.PrivacyTest -> PrivacyTestStep(prefs, padSample)
            }
        }
        HorizontalDivider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val back = SetupWizard.back(step)
            if (back != null) OutlinedButton(onClick = { step = back }) { Text("Back") } else Row {}
            val next = SetupWizard.next(step)
            if (next != null) {
                Button(onClick = { step = next }, enabled = SetupWizard.canAdvance(step, status)) { Text("Next") }
            } else {
                Button(onClick = onFinish) { Text("Done") }
            }
        }
    }
}

@Composable
private fun StepTitle(
    title: String,
    body: String,
) {
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    Text(body, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun StatusLine(
    step: SetupStep,
    status: ImeStatus,
) {
    val hint = SetupWizard.missingHint(step, status)
    Text(
        hint ?: "Done.",
        color = if (hint == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
private fun EnableStep(
    status: ImeStatus,
    onOpenImeSettings: () -> Unit,
) {
    StepTitle(
        "Switch it on",
        "Android needs you to turn the keyboard on once. Open keyboard settings and switch on TenSeven Keyboard.",
    )
    Button(onClick = onOpenImeSettings) { Text("Open keyboard settings") }
    StatusLine(SetupStep.Enable, status)
}

@Composable
private fun ChooseStep(
    status: ImeStatus,
    onShowPicker: () -> Unit,
) {
    StepTitle(
        "Make it your keyboard",
        "Pick TenSeven Keyboard in the list that opens. Your physical keys type directly: nothing is drawn on " +
            "screen except the word bar. Press SYM for symbols, then Space for emoji.",
    )
    Button(onClick = onShowPicker) { Text("Choose keyboard") }
    StatusLine(SetupStep.Choose, status)
}

@Composable
private fun SwitchRow(
    title: String,
    detail: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    var value by remember { mutableStateOf(checked) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = value, onCheckedChange = {
            value = it
            onChange(it)
        })
    }
}

@Composable
private fun TypingStep(prefs: TitanKeyPrefs) {
    StepTitle(
        "How you type",
        "Each of these only applies in normal text fields. Email addresses, web addresses and passwords are always typed exactly as you press the keys.",
    )
    SwitchRow("Word bar", "Three word suggestions above the keys. Hidden in password and private fields.", prefs.showPredictionBar) {
        prefs.showPredictionBar =
            it
    }
    SwitchRow("Capitalise sentences", "Start a sentence with a capital letter when the app asks for it.", prefs.autoCapitalize) {
        prefs.autoCapitalize =
            it
    }
    SwitchRow(
        "Fix small slips",
        "A lone i becomes I, and the space after a picked word is removed when you type . , ! or ? " +
            "Backspace right after the space puts the small i back.",
        prefs.autoFix,
    ) { prefs.autoFix = it }
    SwitchRow("Double space makes a full stop", "Two quick spaces become a full stop and a space.", prefs.doubleSpacePeriod) {
        prefs.doubleSpacePeriod =
            it
    }
    SwitchRow("Hold a letter for a capital", "Holding a letter key swaps it between lower and upper case.", prefs.holdToCapitalize) {
        prefs.holdToCapitalize =
            it
    }
    SwitchRow("Close brackets and quotes", "Typing ( [ { or a quote adds the closing one.", prefs.autoPairBrackets) {
        prefs.autoPairBrackets =
            it
    }
    SwitchRow(
        "Touchpad gestures (experimental)",
        "Flick up on the keyboard to pick a word, swipe left to delete a word. Android only sends the touch surface " +
            "to a keyboard that has a window, so this keeps an invisible one on screen. Takes effect in the next text field.",
        prefs.touchpadGestures,
    ) { prefs.touchpadGestures = it }
    SwitchRow(
        "Emoji from the keyboard",
        "Type a colon and a word, like :fire, and the word bar offers matching emoji.",
        prefs.emojiShortcodes,
    ) { prefs.emojiShortcodes = it }
    SkinToneRow(prefs)
    LanguagesRow(prefs)
}

@Composable
private fun LanguagesRow(prefs: TitanKeyPrefs) {
    var chosen by remember { mutableStateOf(prefs.languages) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Word bar languages", style = MaterialTheme.typography.titleMedium)
        Text(
            "Suggest words from each language you pick. No need to switch: type without accents, like senor, and " +
                "the word bar offers señor. At least one stays on.",
            style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((code, name) in TitanKeyPrefs.LANGUAGES) {
                val on = code in chosen
                val toggle = {
                    val next = if (on) chosen - code else chosen + code
                    if (next.isNotEmpty()) {
                        prefs.languages = next
                        chosen = prefs.languages
                    }
                }
                if (on) Button(onClick = toggle) { Text(name) } else OutlinedButton(onClick = toggle) { Text(name) }
            }
        }
    }
    if ("en" in chosen) {
        SwitchRow("British spelling", "English suggestions spell colour, organise and travelled the UK way.", prefs.britishSpelling) {
            prefs.britishSpelling = it
        }
    }
}

@Composable
private fun SkinToneRow(prefs: TitanKeyPrefs) {
    var tone by remember { mutableIntStateOf(prefs.emojiSkinTone) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Emoji skin tone", style = MaterialTheme.typography.titleMedium)
        Text("Used for hands and people in the emoji sheet and in search.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (t in 0..EmojiIndex.TONES) {
                val glyph = EmojiIndex.applyTone(TONE_SAMPLE, t)
                if (t == tone) {
                    Button(onClick = {}) { Text(glyph) }
                } else {
                    OutlinedButton(onClick = {
                        tone = t
                        prefs.emojiSkinTone = t
                    }) { Text(glyph) }
                }
            }
        }
    }
}

private const val TONE_SAMPLE = "👋"

@Composable
private fun ShortcutsStep(prefs: TitanKeyPrefs) {
    var substitutions by remember { mutableStateOf(prefs.getSubstitutions()) }
    var trigger by remember { mutableStateOf("") }
    var expansion by remember { mutableStateOf("") }

    StepTitle("Word shortcuts", "Type the short word and press Space to expand it. Press Backspace right after to undo.")
    substitutions.forEach { (t, e) ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("$t  →  $e", fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                prefs.removeSubstitution(t)
                substitutions = prefs.getSubstitutions()
            }) { Text("Remove") }
        }
    }
    OutlinedTextField(
        value = trigger,
        onValueChange = { trigger = it.take(TitanKeyPrefs.MAX_TRIGGER) },
        label = { Text("Short word") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = expansion,
        onValueChange = { expansion = it.take(TitanKeyPrefs.MAX_EXPANSION) },
        label = { Text("Expands to") },
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        enabled = trigger.isNotBlank() && expansion.isNotEmpty(),
        onClick = {
            prefs.putSubstitution(trigger, expansion)
            substitutions = prefs.getSubstitutions()
            trigger = ""
            expansion = ""
        },
    ) { Text("Add shortcut") }
}

@Composable
private fun PrivacyTestStep(
    prefs: TitanKeyPrefs,
    padSample: String,
) {
    var cleared by remember { mutableStateOf(false) }
    var test by remember { mutableStateOf("") }

    StepTitle(
        "Privacy and a quick test",
        "TenSeven Keyboard has no internet access. Words it learns stay on this phone, and it never learns in " +
            "password, email, web address or private fields.",
    )
    SwitchRow("Learn the words I type", "Off means nothing you type is remembered.", prefs.learnWords) { prefs.learnWords = it }
    OutlinedButton(onClick = {
        prefs.learnedResetToken = prefs.learnedResetToken + 1
        cleared = true
    }) { Text(if (cleared) "Learned words cleared" else "Forget learned words") }
    HorizontalDivider()
    Text("Try it here", style = MaterialTheme.typography.titleMedium)
    Text("Touchpad", style = MaterialTheme.typography.titleMedium)
    Text(
        if (padSample.isEmpty()) "Swipe on the keyboard: nothing seen yet." else "Last touch: $padSample",
        style = MaterialTheme.typography.bodySmall,
        fontFamily = FontFamily.Monospace,
    )
    OutlinedTextField(
        value = test,
        onValueChange = { test = it },
        label = { Text("Type with your keyboard") },
        modifier = Modifier.fillMaxWidth(),
    )
}
