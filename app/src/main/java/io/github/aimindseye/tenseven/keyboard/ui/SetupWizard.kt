package io.github.aimindseye.tenseven.keyboard.ui

/** The setup steps, in order. Settings and first-run setup are the same screen, as in the other Sable apps. */
enum class SetupStep { Enable, Choose, Typing, Shortcuts, PrivacyTest }

/** What the system says about TitanKey right now. */
data class ImeStatus(
    val enabled: Boolean,
    val selected: Boolean,
)

/** Pure navigation rules, kept out of Compose so they can be unit tested. */
object SetupWizard {
    val steps: List<SetupStep> = SetupStep.entries

    fun next(step: SetupStep): SetupStep? = steps.getOrNull(steps.indexOf(step) + 1)

    fun back(step: SetupStep): SetupStep? = steps.getOrNull(steps.indexOf(step) - 1)

    fun isLast(step: SetupStep): Boolean = next(step) == null

    /** 1-based position, for "Step 2 of 5". */
    fun position(step: SetupStep): Int = steps.indexOf(step) + 1

    /**
     * The first step that still needs the user. A returning user whose keyboard is enabled and selected lands on
     * the typing options; a new user lands on Enable.
     */
    fun startStep(status: ImeStatus): SetupStep =
        when {
            !status.enabled -> SetupStep.Enable
            !status.selected -> SetupStep.Choose
            else -> SetupStep.Typing
        }

    /** After returning from a system page: leave Enable once it is on, and Choose once it is selected. */
    fun advanceWhenDone(
        step: SetupStep,
        status: ImeStatus,
    ): SetupStep =
        when {
            step == SetupStep.Enable && status.enabled -> SetupStep.Choose
            step == SetupStep.Choose && status.selected -> SetupStep.Typing
            else -> step
        }

    /** Both the enable and choose steps are skippable: Next is never blocked, the status chip just says what is missing. */
    fun canAdvance(
        @Suppress("UNUSED_PARAMETER") step: SetupStep,
        @Suppress("UNUSED_PARAMETER") status: ImeStatus,
    ): Boolean = true

    /** The user-facing hint for a step that is not yet satisfied, or null when it is fine. */
    fun missingHint(
        step: SetupStep,
        status: ImeStatus,
    ): String? =
        when {
            step == SetupStep.Enable && !status.enabled -> "TenSeven Keyboard is not switched on yet."
            step == SetupStep.Choose && !status.selected -> "TenSeven Keyboard is not your current keyboard yet."
            else -> null
        }
}
