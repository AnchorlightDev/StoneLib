package dev.anchorlight.stonelib.economy;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.logging.Level;

/**
 * A thin, safe wrapper around a Vault {@link Economy} provider.
 *
 * <p>Economy integration is optional by convention: a server may run without Vault or without an
 * economy plugin behind it. This service makes that the normal case rather than an error - when no
 * provider is present {@link #isAvailable()} is false and every operation refuses cleanly, so a
 * feature can offer currency where it exists and fall back to items (or nothing) where it does not.
 *
 * <p>{@link #withdraw} and {@link #deposit} return a plain boolean and log the Vault
 * {@link EconomyResponse} error on failure, so callers get a yes/no answer without having to reason
 * about Vault's response object. They do <em>not</em> roll back for you: a feature that both takes
 * and later gives currency (an escrow, a gift) must refund on its own if a later step fails.
 *
 * <p>Vault calls can be synchronous and backend-bound depending on the economy plugin; call this on
 * the main thread unless you know your economy backend is safe off it.
 *
 * <pre>{@code
 * EconomyService economy = new EconomyService(this);
 * if (!economy.setup()) {
 *     getLogger().warning("No Vault economy - currency features disabled.");
 * }
 *
 * if (economy.isAvailable() && economy.has(player, price) && economy.withdraw(player, price)) {
 *     // ... grant the thing that was paid for ...
 * }
 * }</pre>
 */
public final class EconomyService {

    private final Plugin plugin;
    private Economy economy;

    public EconomyService(Plugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Discovers the registered Vault economy provider.
     *
     * <p>Safe to call even when Vault is absent; it simply returns false. Call it once in
     * {@code onEnable} after Vault has had a chance to register its provider.
     *
     * @return true when an economy provider was found and attached
     */
    public boolean setup() {
        if (plugin.getServer().getPluginManager().getPlugin("Vault") == null) {
            return false;
        }
        RegisteredServiceProvider<Economy> rsp =
                plugin.getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            return false;
        }
        economy = rsp.getProvider();
        return economy != null;
    }

    /**
     * Attaches a provider directly, for when you obtained one yourself (or in tests). Pass null to
     * detach.
     */
    public void attach(Economy economy) {
        this.economy = economy;
    }

    public boolean isAvailable() {
        return economy != null;
    }

    /** The underlying provider, or null when unavailable. Prefer the helpers below. */
    public Economy economy() {
        return economy;
    }

    /** Whether the player can afford {@code amount}. False when no economy is available. */
    public boolean has(OfflinePlayer player, double amount) {
        return isAvailable() && economy.has(player, amount);
    }

    /**
     * Withdraws {@code amount} from the player.
     *
     * @return true on a successful transaction; false when unavailable or Vault reported a failure
     *         (which is logged)
     */
    public boolean withdraw(OfflinePlayer player, double amount) {
        if (!isAvailable()) {
            return false;
        }
        EconomyResponse response = economy.withdrawPlayer(player, amount);
        if (!response.transactionSuccess()) {
            plugin.getLogger().log(Level.SEVERE, "Economy withdraw failed: {0}", response.errorMessage);
            return false;
        }
        return true;
    }

    /**
     * Deposits {@code amount} to the player.
     *
     * @return true on a successful transaction; false when unavailable or Vault reported a failure
     *         (which is logged)
     */
    public boolean deposit(OfflinePlayer player, double amount) {
        if (!isAvailable()) {
            return false;
        }
        EconomyResponse response = economy.depositPlayer(player, amount);
        if (!response.transactionSuccess()) {
            plugin.getLogger().log(Level.SEVERE, "Economy deposit failed: {0}", response.errorMessage);
            return false;
        }
        return true;
    }

    /**
     * Formats an amount using the economy's own currency formatting, or a plain number when no
     * economy is available (so display code never has to branch on availability).
     */
    public String format(double amount) {
        return isAvailable() ? economy.format(amount) : String.valueOf(amount);
    }
}
