package baritonegui;

import baritonegui.BaritoneActions.Action;
import baritonegui.BaritoneActions.Category;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Main operations panel: a modern sidebar + card list with smooth scrolling,
 * animated hover / press feedback, live toggle switches and rich autocomplete.
 */
public class GuiActionPanel extends Screen {

    private static final long OPEN_MS = 240_000_000L;
    private static final long CLOSE_MS = 170_000_000L;

    private final Screen parent;
    private Category[] cats;
    private int selected;
    private boolean closing;
    private long openedAt;
    private long closingAt;
    private long lastFrameNanos;
    private double scroll;
    private double scrollTarget;
    private double maxScroll;
    private double tabIndicatorY = -1;

    private int panelX, panelY, panelW, panelH, sideW, mainX, mainW, contentTop, contentBottom;
    private final List<Row> rows = new ArrayList<>();
    private final List<EditBox> fieldWidgets = new ArrayList<>();
    private final Map<EditBox, String> fieldKind = new HashMap<>();
    private final Map<String, UiAnim> hoverAnims = new HashMap<>();

    // Autocomplete
    private EditBox sugField;
    private List<String> sugCands = new ArrayList<>();
    private int sugSel;
    private boolean sugOpen = true;
    private String lastSugText = "\u0000";
    private final List<int[]> sugRects = new ArrayList<>();
    private static final Map<String, List<String>> FULL = new HashMap<>();

    private static final class Row {
        final Action action;
        final int index;
        final int baseY;
        final int h;
        final boolean hasParams;
        final boolean isToggle;
        final String settingName;
        final EditBox[] fields;
        final int[] fieldX;
        final int fieldW;
        final int btnX;
        final int btnY;
        final int btnW;
        final int btnH;
        final int starX;
        final int starY;
        final UiAnim hover = new UiAnim();
        final UiAnim btn = new UiAnim();
        final UiAnim star = new UiAnim();
        final UiAnim toggle = new UiAnim();

        Row(Action action, int index, int baseY, int h, boolean hasParams, boolean isToggle, String settingName,
            EditBox[] fields, int[] fieldX, int fieldW, int btnX, int btnY, int btnW, int btnH, int starX, int starY) {
            this.action = action;
            this.index = index;
            this.baseY = baseY;
            this.h = h;
            this.hasParams = hasParams;
            this.isToggle = isToggle;
            this.settingName = settingName;
            this.fields = fields;
            this.fieldX = fieldX;
            this.fieldW = fieldW;
            this.btnX = btnX;
            this.btnY = btnY;
            this.btnW = btnW;
            this.btnH = btnH;
            this.starX = starX;
            this.starY = starY;
        }
    }

    public GuiActionPanel(Screen parent) {
        this(parent, 0);
    }

    public GuiActionPanel(Screen parent, int selected) {
        super(Lang.tx("baritonegui.screen.panel", "BaritoneGUI - 操作面板"));
        this.parent = parent;
        this.selected = Math.max(0, selected);
        this.openedAt = System.nanoTime();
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
        return hoverAnims.computeIfAbsent(key, k -> new UiAnim());
    }

    @Override
    protected void init() {
        cats = BaritoneActions.allCategories();
        if (selected >= cats.length) selected = cats.length - 1;
        openedAt = System.nanoTime();
        panelW = Math.min(Math.max(320, this.width - 24), 860);
        panelH = Math.min(Math.max(220, this.height - 24), 540);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
        sideW = 182;
        mainX = panelX + sideW + 20;
        mainW = panelW - sideW - 40;
        contentTop = panelY + 72;
        contentBottom = panelY + panelH - 46;
        scroll = 0;
        scrollTarget = 0;
        rebuildRows();
    }

