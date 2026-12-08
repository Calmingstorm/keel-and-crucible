package com.gregtechceu.gtceu.api.machine;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** Block state used by single-block machine models; it does not run recipes. */
public enum MachineRecipeStatus implements StringRepresentable {

    IDLE("idle", false),
    WORKING("working", true),
    WAITING("waiting", true),
    SUSPEND("suspend", false);

    public static final EnumProperty<MachineRecipeStatus> PROPERTY = EnumProperty.create("recipe_logic_status",
            MachineRecipeStatus.class);

    private final String name;
    private final boolean active;

    MachineRecipeStatus(String name, boolean active) {
        this.name = name;
        this.active = active;
    }

    public boolean isActive() {
        return active;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
