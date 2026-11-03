package com.agentlab.bex

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(
            TextView(this).apply {
                text = "BEX\n\n应用骨架已就绪"
                textSize = 22f
                gravity = Gravity.CENTER
            },
        )
    }
}
