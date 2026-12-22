package app.nyagro

import android.app.Activity
import android.os.Bundle
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView

/** Plain (no Compose) screen that shows the crash trace so it can be selected, copied and sent. */
class CrashReportActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val tv = TextView(this)
        tv.text = "Nyagro crashed. Select all, copy and send this text:\n\n" + (intent.getStringExtra("trace") ?: "")
        tv.textSize = 11f
        tv.setPadding(pad, pad * 3, pad, pad)
        tv.setTextIsSelectable(true)
        val sv = ScrollView(this)
        sv.addView(tv, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(sv)
    }
}
