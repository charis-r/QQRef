package com.michrohm.qqtab.custom

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.LinearLayout

/**Vertical accordion layout
 * Allows adding ExpandableViews and handles the state of the views on click*/
class AccordionLayout: LinearLayout, OnExpandableViewClickListener {

    /**List of views added to the Accordion*/
    val viewList = arrayListOf<ExpandableView>()

    constructor(context: Context) : super(context) { init() }

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs) { init() }

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr) { init() }

    /**Initializes the layout. Defines its orientation*/
    private fun init() { orientation = VERTICAL }

    /**Overrides the base addView method to allow adding ExpendableViews only
     * Trying to add a different view will result in error
     * @throws InvalidViewAdded */
    override fun addView(child: View?) {
        if (child is ExpandableView) super.addView(child)
        else throw InvalidViewAdded("You can only add ExpandableViews to the AccordionLayout")
    }

    /**Adds a single view to the accordion
     * @param view - ExpandableView to add in the accordion*/
    fun addCustomView(view : ExpandableView) {
        view.init()
        viewList.add(view)
        view.addClickListener(this)
        addView(view)
        view.onExpandableViewAdded(view)
    }

    /**Handles click on ExpandableView. It expands or collapses the clicked view according to its state
     * and collapses all other views
     * @param expandableView - ExpandableView that was clicked*/
    override fun onExpandableViewClicked(expandableView: ExpandableView) {
        viewList.forEach { if (it != expandableView && it.isExpanded()) it.collapse() }
        if (!expandableView.isExpanded()) expandableView.expand()
        else expandableView.collapse()
    }

}