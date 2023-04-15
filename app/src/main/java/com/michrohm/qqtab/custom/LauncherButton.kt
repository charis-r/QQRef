package com.michrohm.qqtab.custom

import android.annotation.SuppressLint
import android.content.Context
import androidx.constraintlayout.widget.ConstraintLayout
import com.michrohm.qqtab.R

@SuppressLint("ViewConstructor")
open class LauncherButton(context: Context, private val resId: Int) : ConstraintLayout(context) {
    fun getLayoutResId(): Int = resId
    fun getRootViewId() : Int = R.id.parent
}