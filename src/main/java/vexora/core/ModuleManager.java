package vexora.core;

import java.util.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.InputUtil;

public class ModuleManager {
    private final List<Module> registered = new ArrayList<>();
    public final List<Module> modules = Collections.unmodifiableList(registered);

    public <T extends Module> T add(T m) {
        if (registered.stream().anyMatch(o -> o.name.equals(m.name))) {
            throw new IllegalArgumentException("duplicate module " + m.name);
        }
        registered.add(m);
        return m;
    }

    public List<Module> in(Category category) {
        return registered.stream().filter(m -> m.category == category).toList();
    }

    public void renderHud(DrawContext context) {
        for (Module m : registered) {
            if (!m.isEnabled()) continue;
            try {
                m.onHudRender(context);
            } catch (RuntimeException | LinkageError e) {
                m.fail(e);
            }
        }
    }

    /** Returns true if a hotkey toggled a module during this tick. */
    public boolean tick(MinecraftClient mc) {
        boolean toggled = false;
        for (Module m : registered) {
            boolean down = m.key.code >= 0 && InputUtil.isKeyPressed(mc.getWindow(), m.key.code);
            if (down && !m.keyWasDown && mc.currentScreen == null) {
                m.setEnabled(!m.isEnabled());
                toggled = true;
            }
            m.keyWasDown = down;
            if (!m.isEnabled()) continue;
            try {
                m.onTick(mc);
            } catch (RuntimeException | LinkageError e) {
                m.fail(e);
            }
        }
        return toggled;
    }
}
