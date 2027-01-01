package baritonegui;

import baritonegui.flight.Theme;
import baritonegui.ui.Canvas;
import baritonegui.ui.Ui;
import baritonegui.ui.UiAnim;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Hotkey manager: animated card list with edit / delete and add. */
public class GuiListScreen extends Screen {

    private final Screen parent;
    private List<Hotkey> hotkeys;
    private double scroll;
    private double scrollTarget;
    private double maxScroll;
    private int panelX, panelY, panelW, panelH;
    private long openedAt = System.nanoTime();
    private long closingAt;
    private boolean closing;
    private int mouseX, mouseY;
    private final List<Hot> hots = new ArrayList<>();
    private final Map<String, UiAnim> anims = new HashMap<>();
    private long lastFrame;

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

    public GuiListScreen(Screen parent) {
        super(Lang.tx("baritonegui.screen.hotkeys", "BaritoneGUI - 快捷键管理"));
        this.parent = parent;
        this.hotkeys = new ArrayList<>(HotkeyManager.getHotkeys());
    }

    private static String tr(String key, String fallback) {
        return Lang.tx(key, fallback).getString();
    }

    private UiAnim anim(String key) {
        return anims.computeIfAbsent(key, k -> new UiAnim());
    }

    @Override
    protected void init() {
        panelW = Math.min(Math.max(360, this.width - 24), 760);
        panelH = Math.min(Math.max(240, this.height - 24), 480);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
        openedAt = System.nanoTime();
    }

