package baritonegui;

import baritonegui.flight.Theme;
import baritonegui.ui.Canvas;
import baritonegui.ui.Ui;
import baritonegui.ui.UiAnim;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Mod preferences plus a passive Baritone compatibility check. */
public class GuiSettingsScreen extends Screen {

    private final Screen parent;
    private String detectText = "";
    private int detectColor = Theme.WARNING;
    private boolean detected;
    private long enterTime;
    private long openedAt = System.nanoTime();
    private long closingAt;
    private boolean closing;
    private long lastFrame;
    private int mouseX, mouseY;
    private int panelX, panelY, panelW, panelH;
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

    private UiAnim anim(String key) {
        return anims.computeIfAbsent(key, k -> new UiAnim());
    }

    @Override
    protected void init() {
        panelW = Math.min(Math.max(320, this.width - 24), 440);
        panelH = Math.min(Math.max(210, this.height - 24), 250);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
        enterTime = System.currentTimeMillis();
        detectText = tr("baritonegui.detect.detecting", "正在检测Baritone是否适配...");
        detectColor = Theme.WARNING;
        detected = false;
        openedAt = System.nanoTime();
    }

    private void performDetection() {
        boolean modLoaded = FabricLoader.getInstance().getModContainer("baritone").isPresent();
        boolean apiOk = BaritoneBridge.isAvailable();
        if (!modLoaded) {
            detectText = tr("baritonegui.detect.noBaritone", "未检测到Baritone");
            detectColor = Theme.DANGER;
        } else if (apiOk) {
            detectText = tr("baritonegui.detect.compatible", "Baritone适配");
            detectColor = Theme.SUCCESS;
        } else {
            detectText = tr("baritonegui.detect.notApi", "Baritone未适配，请下载api版本！");
            detectColor = Theme.DANGER;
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
        mouseX = mx;
        mouseY = my;
        if (!detected && System.currentTimeMillis() - enterTime >= 350) {
            performDetection();
            detected = true;
        }
        double dt = lastFrame == 0 ? 0.016 : Math.min(0.06, (now - lastFrame) / 1e9);
        lastFrame = now;
        double open = closing ? 1 - Theme.easeInCubic((now - closingAt) / 170_000_000.0)
                : Theme.easeOutQuint((now - openedAt) / 230_000_000.0);
        Canvas c = new UiCanvas(this.minecraft, g);
        c.fill(0, 0, c.width(), c.height(), Theme.withAlpha(0xFF07090E, 0.58 * open));
        c.push();
        c.translate(0, (float) ((1 - open) * 12));
        Ui.panel(c, panelX, panelY, panelW, panelH, 16);
        hots.clear();

        c.text(this.title.getString(), panelX + 20, panelY + 18, Theme.TEXT);
        c.text(tr("baritonegui.settingsPanel.subtitle", "界面与兼容性"), panelX + 20, panelY + 32, Theme.MUTED);

        int rowY = panelY + 66;
        boolean exit = BaritoneGuiMod.CONFIG.exitAfterExecute;
        boolean hov = Ui.inside(mx, my, panelX + 20, rowY, panelW - 40, 30);
        Ui.rounded(c, panelX + 20, rowY, panelW - 40, 30, 9, hov ? Theme.CARD_HOVER : Theme.CARD);
        Ui.switchControl(c, panelX + 30, rowY + 7, exit, anim("exit").update(exit, 14), 0);
        c.text(tr("baritonegui.checkbox.exitAfterExecute", "点击\"执行\"后退出GUI界面"), panelX + 70, rowY + 11, Theme.TEXT);
        hot(panelX + 20, rowY, panelW - 40, 30, () -> {
            anim("exit").press();
            BaritoneGuiMod.CONFIG.exitAfterExecute = !BaritoneGuiMod.CONFIG.exitAfterExecute;
            BaritoneGuiMod.Settings.save();
        });

        int statusY = rowY + 48;
        Ui.rounded(c, panelX + 20, statusY, panelW - 40, 30, 9, Theme.withAlpha(detectColor, 0.10));
        double pulse = detected ? 1 : 0.55 + 0.45 * Math.sin(now / 2.2e8);
        Ui.rounded(c, panelX + 32, statusY + 12, 6, 6, 3, Theme.withAlpha(detectColor, pulse));
        c.text(detectText, panelX + 46, statusY + 11, detectColor);

        int by = panelY + panelH - 40;
        UiAnim ba = anim("back");
        boolean bh = Ui.inside(mx, my, panelX + panelW - 124, by, 104, 26);
        Ui.button(c, panelX + panelW - 124, by, 104, 26, tr("baritonegui.button.back", "返回"), Ui.Style.SECONDARY,
                ba.update(bh, 16), ba.pressPulse(), true);
        hot(panelX + panelW - 124, by, 104, 26, () -> {
            ba.press();
            beginClose();
        });

        c.pop();
    }

    private void hot(int x, int y, int w, int h, Runnable action) {
        hots.add(new Hot(x, y, w, h, action));
    }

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
