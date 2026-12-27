package vexora.gui;

import java.util.*;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import vexora.VexoraClient;
import vexora.core.*;
import vexora.core.Module;
import vexora.ui.Icon;
import vexora.ui.Ui;
import vexora.ui.anim.Anim;
import vexora.ui.theme.Theme;

public class ClickGui extends Screen {
    private interface Action { void run(double mouseX, int button); }
    private record Hit(int x, int y, int w, int h, Action action, boolean drag) {}

    private final List<Hit> hits = new ArrayList<>();
    private final Set<Module> open = new HashSet<>();
    private final Map<Module, Anim> switches = new HashMap<>();
    private Theme look;
    private Hit dragging;
    private Setting.Key binding;
    private Setting.Text typing;
    private int scroll;
    private int maxScroll;

    public ClickGui() { super(Text.literal("VEXORA")); }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        hits.clear();
        look = VexoraClient.theme();
        ctx.fill(0, 0, width, height, 0x80000000);
        boolean compact = VexoraClient.style.value.equals("Compact");
        List<Category> shown = new ArrayList<>();
        for (Category c : Category.values()) {
            if (VexoraClient.MODULES.modules.stream().anyMatch(m -> m.category == c)) shown.add(c);
        }
        int count = shown.size();
        int gap = compact ? 2 : 10;
        int w = Math.min(compact ? 110 : 150, (width - gap * (count + 1)) / count);
        int row = compact ? 12 : 18;
        int x = (width - count * w - (count - 1) * gap) / 2;

