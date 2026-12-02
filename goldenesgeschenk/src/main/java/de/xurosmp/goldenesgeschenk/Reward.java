package de.xurosmp.goldenesgeschenk;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Eine konfigurierte Belohnung. */
public final class Reward {
    public enum Type { MONEY, SPAWNER, ITEM, COMMAND, GIFT }

    public final String id;
    public Type type;
    public Rarity rarity;
    public double weight = 1;
    public String display;
    public double min, max, step = 1;
    public EntityType mob;
    public Material material;
    public int amount = 1;
    public Material icon;   // optional: Symbol im Menue
    public List<String> lore = new ArrayList<>();
    public List<String> commands = new ArrayList<>();
    public Map<String, Integer> enchants = new LinkedHashMap<>();

    public Reward(String id) { this.id = id; }
}
