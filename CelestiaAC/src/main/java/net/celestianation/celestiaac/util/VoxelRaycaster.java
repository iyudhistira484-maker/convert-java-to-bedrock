package net.celestianation.celestiaac.util;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * Fast 3D DDA voxel raycaster operating strictly on loaded chunks (main thread safe).
 * Used by Anti-Freecam (wall-piercing block/container interact checks) and Anti-ESP (occlusion culling).
 */
public final class VoxelRaycaster {
    private VoxelRaycaster() {}

    /**
     * Checks if there is at least one solid opaque occluding block strictly between start and target.
     * Returns false immediately if any traversed chunk is unloaded to avoid chunk-loading lag or false flags.
     */
    public static boolean isOccluded(World world, Location start, Location target, boolean ignoreTargetBlock) {
        if (world == null || start == null || target == null) {
            return false;
        }
        return isOccluded(
                world,
                start.getX(), start.getY(), start.getZ(),
                target.getX(), target.getY(), target.getZ(),
                ignoreTargetBlock ? target.getBlockX() : Integer.MIN_VALUE,
                ignoreTargetBlock ? target.getBlockY() : Integer.MIN_VALUE,
                ignoreTargetBlock ? target.getBlockZ() : Integer.MIN_VALUE
        );
    }

    public static boolean isOccludedToBlock(World world, Location eye, Block targetBlock) {
        if (world == null || eye == null || targetBlock == null) {
            return false;
        }
        int tx = targetBlock.getX();
        int ty = targetBlock.getY();
        int tz = targetBlock.getZ();
        // Test center, inner corners, and exposed outer face centers to avoid false positives when
        // peeking past a corner or instamining stone blocks one behind another.
        double[][] innerOffsets = {
                {0.5, 0.5, 0.5},
                {0.15, 0.5, 0.15},
                {0.85, 0.5, 0.85},
                {0.15, 0.5, 0.85},
                {0.85, 0.5, 0.15},
                {0.5, 0.88, 0.5},
                {0.5, 0.12, 0.5}
        };
        for (double[] off : innerOffsets) {
            if (!isOccluded(world, eye.getX(), eye.getY(), eye.getZ(),
                    tx + off[0], ty + off[1], tz + off[2], tx, ty, tz)) {
                return false;
            }
        }
        int[][] faceDirs = {
                {1, 0, 0}, {-1, 0, 0},
                {0, 1, 0}, {0, -1, 0},
                {0, 0, 1}, {0, 0, -1}
        };
        for (int[] dir : faceDirs) {
            int nx = tx + dir[0];
            int ny = ty + dir[1];
            int nz = tz + dir[2];
            if (ny < world.getMinHeight() || ny >= world.getMaxHeight() || !world.isChunkLoaded(nx >> 4, nz >> 4)) {
                continue;
            }
            if (isFullOccluder(world.getBlockAt(nx, ny, nz).getType())) {
                continue;
            }
            double px = tx + 0.5 + dir[0] * 0.52;
            double py = ty + 0.5 + dir[1] * 0.52;
            double pz = tz + 0.5 + dir[2] * 0.52;
            if (!isOccluded(world, eye.getX(), eye.getY(), eye.getZ(), px, py, pz, tx, ty, tz)) {
                return false;
            }
        }
        return true;
    }

    public static boolean isOccluded(
            World world,
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            int skipX, int skipY, int skipZ
    ) {
        double dx = x1 - x0;
        double dy = y1 - y0;
        double dz = z1 - z0;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq < 0.04) {
            return false;
        }

        int x = floor(x0);
        int y = floor(y0);
        int z = floor(z0);
        int endX = floor(x1);
        int endY = floor(y1);
        int endZ = floor(z1);

        int stepX = dx > 0 ? 1 : (dx < 0 ? -1 : 0);
        int stepY = dy > 0 ? 1 : (dy < 0 ? -1 : 0);
        int stepZ = dz > 0 ? 1 : (dz < 0 ? -1 : 0);

        double tDeltaX = stepX != 0 ? Math.abs(1.0 / dx) : Double.POSITIVE_INFINITY;
        double tDeltaY = stepY != 0 ? Math.abs(1.0 / dy) : Double.POSITIVE_INFINITY;
        double tDeltaZ = stepZ != 0 ? Math.abs(1.0 / dz) : Double.POSITIVE_INFINITY;

        double tMaxX = stepX > 0 ? ((x + 1.0 - x0) * tDeltaX) : (stepX < 0 ? ((x0 - x) * tDeltaX) : Double.POSITIVE_INFINITY);
        double tMaxY = stepY > 0 ? ((y + 1.0 - y0) * tDeltaY) : (stepY < 0 ? ((y0 - y) * tDeltaY) : Double.POSITIVE_INFINITY);
        double tMaxZ = stepZ > 0 ? ((z + 1.0 - z0) * tDeltaZ) : (stepZ < 0 ? ((z0 - z) * tDeltaZ) : Double.POSITIVE_INFINITY);

        int maxSteps = Math.min(96, (int) Math.ceil(Math.sqrt(distSq) * 2.5) + 4);
        int minH = world.getMinHeight();
        int maxH = world.getMaxHeight();

        for (int i = 0; i < maxSteps; i++) {
            if (x == endX && y == endY && z == endZ) {
                return false;
            }
            if (tMaxX < tMaxY) {
                if (tMaxX < tMaxZ) {
                    x += stepX;
                    tMaxX += tDeltaX;
                } else {
                    z += stepZ;
                    tMaxZ += tDeltaZ;
                }
            } else {
                if (tMaxY < tMaxZ) {
                    y += stepY;
                    tMaxY += tDeltaY;
                } else {
                    z += stepZ;
                    tMaxZ += tDeltaZ;
                }
            }
            if (x == skipX && y == skipY && z == skipZ) {
                return false;
            }
            if (x == endX && y == endY && z == endZ) {
                return false;
            }
            if (y < minH || y >= maxH) {
                continue;
            }
            if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                return false;
            }
            Material mat = world.getBlockAt(x, y, z).getType();
            if (isFullOccluder(mat)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Conservative full-cube occluder test so players can never be falsely blocked by slabs, stairs,
     * fences, glass, leaves, doors, trapdoors, snow, water, or carpets.
     */
    public static boolean isFullOccluder(Material mat) {
        if (mat == null || mat.isAir() || !mat.isSolid() || !mat.isOccluding()) {
            return false;
        }
        // Double-check against a few edge blocks that report occluding on some versions.
        return switch (mat) {
            case BARRIER, SPAWNER, BEACON, GLASS, TINTED_GLASS, ICE, PACKED_ICE, BLUE_ICE,
                 SLIME_BLOCK, HONEY_BLOCK, PISTON, STICKY_PISTON, MOVING_PISTON,
                 SCAFFOLDING, POWDER_SNOW -> false;
            default -> {
                String n = mat.name();
                yield !n.contains("GLASS") && !n.contains("LEAVES") && !n.contains("DOOR")
                        && !n.contains("FENCE") && !n.contains("WALL") && !n.contains("SLAB")
                        && !n.contains("STAIRS") && !n.contains("SHULKER") && !n.contains("CHEST")
                        && !n.contains("SIGN") && !n.contains("BED");
            }
        };
    }

    private static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }
}
