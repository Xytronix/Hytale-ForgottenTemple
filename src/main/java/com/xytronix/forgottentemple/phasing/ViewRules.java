package com.xytronix.forgottentemple.phasing;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.ToIntFunction;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The phased cells resolved to block ids and grouped per 32x32x32 section, plus the pure view decision (which look a
 * player sees at a position, see {@link PhaseCell}). No server types: built from the cells and an id resolver.
 */
final class ViewRules {
    /** Resolves a block key + state to its block id, or a negative value when the asset is missing. */
    interface Resolver {
        int id(@Nonnull String block, @Nullable String state);
    }

    /** A resolved look: block id plus filler/rotation ({@code -1} keeps the world's value). */
    record Resolved(int block, int filler, int rotation) {}

    /** One phased position: its cells (ascending minLevel) and every block id that counts as one of its looks. */
    static final class Position {
        final int index;
        final int[] knownIds;
        final int[] keyOf;
        final int[] minLevel;
        final Resolved[] below;
        final Resolved[] reached;

        Position(int index, int[] knownIds, int[] keyOf, int[] minLevel, Resolved[] below, Resolved[] reached) {
            this.index = index;
            this.knownIds = knownIds;
            this.keyOf = keyOf;
            this.minLevel = minLevel;
            this.below = below;
            this.reached = reached;
        }

        boolean isKnown(int blockId) {
            return Arrays.binarySearch(knownIds, blockId) >= 0;
        }

        /** The look for the given per-key satisfied-threshold counts (see {@link Section#signature}). */
        @Nonnull
        Resolved look(@Nonnull int[] levels) {
            for (int c = minLevel.length - 1; c >= 0; c--) {
                if (levels[keyOf[c]] >= minLevel[c]) {
                    return reached[c];
                }
            }
            return below[0];
        }
    }

    /** The phased positions of one section and the keys/thresholds that decide them. */
    static final class Section {
        final int sx;
        final int sy;
        final int sz;
        final String[] keys;
        /** Per key: ascending distinct minLevels used in this section. */
        final int[][] thresholds;

        final Position[] positions;
        private final SectionCodec.IntIntMap byIndex;

        Section(int sx, int sy, int sz, String[] keys, int[][] thresholds, Position[] positions) {
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;
            this.keys = keys;
            this.thresholds = thresholds;
            this.positions = positions;
            this.byIndex = new SectionCodec.IntIntMap(positions.length);
            for (int i = 0; i < positions.length; i++) {
                byIndex.put(positions[i].index, i);
            }
        }

        @Nullable
        Position at(int index) {
            int i = byIndex.get(index);
            return i < 0 ? null : positions[i];
        }

        /**
         * The player's view signature for this section: per key the number of satisfied thresholds, mixed radix.
         * Two players with the same signature see the same section.
         */
        long signature(@Nonnull ToIntFunction<String> level) {
            long sig = 0;
            for (int k = 0; k < keys.length; k++) {
                int[] t = thresholds[k];
                int lvl = level.applyAsInt(keys[k]);
                int satisfied = 0;
                while (satisfied < t.length && lvl >= t[satisfied]) {
                    satisfied++;
                }
                sig = sig * (t.length + 1) + satisfied;
            }
            return sig;
        }

        /** Per key the lowest level that yields the signature (input for {@link Position#look}). */
        @Nonnull
        int[] levelsOf(long signature) {
            int[] levels = new int[keys.length];
            for (int k = keys.length - 1; k >= 0; k--) {
                int[] t = thresholds[k];
                int satisfied = (int) (signature % (t.length + 1));
                signature /= t.length + 1;
                levels[k] = satisfied == 0 ? Integer.MIN_VALUE : t[satisfied - 1];
            }
            return levels;
        }

        /**
         * Applies the view of {@code signature} to decoded section arrays; swaps only positions whose world block is
         * one of their known looks. Returns whether anything changed.
         */
        boolean apply(long signature, @Nonnull int[] blocks, @Nonnull int[] fillers, @Nonnull int[] rotations) {
            int[] levels = levelsOf(signature);
            boolean changed = false;
            for (Position p : positions) {
                int i = p.index;
                if (!p.isKnown(blocks[i])) {
                    continue;
                }
                Resolved look = p.look(levels);
                int filler = look.filler() >= 0 ? look.filler() : fillers[i];
                int rotation = look.rotation() >= 0 ? look.rotation() : rotations[i];
                if (blocks[i] != look.block() || fillers[i] != filler || rotations[i] != rotation) {
                    blocks[i] = look.block();
                    fillers[i] = filler;
                    rotations[i] = rotation;
                    changed = true;
                }
            }
            return changed;
        }
    }

    private final Map<Long, Section> sections;
    private final Section[] list;
    private final int minSx;
    private final int maxSx;
    private final int minSy;
    private final int maxSy;
    private final int minSz;
    private final int maxSz;
    /** Every cell resolved. */
    final boolean complete;

    final int cellCount;

