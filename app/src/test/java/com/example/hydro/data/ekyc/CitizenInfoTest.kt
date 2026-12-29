package com.example.hydro.data.ekyc

import com.example.hydro.data.api.ChipCitizen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CitizenInfoTest {

    private val citizen = ChipCitizen(
        idNumber = "001095012345",
        oldIdNumber = "012345678",
        fullName = "NGUYỄN VĂN AN",
        dateOfBirth = "20/06/1995",
        gender = "MALE",
        nationality = "Việt Nam",
        ethnicity = "Kinh",
        religion = "Không",
        placeOfOrigin = "Thái Bình",
        placeOfResidence = "Hà Nội",
        personalIdentification = "Nốt ruồi",
        issueDate = "01/07/2024",
        expiryDate = "15/05/2035",
        fatherName = "NGUYỄN VĂN B",
        motherName = "TRẦN THỊ C",
    )

    @Test
    fun toCitizenInfo_mapsEveryField() {
        val info = citizen.toCitizenInfo(portrait = null)

        assertEquals("001095012345", info.idNumber)
        assertEquals("012345678", info.oldIdNumber)
        assertEquals("NGUYỄN VĂN AN", info.fullName)
        assertEquals("20/06/1995", info.dateOfBirth)
        assertEquals("Việt Nam", info.nationality)
        assertEquals("Kinh", info.ethnicity)
        assertEquals("Không", info.religion)
        assertEquals("Thái Bình", info.placeOfOrigin)
        assertEquals("Hà Nội", info.placeOfResidence)
        assertEquals("Nốt ruồi", info.personalIdentification)
        assertEquals("01/07/2024", info.issueDate)
        assertEquals("15/05/2035", info.expiryDate)
        assertEquals("NGUYỄN VĂN B", info.fatherName)
        assertEquals("TRẦN THỊ C", info.motherName)
    }

    @Test
    fun toCitizenInfo_showsGenderLikeTheCard() {
        assertEquals("Nam", citizen.toCitizenInfo(null).gender)
        assertEquals("Nữ", citizen.copy(gender = "FEMALE").toCitizenInfo(null).gender)
    }

    @Test
    fun toCitizenInfo_missingFieldsBecomeEmpty() {
        val info = citizen.copy(expiryDate = null, placeOfOrigin = null, oldIdNumber = null).toCitizenInfo(null)

        assertEquals("", info.expiryDate)
        assertEquals("", info.placeOfOrigin)
        assertNull(info.oldIdNumber)
    }
}
