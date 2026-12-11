package app.nyagro.telegram

import app.nyagro.crypto.ChannelHeader
import app.nyagro.crypto.KeyHierarchy
import app.nyagro.crypto.RecoveryKey
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramHelpersTest {
    @Test fun phoneKeepsSelectedCountry() {
        assertEquals("+8801712345678", PhoneFormat.full("880", "01712345678"))
        assertEquals("+8801712345678", PhoneFormat.full("880", "1712345678"))
        assertEquals("+14155552671", PhoneFormat.full("1", "(415) 555-2671"))
    }

    @Test fun phoneTypedPlusOrDoubleZeroOverrides() {
        assertEquals("+447700900123", PhoneFormat.full("880", "+44 7700 900123"))
        assertEquals("+447700900123", PhoneFormat.full("880", "00447700900123"))
    }

    @Test fun phoneItalyKeepsLeadingZero() {
        assertEquals("+390612345678", PhoneFormat.full("39", "0612345678"))
    }

    @Test fun errorRetryAfter() {
        assertEquals("Too many attempts. Try again in 38 seconds.", ErrorText.friendly(429, "Too Many Requests: retry after 38"))
        assertEquals("Too many attempts. Try again in 5 minutes.", ErrorText.friendly(420, "FLOOD_WAIT_300"))
        assertEquals("2 hours", ErrorText.waitText(5400))
        assertEquals("60 seconds", ErrorText.waitText(60))
        assertEquals("2 minutes", ErrorText.waitText(120))
    }

    @Test fun errorKnownMessages() {
        assertTrue(ErrorText.friendly(400, "PHONE_NUMBER_INVALID").contains("not valid"))
        assertTrue(ErrorText.friendly(400, "PHONE_CODE_INVALID").contains("wrong"))
        assertTrue(ErrorText.friendly(400, "PASSWORD_HASH_INVALID").contains("password"))
        assertEquals("Something odd", ErrorText.friendly(400, "Something odd"))
    }

    @Test fun countriesAreSane() {
        val all = Countries.all()
        assertTrue(all.size > 200)
        assertEquals(all.size, all.map { it.iso }.toSet().size)
        assertTrue(all.all { it.dial.all(Char::isDigit) && it.iso.length == 2 })
        assertEquals("880", Countries.byIso("bd")!!.dial)
        assertEquals("1", Countries.byIso("US")!!.dial)
        assertEquals(4, Countries.byIso("BD")!!.flag.length) // two regional indicator code points
        assertNull(Countries.byIso("ZZ"))
    }

    @Test fun channelHeaderRoundtripAndRecovery() {
        val keys = KeyHierarchy.generate()
        val rk = RecoveryKey.generate()
        val text = ChannelHeader.encode(keys.wrapMasterWithRecovery(rk))
        assertTrue(text.startsWith("NYAGRO1:"))
        val blob = ChannelHeader.decode("  $text\n")
        assertNotNull(blob)
        blob!!
        val back = KeyHierarchy.recoverFromWrapped(RecoveryKey.parse(rk.format()), blob)
        assertArrayEquals(keys.masterKeyBytes(), back.masterKeyBytes())
    }

    @Test fun channelHeaderRejectsOtherText() {
        assertNull(ChannelHeader.decode("hello"))
        assertNull(ChannelHeader.decode("NYAGRO1:@@@"))
    }

    @Test fun recoveryGroupNormalisation() {
        assertEquals("11K0", RecoveryKey.normalizeGroup(" ilko "))
        assertEquals("AB12", RecoveryKey.normalizeGroup("ab-12"))
    }
}