    private void button(Canvas c, String id, int x, int y, int w, int h, String label, Ui.Style style, boolean enabled, Runnable action) {
        UiAnim a = anim(id);
        boolean hov = enabled && Ui.inside(mouseX, mouseY, x, y, w, h);
        double hv = a.update(hov, 16);
        Ui.button(c, x, y, w, h, label, style, hv, a.pressPulse(), enabled);
        if (enabled) hots.add(new Hot(x, y, w, h, id, () -> {
            a.press();
            action.run();
        }));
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
        double dt = lastFrame == 0 ? 0.016 : Math.min(0.06, (now - lastFrame) / 1e9);
        lastFrame = now;
        double open = closing ? 1 - Theme.easeInCubic((now - closingAt) / 170_000_000.0)
                : Theme.easeOutQuint((now - openedAt) / 240_000_000.0);
        Canvas c = new UiCanvas(this.minecraft, g);
        c.fill(0, 0, c.width(), c.height(), Theme.withAlpha(0xFF07090E, 0.58 * open));
        c.push();
        c.translate(0, (float) ((1 - open) * 12));
        Ui.panel(c, panelX, panelY, panelW, panelH, 16);

        c.text(tr("baritonegui.screen.hotkeys", "BaritoneGUI - 快捷键管理"), panelX + 20, panelY + 18, Theme.TEXT);
        boolean ba = BaritoneBridge.isAvailable();
        String status = ba ? tr("baritonegui.status.connected", "Baritone 已连接") : tr("baritonegui.status.disconnected", "Baritone 未连接");
        int sw = Ui.chipWidth(c, status) + 10;
        Ui.rounded(c, panelX + panelW - 58 - sw, panelY + 17, sw, 18, 9, Theme.withAlpha(ba ? Theme.SUCCESS : Theme.DANGER, 0.12));
        Ui.rounded(c, panelX + panelW - 50 - sw, panelY + 24, 5, 5, 3, ba ? Theme.SUCCESS : Theme.DANGER);
        c.text(status, panelX + panelW - 41 - sw, panelY + 22, ba ? Theme.SUCCESS : Theme.DANGER);

        int listX = panelX + 18;
        int listW = panelW - 36;
        int listTop = panelY + 52;
        int listBottom = panelY + panelH - 52;
        int rowH = 46;
        int gap = 6;

        scroll += (scrollTarget - scroll) * (1 - Math.exp(-dt * 18));
        if (Math.abs(scrollTarget - scroll) < 0.2) scroll = scrollTarget;
        scroll = Math.max(0, Math.min(maxScroll, scroll));

        hots.clear();
        // Footer buttons (registered before list so list items can overlay them in draw order? list is scissored)
        int by = panelY + panelH - 38;
        button(c, "add", listX, by, 128, 26, "+ " + tr("baritonegui.button.addHotkeyShort", "添加快捷键"), Ui.Style.PRIMARY, true, () -> {
            Hotkey h = new Hotkey(tr("baritonegui.list.newHotkey", "新快捷键"), -1, false, false, false, "", true);
            BaritoneGuiCompat.openScreen(this.minecraft, new GuiEditScreen(this, h, this.hotkeys, true));
        });
        button(c, "done", listX + listW - 96, by, 96, 26, tr("baritonegui.button.done", "完成"), Ui.Style.SECONDARY, true, this::beginClose);

        int total = hotkeys.size() * (rowH + gap) - gap;
        maxScroll = Math.max(0, total - (listBottom - listTop));

        c.enableScissor(listX - 4, listTop - 2, listX + listW + 4, listBottom + 2);
        if (hotkeys.isEmpty()) {
            Ui.textCentered(c, tr("baritonegui.list.empty", "暂无快捷键，点击左下角 “+ 添加快捷键”"), listX + listW / 2, listTop + 30, Theme.MUTED);
        }
        for (int i = 0; i < hotkeys.size(); i++) {
            Hotkey h = hotkeys.get(i);
            int y = listTop + i * (rowH + gap) - (int) Math.round(scroll);
            if (y + rowH < listTop - 2 || y > listBottom + 2) continue;
            boolean hov = Ui.inside(mx, my, listX, Math.max(y, listTop), listW, rowH);
            double hv = anim("row" + h.id).update(hov, 14);
            Ui.rounded(c, listX, y, listW, rowH, 10, Theme.blend(Theme.CARD, Theme.CARD_HOVER, hv));
            Ui.rounded(c, listX, y + 12, 3, rowH - 24, 1, Theme.blend(Theme.ACCENT, Theme.ACCENT_2, hv));

            String label = (h.label == null || h.label.isEmpty()) ? tr("baritonegui.list.unnamed", "(未命名)") : h.label;
            int keyW = Ui.chipWidth(c, h.keyComboText());
            c.text(Ui.ellipsize(c, label, listW - keyW - 80), listX + 14, y + 9, Theme.TEXT);
            String cmd = h.command == null ? "" : h.command;
            c.text(Ui.ellipsize(c, cmd, listW - 110), listX + 14, y + 25, Theme.MUTED);

            Ui.rounded(c, listX + listW - keyW - 52, y + 8, keyW, 16, 5, Theme.withAlpha(Theme.ACCENT, 0.14));
            c.text(h.keyComboText(), listX + listW - keyW - 46, y + 12, Theme.ACCENT);
            String st = h.enabled ? tr("baritonegui.state.enabled", "启用") : tr("baritonegui.state.disabled", "禁用");
            Ui.textRight(c, st, listX + listW - 58, y + 28, h.enabled ? Theme.SUCCESS : Theme.DANGER);

            int delW = 46;
            int delX = listX + listW - delW - 4;
            boolean delHov = Ui.inside(mx, my, delX, y + (rowH - 22) / 2, delW - 6, 22);
            double dh = anim("del" + h.id).update(delHov, 18);
            Ui.button(c, delX, y + (rowH - 22) / 2, delW - 6, 22, tr("baritonegui.button.delete", "删除"), Ui.Style.DANGER,
                    dh, anim("del" + h.id).pressPulse(), true);
            hot(listX, y, listW - 58, rowH, "row" + h.id, () -> {
                anim("row" + h.id).press();
                BaritoneGuiCompat.openScreen(this.minecraft, new GuiEditScreen(this, h, this.hotkeys, false));
            });
            hot(delX, y + (rowH - 22) / 2, delW - 6, 22, "del" + h.id, () -> {
                anim("del" + h.id).press();
                this.hotkeys.remove(h);
                HotkeyConfig.save(this.hotkeys);
                HotkeyManager.setHotkeys(this.hotkeys);
                scrollTarget = Math.min(scrollTarget, Math.max(0, maxScroll - rowH - gap));
            });
        }
        c.disableScissor();

        Ui.scrollbar(c, listX + listW + 4, listTop, listBottom - listTop,
                listBottom - listTop, listBottom - listTop + (int) maxScroll, (int) Math.round(scroll));

        c.pop();
        String overlay = ChatCapture.currentOverlay();
        if (overlay != null) OverlayRenderer.draw(c, overlay);
    }

    private void hot(int x, int y, int w, int h, String id, Runnable action) {
        hots.add(new Hot(x, y, w, h, id, action));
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

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (vertical != 0) scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget - vertical * 40));
        return true;
    }

    private void beginClose() {
        if (closing) return;
        closing = true;
        closingAt = System.nanoTime();
    }

    @Override
    public void onClose() {
        HotkeyConfig.save(this.hotkeys);
        HotkeyManager.setHotkeys(this.hotkeys);
        beginClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
