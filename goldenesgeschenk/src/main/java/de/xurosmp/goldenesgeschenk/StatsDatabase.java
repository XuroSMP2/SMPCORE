package de.xurosmp.goldenesgeschenk;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;

import java.io.File;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Statistiken + Liste bereits platzierter Spawner-IDs in SQLite oder MySQL (alle Zugriffe asynchron). */
public final class StatsDatabase {
    public record Stats(Map<Rarity, Integer> byRarity, int total, double money, int spawners) { }

    private final GoldenesGeschenk plugin;
    private ExecutorService exec;
    private Connection conn;
    private boolean mysql;
    private boolean ok;
    private final Set<String> usedSpawners = ConcurrentHashMap.newKeySet();

    public StatsDatabase(GoldenesGeschenk plugin) { this.plugin = plugin; }

    public boolean available() { return ok; }

    public void start() {
        exec = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "GoldenesGeschenk-DB"); t.setDaemon(true); return t; });
        mysql = plugin.getConfig().getString("storage.type", "SQLITE").equalsIgnoreCase("MYSQL");
        try {
            connect();
            try (Statement st = conn.createStatement()) {
                String idCol = mysql ? "BIGINT AUTO_INCREMENT PRIMARY KEY" : "INTEGER PRIMARY KEY AUTOINCREMENT";
                st.executeUpdate("CREATE TABLE IF NOT EXISTS gg_finds (id " + idCol + ", uuid VARCHAR(36) NOT NULL, name VARCHAR(32) NOT NULL, reward VARCHAR(64) NOT NULL, type VARCHAR(16) NOT NULL, rarity VARCHAR(16) NOT NULL, amount DOUBLE NOT NULL, ts BIGINT NOT NULL)");
                st.executeUpdate("CREATE TABLE IF NOT EXISTS gg_spawners_used (id VARCHAR(40) PRIMARY KEY, ts BIGINT NOT NULL)");
                try (ResultSet rs = st.executeQuery("SELECT id FROM gg_spawners_used")) {
                    while (rs.next()) usedSpawners.add(rs.getString(1));
                }
            }
            ok = true;
            plugin.getLogger().info("Datenbank (" + (mysql ? "MySQL" : "SQLite") + ") bereit, " + usedSpawners.size() + " Spawner-IDs geladen.");
        } catch (Exception e) {
            ok = false;
            plugin.getLogger().severe("Datenbank konnte nicht geoeffnet werden - Statistiken und Duplikat-Schutz fuer Spawner (nach Neustart) sind aus: " + e.getMessage());
        }
    }

    private void connect() throws Exception {
        if (mysql) {
            ConfigurationSection m = plugin.getConfig().getConfigurationSection("storage.mysql");
            if (m == null) throw new IllegalStateException("storage.mysql fehlt");
            try { Class.forName("com.mysql.cj.jdbc.Driver"); } catch (ClassNotFoundException e) { Class.forName("org.mariadb.jdbc.Driver"); }
            String url = "jdbc:mysql://" + m.getString("host", "localhost") + ":" + m.getInt("port", 3306) + "/" + m.getString("database", "goldenesgeschenk") + "?useSSL=false&autoReconnect=true&characterEncoding=utf8";
            conn = DriverManager.getConnection(url, m.getString("user", "root"), m.getString("password", ""));
        } else {
            Class.forName("org.sqlite.JDBC");
            File f = new File(plugin.getDataFolder(), plugin.getConfig().getString("storage.sqlite-file", "stats.db"));
            conn = DriverManager.getConnection("jdbc:sqlite:" + f.getAbsolutePath());
        }
    }

    private void ensure() throws Exception {
        if (conn == null || conn.isClosed() || !conn.isValid(2)) connect();
    }

    public void stop() {
        if (exec != null) {
            exec.shutdown();
            try { exec.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
        }
        try { if (conn != null) conn.close(); } catch (SQLException ignored) { }
    }

    // ------------------------------------------------------------ Spawner-IDs
    public boolean isSpawnerUsed(String id) { return usedSpawners.contains(id); }

    public void markSpawnerUsed(String id) {
        if (!usedSpawners.add(id) || !ok) return;
        exec.execute(() -> {
            try {
                ensure();
                try (PreparedStatement ps = conn.prepareStatement("INSERT INTO gg_spawners_used (id, ts) VALUES (?, ?)")) {
                    ps.setString(1, id); ps.setLong(2, System.currentTimeMillis()); ps.executeUpdate();
                }
            } catch (Exception e) { plugin.getLogger().warning("DB (Spawner-ID): " + e.getMessage()); }
        });
    }

    // ------------------------------------------------------------ Funde
    public void recordFind(UUID uuid, String name, Reward r, double amount) {
        if (!ok) return;
        exec.execute(() -> {
            try {
                ensure();
                try (PreparedStatement ps = conn.prepareStatement("INSERT INTO gg_finds (uuid, name, reward, type, rarity, amount, ts) VALUES (?,?,?,?,?,?,?)")) {
                    ps.setString(1, uuid.toString()); ps.setString(2, name); ps.setString(3, r.id); ps.setString(4, r.type.name());
                    ps.setString(5, r.rarity.name()); ps.setDouble(6, amount); ps.setLong(7, System.currentTimeMillis());
                    ps.executeUpdate();
                }
            } catch (Exception e) { plugin.getLogger().warning("DB (Fund): " + e.getMessage()); }
        });
    }

    /** Liest die Statistik asynchron und ruft den Callback im Hauptthread auf (null bei Fehler). */
    public void stats(UUID uuid, Consumer<Stats> done) {
        if (!ok) { done.accept(null); return; }
        exec.execute(() -> {
            Stats result = null;
            try {
                ensure();
                Map<Rarity, Integer> map = new EnumMap<>(Rarity.class);
                int total = 0, spawners = 0;
                double money = 0;
                try (PreparedStatement ps = conn.prepareStatement("SELECT rarity, type, COUNT(*), COALESCE(SUM(amount),0) FROM gg_finds WHERE uuid = ? GROUP BY rarity, type")) {
                    ps.setString(1, uuid.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Rarity ra = Rarity.fromId(rs.getString(1));
                            int n = rs.getInt(3);
                            if (ra != null) map.merge(ra, n, Integer::sum);
                            total += n;
                            String type = rs.getString(2);
                            if ("MONEY".equals(type)) money += rs.getDouble(4);
                            if ("SPAWNER".equals(type)) spawners += n;
                        }
                    }
                }
                result = new Stats(map, total, money, spawners);
            } catch (Exception e) { plugin.getLogger().warning("DB (Stats): " + e.getMessage()); }
            Stats fin = result;
            Bukkit.getScheduler().runTask(plugin, () -> done.accept(fin));
        });
    }
}
