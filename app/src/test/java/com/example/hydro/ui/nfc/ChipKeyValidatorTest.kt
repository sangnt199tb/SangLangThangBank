package com.example.hydro.ui.nfc

import com.example.hydro.data.ekyc.ChipAccessKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChipKeyValidatorTest {

    @Test
    fun validateIdNumber_needs12Digits() {
        assertNull(ChipKeyValidator.validateIdNumber("001095012345"))
        assertEquals("Vui lòng nhập số CCCD.", ChipKeyValidator.validateIdNumber(""))
        assertNotNull(ChipKeyValidator.validateIdNumber("00109501234"))
        assertNotNull(ChipKeyValidator.validateIdNumber("00109501234A"))
    }

    @Test
    fun isValidDate_checksCalendar() {
        assertTrue(ChipKeyValidator.isValidDate("15051995"))
        assertTrue(ChipKeyValidator.isValidDate("29022000")) // 2000 là năm nhuận
        assertFalse(ChipKeyValidator.isValidDate("29021900")) // 1900 không nhuận
        assertFalse(ChipKeyValidator.isValidDate("31042020")) // tháng 4 có 30 ngày
        assertFalse(ChipKeyValidator.isValidDate("15131995"))
        assertFalse(ChipKeyValidator.isValidDate("1505199"))
    }

    @Test
    fun validateDate_usesLabel() {
        assertEquals("Vui lòng nhập ngày sinh.", ChipKeyValidator.validateDate("", "Ngày sinh"))
        assertEquals("Ngày hết hạn không hợp lệ.", ChipKeyValidator.validateDate("32012030", "Ngày hết hạn"))
        assertNull(ChipKeyValidator.validateDate("15052035", "Ngày hết hạn"))
    }

    @Test
    fun digitsOnly_filtersAndLimits() {
        assertEquals("15051995", ChipKeyValidator.digitsOnly("15/05/1995 99", 8))
    }

    @Test
    fun formatDateInput_addsSlashes() {
        assertEquals("", ChipKeyValidator.formatDateInput(""))
        assertEquals("15", ChipKeyValidator.formatDateInput("15"))
        assertEquals("15/0", ChipKeyValidator.formatDateInput("150"))
        assertEquals("15/05/1995", ChipKeyValidator.formatDateInput("15051995"))
    }

    @Test
    fun chipKeyFromOcrMustBeComplete() {
        assertTrue(ChipAccessKey("001095012345", "15051995", "15052035").isUsable())
        assertFalse(ChipAccessKey("", "15051995", "15052035").isUsable())
        assertFalse(ChipAccessKey("001095012345", "", "15052035").isUsable())
        assertFalse(ChipAccessKey("001095012345", "15051995", "").isUsable())
        assertFalse((null as ChipAccessKey?).isUsable())
    }
}
