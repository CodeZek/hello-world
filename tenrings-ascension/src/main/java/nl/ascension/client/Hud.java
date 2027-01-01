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
import nl.ascension.Net;
import nl.ascension.RingType;
import org.lwjgl.glfw.GLFW;

/** Toetsen, ringwiel en de kleine cooldown-weergave naast de hotbar. */
public final class Hud {
    private static final String GROUP = "key.categories.ascension";
    static final KeyMapping CAST = new KeyMapping("key.ascension.cast", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, GROUP);
    static final KeyMapping WHEEL = new KeyMapping("key.ascension.wheel", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, GROUP);
    static final KeyMapping FILM = new KeyMapping("key.ascension.film", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, GROUP);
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
        while (CAST.consumeClick()) if (mc.screen == null && count() > 0 && Casts.own() == null) Net.cast(selected);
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

    private static void overlay(GuiGraphics g, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.player.isSpectator() || count() == 0) return;
        RingType r = RingType.of(selected);
        int x = w / 2 + 98, y = h - 21;
        if (x + 20 > w) x = w - 22;
        int wait = Casts.COOLDOWN[selected], full = Math.max(1, Casts.COOLDOWN_MAX[selected]);
        g.fill(x, y, x + 20, y + 20, 0xA0101014);
        g.renderOutline(x, y, 20, 20, 0xFF000000 | (wait > 0 ? 0x555560 : r.colorA));
        g.renderItem(new ItemStack(Ascension.RINGS.get(selected).get()), x + 2, y + 2);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        if (wait > 0) {
            g.fill(x + 1, y + 19 - Mth.ceil(18F * wait / full), x + 19, y + 19, 0xB0000000);
            g.drawCenteredString(mc.font, String.valueOf((wait + 19) / 20), x + 10, y + 6, 0xFFFFFF);
        } else {
            String key = CAST.getTranslatedKeyMessage().getString();
            g.drawString(mc.font, key, x + 19 - mc.font.width(key), y + 11, 0xFFFFFF, true);
        }
        g.pose().popPose();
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
            for (int i = 0; i < 10; i++) {
                RingType r = RingType.of(i);
                double a = i * Math.PI / 5 - Math.PI / 2 - (1 - e) * 1.2;
                int x = cx + (int) Math.round(Math.cos(a) * RADIUS * e), y = cy + (int) Math.round(Math.sin(a) * RADIUS * e);
                boolean owned = i < have;
                int s = i == hot && owned ? 17 : 14;
                g.fill(x - s, y - s, x + s, y + s, owned ? 0xC0141419 : 0x80101012);
                g.renderOutline(x - s, y - s, s * 2, s * 2, !owned ? 0xFF2A2A30 : 0xFF000000 | (i == hot ? r.colorB : i == selected ? r.colorA : 0x4A4A55));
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
                text(g, font, Component.translatable("ascension.skill." + r.id()), cx, cy - 9, r.colorA);
                text(g, font, Component.translatable("ascension.ring." + r.id()), cx, cy + 3, 0xB8B8C2);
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
        }

        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent e) {
            e.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "ring", (gui, g, partial, w, h) -> overlay(g, w, h));
        }
    }
}
