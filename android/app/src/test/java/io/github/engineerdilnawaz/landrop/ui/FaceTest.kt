package io.github.engineerdilnawaz.landrop.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FaceTest {
    // A laptop and this phone must draw a device with the same animal; the expected indexes come from avatars.tsx's defaultAvatar.
    @Test fun picksTheLaptopsFace() {
        assertEquals(12, faceIndex("e3b0c44298fc1c149afbf4c8996fb924"))
        assertEquals(19, faceIndex("Emu Phone"))
        // Hashed by UTF-16 unit, as JavaScript does, so accents and emoji agree too.
        assertEquals(8, faceIndex("héllo 👋"))
    }
}
