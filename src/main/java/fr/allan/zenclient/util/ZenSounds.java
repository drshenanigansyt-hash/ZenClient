package fr.allan.zenclient.util;

import fr.allan.zenclient.module.Modules;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

public final class ZenSounds {
    public static final SoundEvent STARTUP = create("startup");
    public static final SoundEvent CLICK = create("ui_click");
    public static final SoundEvent OPEN = create("ui_open");
    public static final SoundEvent CLOSE = create("ui_close");
    public static final SoundEvent TOGGLE_ON = create("toggle_on");
    public static final SoundEvent TOGGLE_OFF = create("toggle_off");
    public static final SoundEvent MENU_MUSIC = create("menu_music");
    public static final Music MENU = new Music(Holder.direct(MENU_MUSIC), 0, 0, true);
    private static final Map<SoundEvent, SoundEvent> SOFT = Map.of(
        CLICK,
        create("ui_click_soft"),
        OPEN,
        create("ui_open_soft"),
        CLOSE,
        create("ui_close_soft"),
        TOGGLE_ON,
        create("toggle_on_soft"),
        TOGGLE_OFF,
        create("toggle_off_soft")
    );
    private static final Map<SoundEvent, SoundEvent> RETRO = Map.of(
        CLICK,
        create("ui_click_retro"),
        OPEN,
        create("ui_open_retro"),
        CLOSE,
        create("ui_close_retro"),
        TOGGLE_ON,
        create("toggle_on_retro"),
        TOGGLE_OFF,
        create("toggle_off_retro")
    );

    private ZenSounds() {
    }

    private static SoundEvent create(String name) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("zenclient", name));
    }

    private static ZenSounds.Pack pack() {
        return Modules.interfaceModule == null ? ZenSounds.Pack.NEON : Modules.interfaceModule.soundPack();
    }

    public static void play(SoundEvent sound, float volume) {
        SoundEvent played = sound;
        float pitch = 1.0F;
        switch (pack()) {
            case SOFT:
                played = SOFT.getOrDefault(sound, sound);
                break;
            case RETRO:
                played = RETRO.getOrDefault(sound, sound);
                break;
            case CLASSIC:
                if (sound == CLICK || sound == OPEN || sound == CLOSE) {
                    played = SoundEvents.UI_BUTTON_CLICK.value();
                    pitch = sound == OPEN ? 1.2F : (sound == CLOSE ? 0.8F : 1.0F);
                } else if (sound == TOGGLE_ON || sound == TOGGLE_OFF) {
                    played = SoundEvents.NOTE_BLOCK_PLING.value();
                    pitch = sound == TOGGLE_ON ? 1.6F : 1.0F;
                }
        }

        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(played, pitch, volume));
    }

    public enum Pack {
        NEON("Neon"),
        SOFT("Soft"),
        RETRO("Retro"),
        CLASSIC("Minecraft");

        private final String label;

        Pack(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}
