package com.wadhakkir.core.ui

/** Observable outcome of a write, so a screen never navigates before the data lands. */
sealed interface SaveState {
    data object Idle : SaveState
    data object Saving : SaveState
    data object Success : SaveState
    data class Error(val messageAr: String) : SaveState
}
