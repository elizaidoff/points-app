package com.elizaidoff.kal.ui

import android.os.Bundle
import android.widget.TextView
import androidx.activity.ComponentActivity

/** Shown by Health Connect: what the app reads and why. */
class HealthPrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            setPadding(48, 96, 48, 48)
            textSize = 18f
            text = "קל קורא מ-Health Connect רק צעדים, אימונים וקלוריות פעילות, כדי לחשב נקודות פעילות. " +
                "הנתונים נשמרים רק בטלפון שלך ולא נשלחים לשום מקום."
        })
    }
}
