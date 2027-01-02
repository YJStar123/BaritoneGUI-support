package baritonegui;

import baritonegui.flight.Theme;
import baritonegui.flight.UiPrefs;
import baritonegui.ui.Canvas;
import baritonegui.ui.Ui;
import baritonegui.ui.UiAnim;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Add / edit a single hotkey with a modern, resolution-aware form layout. */
public class GuiEditScreen extends Screen {

    private final Screen parent;
    private final Hotkey target;
    private final List<Hotkey> list;
    private final boolean isNew;
    private final Hotkey draft = new Hotkey();

    private EditBox labelField;
    private EditBox commandField;
    private boolean capturing;
    private String statusMsg = "";
    private int statusColor = Theme.MUTED;
    private long openedAt = System.nanoTime();
    private long closingAt;
    private boolean closing;
    private long lastFrame;
    private float layoutZoom;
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
        layoutZoom = UiPrefs.zoomF();
        int lw = UiPrefs.logicalW(this.width);
        int lh = UiPrefs.logicalH(this.height);
        panelW = Math.min(Math.max(340, lw - 16), (int) Math.round(560 * UiPrefs.size()));
        panelH = Math.min(Math.max(300, lh - 16), (int) Math.round(384 * UiPrefs.size()));
        panelX = (lw - panelW) / 2;
        panelY = Math.max(4, (lh - panelH) / 2);
        int fieldX = panelX + 24;
        int fieldW = panelW - 48;
        int lblY = fieldLabelY();
        labelField = new EditBox(this.font, fieldX + 8, lblY + 8, fieldW - 16, 10, Component.literal("label"));
        labelField.setBordered(false);
        labelField.setTextColor(Theme.TEXT);
        labelField.setTextShadow(false);
        labelField.setMaxLength(64);
        labelField.setValue(draft.label == null ? "" : draft.label);
        this.addRenderableWidget(labelField);
        commandField = new EditBox(this.font, fieldX + 8, commandY() + 8, fieldW - 16, 10, Component.literal("command"));
        commandField.setBordered(false);
        commandField.setTextColor(Theme.TEXT);
        commandField.setTextShadow(false);
        commandField.setMaxLength(512);
        commandField.setValue(draft.command == null ? "" : draft.command);
        this.addRenderableWidget(commandField);
    }

    private int topY() {
        return panelY + Math.max(0, (panelH - 340) / 2);
    }

    private int fieldLabelY() {
        return topY() + 58;
    }

    private int commandY() {
        return topY() + 112;
    }

    private int modRowY() {
        return topY() + 168;
    }

    private int keyRowY() {
        return topY() + 216;
    }

    private int statusY() {
        return topY() + 252;
    }

    private int buttonsY() {
        return panelY + panelH - 42;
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

    private void drawField(Canvas c, int x, int y, int w, int h, String label, EditBox box) {
        c.text(label, x, y - 12, Theme.MUTED);
        boolean focused = this.getFocused() == box;
        boolean hov = Ui.inside(mouseX, mouseY, x, y, w, h);
        if (focused) {
            Ui.rounded(c, x, y, w, h, 8, Theme.withAlpha(Theme.ACCENT, 0.55));
            Ui.rounded(c, x + 1, y + 1, w - 2, h - 2, 7, Theme.INPUT_FOCUS);
        } else {
            Ui.rounded(c, x, y, w, h, 8, hov ? Theme.blend(Theme.INPUT, Theme.INPUT_FOCUS, 0.55) : Theme.INPUT);
        }
        if (box != null) {
            box.setX(x + 8);
            box.setY(y + (h - 8) / 2);
            box.setWidth(w - 16);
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
        if (labelField != null) draft.label = labelField.getValue();
        if (commandField != null) draft.command = commandField.getValue();
        boolean advance = lastFrame == 0 || now - lastFrame > 700_000L;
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

        c.text(this.title.getString(), panelX + 24, panelY + 14, Theme.TEXT);
        String subtitle = isNew ? tr("baritonegui.edit.subtitleNew", "绑定一个按键来执行 Baritone 命令") : tr("baritonegui.edit.subtitleEdit", "修改标签、按键组合或命令");
        c.text(Ui.ellipsize(c, subtitle, panelW - 48), panelX + 24, panelY + 28, Theme.MUTED);

        int fx = panelX + 24;
        int fw = panelW - 48;
        drawField(c, fx, fieldLabelY(), fw, 24, tr("baritonegui.edit.labelLabel", "标签 (名称):"), labelField);
        drawField(c, fx, commandY(), fw, 24, Ui.ellipsize(c, tr("baritonegui.edit.cmdHint", "Baritone 命令 (不含前缀点, 例如: goto 100 64 100  或  mine diamond_ore):"), fw), commandField);

        int modY = modRowY();
        int modLabelW = Math.min(112, c.textWidth(tr("baritonegui.edit.modLabel", "修饰键 (点击切换):")) + 8);
        c.text(tr("baritonegui.edit.modLabel", "修饰键 (点击切换):"), fx, modY + 7, Theme.MUTED);
        int bx = fx + modLabelW;
        int bw = Math.max(44, Math.min(66, (fw - modLabelW - 18) / 4 - 6));
        button(c, "ctrl", bx, modY, bw, 22, "Ctrl", draft.ctrl ? Ui.Style.PRIMARY : Ui.Style.SECONDARY, true, () -> draft.ctrl = !draft.ctrl);
        button(c, "alt", bx + bw + 6, modY, bw, 22, "Alt", draft.alt ? Ui.Style.PRIMARY : Ui.Style.SECONDARY, true, () -> draft.alt = !draft.alt);
        button(c, "shift", bx + (bw + 6) * 2, modY, bw, 22, "Shift", draft.shift ? Ui.Style.PRIMARY : Ui.Style.SECONDARY, true, () -> draft.shift = !draft.shift);
        int ex = bx + (bw + 6) * 3;
        button(c, "enabled", ex, modY, Math.max(44, fx + fw - ex), 22,
                draft.enabled ? tr("baritonegui.state.enabled", "启用") : tr("baritonegui.state.disabled", "禁用"),
                draft.enabled ? Ui.Style.SOFT : Ui.Style.DANGER, true, () -> draft.enabled = !draft.enabled);

        int ky = keyRowY();
        int clearW = 92;
        int keyW = fw - clearW - 6;
        String keyText = capturing ? tr("baritonegui.edit.capturing", "按下按键… (Esc 取消)")
                : tr("baritonegui.edit.key", "按键: ") + draft.keyComboText();
        double pulse = capturing ? 0.5 + 0.5 * Math.sin(now / 1.5e8) : 0;
        UiAnim ka = anim("key");
        boolean kh = Ui.inside(mouseX, mouseY, fx, ky, keyW, 28);
        double khv = ka.update(kh || capturing, 16);
        Ui.button(c, fx, ky, keyW, 28, keyText, capturing ? Ui.Style.SOFT : Ui.Style.SECONDARY, khv, ka.pressPulse(), true);
        if (capturing) Ui.rounded(c, fx, ky, keyW, 28, 10, Theme.withAlpha(Theme.ACCENT, 0.28 + 0.22 * pulse));
        hot(fx, ky, keyW, 28, () -> {
            ka.press();
            startCapture();
        });
        button(c, "clear", fx + keyW + 6, ky, clearW, 28, tr("baritonegui.button.clearKey", "清除按键"), Ui.Style.SECONDARY, true, () -> {
            draft.keyCode = -1;
            draft.ctrl = false;
            draft.alt = false;
            draft.shift = false;
            statusMsg = "";
        });

        int by = buttonsY();
        boolean conflict = computeConflict();
        String line;
        int color;
        if (conflict) {
            line = tr("baritonegui.edit.conflict", "冲突：已有相同按键组合的快捷键，请修改。");
            color = Theme.DANGER;
        } else if (!draft.enabled) {
            line = tr("baritonegui.edit.disabledHint", "该快捷键当前为禁用状态，不会参与冲突检测。");
            color = Theme.WARNING;
        } else if (!HotkeyRules.isAssigned(draft)) {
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
        c.text(Ui.ellipsize(c, line, fw), fx, statusY(), color);

        int bw2 = 104;
        button(c, "test", fx, by, bw2, 28, tr("baritonegui.button.test", "测试执行"), Ui.Style.SECONDARY, true, this::testCommand);
        button(c, "save", fx + (fw - bw2) / 2, by, bw2, 28, tr("baritonegui.button.save", "保存"), Ui.Style.PRIMARY, true, this::save);
        button(c, "cancel", fx + fw - bw2, by, bw2, 28, tr("baritonegui.button.cancel", "取消"), Ui.Style.GHOST, true, this::beginClose);

        // Widgets are rendered inside the panel transform so their text slides with the frame.
        if (labelField != null) labelField.extractRenderState(g, mouseX, mouseY, partial);
        if (commandField != null) commandField.extractRenderState(g, mouseX, mouseY, partial);

        c.pop();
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
        return HotkeyRules.conflicts(list, draft);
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
        draft.label = labelField == null ? draft.label : labelField.getValue();
        draft.command = commandField == null ? draft.command : commandField.getValue();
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
        if (isNew && !list.contains(target)) list.add(target);
        HotkeyConfig.save(list);
        HotkeyManager.setHotkeys(list);
        beginClose();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (closing) return true;
        if (event.button() == Keys.MOUSE_BUTTON_LEFT) {
            int lmx = UiPrefs.toLogical(event.x());
            int lmy = UiPrefs.toLogical(event.y());
            for (int i = hots.size() - 1; i >= 0; i--) {
                Hot hot = hots.get(i);
                if (Ui.inside(lmx, lmy, hot.x, hot.y, hot.w, hot.h)) {
                    hot.action.run();
                    return true;
                }
            }
            if (capturing) {
                capturing = false;
            }
        }
        MouseButtonEvent scaled = Math.abs(UiPrefs.zoomF() - 1f) > 0.001f
                ? new MouseButtonEvent(event.x() / UiPrefs.zoom(), event.y() / UiPrefs.zoom(), new MouseButtonInfo(event.button(), event.modifiers()))
                : event;
        return super.mouseClicked(scaled, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        if (capturing) {
            if (keyCode == Keys.KEY_ESCAPE) {
                capturing = false;
                return true;
            }
            // Pressing a modifier records it as part of the combination instead of
            // binding the modifier key itself (which made combos and conflict checks wrong).
            if (keyCode == Keys.KEY_LEFT_CONTROL || keyCode == Keys.KEY_RIGHT_CONTROL) {
                draft.ctrl = !draft.ctrl;
                statusMsg = "";
                return true;
            }
            if (keyCode == Keys.KEY_LEFT_ALT || keyCode == Keys.KEY_RIGHT_ALT) {
                draft.alt = !draft.alt;
                statusMsg = "";
                return true;
            }
            if (keyCode == Keys.KEY_LEFT_SHIFT || keyCode == Keys.KEY_RIGHT_SHIFT) {
                draft.shift = !draft.shift;
                statusMsg = "";
                return true;
            }
            if (HotkeyRules.isModifierKey(keyCode)) {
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
