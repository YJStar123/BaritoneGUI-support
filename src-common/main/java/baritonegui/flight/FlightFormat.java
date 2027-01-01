package baritonegui.flight;

import java.util.Locale;
import java.util.StringJoiner;

/** Human friendly formatting of distances, durations and supplies. */
public final class FlightFormat {

    private FlightFormat() {
    }

    public static String distance(double blocks, boolean tenThousands, boolean english) {
        if (!Double.isFinite(blocks)) return "--";
        double abs = Math.abs(blocks);
        if (abs < 1000) return Math.round(blocks) + (english ? " b" : " 格");
        double unit = tenThousands ? 10000.0 : 1000.0;
        String suffix = tenThousands ? (english ? "×10k" : "万格") : (english ? "k" : "千格");
        return String.format(Locale.ROOT, "%.2f %s", blocks / unit, suffix);
    }

    public static String compactDistance(double blocks, boolean tenThousands, boolean english) {
        if (blocks < 1000) return Math.round(blocks) + (english ? "b" : "格");
        if (tenThousands && !english) return String.format(Locale.ROOT, "%.1f万", blocks / 10000.0);
        return String.format(Locale.ROOT, "%.1fk", blocks / 1000.0);
    }

    public static String duration(long seconds, boolean english) {
        if (seconds < 0) return "--";
        if (seconds < 60) return english ? "<1 min" : "不到 1 分钟";
        long minutes = Math.round(seconds / 60.0);
        long h = minutes / 60;
        long m = minutes % 60;
        if (h > 0) return english ? h + " h " + m + " min" : h + " 小时 " + m + " 分钟";
        return english ? m + " min" : m + " 分钟";
    }

    public static String compactDuration(long seconds) {
        if (seconds < 0) return "--";
        long minutes = Math.max(1, Math.round(seconds / 60.0));
        if (minutes >= 60) return minutes / 60 + "h" + String.format(Locale.ROOT, "%02dm", minutes % 60);
        return minutes + "m";
    }

    public static String clock(long seconds) {
        if (seconds < 0) return "--:--";
        long s = seconds % 60;
        long m = (seconds / 60) % 60;
        long h = seconds / 3600;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) : String.format(Locale.ROOT, "%02d:%02d", m, s);
    }

    public static String rockets(long count, boolean english) {
        if (count < 0) return english ? "More flight data needed" : "飞行数据不足";
        if (count == 0) return english ? "0 rockets" : "0 个";
        long boxes = count / (27 * 64);
        long stacks = count / 64 % 27;
        long loose = count % 64;
        StringJoiner joiner = new StringJoiner(" ");
        if (boxes > 0) joiner.add(boxes + (english ? (boxes == 1 ? " box" : " boxes") : " 盒"));
        if (stacks > 0) joiner.add(stacks + (english ? " stk" : " 组"));
        if (loose > 0) joiner.add(loose + (english ? " loose" : " 个"));
        return joiner.toString();
    }

    public static String elytras(long wear, int fullDurability, boolean english) {
        if (wear < 0) return english ? "More flight data needed" : "飞行数据不足";
        double equivalent = (double) wear / fullDurability;
        if (wear > 0 && equivalent < 0.01) return english ? "<0.01" : "不到 0.01 个";
        return String.format(Locale.ROOT, english ? "%.2f" : "%.2f 个", equivalent);
    }

    public static int percent(double ratio) {
        return (int) Math.round(Math.max(0, Math.min(1, ratio)) * 100.0);
    }
}
