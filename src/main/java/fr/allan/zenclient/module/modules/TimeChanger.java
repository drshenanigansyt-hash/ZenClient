package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;

/** Client-side time of day and weather: only your screen changes, the server and other players see the real ones. */
public class TimeChanger extends Module {
    private final Setting.Choice<Time> time = this.add(new Setting.Choice<>("Time", "Time of day you see", Time.NOON));
    private final Setting.Choice<Weather> weather = this.add(new Setting.Choice<>("Weather", "Weather you see", Weather.CLEAR));

    public TimeChanger() {
        super("Time Changer", "Pick the time of day and the weather you see. Only on your screen: the server's are unchanged.", Category.RENDER);
    }

    @Override
    public void onTick() {
        if (MC.level == null) {
            return;
        }
        // set every tick: the server keeps sending its own time and weather
        if (this.time.get() != Time.REAL) {
            MC.level.getLevelData().setDayTime(this.time.get().ticks);
        }
        switch (this.weather.get()) {
            case CLEAR -> {
                MC.level.setRainLevel(0.0F);
                MC.level.setThunderLevel(0.0F);
            }
            case RAIN -> {
                MC.level.setRainLevel(1.0F);
                MC.level.setThunderLevel(0.0F);
            }
            case THUNDER -> {
                MC.level.setRainLevel(1.0F);
                MC.level.setThunderLevel(1.0F);
            }
            default -> {
            }
        }
    }

    public enum Time {
        REAL("Real", 0L),
        SUNRISE("Sunrise", 23000L),
        MORNING("Morning", 1000L),
        NOON("Noon", 6000L),
        SUNSET("Sunset", 12500L),
        NIGHT("Night", 14000L),
        MIDNIGHT("Midnight", 18000L);

        private final String label;
        final long ticks;

        Time(String label, long ticks) {
            this.label = label;
            this.ticks = ticks;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }

    public enum Weather {
        REAL("Real"),
        CLEAR("Clear"),
        RAIN("Rain"),
        THUNDER("Thunder");

        private final String label;

        Weather(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}
