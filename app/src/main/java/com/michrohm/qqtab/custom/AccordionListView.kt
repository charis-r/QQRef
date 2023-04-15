package com.michrohm.qqtab.custom

import android.annotation.SuppressLint
import android.content.Context
import android.widget.ImageView
import com.michrohm.qqtab.R

@SuppressLint("ViewConstructor")
open class AccordionListView (context: Context, private val resId: Int) : ExpandableView(context) {
    override fun getLayoutResId(): Int = resId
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
