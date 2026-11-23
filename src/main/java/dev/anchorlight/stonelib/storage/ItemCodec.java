package dev.anchorlight.stonelib.storage;

import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.List;

/**
 * Round-trips {@link ItemStack}s to and from a plain {@link String}, for persisting player items
 * with their full metadata.
 *
 * <p>Backed by {@link ItemStack#serializeAsBytes()} / {@link ItemStack#deserializeBytes(byte[])},
 * which is the server's own item serialization - the same thing used for save files - so every
 * detail survives: enchantments, custom names, lore, durability, custom model data and NBT. The
 * bytes are Base64-encoded so the result is safe to drop into YAML, JSON, a database column, or a
 * network packet.
 *
 * <p>Why not store the {@link ItemStack} straight into a config? A single {@code ItemStack} value
 * round-trips through {@code YamlConfiguration} fine, but an {@code ItemStack} nested inside a map
 * inside a list - the usual shape for "a list of gifts, each with a sender" - is the fragile corner
 * of Bukkit's YAML serialization and can come back as a raw map after a restart, silently losing
 * the item. Encoding to a string sidesteps that entirely: what you store is always just text.
 *
 * <p>Decoding throws {@link IllegalArgumentException} on input that is not valid Base64 or not a
 * valid serialized item (for example a hand-edited or truncated value). Catch it at the call site
 * if your data can be externally edited.
 *
 * <pre>{@code
 * String stored = ItemCodec.encode(player.getInventory().getItemInMainHand());
 * config.set("gifts." + id, stored);
 * // ... later, possibly after a restart ...
 * ItemStack back = ItemCodec.decode(config.getString("gifts." + id));
 * }</pre>
 */
public final class ItemCodec {

    private ItemCodec() {
    }

    /**
     * Encodes an item to a Base64 string.
     *
     * @param item the item, or null
     * @return the encoded string, or null when {@code item} is null
     */
    public static String encode(ItemStack item) {
        if (item == null) {
            return null;
        }
        return Base64.getEncoder().encodeToString(item.serializeAsBytes());
    }

    /**
     * Decodes an item from a Base64 string produced by {@link #encode(ItemStack)}.
     *
     * @param data the encoded string, or null/blank
     * @return the item, or null when {@code data} is null or blank
     * @throws IllegalArgumentException if {@code data} is not valid Base64 or not a serialized item
     */
    public static ItemStack decode(String data) {
        if (data == null || data.isBlank()) {
            return null;
        }
        return ItemStack.deserializeBytes(Base64.getDecoder().decode(data));
    }

    /**
     * Encodes a collection of items, preserving order. Null elements are skipped so the returned
     * list never contains a null.
     */
    public static List<String> encodeList(Collection<ItemStack> items) {
        List<String> out = new ArrayList<>();
        if (items == null) {
            return out;
        }
        for (ItemStack item : items) {
            if (item != null) {
                out.add(encode(item));
            }
        }
        return out;
    }

    /**
     * Decodes a collection of strings, preserving order. Null or blank elements are skipped.
     *
     * @throws IllegalArgumentException if any element is not a valid encoded item
     */
    public static List<ItemStack> decodeList(Collection<String> data) {
        List<ItemStack> out = new ArrayList<>();
        if (data == null) {
            return out;
        }
        for (String entry : data) {
            ItemStack item = decode(entry);
            if (item != null) {
                out.add(item);
            }
        }
        return out;
    }
}
