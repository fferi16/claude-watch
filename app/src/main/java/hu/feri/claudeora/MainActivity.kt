package hu.feri.claudeora

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.ScrollView

/** Főképernyő: görgethető műszerfal (StatusView); koppintásra / megnyitáskor frissít. */
class MainActivity : Activity() {
    private lateinit var view: StatusView
    private lateinit var scroll: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        view = StatusView(this).apply {
            setOnClickListener { refresh() }
            setOnLongClickListener { startActivity(android.content.Intent(this@MainActivity, LoginActivity::class.java)); true }
        }
        scroll = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            isVerticalScrollBarEnabled = true
            addView(view)
            isFocusableInTouchMode = true          // forgó kerettel is görgethető
        }
        setContentView(scroll)
        scroll.requestFocus()
        scroll.post { scroll.scrollTo(0, 0) }      // mindig a tetejéről induljon
        Engine.schedulePeriodic(applicationContext)
        Store.importIfPresent(applicationContext)
        if (!Store.hasToken(this)) startActivity(android.content.Intent(this, LoginActivity::class.java))
    }

    override fun onResume() {
        super.onResume()
        show()
        if (Store.hasToken(this)) refresh()
    }

    private fun show() {
        view.usage = Store.usage(this)
        view.error = Store.error(this)
        view.jumping = Store.jumpUntilMs(this) > System.currentTimeMillis()
        view.invalidate()
    }

    private fun refresh() {
        view.loading = true; view.invalidate()
        Thread {
            Engine.refreshNow(applicationContext)
            runOnUiThread { view.loading = false; show() }
        }.start()
    }
}
