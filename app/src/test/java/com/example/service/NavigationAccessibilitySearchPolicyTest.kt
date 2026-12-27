package com.example.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationAccessibilitySearchPolicyTest {

    private fun node(
        viewId: String? = null,
        text: String? = null,
        contentDescription: String? = null,
        hint: String? = null,
        editable: Boolean = false,
        clickable: Boolean = false,
        visible: Boolean = true,
        enabled: Boolean = true
    ) = NavigationAccessibilityNodeDescriptor(
        viewId = viewId,
        text = text,
        contentDescription = contentDescription,
        hint = hint,
        editable = editable,
        clickable = clickable,
        visibleToUser = visible,
        enabled = enabled
    )

    @Test
    fun identifiesSearchInputByResourceId() {
        val nodes = listOf(
            node(viewId = "org.rajman:id/search_editText", editable = true),
            node(viewId = "org.rajman:id/map_label", text = "Map")
        )
        assertEquals(0, NavigationAccessibilitySearchPolicy.findSearchInputIndex(nodes))
    }

    @Test
    fun identifiesPersianSearchHintWithZeroWidthJoiner() {
        val nodes = listOf(
            node(hint = "جست‌وجو در نقشه", editable = true),
            node(hint = "نام مکان", editable = true)
        )
        assertEquals(0, NavigationAccessibilitySearchPolicy.findSearchInputIndex(nodes))
    }

    @Test
    fun doesNotTreatAnUnlabelledEditTextAsTheSearchField() {
        val nodes = listOf(node(hint = "نام مقصد", editable = true))
        assertNull(NavigationAccessibilitySearchPolicy.findSearchInputIndex(nodes))
    }

    @Test
    fun ambiguousSearchFieldsAreRejectedInsteadOfChoosingAnArbitraryInput() {
        val nodes = listOf(
            node(viewId = "search_primary", editable = true),
            node(viewId = "search_secondary", editable = true)
        )
        assertNull(NavigationAccessibilitySearchPolicy.findSearchInputIndex(nodes))
    }

    @Test
    fun hiddenOrDisabledSearchInputsAreIgnored() {
        val nodes = listOf(
            node(viewId = "search_hidden", editable = true, visible = false),
            node(viewId = "search_disabled", editable = true, enabled = false),
            node(viewId = "search_visible", editable = true)
        )
        assertEquals(2, NavigationAccessibilitySearchPolicy.findSearchInputIndex(nodes))
    }

    @Test
    fun identifiesOnlyOneClearlyNamedSearchButton() {
        val nodes = listOf(
            node(viewId = "toolbar_search", contentDescription = "Search", clickable = true),
            node(viewId = "my_location", contentDescription = "My location", clickable = true)
        )
        assertEquals(0, NavigationAccessibilitySearchPolicy.findSearchTriggerIndex(nodes))
    }

    @Test
    fun clearSearchControlIsNeverSelectedAsTheSearchTrigger() {
        val nodes = listOf(
            node(viewId = "search_clear", contentDescription = "Clear search", clickable = true)
        )
        assertNull(NavigationAccessibilitySearchPolicy.findSearchTriggerIndex(nodes))
    }

    @Test
    fun duplicateSearchButtonsAreRejected() {
        val nodes = listOf(
            node(contentDescription = "Search", clickable = true),
            node(text = "Search", clickable = true)
        )
        assertNull(NavigationAccessibilitySearchPolicy.findSearchTriggerIndex(nodes))
    }

    @Test
    fun onlyKnownRegionalProviderPackagesCanUseTheAccessibilityBridge() {
        assertTrue(
            NavigationAccessibilitySearchPolicy.supportsSearchPackage(
                "org.rajman.neshan.traffic.tehran.navigator"
            )
        )
        assertTrue(NavigationAccessibilitySearchPolicy.supportsSearchPackage("com.baladmaps"))
        assertTrue(NavigationAccessibilitySearchPolicy.supportsSearchPackage("ir.balad.offlinemaps"))
        assertTrue(!NavigationAccessibilitySearchPolicy.supportsSearchPackage("org.example.maps"))
    }
}
