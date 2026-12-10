package com.swp81x.nrsuite.core.portal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlTemplateStoreTest {
    @Test
    fun `preserves the original template filename`() {
        assertEquals(
            "landing-page.html",
            HtmlTemplateStore.normalizeHtmlTemplateName("primary:Download/landing-page.html"),
        )
        assertEquals(
            "captive portal.htm",
            HtmlTemplateStore.normalizeHtmlTemplateName("captive portal.htm"),
        )
    }

    @Test
    fun `adds an html extension when the source has none`() {
        assertEquals(
            "login.html",
            HtmlTemplateStore.normalizeHtmlTemplateName("login"),
        )
        assertEquals(
            "template.html",
            HtmlTemplateStore.normalizeHtmlTemplateName("   "),
        )
    }

    @Test
    fun `accepts only managed html template extensions`() {
        assertTrue(HtmlTemplateStore.isHtmlTemplateFileName("login.html"))
        assertTrue(HtmlTemplateStore.isHtmlTemplateFileName("LOGIN.HTM"))
        assertFalse(HtmlTemplateStore.isHtmlTemplateFileName("capture.pcap"))
        assertFalse(HtmlTemplateStore.isHtmlTemplateFileName("wordlist.txt"))
        assertFalse(HtmlTemplateStore.isHtmlTemplateFileName(null))
    }
}