    private void rebuildRows() {
        for (EditBox box : fieldWidgets) {
            this.removeWidget(box);
        }
        fieldWidgets.clear();
        fieldKind.clear();
        rows.clear();
        hoverAnims.clear();
        scroll = 0;
        scrollTarget = 0;

        Category cat = cats[selected];
        List<Action> list = new ArrayList<>(Arrays.asList(cat.actions));
        list.sort((a, b) -> Boolean.compare(Favorites.isFav(b.id), Favorites.isFav(a.id)));
        int y = 0;
        int index = 0;
        for (Action a : list) {
            boolean isToggle = a.command.startsWith("set toggle ") && a.command.indexOf('%') < 0;
            boolean hasParams = a.params != null && a.params.length > 0;
            int rowH = hasParams ? 70 : 50;
            String settingName = isToggle ? a.command.substring("set toggle ".length()) : null;

            int btnW = 64;
            int btnH = 24;
            int btnX = mainX + mainW - btnW - 12;
            int btnY = hasParams ? y + 36 : y + 13;
            int starX = btnX - 28;
            int starY = hasParams ? y + 34 : y + 12;
            int fieldW = 80;
            EditBox[] fields = new EditBox[0];
            int[] fxs = new int[0];
            if (hasParams) {
                int avail = mainW - 24 - 96;
                fieldW = Math.max(42, Math.min(150, (avail - (a.params.length - 1) * 8) / a.params.length));
                fields = new EditBox[a.params.length];
                fxs = new int[a.params.length];
                for (int p = 0; p < a.params.length; p++) {
                    int fx = mainX + 14 + p * (fieldW + 8);
                    fxs[p] = fx;
                    EditBox box = new EditBox(this.font, fx + 7, y + 41, fieldW - 14, 16,
                            Component.literal(a.params[p].label));
                    box.setBordered(false);
                    box.setTextColor(Theme.TEXT);
                    box.setTextShadow(false);
                    box.setMaxLength(64);
                    final String placeholder = tr("baritonegui.ph." + a.params[p].placeholder, a.params[p].placeholder);
                    box.setSuggestion(placeholder);
                    box.setResponder(v -> box.setSuggestion(v.isEmpty() ? placeholder : null));
                    this.addRenderableWidget(box);
                    fieldWidgets.add(box);
                    fields[p] = box;
                    if (a.params[p].kind != null) fieldKind.put(box, a.params[p].kind);
                }
            }
            rows.add(new Row(a, index, y, rowH, hasParams, isToggle, settingName, fields, fxs, fieldW,
                    btnX, btnY, btnW, btnH, starX, starY));
            y += rowH + 8;
            index++;
        }
        int total = Math.max(0, y - 8);
        maxScroll = Math.max(0, total - (contentBottom - contentTop));
        if (scrollTarget > maxScroll) scrollTarget = maxScroll;
    }

    // ---- Rendering -----------------------------------------------------------

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
        // Intentionally transparent: the game stays visible behind the panel.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        long now = System.nanoTime();
        if (closing) {
            if (now - closingAt >= CLOSE_MS) {
                BaritoneGuiCompat.openScreen(this.minecraft, parent);
                return;
            }
        }
        double dt = lastFrameNanos == 0 ? 0.016 : Math.min(0.06, (now - lastFrameNanos) / 1e9);
        lastFrameNanos = now;
        double open = closing ? 1 - Theme.easeInCubic((now - closingAt) / (double) CLOSE_MS)
                : Theme.easeOutQuint((now - openedAt) / (double) OPEN_MS);
        Canvas c = new UiCanvas(this.minecraft, g);
        c.fill(0, 0, c.width(), c.height(), Theme.withAlpha(0xFF07090E, 0.58 * open));

        // Smooth scrolling.
        scroll += (scrollTarget - scroll) * (1 - Math.exp(-dt * 18));
        if (Math.abs(scrollTarget - scroll) < 0.2) scroll = scrollTarget;
        scroll = Math.max(0, Math.min(maxScroll, scroll));

        int ox = (int) Math.round((1 - open) * 16);
        int oy = (int) Math.round((1 - open) * 10);
        c.push();
        c.translate(ox, oy);

