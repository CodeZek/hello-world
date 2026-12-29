package vincent;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.function.Predicate;

/** Fast block search in loaded chunks; sections that cannot contain a match are skipped through their palette. */
final class Finder {
    static BlockPos nearest(ServerLevel l, BlockPos c, Predicate<BlockState> want, int r, int ry, Predicate<BlockPos> ok) {
        BlockPos best = null;
        double top = Double.MAX_VALUE;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int minY = Math.max(l.getMinBuildHeight(), c.getY() - ry), maxY = Math.min(l.getMaxBuildHeight() - 1, c.getY() + ry);
        for (int cx = c.getX() - r >> 4; cx <= c.getX() + r >> 4; cx++) for (int cz = c.getZ() - r >> 4; cz <= c.getZ() + r >> 4; cz++) {
            LevelChunk ch = l.getChunkSource().getChunkNow(cx, cz);
            if (ch == null) continue;
            for (int sy = minY >> 4; sy <= maxY >> 4; sy++) {
                LevelChunkSection sec = ch.getSection(ch.getSectionIndexFromSectionY(sy));
                if (sec.hasOnlyAir() || !sec.maybeHas(want)) continue;
                int bx = cx << 4, by = SectionPos.sectionToBlockCoord(sy), bz = cz << 4;
                for (int i = 0; i < 4096; i++) {
                    int x = bx + (i & 15), y = by + (i >> 8), z = bz + (i >> 4 & 15);
                    if (y < minY || y > maxY) continue;
                    double dx = x - c.getX(), dy = (y - c.getY()) * 1.5, dz = z - c.getZ(), d = dx * dx + dy * dy + dz * dz;
                    if (d >= top || dx * dx > r * r || dz * dz > r * r) continue;
                    if (!want.test(sec.getBlockState(i & 15, i >> 8, i >> 4 & 15))) continue;
                    m.set(x, y, z);
                    if (!ok.test(m)) continue;
                    top = d;
                    best = m.immutable();
                }
            }
        }
        return best;
    }

    /** Every kind of block present around c, read from the section palettes. */
    static java.util.Set<net.minecraft.world.level.block.Block> around(ServerLevel l, BlockPos c) {
        java.util.Set<net.minecraft.world.level.block.Block> out = new java.util.HashSet<>();
        for (int cx = -3; cx <= 3; cx++) for (int cz = -3; cz <= 3; cz++) {
            LevelChunk ch = l.getChunkSource().getChunkNow((c.getX() >> 4) + cx, (c.getZ() >> 4) + cz);
            if (ch == null) continue;
            for (int sy = -1; sy <= 1; sy++) {
                int i = ch.getSectionIndex(c.getY() + sy * 16);
                if (i >= 0 && i < ch.getSectionsCount() && !ch.getSection(i).hasOnlyAir()) ch.getSection(i).maybeHas(s -> { out.add(s.getBlock()); return false; });
            }
        }
        return out;
    }

    static boolean exposed(ServerLevel l, BlockPos p) {
        for (Direction d : Direction.values()) {
            BlockPos n = p.relative(d);
            BlockState s = l.getBlockState(n);
            if (s.isAir() || !s.isSolidRender(l, n) && s.getFluidState().isEmpty()) return true;
        }
        return false;
    }
}
