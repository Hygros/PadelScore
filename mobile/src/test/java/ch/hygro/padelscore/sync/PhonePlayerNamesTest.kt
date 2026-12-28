package ch.hygro.padelscore.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class PhonePlayerNamesTest {

    @Test
    fun sanitizeCollapsesWhitespaceAndCapsLength() {
        assertEquals("Colin", PhonePlayerNames.sanitize("  Colin  "))
        assertEquals("Anna Maria", PhonePlayerNames.sanitize("Anna\n\tMaria"))
        assertEquals(
            PhonePlayerNames.MAX_LENGTH,
            PhonePlayerNames.sanitize("abcdefghijklmnopqrstuvwxyz").length
        )
    }
}