        Ui.panel(c, panelX, panelY, panelW, panelH, 16);
        // Sidebar inset
        Ui.rounded(c, panelX + 1, panelY + 1, sideW, panelH - 2, 15, 0xB80D1017);
        c.fill(panelX + sideW + 1, panelY + 14, panelX + sideW + 2, panelY + panelH - 14, Theme.BORDER_SOFT);

        // Brand header
        Ui.roundedGradient(c, panelX + 16, panelY + 16, 30, 30, 9, Theme.ACCENT_HOVER, Theme.ACCENT_2);
        c.text("B", panelX + 16 + 15 - c.textWidth("B") / 2, panelY + 16 + 11, Theme.ON_ACCENT, false);
        c.text("Baritone GUI", panelX + 54, panelY + 16, Theme.TEXT);
        c.text(tr("baritonegui.ui.subtitle", "Control Deck"), panelX + 54, panelY + 29, Theme.MUTED);

        // Category tabs
        int tabX = panelX + 10;
        int tabW = sideW - 20;
        int tabH = 32;
        int tabY = panelY + 62;
        int tabStep = 36;
        int indicatorTarget = -1;
        for (int i = 0; i < cats.length; i++) {
            int ty = tabY + i * tabStep;
            if (ty + tabH > panelY + panelH - 46) break;
            boolean sel = i == selected;
            boolean hov = Ui.inside(mx, my, tabX, ty, tabW, tabH);
            double hv = anim("tab" + i).update(hov && !sel, 16);
            if (sel) indicatorTarget = ty;
            if (sel) {
                Ui.rounded(c, tabX, ty, tabW, tabH, 9, Theme.CARD_ACTIVE);
            } else if (hv > 0.01) {
                Ui.rounded(c, tabX, ty, tabW, tabH, 9, Theme.withAlpha(Theme.CARD_HOVER, 0.55 * hv));
            }
            int accent = Theme.CATEGORY_ICONS[i % Theme.CATEGORY_ICONS.length];
            Ui.rounded(c, tabX + 10, ty + 12, 8, 8, 4, sel ? accent : Theme.blend(accent, Theme.MUTED, 0.45 - 0.2 * hv));
            String label = Ui.ellipsize(c, tr(cats[i].key, cats[i].name), tabW - 42);
            c.text(label, tabX + 26, ty + 12, sel ? Theme.TEXT : Theme.blend(Theme.TEXT_DIM, Theme.TEXT, hv));
            if (sel) {
                c.text(String.valueOf(cats[i].actions.length), tabX + tabW - 10 - c.textWidth(String.valueOf(cats[i].actions.length)),
                        ty + 12, Theme.MUTED);
            }
        }
        if (indicatorTarget >= 0) {
            if (tabIndicatorY < 0) tabIndicatorY = indicatorTarget;
            tabIndicatorY += (indicatorTarget - tabIndicatorY) * (1 - Math.exp(-dt * 20));
            int iy = (int) Math.round(tabIndicatorY);
            Ui.rounded(c, panelX + 3, iy + 6, 3, tabH - 12, 2, Theme.ACCENT);
        }

        // Sidebar footer buttons
        int sbW = (sideW - 26) / 2;
        int sbY = panelY + panelH - 34;
        int hotkeyX = panelX + 10;
        int settingsX = panelX + 16 + sbW;
        drawButton(c, "hotkeys", hotkeyX, sbY, sbW, 22, tr("baritonegui.button.hotkeysShort", "快捷键"),
                Ui.Style.GHOST, mx, my, true);
        drawButton(c, "modsettings", settingsX, sbY, sbW, 22, tr("baritonegui.button.guiSettingsShort", "设置"),
                Ui.Style.GHOST, mx, my, true);

        // Main header
        Category cat = cats[selected];
        c.text(tr(cat.key, cat.name), mainX, panelY + 22, Theme.TEXT);
        String countLabel = tr1("baritonegui.ui.actionCount", "%s 项", cat.actions.length);
        int titleW = c.textWidth(tr(cat.key, cat.name));
        Ui.rounded(c, mainX + titleW + 10, panelY + 20, Ui.chipWidth(c, countLabel), 16, 8, Theme.withAlpha(Theme.ACCENT, 0.14));
        c.text(countLabel, mainX + titleW + 16, panelY + 24, Theme.ACCENT);

