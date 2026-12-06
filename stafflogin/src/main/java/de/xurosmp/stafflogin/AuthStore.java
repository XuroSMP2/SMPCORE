package de.xurosmp.stafflogin;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.File;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Passwort-Speicher (PBKDF2-HMAC-SHA256, Salt pro Person) in plugins/StaffLogin/accounts.yml. */
public final class AuthStore {
    private static final int ITER = 150_000;
    private static final SecureRandom RNG = new SecureRandom();

    public record Account(String name, String hash, String ip, long last) {}

    private final StaffLogin plugin;
    private final File file;
    private final Map<UUID, Account> accounts = new ConcurrentHashMap<>();

    public AuthStore(StaffLogin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "accounts.yml");
    }

    public synchronized void load() {
        accounts.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("accounts");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            try {
                accounts.put(UUID.fromString(k), new Account(s.getString(k + ".name", "?"), s.getString(k + ".hash", ""),
                        s.getString(k + ".ip", ""), s.getLong(k + ".last")));
            } catch (IllegalArgumentException ignored) {}
        }
    }

    public synchronized void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Account> e : accounts.entrySet()) {
            String b = "accounts." + e.getKey() + ".";
            y.set(b + "name", e.getValue().name());
            y.set(b + "hash", e.getValue().hash());
            y.set(b + "ip", e.getValue().ip());
            y.set(b + "last", e.getValue().last());
        }
        try {
            plugin.getDataFolder().mkdirs();
            File tmp = new File(file.getParentFile(), "accounts.yml.tmp");
            y.save(tmp);
            java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            plugin.getLogger().severe("accounts.yml konnte nicht gespeichert werden: " + e.getMessage());
        }
    }

    public boolean has(UUID id) { Account a = accounts.get(id); return a != null && !a.hash().isEmpty(); }
    public Account get(UUID id) { return accounts.get(id); }
    public Set<UUID> all() { return accounts.keySet(); }

    public void set(UUID id, String name, String password, String ip) {
        accounts.put(id, new Account(name, hash(password), ip, System.currentTimeMillis()));
        save();
    }

    public void touch(UUID id, String name, String ip) {
        Account a = accounts.get(id);
        if (a == null) return;
        accounts.put(id, new Account(name, a.hash(), ip, System.currentTimeMillis()));
        save();
    }

    public boolean remove(UUID id) {
        boolean r = accounts.remove(id) != null;
        if (r) save();
        return r;
    }

    public boolean check(UUID id, String password) {
        Account a = accounts.get(id);
        if (a == null || a.hash().isEmpty()) return false;
        return verify(password, a.hash());
    }

    // ---------- Hashing ----------
    private static byte[] pbkdf2(String pw, byte[] salt, int iter) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(pw.toCharArray(), salt, iter, 256);
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
    }

    static String hash(String pw) {
        try {
            byte[] salt = new byte[16];
            RNG.nextBytes(salt);
            byte[] h = pbkdf2(pw, salt, ITER);
            return ITER + "$" + Base64.getEncoder().encodeToString(salt) + "$" + Base64.getEncoder().encodeToString(h);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    static boolean verify(String pw, String stored) {
        try {
            String[] p = stored.split("\\$");
            if (p.length != 3) return false;
            byte[] want = Base64.getDecoder().decode(p[2]);
            byte[] got = pbkdf2(pw, Base64.getDecoder().decode(p[1]), Integer.parseInt(p[0]));
            return MessageDigest.isEqual(want, got);
        } catch (Exception e) { return false; }
    }
}
