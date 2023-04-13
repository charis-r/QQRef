package com.michrohm.qqtab.asmaulhusna

import android.content.Context
import android.widget.ImageView
import com.michrohm.qqtab.R
import com.michrohm.qqtab.quran.ui.custom.ExpandableView

open class AsmaView (context: Context) : ExpandableView(context) {

    override fun getLayoutResId(): Int = R.layout.asma_layout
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
