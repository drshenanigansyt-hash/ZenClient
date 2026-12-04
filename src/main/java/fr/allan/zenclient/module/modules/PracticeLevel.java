package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.duel.BotSkill;
import java.util.Locale;

public enum PracticeLevel {
    ROOKIE("Rookie", 20.0, 2.0, 0.22, 0.0, 2, 18.0, null, 4, "diamond", 3),
    FIGHTER("Fighter", 20.0, 0.0, 0.27, 0.0, 3, 12.0, "stone", 4, "diamond", 3),
    VETERAN("Veteran", 20.0, 1.0, 0.3, 0.0, 3, 9.0, "iron", 4, "netherite", 3),
    ELITE("Elite", 20.0, 1.0, 0.32, 0.0, 3, 7.0, "diamond", 4, "netherite", 3),
    NIGHTMARE("Nightmare", 20.0, 1.0, 0.36, 0.0, 3, 5.0, "netherite", 4, "netherite", 4),
    CUSTOM("Custom", 30.0, 3.0, 0.3, 0.0, 0, 7.0, "iron", 2, "iron", 0);

    public final String label;
    private final double health;
    private final double damage;
    private final double speed;
    private final double knockbackResistance;
    private final int totems;
    private final double blastSeconds;
    private final String weapon;
    private final int armourPieces;
    private final String armour;
    private final int blast;
    private static final int[] IRON = new int[]{2, 6, 5, 2};
    private static final int[] DIAMOND = new int[]{3, 8, 6, 3};

    PracticeLevel(
        String label,
        double health,
        double damage,
        double speed,
        double knockbackResistance,
        int totems,
        double blastSeconds,
        String weapon,
        int armourPieces,
        String armour,
        int blast
    ) {
        this.label = label;
        this.health = health;
        this.damage = damage;
        this.speed = speed;
        this.knockbackResistance = knockbackResistance;
        this.totems = totems;
        this.blastSeconds = blastSeconds;
        this.weapon = weapon;
        this.armourPieces = armourPieces;
        this.armour = armour;
        this.blast = blast;
    }

    @Override
    public String toString() {
        return this.label;
    }

    public static PracticeLevel ladder(int index) {
        PracticeLevel[] all = new PracticeLevel[]{ROOKIE, FIGHTER, VETERAN, ELITE, NIGHTMARE};
        return all[Math.max(0, Math.min(all.length - 1, index))];
    }

    public int ladderIndex() {
        return this == CUSTOM ? 2 : this.ordinal();
    }

    public BotSkill skill() {
        return BotSkill.forLevel(this.ladderIndex());
    }

    public int totems(int customTotems) {
        return this == CUSTOM ? customTotems : this.totems;
    }

    public double blastSeconds(double customSeconds) {
        return this == CUSTOM ? customSeconds : this.blastSeconds;
    }

    public double health(double customHealth) {
        return this == CUSTOM ? customHealth : this.health;
    }

    public double meleeDamage(double customDamage) {
        double base = this == CUSTOM ? customDamage : this.damage;
        return base + weaponBonus(this.weapon);
    }

    private static double weaponBonus(String weapon) {
        if (weapon == null) {
            return 0.0;
        }

        switch (weapon) {
            case "stone":
                return 4.0;
            case "iron":
                return 5.0;
            case "diamond":
                return 6.0;
            case "netherite":
                return 7.0;
            default:
                return 3.0;
        }
    }

    public double armourValue() {
        int[] points = "iron".equals(this.armour) ? IRON : DIAMOND;
        double total = 2.0;
        if (this.armour != null) {
            for (int i = 0; i < this.armourPieces && i < points.length; i++) {
                total += points[i];
            }
        }

        return total;
    }

    public double toughness() {
        double perPiece = "netherite".equals(this.armour) ? 3.0 : ("diamond".equals(this.armour) ? 2.0 : 0.0);
        return perPiece * Math.min(this.armourPieces, 4);
    }

    public float explosionProtection() {
        return Math.min(20, this.blast * 2 * Math.min(this.armourPieces, 4));
    }

    private String piece(String slot, String kind) {
        String ench = this.blast > 0 ? ",components:{\"minecraft:enchantments\":{\"minecraft:blast_protection\":" + this.blast + "}}" : "";
        return slot + ":{id:\"minecraft:" + this.armour + "_" + kind + "\"" + ench + "}";
    }

    public String summonCommand(double x, int y, double z, double customHealth, double customDamage, int customTotems) {
        double hp = this.health(customHealth);
        double dmg = this == CUSTOM ? customDamage : this.damage;
        int pops = this.totems(customTotems);
        StringBuilder equipment = new StringBuilder();
        if (this.weapon != null) {
            equipment.append("mainhand:{id:\"minecraft:").append(this.weapon).append("_sword\"}");
        }

        String[][] slots = new String[][]{{"head", "helmet"}, {"chest", "chestplate"}, {"legs", "leggings"}, {"feet", "boots"}};
        if (this.armour != null) {
            for (int i = 0; i < this.armourPieces && i < slots.length; i++) {
                if (equipment.length() > 0) {
                    equipment.append(',');
                }

                equipment.append(this.piece(slots[i][0], slots[i][1]));
            }
        }

        if (pops > 0) {
            if (equipment.length() > 0) {
                equipment.append(',');
            }

            equipment.append("offhand:{id:\"minecraft:totem_of_undying\"}");
        }

        return String.format(
            Locale.ROOT,
            "execute in minecraft:overworld run summon minecraft:husk %.2f %d %.2f {PersistenceRequired:1b,CanPickUpLoot:0b,CustomName:\"%s\",Tags:[\"zc_duel\"],DeathLootTable:\"minecraft:empty\",Health:%.1ff,attributes:[{id:\"minecraft:max_health\",base:%.1f},{id:\"minecraft:attack_damage\",base:%.1f},{id:\"minecraft:movement_speed\",base:%.2f},{id:\"minecraft:knockback_resistance\",base:%.1f},{id:\"minecraft:spawn_reinforcements\",base:0.0}],equipment:{%s},drop_chances:{mainhand:0.0f,head:0.0f,chest:0.0f,legs:0.0f,feet:0.0f,offhand:0.0f}}",
            x,
            y,
            z,
            "ZC Duelist",
            hp,
            hp,
            dmg,
            this == CUSTOM ? 0.3 : this.speed,
            this.knockbackResistance,
            equipment
        );
    }
}
