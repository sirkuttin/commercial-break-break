package com.commercialbreakbreak.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Services on a phone: what each row shows, and what is said when a home-screen shortcut wasn't added. */
class PhoneShortcutsTest {

    @Test
    fun aRowShowsWhereTheServiceIs() {
        assertEquals(ServiceChoice.PhoneState.OFF, ServiceChoice.phoneState(on = false, pinned = false, pinSupported = true))
        // Off wins over a shortcut the launcher still lists (it is disabled as the service is turned off).
        assertEquals(ServiceChoice.PhoneState.OFF, ServiceChoice.phoneState(on = false, pinned = true, pinSupported = true))
        assertEquals(ServiceChoice.PhoneState.ON_HOME_SCREEN, ServiceChoice.phoneState(on = true, pinned = true, pinSupported = true))
        assertEquals(ServiceChoice.PhoneState.NOT_ON_HOME_SCREEN, ServiceChoice.phoneState(on = true, pinned = false, pinSupported = true))
        // A launcher that takes no shortcuts: no "Add to home screen" to offer.
        assertEquals(ServiceChoice.PhoneState.APP_LIST_ONLY, ServiceChoice.phoneState(on = true, pinned = false, pinSupported = false))
    }

    @Test
    fun nothingIsSaidWhenEveryShortcutWasAdded() {
        assertNull(PinQueue.summary(3, emptyList(), PinQueue.LATER))
        assertNull(PinQueue.summary(0, emptyList(), PinQueue.LATER))
    }

    @Test
    fun aDeclinedShortcutIsNamed() {
        // Services: the row keeps its "Add to home screen", so nothing more is said.
        assertEquals("Tubi wasn't added to your home screen.", PinQueue.summary(1, listOf("Tubi")))
        assertEquals("Added 2 of 3. Not added: Tubi. ${PinQueue.LATER}", PinQueue.summary(3, listOf("Tubi"), PinQueue.LATER))
        assertEquals("None were added to your home screen. ${PinQueue.LATER}", PinQueue.summary(2, listOf("Tubi", "YouTube"), PinQueue.LATER))
        // A toast shows two lines at most: the usual case fits.
        assertTrue(PinQueue.summary(3, listOf("Paramount+"), PinQueue.LATER)!!.length <= 70)
    }

    @Test
    fun aNewPhoneServiceIsTheOneNotKnown() {
        // As NewServicesTest for the choice; on a phone the new one is also what shows "New".
        val known = ServiceChoice.phone.map { it.id }.toSet() - "primevideo"
        assertEquals(setOf("primevideo"), ServiceChoice.newServices(ServiceChoice.phone.map { it.id }, known, ServiceChoice.KNOWN_BEFORE_PHONE))
    }
}
