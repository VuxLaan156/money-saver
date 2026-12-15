package com.example.myapplication.expense.ui.common

import com.example.myapplication.expense.ui.transaction.TransactionEditorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class VndFormatterAndEditorTest {

    @Test
    fun formatsMaskedAndCompactAmountsCorrectly() {
        assertEquals(VndFormatter.MASKED_AMOUNT, VndFormatter.formatAmount(45_000L, hidden = true))
        assertEquals(VndFormatter.MASKED_AMOUNT, VndFormatter.formatSignedAmount(45_000L, isIncome = false, hidden = true))
        assertEquals(VndFormatter.MASKED_AMOUNT, VndFormatter.formatSignedNet(700_000L, hidden = true))

        assertEquals("0", VndFormatter.formatCompactVnd(0L))
        assertEquals("45k", VndFormatter.formatCompactVnd(45_000L))
        assertEquals("1,5tr", VndFormatter.formatCompactVnd(1_500_000L))
        assertEquals("2tr", VndFormatter.formatCompactVnd(2_000_000L))
    }

    @Test
    fun formatsThousandSeparatorsForNumericInput() {
        assertEquals("", VndFormatter.formatWithThousandSeparators(""))
        assertEquals("450", VndFormatter.formatWithThousandSeparators("450"))
        assertEquals("45.000", VndFormatter.formatWithThousandSeparators("45000"))
        assertEquals("1.700.000", VndFormatter.formatWithThousandSeparators("1700000"))
        assertEquals("550.50", VndFormatter.formatWithThousandSeparators("550.50"))
    }

    @Test
    fun formatsVietnameseDaySectionHeaders() {
        val today = LocalDate.of(2026, 12, 15)
        assertEquals("Hôm nay · 15/12", VndFormatter.formatDaySectionHeader(today, today))
        assertEquals("Hôm qua · 14/12", VndFormatter.formatDaySectionHeader(today.minusDays(1), today))
        assertEquals("Chủ nhật, 13/12/2026", VndFormatter.formatDaySectionHeader(today.minusDays(2), today))
    }

    @Test
    fun editorRejectsDecimalsAndZeroAndParsesValidVndIntegers() {
        assertNull(TransactionEditorViewModel.parsePositiveVndInteger(""))
        assertNull(TransactionEditorViewModel.parsePositiveVndInteger("0"))
        assertNull(TransactionEditorViewModel.parsePositiveVndInteger("-45000"))
        assertNull(TransactionEditorViewModel.parsePositiveVndInteger("550.50"))
        assertEquals(55_000L, TransactionEditorViewModel.parsePositiveVndInteger("55000"))
        assertEquals(1_250_000L, TransactionEditorViewModel.parsePositiveVndInteger("1.250.000"))
    }
}
