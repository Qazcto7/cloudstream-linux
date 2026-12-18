package android.app

import android.content.Context
import android.view.View

open class Activity : Context() {
    open fun isFinishing(): Boolean = false
    open fun isDestroyed(): Boolean = false
    open fun finish() = Unit
    open fun runOnUiThread(action: Runnable) {
        action.run()
    }

    open fun findViewById(id: Int): View? = null
    open fun setContentView(view: View?) = Unit
    open fun setContentView(layoutResID: Int) = Unit
    open fun setTitle(title: CharSequence?) = Unit
    open fun setTitle(titleResId: Int) = Unit
    open fun setResult(resultCode: Int) = Unit
    open fun getIntent(): android.content.Intent = android.content.Intent()
}
