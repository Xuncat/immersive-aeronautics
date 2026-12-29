package com.immersiveaeronautics.multiblock;

import net.minecraft.core.Direction;

/** A port in template coordinates; its face points out of the machine. */
public record IndustrialPort(Type type, String role, Direction face) {
    public enum Type { FLUID, ITEM, ENERGY, REDSTONE, PANEL, HATCH, SIDE_MOUNT }

    /** The blue marker is reserved for fluid intakes, including the refrigerant inlet. */
    public boolean isFluidInput() {
        return type == Type.FLUID && switch (role) {
            case "input", "water", "coolant", "fuel", "oxidizer" -> true;
            default -> false;
        };
    }
}
