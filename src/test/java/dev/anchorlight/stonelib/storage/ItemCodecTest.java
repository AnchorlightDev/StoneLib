package dev.anchorlight.stonelib.storage;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the null/blank/invalid contract, which needs no live server. The full item round-trip
 * (serializeAsBytes/deserializeBytes) depends on real server serialization and is validated
 * in-game rather than under MockBukkit.
 */
class ItemCodecTest {

    @Test
    void encodeNullIsNull() {
        assertNull(ItemCodec.encode(null));
    }

    @Test
    void decodeNullOrBlankIsNull() {
        assertNull(ItemCodec.decode(null));
        assertNull(ItemCodec.decode(""));
        assertNull(ItemCodec.decode("   "));
    }

    @Test
    void decodeInvalidBase64Throws() {
        assertThrows(IllegalArgumentException.class, () -> ItemCodec.decode("@@not-base64@@"));
    }

    @Test
    void listHelpersHandleNullAndSkipNulls() {
        assertTrue(ItemCodec.encodeList(null).isEmpty());
        assertTrue(ItemCodec.decodeList(null).isEmpty());
        List<org.bukkit.inventory.ItemStack> withNull = Arrays.asList((org.bukkit.inventory.ItemStack) null);
        assertTrue(ItemCodec.encodeList(withNull).isEmpty());
    }
}
