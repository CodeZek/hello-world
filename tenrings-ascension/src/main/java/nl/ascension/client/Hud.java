package nl.ascension.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import nl.ascension.Ascension;
import nl.ascension.Config;
import nl.ascension.Levels;
import nl.ascension.Net;
import nl.ascension.Progress;
import nl.ascension.RingType;
import org.lwjgl.glfw.GLFW;

/** Toetsen, ringwiel en de kleine cooldown-weergave naast de hotbar. */
public final class Hud {
    private static final String GROUP = "key.categories.ascension";
    static final KeyMapping CAST = new KeyMapping("key.ascension.cast", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, GROUP);
    static final KeyMapping WHEEL = new KeyMapping("key.ascension.wheel", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, GROUP);
    static final KeyMapping FILM = new KeyMapping("key.ascension.film", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, GROUP);
    static final KeyMapping FORM = new KeyMapping("key.ascension.form", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, GROUP);
    static int selected;
    private static int known = -1;

    private Hud() {}

    static int count() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? 0 : Casts.rings(mc.player);
    }

    /** Een nieuwe ring staat meteen klaar. */
    static void ringsChanged(int now) {
        if (known >= 0 && now > known || selected >= now) selected = Math.max(0, now - 1);
        known = now;
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        while (CAST.consumeClick()) if (mc.screen == null && count() > 0 && Casts.own() == null) Net.cast(combo() != null && selected == Casts.comboRing ? combo().ordinal() : selected);
        while (FORM.consumeClick()) if (mc.screen == null && Casts.own() == null) Net.cast(Progress.FORM_SLOT);
        while (WHEEL.consumeClick()) {
            if (mc.screen != null || Casts.own() != null) continue;
            if (count() > 0) mc.setScreen(new Wheel());
            else mc.player.displayClientMessage(Component.translatable("ascension.none"), true);
        }
        while (FILM.consumeClick()) {
            boolean on = !Config.CINEMA.get();
            Config.CINEMA.set(on);
            Config.CINEMA.save();
            mc.player.displayClientMessage(Component.translatable(on ? "ascension.film.on" : "ascension.film.off"), true);
        }
    }

    /** De ring die nu een fusie geeft; alleen als die ook klaar is. */
    private static RingType combo() {
        RingType p = Casts.partner();
        return p != null && p.ordinal() < count() && Casts.COOLDOWN[p.ordinal()] == 0 ? p : null;
    }

    private static int level(int ring) {
        return Levels.of(Casts.xp[ring]);
    }

    private static void pips(GuiGraphics g, int cx, int y, int level, int color) {
        for (int i = 0; i < Levels.MAX; i++) g.fill(cx - 9 + i * 4, y, cx - 7 + i * 4, y + 2, i < level ? 0xFF000000 | (level == Levels.MAX ? 0xFFD65A : color) : 0xA0303038);
    }

    /** Naam van de skill in de onderste filmbalk. */
    static void subtitle(GuiGraphics g, Casts.Active a, float t, int w, int h) {
        if (!a.skill() && a.msg.scene() != Net.TRANSFORM) return;
        double show = Stage.s(10, 22, t) * (1 - Stage.s(74, 90, t));
        int alpha = (int) (255 * show);
        if (alpha < 8) return;
        RingType r = RingType.of(a.msg.ring());
        Font f = Minecraft.getInstance().font;
        Component name = a.skill() ? Component.translatable("ascension.skill." + r.id()) : Component.translatable("ascension.form");
        if (a.skill() && a.msg.level() >= Levels.MAX) name = Component.literal("\u2605 ").append(name).append(" \u2605");
        float k = Math.max(1, h / 240F);
        g.pose().pushPose();
        g.pose().translate(w / 2F, h * .9475F, 0);
        g.pose().scale(k, k, 1);
        RenderSystem.enableBlend();
        int half = f.width(name) / 2, line = (int) (40 * Stage.out((t - 10) / 24));
        g.drawCenteredString(f, name, 0, -4, alpha << 24 | r.colorA);
        int dim = (int) (150 * show) << 24 | r.colorA;
        g.fill(-half - 10 - line, 0, -half - 10, 1, dim);
        g.fill(half + 10, 0, half + 10 + line, 1, dim);
        g.pose().popPose();
    }

    private static void slot(GuiGraphics g, int x, int y, ItemStack icon, int border, int wait, int full, String key) {
        Font font = Minecraft.getInstance().font;
        g.fill(x, y, x + 20, y + 20, 0xA0101014);
        g.renderOutline(x, y, 20, 20, 0xFF000000 | (wait > 0 ? 0x555560 : border));
        g.renderItem(icon, x + 2, y + 2);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        if (wait > 0) {
            g.fill(x + 1, y + 19 - Mth.ceil(18F * wait / Math.max(1, full)), x + 19, y + 19, 0xB0000000);
            g.drawCenteredString(font, String.valueOf((wait + 19) / 20), x + 10, y + 6, 0xFFFFFF);
        } else {
            g.drawString(font, key, x + 19 - font.width(key), y + 11, 0xFFFFFF, true);
        }
        g.pose().popPose();
    }

    private static void overlay(GuiGraphics g, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.player.isSpectator() || count() == 0) return;
        RingType r = RingType.of(selected);
        boolean form = Casts.ascended;
        int x = Math.min(w / 2 + 98, w - (form ? 45 : 22)), y = h - 21;
        String cast = CAST.getTranslatedKeyMessage().getString();
        RingType next = combo();
        boolean fuse = next != null && selected == Casts.comboRing;
        slot(g, x, y, new ItemStack(Ascension.RINGS.get(selected).get()), r.colorA, Casts.COOLDOWN[selected], Casts.COOLDOWN_MAX[selected], fuse ? "" : cast);
        pips(g, x + 10, y - 4, level(selected), r.colorA);
        if (form) {
            int[] live = Casts.form(mc.player);
            ItemStack heart = new ItemStack(Ascension.HEART.get());
            if (live != null) {
                slot(g, x + 23, y, heart, 0xFFE2A0, 0, 1, "");
                g.fill(x + 24, y + 17, x + 24 + 18 * live[0] / Math.max(1, live[1]), y + 19, 0xFFFFD65A);
                g.drawCenteredString(mc.font, String.valueOf((live[0] + 19) / 20), x + 33, y - 10, live[0] < 200 ? 0xFF7A5A : 0xFFE2A0);
            } else {
                slot(g, x + 23, y, heart, 0xB09A60, Casts.COOLDOWN[Progress.FORM_SLOT], Casts.COOLDOWN_MAX[Progress.FORM_SLOT], FORM.getTranslatedKeyMessage().getString());
            }
        }
        if (next == null) return;
        // Het venster voor een combo staat open.
        RingType mix = next.fusion();
        int cy = y - 32;
        float beat = .5F + .5F * Mth.sin(Casts.comboTicks * .35F);
        int glow = beat > .5F ? mix.colorB : mix.colorA;
        g.renderOutline(x - 1, cy - 1, 22, 22, (int) (90 + 120 * beat) << 24 | mix.colorA);
        slot(g, x, cy, new ItemStack(Ascension.RINGS.get(next.ordinal()).get()), glow, 0, 1, fuse || selected == next.ordinal() ? cast : "");
        g.fill(x, cy + 22, x + 20 * Casts.comboTicks / Math.max(1, Casts.comboMax), cy + 24, 0xFF000000 | mix.colorA);
        Component name = Component.translatable("ascension.skill." + mix.id()), label = Component.translatable("ascension.combo");
        int left = Math.min(x + 25, w - 3 - Math.max(mc.font.width(name), mc.font.width(label)));
        if (left < x + 25) cy -= 23; // geen plek naast het vakje: erboven
        g.drawString(mc.font, label, left, cy + 1, 0xB8B8C2, true);
        g.drawString(mc.font, name, left, cy + 11, mix.colorA, true);
    }

    /** Ringwiel: wijs met de muis, klik of laat los om te kiezen. */
    static final class Wheel extends Screen {
        private static final int RADIUS = 74;
        private float open;

        Wheel() {
            super(Component.translatable("ascension.wheel"));
        }

        private int hovered(double mx, double my) {
            double dx = mx - width / 2.0, dy = my - height / 2.0;
            if (dx * dx + dy * dy < 400) return -1;
            return Math.floorMod((int) Math.round((Math.atan2(dy, dx) + Math.PI / 2) / (Math.PI * 2) * 10), 10);
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float partial) {
            open = Math.min(1, open + Minecraft.getInstance().getDeltaFrameTime() * .22F);
            float e = 1 - (1 - open) * (1 - open);
            g.fillGradient(0, 0, width, height, (int) (0x90 * e) << 24, (int) (0xC0 * e) << 24);
            int hot = hovered(mx, my), have = count(), cx = width / 2, cy = height / 2;
            int pair = RingType.of(hot >= 0 && hot < have ? hot : selected).partner().ordinal();
            for (int i = 0; i < 10; i++) {
                RingType r = RingType.of(i);
                double a = i * Math.PI / 5 - Math.PI / 2 - (1 - e) * 1.2;
                int x = cx + (int) Math.round(Math.cos(a) * RADIUS * e), y = cy + (int) Math.round(Math.sin(a) * RADIUS * e);
                boolean owned = i < have;
                int s = i == hot && owned ? 17 : 14;
                g.fill(x - s, y - s, x + s, y + s, owned ? 0xC0141419 : 0x80101012);
                g.renderOutline(x - s, y - s, s * 2, s * 2, !owned ? 0xFF2A2A30 : 0xFF000000 | (i == hot ? r.colorB : i == selected ? r.colorA : i == pair ? 0x8A8A9A : 0x4A4A55));
                if (owned) pips(g, x, y + s + 2, level(i), r.colorA);
                if (!owned) {
                    g.drawCenteredString(font, "?", x, y - 4, 0x55555F);
                    continue;
                }
                g.pose().pushPose();
                g.pose().translate(x, y, 0);
                float k = i == hot ? 1.6F : 1.25F;
                g.pose().scale(k, k, 1);
                g.renderItem(new ItemStack(Ascension.RINGS.get(i).get()), -8, -8);
                g.pose().popPose();
                if (Casts.COOLDOWN[i] > 0) {
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 250);
                    g.fill(x - s + 1, y + s - 1 - (s * 2 - 2) * Casts.COOLDOWN[i] / Math.max(1, Casts.COOLDOWN_MAX[i]), x + s - 1, y + s - 1, 0xA0000000);
                    g.drawCenteredString(font, String.valueOf((Casts.COOLDOWN[i] + 19) / 20), x, y - 4, 0xFFFFFF);
                    g.pose().popPose();
                }
            }
            int show = hot >= 0 && hot < have ? hot : selected;
            RingType r = RingType.of(show);
            if (hot >= have && hot >= 0) {
                text(g, font, Component.translatable("ascension.wheel.locked"), cx, cy - 4, 0x8A8A94);
            } else {
                text(g, font, Component.translatable("ascension.skill." + r.id()), cx, cy - 15, r.colorA);
                text(g, font, Component.translatable("ascension.ring." + r.id()), cx, cy - 3, 0xB8B8C2);
                int lv = level(show), xp = Casts.xp[show];
                text(g, font, Component.translatable("ascension.level", lv), cx, cy + 9, lv == Levels.MAX ? 0xFFD65A : 0xFFFFFF);
                if (lv < Levels.MAX) {
                    int from = Levels.start(lv), to = Levels.start(lv + 1);
                    g.fill(cx - 24, cy + 20, cx + 24, cy + 22, 0xA0303038);
                    g.fill(cx - 24, cy + 20, cx - 24 + 48 * (xp - from) / (to - from), cy + 22, 0xFF000000 | r.colorA);
                }
                RingType with = r.partner(), mix = r.fusion();
                Component hint = with.ordinal() < have ? Component.translatable("ascension.combo.with", Component.translatable("ascension.ring." + with.id()).withStyle(z -> z.withColor(with.colorA)), Component.translatable("ascension.skill." + mix.id()).withStyle(z -> z.withColor(mix.colorA)))
                    : Component.translatable("ascension.combo.locked");
                int hy = Math.min(height - 11, cy + RADIUS + 27), half = font.width(hint) / 2 + 5;
                g.pose().pushPose();
                g.pose().translate(0, 0, 250); // boven de hotbar
                g.fill(cx - half, hy - 3, cx + half, hy + 10, 0xD0101014);
                text(g, font, hint, cx, hy, 0xB8B8C2);
                g.pose().popPose();
            }
            RenderSystem.enableBlend();
        }

        private static void text(GuiGraphics g, Font f, Component c, int x, int y, int color) {
            g.drawCenteredString(f, c, x, y, color);
        }

        private void pick(double mx, double my) {
            int i = hovered(mx, my);
            if (i >= 0 && i < count()) selected = i;
            onClose();
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            pick(mx, my);
            return true;
        }

        @Override
        public boolean keyReleased(int key, int scan, int mods) {
            if (WHEEL.matches(key, scan) && open >= 1) {
                pick(minecraft.mouseHandler.xpos() * width / minecraft.getWindow().getScreenWidth(), minecraft.mouseHandler.ypos() * height / minecraft.getWindow().getScreenHeight());
                return true;
            }
            return super.keyReleased(key, scan, mods);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }

    @Mod.EventBusSubscriber(modid = Ascension.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            e.register(CAST);
            e.register(WHEEL);
            e.register(FILM);
            e.register(FORM);
        }

        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent e) {
            e.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "ring", (gui, g, partial, w, h) -> overlay(g, w, h));
        }
    }
}