        boolean linked = BaritoneBridge.isAvailable();
        String status = linked ? tr("baritonegui.status.connected", "Baritone 已连接") : tr("baritonegui.status.disconnected", "Baritone 未连接");
        int stW = Ui.chipWidth(c, status) + 10;
        int stX = mainX + mainW - stW;
        Ui.rounded(c, stX, panelY + 19, stW, 18, 9, linked ? Theme.withAlpha(Theme.SUCCESS, 0.12) : Theme.withAlpha(Theme.DANGER, 0.12));
        Ui.rounded(c, stX + 8, panelY + 26, 5, 5, 3, linked ? Theme.SUCCESS : Theme.DANGER);
        c.text(status, stX + 17, panelY + 24, linked ? Theme.SUCCESS : Theme.DANGER);

        // Content list
        int listW = mainW;
        c.enableScissor(mainX - 4, contentTop - 4, mainX + listW + 12, contentBottom + 2);
        int hoveredRow = -1;
        for (Row r : rows) {
            int cardY = contentTop + r.baseY - (int) Math.round(scroll);
            if (cardY + r.h < contentTop - 4 || cardY > contentBottom + 4) continue;
            boolean hov = Ui.inside(mx, my, mainX, Math.max(cardY, contentTop), listW, r.h);
            if (hov) hoveredRow = r.index;
            double hv = r.hover.update(hov, 14);
            int accent = Theme.CATEGORY_ICONS[selected % Theme.CATEGORY_ICONS.length];
            Ui.card(c, mainX, cardY, listW, r.h, hv, false, accent);

            String name = Ui.ellipsize(c, tr(r.action.key, r.action.display), listW - 126);
            c.text(name, mainX + 16, cardY + 9, Theme.blend(Theme.TEXT, 0xFFFFFFFF, hv * 0.6));
            String cmdPreview = Ui.ellipsize(c, r.action.command, listW - 126);
            c.text(cmdPreview, mainX + 16, cardY + 21, Theme.FAINT);

            // Favorite star
            boolean fav = Favorites.isFav(r.action.id);
            double sv = r.star.update(fav, 12);
            boolean starHov = Ui.inside(mx, my, r.starX, cardY + (r.starY - r.baseY), 22, 22);
            int starColor = Theme.blend(Theme.FAINT, Theme.FAVORITE, Math.max(sv, starHov ? 0.45 : 0));
            if (starHov) Ui.rounded(c, r.starX, cardY + (r.starY - r.baseY), 22, 22, 7, Theme.withAlpha(0xFFFFFFFF, 0.06));
            c.text(fav ? "★" : "☆", r.starX + 11 - c.textWidth(fav ? "★" : "☆") / 2, cardY + (r.starY - r.baseY) + 7, starColor);

            int by = cardY + (r.btnY - r.baseY);
            boolean btnHov = Ui.inside(mx, my, r.btnX, by, r.btnW, r.btnH) || (r.isToggle && Ui.inside(mx, my, r.btnX, by, r.btnW + 44, r.btnH));
            double bh = r.btn.update(btnHov, 18);
            if (r.isToggle) {
                boolean on = Boolean.TRUE.equals(BaritoneBridge.getSetting(r.settingName));
                double tv = r.toggle.update(on, 14);
                Ui.toggle(c, r.btnX, by, r.btnW, r.btnH, on, tv, bh);
            } else {
                double pulse = r.btn.pressPulse();
                Ui.button(c, r.btnX, by, r.btnW, r.btnH, tr("baritonegui.button.execute", "执行"),
                        Ui.Style.PRIMARY, bh, pulse, true);
            }

            // Inputs
            if (r.hasParams) {
                for (int p = 0; p < r.fields.length; p++) {
                    EditBox box = r.fields[p];
                    int fx = r.fieldX[p];
                    int fy = cardY + 36;
                    boolean focused = this.getFocused() == box;
                    boolean fhov = Ui.inside(mx, my, fx, fy, r.fieldW, 22);
                    int bg = focused ? Theme.INPUT_FOCUS : Theme.INPUT;
                    if (fhov && !focused) bg = Theme.blend(Theme.INPUT, Theme.INPUT_FOCUS, 0.6);
                    Ui.rounded(c, fx, fy, r.fieldW, 22, 7, bg);
                    if (focused) {
                        Ui.rounded(c, fx, fy, r.fieldW, 22, 7, Theme.withAlpha(Theme.ACCENT, 0.55));
                        Ui.rounded(c, fx + 1, fy + 1, r.fieldW - 2, 20, 6, bg);
                    }
                    box.setX(fx + 7);
                    box.setY(fy + 3);
                    box.setWidth(r.fieldW - 14);
                    box.setVisible(true);
                }
            }
        }
        // Input widgets rendered inside the scissor so they clip with the list.
        for (Row r : rows) {
            if (r.hasParams) {
                for (EditBox box : r.fields) box.extractRenderState(g, mx, my, partial);
            }
        }
        c.disableScissor();

