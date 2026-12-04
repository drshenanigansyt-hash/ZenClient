package fr.allan.zenclient.module.modules;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class ChestMemory extends EspModule {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Setting.Text find = this.add(
        new Setting.Text("Find item", "Name or id of the item to look for (diamond, shulker...). Empty: nothing highlighted", "")
    );
    private final Setting.Bool showAll = this.add(new Setting.Bool("Show all", "Highlight every remembered container, holding the item or not", false));
    private final Setting.Number range = this.add(new Setting.Number("Range", "Maximum distance in blocks", 128.0, 8.0, 4096.0).curved(2.0));
    private final Setting.Color color = this.add(new Setting.Color("Colour", "", -10682448));
    private final Setting.Action forget = this.add(new Setting.Action("Forget all", "Forget every container remembered for this server", this::forgetAll));
    private final Map<String, Map<String, Integer>> contents = new LinkedHashMap<>();
    private String loadedWorld = "";
    private BlockPos openPos;
    private Map<String, Integer> openContents;

    public ChestMemory() {
        super("Chest Memory", "Remembers what the containers you open hold, and finds an item among them.");
    }

    private static String key(String dimension, BlockPos pos) {
        return dimension + "|" + pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    private Path file() {
        return Config.directory().resolve("chests").resolve(this.loadedWorld + ".json");
    }

    private void ensureLoaded() {
        String world = WorldKey.current();
        if (!world.equals(this.loadedWorld)) {
            this.loadedWorld = world;
            this.contents.clear();
            Path file = this.file();
            if (Files.exists(file)) {
                try (Reader r = Files.newBufferedReader(file)) {
                    for (JsonElement e : JsonParser.parseReader(r).getAsJsonArray()) {
                        JsonObject o = e.getAsJsonObject();
                        Map<String, Integer> items = new LinkedHashMap<>();

                        for (Entry<String, JsonElement> item : o.getAsJsonObject("items").entrySet()) {
                            items.put(item.getKey(), item.getValue().getAsInt());
                        }

                        this.contents.put(o.get("key").getAsString(), items);
                    }
                } catch (RuntimeException | IOException var12) {
                    this.contents.clear();
                }
            }
        }
    }

    private void save() {
        JsonArray array = new JsonArray();
        this.contents.forEach((k, items) -> {
            JsonObject o = new JsonObject();
            o.addProperty("key", k);
            JsonObject itemsObject = new JsonObject();
            items.forEach(itemsObject::addProperty);
            o.add("items", itemsObject);
            array.add(o);
        });

        try {
            Files.createDirectories(this.file().getParent());

            try (Writer w = Files.newBufferedWriter(this.file())) {
                GSON.toJson(array, w);
            }
        } catch (IOException var7) {
        }
    }

    private void forgetAll() {
        this.ensureLoaded();
        this.contents.clear();
        this.save();
        if (MC.player != null) {
            LocalPlayer var10000 = MC.player;
            String var10001 = Lang.t(this.name);
            var10000.displayClientMessage(Component.literal("[" + var10001 + "] " + Lang.t("Every remembered container was forgotten")), true);
        }
    }

    private static boolean remembered(AbstractContainerMenu menu) {
        return menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu || menu instanceof HopperMenu || menu instanceof DispenserMenu;
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null) {
            this.ensureLoaded();
            boolean var10000;
            if (MC.screen instanceof AbstractContainerScreen<?> screen && remembered(screen.getMenu())) {
                var10000 = true;
            } else {
                var10000 = false;
            }

            boolean open = var10000;
            if (open) {
                if (this.openPos == null) {
                    if (!(MC.hitResult instanceof BlockHitResult hit)) {
                        return;
                    }

                    if (hit.getType() != Type.BLOCK || MC.level.getBlockState(hit.getBlockPos()).is(Blocks.ENDER_CHEST)) {
                        return;
                    }

                    this.openPos = hit.getBlockPos().immutable();
                }

                AbstractContainerMenu menu = ((AbstractContainerScreen)MC.screen).getMenu();
                Map<String, Integer> items = new LinkedHashMap<>();
                int containerSlots = menu.slots.size() - 36;

                for (int i = 0; i < containerSlots; i++) {
                    ItemStack stack = menu.getSlot(i).getItem();
                    if (!stack.isEmpty()) {
                        items.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
                    }
                }

                this.openContents = items;
            } else if (this.openPos != null) {
                this.contents.put(key(MC.level.dimension().identifier().toString(), this.openPos), this.openContents == null ? Map.of() : this.openContents);
                this.save();
                this.openPos = null;
                this.openContents = null;
            }
        }
    }

    private static boolean isContainer(BlockEntity be) {
        return be instanceof ChestBlockEntity
            || be instanceof BarrelBlockEntity
            || be instanceof ShulkerBoxBlockEntity
            || be instanceof HopperBlockEntity
            || be instanceof DispenserBlockEntity;
    }

    private int matching(Map<String, Integer> items, String[] words) {
        int count = 0;

        for (Entry<String, Integer> e : items.entrySet()) {
            String id = e.getKey();
            String name = BuiltInRegistries.ITEM.getValue(Identifier.parse(id)).getName().getString().toLowerCase();

            for (String word : words) {
                if (!word.isEmpty() && (id.contains(word.replace(' ', '_')) || name.contains(word))) {
                    count += e.getValue();
                    break;
                }
            }
        }

        return count;
    }

    @Override
    public String info() {
        return String.valueOf(this.contents.size());
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        if (MC.level != null) {
            String search = ((String)this.find.get()).trim().toLowerCase();
            if (!search.isEmpty() || (Boolean)this.showAll.get()) {
                String[] words = search.split("\\s*[,;]\\s*");
                String dimension = MC.level.dimension().identifier().toString() + "|";
                double maxSq = (Double)this.range.get() * (Double)this.range.get();

                for (Entry<String, Map<String, Integer>> e : this.contents.entrySet()) {
                    if (e.getKey().startsWith(dimension)) {
                        String[] xyz = e.getKey().substring(dimension.length()).split(",");
                        BlockPos pos = new BlockPos(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]));
                        if (!(pos.distToCenterSqr(cameraPos) > maxSq) && (!MC.level.hasChunkAt(pos) || isContainer(MC.level.getBlockEntity(pos)))) {
                            int count = search.isEmpty() ? 0 : this.matching(e.getValue(), words);
                            if (count > 0) {
                                AABB var10003 = new AABB(pos).inflate(0.02);
                                int var10004 = (Integer)this.color.get();
                                String var10006 = ((String)this.find.get()).trim();
                                out.add(new EspModule.Target(var10003, var10004, pos, var10006 + " x" + count));
                            } else if ((Boolean)this.showAll.get()) {
                                out.add(new EspModule.Target(new AABB(pos), -5592406, pos, ""));
                            }
                        }
                    }
                }
            }
        }
    }

    public Map<String, Integer> contentsAt(BlockPos pos) {
        return this.contents.get(key(MC.level.dimension().identifier().toString(), pos));
    }
}
