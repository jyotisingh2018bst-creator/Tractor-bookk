package com.example.data

import org.junit.Assert.*
import org.junit.Test

class BighaBillingTest {
    @Test fun fractionalBighaAndUnchangedOtherUnits() {
        assertEquals(750.0, WorkRates.bill(0,500.0,areaBigha=1.5),0.001)
        assertEquals(1000.0, WorkRates.bill(0,800.0,areaBigha=1.25),0.001)
        assertEquals(1350.0, WorkRates.bill(90,900.0),0.001)
        assertEquals(2400.0, WorkRates.bill(0,800.0,3),0.001)
    }
    @Test fun quantitiesAreMutuallyExclusive() {
        assertTrue(WorkRates.validQuantity("Cultivator",0,0,1.5))
        assertFalse(WorkRates.validQuantity("Cultivator",60,0,1.5))
        assertFalse(WorkRates.validQuantity("Trolley",0,0,1.5))
        assertFalse(WorkRates.validQuantity("Trolley",0,2,1.0))
        assertTrue(WorkRates.validQuantity("Trolley",0,2,0.0))
        assertTrue(WorkRates.validQuantity("Trolley",60,0,0.0,allowLegacy=true))
        assertFalse(WorkRates.validQuantity("Kani",0,0,Double.NaN))
        assertFalse(WorkRates.validQuantity("Kani",0,0,-1.0))
        assertEquals("bigha",WorkRates.unit("Kani",true))
        assertEquals("trolley",WorkRates.unit("Trolley",true))
    }
    @Test fun languageAliasesAndFallback() {
        val map=AppLanguages.parse(sequenceOf("Save entry~Save|सेव|सहेजीं|সংরক্ষণ|जतन|સાચવો|ਸੰਭਾਲੋ|சேமி|సేవ్|ಉಳಿಸಿ|സേവ്|ସେଭ୍"))
        assertEquals(12,AppLanguages.names.size)
        assertEquals("सेव",AppLanguages.translate(map,"Save","hi"))
        assertEquals("সংরক্ষণ",AppLanguages.translate(map,"Save","bn"))
        assertEquals("Save entry",AppLanguages.translate(map,"Save","en"))
        assertEquals("Farmer's name",AppLanguages.translate(map,"Farmer's name","hi"))
    }
}
