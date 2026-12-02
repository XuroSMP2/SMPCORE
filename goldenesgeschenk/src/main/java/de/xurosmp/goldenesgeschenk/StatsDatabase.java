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

    // ------------------------------------------------------------ GUI-Abfragen
    public enum Metric {
        MONEY("type = 'MONEY'", "SUM(amount)"),
        FINDS("1 = 1", "COUNT(*)"),
        SPAWNERS("type = 'SPAWNER'", "COUNT(*)"),
        RARE("rarity IN ('LEGENDARY','MYTHIC')", "COUNT(*)");
        final String where, agg;
        Metric(String where, String agg) { this.where = where; this.agg = agg; }
    }
    public record Find(String name, String reward, String type, Rarity rarity, double amount, long ts) { }
    public record Row(UUID uuid, String name, double value) { }
    /** top = beste 10, myRank 0 = nicht platziert, prev = Wert des Spielers direkt vor mir (-1 = keiner). */
    public record Board(List<Row> top, int myRank, double myValue, double prev, int players) { }
    public record Profile(Stats stats, long first, long last, double best, Board money, Map<String, Integer> byReward) { }
    public record Page(List<Find> items, int total) { }
    public record Global(int finds, double money, int players, int spawners, int gifts) { }

    private interface Work<T> { T run() throws Exception; }

    private <T> void async(Work<T> work, Consumer<T> done) {
        if (!ok) { done.accept(null); return; }
        exec.execute(() -> {
            T r = null;
            try { ensure(); r = work.run(); } catch (Exception e) { plugin.getLogger().warning("DB (Menue): " + e.getMessage()); }
            T fin = r;
            try { Bukkit.getScheduler().runTask(plugin, () -> done.accept(fin)); } catch (IllegalStateException | org.bukkit.plugin.IllegalPluginAccessException ignored) { }
        });
    }

    public void board(Metric m, long since, UUID me, Consumer<Board> done) { async(() -> boardSync(m, since, me), done); }
    public void profile(UUID u, long since, Consumer<Profile> done) { async(() -> profileSync(u, since), done); }
    public void history(UUID uOrNull, long since, int offset, int limit, Consumer<Page> done) { async(() -> historySync(uOrNull, since, offset, limit), done); }
    public void global(long since, Consumer<Global> done) { async(() -> globalSync(since), done); }

    private Board boardSync(Metric m, long since, UUID me) throws SQLException {
        List<Row> all = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT uuid, MAX(name), " + m.agg + " AS v FROM gg_finds WHERE ts >= ? AND " + m.where + " GROUP BY uuid ORDER BY v DESC LIMIT 5000")) {
            ps.setLong(1, since);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    try { all.add(new Row(UUID.fromString(rs.getString(1)), rs.getString(2), rs.getDouble(3))); } catch (IllegalArgumentException ignored) { }
                }
            }
        }
        int rank = 0; double mine = 0, prev = -1;
        if (me != null) for (int i = 0; i < all.size(); i++) if (all.get(i).uuid().equals(me)) { rank = i + 1; mine = all.get(i).value(); if (i > 0) prev = all.get(i - 1).value(); break; }
        return new Board(new ArrayList<>(all.subList(0, Math.min(10, all.size()))), rank, mine, prev, all.size());
    }

    private Profile profileSync(UUID u, long since) throws SQLException {
        Map<Rarity, Integer> map = new EnumMap<>(Rarity.class);
        int total = 0, spawners = 0; double money = 0;
        try (PreparedStatement ps = conn.prepareStatement("SELECT rarity, type, COUNT(*), COALESCE(SUM(amount),0) FROM gg_finds WHERE uuid = ? AND ts >= ? GROUP BY rarity, type")) {
            ps.setString(1, u.toString()); ps.setLong(2, since);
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
        long first = 0, last = 0; double best = 0;
        try (PreparedStatement ps = conn.prepareStatement("SELECT MIN(ts), MAX(ts), COALESCE(MAX(CASE WHEN type = 'MONEY' THEN amount END), 0) FROM gg_finds WHERE uuid = ? AND ts >= ?")) {
            ps.setString(1, u.toString()); ps.setLong(2, since);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) { first = rs.getLong(1); last = rs.getLong(2); best = rs.getDouble(3); } }
        }
        Map<String, Integer> byReward = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT reward, COUNT(*) FROM gg_finds WHERE uuid = ? AND ts >= ? GROUP BY reward")) {
            ps.setString(1, u.toString()); ps.setLong(2, since);
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) byReward.put(rs.getString(1), rs.getInt(2)); }
        }
        return new Profile(new Stats(map, total, money, spawners), first, last, best, boardSync(Metric.MONEY, since, u), byReward);
    }

    private Page historySync(UUID u, long since, int offset, int limit) throws SQLException {
        String where = "ts >= ?" + (u != null ? " AND uuid = ?" : "");
        int total = 0;
        try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM gg_finds WHERE " + where)) {
            ps.setLong(1, since); if (u != null) ps.setString(2, u.toString());
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) total = rs.getInt(1); }
        }
        List<Find> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT name, reward, type, rarity, amount, ts FROM gg_finds WHERE " + where + " ORDER BY ts DESC, id DESC LIMIT ? OFFSET ?")) {
            int i = 1;
            ps.setLong(i++, since); if (u != null) ps.setString(i++, u.toString());
            ps.setInt(i++, limit); ps.setInt(i, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Rarity ra = Rarity.fromId(rs.getString(4));
                    list.add(new Find(rs.getString(1), rs.getString(2), rs.getString(3), ra == null ? Rarity.COMMON : ra, rs.getDouble(5), rs.getLong(6)));
                }
            }
        }
        return new Page(list, total);
    }

    private Global globalSync(long since) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*), COALESCE(SUM(CASE WHEN type = 'MONEY' THEN amount ELSE 0 END),0), COUNT(DISTINCT uuid), COALESCE(SUM(CASE WHEN type = 'SPAWNER' THEN 1 ELSE 0 END),0), COALESCE(SUM(CASE WHEN type = 'GIFT' THEN 1 ELSE 0 END),0) FROM gg_finds WHERE ts >= ?")) {
            ps.setLong(1, since);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return new Global(rs.getInt(1), rs.getDouble(2), rs.getInt(3), rs.getInt(4), rs.getInt(5));
            }
        }
        return new Global(0, 0, 0, 0, 0);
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
