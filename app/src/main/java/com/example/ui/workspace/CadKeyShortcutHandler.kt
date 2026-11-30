package com.example.ui.workspace

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

/**
 * Hardware keyboard key translation & shortcut capture utilities for Android Jetpack Compose.
 */
object CadKeyShortcutHandler {

    fun toCanonicalKeyName(key: Key): String? = when (key) {
        Key.A -> "A"; Key.B -> "B"; Key.C -> "C"; Key.D -> "D"; Key.E -> "E"
        Key.F -> "F"; Key.G -> "G"; Key.H -> "H"; Key.I -> "I"; Key.J -> "J"
        Key.K -> "K"; Key.L -> "L"; Key.M -> "M"; Key.N -> "N"; Key.O -> "O"
        Key.P -> "P"; Key.Q -> "Q"; Key.R -> "R"; Key.S -> "S"; Key.T -> "T"
        Key.U -> "U"; Key.V -> "V"; Key.W -> "W"; Key.X -> "X"; Key.Y -> "Y"
        Key.Z -> "Z"
        Key.Zero -> "0"; Key.One -> "1"; Key.Two -> "2"; Key.Three -> "3"; Key.Four -> "4"
        Key.Five -> "5"; Key.Six -> "6"; Key.Seven -> "7"; Key.Eight -> "8"; Key.Nine -> "9"
        Key.F1 -> "F1"; Key.F2 -> "F2"; Key.F3 -> "F3"; Key.F4 -> "F4"
        Key.F5 -> "F5"; Key.F6 -> "F6"; Key.F7 -> "F7"; Key.F8 -> "F8"
        Key.F9 -> "F9"; Key.F10 -> "F10"; Key.F11 -> "F11"; Key.F12 -> "F12"
        Key.Escape -> "ESC"
        Key.Enter, Key.NumPadEnter -> "ENTER"
        Key.Spacebar -> "SPACE"
        Key.Delete, Key.Backspace -> "DEL"
        Key.Tab -> "TAB"
        Key.Equals, Key.Plus, Key.NumPadAdd -> "PLUS"
        Key.Minus, Key.NumPadSubtract -> "MINUS"
        else -> null
    }

    val selectableKeyNames: List<String> = listOf(
        "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L", "M",
        "N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z",
        "0", "1", "2", "3", "4", "5", "6", "7", "8", "9",
        "F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12",
        "SPACE", "ENTER", "ESC", "DEL", "TAB", "PLUS", "MINUS"
    )

    fun extractKeyPress(event: KeyEvent): Triple<String, Boolean, Pair<Boolean, Boolean>>? {
        if (event.type != KeyEventType.KeyDown) return null
        val name = toCanonicalKeyName(event.key) ?: return null
        return Triple(name, event.isCtrlPressed, event.isShiftPressed to event.isAltPressed)
    }
}
