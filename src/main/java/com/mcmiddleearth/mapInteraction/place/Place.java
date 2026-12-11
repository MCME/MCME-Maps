package com.mcmiddleearth.mapInteraction.place;

/** A public warp of MCME-Warps that the book can send players to. */
public record Place(String name, String server, String world, double x, double y, double z, float yaw, float pitch) {
}
