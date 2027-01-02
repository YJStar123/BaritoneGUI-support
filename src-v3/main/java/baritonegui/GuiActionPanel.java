package baritonegui;

import baritonegui.BaritoneActions.Action;
import baritonegui.BaritoneActions.Category;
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
 * animated hover / press feedback, live toggle switches, a favorites page and
 * rich autocomplete.
 */
public class GuiActionPanel extends Screen {

    private static final long OPEN_MS = 240_000_000L;
    private static final long CLOSE_MS = 170_000_000L;
    private static final int FAVORITES_TAB = 0;

    private final Screen parent;
    private Category[] cats;
    private int selected;
    private boolean closing;
    private long openedAt;
    private long closingAt;
    private long lastFrameNanos;
    private long lastScrollNanos;
    private float layoutZoom;
    private double scroll;
    private double scrollTarget;
    private double maxScroll;
    private double tabIndicatorY = -1;

    private int panelX, panelY, panelW, panelH, sideW, mainX, mainW, contentTop, contentBottom, tabH, tabStep;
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
        this(parent, 1);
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

    private void buildCategories() {
        Category[] base = BaritoneActions.allCategories();
        List<Action> favs = new ArrayList<>();
        for (Category c : base) {
            for (Action a : c.actions) {
                if (Favorites.isFav(a.id)) favs.add(a);
            }
        }
        cats = new Category[base.length + 1];
        cats[FAVORITES_TAB] = new Category("baritonegui.cat.favorites", "收藏", favs.toArray(new Action[0]));
        System.arraycopy(base, 0, cats, 1, base.length);
        if (selected >= cats.length) selected = cats.length - 1;
    }

    @Override
    protected void init() {
        buildCategories();
        layoutZoom = UiPrefs.zoomF();
        int lw = UiPrefs.logicalW(this.width);
        int lh = UiPrefs.logicalH(this.height);
        int availW = Math.max(260, lw - 20);
        int availH = Math.max(190, lh - 20);
        panelW = Math.min(availW, Math.max(320, (int) Math.round(860 * UiPrefs.size())));
        panelH = Math.min(availH, Math.max(220, (int) Math.round(540 * UiPrefs.size())));
        panelX = (lw - panelW) / 2;
        panelY = (lh - panelH) / 2;
        // Compact sidebar (was far too wide); still fits the brand block + two footer buttons.
        sideW = Math.min(150, Math.max(112, panelW / 4));
        mainX = panelX + sideW + 14;
        mainW = panelW - sideW - 28;
        contentTop = panelY + 60;
        contentBottom = panelY + panelH - 40;
        // Dynamic tab metrics so every category stays reachable even in short windows.
        int tabAreaH = Math.max(40, contentBottom - (panelY + 54));
        int count = Math.max(1, cats.length);
        tabStep = Math.min(34, Math.max(20, tabAreaH / count));
        tabH = Math.max(17, tabStep - 4);
        rebuildRows(false);
    }

