package baritonegui;

import baritonegui.flight.FlightFormat;
import baritonegui.flight.FlightManager;
import baritonegui.flight.FlightSettings;
import baritonegui.flight.Theme;
import baritonegui.ui.Canvas;
import baritonegui.ui.Ui;
import baritonegui.ui.UiAnim;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Nether elytra flight deck: destination and consumption forecast, exploration
 * planner, flight statistics, preferences and HUD layout — all in one animated
 * panel opened with F6.
 */
public class GuiFlightPanel extends Screen {

    private enum Page {
        FLIGHT, EXPLORE, STATS, SETTINGS, HUD
    }

    private static final long OPEN_NS = 240_000_000L;
    private static final long CLOSE_NS = 170_000_000L;
    private static final long PAGE_NS = 220_000_000L;

    private final Screen parent;
    private Page page = Page.FLIGHT;
    private long openedAt;
    private long pageChangedAt;
    private long closingAt;
    private boolean closing;
    private int pageDir = 1;
    private long lastFrame;
    private double tabX = -1;
    private String error = "";
    private int mouseX;
    private int mouseY;

    private int panelX, panelY, panelW, panelH;
    private int pageX, pageW, pageTop, pageBottom;
    private int leftW, rightX, rightW;

    private final Map<String, EditBox> fields = new HashMap<>();
    private final Map<String, UiAnim> anims = new HashMap<>();
    private final List<Hot> hots = new ArrayList<>();

    private static final class Hot {
        final int x, y, w, h;
        final Runnable action;
        final String id;

