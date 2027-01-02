package baritonegui;

import baritonegui.flight.AppearanceUi;
import baritonegui.flight.Theme;
import baritonegui.flight.UiPrefs;
import baritonegui.ui.Canvas;
import baritonegui.ui.Ui;
import baritonegui.ui.UiAnim;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Mod preferences, the shared interface-appearance controls and a Baritone compatibility check. */
public class GuiSettingsScreen extends Screen {

    private final Screen parent;
    private String detectText = "";
    private int detectColor = Theme.WARNING;
    private boolean detected;
    private long enterTime;
    private long nextDetectAt;
    private long openedAt = System.nanoTime();
    private long closingAt;
    private boolean closing;
    private long lastFrame;
    private float layoutZoom;
    private boolean draggingAppearance;
    private int mouseX, mouseY;
    private int panelX, panelY, panelW, panelH;
    private int leftX, leftW;
    private int appX, appY, appW, appH;
    private final List<Hot> hots = new ArrayList<>();
    private final Map<String, UiAnim> anims = new HashMap<>();

    private static final class Hot {
        final int x, y, w, h;
        final Runnable action;

        Hot(int x, int y, int w, int h, Runnable action) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.action = action;
        }
    }

    public GuiSettingsScreen(Screen parent) {
        super(Lang.tx("baritonegui.screen.settings", "GUI模组设置"));
        this.parent = parent;
    }

    private static String tr(String key, String fallback) {
        return Lang.tx(key, fallback).getString();
    }

    private static String tr1(String key, String fallback, Object a) {
        return Lang.tx1(key, fallback, a).getString();
    }

    private UiAnim anim(String key) {
        return anims.computeIfAbsent(key, k -> new UiAnim());
    }

    @Override
    protected void init() {
        layoutZoom = UiPrefs.zoomF();
        int lw = UiPrefs.logicalW(this.width);
        int lh = UiPrefs.logicalH(this.height);
        int availW = Math.max(360, lw - 16);
        int availH = Math.max(248, lh - 12);
        appW = Math.min(244, Math.max(196, availW / 2 - 8));
        panelW = Math.min(availW, Math.max(420, (int) Math.round(580 * UiPrefs.size())));
        panelH = Math.min(availH, Math.max(256, (int) Math.round(300 * UiPrefs.size())));
        panelX = (lw - panelW) / 2;
        panelY = Math.max(4, (lh - panelH) / 2);
        leftX = panelX + 20;
        leftW = panelX + panelW - 20 - appW - 12 - leftX;
        appX = panelX + panelW - 20 - appW;
        appY = panelY + 50;
        appH = Math.max(96, panelY + panelH - 12 - appY);
        enterTime = System.currentTimeMillis();
        nextDetectAt = enterTime + 350;
        detectText = tr("baritonegui.detect.detecting", "正在检测Baritone是否适配...");
        detectColor = Theme.WARNING;
        detected = false;
    }

    private static boolean baritoneModLoaded() {
        try {
            FabricLoader loader = FabricLoader.getInstance();
            if (loader.getModContainer("baritone").isPresent() || loader.isModLoaded("baritone")) return true;
            for (var mod : loader.getAllMods()) {
                String id = mod.getMetadata().getId();
                String name = mod.getMetadata().getName();
                if ("baritone".equalsIgnoreCase(id) || (name != null && name.toLowerCase(java.util.Locale.ROOT).contains("baritone"))) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private void performDetection() {
        boolean modLoaded = baritoneModLoaded();
        boolean apiOk = BaritoneBridge.isAvailable();
        if (!modLoaded && !apiOk) {
            detectText = tr("baritonegui.detect.noBaritone", "未检测到Baritone");
            detectColor = Theme.DANGER;
            detected = true;
        } else if (apiOk) {
            detectText = tr("baritonegui.detect.compatible", "Baritone适配");
            detectColor = Theme.SUCCESS;
            detected = true;
        } else {
            // Baritone is installed but the bridge has not come up yet: retry later
            // instead of permanently reporting "not installed".
            detectText = tr1("baritonegui.detect.notApiDetail", "Baritone未适配：%s", BaritoneBridge.failureReason());
            detectColor = Theme.DANGER;
            detected = false;
            nextDetectAt = System.currentTimeMillis() + 800;
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        long now = System.nanoTime();
        if (closing && now - closingAt >= 170_000_000L) {
            BaritoneGuiCompat.openScreen(this.minecraft, parent);
            return;
        }
        if (Math.abs(UiPrefs.zoomF() - layoutZoom) > 0.001f) {
            init();
        }
        this.mouseX = UiPrefs.toLogical(mx);
        this.mouseY = UiPrefs.toLogical(my);
        if (!detected && System.currentTimeMillis() >= nextDetectAt) {
            performDetection();
        }
        boolean advance = lastFrame == 0 || now - lastFrame > 700_000L;
        double dt = lastFrame == 0 ? 0.016 : Math.min(0.06, (now - lastFrame) / 1e9);
        if (advance) lastFrame = now;
        double open = closing ? 1 - Theme.easeInCubic((now - closingAt) / 170_000_000.0)
                : Theme.easeOutQuint((now - openedAt) / 230_000_000.0);
        Canvas c = new UiCanvas(this.minecraft, g);
        c.setZoom(UiPrefs.zoomF());
        c.fill(0, 0, c.width(), c.height(), Theme.withAlpha(Theme.OVERLAY, 0.58 * open));
        c.push();
        c.translate(0, (float) ((1 - open) * 12));
        Ui.panel(c, panelX, panelY, panelW, panelH, 16);
        hots.clear();
        int lmx = mouseX;
        int lmy = mouseY;

        c.text(this.title.getString(), panelX + 20, panelY + 14, Theme.TEXT);
        c.text(tr("baritonegui.settingsPanel.subtitle", "界面与兼容性"), panelX + 20, panelY + 28, Theme.MUTED);

        // Left column: detection status, exit-after-execute toggle, back button
        int statusY = panelY + 52;
        Ui.rounded(c, leftX, statusY, leftW, 30, 9, Theme.withAlpha(detectColor, 0.10));
        double pulse = detected ? 1 : 0.55 + 0.45 * Math.sin(now / 2.2e8);
        Ui.rounded(c, leftX + 10, statusY + 12, 6, 6, 3, Theme.withAlpha(detectColor, pulse));
        c.text(Ui.ellipsize(c, detectText, leftW - 32), leftX + 24, statusY + 11, detectColor);

        int rowY = statusY + 40;
        boolean exit = BaritoneGuiMod.CONFIG.exitAfterExecute;
        boolean hov = Ui.inside(lmx, lmy, leftX, rowY, leftW, 30);
        Ui.rounded(c, leftX, rowY, leftW, 30, 9, hov ? Theme.CARD_HOVER : Theme.CARD);
        double exitAnim = anim("exit").update(exit, 14);
        Ui.switchControl(c, leftX + 10, rowY + 7, exit, exitAnim, 0);
        c.text(Ui.ellipsize(c, tr("baritonegui.checkbox.exitAfterExecute", "点击\"执行\"后退出GUI界面"), leftW - 52), leftX + 46, rowY + 11, Theme.TEXT);
        hot(leftX, rowY, leftW, 30, () -> {
            anim("exit").press();
            BaritoneGuiMod.CONFIG.exitAfterExecute = !BaritoneGuiMod.CONFIG.exitAfterExecute;
            BaritoneGuiMod.Settings.save();
        });

        int by = panelY + panelH - 36;
        UiAnim ba = anim("back");
        boolean bh = Ui.inside(lmx, lmy, leftX, by, 104, 26);
        Ui.button(c, leftX, by, 104, 26, tr("baritonegui.button.back", "返回"), Ui.Style.SECONDARY,
                ba.update(bh, 16), ba.pressPulse(), true);
        hot(leftX, by, 104, 26, () -> {
            ba.press();
            beginClose();
        });

        // Right column: interface appearance
        AppearanceUi.draw(c, appX, appY, appW, appH, lmx, lmy);

        c.pop();
    }

    private void hot(int x, int y, int w, int h, Runnable action) {
        hots.add(new Hot(x, y, w, h, action));
    }

    private boolean appearanceClick(int lmx, int lmy) {
        return AppearanceUi.click(appX, appY, appW, appH, lmx, lmy);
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
        MouseButtonEvent scaled = Math.abs(UiPrefs.zoomF() - 1f) > 0.001f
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
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggingAppearance = false;
        return super.mouseReleased(event);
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
