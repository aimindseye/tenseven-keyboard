package io.github.aimindseye.tenseven.keyboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aimindseye.tenseven.keyboard.engine.SymAndEmojiCatalog
import io.github.aimindseye.tenseven.keyboard.ime.KeyModState
import io.github.aimindseye.tenseven.keyboard.ime.ModSnapshot

data class HudUiState(
    val visible: Boolean = false,
    val symSheetOpen: Boolean = false,
    val emojiTabActive: Boolean = false,
    val emojiQuery: String = "",
    val emojiResults: List<String> = SymAndEmojiCatalog.quickEmojis,
    val suggestions: List<String> = emptyList(),
    val mods: ModSnapshot = ModSnapshot(),
)

private val BgObsidian = Color(0xFF0B0E14)
private val SurfaceSlate = Color(0xFF151B26)
private val BorderSteel = Color(0xFF263042)
private val AccentCyan = Color(0xFF38BDF8)
private val AccentAmber = Color(0xFFF59E0B)
private val TextPrimary = Color(0xFFF1F5F9)
private val TextMuted = Color(0xFF94A3B8)

@Composable
fun TitanKeyHud(
    state: HudUiState,
    onSuggestionClick: (String) -> Unit,
    onSymbolClick: (String) -> Unit,
    onEmojiClick: (String) -> Unit,
    onToggleSymSheet: () -> Unit,
    onToggleEmojiTab: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    if (!state.visible) {
        Spacer(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(0.dp),
        )
        return
    }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(BgObsidian)
                .navigationBarsPadding(),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(BorderSteel),
        )

        if (state.symSheetOpen) {
            SymAndEmojiSheet(
                state = state,
                onSymbolClick = onSymbolClick,
                onEmojiClick = onEmojiClick,
                onCloseSheet = onToggleSymSheet,
                onToggleEmojiTab = onToggleEmojiTab,
                onOpenSettings = onOpenSettings,
            )
        } else {
            PredictionMicroBar(
                state = state,
                onSuggestionClick = onSuggestionClick,
                onToggleSymSheet = onToggleSymSheet,
            )
        }
    }
}

@Composable
private fun PredictionMicroBar(
    state: HudUiState,
    onSuggestionClick: (String) -> Unit,
    onToggleSymSheet: () -> Unit,
) {
    val slot0 = state.suggestions.getOrElse(0) { "" }
    val slot1 = state.suggestions.getOrElse(1) { "" }
    val slot2 = state.suggestions.getOrElse(2) { "" }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModifierBadge(mods = state.mods)

        Spacer(modifier = Modifier.width(6.dp))

        // Left slot (2nd candidate)
        SuggestionSlot(
            text = slot0,
            isPrimary = false,
            modifier = Modifier.weight(1f),
            onClick = { if (slot0.isNotEmpty()) onSuggestionClick(slot0) },
        )

        VerticalDivider()

        // Center slot (Best match)
        SuggestionSlot(
            text = slot1,
            isPrimary = true,
            modifier = Modifier.weight(1.15f),
            onClick = { if (slot1.isNotEmpty()) onSuggestionClick(slot1) },
        )

        VerticalDivider()

        // Right slot (3rd candidate)
        SuggestionSlot(
            text = slot2,
            isPrimary = false,
            modifier = Modifier.weight(1f),
            onClick = { if (slot2.isNotEmpty()) onSuggestionClick(slot2) },
        )

        Spacer(modifier = Modifier.width(6.dp))

        // Quick SYM trigger
        Box(
            modifier =
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(SurfaceSlate)
                    .border(1.dp, BorderSteel, RoundedCornerShape(6.dp))
                    .clickable { onToggleSymSheet() }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "SYM",
                color = AccentCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Composable
private fun ModifierBadge(mods: ModSnapshot) {
    val (label, color) =
        when {
            mods.shift == KeyModState.LOCKED -> "CAPS" to AccentAmber
            mods.shift != KeyModState.OFF -> "SHFT" to AccentCyan
            mods.alt == KeyModState.LOCKED -> "ALT!" to AccentAmber
            mods.alt != KeyModState.OFF -> "ALT" to AccentCyan
            else -> "TK" to TextMuted
        }

    Box(
        modifier =
            Modifier
                .width(42.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(SurfaceSlate)
                .border(1.dp, BorderSteel, RoundedCornerShape(6.dp))
                .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun SuggestionSlot(
    text: String,
    isPrimary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            modifier
                .fillMaxHeight()
                .clickable(enabled = text.isNotEmpty()) { onClick() }
                .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (isPrimary) AccentCyan else TextPrimary,
            fontSize = if (isPrimary) 14.sp else 13.sp,
            fontWeight = if (isPrimary) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun VerticalDivider() {
    Box(
        modifier =
            Modifier
                .width(1.dp)
                .height(20.dp)
                .background(BorderSteel),
    )
}

@Composable
private fun SymAndEmojiSheet(
    state: HudUiState,
    onSymbolClick: (String) -> Unit,
    onEmojiClick: (String) -> Unit,
    onCloseSheet: () -> Unit,
    onToggleEmojiTab: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Header bar: Mode tabs + Space hint + Settings gear
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TabChip(
                    label = "SYM (Q–M)",
                    selected = !state.emojiTabActive,
                    onClick = { if (state.emojiTabActive) onToggleEmojiTab() },
                )
                TabChip(
                    label = "EMOJI",
                    selected = state.emojiTabActive,
                    onClick = { if (!state.emojiTabActive) onToggleEmojiTab() },
                )
            }

            Text(
                text =
                    if (state.emojiTabActive) {
                        if (state.emojiQuery.isEmpty()) "Type to filter • Enter=1st" else "Search: ${state.emojiQuery}"
                    } else {
                        "Space → Emoji • SYM → Close"
                    },
                color = TextMuted,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(SurfaceSlate)
                            .border(1.dp, BorderSteel, RoundedCornerShape(6.dp))
                            .clickable { onOpenSettings() }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(text = "⚙", color = TextPrimary, fontSize = 12.sp)
                }
                Box(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(SurfaceSlate)
                            .border(1.dp, BorderSteel, RoundedCornerShape(6.dp))
                            .clickable { onCloseSheet() }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(text = "✕", color = AccentAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (state.emojiTabActive) {
            // 10-slot emoji strip mapped directly to top row Q..P (Alt+Q..P or tap)
            val topKeys = listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                state.emojiResults.take(10).forEachIndexed { idx, emoji ->
                    Column(
                        modifier =
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(SurfaceSlate)
                                .border(1.dp, BorderSteel, RoundedCornerShape(6.dp))
                                .clickable { onEmojiClick(emoji) }
                                .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(text = emoji, fontSize = 18.sp)
                        Text(
                            text = topKeys.getOrElse(idx) { "" },
                            color = TextMuted,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        } else {
            // 3 physical keyboard rows (Q-P, A-L, Z-M)
            SymAndEmojiCatalog.allRows.forEach { rowSpecs ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    rowSpecs.forEach { spec ->
                        Column(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(SurfaceSlate)
                                    .border(1.dp, BorderSteel, RoundedCornerShape(6.dp))
                                    .clickable { onSymbolClick(spec.symbol) }
                                    .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = spec.symbol,
                                color = AccentCyan,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                text = spec.keyLabel,
                                color = TextMuted,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (selected) AccentCyan.copy(alpha = 0.18f) else SurfaceSlate)
                .border(1.dp, if (selected) AccentCyan else BorderSteel, RoundedCornerShape(6.dp))
                .clickable { onClick() }
                .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            color = if (selected) AccentCyan else TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
    }
}