        Hot(int x, int y, int w, int h, String id, Runnable action) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.id = id;
            this.action = action;
        }
    }

    public GuiFlightPanel(Screen parent) {
        super(Lang.tx("baritonegui.screen.flight", "BaritoneGUI - 鞘翅飞行"));
        this.parent = parent;
        this.openedAt = System.nanoTime();
        this.pageChangedAt = this.openedAt;
    }

    private static String tr(String key, String fallback) {
        return Lang.tx(key, fallback).getString();
    }

    private static String tr1(String key, String fallback, Object a) {
        return Lang.tx1(key, fallback, a).getString();
    }

    private static String tr2(String key, String fallback, Object a, Object b) {
        return Lang.tx2(key, fallback, a, b).getString();
    }

    private UiAnim anim(String key) {
        return anims.computeIfAbsent(key, k -> new UiAnim());
    }

    private FlightSettings s() {
        return FlightManager.settings;
    }

    @Override
    protected void init() {
        panelW = Math.min(Math.max(360, this.width - 20), 620);
        panelH = Math.min(Math.max(260, this.height - 20), 420);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
        pageX = panelX + 18;
        pageW = panelW - 36;
        pageTop = panelY + 92;
        pageBottom = panelY + panelH - 14;
        leftW = (int) Math.round(pageW * 0.54);
        rightX = pageX + leftW + 16;
        rightW = pageW - leftW - 16;
        openedAt = System.nanoTime();
        pageChangedAt = openedAt;
        rebuildPage();
    }

    private void switchPage(Page next) {
        if (next == page) return;
        pageDir = Integer.signum(next.ordinal() - page.ordinal());
        page = next;
        pageChangedAt = System.nanoTime();
        error = "";
        rebuildPage();
    }

    private void rebuildPage() {
        this.clearWidgets();
        fields.clear();
        hots.clear();
        switch (page) {
            case FLIGHT -> buildFlightFields();
            case EXPLORE -> buildExploreFields();
            case SETTINGS -> buildSettingsFields();
            case HUD -> buildHudFields();
            case STATS -> {
            }
        }
    }

    // ---- Field construction --------------------------------------------------

    private EditBox field(String id, int x, int y, int w, int h, String initial, int maxLen) {
        EditBox box = new EditBox(this.font, x + 7, y + (h - 8) / 2, w - 14, 10, Component.literal(id));
        box.setBordered(false);
        box.setTextColor(Theme.TEXT);
        box.setTextShadow(false);
        box.setMaxLength(maxLen);
        box.setValue(initial == null ? "" : initial);
        this.addRenderableWidget(box);
        fields.put(id, box);
        return box;
    }

    private String value(String id) {
        EditBox box = fields.get(id);
        return box == null ? "" : box.getValue().trim();
    }

    private int parseInt(String id, int def) {
        try {
            return Integer.parseInt(value(id).replace("+", ""));
        } catch (Exception e) {
            return def;
        }
    }

    private void buildFlightFields() {
        String x = FlightManager.hasTarget() ? Integer.toString(FlightManager.targetX()) : "";
        String z = FlightManager.hasTarget() ? Integer.toString(FlightManager.targetZ()) : "";
        int colW = (leftW - 8) / 2;
        field("fx", pageX, pageTop + 14, colW, 24, x, 10);
        field("fz", pageX + colW + 8, pageTop + 14, leftW - colW - 8, 24, z, 10);
        field("speed", pageX, pageTop + 64, leftW - 88, 24, formatDouble(s().fireworkSpeed), 8);
    }

    private void buildExploreFields() {
        int colW = (pageW - 10) / 2;
        int y0 = pageTop + 38;
        int step = 47;
        addGridField("centerX", pageX, y0, colW, Integer.toString(s().surveyCenterSet ? s().surveyCenterX : px()));
        addGridField("centerZ", pageX + colW + 10, y0, colW, Integer.toString(s().surveyCenterSet ? s().surveyCenterZ : pz()));
        addGridField("radius", pageX, y0 + step, colW, Integer.toString(s().surveyRadius));
        addGridField("spacing", pageX + colW + 10, y0 + step, colW, Integer.toString(s().surveySpacing));
        addGridField("limit", pageX, y0 + step * 2, colW, Integer.toString(s().surveyLimit));
        addGridField("switch", pageX + colW + 10, y0 + step * 2, colW, Integer.toString(s().surveySwitchDistance));
        if (s().surveyRandom) {
            addGridField("minLeg", pageX, y0 + step * 3, colW, Integer.toString(s().surveyMinLeg));
            addGridField("maxLeg", pageX + colW + 10, y0 + step * 3, colW, Integer.toString(s().surveyMaxLeg));
        } else {
            addGridField("direction", pageX, y0 + step * 3, colW, Integer.toString(s().surveyDirection));
            // clockwise toggle is drawn as a button row; keep a field-free cell.
        }
    }

    private void addGridField(String id, int x, int y, int w, String initial) {
        field(id, x, y + 13, w, 22, initial, 12);
    }

    private void buildSettingsFields() {
        int x = rightX;
        int w = Math.min(120, rightW);
        field("setSpeed", x, pageTop + 16, w, 22, formatDouble(s().fireworkSpeed), 8);
        field("setRocket", x, pageTop + 62, w, 22, Integer.toString(s().rocketSlot), 1);
        field("setFood", x, pageTop + 108, w, 22, Integer.toString(s().foodSlot), 1);
    }

    private void buildHudFields() {
        int w = 96;
        field("hudX", pageX, pageTop + 104, w, 22, Integer.toString(s().hudOffsetX), 6);
        field("hudY", pageX + w + 10, pageTop + 104, w, 22, Integer.toString(s().hudOffsetY), 6);
    }

    private static String formatDouble(double v) {
        if (v == Math.rint(v)) return Long.toString(Math.round(v));
        return String.format(Locale.ROOT, "%.3f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private static int px() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? 0 : (int) Math.floor(mc.player.getX());
    }

    private static int pz() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? 0 : (int) Math.floor(mc.player.getZ());
    }

    private static boolean inNether() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.dimension() == Level.NETHER;
    }

    // ---- Rendering -----------------------------------------------------------

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        long now = System.nanoTime();
        if (closing && now - closingAt >= CLOSE_NS) {
            BaritoneGuiCompat.openScreen(this.minecraft, parent);
            return;
        }
        this.mouseX = mx;
        this.mouseY = my;
        double dt = lastFrame == 0 ? 0.016 : Math.min(0.06, (now - lastFrame) / 1e9);
        lastFrame = now;
        double open = closing ? 1 - Theme.easeInCubic((now - closingAt) / (double) CLOSE_NS)
                : Theme.easeOutQuint((now - openedAt) / (double) OPEN_NS);
        Canvas c = new UiCanvas(this.minecraft, g);
        c.fill(0, 0, c.width(), c.height(), Theme.withAlpha(0xFF07090E, 0.58 * open));

        int oy = (int) Math.round((1 - open) * 12);
        c.push();
        c.translate(0, oy);
        Ui.panel(c, panelX, panelY, panelW, panelH, 16);

        // Header
        Ui.roundedGradient(c, panelX + 18, panelY + 16, 26, 26, 8, Theme.ACCENT, Theme.ACCENT_2);
        c.text("E", panelX + 18 + 13 - c.textWidth("E") / 2, panelY + 16 + 9, Theme.ON_ACCENT);
        c.text(tr("baritonegui.flight.title", "鞘翅飞行"), panelX + 52, panelY + 15, Theme.TEXT);
        String sub = tr("baritonegui.flight.subtitle", "下界长途飞行 · 探索巡航");
        c.text(sub, panelX + 52, panelY + 28, Theme.MUTED);

        // Close
        boolean closeHov = Ui.inside(mx, my, panelX + panelW - 34, panelY + 16, 22, 22);
        double ch = anim("close").update(closeHov, 18);
        Ui.rounded(c, panelX + panelW - 34, panelY + 16, 22, 22, 7, Theme.withAlpha(0xFFFFFFFF, 0.05 + 0.08 * ch));
        c.text("×", panelX + panelW - 34 + 11 - c.textWidth("×") / 2, panelY + 17, Theme.blend(Theme.MUTED, Theme.TEXT, ch));

        // Tabs
        int tabCount = Page.values().length;
        int tabW = (pageW - (tabCount - 1) * 6) / tabCount;
        int tabY = panelY + 52;
        int tabH = 26;
        int indicatorTarget = panelX + 18 + page.ordinal() * (tabW + 6);
        if (tabX < 0) tabX = indicatorTarget;
        tabX += (indicatorTarget - tabX) * (1 - Math.exp(-dt * 18));
        Ui.rounded(c, pageX, tabY, pageW, tabH, 9, 0x66101319);
        Ui.rounded(c, (int) Math.round(tabX), tabY + 1, tabW, tabH - 2, 8, Theme.withAlpha(Theme.ACCENT, 0.90));
        String[] labels = {
                tr("baritonegui.flight.tab.flight", "飞行"),
                tr("baritonegui.flight.tab.explore", "探索"),
                tr("baritonegui.flight.tab.stats", "统计"),
                tr("baritonegui.flight.tab.settings", "设置"),
                tr("baritonegui.flight.tab.hud", "HUD")
        };
        hots.clear();
        for (int i = 0; i < tabCount; i++) {
            int tx = pageX + i * (tabW + 6);
            boolean sel = i == page.ordinal();
            boolean hov = Ui.inside(mx, my, tx, tabY, tabW, tabH);
            double hv = anim("tab" + i).update(hov && !sel, 16);
            if (!sel && hv > 0.01) Ui.rounded(c, tx, tabY + 1, tabW, tabH - 2, 8, Theme.withAlpha(0xFFFFFFFF, 0.06 * hv));
            Ui.textCentered(c, labels[i], tx + tabW / 2, tabY + 9, sel ? Theme.ON_ACCENT : Theme.blend(Theme.TEXT_DIM, Theme.TEXT, hv));
            final Page target = Page.values()[i];
            hots.add(new Hot(tx, tabY, tabW, tabH, "tab" + i, () -> switchPage(target)));
        }

        // Page content slides/fades on page change.
        float pp = (float) Theme.easeOutCubic((now - pageChangedAt) / (double) PAGE_NS);
        float slide = pageDir * 14 * (1 - pp);
        c.push();
        c.translate(slide, 0);
        switch (page) {
            case FLIGHT -> renderFlight(c, mx, my);
            case EXPLORE -> renderExplore(c, mx, my);
            case STATS -> renderStats(c);
            case SETTINGS -> renderSettings(c, mx, my);
            case HUD -> renderHudPage(c, mx, my);
        }
        // Render input widgets inside the page translation; they are positioned in screen space,
        // so temporarily compensate by rendering after pop instead.
        c.pop();
        for (EditBox box : fields.values()) {
            box.extractRenderState(g, mx, my, partial);
        }


        c.pop();

        String overlay = ChatCapture.currentOverlay();
        if (overlay != null) OverlayRenderer.draw(c, overlay);
    }

    private void hot(int x, int y, int w, int h, String id, Runnable action) {
        hots.add(new Hot(x, y, w, h, id, action));
    }

    private boolean button(Canvas c, int x, int y, int w, int h, String label, Ui.Style style, boolean enabled, Runnable action) {
        return button(c, "b:" + label + ":" + x + ":" + y, x, y, w, h, label, style, enabled, action);
    }

    private boolean button(Canvas c, String id, int x, int y, int w, int h, String label, Ui.Style style,
                           boolean enabled, Runnable action) {
        UiAnim a = anim(id);
        boolean hov = enabled && Ui.inside(mouseX, mouseY, x, y, w, h);
        double hv = a.update(hov, 16);
        Ui.button(c, x, y, w, h, label, style, hv, a.pressPulse(), enabled);
        if (enabled) hot(x, y, w, h, id, () -> {
            a.press();
            action.run();
        });
        return hov;
    }

    private void drawInput(Canvas c, String id, int x, int y, int w, int h, String label) {
        EditBox box = fields.get(id);
        if (label != null) c.text(label, x, y - 11, Theme.MUTED);
        boolean focused = box != null && this.getFocused() == box;
        boolean hov = Ui.inside(mouseX, mouseY, x, y, w, h);
        if (focused) {
            Ui.rounded(c, x, y, w, h, 7, Theme.withAlpha(Theme.ACCENT, 0.55));
            Ui.rounded(c, x + 1, y + 1, w - 2, h - 2, 6, Theme.INPUT_FOCUS);
        } else {
            Ui.rounded(c, x, y, w, h, 7, hov ? Theme.blend(Theme.INPUT, Theme.INPUT_FOCUS, 0.55) : Theme.INPUT);
        }
        if (box != null) {
            box.setX(x + 7);
            box.setY(y + (h - 8) / 2);
            box.setWidth(w - 14);
        }
    }

    // ---- Flight page ---------------------------------------------------------

    private void renderFlight(Canvas c, int mx, int my) {
        LocalPlayer player = this.minecraft.player;
        if (player == null) return;
        int colW = (leftW - 8) / 2;
        drawInput(c, "fx", pageX, pageTop + 14, colW, 24, tr("baritonegui.flight.targetX", "目标 X"));
        drawInput(c, "fz", pageX + colW + 8, pageTop + 14, leftW - colW - 8, 24, tr("baritonegui.flight.targetZ", "目标 Z"));
        drawInput(c, "speed", pageX, pageTop + 64, leftW - 88, 24, tr("baritonegui.flight.speed", "烟花消耗速度"));
        button(c, "saveSpeed", pageX + leftW - 80, pageTop + 64, 80, 24, tr("baritonegui.flight.save", "保存"), Ui.Style.SECONDARY, true, this::applySpeed);

        int btnY = pageTop + 106;
        int gap = 8;
        int wStart = (int) ((leftW - gap * 2) * 0.42);
        int wPause = (int) ((leftW - gap * 2) * 0.34);
        int wStop = leftW - gap * 2 - wStart - wPause;
        button(c, "start", pageX, btnY, wStart, 32, FlightManager.isFlying()
                ? tr("baritonegui.flight.retarget", "更新目标") : tr("baritonegui.flight.start", "开始飞行"), Ui.Style.PRIMARY, true, this::startFlight);
        boolean flying = FlightManager.isFlying();
        button(c, "pause", pageX + wStart + gap, btnY, wPause, 32,
                FlightManager.isPaused() ? tr("baritonegui.flight.resume", "恢复飞行") : tr("baritonegui.flight.pause", "暂停接管"),
                Ui.Style.SECONDARY, flying, this::togglePause);
        button(c, "stop", pageX + wStart + wPause + gap * 2, btnY, wStop, 32, tr("baritonegui.flight.stop", "停止"), Ui.Style.DANGER, true, () -> {
            if (FlightManager.isSurveyActive()) FlightManager.stopSurvey(); else FlightManager.stopFlight();
        });

        // Forecast card
        int cardY = pageTop;
        int cardH = 158;
        Ui.rounded(c, rightX, cardY, rightW, cardH, 12, Theme.withAlpha(Theme.CARD, 0.92));
        c.text(tr("baritonegui.flight.forecast", "预计用时"), rightX + 14, cardY + 12, Theme.MUTED);

        double remaining = FlightManager.hasTarget() ? Math.hypot((double) FlightManager.targetX() - player.getX(), (double) FlightManager.targetZ() - player.getZ())
                : Math.hypot((double) parseInt("fx", Integer.MIN_VALUE) - player.getX(), (double) parseInt("fz", Integer.MIN_VALUE) - player.getZ());
        boolean validTarget = FlightManager.hasTarget() || (value("fx").matches("-?\\d+") && value("fz").matches("-?\\d+"));
        if (!validTarget) remaining = -1;

        String etaText;
        if (FlightManager.isPaused()) etaText = tr("baritonegui.hud.paused", "已暂停");
        else if (remaining < 0) etaText = tr("baritonegui.flight.enterTarget", "输入 X / Z");
        else {
            long eta = FlightManager.displayedSeconds(remaining);
            etaText = eta >= 0 ? FlightFormat.duration(eta, false) : tr("baritonegui.flight.noData", "飞行数据不足");
        }
        c.text(etaText, rightX + 14, cardY + 26, Theme.TEXT);
        if (remaining >= 0) {
            String dist = FlightFormat.distance(remaining, s().useTenThousands, false);
            Ui.textRight(c, dist, rightX + rightW - 14, cardY + 26, Theme.ACCENT_2);
        }

        FlightManager.Forecast forecast = remaining >= 0 ? FlightManager.estimate(remaining) : null;
        int rowY = cardY + 52;
        c.fill(rightX + 14, rowY - 8, rightX + rightW - 14, rowY - 7, Theme.BORDER_SOFT);
        drawStatRow(c, rightX, rightW, rowY,
                tr("baritonegui.flight.rockets", "预计烟花"),
                forecast == null ? tr("baritonegui.flight.noData", "飞行数据不足") : FlightFormat.rockets(forecast.rockets(), false));
        drawStatRow(c, rightX, rightW, rowY + 18,
                tr("baritonegui.flight.wear", "预计鞘翅损耗"),
                forecast == null ? tr("baritonegui.flight.noData", "飞行数据不足") : FlightFormat.elytras(forecast.durability(), 432, false));

        if (flying || FlightManager.isSurveyActive()) {
            c.fill(rightX + 14, rowY + 38, rightX + rightW - 14, rowY + 39, Theme.BORDER_SOFT);
            drawStatRow(c, rightX, rightW, rowY + 46,
                    tr("baritonegui.flight.used", "本趟已用烟花"), FlightManager.trackedRockets() + " " + tr("baritonegui.unit.rockets", "发"));
            drawStatRow(c, rightX, rightW, rowY + 64,
                    tr("baritonegui.flight.flown", "已飞距离"), FlightFormat.compactDistance(FlightManager.trackedDistance(), s().useTenThousands, false));
        } else {
            drawStatRow(c, rightX, rightW, rowY + 42, tr("baritonegui.flight.mode", "当前状态"),
                    FlightManager.hasTarget() ? tr("baritonegui.flight.standby", "待起飞") : tr("baritonegui.flight.idle", "空闲"));
        }

        // Survey status under the card
        if (FlightManager.isSurveyActive()) {
            String st = tr1("baritonegui.flight.surveyRunning", "探索进行中 · 已完成 %s 个航点", FlightManager.surveyReached());
            c.text(Ui.ellipsize(c, st, leftW), pageX, btnY + 44, Theme.SUCCESS);
        } else if (!error.isEmpty()) {
            c.text(Ui.ellipsize(c, error, leftW), pageX, btnY + 44, Theme.DANGER);
        } else {
            String hint = tr("baritonegui.flight.hint", "进入下界、装备鞘翅并携带烟花后开始；U 键可随时暂停接管。");
            c.text(Ui.ellipsize(c, hint, leftW), pageX, btnY + 44, Theme.FAINT);
        }
    }

    private void drawStatRow(Canvas c, int x, int w, int y, String label, String value) {
        c.text(label, x + 14, y, Theme.MUTED);
        Ui.textRight(c, value, x + w - 14, y, Theme.TEXT);
    }

    // ---- Explore page --------------------------------------------------------

    private void renderExplore(Canvas c, int mx, int my) {
        int segW = 104;
        button(c, "modeRandom", pageX, pageTop, segW, 24, tr("baritonegui.explore.random", "随机探索"),
                Ui.Style.PRIMARY, true, () -> setSurveyMode(true));
        button(c, "modeSpiral", pageX + segW + 6, pageTop, segW, 24, tr("baritonegui.explore.spiral", "螺旋扫图"),
                Ui.Style.PRIMARY, true, () -> setSurveyMode(false));
        // Paint selected-state overlay indicators
        if (s().surveyRandom) Ui.rounded(c, pageX + segW + 6, pageTop, segW, 24, 9, Theme.withAlpha(Theme.PANEL_SOLID, 0.55));
        else Ui.rounded(c, pageX, pageTop, segW, 24, 9, Theme.withAlpha(Theme.PANEL_SOLID, 0.55));
        // re-draw labels above overlay
        Ui.textCentered(c, tr("baritonegui.explore.random", "随机探索"), pageX + segW / 2, pageTop + 8, s().surveyRandom ? Theme.ON_ACCENT : Theme.TEXT_DIM);
        Ui.textCentered(c, tr("baritonegui.explore.spiral", "螺旋扫图"), pageX + segW + 6 + segW / 2, pageTop + 8, s().surveyRandom ? Theme.TEXT_DIM : Theme.ON_ACCENT);
        button(c, "locate", pageX + pageW - 132, pageTop, 132, 24, tr("baritonegui.explore.useHere", "中心设为当前位置"), Ui.Style.SECONDARY, true, () -> {
            s().surveyCenterX = px();
            s().surveyCenterZ = pz();
            s().surveyCenterSet = true;
            s().save();
            if (fields.containsKey("centerX")) fields.get("centerX").setValue(Integer.toString(px()));
            if (fields.containsKey("centerZ")) fields.get("centerZ").setValue(Integer.toString(pz()));
        });

        int colW = (pageW - 10) / 2;
        int y0 = pageTop + 38;
        int step = 47;
        drawInput(c, "centerX", pageX, y0 + 13, colW, 22, tr("baritonegui.explore.centerX", "中心 X"));
        drawInput(c, "centerZ", pageX + colW + 10, y0 + 13, colW, 22, tr("baritonegui.explore.centerZ", "中心 Z"));
        drawInput(c, "radius", pageX, y0 + step + 13, colW, 22, tr("baritonegui.explore.radius", "范围半径"));
        drawInput(c, "spacing", pageX + colW + 10, y0 + step + 13, colW, 22, tr("baritonegui.explore.spacing", "候选点间距"));
        drawInput(c, "limit", pageX, y0 + step * 2 + 13, colW, 22, tr("baritonegui.explore.limit", "目标数量上限 (0=不限)"));
        drawInput(c, "switch", pageX + colW + 10, y0 + step * 2 + 13, colW, 22, tr("baritonegui.explore.switch", "换点距离"));
        if (s().surveyRandom) {
            drawInput(c, "minLeg", pageX, y0 + step * 3 + 13, colW, 22, tr("baritonegui.explore.minLeg", "最短航段"));
            drawInput(c, "maxLeg", pageX + colW + 10, y0 + step * 3 + 13, colW, 22, tr("baritonegui.explore.maxLeg", "最长航段"));
        } else {
            drawInput(c, "direction", pageX, y0 + step * 3 + 13, colW, 22, tr("baritonegui.explore.direction", "起始方向 (0-3)"));
            int tx = pageX + colW + 10;
            int ty = y0 + step * 3 + 13;
            boolean cw = s().surveyClockwise;
            double hv = anim("cw").update(Ui.inside(mx, my, tx, ty, colW, 22), 16);
            Ui.rounded(c, tx, ty, colW, 22, 7, Theme.INPUT);
            Ui.toggle(c, tx + 8, ty + 3, 60, 16, cw, anim("cw").value(), hv);
            c.text(tr("baritonegui.explore.clockwise", "顺时针"), tx + 68, ty + 7, Theme.TEXT_DIM);
            hot(tx, ty, colW, 22, "cw", () -> {
                s().surveyClockwise = !s().surveyClockwise;
                s().save();
                error = "";
            });
        }

        int statusY = y0 + step * 4 + 2;
        String status = FlightManager.isSurveyActive()
                ? tr2("baritonegui.explore.statusActive", "探索中 · 已完成 %s · 已记录 %s 个区域", FlightManager.surveyReached(), FlightManager.surveyVisited())
                : tr2("baritonegui.explore.statusIdle", "候选航点 %s 个 · 已记录 %s 个区域", FlightManager.surveyCandidates(), FlightManager.surveyVisited());
        c.text(Ui.ellipsize(c, status, pageW), pageX, statusY, FlightManager.isSurveyActive() ? Theme.SUCCESS : Theme.MUTED);

        int btnY = pageBottom - 32;
        button(c, "surveyStart", pageX, btnY, 132, 30, tr("baritonegui.explore.start", "开始探索"), Ui.Style.PRIMARY, !FlightManager.isSurveyActive(), this::startSurvey);
        button(c, "surveyStop", pageX + 142, btnY, 132, 30, tr("baritonegui.explore.stop", "结束并接管"), Ui.Style.DANGER, FlightManager.isSurveyActive(), () -> {
            FlightManager.stopSurvey();
            error = "";
        });
        if (!error.isEmpty()) {
            c.text(Ui.ellipsize(c, error, pageW - 290), pageX + 286, btnY + 11, Theme.DANGER);
        } else {
            c.text(Ui.ellipsize(c, tr("baritonegui.explore.hint", "探索记录按世界与玩家保存"), pageW - 290), pageX + 286, btnY + 11, Theme.FAINT);
        }
    }

    private void setSurveyMode(boolean random) {
        if (s().surveyRandom == random) return;
        s().surveyRandom = random;
        s().save();
        error = "";
        rebuildPage();
    }

    // ---- Stats page ----------------------------------------------------------

    private void renderStats(Canvas c) {
        var p = FlightManager.profile();
        int y = pageTop + 6;
        int step = 25;
        // Left column: lifetime
        c.text(tr("baritonegui.stats.lifetime", "累计数据"), pageX, y, Theme.ACCENT);
        y += 22;
        statRow(c, pageX, leftW, y, tr("baritonegui.stats.totalDistance", "累计飞行"), FlightFormat.distance(p.blocks(), s().useTenThousands, false));
        statRow(c, pageX, leftW, y + step, tr("baritonegui.stats.avgSpeed", "平均速度"), FlightFormat.distance(p.blocksPerMinute(), s().useTenThousands, false) + tr("baritonegui.stats.perMinute", "/分钟"));
        statRow(c, pageX, leftW, y + step * 2, tr("baritonegui.stats.trips", "完成航次"), Integer.toString(p.trips()));
        long unit = s().useTenThousands ? 10000 : 1000;
        String perUnit = s().useTenThousands ? tr("baritonegui.stats.per10k", "每万格") : tr("baritonegui.stats.per1k", "每千格");
        String t = p.blocks() > 0 && p.seconds() > 0 ? FlightFormat.duration(Math.round(p.seconds() * unit / p.blocks()), false) : "—";
        String r = p.blocks() > 0 && p.rockets() > 0 ? String.format(Locale.ROOT, "%.1f", p.rockets() * (double) unit / p.blocks()) : "—";
        statRow(c, pageX, leftW, y + step * 3, perUnit + tr("baritonegui.stats.time", "耗时"), t);
        statRow(c, pageX, leftW, y + step * 4, perUnit + tr("baritonegui.stats.rockets", "烟花"), r);
        String life = "—";
        if (p.durability() > 0 && p.blocks() > 0) {
            life = FlightFormat.distance(p.blocks() * 432.0 / p.durability(), s().useTenThousands, false);
        }
        statRow(c, pageX, leftW, y + step * 5, tr("baritonegui.stats.lifespan", "鞘翅预计寿命"), life);

        // Right column: current trip
        int ry = pageTop + 6;
        c.text(tr("baritonegui.stats.current", "本次飞行"), rightX, ry, Theme.ACCENT_2);
        statRow(c, rightX, rightW, ry + 22, tr("baritonegui.stats.flown", "已飞距离"), FlightFormat.compactDistance(FlightManager.trackedDistance(), s().useTenThousands, false));
        statRow(c, rightX, rightW, ry + 22 + step, tr("baritonegui.stats.usedRockets", "已用烟花"), Long.toString(FlightManager.trackedRockets()));
        statRow(c, rightX, rightW, ry + 22 + step * 2, tr("baritonegui.stats.usedWear", "鞘翅耐久损耗"), Integer.toString(FlightManager.trackedDurability()));
        statRow(c, rightX, rightW, ry + 22 + step * 3, tr("baritonegui.stats.speed", "当前速度"), FlightFormat.distance(FlightManager.trackedSpeed(), s().useTenThousands, false) + tr("baritonegui.stats.perMinute", "/分钟"));
        if (!FlightManager.isFlying() && p.trips() == 0) {
            c.text(Ui.ellipsize(c, tr("baritonegui.stats.empty", "完成一次 128 格以上的飞行后即可生成消耗估算"), rightW), rightX, ry + 22 + step * 4 + 12, Theme.MUTED);
        }
    }

    private void statRow(Canvas c, int x, int w, int y, String label, String value) {
        c.text(label, x, y, Theme.MUTED);
        Ui.textRight(c, value, x + w, y, Theme.TEXT);
    }

    // ---- Settings page -------------------------------------------------------

    private void renderSettings(Canvas c, int mx, int my) {
        int labelX = pageX;
        int rowH = 46;
        int y = pageTop + 16;
        c.text(tr("baritonegui.settings.speedDesc", "烟花消耗速度（传给 Baritone 的 elytraFireworkSpeed）"), pageX, y - 14, Theme.MUTED);
        drawInput(c, "setSpeed", rightX, y, 110, 22, null);
        y += rowH;
        c.text(tr("baritonegui.settings.rocketSlot", "烟花所在快捷栏槽位 (1-9)"), labelX, y + 4, Theme.TEXT_DIM);
        drawInput(c, "setRocket", rightX, y, 110, 22, null);
        y += rowH;
        c.text(tr("baritonegui.settings.foodSlot", "食物所在快捷栏槽位 (1-9)"), labelX, y + 4, Theme.TEXT_DIM);
        drawInput(c, "setFood", rightX, y, 110, 22, null);
        y += rowH + 2;
        boolean refill = s().refillHotbar;
        double hv = anim("refill").update(Ui.inside(mx, my, rightX, y, 110, 22), 16);
        Ui.rounded(c, rightX, y, 110, 22, 7, Theme.INPUT);
        Ui.toggle(c, rightX + 8, y + 3, 60, 16, refill, anim("refill").value(), hv);
        c.text(tr("baritonegui.settings.refill", "背包自动补给"), labelX, y + 7, Theme.TEXT_DIM);
        hot(rightX, y, 110, 22, "refill", () -> {
            s().refillHotbar = !s().refillHotbar;
            s().save();
        });
        y += rowH + 8;
        button(c, "saveSettings", pageX, y, 120, 28, tr("baritonegui.button.save", "保存"), Ui.Style.PRIMARY, true, this::applySettings);
        if (!error.isEmpty()) c.text(Ui.ellipsize(c, error, pageW - 140), pageX + 134, y + 10, Theme.DANGER);
        else c.text(tr("baritonegui.settings.hint", "其它鞘翅参数可在主面板的「鞘翅」分类中调整"), pageX + 134, y + 10, Theme.FAINT);
    }

    // ---- HUD page ------------------------------------------------------------

    private void renderHudPage(Canvas c, int mx, int my) {
        int y = pageTop + 12;
        c.text(tr("baritonegui.hud.show", "显示飞行 HUD"), pageX, y + 4, Theme.TEXT_DIM);
        boolean on = s().hud;
        double hv = anim("hudShow").update(Ui.inside(mx, my, pageX + 150, y, 70, 22), 16);
        Ui.rounded(c, pageX + 150, y, 70, 22, 7, Theme.INPUT);
        Ui.toggle(c, pageX + 158, y + 3, 56, 16, on, anim("hudShow").value(), hv);
        hot(pageX + 150, y, 70, 22, "hudShow", () -> {
            s().hud = !s().hud;
            s().save();
        });
        y += 40;
        c.text(tr("baritonegui.hud.unit", "距离单位"), pageX, y + 4, Theme.TEXT_DIM);
        int sx = pageX + 150;
        button(c, "unit10k", sx, y, 52, 22, tr("baritonegui.hud.unit10k", "万格"), Ui.Style.SOFT, true, () -> {
            s().useTenThousands = true;
            s().save();
        });
        button(c, "unit1k", sx + 56, y, 52, 22, tr("baritonegui.hud.unit1k", "千格"), Ui.Style.SOFT, true, () -> {
            s().useTenThousands = false;
            s().save();
        });
        if (s().useTenThousands) Ui.rounded(c, sx + 56, y, 52, 22, 10, Theme.withAlpha(Theme.PANEL_SOLID, 0.5));
        else Ui.rounded(c, sx, y, 52, 22, 10, Theme.withAlpha(Theme.PANEL_SOLID, 0.5));
        Ui.textCentered(c, tr("baritonegui.hud.unit10k", "万格"), sx + 26, y + 7, s().useTenThousands ? Theme.ON_ACCENT : Theme.TEXT_DIM);
        Ui.textCentered(c, tr("baritonegui.hud.unit1k", "千格"), sx + 56 + 26, y + 7, s().useTenThousands ? Theme.TEXT_DIM : Theme.ON_ACCENT);

        y += 40;
        drawInput(c, "hudX", pageX, y, 96, 22, tr("baritonegui.hud.offsetX", "水平偏移"));
        drawInput(c, "hudY", pageX + 106, y, 96, 22, tr("baritonegui.hud.offsetY", "垂直偏移"));

        // Anchor selector 3x3
        int gx = rightX;
        int gy = pageTop + 12;
        int cell = 34;
        int gap = 4;
        c.text(tr("baritonegui.hud.anchor", "HUD 位置"), gx, gy - 2, Theme.MUTED);
        gy += 12;
        for (int i = 0; i < 9; i++) {
            int cx = gx + (i % 3) * (cell + gap);
            int cy = gy + (i / 3) * (cell + gap);
            boolean sel = s().hudAnchor == i;
            boolean hov = Ui.inside(mx, my, cx, cy, cell, cell);
            Ui.rounded(c, cx, cy, cell, cell, 6, sel ? Theme.ACCENT : (hov ? Theme.CARD_HOVER : Theme.INPUT));
            Ui.rounded(c, cx + 12, cy + 12, 10, 10, 3, sel ? Theme.ON_ACCENT : Theme.MUTED);
            final int anchor = i;
            hot(cx, cy, cell, cell, "anchor" + i, () -> {
                s().hudAnchor = anchor;
                s().save();
            });
        }
        // Preview box
        int py = gy + 3 * (cell + gap) + 8;
        int ph = Math.max(24, pageBottom - py - 26);
        Ui.rounded(c, gx, py, rightW, ph, 8, Theme.withAlpha(Theme.CARD, 0.8));
        if (ph > 24) {
            int pillW = 92;
            int pillH = 12;
            int anchor = s().hudAnchor;
            int pxx = gx + switch (anchor % 3) { case 0 -> 6; case 2 -> rightW - pillW - 6; default -> (rightW - pillW) / 2; };
            int pyy = py + switch (anchor / 3) { case 0 -> 6; case 2 -> ph - pillH - 6; default -> (ph - pillH) / 2; };
            Ui.rounded(c, pxx, pyy, pillW, pillH, 5, Theme.withAlpha(Theme.PANEL_SOLID, 0.9));
            Ui.rounded(c, pxx + 4, pyy + 4, 4, 4, 2, Theme.SUCCESS);
            c.text("12m · 5.3k", pxx + 11, pyy + 2, Theme.TEXT);
        }
        button(c, "saveHud", pageX, pageBottom - 28, 120, 26, tr("baritonegui.button.save", "保存"), Ui.Style.PRIMARY, true, this::applyHud);
        if (!error.isEmpty()) c.text(Ui.ellipsize(c, error, leftW - 130), pageX + 134, pageBottom - 20, Theme.DANGER);
    }

    // ---- Actions -------------------------------------------------------------

    private void applySpeed() {
        try {
            double v = Double.parseDouble(value("speed"));
            if (!Double.isFinite(v) || v < 0) throw new NumberFormatException();
            s().fireworkSpeed = v;
            s().save();
            BaritoneBridge.setSetting("elytraFireworkSpeed", v);
            error = "";
            ChatCapture.showOverlay(tr1("baritonegui.flight.speedSaved", "烟花消耗速度已设为 %s", formatDouble(v)), 2500);
        } catch (Exception e) {
            error = tr("baritonegui.flight.invalidSpeed", "请输入大于或等于 0 的速度");
        }
    }

    private void startFlight() {
        String xs = value("fx");
        String zs = value("fz");
        int x;
        int z;
        try {
            x = Integer.parseInt(xs);
            z = Integer.parseInt(zs);
        } catch (Exception e) {
            error = tr("baritonegui.flight.invalidTarget", "X 和 Z 必须是整数");
            return;
        }
        // Also persist the speed draft before launching.
        try {
            double v = Double.parseDouble(value("speed"));
            if (Double.isFinite(v) && v >= 0) {
                s().fireworkSpeed = v;
                s().save();
            }
        } catch (Exception ignored) {
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;
        String err = FlightManager.startFlight(x, z, (int) Math.floor(player.getX()), (int) Math.floor(player.getZ()),
                BaritoneGuiMod.elytraDurability(player), inNether());
        if (err != null) {
            error = err;
            return;
        }
        error = "";
        beginClose();
    }

    private void togglePause() {
        String err = FlightManager.togglePause();
        if (err != null) {
            error = err;
        } else {
            error = "";
        }
    }

    private void startSurvey() {
        try {
            int cx = Integer.parseInt(value("centerX"));
            int cz = Integer.parseInt(value("centerZ"));
            int radius = Integer.parseInt(value("radius"));
            int spacing = Integer.parseInt(value("spacing"));
            int limit = Integer.parseInt(value("limit"));
            int sw = Integer.parseInt(value("switch"));
            if (radius < spacing || radius / spacing > 128 || spacing < 160 || sw < 52 || sw > spacing / 2 || limit < 0) {
                error = tr("baritonegui.explore.invalid", "参数无效：半径 ≥ 间距，间距 160-16384，换点距离 ≤ 间距/2");
                return;
            }
            s().surveyCenterX = cx;
            s().surveyCenterZ = cz;
            s().surveyCenterSet = true;
            s().surveyRadius = radius;
            s().surveySpacing = spacing;
            s().surveyLimit = limit;
            s().surveySwitchDistance = sw;
            if (s().surveyRandom) {
                int minLeg = Integer.parseInt(value("minLeg"));
                int maxLeg = Integer.parseInt(value("maxLeg"));
                if (minLeg < sw + 16 || maxLeg < minLeg) {
                    error = tr("baritonegui.explore.invalidLegs", "航段无效：最长 ≥ 最短 ≥ 换点距离 + 16");
                    return;
                }
                s().surveyMinLeg = minLeg;
                s().surveyMaxLeg = maxLeg;
            } else {
                int dir = Math.floorMod(Integer.parseInt(value("direction")), 4);
                s().surveyDirection = dir;
                fields.get("direction").setValue(Integer.toString(dir));
            }
            s().save();
        } catch (Exception e) {
            error = tr("baritonegui.explore.invalid", "参数无效：请检查所有输入");
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;
        String err = FlightManager.startSurvey(s().surveyCenterX, s().surveyCenterZ,
                (int) Math.floor(player.getX()), (int) Math.floor(player.getZ()),
                BaritoneGuiMod.elytraDurability(player), inNether(), BaritoneGuiMod.worldKey(mc, player));
        if (err != null) {
            error = err;
            return;
        }
        error = "";
        beginClose();
    }

    private void applySettings() {
        try {
            double v = Double.parseDouble(value("setSpeed"));
            int rocket = Integer.parseInt(value("setRocket"));
            int food = Integer.parseInt(value("setFood"));
            if (!Double.isFinite(v) || v < 0) throw new NumberFormatException();
            if (rocket < 1 || rocket > 9 || food < 1 || food > 9) throw new NumberFormatException();
            s().fireworkSpeed = v;
            s().rocketSlot = rocket;
            s().foodSlot = food;
            s().save();
            BaritoneBridge.setSetting("elytraFireworkSpeed", v);
            error = "";
            ChatCapture.showOverlay(tr("baritonegui.settings.saved", "设置已保存"), 2200);
        } catch (Exception e) {
            error = tr("baritonegui.settings.invalid", "输入无效：请检查数值范围");
        }
    }

    private void applyHud() {
        try {
            int ox = Integer.parseInt(value("hudX"));
            int oy = Integer.parseInt(value("hudY"));
            if (Math.abs(ox) > 99999 || Math.abs(oy) > 99999) throw new NumberFormatException();
            s().hudOffsetX = ox;
            s().hudOffsetY = oy;
            s().save();
            error = "";
            ChatCapture.showOverlay(tr("baritonegui.settings.saved", "设置已保存"), 2200);
        } catch (Exception e) {
            error = tr("baritonegui.settings.invalid", "输入无效：请检查数值范围");
        }
    }

    // ---- Input ---------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (closing) return true;
        if (event.button() == Keys.MOUSE_BUTTON_LEFT) {
            for (int i = hots.size() - 1; i >= 0; i--) {
                Hot hot = hots.get(i);
                if (Ui.inside(event.x(), event.y(), hot.x, hot.y, hot.w, hot.h)) {
                    hot.action.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == Keys.KEY_ENTER || key == Keys.KEY_KP_ENTER) {
            if (page == Page.FLIGHT && this.getFocused() instanceof EditBox) {
                startFlight();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    private void beginClose() {
        if (closing) return;
        closing = true;
        closingAt = System.nanoTime();
    }

    @Override
    public void onClose() {
        beginClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
