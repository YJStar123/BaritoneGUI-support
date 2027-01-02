package baritonegui.flight;

import baritonegui.BaritoneBridge;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Coordinates the Nether elytra flight panel with Baritone's public elytra
 * process and the pure-Java planning / tracking helpers in this package.
 * No Minecraft classes are referenced here so it is shared by every source tree.
 */
public final class FlightManager {

    public static final FlightSettings settings = FlightSettings.get();
    private static final FlightTracker tracker = new FlightTracker();

    private static Path surveyDir;
    private static boolean paused;
    private static boolean hasTarget;
    private static int targetX;
    private static int targetZ;

    private static String message;
    private static long messageUntil;
    private static String flightWorldKey = "";

    private static SurveyPlanner planner;
    private static SurveyPlanner.Config surveyConfig;
    private static boolean surveyActive;
    private static int surveyReached;
    private static String surveyWorldKey = "";
    private static Path surveyFile;

    private static long lastEtaNanos;
    private static double etaSmoothed = -1;
    private static double etaForRemaining = -1;
    private static long tickCounter;

    private FlightManager() {
    }

    public static void init(Path configDir) {
        settings.load(configDir.resolve("baritonegui_flight.properties"));
        FlightProfile.get().load(configDir.resolve("baritonegui_flight_stats.properties"));
        surveyDir = configDir.resolve("baritonegui");
    }

    // ---- Status accessors ----------------------------------------------------

    public static boolean hasTarget() {
        return hasTarget;
    }

    public static int targetX() {
        return targetX;
    }

    public static int targetZ() {
        return targetZ;
    }

    public static boolean isFlying() {
        return tracker.isRunning();
    }

    public static boolean isPaused() {
        return paused;
    }

    public static boolean isSurveyActive() {
        return surveyActive;
    }

    public static int surveyReached() {
        return surveyReached;
    }

    public static int surveyVisited() {
        return planner == null ? 0 : planner.visitedCount();
    }

    public static int surveyCandidates() {
        return planner == null ? 0 : planner.candidates().size();
    }

    public static double trackedDistance() {
        return tracker.distance();
    }

    public static double trackedSeconds() {
        return tracker.seconds();
    }

    public static long trackedRockets() {
        return tracker.rocketsUsed();
    }

    public static int trackedDurability() {
        return tracker.durabilityUsed();
    }

    public static double trackedSpeed() {
        return tracker.blocksPerMinute();
    }

    public static FlightProfile.Summary profile() {
        return FlightProfile.get().summary();
    }

    public static String message() {
        if (message == null) return null;
        if (System.currentTimeMillis() > messageUntil) {
            message = null;
            return null;
        }
        return message;
    }

    public static void clearMessage() {
        message = null;
    }

    private static void notify(String text) {
        message = text;
        messageUntil = System.currentTimeMillis() + 4500;
    }

    public static double remainingXZ(int px, int pz) {
        if (!hasTarget) return 0;
        return Math.hypot((double) targetX - px, (double) targetZ - pz);
    }

    // ---- Flight control ------------------------------------------------------

    public static String startFlight(int x, int z, int px, int pz, int durability, boolean inNether) {
        surveyActive = false;
        paused = false;
        String error = startFlightInternal(x, z, px, pz, durability, inNether, true, worldKeyOf(null));
        if (error != null) {
            surveyActive = false;
        }
        return error;
    }

    private static String worldKeyOf(String worldKey) {
        return worldKey == null ? "" : worldKey;
    }

    /**
     * @param requireNether true for manual elytra trips (Nether only); exploration
     *                      modes pass false so they can run in every dimension.
     */
    private static String startFlightInternal(int x, int z, int px, int pz, int durability,
                                              boolean inNether, boolean requireNether, String worldKey) {
        if (!BaritoneBridge.isAvailable()) return "未检测到 Baritone，无法控制飞行";
        if (requireNether && !inNether) return "进入下界后才能起飞";
        if (!BaritoneBridge.elytraAvailable()) return "当前 Baritone 版本不提供鞘翅接口";
        if (!BaritoneBridge.elytraLoaded()) return "鞘翅寻路不可用（当前系统未加载本地库）";
        if (Math.abs((long) x) > SurveyPlanner.WORLD_LIMIT || Math.abs((long) z) > SurveyPlanner.WORLD_LIMIT) {
            return "坐标必须位于 ±30,000,000 以内";
        }
        BaritoneBridge.setSetting("elytraTermsAccepted", Boolean.TRUE);
        BaritoneBridge.setSetting("elytraFireworkSpeed", settings.fireworkSpeed);
        if (!BaritoneBridge.elytraPathTo(x, z)) return "无法启动鞘翅飞行";
        if (!tracker.isRunning()) tracker.start(px, pz, durability);
        targetX = x;
        targetZ = z;
        hasTarget = true;
        paused = false;
        flightWorldKey = worldKeyOf(worldKey);
        etaSmoothed = -1;
        etaForRemaining = -1;
        lastEtaNanos = 0;
        message = null;
        return null;
    }

