package com.jmcomiccu.feature.agreement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgreementTest {
    @Test
    fun phraseMustMatchExactlyApartFromWhitespaceAndCase() {
        assertTrue(matchesAgreementPhrase("我已阅读并同意", "我已阅读并同意"))
        assertTrue(matchesAgreementPhrase("  我已阅读 并同意 ", "我已阅读并同意"))
        assertTrue(matchesAgreementPhrase("i have read and AGREE", "I have read and agree"))
        assertFalse(matchesAgreementPhrase("我已阅读", "我已阅读并同意"))
        assertFalse(matchesAgreementPhrase("我已阅读并同意。", "我已阅读并同意"))
        assertFalse(matchesAgreementPhrase("", "我已阅读并同意"))
        assertFalse(matchesAgreementPhrase("   ", "   "))
    }

    @Test
    fun documentsSplitIntoHeadingsAndBodies() {
        val sections = parseAgreementSections("第一节\n正文一\n\n第二节\n正文二\n第二行\n\n\n")

        assertEquals(
            listOf(
                AgreementSection("第一节", "正文一"),
                AgreementSection("第二节", "正文二\n第二行"),
            ),
            sections,
        )
    }
}
