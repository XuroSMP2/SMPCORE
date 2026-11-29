package de.xurosmp.goldenesgeschenk;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicesManager;

import java.lang.reflect.Method;
import java.util.Locale;

/** Geld gutschreiben: Vault (per Reflection, keine Compile-Abhaengigkeit) oder Konsolenbefehl. */
public final class EconomyHook {
    private final GoldenesGeschenk plugin;
    private Object vault;
    private Method deposit;
    private boolean useVault;
    private String command;

    public EconomyHook(GoldenesGeschenk plugin) { this.plugin = plugin; }

    @SuppressWarnings("unchecked")
    public void setup() {
        vault = null; deposit = null; useVault = false;
        String mode = plugin.getConfig().getString("economy.mode", "AUTO").toUpperCase(Locale.ROOT);
        command = plugin.getConfig().getString("economy.command", "eco give %player% %amount%");
        if (!mode.equals("COMMAND") && Bukkit.getPluginManager().getPlugin("Vault") != null) {
            try {
                Class<?> ec = Class.forName("net.milkbowl.vault.economy.Economy");
                ServicesManager sm = Bukkit.getServicesManager();
                RegisteredServiceProvider<Object> rsp = sm.getRegistration((Class<Object>) ec);
                if (rsp != null) {
                    vault = rsp.getProvider();
                    deposit = ec.getMethod("depositPlayer", OfflinePlayer.class, double.class);
                    useVault = true;
                }
            } catch (Exception | LinkageError e) {
                plugin.getLogger().warning("Vault-Economy konnte nicht angebunden werden: " + e.getMessage());
            }
        }
        if (mode.equals("VAULT") && !useVault) plugin.getLogger().warning("economy.mode=VAULT, aber keine Vault-Economy gefunden! Geld-Drops gehen verloren.");
        plugin.getLogger().info("Wirtschaft: " + (useVault ? "Vault" : "Befehl '" + command + "'"));
    }

    public void give(Player p, double amount) {
        if (useVault) {
            try { deposit.invoke(vault, p, amount); return; }
            catch (Exception e) { plugin.getLogger().warning("Vault-Fehler beim Gutschreiben: " + e.getMessage()); }
        }
        if (command == null || command.isBlank()) return;
        String amt = amount == Math.rint(amount) ? String.valueOf((long) amount) : String.format(Locale.ROOT, "%.2f", amount);
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command.replace("%player%", p.getName()).replace("%amount%", amt));
    }
}
