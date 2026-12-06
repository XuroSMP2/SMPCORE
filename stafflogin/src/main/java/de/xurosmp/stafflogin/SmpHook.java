package de.xurosmp.stafflogin;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.UUID;

/** Liest den SMPCore-Rang einer Person (ohne Compile-Abhaengigkeit, per Reflection). */
final class SmpHook {
    private Method ranks, rankOf;
    private Field id;
    private boolean broken;

    /** @return Rang-ID (z. B. "mod") oder null, wenn SMPCore fehlt. */
    String rankId(UUID uuid) {
        if (broken) return null;
        try {
            Plugin smp = Bukkit.getPluginManager().getPlugin("SMPCore");
            if (smp == null || !smp.isEnabled()) return null;
            if (ranks == null) ranks = smp.getClass().getMethod("ranks");
            Object rm = ranks.invoke(smp);
            if (rm == null) return null;
            if (rankOf == null) rankOf = rm.getClass().getMethod("rankOf", UUID.class);
            Object rank = rankOf.invoke(rm, uuid);
            if (rank == null) return null;
            if (id == null) id = rank.getClass().getField("id");
            return String.valueOf(id.get(rank)).toLowerCase();
        } catch (ReflectiveOperationException | RuntimeException e) {
            broken = true;
            Bukkit.getLogger().warning("[StaffLogin] SMPCore-Raenge konnten nicht gelesen werden: " + e);
            return null;
        }
    }

    boolean present() { return Bukkit.getPluginManager().getPlugin("SMPCore") != null; }
}
