package dev.anchorlight.stonelib.economy;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EconomyServiceTest {

    private Plugin plugin;
    private Economy economy;
    private OfflinePlayer player;
    private EconomyService service;

    @BeforeEach
    void setUp() {
        plugin = mock(Plugin.class);
        when(plugin.getLogger()).thenReturn(Logger.getLogger("EconomyServiceTest"));
        economy = mock(Economy.class);
        player = mock(OfflinePlayer.class);
        service = new EconomyService(plugin);
    }

    @Test
    void refusesCleanlyWhenNoProviderAttached() {
        assertFalse(service.isAvailable());
        assertFalse(service.has(player, 10));
        assertFalse(service.withdraw(player, 10));
        assertFalse(service.deposit(player, 10));
        assertEquals("10.0", service.format(10)); // plain number fallback, no economy
    }

    @Test
    void withdrawSucceedsOnlyWhenVaultReportsSuccess() {
        service.attach(economy);
        when(economy.withdrawPlayer(player, 25.0)).thenReturn(response(EconomyResponse.ResponseType.SUCCESS, null));
        assertTrue(service.withdraw(player, 25.0));
        verify(economy).withdrawPlayer(player, 25.0);

        when(economy.withdrawPlayer(player, 25.0)).thenReturn(response(EconomyResponse.ResponseType.FAILURE, "insufficient"));
        assertFalse(service.withdraw(player, 25.0));
    }

    @Test
    void depositReflectsVaultResponse() {
        service.attach(economy);
        when(economy.depositPlayer(player, 5.0)).thenReturn(response(EconomyResponse.ResponseType.SUCCESS, null));
        assertTrue(service.deposit(player, 5.0));

        when(economy.depositPlayer(player, 5.0)).thenReturn(response(EconomyResponse.ResponseType.FAILURE, "locked"));
        assertFalse(service.deposit(player, 5.0));
    }

    @Test
    void hasAndFormatDelegateWhenAvailable() {
        service.attach(economy);
        when(economy.has(player, 100.0)).thenReturn(true);
        when(economy.format(42.0)).thenReturn("$42.00");
        assertTrue(service.has(player, 100.0));
        assertEquals("$42.00", service.format(42.0));
    }

    private static EconomyResponse response(EconomyResponse.ResponseType type, String error) {
        return new EconomyResponse(0, 0, type, error);
    }
}
