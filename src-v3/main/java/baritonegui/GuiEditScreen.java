package baritonegui;

import baritonegui.flight.Theme;
import baritonegui.ui.Canvas;
import baritonegui.ui.Ui;
import baritonegui.ui.UiAnim;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Add / edit a single hotkey with a modern form layout. */
public class GuiEditScreen extends Screen {

    private final Screen parent;
    private final Hotkey target;
    private final List<Hotkey> list;
    private final boolean isNew;
    private final Hotkey draft = new Hotkey();

    private EditBox labelField;
    private EditBox commandField;
    private boolean capturing;
    private long capturingAt;
    private String statusMsg = "";
    private int statusColor = Theme.MUTED;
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

    public GuiEditScreen(Screen parent, Hotkey target, List<Hotkey> list, boolean isNew) {
        super(Lang.tx(isNew ? "baritonegui.screen.addHotkey" : "baritonegui.screen.editHotkey",
                isNew ? "添加快捷键" : "编辑快捷键"));
        this.parent = parent;
        this.target = target;
        this.list = list;
        this.isNew = isNew;
        draft.id = target.id;
        draft.label = target.label;
        draft.keyCode = target.keyCode;
        draft.ctrl = target.ctrl;
        draft.alt = target.alt;
        draft.shift = target.shift;
        draft.command = target.command;
        draft.enabled = target.enabled;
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
        panelW = Math.min(Math.max(360, this.width - 24), 580);
        panelH = Math.min(Math.max(260, this.height - 24), 372);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
        openedAt = System.nanoTime();
        int fieldX = panelX + 24;
        int fieldW = panelW - 48;
        labelField = new EditBox(this.font, fieldX + 8, panelY + 82, fieldW - 16, 10, Component.literal("label"));
        labelField.setBordered(false);
        labelField.setTextColor(Theme.TEXT);
        labelField.setTextShadow(false);
        labelField.setMaxLength(64);
        labelField.setValue(draft.label == null ? "" : draft.label);
        this.addRenderableWidget(labelField);
        commandField = new EditBox(this.font, fieldX + 8, panelY + 140, fieldW - 16, 10, Component.literal("command"));
        commandField.setBordered(false);
        commandField.setTextColor(Theme.TEXT);
        commandField.setTextShadow(false);
        commandField.setMaxLength(512);
        commandField.setValue(draft.command == null ? "" : draft.command);
        this.addRenderableWidget(commandField);
    }

    private void button(Canvas c, String id, int x, int y, int w, int h, String label, Ui.Style style, boolean enabled, Runnable action) {
        UiAnim a = anim(id);
        boolean hov = enabled && Ui.inside(mouseX, mouseY, x, y, w, h);
        double hv = a.update(hov, 16);
        Ui.button(c, x, y, w, h, label, style, hv, a.pressPulse(), enabled);
        if (enabled) hots.add(new Hot(x, y, w, h, () -> {
            a.press();
            action.run();
        }));
    }

