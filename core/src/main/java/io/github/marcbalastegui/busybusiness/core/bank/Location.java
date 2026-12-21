package io.github.marcbalastegui.busybusiness.core.bank;

/** Where something is in the world, in blocks (only the horizontal plane matters). */
public record Location(int x, int z) {
    public double distanceTo(Location other) {
        double dx = x - other.x, dz = z - other.z;
        return Math.sqrt(dx * dx + dz * dz);
    }
}