    private ViewRules(Map<Long, Section> sections, boolean complete, int cellCount) {
        this.sections = sections;
        this.list = sections.values().toArray(Section[]::new);
        this.complete = complete;
        this.cellCount = cellCount;
        int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y0 = x0, y1 = x1, z0 = x0, z1 = x1;
        for (Section s : list) {
            x0 = Math.min(x0, s.sx);
            x1 = Math.max(x1, s.sx);
            y0 = Math.min(y0, s.sy);
            y1 = Math.max(y1, s.sy);
            z0 = Math.min(z0, s.sz);
            z1 = Math.max(z1, s.sz);
        }
        minSx = x0;
        maxSx = x1;
        minSy = y0;
        maxSy = y1;
        minSz = z0;
        maxSz = z1;
    }

    static long key(int sx, int sy, int sz) {
        return ((long) (sx & 0x1FFFFF) << 42) | ((long) (sy & 0x1FFFFF) << 21) | (sz & 0x1FFFFF);
    }

    /** The section's rules, {@code null} for a section without phased cells (bounding box first, no allocation). */
    @Nullable
    Section section(int sx, int sy, int sz) {
        if (sx < minSx || sx > maxSx || sy < minSy || sy > maxSy || sz < minSz || sz > maxSz) {
            return null;
        }
        return sections.get(key(sx, sy, sz));
    }

    @Nonnull
    Section[] sections() {
        return list;
    }

    /** Resolves and groups {@code cells}; cells with a missing block id are left out ({@link #complete} false). */
    @Nonnull
    static ViewRules build(@Nonnull List<PhaseCell> cells, @Nonnull Resolver resolver) {
        boolean complete = true;
        int used = 0;
        // section key -> block index -> cells at that position
        Map<Long, Map<Integer, List<PhaseCell>>> bySection = new LinkedHashMap<>();
        Map<PhaseCell, Resolved[]> resolved = new HashMap<>();
        for (PhaseCell cell : cells) {
            Resolved below = resolve(cell.below(), resolver);
            Resolved reached = resolve(cell.reached(), resolver);
            if (below == null || reached == null) {
                complete = false;
                continue;
            }
            used++;
            resolved.put(cell, new Resolved[] {below, reached});
            bySection
                    .computeIfAbsent(key(cell.x() >> 5, cell.y() >> 5, cell.z() >> 5), k -> new LinkedHashMap<>())
                    .computeIfAbsent(SectionCodec.index(cell.x(), cell.y(), cell.z()), k -> new ArrayList<>())
                    .add(cell);
        }
        Map<Long, Section> sections = new HashMap<>();
        for (Map.Entry<Long, Map<Integer, List<PhaseCell>>> e : bySection.entrySet()) {
            Map<String, TreeSet<Integer>> thresholds = new LinkedHashMap<>();
            for (List<PhaseCell> at : e.getValue().values()) {
                for (PhaseCell c : at) {
                    thresholds.computeIfAbsent(c.key(), k -> new TreeSet<>()).add(c.minLevel());
                }
            }
            String[] keys = thresholds.keySet().toArray(String[]::new);
            int[][] t = new int[keys.length][];
            for (int k = 0; k < keys.length; k++) {
                t[k] = thresholds.get(keys[k]).stream()
                        .mapToInt(Integer::intValue)
                        .toArray();
            }
            List<Position> positions = new ArrayList<>();
            PhaseCell first = null;
            for (Map.Entry<Integer, List<PhaseCell>> at : e.getValue().entrySet()) {
                List<PhaseCell> sorted = new ArrayList<>(at.getValue());
                sorted.sort((a, b) -> Integer.compare(a.minLevel(), b.minLevel()));
                first = sorted.get(0);
                int n = sorted.size();
                int[] keyOf = new int[n];
                int[] minLevel = new int[n];
                Resolved[] below = new Resolved[n];
                Resolved[] reached = new Resolved[n];
                TreeSet<Integer> known = new TreeSet<>();
                for (int c = 0; c < n; c++) {
                    PhaseCell cell = sorted.get(c);
                    keyOf[c] = Arrays.asList(keys).indexOf(cell.key());
                    minLevel[c] = cell.minLevel();
                    Resolved[] r = resolved.get(cell);
                    below[c] = r[0];
                    reached[c] = r[1];
                    known.add(r[0].block());
                    known.add(r[1].block());
                }
                positions.add(new Position(
                        at.getKey(),
                        known.stream().mapToInt(Integer::intValue).toArray(),
                        keyOf,
                        minLevel,
                        below,
                        reached));
            }
            sections.put(
                    e.getKey(),
                    new Section(
                            first.x() >> 5,
                            first.y() >> 5,
                            first.z() >> 5,
                            keys,
                            t,
                            positions.toArray(Position[]::new)));
        }
        return new ViewRules(sections, complete, used);
    }

    @Nullable
    private static Resolved resolve(@Nonnull PhaseCell.Look look, @Nonnull Resolver resolver) {
        if (look.isEmpty()) {
            return new Resolved(0, look.filler(), look.rotation());
        }
        int id = resolver.id(look.block(), look.state());
        return id < 0 ? null : new Resolved(id, look.filler(), look.rotation());
    }
}