        // Scrollbar
        Ui.scrollbar(c, mainX + listW + 6, contentTop, contentBottom - contentTop,
                Math.max(1, contentBottom - contentTop), Math.max(1, contentBottom - contentTop + (int) maxScroll),
                (int) Math.round(scroll));

        if (rows.isEmpty()) {
            Ui.textCentered(c, tr("baritonegui.ui.empty", "此处暂无可用动作"), mainX + listW / 2, contentTop + 60, Theme.MUTED);
        }

        // Footer
        String msg = ChatCapture.currentOverlay();
        int msgY = panelY + panelH - 31;
        if (msg != null && !msg.isEmpty()) {
            String clean = msg.replaceAll("§.", "");
            c.text(Ui.ellipsize(c, clean, mainW - 130), mainX, msgY + 4, Theme.TEXT_DIM);
        } else if (!linked) {
            c.text(Ui.ellipsize(c, tr("baritonegui.ui.footerNoBaritone", "未检测到 Baritone，动作仍可浏览但不会执行"), mainW - 130),
                    mainX, msgY + 4, Theme.WARNING);
        } else {
            c.text(tr("baritonegui.ui.footerHint", "滚轮浏览 · 点击卡片右侧执行 · ★ 收藏"), mainX, msgY + 4, Theme.MUTED);
        }
        drawButton(c, "refresh", mainX + listW - 96, msgY, 96, 24, tr("baritonegui.button.refreshShort", "读取设置"),
                Ui.Style.SECONDARY, mx, my, true);

        // Close button top-right
        boolean closeHov = Ui.inside(mx, my, panelX + panelW - 34, panelY + 14, 22, 22);
        double ch = anim("close").update(closeHov, 18);
        Ui.rounded(c, panelX + panelW - 34, panelY + 14, 22, 22, 7, Theme.withAlpha(0xFFFFFFFF, 0.06 + 0.08 * ch));
        c.text("×", panelX + panelW - 34 + 11 - c.textWidth("×") / 2, panelY + 15, Theme.blend(Theme.MUTED, Theme.TEXT, ch));

        c.pop();

        // Autocomplete popup (above everything except the toast)
        updateAutocomplete(g, mx, my);
        drawPopup(c);

