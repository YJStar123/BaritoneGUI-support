package baritonegui;

import baritonegui.flight.AppearanceUi;
import baritonegui.flight.FlightFormat;
import baritonegui.flight.FlightManager;
import baritonegui.flight.FlightSettings;
import baritonegui.flight.Theme;
import baritonegui.flight.UiPrefs;
import baritonegui.ui.Canvas;
import baritonegui.ui.Ui;
import baritonegui.ui.UiAnim;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Elytra flight deck: destination and consumption forecast, exploration planner,
 * flight statistics, preferences, HUD layout and interface appearance — all in
 * one animated, resolution-aware panel opened with F6.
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
    private float layoutZoom;
    private double tabX = -1;
    private String error = "";
    private int mouseX;
    private int mouseY;
    private boolean draggingAppearance;

    private int panelX, panelY, panelW, panelH;
    private int pageX, pageW, pageTop, pageBottom;
    private int leftW, rightX, rightW;
    // Responsive sub-layouts
    private int exploreRowTop, exploreStep, exploreInputH;
    private int appX, appY, appW, appH;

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
        layoutZoom = UiPrefs.zoomF();
        int lw = UiPrefs.logicalW(this.width);
        int lh = UiPrefs.logicalH(this.height);
        int availW = Math.max(300, lw - 16);
        int availH = Math.max(200, lh - 16);
        panelW = Math.min(availW, Math.max(340, (int) Math.round(620 * UiPrefs.size())));
        panelH = Math.min(availH, Math.max(250, (int) Math.round(420 * UiPrefs.size())));
        panelX = (lw - panelW) / 2;
        panelY = (lh - panelH) / 2;
        pageX = panelX + 16;
        pageW = panelW - 32;
        pageTop = panelY + 78;
        pageBottom = panelY + panelH - 12;
        leftW = (int) Math.round(pageW * 0.52);
        rightX = pageX + leftW + 14;
        rightW = pageW - leftW - 14;

        // Exploration form: rows share the space between the header and the buttons.
        exploreRowTop = pageTop + 30;
        int rowsBottom = pageBottom - 34 - 16;
        exploreStep = Math.max(26, Math.min(44, (rowsBottom - exploreRowTop) / 4));
        exploreInputH = Math.max(16, Math.min(22, exploreStep - 12));

        // Appearance block on the settings page.
        appW = Math.min(Math.min(250, Math.max(196, pageW / 2)), Math.max(140, pageW - leftW - 12));
        appX = pageX + pageW - appW;
        appY = pageTop;
        appH = Math.max(96, pageBottom - appY);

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
        field("fx", pageX, pageTop + 12, colW, 22, x, 10);
        field("fz", pageX + colW + 8, pageTop + 12, leftW - colW - 8, 22, z, 10);
        int speedW = Math.max(60, leftW - 88);
        field("speed", pageX, pageTop + 56, speedW, 22, formatDouble(s().fireworkSpeed), 8);
    }

    private int exploreFieldY(int row) {
        return exploreRowTop + row * exploreStep + 11;
    }

    private void buildExploreFields() {
        int colW = (pageW - 10) / 2;
        addGridField("centerX", pageX, exploreFieldY(0), colW, Integer.toString(s().surveyCenterSet ? s().surveyCenterX : px()));
        addGridField("centerZ", pageX + colW + 10, exploreFieldY(0), colW, Integer.toString(s().surveyCenterSet ? s().surveyCenterZ : pz()));
        addGridField("radius", pageX, exploreFieldY(1), colW, Integer.toString(s().surveyRadius));
        addGridField("spacing", pageX + colW + 10, exploreFieldY(1), colW, Integer.toString(s().surveySpacing));
        addGridField("limit", pageX, exploreFieldY(2), colW, Integer.toString(s().surveyLimit));
        addGridField("switch", pageX + colW + 10, exploreFieldY(2), colW, Integer.toString(s().surveySwitchDistance));
        if (s().surveyRandom) {
            addGridField("minLeg", pageX, exploreFieldY(3), colW, Integer.toString(s().surveyMinLeg));
            addGridField("maxLeg", pageX + colW + 10, exploreFieldY(3), colW, Integer.toString(s().surveyMaxLeg));
        } else {
            addGridField("direction", pageX, exploreFieldY(3), colW, Integer.toString(s().surveyDirection));
        }
    }

    private void addGridField(String id, int x, int y, int w, String initial) {
        field(id, x, y, w, exploreInputH, initial, 12);
    }

    private void buildSettingsFields() {
        int x = pageX;
        int fw = settingsFieldW();
        int inputX = x + leftW - fw;
        int step = settingsStep();
        field("setSpeed", inputX, pageTop + 2, fw, 22, formatDouble(s().fireworkSpeed), 8);
        field("setRocket", inputX, pageTop + 2 + step, fw, 22, Integer.toString(s().rocketSlot), 1);
        field("setFood", inputX, pageTop + 2 + step * 2, fw, 22, Integer.toString(s().foodSlot), 1);
    }

    private int settingsFieldW() {
        int leftAvail = appX - 12 - pageX;
        return Math.max(58, Math.min(96, leftAvail / 3));
    }

    private int settingsStep() {
        return Math.max(30, Math.min(42, (pageBottom - pageTop - 40) / 4));
    }

    private void buildHudFields() {
        int avail = Math.min(leftW, pageW - 130);
        int w = Math.max(56, (avail - 10) / 2);
        int ry = hudInputY();
        field("hudX", pageX, ry, w, 22, Integer.toString(s().hudOffsetX), 6);
        field("hudY", pageX + w + 10, ry, w, 22, Integer.toString(s().hudOffsetY), 6);
    }

    private int hudInputY() {
        return pageTop + 2 + 34 * 2;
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
        if (Math.abs(UiPrefs.zoomF() - layoutZoom) > 0.001f) {
            init();
        }
        this.mouseX = UiPrefs.toLogical(mx);
        this.mouseY = UiPrefs.toLogical(my);
        boolean advance = lastFrame == 0 || now - lastFrame > 700_000L;
        double dt = lastFrame == 0 ? 0.016 : Math.min(0.06, (now - lastFrame) / 1e9);
        if (advance) lastFrame = now;
        double open = closing ? 1 - Theme.easeInCubic((now - closingAt) / (double) CLOSE_NS)
                : Theme.easeOutQuint((now - openedAt) / (double) OPEN_NS);
        Canvas c = new UiCanvas(this.minecraft, g);
        c.setZoom(UiPrefs.zoomF());
        c.fill(0, 0, c.width(), c.height(), Theme.withAlpha(Theme.OVERLAY, 0.58 * open));

        int oy = (int) Math.round((1 - open) * 12);
        c.push();
        c.translate(0, oy);
        Ui.panel(c, panelX, panelY, panelW, panelH, 16);

        // Header
        Ui.roundedGradient(c, panelX + 16, panelY + 14, 26, 26, 8, Theme.ACCENT, Theme.ACCENT_2);
        c.text("E", panelX + 16 + 13 - c.textWidth("E") / 2, panelY + 14 + 9, Theme.ON_ACCENT);
        c.text(tr("baritonegui.flight.title", "鞘翅飞行"), panelX + 50, panelY + 13, Theme.TEXT);
        String sub = tr("baritonegui.flight.subtitle", "下界长途飞行 · 探索巡航");
        c.text(Ui.ellipsize(c, sub, panelW - 120), panelX + 50, panelY + 26, Theme.MUTED);

        // Close
        boolean closeHov = Ui.inside(mouseX, mouseY, panelX + panelW - 32, panelY + 14, 22, 22);
        double ch = anim("close").update(closeHov, 18);
        Ui.rounded(c, panelX + panelW - 32, panelY + 14, 22, 22, 7, Theme.withAlpha(Theme.TINT, 0.05 + 0.08 * ch));
        c.text("×", panelX + panelW - 32 + 11 - c.textWidth("×") / 2, panelY + 15, Theme.blend(Theme.MUTED, Theme.TEXT, ch));

        // Tabs
        int tabCount = Page.values().length;
        int tabGap = 6;
        int tabW = (pageW - (tabCount - 1) * tabGap) / tabCount;
        int tabY = panelY + 46;
        int tabH = 24;
        int indicatorTarget = pageX + page.ordinal() * (tabW + tabGap);
        if (tabX < 0) tabX = indicatorTarget;
        if (advance) tabX += (indicatorTarget - tabX) * (1 - Math.exp(-dt * 18));
        Ui.rounded(c, pageX, tabY, pageW, tabH, 8, Theme.withAlpha(Theme.PANEL_SOLID, 0.55));
        Ui.rounded(c, (int) Math.round(tabX), tabY + 1, tabW, tabH - 2, 7, Theme.withAlpha(Theme.ACCENT, 0.90));
        String[] labels = {
                tr("baritonegui.flight.tab.flight", "飞行"),
                tr("baritonegui.flight.tab.explore", "探索"),
                tr("baritonegui.flight.tab.stats", "统计"),
                tr("baritonegui.flight.tab.settings", "设置"),
                tr("baritonegui.flight.tab.hud", "HUD")
        };
        hots.clear();
        for (int i = 0; i < tabCount; i++) {
            int tx = pageX + i * (tabW + tabGap);
            boolean sel = i == page.ordinal();
            boolean hov = Ui.inside(mouseX, mouseY, tx, tabY, tabW, tabH);
            double hv = anim("tab" + i).update(hov && !sel, 16);
            if (!sel && hv > 0.01) Ui.rounded(c, tx, tabY + 1, tabW, tabH - 2, 7, Theme.withAlpha(Theme.TINT, 0.07 * hv));
            Ui.textCentered(c, Ui.ellipsize(c, labels[i], tabW - 8), tx + tabW / 2, tabY + 8, sel ? Theme.ON_ACCENT : Theme.blend(Theme.TEXT_DIM, Theme.TEXT, hv));
            final Page target = Page.values()[i];
            hots.add(new Hot(tx, tabY, tabW, tabH, "tab" + i, () -> switchPage(target)));
        }

        // Page content slides/fades on page change.
        float pp = (float) Theme.easeOutCubic((now - pageChangedAt) / (double) PAGE_NS);
        float slide = pageDir * 14 * (1 - pp);
        c.push();
        c.translate(slide, 0);
        switch (page) {
            case FLIGHT -> renderFlight(c, mouseX, mouseY);
            case EXPLORE -> renderExplore(c, mouseX, mouseY);
            case STATS -> renderStats(c);
            case SETTINGS -> renderSettings(c, mouseX, mouseY);
            case HUD -> renderHudPage(c, mouseX, mouseY);
        }
        // Input widgets are drawn inside the translated page so their text moves with
        // the boxes (previously the text stayed behind while the boxes slid).
        for (EditBox box : fields.values()) {
            box.extractRenderState(g, mouseX, mouseY, partial);
        }
        c.pop();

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
        if (label != null) c.text(Ui.ellipsize(c, label, Math.max(w, 120)), x, y - 10, Theme.MUTED);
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
            box.setWidth(Math.max(8, w - 14));
        }
    }

    /** Inline switch with its own hover and state animations (fixes stuck / jumpy toggles). */
    private void drawToggle(Canvas c, String id, int x, int y, int w, int h, boolean on, Runnable toggle) {
        boolean hov = Ui.inside(mouseX, mouseY, x, y, w, h);
        double hv = anim("hov:" + id).update(hov, 16);
        double tv = anim("on:" + id).update(on, 14);
        Ui.rounded(c, x, y, w, h, 7, Theme.INPUT);
        if (hv > 0.02) Ui.rounded(c, x, y, w, h, 7, Theme.withAlpha(Theme.ACCENT, 0.16 * hv));
        Ui.toggle(c, x + 8, y, w - 16, h, on, tv, hv);
        hot(x, y, w, h, id, () -> {
            anim("hov:" + id).press();
            toggle.run();
        });
    }

    // ---- Flight page ---------------------------------------------------------

    private void renderFlight(Canvas c, int mx, int my) {
        LocalPlayer player = this.minecraft.player;
        if (player == null) return;
        int colW = (leftW - 8) / 2;
        drawInput(c, "fx", pageX, pageTop + 12, colW, 22, tr("baritonegui.flight.targetX", "目标 X"));
        drawInput(c, "fz", pageX + colW + 8, pageTop + 12, leftW - colW - 8, 22, tr("baritonegui.flight.targetZ", "目标 Z"));
        int speedW = Math.max(60, leftW - 88);
        drawInput(c, "speed", pageX, pageTop + 56, speedW, 22, tr("baritonegui.flight.speed", "烟花消耗速度"));
        button(c, "saveSpeed", pageX + leftW - 80, pageTop + 56, 80, 22, tr("baritonegui.flight.save", "保存"), Ui.Style.SECONDARY, true, this::applySpeed);

        int btnY = pageTop + 92;
        int gap = 8;
        int wStart = Math.max(56, (int) ((leftW - gap * 2) * 0.40));
        int wPause = Math.max(48, (int) ((leftW - gap * 2) * 0.32));
        int wStop = Math.max(40, leftW - gap * 2 - wStart - wPause);
        button(c, "start", pageX, btnY, wStart, 30, FlightManager.isFlying()
                ? tr("baritonegui.flight.retarget", "更新目标") : tr("baritonegui.flight.start", "开始飞行"), Ui.Style.PRIMARY, true, this::startFlight);
        boolean flying = FlightManager.isFlying();
        button(c, "pause", pageX + wStart + gap, btnY, wPause, 30,
                FlightManager.isPaused() ? tr("baritonegui.flight.resume", "恢复飞行") : tr("baritonegui.flight.pause", "暂停接管"),
                Ui.Style.SECONDARY, flying, this::togglePause);
        button(c, "stop", pageX + wStart + wPause + gap * 2, btnY, wStop, 30, tr("baritonegui.flight.stop", "停止"), Ui.Style.DANGER, true, () -> {
            if (FlightManager.isSurveyActive()) FlightManager.stopSurvey(); else FlightManager.stopFlight();
        });

        // Forecast card
        int cardY = pageTop;
        int cardH = Math.max(96, Math.min(150, pageBottom - pageTop));
        Ui.rounded(c, rightX, cardY, rightW, cardH, 12, Theme.withAlpha(Theme.CARD, 0.92));
        c.text(tr("baritonegui.flight.forecast", "预计用时"), rightX + 12, cardY + 10, Theme.MUTED);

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
        c.text(Ui.ellipsize(c, etaText, rightW - 90), rightX + 12, cardY + 24, Theme.TEXT);
        if (remaining >= 0) {
            String dist = FlightFormat.distance(remaining, s().useTenThousands, false);
            Ui.textRight(c, dist, rightX + rightW - 12, cardY + 24, Theme.ACCENT_2);
        }

        FlightManager.Forecast forecast = remaining >= 0 ? FlightManager.estimate(remaining) : null;
        int rowY = cardY + 46;
        c.fill(rightX + 12, rowY - 6, rightX + rightW - 12, rowY - 5, Theme.BORDER_SOFT);
        int statStep = cardH < 130 ? 16 : 18;
        drawStatRow(c, rightX, rightW, rowY,
                tr("baritonegui.flight.rockets", "预计烟花"),
                forecast == null ? tr("baritonegui.flight.noData", "飞行数据不足") : FlightFormat.rockets(forecast.rockets(), false));
        drawStatRow(c, rightX, rightW, rowY + statStep,
                tr("baritonegui.flight.wear", "预计鞘翅损耗"),
                forecast == null ? tr("baritonegui.flight.noData", "飞行数据不足") : FlightFormat.elytras(forecast.durability(), 432, false));

        if (flying || FlightManager.isSurveyActive()) {
            int sepY = rowY + statStep * 2 + 3;
            c.fill(rightX + 12, sepY, rightX + rightW - 12, sepY + 1, Theme.BORDER_SOFT);
            drawStatRow(c, rightX, rightW, sepY + 6,
                    tr("baritonegui.flight.used", "本趟已用烟花"), FlightManager.trackedRockets() + " " + tr("baritonegui.unit.rockets", "发"));
            if (sepY + 6 + statStep < cardY + cardH - 4) {
                drawStatRow(c, rightX, rightW, sepY + 6 + statStep,
                        tr("baritonegui.flight.flown", "已飞距离"), FlightFormat.compactDistance(FlightManager.trackedDistance(), s().useTenThousands, false));
            }
        } else {
            drawStatRow(c, rightX, rightW, rowY + statStep * 2 + 6, tr("baritonegui.flight.mode", "当前状态"),
                    FlightManager.hasTarget() ? tr("baritonegui.flight.standby", "待起飞") : tr("baritonegui.flight.idle", "空闲"));
        }

        // Status / hint under the action buttons
        int hintY = btnY + 38;
        boolean showHint = hintY + 8 <= pageBottom;
        if (FlightManager.isSurveyActive()) {
            String st = tr1("baritonegui.flight.surveyRunning", "探索进行中 · 已完成 %s 个航点", FlightManager.surveyReached());
            if (showHint) c.text(Ui.ellipsize(c, st, leftW), pageX, hintY, Theme.SUCCESS);
        } else if (!error.isEmpty()) {
            if (showHint) c.text(Ui.ellipsize(c, error, Math.max(leftW, pageW - 130)), pageX, hintY, Theme.DANGER);
        } else if (showHint) {
            String keyName = KeyLabel.of(BaritoneGuiMod.pauseKey, "U");
            String hint = tr1("baritonegui.flight.hint", "进入下界、装备鞘翅并携带烟花后开始；%s 键可随时暂停接管。", keyName);
            c.text(Ui.ellipsize(c, hint, pageW), pageX, hintY, Theme.FAINT);
        }
    }

    private void drawStatRow(Canvas c, int x, int w, int y, String label, String value) {
        int vw = c.textWidth(value);
        c.text(Ui.ellipsize(c, label, Math.max(20, w - 36 - vw)), x + 12, y, Theme.MUTED);
        Ui.textRight(c, value, x + w - 12, y, Theme.TEXT);
    }

    // ---- Explore page --------------------------------------------------------

    private void renderExplore(Canvas c, int mx, int my) {
        int segW = Math.min(104, (pageW - 160) / 2);
        segW = Math.max(72, segW);
        button(c, "modeRandom", pageX, pageTop, segW, 22, tr("baritonegui.explore.random", "随机探索"),
                Ui.Style.PRIMARY, s().surveyRandom, () -> setSurveyMode(true));
        button(c, "modeSpiral", pageX + segW + 6, pageTop, segW, 22, tr("baritonegui.explore.spiral", "螺旋扫图"),
                Ui.Style.PRIMARY, !s().surveyRandom, () -> setSurveyMode(false));
        // Paint selected-state overlay indicators
        if (s().surveyRandom) Ui.rounded(c, pageX + segW + 6, pageTop, segW, 22, 9, Theme.withAlpha(Theme.PANEL_SOLID, 0.55));
        else Ui.rounded(c, pageX, pageTop, segW, 22, 9, Theme.withAlpha(Theme.PANEL_SOLID, 0.55));
        Ui.textCentered(c, Ui.ellipsize(c, tr("baritonegui.explore.random", "随机探索"), segW - 6), pageX + segW / 2, pageTop + 7, s().surveyRandom ? Theme.ON_ACCENT : Theme.TEXT_DIM);
        Ui.textCentered(c, Ui.ellipsize(c, tr("baritonegui.explore.spiral", "螺旋扫图"), segW - 6), pageX + segW + 6 + segW / 2, pageTop + 7, s().surveyRandom ? Theme.TEXT_DIM : Theme.ON_ACCENT);
        button(c, "locate", pageX + pageW - 128, pageTop, 128, 22, tr("baritonegui.explore.useHere", "中心设为当前位置"), Ui.Style.SECONDARY, true, () -> {
            s().surveyCenterX = px();
            s().surveyCenterZ = pz();
            s().surveyCenterSet = true;
            s().save();
            if (fields.containsKey("centerX")) fields.get("centerX").setValue(Integer.toString(px()));
            if (fields.containsKey("centerZ")) fields.get("centerZ").setValue(Integer.toString(pz()));
        });

        int colW = (pageW - 10) / 2;
        int ih = exploreInputH;
        drawInput(c, "centerX", pageX, exploreFieldY(0), colW, ih, tr("baritonegui.explore.centerX", "中心 X"));
        drawInput(c, "centerZ", pageX + colW + 10, exploreFieldY(0), colW, ih, tr("baritonegui.explore.centerZ", "中心 Z"));
        drawInput(c, "radius", pageX, exploreFieldY(1), colW, ih, tr("baritonegui.explore.radius", "范围半径"));
        drawInput(c, "spacing", pageX + colW + 10, exploreFieldY(1), colW, ih, tr("baritonegui.explore.spacing", "候选点间距"));
        drawInput(c, "limit", pageX, exploreFieldY(2), colW, ih, tr("baritonegui.explore.limit", "目标数量上限 (0=不限)"));
        drawInput(c, "switch", pageX + colW + 10, exploreFieldY(2), colW, ih, tr("baritonegui.explore.switch", "换点距离"));
        if (s().surveyRandom) {
            drawInput(c, "minLeg", pageX, exploreFieldY(3), colW, ih, tr("baritonegui.explore.minLeg", "最短航段"));
            drawInput(c, "maxLeg", pageX + colW + 10, exploreFieldY(3), colW, ih, tr("baritonegui.explore.maxLeg", "最长航段"));
        } else {
            drawInput(c, "direction", pageX, exploreFieldY(3), colW, ih, tr("baritonegui.explore.direction", "起始方向 (0-3)"));
            int tx = pageX + colW + 10;
            int ty = exploreFieldY(3);
            drawToggle(c, "cw", tx, ty, colW, ih, s().surveyClockwise, () -> {
                s().surveyClockwise = !s().surveyClockwise;
                s().save();
                error = "";
            });
            c.text(tr("baritonegui.explore.clockwise", "顺时针"), tx + 62, ty + (ih - 8) / 2, Theme.TEXT_DIM);
        }

        int statusY = Math.min(pageBottom - 36, exploreFieldY(3) + ih + 5);
        String status = FlightManager.isSurveyActive()
                ? tr2("baritonegui.explore.statusActive", "探索中 · 已完成 %s · 已记录 %s 个区域", FlightManager.surveyReached(), FlightManager.surveyVisited())
                : tr2("baritonegui.explore.statusIdle", "候选航点 %s 个 · 已记录 %s 个区域", FlightManager.surveyCandidates(), FlightManager.surveyVisited());
        c.text(Ui.ellipsize(c, status, pageW), pageX, statusY, FlightManager.isSurveyActive() ? Theme.SUCCESS : Theme.MUTED);

        int btnY = pageBottom - 28;
        int bw = Math.min(126, Math.max(88, (pageW - 160) / 2));
        button(c, "surveyStart", pageX, btnY, bw, 28, tr("baritonegui.explore.start", "开始探索"), Ui.Style.PRIMARY, !FlightManager.isSurveyActive(), this::startSurvey);
        button(c, "surveyStop", pageX + bw + 8, btnY, bw, 28, tr("baritonegui.explore.stop", "结束并接管"), Ui.Style.DANGER, FlightManager.isSurveyActive(), () -> {
            FlightManager.stopSurvey();
            error = "";
        });
        int tx = pageX + bw * 2 + 20;
        int avail = pageX + pageW - tx;
        if (avail > 60) {
            if (!error.isEmpty()) {
                c.text(Ui.ellipsize(c, error, avail), tx, btnY + 10, Theme.DANGER);
            } else {
                c.text(Ui.ellipsize(c, tr("baritonegui.explore.hint", "探索支持主世界、下界与末地等所有维度"), avail), tx, btnY + 10, Theme.FAINT);
            }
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
        int y = pageTop + 4;
        int step = Math.max(19, Math.min(24, (pageBottom - pageTop - 26) / 6));
        // Left column: lifetime
        c.text(tr("baritonegui.stats.lifetime", "累计数据"), pageX, y, Theme.ACCENT);
        y += 20;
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
        int ry = pageTop + 4;
        c.text(tr("baritonegui.stats.current", "本次飞行"), rightX, ry, Theme.ACCENT_2);
        statRow(c, rightX, rightW, ry + 22, tr("baritonegui.stats.flown", "已飞距离"), FlightFormat.compactDistance(FlightManager.trackedDistance(), s().useTenThousands, false));
        statRow(c, rightX, rightW, ry + 22 + step, tr("baritonegui.stats.usedRockets", "已用烟花"), Long.toString(FlightManager.trackedRockets()));
        statRow(c, rightX, rightW, ry + 22 + step * 2, tr("baritonegui.stats.usedWear", "鞘翅耐久损耗"), Integer.toString(FlightManager.trackedDurability()));
        statRow(c, rightX, rightW, ry + 22 + step * 3, tr("baritonegui.stats.speed", "当前速度"), FlightFormat.distance(FlightManager.trackedSpeed(), s().useTenThousands, false) + tr("baritonegui.stats.perMinute", "/分钟"));
        if (!FlightManager.isFlying() && p.trips() == 0) {
            int ey = ry + 22 + step * 4 + 10;
            if (ey + 8 < pageBottom) {
                c.text(Ui.ellipsize(c, tr("baritonegui.stats.empty", "完成一次 128 格以上的飞行后即可生成消耗估算"), rightW), rightX, ey, Theme.MUTED);
            }
        }
    }

    private void statRow(Canvas c, int x, int w, int y, String label, String value) {
        int vw = c.textWidth(value);
        c.text(Ui.ellipsize(c, label, Math.max(16, w - 8 - vw)), x, y, Theme.MUTED);
        Ui.textRight(c, value, x + w, y, Theme.TEXT);
    }

    // ---- Settings page -------------------------------------------------------

    private void renderSettings(Canvas c, int mx, int my) {
        int rowH = settingsStep();
        int y = pageTop + 2;
        int fw = settingsFieldW();
        int inputX = pageX + leftW - fw;
        int labelW = Math.max(40, leftW - fw - 8);
        c.text(Ui.ellipsize(c, tr("baritonegui.settings.speedDesc", "烟花消耗速度"), labelW), pageX, y + 7, Theme.TEXT_DIM);
        drawInput(c, "setSpeed", inputX, y, fw, 22, null);
        y += rowH;
        c.text(Ui.ellipsize(c, tr("baritonegui.settings.rocketSlot", "烟花所在快捷栏槽位 (1-9)"), labelW), pageX, y + 7, Theme.TEXT_DIM);
        drawInput(c, "setRocket", inputX, y, fw, 22, null);
        y += rowH;
        c.text(Ui.ellipsize(c, tr("baritonegui.settings.foodSlot", "食物所在快捷栏槽位 (1-9)"), labelW), pageX, y + 7, Theme.TEXT_DIM);
        drawInput(c, "setFood", inputX, y, fw, 22, null);
        y += rowH;
        c.text(Ui.ellipsize(c, tr("baritonegui.settings.refill", "背包自动补给"), labelW), pageX, y + 7, Theme.TEXT_DIM);
        drawToggle(c, "refill", inputX, y, fw, 22, s().refillHotbar, () -> {
            s().refillHotbar = !s().refillHotbar;
            s().save();
        });
        y += rowH;

        button(c, "saveSettings", pageX, pageBottom - 28, 110, 26, tr("baritonegui.button.save", "保存"), Ui.Style.PRIMARY, true, this::applySettings);
        int msgX = pageX + 118;
        int msgW = appX - 12 - msgX;
        if (msgW > 40) {
            if (!error.isEmpty()) c.text(Ui.ellipsize(c, error, msgW), msgX, pageBottom - 19, Theme.DANGER);
            else c.text(Ui.ellipsize(c, tr("baritonegui.settings.hint", "鞘翅参数可在主面板「鞘翅」分类调整"), msgW), msgX, pageBottom - 19, Theme.FAINT);
        }

        // Interface appearance block (shared with the main GUI settings screen)
        AppearanceUi.draw(c, appX, appY, appW, appH, mx, my);
    }

    // ---- HUD page ------------------------------------------------------------

    private void renderHudPage(Canvas c, int mx, int my) {
        int y = pageTop + 2;
        c.text(Ui.ellipsize(c, tr("baritonegui.hud.show", "显示飞行 HUD"), Math.max(40, leftW - 76)), pageX, y + 7, Theme.TEXT_DIM);
        drawToggle(c, "hudShow", pageX + leftW - 68, y, 68, 22, s().hud, () -> {
            s().hud = !s().hud;
            s().save();
        });
        y += 34;
        c.text(tr("baritonegui.hud.unit", "距离单位"), pageX, y + 7, Theme.TEXT_DIM);
        int unitW = 46;
        int ux = pageX + leftW - unitW * 2 - 4;
        button(c, "unit10k", ux, y, unitW, 22, tr("baritonegui.hud.unit10k", "万格"), Ui.Style.PRIMARY, s().useTenThousands, () -> {
            s().useTenThousands = true;
            s().save();
        });
        button(c, "unit1k", ux + unitW + 4, y, unitW, 22, tr("baritonegui.hud.unit1k", "千格"), Ui.Style.PRIMARY, !s().useTenThousands, () -> {
            s().useTenThousands = false;
            s().save();
        });
        if (s().useTenThousands) Ui.rounded(c, ux + unitW + 4, y, unitW, 22, 9, Theme.withAlpha(Theme.PANEL_SOLID, 0.55));
        else Ui.rounded(c, ux, y, unitW, 22, 9, Theme.withAlpha(Theme.PANEL_SOLID, 0.55));
        Ui.textCentered(c, tr("baritonegui.hud.unit10k", "万格"), ux + unitW / 2, y + 7, s().useTenThousands ? Theme.ON_ACCENT : Theme.TEXT_DIM);
        Ui.textCentered(c, tr("baritonegui.hud.unit1k", "千格"), ux + unitW + 4 + unitW / 2, y + 7, s().useTenThousands ? Theme.TEXT_DIM : Theme.ON_ACCENT);

        y += 34;
        int avail = Math.min(leftW, pageW - 130);
        int fw = Math.max(56, (avail - 10) / 2);
        drawInput(c, "hudX", pageX, y, fw, 22, tr("baritonegui.hud.offsetX", "水平偏移"));
        drawInput(c, "hudY", pageX + fw + 10, y, fw, 22, tr("baritonegui.hud.offsetY", "垂直偏移"));

        // Anchor selector 3x3
        int gx = rightX;
        int gy = pageTop + 2;
        int cell = 30;
        int gap = 4;
        c.text(tr("baritonegui.hud.anchor", "HUD 位置"), gx, gy, Theme.MUTED);
        gy += 14;
        for (int i = 0; i < 9; i++) {
            int cx = gx + (i % 3) * (cell + gap);
            int cy = gy + (i / 3) * (cell + gap);
            boolean sel = s().hudAnchor == i;
            boolean hov = Ui.inside(mx, my, cx, cy, cell, cell);
            Ui.rounded(c, cx, cy, cell, cell, 6, sel ? Theme.ACCENT : (hov ? Theme.CARD_HOVER : Theme.INPUT));
            Ui.rounded(c, cx + cell / 2 - 4, cy + cell / 2 - 4, 8, 8, 3, sel ? Theme.ON_ACCENT : Theme.MUTED);
            final int anchor = i;
            hot(cx, cy, cell, cell, "anchor" + i, () -> {
                s().hudAnchor = anchor;
                s().save();
            });
        }
        // Preview box (kept above the save button)
        int saveY = pageBottom - 26;
        int py = gy + 3 * (cell + gap) + 6;
        int ph = Math.max(22, saveY - py - 8);
        Ui.rounded(c, gx, py, rightW, ph, 8, Theme.withAlpha(Theme.CARD, 0.85));
        if (ph > 20) {
            int pillW = Math.min(rightW - 12, 92);
            int pillH = 12;
            int anchor = s().hudAnchor;
            int pxx = gx + switch (anchor % 3) { case 0 -> 6; case 2 -> rightW - pillW - 6; default -> (rightW - pillW) / 2; };
            int pyy = py + switch (anchor / 3) { case 0 -> 5; case 2 -> Math.max(4, ph - pillH - 5); default -> (ph - pillH) / 2; };
            Ui.rounded(c, pxx, pyy, pillW, pillH, 5, Theme.withAlpha(Theme.PANEL_SOLID, 0.9));
            Ui.rounded(c, pxx + 4, pyy + 4, 4, 4, 2, Theme.SUCCESS);
            c.text(Ui.ellipsize(c, "12m · 5.3k", pillW - 14), pxx + 11, pyy + 2, Theme.TEXT);
        }
        button(c, "saveHud", pageX, saveY, 110, 26, tr("baritonegui.button.save", "保存"), Ui.Style.PRIMARY, true, this::applyHud);
        if (!error.isEmpty()) c.text(Ui.ellipsize(c, error, Math.max(40, pageX + leftW - 120)), pageX + 118, saveY + 9, Theme.DANGER);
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

    private boolean appearanceClick(int lmx, int lmy) {
        return page == Page.SETTINGS && AppearanceUi.click(appX, appY, appW, appH, lmx, lmy);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (closing) return true;
        if (event.button() == Keys.MOUSE_BUTTON_LEFT) {
            int lmx = UiPrefs.toLogical(event.x());
            int lmy = UiPrefs.toLogical(event.y());
            if (appearanceClick(lmx, lmy)) {
                draggingAppearance = true;
                return true;
            }
            for (int i = hots.size() - 1; i >= 0; i--) {
                Hot hot = hots.get(i);
                if (Ui.inside(lmx, lmy, hot.x, hot.y, hot.w, hot.h)) {
                    hot.action.run();
                    return true;
                }
            }
        }
        MouseButtonEvent scaled = Math.abs(UiPrefs.zoomF() - 1f) > 0.001f && event.button() <= 1
                ? new MouseButtonEvent(event.x() / UiPrefs.zoom(), event.y() / UiPrefs.zoom(), new MouseButtonInfo(event.button(), event.modifiers()))
                : event;
        return super.mouseClicked(scaled, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (draggingAppearance && event.button() == Keys.MOUSE_BUTTON_LEFT) {
            appearanceClick(UiPrefs.toLogical(event.x()), UiPrefs.toLogical(event.y()));
            return true;
        }
        MouseButtonEvent scaled = Math.abs(UiPrefs.zoomF() - 1f) > 0.001f && event.button() <= 1
                ? new MouseButtonEvent(event.x() / UiPrefs.zoom(), event.y() / UiPrefs.zoom(), new MouseButtonInfo(event.button(), event.modifiers()))
                : event;
        return super.mouseDragged(scaled, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggingAppearance = false;
        return super.mouseReleased(event);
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