    private void drawField(Canvas c, String id, int x, int y, int w, int h, String label, EditBox box) {
        c.text(label, x, y - 13, Theme.MUTED);
        boolean focused = this.getFocused() == box;
        boolean hov = Ui.inside(mouseX, mouseY, x, y, w, h);
        if (focused) {
            Ui.rounded(c, x, y, w, h, 8, Theme.withAlpha(Theme.ACCENT, 0.55));
            Ui.rounded(c, x + 1, y + 1, w - 2, h - 2, 7, Theme.INPUT_FOCUS);
        } else {
            Ui.rounded(c, x, y, w, h, 8, hov ? Theme.blend(Theme.INPUT, Theme.INPUT_FOCUS, 0.55) : Theme.INPUT);
        }
        box.setX(x + 8);
        box.setY(y + (h - 8) / 2);
        box.setWidth(w - 16);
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
        if (labelField != null) draft.label = labelField.getValue();
        if (commandField != null) draft.command = commandField.getValue();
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

        c.text(this.title.getString(), panelX + 24, panelY + 18, Theme.TEXT);
        String subtitle = isNew ? tr("baritonegui.edit.subtitleNew", "绑定一个按键来执行 Baritone 命令") : tr("baritonegui.edit.subtitleEdit", "修改标签、按键组合或命令");
        c.text(subtitle, panelX + 24, panelY + 32, Theme.MUTED);

        int fx = panelX + 24;
        int fw = panelW - 48;
        drawField(c, "label", fx, panelY + 68, fw, 24, tr("baritonegui.edit.labelLabel", "标签 (名称):"), labelField);
        drawField(c, "cmd", fx, panelY + 126, fw, 24, tr("baritonegui.edit.cmdHint", "Baritone 命令 (不含前缀点, 例如: goto 100 64 100  或  mine diamond_ore):"), commandField);

        int modY = panelY + 166;
        int bw = 74;
        c.text(tr("baritonegui.edit.modLabel", "修饰键 (点击切换):"), fx, modY - 13, Theme.MUTED);
        button(c, "ctrl", fx, modY, bw, 22, "Ctrl", draft.ctrl ? Ui.Style.PRIMARY : Ui.Style.SECONDARY, true, () -> draft.ctrl = !draft.ctrl);
        button(c, "alt", fx + bw + 6, modY, bw, 22, "Alt", draft.alt ? Ui.Style.PRIMARY : Ui.Style.SECONDARY, true, () -> draft.alt = !draft.alt);
        button(c, "shift", fx + (bw + 6) * 2, modY, bw, 22, "Shift", draft.shift ? Ui.Style.PRIMARY : Ui.Style.SECONDARY, true, () -> draft.shift = !draft.shift);
        button(c, "enabled", fx + (bw + 6) * 3, modY, fw - (bw + 6) * 3, 22,
                draft.enabled ? tr("baritonegui.state.enabled", "启用") : tr("baritonegui.state.disabled", "禁用"),
                draft.enabled ? Ui.Style.SOFT : Ui.Style.DANGER, true, () -> draft.enabled = !draft.enabled);

        int ky = panelY + 216;
        String keyText = capturing ? tr("baritonegui.edit.capturing", "按下按键… (Esc 取消)")
                : tr("baritonegui.edit.key", "按键: ") + draft.keyComboText();
        double pulse = capturing ? 0.5 + 0.5 * Math.sin(now / 1.5e8) : 0;
        UiAnim ka = anim("key");
        boolean kh = Ui.inside(mx, my, fx, ky, fw - 112, 28);
        double khv = ka.update(kh || capturing, 16);
        Ui.button(c, fx, ky, fw - 112, 28, keyText, capturing ? Ui.Style.SOFT : Ui.Style.SECONDARY, khv, ka.pressPulse(), true);
        if (capturing) Ui.rounded(c, fx, ky, fw - 112, 28, 10, Theme.withAlpha(Theme.ACCENT, 0.28 + 0.22 * pulse));
        hot(fx, ky, fw - 112, 28, () -> {
            ka.press();
            startCapture();
        });
        button(c, "clear", fx + fw - 106, ky, 106, 28, tr("baritonegui.button.clearKey", "清除按键"), Ui.Style.SECONDARY, true, () -> draft.keyCode = -1);

        int by = panelY + panelH - 62;
        boolean conflict = computeConflict();
        String line;
        int color;
        if (conflict) {
            line = tr("baritonegui.edit.conflict", "冲突：已有相同按键组合的快捷键，请修改。");
            color = Theme.DANGER;
        } else if (!draft.isAssigned()) {
            line = tr("baritonegui.edit.notBound", "尚未绑定按键（点击上方按钮进行绑定）。");
            color = Theme.WARNING;
        } else {
            line = tr("baritonegui.edit.noConflict", "无冲突。");
            color = Theme.SUCCESS;
        }
        if (!statusMsg.isEmpty()) {
            line = statusMsg;
            color = statusColor;
        }
        c.text(Ui.ellipsize(c, line, fw), fx, by - 18, color);

        int bw2 = 108;
        button(c, "test", fx, by, bw2, 28, tr("baritonegui.button.test", "测试执行"), Ui.Style.SECONDARY, true, this::testCommand);
        button(c, "save", fx + (fw - bw2) / 2, by, bw2, 28, tr("baritonegui.button.save", "保存"), Ui.Style.PRIMARY, true, this::save);
        button(c, "cancel", fx + fw - bw2, by, bw2, 28, tr("baritonegui.button.cancel", "取消"), Ui.Style.GHOST, true, this::beginClose);

        c.pop();
        labelField.extractRenderState(g, mx, my, partial);
        commandField.extractRenderState(g, mx, my, partial);
    }

    private void hot(int x, int y, int w, int h, Runnable action) {
        hots.add(new Hot(x, y, w, h, action));
    }

    private void startCapture() {
        capturing = true;
        if (labelField != null) labelField.setFocused(false);
        if (commandField != null) commandField.setFocused(false);
        this.setFocused(null);
        statusMsg = "";
    }

    private boolean computeConflict() {
        if (!draft.isAssigned()) return false;
        String combo = draft.keyCode + "|" + draft.ctrl + "|" + draft.alt + "|" + draft.shift;
        for (Hotkey h : list) {
            if (h == target) continue;
            if (!h.isAssigned()) continue;
            String c = h.keyCode + "|" + h.ctrl + "|" + h.alt + "|" + h.shift;
            if (c.equals(combo)) return true;
        }
        return false;
    }

    private void testCommand() {
        if (draft.command == null || draft.command.trim().isEmpty()) {
            statusMsg = tr("baritonegui.edit.pleaseInput", "请先输入命令。");
            statusColor = Theme.WARNING;
            return;
        }
        if (!BaritoneBridge.isAvailable()) {
            statusMsg = tr("baritonegui.edit.baritoneMissing", "Baritone 未检测到，无法测试。");
            statusColor = Theme.DANGER;
            return;
        }
        boolean ok = BaritoneBridge.execute(draft.command);
        statusMsg = ok ? tr1("baritonegui.edit.testOk", "已执行: %s", draft.command) : tr1("baritonegui.edit.testFail", "执行失败: %s", draft.command);
        statusColor = ok ? Theme.SUCCESS : Theme.DANGER;
    }

    private void save() {
        if (computeConflict()) {
            statusMsg = tr("baritonegui.edit.saveConflict", "存在冲突，无法保存。");
            statusColor = Theme.DANGER;
            return;
        }
        target.label = draft.label;
        target.keyCode = draft.keyCode;
        target.ctrl = draft.ctrl;
        target.alt = draft.alt;
        target.shift = draft.shift;
        target.command = draft.command;
        target.enabled = draft.enabled;
        if (isNew) list.add(target);
        HotkeyConfig.save(list);
        HotkeyManager.setHotkeys(list);
        beginClose();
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
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        if (capturing) {
            if (keyCode == Keys.KEY_ESCAPE) {
                capturing = false;
                return true;
            }
            draft.keyCode = keyCode;
            capturing = false;
            statusMsg = "";
            return true;
        }
        if (keyCode == Keys.KEY_ESCAPE) {
            beginClose();
            return true;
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
