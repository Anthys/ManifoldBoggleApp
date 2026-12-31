package com.example.boogleapp

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * Apps targeting Android 15+ are drawn edge-to-edge (behind the status and navigation bars).
 * Pads the content so nothing sits under the system bars. If [topView] is given (e.g. a toolbar),
 * it receives the top inset so its background extends under the status bar.
 */
fun Activity.applySystemBarInsets(topView: View? = null) {
    val root = findViewById<ViewGroup>(android.R.id.content).getChildAt(0) ?: return
    val topBase = topView?.paddingTop ?: 0
    ViewCompat.setOnApplyWindowInsetsListener(root) { _, windowInsets ->
        val bars = windowInsets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        if (topView != null) {
            root.updatePadding(left = bars.left, right = bars.right, bottom = bars.bottom)
            topView.updatePadding(top = topBase + bars.top)
        } else {
            root.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
        }
        windowInsets
    }
}
