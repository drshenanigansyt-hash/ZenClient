package fr.allan.zenclient.util;

import fr.allan.zenclient.module.Modules;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * The friend list, kept in the Friends module's "Names" setting (so it saves with the config). While that module is on,
 * Aim Assist, Trigger Bot, Crystal Aura, Anchor Aura and Auto Mace never target a friend, Player ESP draws them green,
 * and Base Alarm ignores them. Changed in the module or with /friend add|remove|list.
 */
public final class Friends {
    public static final int COLOR = 0xFF5CE07A;

    private Friends() {
    }

    public static Set<String> names() {
        Set<String> out = new LinkedHashSet<>();
        if (Modules.friends == null) return out;
        for (String s : Modules.friends.namesText().split("[,\\s]+")) {
            if (!s.isBlank()) out.add(s.trim().toLowerCase(Locale.ROOT));
        }
        return out;
    }

    public static boolean is(String name) {
        return Modules.friends != null && Modules.friends.isActive() && name != null && names().contains(name.toLowerCase(Locale.ROOT));
    }

    public static boolean is(Entity e) {
        return e instanceof Player p && is(p.getName().getString());
    }

    /** True when the name was added. */
    public static boolean add(String name) {
        Set<String> set = names();
        if (!set.add(name.toLowerCase(Locale.ROOT))) return false;
        Modules.friends.setNames(String.join(", ", set));
        return true;
    }

    public static boolean remove(String name) {
        Set<String> set = names();
        if (!set.remove(name.toLowerCase(Locale.ROOT))) return false;
        Modules.friends.setNames(String.join(", ", set));
        return true;
    }

    public static List<String> list() {
        return new ArrayList<>(names());
    }
}
