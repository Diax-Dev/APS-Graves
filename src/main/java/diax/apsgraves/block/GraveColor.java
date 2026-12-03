package diax.apsgraves.block;

import net.minecraft.util.StringIdentifiable;

public enum GraveColor implements StringIdentifiable {
    RED("red"),
    ORANGE("orange"),
    YELLOW("yellow"),
    GREEN("green"),
    BLUE("blue"),
    INDIGO("indigo"),
    VIOLET("violet"),
    SHINY("shiny");

    private final String id;

    GraveColor(String id) {
        this.id = id;
    }

    @Override
    public String asString() {
        return id;
    }

    public static GraveColor byName(String name) {
        if (name == null) return null;
        for (GraveColor color : values()) {
            if (color.id.equalsIgnoreCase(name.trim())) return color;
        }
        return null;
    }

    public static GraveColor byIndex(int index) {
        GraveColor[] all = values();
        return all[Math.floorMod(index, all.length)];
    }
}
