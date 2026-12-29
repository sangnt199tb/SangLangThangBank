package com.example.hydro.ui.history

import com.example.hydro.data.api.AccountEntryItem
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class HistoryFormatTest {

    private val today: Calendar = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 1, 9, 0) }

    @Test
    fun dayLabels() {
        assertEquals("Hôm nay", dayLabel("01/11/2026", today))
        // Qua tháng: hôm qua của 01/11 là 31/10
        assertEquals("Hôm qua", dayLabel("31/10/2026", today))
        assertEquals("15/10/2026", dayLabel("15/10/2026", today))
        assertEquals("—", dayLabel("", today))
    }

    @Test
    fun entryBecomesHistoryItem() {
        val item = AccountEntryItem("DEBIT", 500_000, 1_500_000, "TRANSFER", "Tra tien an trua", "1508196868",
            "TRAN THI DAO", "FT1", "01/11/2026 08:30").toHistoryItem(today)

        assertEquals("Chuyển tới TRAN THI DAO", item.title)
        assertEquals(-500_000L, item.amount)
        assertEquals("Hôm nay", item.dayLabel)
        assertEquals("08:30", item.time)
        assertEquals("Phí dịch vụ", entryTypeLabel("FEE"))
    }
}