    private void rebuildRows(boolean keepScroll) {
        // Refresh the category arrays so the favorites tab always mirrors the live star state.
        buildCategories();
        for (EditBox box : fieldWidgets) {
            this.removeWidget(box);
        }
        fieldWidgets.clear();
        fieldKind.clear();
        rows.clear();
        hoverAnims.clear();
        if (!keepScroll) {
            scroll = 0;
            scrollTarget = 0;
        }

        Category cat = cats[selected];
        List<Action> list = new ArrayList<>(Arrays.asList(cat.actions));
        int y = 0;
        int index = 0;
        for (Action a : list) {
            boolean isToggle = a.command.startsWith("set toggle ") && a.command.indexOf('%') < 0;
            boolean hasParams = a.params != null && a.params.length > 0;
            int rowH = hasParams ? 64 : 46;
            String settingName = isToggle ? a.command.substring("set toggle ".length()) : null;

            int btnW = isToggle ? 60 : 60;
            int btnH = 22;
            int btnX = mainX + mainW - btnW - 10;
            int btnY = hasParams ? y + 34 : y + 12;
            int starX = btnX - 26;
            int starY = hasParams ? y + 32 : y + 10;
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
                    EditBox box = new EditBox(this.font, fx + 7, y + 39, fieldW - 14, 10,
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
        if (scroll > maxScroll) scroll = maxScroll;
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
        if (Math.abs(UiPrefs.zoomF() - layoutZoom) > 0.001f) {
            init();
        }
        // The screen may be extracted more than once per frame; advance time-based
        // state only once so scrolling text never renders at two offsets (ghosting).
        double dt = lastFrameNanos == 0 ? 0.016 : Math.min(0.06, (now - lastFrameNanos) / 1e9);
        boolean advance = lastFrameNanos == 0 || now - lastFrameNanos > 700_000L;
        if (advance) lastFrameNanos = now;

        int lmx = UiPrefs.toLogical(mx);
        int lmy = UiPrefs.toLogical(my);

        double open = closing ? 1 - Theme.easeInCubic((now - closingAt) / (double) CLOSE_MS)
                : Theme.easeOutQuint((now - openedAt) / (double) OPEN_MS);
        Canvas c = new UiCanvas(this.minecraft, g);
        c.setZoom(UiPrefs.zoomF());
        c.fill(0, 0, c.width(), c.height(), Theme.withAlpha(Theme.OVERLAY, 0.58 * open));

        // Smooth scrolling (advanced once per frame).
        if (advance) {
            scroll += (scrollTarget - scroll) * (1 - Math.exp(-dt * 18));
            if (Math.abs(scrollTarget - scroll) < 0.2) scroll = scrollTarget;
            scroll = Math.max(0, Math.min(maxScroll, scroll));
        }

        int ox = (int) Math.round((1 - open) * 16);
        int oy = (int) Math.round((1 - open) * 10);
        c.push();
        c.translate(ox, oy);

        Ui.panel(c, panelX, panelY, panelW, panelH, 16);
        // Sidebar inset
        Ui.rounded(c, panelX + 1, panelY + 1, sideW, panelH - 2, 15, Theme.SIDEBAR);
        c.fill(panelX + sideW + 1, panelY + 12, panelX + sideW + 2, panelY + panelH - 12, Theme.BORDER_SOFT);

        // Brand header
        int icon = sideW >= 140 ? 28 : 22;
        Ui.roundedGradient(c, panelX + 10, panelY + 12, icon, icon, 8, Theme.ACCENT_HOVER, Theme.ACCENT_2);
        c.text("B", panelX + 10 + icon / 2 - c.textWidth("B") / 2, panelY + 12 + (icon - 8) / 2, Theme.ON_ACCENT, false);
        c.text(Ui.ellipsize(c, "Baritone", sideW - icon - 20), panelX + 14 + icon, panelY + 12, Theme.TEXT);
        c.text(Ui.ellipsize(c, tr("baritonegui.ui.subtitle", "Control Deck"), sideW - icon - 20), panelX + 14 + icon, panelY + 24, Theme.MUTED);

        // Category tabs (favorites first)
        int tabX = panelX + 8;
        int tabW = sideW - 14;
        int tabY = panelY + 54;
        int indicatorTarget = -1;
        for (int i = 0; i < cats.length; i++) {
            int ty = tabY + i * tabStep;
            if (ty + tabH > contentBottom + 2) break;
            boolean sel = i == selected;
            boolean hov = Ui.inside(lmx, lmy, tabX, ty, tabW, tabH);
            double hv = advance ? anim("tab" + i).update(hov && !sel, 16) : anim("tab" + i).value();
            if (sel) indicatorTarget = ty;
            if (sel) {
                Ui.rounded(c, tabX, ty, tabW, tabH, 8, Theme.CARD_ACTIVE);
            } else if (hv > 0.01) {
                Ui.rounded(c, tabX, ty, tabW, tabH, 8, Theme.withAlpha(Theme.CARD_HOVER, 0.55 * hv));
            }
            int accent = i == FAVORITES_TAB ? Theme.FAVORITE : Theme.CATEGORY_ICONS[(i - 1 + Theme.CATEGORY_ICONS.length) % Theme.CATEGORY_ICONS.length];
            int dot = Math.max(6, Math.min(8, tabH - 10));
            Ui.rounded(c, tabX + 8, ty + (tabH - dot) / 2, dot, dot, dot / 2, sel ? accent : Theme.blend(accent, Theme.MUTED, 0.45 - 0.2 * hv));
            String label = Ui.ellipsize(c, tr(cats[i].key, cats[i].name), tabW - 44);
            int textY = ty + (tabH - 8) / 2;
            c.text(label, tabX + 8 + dot + 5, textY, sel ? Theme.TEXT : Theme.blend(Theme.TEXT_DIM, Theme.TEXT, hv));
            if (sel) {
                String countTxt = String.valueOf(cats[i].actions.length);
                c.text(countTxt, tabX + tabW - 6 - c.textWidth(countTxt), textY, Theme.MUTED);
            }
        }
        if (indicatorTarget >= 0) {
            if (tabIndicatorY < 0 || !advance) {
                if (tabIndicatorY < 0) tabIndicatorY = indicatorTarget;
            } else {
                tabIndicatorY += (indicatorTarget - tabIndicatorY) * (1 - Math.exp(-dt * 20));
            }
            int iy = (int) Math.round(tabIndicatorY);
            Ui.rounded(c, panelX + 2, iy + 4, 3, Math.max(6, tabH - 8), 2, Theme.ACCENT);
        }

        // Sidebar footer buttons
        int sbW = (sideW - 18) / 2;
        int sbY = panelY + panelH - 30;
        drawButton(c, "hotkeys", panelX + 6, sbY, sbW, 22, tr("baritonegui.button.hotkeysShort", "快捷键"),
                Ui.Style.GHOST, lmx, lmy, true);
        drawButton(c, "modsettings", panelX + 12 + sbW, sbY, sbW, 22, tr("baritonegui.button.guiSettingsShort", "设置"),
                Ui.Style.GHOST, lmx, lmy, true);

        // Main header
        Category cat = cats[selected];
        String catTitle = tr(cat.key, cat.name);
        c.text(Ui.ellipsize(c, catTitle, mainW - 190), mainX, panelY + 18, Theme.TEXT);
        String countLabel = tr1("baritonegui.ui.actionCount", "%s 项", cat.actions.length);
        int titleW = Math.min(c.textWidth(catTitle), mainW - 190);
        Ui.rounded(c, mainX + titleW + 10, panelY + 15, Ui.chipWidth(c, countLabel), 16, 8, Theme.withAlpha(Theme.ACCENT, 0.14));
        c.text(countLabel, mainX + titleW + 16, panelY + 19, Theme.ACCENT);

        boolean linked = BaritoneBridge.isAvailable();
        String status = linked ? tr("baritonegui.status.connected", "Baritone 已连接") : tr("baritonegui.status.disconnected", "Baritone 未连接");
        int stW = Ui.chipWidth(c, status) + 10;
        int stX = mainX + mainW - stW;
        Ui.rounded(c, stX, panelY + 14, stW, 18, 9, linked ? Theme.withAlpha(Theme.SUCCESS, 0.12) : Theme.withAlpha(Theme.DANGER, 0.12));
        Ui.rounded(c, stX + 8, panelY + 21, 5, 5, 3, linked ? Theme.SUCCESS : Theme.DANGER);
        c.text(status, stX + 17, panelY + 19, linked ? Theme.SUCCESS : Theme.DANGER);

        // Content list
        int listW = mainW;
        c.enableScissor(mainX - 4, contentTop - 4, mainX + listW + 12, contentBottom + 2);
        for (Row r : rows) {
            int cardY = contentTop + r.baseY - (int) Math.round(scroll);
            if (cardY + r.h < contentTop - 4 || cardY > contentBottom + 4) continue;
            boolean hov = Ui.inside(lmx, lmy, mainX, Math.max(cardY, contentTop), listW, r.h);
            double hv = advance ? r.hover.update(hov, 14) : r.hover.value();
            int accent = Theme.CATEGORY_ICONS[Math.max(0, (selected - 1)) % Theme.CATEGORY_ICONS.length];
            Ui.card(c, mainX, cardY, listW, r.h, hv, false, accent);

            String name = Ui.ellipsize(c, tr(r.action.key, r.action.display), listW - 130);
            c.text(name, mainX + 14, cardY + 8, Theme.blend(Theme.TEXT, Theme.TEXT_BRIGHT, hv * 0.6));
            String cmdPreview = Ui.ellipsize(c, r.action.command, listW - 130);
            c.text(cmdPreview, mainX + 14, cardY + 20, Theme.FAINT);

            // Favorite star
            boolean fav = Favorites.isFav(r.action.id);
            double sv = advance ? r.star.update(fav, 12) : r.star.value();
            int starTop = cardY + (r.starY - r.baseY);
            boolean starHov = Ui.inside(lmx, lmy, r.starX, starTop, 22, 22);
            int starColor = Theme.blend(Theme.FAINT, Theme.FAVORITE, Math.max(sv, starHov ? 0.45 : 0));
            if (starHov) Ui.rounded(c, r.starX, starTop, 22, 22, 7, Theme.withAlpha(Theme.TINT, 0.08));
            String starGlyph = fav ? "★" : "☆";
            c.text(starGlyph, r.starX + 11 - c.textWidth(starGlyph) / 2, starTop + 7, starColor);

            int by = cardY + (r.btnY - r.baseY);
            boolean btnHov = Ui.inside(lmx, lmy, r.btnX, by, r.btnW, r.btnH);
            double bh = advance ? r.btn.update(btnHov, 18) : r.btn.value();
            if (r.isToggle) {
                boolean on = Boolean.TRUE.equals(BaritoneBridge.getSetting(r.settingName));
                double tv = advance ? r.toggle.update(on, 14) : r.toggle.value();
                if (bh > 0.02) Ui.rounded(c, r.btnX - 4, by - 1, r.btnW + 8, r.btnH + 2, 8, Theme.withAlpha(Theme.TINT, 0.06 * bh));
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
                    int fy = cardY + 34;
                    boolean focused = this.getFocused() == box;
                    boolean fhov = Ui.inside(lmx, lmy, fx, fy, r.fieldW, 22);
                    int bg = focused ? Theme.INPUT_FOCUS : Theme.INPUT;
                    if (fhov && !focused) bg = Theme.blend(Theme.INPUT, Theme.INPUT_FOCUS, 0.6);
                    Ui.rounded(c, fx, fy, r.fieldW, 22, 7, bg);
                    if (focused) {
                        Ui.rounded(c, fx, fy, r.fieldW, 22, 7, Theme.withAlpha(Theme.ACCENT, 0.55));
                        Ui.rounded(c, fx + 1, fy + 1, r.fieldW - 2, 20, 6, bg);
                    }
                    box.setX(fx + 7);
                    box.setY(fy + 6);
                    box.setWidth(r.fieldW - 14);
                    box.setVisible(true);
                }
            }
        }
        // Input widgets rendered inside the scissor so they clip with the list.
        for (Row r : rows) {
            if (r.hasParams) {
                int cardY = contentTop + r.baseY - (int) Math.round(scroll);
                boolean visible = cardY + r.h >= contentTop - 4 && cardY <= contentBottom + 4;
                for (EditBox box : r.fields) {
                    box.setVisible(visible);
                    if (visible) box.extractRenderState(g, lmx, lmy, partial);
                }
            }
        }
        c.disableScissor();

        // Scrollbar
        Ui.scrollbar(c, mainX + listW + 6, contentTop, contentBottom - contentTop,
                Math.max(1, contentBottom - contentTop), Math.max(1, contentBottom - contentTop + (int) maxScroll),
                (int) Math.round(scroll));

        if (rows.isEmpty()) {
            String empty = selected == FAVORITES_TAB ? tr("baritonegui.ui.emptyFavorites", "还没有收藏，点击卡片右侧的 ☆ 添加")
                    : tr("baritonegui.ui.empty", "此处暂无可用动作");
            Ui.textCentered(c, empty, mainX + listW / 2, contentTop + 60, Theme.MUTED);
        }

        // Footer
        String msg = ChatCapture.currentOverlay();
        int msgY = panelY + panelH - 28;
        if (msg != null && !msg.isEmpty()) {
            String clean = msg.replaceAll("§.", "");
            c.text(Ui.ellipsize(c, clean, mainW - 120), mainX, msgY + 4, Theme.TEXT_DIM);
        } else if (!linked) {
            c.text(Ui.ellipsize(c, tr("baritonegui.ui.footerNoBaritone", "未检测到 Baritone，动作仍可浏览但不会执行"), mainW - 120),
                    mainX, msgY + 4, Theme.WARNING);
        } else {
            c.text(Ui.ellipsize(c, tr("baritonegui.ui.footerHint", "滚轮浏览 · 点击卡片右侧执行 · ★ 收藏"), mainW - 120), mainX, msgY + 4, Theme.MUTED);
        }
        drawButton(c, "refresh", mainX + listW - 92, msgY, 92, 22, tr("baritonegui.button.refreshShort", "读取设置"),
                Ui.Style.SECONDARY, lmx, lmy, true);

        // Close button top-right
        boolean closeHov = Ui.inside(lmx, lmy, panelX + panelW - 32, panelY + 11, 22, 22);
        double ch = advance ? anim("close").update(closeHov, 18) : anim("close").value();
        Ui.rounded(c, panelX + panelW - 32, panelY + 11, 22, 22, 7, Theme.withAlpha(Theme.TINT, 0.06 + 0.08 * ch));
        c.text("×", panelX + panelW - 32 + 11 - c.textWidth("×") / 2, panelY + 12, Theme.blend(Theme.MUTED, Theme.TEXT, ch));

        c.pop();

        // Autocomplete popup (above everything except the toast)
        updateAutocomplete(lmx, lmy);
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

    private void updateAutocomplete(int mx, int my) {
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
        return box.getY() >= contentTop - 2 && box.getY() + 16 <= contentBottom + 2;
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
        Ui.rounded(c, x, y, w, totalH, 8, Theme.withAlpha(Theme.ACCENT, 0.32));
        Ui.rounded(c, x + 1, y + 1, w - 2, totalH - 2, 7, Theme.PANEL_SOLID);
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
        int lmx = UiPrefs.toLogical(mx);
        int lmy = UiPrefs.toLogical(my);
        if (sugField != null && sugOpen && !sugCands.isEmpty()) {
            for (int i = 0; i < sugRects.size(); i++) {
                int[] r = sugRects.get(i);
                if (Ui.inside(lmx, lmy, r[0], r[1], r[2], r[3])) {
                    acceptSuggestion(i);
                    return true;
                }
            }
        }
        // Category tabs
        int tabX = panelX + 8;
        int tabW = sideW - 14;
        int tabY = panelY + 54;
        for (int i = 0; i < cats.length; i++) {
            int ty = tabY + i * tabStep;
            if (ty + tabH > contentBottom + 2) break;
            if (Ui.inside(lmx, lmy, tabX, ty, tabW, tabH)) {
                if (i != selected) {
                    selected = i;
                    if (this.getFocused() != null) this.getFocused().setFocused(false);
                    this.setFocused(null);
                    tabIndicatorY = -1;
                    rebuildRows(false);
                }
                anim("tab" + i).press();
                return true;
            }
        }
        int sbW = (sideW - 18) / 2;
        int sbY = panelY + panelH - 30;
        if (Ui.inside(lmx, lmy, panelX + 6, sbY, sbW, 22)) {
            anim("btn:hotkeys").press();
            BaritoneGuiCompat.openScreen(this.minecraft, new GuiListScreen(this));
            return true;
        }
        if (Ui.inside(lmx, lmy, panelX + 12 + sbW, sbY, sbW, 22)) {
            anim("btn:modsettings").press();
            BaritoneGuiCompat.openScreen(this.minecraft, new GuiSettingsScreen(this));
            return true;
        }
        if (Ui.inside(lmx, lmy, panelX + panelW - 32, panelY + 11, 22, 22)) {
            anim("close").press();
            beginClose();
            return true;
        }
        int footerY = panelY + panelH - 28;
        int refreshX = mainX + mainW - 92;
        if (Ui.inside(lmx, lmy, refreshX, footerY, 92, 22)) {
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
            if (Ui.inside(lmx, lmy, r.btnX, by, r.btnW, r.btnH)) {
                r.btn.press();
                if (r.isToggle) runToggle(r);
                else {
                    execute(r.action, r.fields);
                    if (BaritoneGuiMod.CONFIG.exitAfterExecute) beginClose();
                }
                return true;
            }
            if (Ui.inside(lmx, lmy, r.starX, cardY + (r.starY - r.baseY), 22, 22)) {
                r.star.press();
                Favorites.toggle(r.action.id);
                rebuildRows(true);
                return true;
            }
        }
        MouseButtonEvent scaled = Math.abs(UiPrefs.zoomF() - 1f) > 0.001f
                ? new MouseButtonEvent(mx / UiPrefs.zoom(), my / UiPrefs.zoom(), new MouseButtonInfo(event.button(), event.modifiers()))
                : event;
        boolean handled = super.mouseClicked(scaled, doubleClick);
        if (!handled) {
            // Clicking empty space should drop focus from any input.
            if (this.getFocused() != null) this.getFocused().setFocused(false);
            this.setFocused(null);
        }
        return handled || insidePanel(lmx, lmy);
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
        Object value = BaritoneBridge.getSetting(r.settingName);
        if (value == null) {
            ChatCapture.showOverlay(tr1("baritonegui.msg.toggleUnknown", "无法读取设置 %s", r.settingName), 3000);
            return;
        }
        boolean on = Boolean.TRUE.equals(value);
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
