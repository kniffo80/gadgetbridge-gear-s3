package nodomain.freeyourgadget.gadgetbridge.service.devices.samsung.gear;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class GearS3EmojiFallbackTest {
    @Test
    public void leavesSupportedTextAndEmojiUntouched() {
        assertNull(GearS3EmojiFallback.apply(null));
        assertEquals("", GearS3EmojiFallback.apply(""));
        final String text = "Hallo 👋, schön 😀! 👍🏽 ❤️ 👨‍👩‍👧";
        assertEquals(text, GearS3EmojiFallback.apply(text));
    }

    @Test
    public void replacesEmojiMissingFromTheWatchFont() {
        assertEquals("😅", GearS3EmojiFallback.apply("🫠"));
        assertEquals("💗", GearS3EmojiFallback.apply("🩷"));
        assertEquals("[Ninja]", GearS3EmojiFallback.apply("🥷"));
        assertEquals("=", GearS3EmojiFallback.apply("🟰"));
        assertEquals("Hi 😢 🤗!", GearS3EmojiFallback.apply("Hi 🥲 🫶!"));
    }

    @Test
    public void dropsSuffixesOfReplacedEmoji() {
        assertEquals("👉", GearS3EmojiFallback.apply("🫱🏽"));
        assertEquals("😅", GearS3EmojiFallback.apply("🫠️"));
    }

    @Test
    public void sanitizesMessageTextInsideJson() {
        final String json = "{\"messages\":[{\"mText\":\"Test 🫶\",\"mSender\":\"A\"}],\"historicMessages\":[]}";
        final String sanitized = GearS3EmojiFallback.sanitizeJson(json);
        assertTrue(sanitized.contains("Test 🤗"));
        assertFalse(sanitized.contains("🫶"));
        assertEquals("not json", GearS3EmojiFallback.sanitizeJson("not json"));
    }
}
