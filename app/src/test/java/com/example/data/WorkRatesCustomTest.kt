package com.example.data

import org.junit.Assert.*
import org.junit.Test

class WorkRatesCustomTest {
    @Test fun kaniDefaultsTo900AndSupportsOverrides() {
        assertTrue("Kani" in WorkRates.types)
        assertEquals(900.0,WorkRates.rate("Kani",null,1000.0),0.001)
        assertEquals(950.0,WorkRates.rate("Kani",mapOf("Kani" to 950.0),1000.0),0.001)
        assertEquals(450.0,WorkRates.bill(30,900.0),0.001)
        assertEquals("hr",WorkRates.unit("Kani"))
    }

    @Test fun customNameIsStoredAsActualWorkType() {
        val name=WorkRates.resolveType(WorkRates.CUSTOM,"  Leveling  ")!!
        assertEquals("Leveling",name)
        assertEquals(WorkRates.CUSTOM,WorkRates.selectionFor(name))
        assertEquals("Leveling",WorkRates.customNameFor(name))
        assertEquals(1100.0,WorkRates.rate(name,null,1100.0),0.001)
        assertEquals("hr",WorkRates.unit(name))
        assertTrue(WorkRates.validNewType(name))
    }

    @Test fun customCannotMasqueradeAsPresetOrBeBlank() {
        assertNull(WorkRates.resolveType(WorkRates.CUSTOM,""))
        assertNull(WorkRates.resolveType(WorkRates.CUSTOM," trolley "))
        assertNull(WorkRates.resolveType(WorkRates.CUSTOM,"Kani"))
        assertNull(WorkRates.resolveType(WorkRates.CUSTOM,"custom"))
        assertNull(WorkRates.resolveType(WorkRates.CUSTOM,"x".repeat(81)))
        assertEquals("Kani",WorkRates.resolveType("Kani","ignored"))
        assertEquals("Trolley",WorkRates.resolveType("Trolley","ignored"))
    }

    @Test fun oldCustomIsEditableWithoutForcingRename() {
        assertEquals("Custom",WorkRates.resolveType(WorkRates.CUSTOM,"","Custom"))
        assertEquals("Jutai",WorkRates.resolveType(WorkRates.CUSTOM,"Jutai","Custom"))
        assertFalse(WorkRates.validNewType("Custom"))
        assertEquals(WorkRates.CUSTOM,WorkRates.selectionFor("Old manual work"))
        assertEquals("Old manual work",WorkRates.customNameFor("Old manual work"))
    }
}