        String overlay = ChatCapture.currentOverlay();
        if (overlay != null) OverlayRenderer.draw(c, overlay);
    }

    private void drawButton(Canvas c, String key, int x, int y, int w, int h, String label, Ui.Style style, int mx, int my, boolean enabled) {
        UiAnim a = anim("btn:" + key);
        boolean hov = enabled && Ui.inside(mx, my, x, y, w, h);
        double hv = a.update(hov, 16);
        Ui.button(c, x, y, w, h, label, style, hv, a.pressPulse(), enabled);
    }

    // ---- Autocomplete --------------------------------------------------------

    private void updateAutocomplete(GuiGraphicsExtractor g, int mx, int my) {
        Object focused = this.getFocused();
        String kind = focused instanceof EditBox ? fieldKind.get((EditBox) focused) : null;
        if (kind == null) {
            sugField = null;
            sugCands = new ArrayList<>();
            return;
        }
        sugField = (EditBox) focused;
        boolean fieldVisible = sugField.isVisible() && isFieldOnScreen(sugField);
        if (!fieldVisible) {
            sugCands = new ArrayList<>();
            return;
        }
        String txt = sugField.getValue();
        if (!txt.equals(lastSugText)) {
            sugOpen = true;
            lastSugText = txt;
            sugSel = 0;
        }
        List<String> cands = new ArrayList<>();
        if (sugOpen) {
            String lt = txt.toLowerCase(Locale.ROOT);
            for (String s : full(kind)) {
                if (lt.isEmpty() || s.toLowerCase(Locale.ROOT).contains(lt)) {
                    cands.add(s);
                    if (cands.size() >= 10) break;
                }
            }
        }
        sugCands = cands;
        if (sugSel >= sugCands.size()) sugSel = 0;
    }

    private boolean isFieldOnScreen(EditBox box) {
        return box.getY() >= contentTop - 2 && box.getY() + 18 <= contentBottom + 2;
    }

    private void drawPopup(Canvas c) {
        sugRects.clear();
        if (sugField == null || sugCands.isEmpty()) return;
        int itemH = 16;
        int x = sugField.getX() - 4;
        int w = Math.max(sugField.getWidth() + 8, 130);
        for (String s : sugCands) w = Math.max(w, c.textWidth(s) + 18);
        if (x + w > c.width() - 6) w = c.width() - 6 - x;
        int totalH = sugCands.size() * itemH + 8;
        int y = sugField.getY() + 18 + 2;
        if (y + totalH > contentBottom) y = Math.max(4, sugField.getY() - totalH - 4);
        Ui.shadow(c, x, y, w, totalH, 8);
        Ui.rounded(c, x, y, w, totalH, 8, Theme.withAlpha(0xFF8FA3C8, 0.32));
        Ui.rounded(c, x + 1, y + 1, w - 2, totalH - 2, 7, 0xFA151923);
        for (int i = 0; i < sugCands.size(); i++) {
            int iy = y + 4 + i * itemH;
            if (i == sugSel) Ui.rounded(c, x + 3, iy, w - 6, itemH, 5, Theme.withAlpha(Theme.ACCENT, 0.22));
            c.text(Ui.ellipsize(c, sugCands.get(i), w - 16), x + 9, iy + 4, i == sugSel ? Theme.TEXT : Theme.TEXT_DIM);
            sugRects.add(new int[]{x + 3, iy, w - 6, itemH});
        }
    }

    private void acceptSuggestion(int i) {
        if (sugField == null || i < 0 || i >= sugCands.size()) return;
        sugField.setValue(sugCands.get(i));
        sugSel = 0;
    }

    private static List<String> full(String kind) {
        return FULL.computeIfAbsent(kind, GuiActionPanel::compute);
    }

    private static String profileName(com.mojang.authlib.GameProfile p) {
        if (p == null) return "";
        try {
            try {
                return (String) p.getClass().getMethod("name").invoke(p);
            } catch (NoSuchMethodException ex) {
                return (String) p.getClass().getMethod("getName").invoke(p);
            }
        } catch (Exception ex) {
            return p.toString();
        }
    }

    private static List<String> compute(String kind) {
        switch (kind) {
            case "player": {
                List<String> r = new ArrayList<>();
                Minecraft mc = Minecraft.getInstance();
                if (mc.getConnection() != null) {
                    for (var info : mc.getConnection().getListedOnlinePlayers()) {
                        r.add(profileName(info.getProfile()));
                    }
                }
                return r;
            }
            case "block": {
                List<String> r = new ArrayList<>();
                for (Identifier id : BuiltInRegistries.BLOCK.keySet()) r.add(id.toString());
                return r;
            }
            case "setting":
                return baritoneSettings();
            case "axis":
                return Arrays.asList("x", "y", "z", "xy", "xz", "yz");
            case "selmode":
                return Arrays.asList("pos1", "pos2", "chunk", "clear");
            case "tag":
                return Arrays.asList("user", "home", "death", "nether", "end", "overworld", "spawn");
            case "value":
                return Arrays.asList("true", "false");
            case "schematic":
                return schematicFiles();
            default:
                return new ArrayList<>();
        }
    }

    private static List<String> schematicFiles() {
        List<String> r = new ArrayList<>();
        File dir = new File(Minecraft.getInstance().gameDirectory, "schematics");
        if (dir.isDirectory()) {
            File[] files = dir.listFiles();
            if (files != null) {
                for (File f : files) {
                    String n = f.getName();
                    if (n.endsWith(".schematic") || n.endsWith(".schem") || n.endsWith(".nbt")) {
                        r.add(n.substring(0, n.lastIndexOf('.')));
                    }
                }
            }
        }
        return r;
    }

    private static List<String> baritoneSettings() {
        Object container = BaritoneActions.settingsContainer();
        if (container != null) {
            try {
                Field f = container.getClass().getField("byLowerName");
                f.setAccessible(true);
                Map<?, ?> m = (Map<?, ?>) f.get(container);
                List<String> r = new ArrayList<>();
                for (Object k : m.keySet()) r.add(k.toString());
                return r;
            } catch (Exception ignored) {
            }
            try {
                Field f = container.getClass().getField("allSettings");
                f.setAccessible(true);
                List<?> l = (List<?>) f.get(container);
                List<String> r = new ArrayList<>();
                for (Object s : l) {
                    try {
                        r.add((String) s.getClass().getMethod("getName").invoke(s));
                    } catch (Exception ignored) {
                    }
                }
                if (!r.isEmpty()) return r;
            } catch (Exception ignored) {
            }
        }
        List<String> fb = new ArrayList<>();
        for (Category c : BaritoneActions.allCategories()) {
            for (Action a : c.actions) {
                if (a.command.startsWith("set toggle ")) fb.add(a.command.substring("set toggle ".length()));
            }
        }
        return fb;
    }

    // ---- Interaction ---------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        if (closing) return true;
        if (event.button() != Keys.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }
        if (sugField != null && sugOpen && !sugCands.isEmpty()) {
            for (int i = 0; i < sugRects.size(); i++) {
                int[] r = sugRects.get(i);
                if (Ui.inside(mx, my, r[0], r[1], r[2], r[3])) {
                    acceptSuggestion(i);
                    return true;
                }
            }
        }
        // Category tabs
        int tabX = panelX + 10;
        int tabW = sideW - 20;
        int tabH = 32;
        int tabY = panelY + 62;
        for (int i = 0; i < cats.length; i++) {
            int ty = tabY + i * 36;
            if (ty + tabH > panelY + panelH - 46) break;
            if (Ui.inside(mx, my, tabX, ty, tabW, tabH)) {
                if (i != selected) {
                    selected = i;
                    if (this.getFocused() != null) this.getFocused().setFocused(false);
                    this.setFocused(null);
                    rebuildRows();
                }
                anim("tab" + i).press();
                return true;
            }
        }
        int sbW = (sideW - 26) / 2;
        int sbY = panelY + panelH - 34;
        if (Ui.inside(mx, my, panelX + 10, sbY, sbW, 22)) {
            anim("btn:hotkeys").press();
            BaritoneGuiCompat.openScreen(this.minecraft, new GuiListScreen(this));
            return true;
        }
        if (Ui.inside(mx, my, panelX + 16 + sbW, sbY, sbW, 22)) {
            anim("btn:modsettings").press();
            BaritoneGuiCompat.openScreen(this.minecraft, new GuiSettingsScreen(this));
            return true;
        }
        if (Ui.inside(mx, my, panelX + panelW - 34, panelY + 14, 22, 22)) {
            anim("close").press();
            beginClose();
            return true;
        }
        int footerY = panelY + panelH - 31;
        int refreshX = mainX + mainW - 96;
        if (Ui.inside(mx, my, refreshX, footerY, 96, 24)) {
            anim("btn:refresh").press();
            BaritoneActions.refresh();
            ChatCapture.showOverlay(tr("baritonegui.msg.readSettings", "§a[BaritoneGUI] 已读取 Baritone 当前设置"), 3000);
            return true;
        }
        // Rows
        for (Row r : rows) {
            int cardY = contentTop + r.baseY - (int) Math.round(scroll);
            if (cardY + r.h < contentTop - 4 || cardY > contentBottom + 4) continue;
            int by = cardY + (r.btnY - r.baseY);
            if (Ui.inside(mx, my, r.btnX, by, r.btnW, r.btnH)) {
                r.btn.press();
                if (r.isToggle) runToggle(r);
                else {
                    r.btn.press();
                    execute(r.action, r.fields);
                    if (BaritoneGuiMod.CONFIG.exitAfterExecute) beginClose();
                }
                return true;
            }
            if (Ui.inside(mx, my, r.starX, cardY + (r.starY - r.baseY), 22, 22)) {
                r.star.press();
                Favorites.toggle(r.action.id);
                // Rebuild keeps favorites pinned to the top.
                int keep = selected;
                selected = keep;
                rebuildRows();
                return true;
            }
        }
        boolean handled = super.mouseClicked(event, doubleClick);
        if (!handled) {
            // Clicking empty space should drop focus from any input.
            if (this.getFocused() != null) this.getFocused().setFocused(false);
            this.setFocused(null);
        }
        return handled || insidePanel(mx, my);
    }

    private boolean insidePanel(double mx, double my) {
        return Ui.inside(mx, my, panelX, panelY, panelW, panelH);
    }

    private void runToggle(Row r) {
        if (!BaritoneBridge.isAvailable()) {
            ChatCapture.showOverlay(tr("baritonegui.msg.noBaritone", "未检测到 Baritone，无法切换"), 3000);
            return;
        }
        BaritoneBridge.execute("set toggle " + r.settingName);
        boolean on = Boolean.TRUE.equals(BaritoneBridge.getSetting(r.settingName));
        ChatCapture.showOverlay(tr2("baritonegui.msg.toggled", "已切换 %s 为 %s", r.settingName, on ? "true" : "false"), 3500);
    }

    private void execute(Action a, EditBox[] fields) {
        List<String> values = new ArrayList<>();
        if (fields != null && fields.length > 0) {
            for (EditBox box : fields) {
                String v = box.getValue();
                if (v == null || v.trim().isEmpty()) {
                    ChatCapture.showOverlay(tr1("baritonegui.msg.fillParams", "§c[BaritoneGUI] 请先填写所有参数再执行：%s",
                            tr(a.key, a.display)), 3000);
                    return;
                }
                values.add(v);
            }
        }
        String cmd = a.build(values);
        boolean ok = BaritoneBridge.execute(cmd);
        ChatCapture.showOverlay(ok ? tr1("baritonegui.msg.executed", "§a[BaritoneGUI] 执行：%s", cmd)
                : tr1("baritonegui.msg.execFailed", "§c[BaritoneGUI] 执行失败：%s", cmd), 3000);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (vertical != 0) {
            scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget - vertical * 42));
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        if (sugField != null && sugOpen && !sugCands.isEmpty()) {
            if (keyCode == Keys.KEY_TAB) {
                acceptSuggestion(sugSel);
                return true;
            }
            if (keyCode == Keys.KEY_DOWN) {
                sugSel = (sugSel + 1) % sugCands.size();
                return true;
            }
            if (keyCode == Keys.KEY_UP) {
                sugSel = (sugSel - 1 + sugCands.size()) % sugCands.size();
                return true;
            }
            if (keyCode == Keys.KEY_ENTER || keyCode == Keys.KEY_KP_ENTER) {
                acceptSuggestion(sugSel);
                return true;
            }
            if (keyCode == Keys.KEY_ESCAPE) {
                sugOpen = false;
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