        int bottom = 0;
        for (Category c : shown) {
            int y = 20 - scroll;
            box(ctx, x, y, w, row + 2, look.panel());
            Ui.icon(ctx, Icon.of(c), x + 5, y + (row + 2 - 9) / 2, 9, look.accent());
            label(ctx, tr("category", c.name()), x + 18, y, row + 2, look.text());
            y += row + 2;
            for (Module m : VexoraClient.MODULES.modules) {
                if (m.category != c) continue;
                if (!compact) y += 3;
                box(ctx, x, y, w, row, look.raised());
                int room = m.toggleable ? w - 28 : w - 10;
                label(ctx, Ui.trim(tr("module", m.name), room), x + 6, y, row, m.isEnabled() ? look.text() : look.muted());
                if (m.toggleable) {
                    long now = System.currentTimeMillis();
                    double state = m.isEnabled() ? 1 : 0;
                    double progress = switches.computeIfAbsent(m, k -> new Anim(160, state)).toward(state, now);
                    Ui.toggle(ctx, look, x + w - 20, y + (row - 8) / 2, progress);
                }
                hit(x, y, w, row, (mx, b) -> {
                    if (b == 0 && m.toggleable) m.setEnabled(!m.isEnabled());
                    else if (!open.remove(m)) open.add(m);
                }, false);
                y += row;
                if (open.contains(m)) {
                    for (Setting s : m.settings) {
                        if (s.visible.getAsBoolean()) y = setting(ctx, s, x, y, w, row);
                    }
                    hit(x, y, w, row, (mx, b) -> {
                        m.resetSettings();
                        binding = null;
                        typing = null;
                    }, false);
                    y = text(ctx, I18n.translate("vexora.action.reset"), x, y, w, row);
                }
            }
            bottom = Math.max(bottom, y + scroll);
            x += w + gap;
        }
        maxScroll = Math.max(0, bottom + 10 - height);
        scroll = Math.min(scroll, maxScroll);
    }

    private static String tr(String kind, String name) {
        return I18n.translate("vexora." + kind + "." + name.toLowerCase(Locale.ROOT).replace(' ', '_'));
    }

    private int setting(DrawContext ctx, Setting s, int x, int y, int w, int row) {
        String title = tr("setting", s.name);
        if (s instanceof Setting.Color c) {
            y = text(ctx, title, x, y, w, row);
            ctx.fill(x + w - 12, y - row + 2, x + w - 3, y - 2, c.argb | 0xFF000000);
            String[] names = {"B", "G", "R", "A"};
            for (int i = 0; i < 4; i++) {
                int shift = i * 8;
                y = bar(ctx, names[i], ((c.argb >>> shift) & 255) / 255.0, x, y, w, row,
                        f -> c.argb = (c.argb & ~(255 << shift)) | ((int) Math.round(f * 255) << shift));
            }
            return y;
        }
        if (s instanceof Setting.Slider sl) {
            return bar(ctx, title + ": " + sl.value, (sl.value - sl.min) / (sl.max - sl.min), x, y, w, row,
                    f -> sl.set(sl.min + f * (sl.max - sl.min)));
        }
        if (s instanceof Setting.Multi m) {
            y = text(ctx, title, x, y, w, row);
            for (String o : m.options) {
                hit(x, y, w, row, (mx, b) -> m.flip(o), false);
                y = text(ctx, (m.selected.contains(o) ? "  [x] " : "  [ ] ") + tr("option", o), x, y, w, row);
            }
            return y;
        }
        String value = "";
        Action action = (mx, b) -> {};
        if (s instanceof Setting.Toggle t) {
            value = t.value ? "ON" : "OFF";
            action = (mx, b) -> t.value = !t.value;
        } else if (s instanceof Setting.Mode m) {
            value = m.value;
            action = (mx, b) -> m.next();
        } else if (s instanceof Setting.Key k) {
            value = binding == k ? "..." : k.code < 0 ? "-"
                    : InputUtil.Type.KEYSYM.createFromCode(k.code).getLocalizedText().getString();
            action = (mx, b) -> binding = k;
        } else if (s instanceof Setting.Text t) {
            value = t.value + (typing == t ? "_" : "");
            action = (mx, b) -> typing = t;
        }
        hit(x, y, w, row, action, false);
        return text(ctx, title + ": " + value, x, y, w, row);
    }

    private int text(DrawContext ctx, String s, int x, int y, int w, int row) {
        box(ctx, x, y, w, row, look.panel());
        label(ctx, Ui.trim(s, w - 10), x + 5, y, row, look.text());
        return y + row;
    }

    private int bar(DrawContext ctx, String name, double fraction, int x, int y, int w, int row,
                    java.util.function.DoubleConsumer set) {
        int h = row + 4;
        box(ctx, x, y, w, h, look.panel());
        label(ctx, Ui.trim(name, w - 10), x + 5, y, row, look.text());
        Ui.slider(ctx, look, x + 5, y + h - 4, w - 10, fraction);
        hit(x, y, w, h, (mx, b) -> set.accept(Math.max(0, Math.min(1, (mx - x - 5) / (w - 10)))), true);
        return y + h;
    }

    /** Compact style uses square rows; Modern uses the theme's rounded panels. */
    private void box(DrawContext ctx, int x, int y, int w, int h, int color) {
        if (VexoraClient.style.value.equals("Compact")) ctx.fill(x, y, x + w, y + h, color);
        else Ui.panel(ctx, look, x, y, w, h, color);
    }

    private void label(DrawContext ctx, String s, int x, int y, int row, int color) {
        Ui.text(ctx, s, x, y + (row - 8) / 2, color);
    }

    private void hit(int x, int y, int w, int h, Action a, boolean drag) {
        hits.add(new Hit(x, y, w, h, a, drag));
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        // Menu key bound to a middle or side mouse button; left/right stay usable for the menu itself.
        if (click.button() >= 2 && binding == null && VexoraClient.openKey.matchesMouse(click)) {
            close();
            return true;
        }
        typing = null;
        binding = null;
        for (Hit h : hits) {
            if (click.x() >= h.x && click.x() < h.x + h.w && click.y() >= h.y && click.y() < h.y + h.h) {
                if (h.drag) dragging = h;
                h.action.run(click.x(), click.button());
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (dragging == null) return false;
        dragging.action.run(click.x(), click.button());
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragging = null;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) (vertical * 16)));
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (binding != null) {
            binding.code = key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE ? -1 : key;
            binding = null;
            return true;
        }
        if (typing != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER) typing = null;
            else if (key == GLFW.GLFW_KEY_BACKSPACE && !typing.value.isEmpty())
                typing.value = typing.value.substring(0, typing.value.length() - 1);
            return true;
        }
        if (VexoraClient.openKey.matchesKey(input)) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (typing == null || typing.value.length() >= 32) return false;
        typing.value += new String(Character.toChars(input.codepoint()));
        return true;
    }

    @Override
    public void removed() { VexoraClient.save(); }

    @Override
    public boolean shouldPause() { return false; }
}
