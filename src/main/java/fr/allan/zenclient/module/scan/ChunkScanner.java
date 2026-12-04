package fr.allan.zenclient.module.scan;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.illager.AbstractIllager;
import net.minecraft.world.entity.monster.piglin.PiglinBrute;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

public final class ChunkScanner {
    private static final int LIGHTS = 1;
    private static final int GLASS = 2;
    private static final int CONCRETE = 4;
    private static final int VALUABLE = 8;
    private static final int PORTAL = 16;
    private static final int REDSTONE = 32;
    private static final int OBSIDIAN = 64;
    private static final Map<Block, Integer> KINDS = new IdentityHashMap<>();

    private ChunkScanner() {
    }

    private static synchronized int kind(BlockState state) {
        Block block = state.getBlock();
        Integer cached = KINDS.get(block);
        if (cached != null) {
            return cached;
        }

        String p = BuiltInRegistries.BLOCK.getKey(block).getPath();
        int k = 0;
        if (p.endsWith("torch") || p.endsWith("lantern") && !p.equals("sea_lantern")) {
            k |= 1;
        }

        if (p.contains("glass")) {
            k |= 2;
        }

        if (p.endsWith("_concrete") || p.endsWith("_concrete_powder")) {
            k |= 4;
        }

        if (p.equals("diamond_block") || p.equals("emerald_block") || p.equals("netherite_block")) {
            k |= 8;
        }

        if (p.equals("nether_portal")) {
            k |= 16;
        }

        if (p.equals("repeater")
            || p.equals("comparator")
            || p.equals("observer")
            || p.equals("piston")
            || p.equals("sticky_piston")
            || p.equals("redstone_wire")) {
            k |= 32;
        }

        if (p.equals("obsidian")) {
            k |= 64;
        }

        KINDS.put(block, k);
        return k;
    }

    private static BaseSignals.Signal blockEntitySignal(BlockEntityType<?> type, ChunkScanner.Result r) {
        if (type == BlockEntityType.SHULKER_BOX) {
            return BaseSignals.Signal.SHULKER;
        }

        if (type == BlockEntityType.ENDER_CHEST) {
            return BaseSignals.Signal.ENDER_CHEST;
        }

        if (type == BlockEntityType.BEACON) {
            return BaseSignals.Signal.BEACON;
        }

        if (type == BlockEntityType.CONDUIT) {
            return BaseSignals.Signal.CONDUIT;
        }

        if (type == BlockEntityType.CHEST || type == BlockEntityType.TRAPPED_CHEST) {
            return BaseSignals.Signal.CHEST;
        }

        if (type == BlockEntityType.BARREL) {
            return BaseSignals.Signal.BARREL;
        }

        if (type == BlockEntityType.HOPPER) {
            return BaseSignals.Signal.HOPPER;
        }

        if (type == BlockEntityType.FURNACE || type == BlockEntityType.BLAST_FURNACE || type == BlockEntityType.SMOKER) {
            return BaseSignals.Signal.FURNACE;
        }

        if (type == BlockEntityType.BREWING_STAND) {
            return BaseSignals.Signal.BREWING;
        }

        if (type == BlockEntityType.ENCHANTING_TABLE) {
            return BaseSignals.Signal.ENCHANTING;
        }

        if (type == BlockEntityType.SIGN || type == BlockEntityType.HANGING_SIGN) {
            return BaseSignals.Signal.SIGN;
        }

        if (type == BlockEntityType.BED) {
            return BaseSignals.Signal.BED;
        }

        if (type == BlockEntityType.BANNER) {
            return BaseSignals.Signal.BANNER;
        }

        if (type == BlockEntityType.JUKEBOX) {
            return BaseSignals.Signal.JUKEBOX;
        }

        if (type == BlockEntityType.CRAFTER) {
            return BaseSignals.Signal.CRAFTER;
        }

        if (type == BlockEntityType.SHELF) {
            return BaseSignals.Signal.SHELF;
        }

        if (type == BlockEntityType.SKULL) {
            return BaseSignals.Signal.SKULL;
        }

        if (type == BlockEntityType.MOB_SPAWNER) {
            return BaseSignals.Signal.SPAWNER;
        }

        if (type == BlockEntityType.BELL) {
            r.village = true;
        } else if (type == BlockEntityType.TRIAL_SPAWNER || type == BlockEntityType.VAULT || type == BlockEntityType.SCULK_SHRIEKER) {
            r.structure = true;
        }

        return null;
    }

