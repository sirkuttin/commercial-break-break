package com.commercialbreakbreak.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Services added since an install last chose join its choice once; ones it knew and unticked stay off. */
class NewServicesTest {

    private val tv = tiles.map { it.id }

    @Test
    fun anInstallFromBeforeKnownServicesGetsPrimeVideo() {
        // 0.9.1 kept no known list: it knew its four TV services.
        assertEquals(setOf("primevideo"), ServiceChoice.newServices(tv, null, ServiceChoice.KNOWN_BEFORE_TV))
        val phone = ServiceChoice.phone.map { it.id }
        assertEquals(setOf("primevideo"), ServiceChoice.newServices(phone, null, ServiceChoice.KNOWN_BEFORE_PHONE))
    }

    @Test
    fun aChoiceGetsTheNewServiceAndKeepsWhatWasUnticked() {
        // Chose YouTube and Pluto only (Tubi and Paramount+ unticked): Prime Video joins, the rest stay off.
        val chosen = setOf("youtube", "pluto")
        val new = ServiceChoice.newServices(tv, null, ServiceChoice.KNOWN_BEFORE_TV)
        assertEquals(setOf("youtube", "pluto", "primevideo"), ServiceChoice.withNew(chosen, new))
        // Never chosen (every service shown): stays every service.
        assertNull(ServiceChoice.withNew(null, new))
    }

    @Test
    fun aKnownServiceUntickedLaterIsNotNewAgain() {
        val known = tv.toSet() // noted on the run that added Prime Video
        assertTrue(ServiceChoice.newServices(tv, known, ServiceChoice.KNOWN_BEFORE_TV).isEmpty())
        // The user then unticked Prime Video: nothing puts it back.
        assertEquals(setOf("youtube"), ServiceChoice.withNew(setOf("youtube"), ServiceChoice.newServices(tv, known, ServiceChoice.KNOWN_BEFORE_TV)))
    }

    @Test
    fun theOldListsAreTheServicesBeforePrimeVideo() {
        assertEquals(tv.toSet() - "primevideo", ServiceChoice.KNOWN_BEFORE_TV)
        assertEquals(ServiceChoice.phone.map { it.id }.toSet() - "primevideo", ServiceChoice.KNOWN_BEFORE_PHONE)
    }
}
