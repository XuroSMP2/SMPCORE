package de.xurosmp.goldenesgeschenk;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.SecureRandom;
import java.util.List;
import java.util.UUID;

/** Echte Spawner-Items: jeder traegt eine einmalige ID + HMAC-Signatur (nicht faelschbar, nicht duplizierbar). */
public final class SpawnerItems {
    public enum State { NONE, VALID, INVALID }

    public record Check(State state, EntityType mob, String id) { }

    private final GoldenesGeschenk plugin;
    private final NamespacedKey kType, kId, kSig;
    private byte[] secret;

    public SpawnerItems(GoldenesGeschenk plugin) {
        this.plugin = plugin;
        kType = new NamespacedKey(plugin, "spawner_type");
        kId = new NamespacedKey(plugin, "spawner_id");
        kSig = new NamespacedKey(plugin, "spawner_sig");
    }

    /** Geheimen Schluessel laden oder einmalig erzeugen (plugins/GoldenesGeschenk/secret.key). */
    public void loadSecret() {
        File f = new File(plugin.getDataFolder(), "secret.key");
        try {
            if (!f.exists()) {
                byte[] b = new byte[48];
                new SecureRandom().nextBytes(b);
                Files.writeString(f.toPath(), java.util.HexFormat.of().formatHex(b));
            }
            secret = Files.readString(f.toPath()).trim().getBytes(StandardCharsets.UTF_8);
        } catch (IOException e) {
            plugin.getLogger().severe("secret.key konnte nicht gelesen/geschrieben werden: " + e.getMessage());
            secret = UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8);
        }
    }

    private String sign(String type, String id) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return java.util.HexFormat.of().formatHex(mac.doFinal((type + ":" + id).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public ItemStack create(EntityType type, String displayMini, List<String> loreMini) {
        ItemStack item = new ItemStack(Material.SPAWNER);
        ItemMeta base = item.getItemMeta();
        if (base instanceof BlockStateMeta m && m.getBlockState() instanceof CreatureSpawner cs) {
            cs.setSpawnedType(type);
            m.setBlockState(cs);
        }
        ItemMeta meta = base;
        meta.displayName(Messages.MM.deserialize(displayMini).decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new java.util.ArrayList<>();
        for (String l : loreMini) lore.add(Messages.MM.deserialize(l).decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);
        String id = UUID.randomUUID().toString();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(kType, PersistentDataType.STRING, type.name());
        pdc.set(kId, PersistentDataType.STRING, id);
        pdc.set(kSig, PersistentDataType.STRING, sign(type.name(), id));
        item.setItemMeta(meta);
        return item;
    }

    /** NONE = kein Plugin-Spawner, VALID = echt, INVALID = Tag vorhanden aber Signatur falsch. */
    public Check verify(ItemStack item) {
        if (item == null || item.getType() != Material.SPAWNER || !item.hasItemMeta()) return new Check(State.NONE, null, null);
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        String type = pdc.get(kType, PersistentDataType.STRING);
        String id = pdc.get(kId, PersistentDataType.STRING);
        String sig = pdc.get(kSig, PersistentDataType.STRING);
        if (type == null && id == null && sig == null) return new Check(State.NONE, null, null);
        if (type == null || id == null || sig == null) return new Check(State.INVALID, null, id);
        if (!java.security.MessageDigest.isEqual(sig.getBytes(StandardCharsets.UTF_8), sign(type, id).getBytes(StandardCharsets.UTF_8)))
            return new Check(State.INVALID, null, id);
        try {
            return new Check(State.VALID, EntityType.valueOf(type), id);
        } catch (IllegalArgumentException e) {
            return new Check(State.INVALID, null, id);
        }
    }
}