    public static ChunkScanner.Result scan(LevelChunk chunk, List<Entity> entities, Entity self, String dimension, boolean players) {
        ChunkScanner.Result r = new ChunkScanner.Result();
        BaseSignals.Tally t = r.tally;

        for (BlockEntity be : chunk.getBlockEntities().values()) {
            BaseSignals.Signal s = blockEntitySignal(be.getType(), r);
            if (s != null) {
                t.add(s);
                BlockPos p = be.getBlockPos();
                r.include(p.getX(), p.getY(), p.getZ());
            }
        }

        LevelChunkSection[] sections = chunk.getSections();

        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (!section.hasOnlyAir()) {
                int[] mask = new int[1];
                boolean global = section.maybeHas(state -> {
                    mask[0] |= kind(state);
                    return false;
                });
                int k = mask[0];
                if (global) {
                    t.add(BaseSignals.Signal.BUSY_SECTION);
                }

                if ((k & 1) != 0) {
                    t.add(BaseSignals.Signal.LIGHTS);
                }

                if ((k & 2) != 0) {
                    t.add(BaseSignals.Signal.GLASS);
                }

                if ((k & 4) != 0) {
                    t.add(BaseSignals.Signal.CONCRETE);
                }

                if ((k & 8) != 0) {
                    t.add(BaseSignals.Signal.VALUABLE);
                }

                if ((k & 16) != 0) {
                    t.add(BaseSignals.Signal.LIT_PORTAL);
                }

                if ((k & 32) != 0) {
                    t.add(BaseSignals.Signal.REDSTONE);
                }

                if ((k & 64) != 0) {
                    t.add(BaseSignals.Signal.OBSIDIAN);
                }

                if (global || (k & 60) != 0) {
                    int sy = chunk.getSectionYFromSectionIndex(i);
                    r.lowSection = Math.min(r.lowSection, sy);
                    r.highSection = Math.max(r.highSection, sy);
                }
            }
        }

        if (entities != null) {
            int villagers = 0;
            Map<EntityType<?>, Integer> animals = new HashMap<>();
            boolean end = dimension.equals("minecraft:the_end");

            for (Entity e : entities) {
                if (e != self) {
                    BaseSignals.Signal s = null;
                    if (e instanceof ItemFrame) {
                        s = BaseSignals.Signal.ITEM_FRAME;
                    } else if (e instanceof ArmorStand) {
                        s = BaseSignals.Signal.ARMOR_STAND;
                    } else if (e instanceof Painting) {
                        s = BaseSignals.Signal.PAINTING;
                    } else if (e instanceof EndCrystal) {
                        if (!end || Math.abs(e.getX()) > 150.0 || Math.abs(e.getZ()) > 150.0) {
                            s = BaseSignals.Signal.END_CRYSTAL;
                        }
                    } else if (e instanceof LeashFenceKnotEntity) {
                        s = BaseSignals.Signal.LEASH;
                    } else if (e instanceof ItemEntity) {
                        s = BaseSignals.Signal.DROPPED_ITEMS;
                    } else if (e instanceof Player) {
                        if (players) {
                            s = BaseSignals.Signal.PLAYER_NOW;
                        }
                    } else if (e instanceof AbstractIllager || e instanceof Witch || e instanceof PiglinBrute) {
                        r.structure = true;
                    } else if (e instanceof Villager) {
                        villagers++;
                    }

                    if (e instanceof Mob && e.hasCustomName()) {
                        t.add(BaseSignals.Signal.NAMED);
                        r.include(e.getX(), e.getY(), e.getZ());
                    }

                    if (e instanceof TamableAnimal tame && tame.isTame() || e instanceof AbstractHorse horse && horse.isTamed()) {
                        t.add(BaseSignals.Signal.TAMED);
                        r.include(e.getX(), e.getY(), e.getZ());
                    } else if (e instanceof Animal) {
                        animals.merge(e.getType(), 1, Integer::sum);
                    }

                    if (s != null) {
                        t.add(s);
                        r.include(e.getX(), e.getY(), e.getZ());
                    }
                }
            }

            if (villagers > 4) {
                t.add(BaseSignals.Signal.VILLAGERS, villagers - 4);
            }

            for (int n : animals.values()) {
                if (n > 8) {
                    t.add(BaseSignals.Signal.ANIMAL_PEN, n - 8);
                }
            }
        }

        return r;
    }

    public static final class Result {
        public final BaseSignals.Tally tally = new BaseSignals.Tally();
        public boolean village;
        public boolean structure;
        public double x1 = Double.MAX_VALUE;
        public double y1 = Double.MAX_VALUE;
        public double z1 = Double.MAX_VALUE;
        public double x2 = -Double.MAX_VALUE;
        public double y2 = -Double.MAX_VALUE;
        public double z2 = -Double.MAX_VALUE;
        public int lowSection = Integer.MAX_VALUE;
        public int highSection = Integer.MIN_VALUE;

        void include(double x, double y, double z) {
            this.x1 = Math.min(this.x1, x);
            this.y1 = Math.min(this.y1, y);
            this.z1 = Math.min(this.z1, z);
            this.x2 = Math.max(this.x2, x + 1.0);
            this.y2 = Math.max(this.y2, y + 1.0);
            this.z2 = Math.max(this.z2, z + 1.0);
        }

        public boolean hasBounds() {
            return this.x1 <= this.x2;
        }
    }
}
