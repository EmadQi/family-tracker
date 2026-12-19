package io.github.emadqi.familytracker.ui

import io.github.emadqi.familytracker.data.Codec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class HobbyIconsTest {
    @Test fun everyDefaultHobbyHasAnIcon() {
        Codec.HOBBIES.forEach { assertNotNull("no icon for $it", hobbyIcon(it)) }
    }

    @Test fun nameComesWithoutTheEmoji() {
        assertEquals("كرة قدم", hobbyIcon("⚽ كرة قدم")!!.second)
        assertEquals("مشي وجري", hobbyIcon("🏃 مشي وجري")!!.second)
    }

    @Test fun customEmojiStaysSystemEmoji() {
        assertNull(hobbyIcon("🧗 تسلق"))
        assertNull(hobbyIcon("تسلق"))
    }
}
