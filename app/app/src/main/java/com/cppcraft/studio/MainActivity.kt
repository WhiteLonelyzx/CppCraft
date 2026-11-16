package com.cppcraft.studio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.cppcraft.studio.ui.CppCraftApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingAiPrompt = intent?.getStringExtra("ai_prompt")
        enableEdgeToEdge()
        setContent {
            CppCraftApp()
        }
    }

    companion object {
        /** Set from an intent extra; consumed by the UI to drive the AI assistant. */
        @Volatile
        var pendingAiPrompt: String? = null
    }
}
