package com.michrohm.qqtab.custom

import android.content.Context
import androidx.constraintlayout.widget.ConstraintLayout
import com.michrohm.qqtab.R

open class LauncherButton(context: Context, resId: Int) : ConstraintLayout(context) {
    val resId = resId
    fun getLayoutResId(): Int = resId
    fun getRootViewId() : Int = R.id.parent
}