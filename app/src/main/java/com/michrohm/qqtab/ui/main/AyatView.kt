package com.michrohm.qqtab.ui.main

import android.content.Context
import android.util.AttributeSet
import android.widget.ImageView
import android.widget.TextView
import com.michrohm.qqtab.Bookmark
import com.michrohm.qqtab.R
import com.michrohm.qqtab.ui.custom.ExpandableView

open class AyatView(context: Context) : ExpandableView(context) {
    private lateinit var bm : Bookmark

    constructor(context: Context,attrs: AttributeSet ):this(context) {

    }
    constructor(context: Context, bookmark: Bookmark) : this(context) {
        this.bm = bookmark
    }
    override fun getLayoutResId(): Int = R.layout.ayat_layout
    override fun getRootViewId() : Int = R.id.parent
    override fun getExpandableViewId(): Int = R.id.expandable
    override fun getClickableViewId(): Int = R.id.root
    override fun onExpandableViewAdded(view: ExpandableView) {

    }

    override fun expand() {
        super.expand()
        findViewById<ImageView>(R.id.arrow).animate().rotation(0f).start()
    }

    override fun collapse() {
        super.collapse()
        findViewById<ImageView>(R.id.arrow).animate().rotationBy(-90f).start()

    }

}
