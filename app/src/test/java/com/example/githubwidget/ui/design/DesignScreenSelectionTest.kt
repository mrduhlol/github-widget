package com.example.githubwidget.ui.design

import com.example.githubwidget.design.WidgetLayout
import com.example.githubwidget.ui.components.PreviewSize
import com.example.githubwidget.widget.WidgetKind
import org.junit.Assert.assertEquals
import org.junit.Test

class DesignScreenSelectionTest {

    @Test
    fun `profile placement status covers both preview orientations`() {
        assertEquals(
            setOf(WidgetKind.PROFILE, WidgetKind.PORTRAIT_PROFILE),
            editorWidgetKinds(WidgetLayout.PROFILE, PreviewSize.PORTRAIT),
        )
        assertEquals(
            setOf(WidgetKind.PROFILE, WidgetKind.PORTRAIT_PROFILE),
            editorWidgetKinds(WidgetLayout.PROFILE, PreviewSize.WIDE),
        )
    }

    @Test
    fun `other layouts keep their single placement provider`() {
        assertEquals(
            setOf(WidgetKind.REVIEW_QUEUE),
            editorWidgetKinds(WidgetLayout.REVIEW_QUEUE, PreviewSize.PORTRAIT),
        )
    }
}
