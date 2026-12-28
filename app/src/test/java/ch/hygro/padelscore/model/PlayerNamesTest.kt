package ch.hygro.padelscore.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerNamesTest {

    @Test
    fun sanitizeTrimsControlCharactersAndCapsLength() {
        assertEquals("Colin", PlayerNames.sanitize("  Colin  "))
        assertEquals("Anna Maria", PlayerNames.sanitize("Anna\n\tMaria"))
        assertEquals(PlayerNames.MAX_NAME_LENGTH, PlayerNames.sanitize("abcdefghijklmnopqrstuvwxyz").length)
    }

    @Test
    fun sanitizedKeepsEachSlotSeparate() {
        val names = PlayerNames.sanitized("Me", "Partner", "Alex", "Ben\n")
        assertEquals("Me", names.us1)
        assertEquals("Partner", names.us2)
        assertEquals("Alex", names.opponent1)
        assertEquals("Ben", names.opponent2)
        assertEquals("Ben", names.nameFor(PlayerSlot.OPPONENT_2))
    }

    @Test
    fun emptySlotFallsBack() {
        val names = PlayerNames()
        assertEquals("", names.nameFor(PlayerSlot.US_1))
        assertEquals("", names.nameFor(PlayerSlot.OPPONENT_1))
        assertEquals("I", names.serveIndicatorLabels().getValue(PlayerSlot.US_1))
        assertEquals("P", names.serveIndicatorLabels().getValue(PlayerSlot.US_2))
        assertEquals("1", names.serveIndicatorLabels().getValue(PlayerSlot.OPPONENT_1))
        assertEquals("2", names.serveIndicatorLabels().getValue(PlayerSlot.OPPONENT_2))
    }

    @Test
    fun uniqueInitialsAreUsedForServeIndicators() {
        val names = PlayerNames.sanitized("Colin", "Marc", "Alex", "Ben")
        val labels = names.serveIndicatorLabels()
        assertEquals("C", labels.getValue(PlayerSlot.US_1))
        assertEquals("M", labels.getValue(PlayerSlot.US_2))
        assertEquals("A", labels.getValue(PlayerSlot.OPPONENT_1))
        assertEquals("B", labels.getValue(PlayerSlot.OPPONENT_2))
    }

    @Test
    fun duplicateInitialsAreExtendedToTwoCharacters() {
        val names = PlayerNames.sanitized("Alex", "Anna", "Ben", "Colin")
        val labels = names.serveIndicatorLabels()
        assertEquals("AL", labels.getValue(PlayerSlot.US_1))
        assertEquals("AN", labels.getValue(PlayerSlot.US_2))
        assertEquals("B", labels.getValue(PlayerSlot.OPPONENT_1))
        assertEquals("C", labels.getValue(PlayerSlot.OPPONENT_2))
    }

    @Test
    fun twoWordNamesUseTheirInitialsWhenNeeded() {
        val names = PlayerNames.sanitized("Alex", "Anna Maria", "Ben", "Colin")
        val labels = names.serveIndicatorLabels()
        assertEquals("AL", labels.getValue(PlayerSlot.US_1))
        assertEquals("AM", labels.getValue(PlayerSlot.US_2))
    }

    @Test
    fun identicalNamesUseInitialPlusPosition() {
        val names = PlayerNames.sanitized("Alex", "Alex", "Ben", "Colin")
        val labels = names.serveIndicatorLabels()
        assertEquals("A1", labels.getValue(PlayerSlot.US_1))
        assertEquals("A2", labels.getValue(PlayerSlot.US_2))
        assertEquals("B", labels.getValue(PlayerSlot.OPPONENT_1))
        assertEquals("C", labels.getValue(PlayerSlot.OPPONENT_2))
    }

    @Test
    fun partialCollisionWithDefaultMarkerIsResolvedWithTwoChars() {
        val names = PlayerNames.sanitized("Paul", "", "", "")
        val labels = names.serveIndicatorLabels()
        assertEquals("PA", labels.getValue(PlayerSlot.US_1))
        assertEquals("P", labels.getValue(PlayerSlot.US_2))
        assertEquals("1", labels.getValue(PlayerSlot.OPPONENT_1))
        assertEquals("2", labels.getValue(PlayerSlot.OPPONENT_2))
    }

    @Test
    fun labelsAreAlwaysUniqueForSlipperyInputs() {
        val names = PlayerNames.sanitized("A", "A", "A B", "A")
        val labels = names.serveIndicatorLabels()
        assertEquals(4, labels.values.toSet().size)
    }
}