    public static String togglePause() {
        if (!hasTarget || !tracker.isRunning()) return "当前没有正在进行的飞行";
        if (paused) {
            if (!BaritoneBridge.elytraPathTo(targetX, targetZ)) return "无法恢复飞行";
            paused = false;
            notify("已恢复自动飞行");
            return null;
        }
        BaritoneBridge.cancelEverything();
        paused = true;
        notify("已暂停并接管，再按一次恢复");
        return null;
    }

    public static void stopFlight() {
        BaritoneBridge.cancelEverything();
        if (surveyActive) {
            finishSurveyInternal("探索已停止");
            return;
        }
        finishTracker();
        paused = false;
        hasTarget = false;
        etaSmoothed = -1;
        notify("已停止飞行");
    }

    private static void finishTracker() {
        if (tracker.isRunning()) tracker.finish();
    }

    // ---- Exploration ---------------------------------------------------------

    public static String startSurvey(int centerX, int centerZ, int px, int pz, int durability,
                                     boolean inNether, String worldKey) {
        if (surveyActive) return "请先结束当前探索";
        if (!BaritoneBridge.isAvailable()) return "未检测到 Baritone，无法开始探索";
        if (!BaritoneBridge.elytraAvailable()) return "当前 Baritone 版本不提供鞘翅接口";
        if (!BaritoneBridge.elytraLoaded()) return "鞘翅寻路不可用（当前系统未加载本地库）";
        SurveyPlanner.Config c = new SurveyPlanner.Config(
                centerX, centerZ, settings.surveyRadius, settings.surveySpacing, settings.surveyLimit,
                settings.surveySwitchDistance, settings.surveyRandom, settings.surveyMinLeg, settings.surveyMaxLeg,
                settings.surveyDirection, settings.surveyClockwise);
        if (!SurveyPlanner.valid(c)) {
            return "探索参数无效：请检查半径、间距、航段与换点距离";
        }
        if (surveyDir == null) return "配置目录不可用";
        try {
            Files.createDirectories(surveyDir);
        } catch (IOException e) {
            return "无法创建探索记录目录";
        }
        surveyWorldKey = worldKey == null ? "unknown" : worldKey;
        surveyFile = surveyDir.resolve("survey_" + FlightProfile.safeKey(surveyWorldKey) + ".properties");
        planner = new SurveyPlanner(c);
        planner.load(surveyFile);
        planner.resetSpiral();
        planner.mark(px, pz);
        int[] first = planner.next(px, pz);
        if (first == null) {
            planner = null;
            return "范围内没有符合条件的新目标";
        }
        String error = startFlightInternal(first[0], first[1], px, pz, durability, inNether, false, surveyWorldKey);
        if (error != null) {
            planner = null;
            return error;
        }
        surveyConfig = c;
        surveyActive = true;
        surveyReached = 0;
        planner.save(surveyFile);
        message = null;
        return null;
    }

    public static void stopSurvey() {
        if (!surveyActive) {
            stopFlight();
            return;
        }
        BaritoneBridge.cancelEverything();
        finishSurveyInternal("探索已停止");
    }

    private static void finishSurveyInternal(String reason) {
        finishTracker();
        if (planner != null && surveyFile != null) planner.save(surveyFile);
        surveyActive = false;
        paused = false;
        hasTarget = false;
        etaSmoothed = -1;
        notify(reason);
    }

    // ---- Per-tick update -----------------------------------------------------

