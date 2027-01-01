package baritonegui.flight;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Random;
import java.util.Set;

/**
 * Waypoint planner for Nether exploration. Supports random roaming (bounded leg
 * length, preferring less-flown directions) and an outward square spiral. Flown
 * 32x32 block regions are remembered per world and player so a later session
 * keeps avoiding already-covered terrain.
 */
public final class SurveyPlanner {

    public static final int WORLD_LIMIT = 29_999_983;
    public static final int CELL = 32;

    private final Config config;
    private final Set<Long> visited = new HashSet<>();
    private final List<int[]> candidates = new ArrayList<>();
    private final Random random = new Random();
    private int spiralIndex;
    private List<int[]> randomOrder;

    public SurveyPlanner(Config config) {
        this.config = config;
        buildCandidates();
    }

    public Config config() {
        return config;
    }

    private void buildCandidates() {
        candidates.clear();
        int rings = config.radius / config.spacing;
        int x = 0;
        int z = 0;
        int direction = config.direction;
        int[] dx = {0, 1, 0, -1};
        int[] dz = {-1, 0, 1, 0};
        // Two runs of each length trace an outward square spiral.
        for (int length = 1; length <= 2 * rings + 1; length++) {
            for (int side = 0; side < 2; side++) {
                for (int step = 0; step < length; step++) {
                    if (Math.abs(x) <= rings && Math.abs(z) <= rings) {
                        int cx = config.centerX + x * config.spacing;
                        int cz = config.centerZ + z * config.spacing;
                        if (Math.abs((long) cx) <= WORLD_LIMIT && Math.abs((long) cz) <= WORLD_LIMIT) {
                            candidates.add(new int[]{cx, cz});
                        }
                    }
                    x += dx[direction];
                    z += dz[direction];
                }
                direction = (direction + (config.clockwise ? 1 : 3)) % 4;
            }
        }
        randomOrder = new ArrayList<>(candidates);
        Collections.shuffle(randomOrder, random);
    }

    public void resetSpiral() {
        spiralIndex = 0;
    }

    /** Next waypoint from the given position, or null when no candidate qualifies. */
    public int[] next(int fromX, int fromZ) {
        if (config.random) {
            return nextRandom(fromX, fromZ);
        }
        while (spiralIndex < candidates.size()) {
            int[] candidate = candidates.get(spiralIndex++);
            double dist = Math.hypot(candidate[0] - fromX, candidate[1] - fromZ);
            if (dist >= config.switchDistance + 16 && !isVisited(candidate[0], candidate[1])) {
                return candidate;
            }
        }
        return null;
    }

    private int[] nextRandom(int fromX, int fromZ) {
        if (randomOrder.isEmpty()) return null;
        int start = random.nextInt(randomOrder.size());
        int[] best = null;
        int bestCoverage = 0;
        int checked = 0;
        for (int i = 0; i < randomOrder.size() && checked < 16; i++) {
            int[] candidate = randomOrder.get((start + i) % randomOrder.size());
            double dist = Math.hypot(candidate[0] - fromX, candidate[1] - fromZ);
            if (dist < config.minLeg || dist > config.maxLeg || isVisited(candidate[0], candidate[1])) continue;
            checked++;
            int coverage = coverage(fromX, fromZ, candidate[0], candidate[1]);
            if (coverage >= 3) return candidate;
            if (best == null || coverage > bestCoverage) {
                best = candidate;
                bestCoverage = coverage;
            }
        }
        if (best != null) return best;
        // Widen the search when the preferred leg window is exhausted.
        for (int i = 0; i < randomOrder.size(); i++) {
            int[] candidate = randomOrder.get((start + i) % randomOrder.size());
            if (!isVisited(candidate[0], candidate[1])) return candidate;
        }
        return null;
    }

    private int coverage(int fromX, int fromZ, int toX, int toZ) {
        int count = 0;
        for (int q = 1; q <= 3; q++) {
            int x = fromX + (toX - fromX) * q / 4;
            int z = fromZ + (toZ - fromZ) * q / 4;
            if (!isVisited(x, z)) count++;
        }
        return count;
    }

    public void mark(int x, int z) {
        visited.add(cell(x, z));
    }

    public boolean isVisited(int x, int z) {
        return visited.contains(cell(x, z));
    }

    public int visitedCount() {
        return visited.size();
    }

    public List<int[]> candidates() {
        return candidates;
    }

    private static long cell(int x, int z) {
        return ((long) Math.floorDiv(x, CELL) << 32) | (Math.floorDiv(z, CELL) & 0xFFFFFFFFL);
    }

    public void load(Path file) {
        if (file == null || !Files.isRegularFile(file)) return;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file)) {
            p.load(r);
        } catch (IOException | IllegalArgumentException e) {
            return;
        }
        String raw = p.getProperty("visited", "");
        if (!raw.isEmpty()) {
            for (String part : raw.split(",")) {
                try {
                    visited.add(Long.parseUnsignedLong(part.trim(), 16));
                } catch (NumberFormatException ignored) {
                }
            }
        }
    }

    public void save(Path file) {
        if (file == null) return;
        Properties p = new Properties();
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (long cell : visited) {
            if (!first) sb.append(',');
            sb.append(Long.toUnsignedString(cell, 16));
            first = false;
        }
        p.setProperty("visited", sb.toString());
        p.setProperty("centerX", Integer.toString(config.centerX));
        p.setProperty("centerZ", Integer.toString(config.centerZ));
        try {
            if (file.getParent() != null) Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file)) {
                p.store(w, "BaritoneGUI survey history");
            }
        } catch (IOException ignored) {
        }
    }

    public static boolean valid(Config c) {
        return Math.abs((long) c.centerX) <= WORLD_LIMIT && Math.abs((long) c.centerZ) <= WORLD_LIMIT
                && c.spacing >= 160 && c.spacing <= 16384
                && c.radius >= c.spacing && c.radius <= 1_000_000
                && c.radius / c.spacing <= 128
                && c.limit >= 0 && c.limit <= 100000
                && c.switchDistance >= 52 && c.switchDistance <= c.spacing / 2
                && (!c.random || (c.minLeg >= c.switchDistance + 16 && c.maxLeg >= c.minLeg && c.maxLeg <= 2_000_000))
                && c.direction >= 0 && c.direction < 4;
    }

    public record Config(int centerX, int centerZ, int radius, int spacing, int limit, int switchDistance,
                         boolean random, int minLeg, int maxLeg, int direction, boolean clockwise) {
    }
}
