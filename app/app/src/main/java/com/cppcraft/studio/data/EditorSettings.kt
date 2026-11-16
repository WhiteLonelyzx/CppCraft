package com.cppcraft.studio.data

import android.content.SharedPreferences

data class EditorSettings(
    val fontSize: Float = 14f,
    val showLineNumbers: Boolean = true,
    val autoIndent: Boolean = true,
    val autoCloseBrackets: Boolean = true,
    val darkTheme: Boolean = true,
    val themeMode: String = "dark",
    val autoFixPunctuation: Boolean = true,
    val hideSoftKeyboardWithHardware: Boolean = false,
    /** auto / on / off — desktop layout tuned for mouse and trackpad */
    val desktopMode: String = "auto",
    /** Run the PTY terminal through su (requires root). */
    val terminalRoot: Boolean = false,
    /** system / zh / en */
    val language: String = "system",
    /** debug / release */
    val buildProfile: String = "debug",
    val wordWrap: Boolean = false,
    /** Save the active file shortly after edits stop. */
    val autoSave: Boolean = true,
    /** Run clang-format after each save. */
    val formatOnSave: Boolean = false,
    /** auto / soft / hardware */
    val keyboardMode: String = "auto",
    val mirrorIndex: Int = 0,
    val tabWidth: Int = 4,
    val liveSyntaxCheck: Boolean = true,
    val formatStyle: String = "LLVM",
) {
    fun save(prefs: SharedPreferences) {
        prefs.edit()
            .putFloat("fontSize", fontSize)
            .putBoolean("showLineNumbers", showLineNumbers)
            .putBoolean("autoIndent", autoIndent)
            .putBoolean("autoCloseBrackets", autoCloseBrackets)
            .putBoolean("darkTheme", darkTheme)
            .putString("themeMode", themeMode)
            .putBoolean("autoFixPunctuation", autoFixPunctuation)
            .putBoolean("hideSoftKeyboardWithHardware", hideSoftKeyboardWithHardware)
            .putString("desktopMode", desktopMode)
            .putBoolean("terminalRoot", terminalRoot)
            .putString("language", language)
            .putString("buildProfile", buildProfile)
            .putBoolean("wordWrap", wordWrap)
            .putBoolean("autoSave", autoSave)
            .putBoolean("formatOnSave", formatOnSave)
            .putString("keyboardMode", keyboardMode)
            .putInt("mirrorIndex", mirrorIndex)
            .putInt("tabWidth", tabWidth)
            .putBoolean("liveSyntaxCheck", liveSyntaxCheck)
            .putString("formatStyle", formatStyle)
            .apply()
    }

    companion object {
        fun load(prefs: SharedPreferences): EditorSettings {
            // v2: soft keyboard is allowed by default even when a hardware keyboard is attached.
            val keyboardVersion = prefs.getInt("keyboardVersion", 1)
            val hideWithHardware = if (keyboardVersion < 2) {
                prefs.edit().putBoolean("hideSoftKeyboardWithHardware", false).putInt("keyboardVersion", 2).apply()
                false
            } else {
                prefs.getBoolean("hideSoftKeyboardWithHardware", false)
            }
            return EditorSettings(
            fontSize = prefs.getFloat("fontSize", 14f),
            showLineNumbers = prefs.getBoolean("showLineNumbers", true),
            autoIndent = prefs.getBoolean("autoIndent", true),
            autoCloseBrackets = prefs.getBoolean("autoCloseBrackets", true),
            darkTheme = prefs.getBoolean("darkTheme", true),
            themeMode = prefs.getString("themeMode", "dark") ?: "dark",
            autoFixPunctuation = prefs.getBoolean("autoFixPunctuation", true),
            hideSoftKeyboardWithHardware = hideWithHardware,
            desktopMode = prefs.getString("desktopMode", "auto") ?: "auto",
            terminalRoot = prefs.getBoolean("terminalRoot", false),
            language = prefs.getString("language", "system") ?: "system",
            buildProfile = prefs.getString("buildProfile", "debug") ?: "debug",
            wordWrap = prefs.getBoolean("wordWrap", false),
            autoSave = prefs.getBoolean("autoSave", true),
            formatOnSave = prefs.getBoolean("formatOnSave", false),
            keyboardMode = prefs.getString("keyboardMode", "auto") ?: "auto",
            mirrorIndex = prefs.getInt("mirrorIndex", 0),
            tabWidth = prefs.getInt("tabWidth", 4),
            liveSyntaxCheck = prefs.getBoolean("liveSyntaxCheck", true),
            formatStyle = prefs.getString("formatStyle", "LLVM") ?: "LLVM",
        )
        }
    }
}