    public static void tick(int px, int py, int pz, int durability, boolean fallFlying, boolean inNether,
                            int fireworksConsumed, String worldKey, long nowNanos) {
        tickCounter++;
        // Exploration modes work in every dimension, and manual flights track the
        // dimension they started in; switching dimension ends the active trip.
        if (tracker.isRunning() && worldKey != null && !worldKey.isEmpty()) {
            if (flightWorldKey.isEmpty()) {
                flightWorldKey = worldKey;
            } else if (!flightWorldKey.equals(worldKey)) {
                boolean wasSurvey = surveyActive;
                if (wasSurvey) {
                    finishSurveyInternal("世界已切换，探索结束");
                } else {
                    finishTracker();
                    paused = false;
                    hasTarget = false;
                    notify("世界已切换，飞行结束");
                }
                return;
            }
        }

        boolean active = BaritoneBridge.elytraActive();
        if (tracker.isRunning() && !paused && !active) {
            boolean wasSurvey = surveyActive;
            finishTracker();
            paused = false;
            hasTarget = false;
            if (wasSurvey) {
                finishSurveyInternal("探索已结束");
            } else {
                notify("已到达目标或飞行结束");
            }
            return;
        }

        tracker.tick(px, pz, fallFlying, durability, fireworksConsumed, paused, active, nowNanos);

        if (surveyActive && planner != null && tracker.isRunning() && !paused && active) {
            if (worldKey != null && !worldKey.equals(surveyWorldKey)) {
                finishSurveyInternal("世界已切换，探索结束");
                return;
            }
            if (fallFlying) planner.mark(px, pz);
            double dist = Math.hypot((double) targetX - px, (double) targetZ - pz);
            if (dist <= surveyConfig.switchDistance()) {
                planner.mark(targetX, targetZ);
                surveyReached++;
                if (surveyConfig.limit() > 0 && surveyReached >= surveyConfig.limit()) {
                    finishSurveyInternal("探索目标已完成");
                    return;
                }
                int[] next = planner.next(targetX, targetZ);
                if (next == null) {
                    finishSurveyInternal("探索目标已完成");
                    return;
                }
                if (!BaritoneBridge.elytraPathTo(next[0], next[1])) {
                    finishSurveyInternal("无法继续探索");
                    return;
                }
                targetX = next[0];
                targetZ = next[1];
                etaSmoothed = -1;
                etaForRemaining = -1;
                notify("下一个航点 " + targetX + ", " + targetZ);
            }
            if (tickCounter % 100 == 0) planner.save(surveyFile);
        }
    }

    // ---- Forecast ------------------------------------------------------------

    /**
     * Remaining flight forecast. Prefers live samples once available and blends
     * them with the long-term profile; returns null when neither has enough data.
     */
    public static Forecast estimate(double remaining) {
        FlightTracker.Estimate live = tracker.isRunning() && !paused ? tracker.liveEstimate(remaining) : null;
        FlightProfile.Estimate hist = FlightProfile.get().estimate(remaining);
        if (live == null && hist == null) return null;
        if (live != null && hist != null) {
            long seconds = Math.round(hist.seconds() * 0.7 + live.seconds() * 0.3);
            long rockets = live.rockets() >= 0 ? live.rockets() : hist.rockets();
            long durability = live.durability() >= 0 ? live.durability() : hist.durability();
            return new Forecast(seconds, rockets, durability);
        }
        if (live != null) return new Forecast(live.seconds(), live.rockets(), live.durability());
        return new Forecast(hist.seconds(), hist.rockets(), hist.durability());
    }

    /** ETA with gentle smoothing so the displayed countdown does not flicker. */
    public static long displayedSeconds(double remaining) {
        Forecast f = estimate(remaining);
        if (f == null) {
            etaSmoothed = -1;
            etaForRemaining = remaining;
            return -1;
        }
        long now = System.nanoTime();
        if (etaSmoothed < 0 || Math.abs(remaining - etaForRemaining) > 400) {
            etaSmoothed = f.seconds();
            lastEtaNanos = now;
            etaForRemaining = remaining;
            return Math.round(etaSmoothed);
        }
        double dt = lastEtaNanos == 0 ? 0 : Math.min(1.0, (now - lastEtaNanos) / 1e9);
        lastEtaNanos = now;
        etaForRemaining = remaining;
        etaSmoothed = Theme.approach(etaSmoothed, f.seconds(), dt, 1.2);
        return Math.round(etaSmoothed);
    }

    public record Forecast(long seconds, long rockets, long durability) {
    }
}
