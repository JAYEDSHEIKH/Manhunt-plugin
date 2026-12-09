package io.github.manhunt.ability;

public enum AbilityType {
    DANGER_ZONE("danger_zone", "Danger Zone"),
    FLIGHT("flight", "Flight");

    private final String id;
    private final String display;

    AbilityType(String id, String display) {
        this.id = id;
        this.display = display;
    }

    public String id() {
        return id;
    }

    public String display() {
        return display;
    }

    public static AbilityType fromId(String id) {
        for (AbilityType type : values()) {
            if (type.id.equalsIgnoreCase(id)) {
                return type;
            }
        }
        return null;
    }
}
