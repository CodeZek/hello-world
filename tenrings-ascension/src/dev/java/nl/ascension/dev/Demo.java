package nl.ascension.dev;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import nl.ascension.Ascension;
import nl.ascension.Net;
import nl.ascension.client.Casts;

/** Bestuurd via run/demo/in.txt; schrijft naar run/demo/out.log. Alleen in de ontwikkelomgeving. */
@Mod("ascension_dev")
@Mod.EventBusSubscriber(modid = "ascension_dev", value = Dist.CLIENT)
public final class Demo {
    private static final ArrayDeque<String> QUEUE = new ArrayDeque<>();
    private static int wait, frames;
    private static String pendingShot;
    private static boolean made;
    private static long before;

    private static void log(String s) {
        try {
            Files.writeString(Path.of("out.log"), s + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @SubscribeEvent
    public static void frame(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (pendingShot != null && --frames <= 0) {
            try (var img = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                img.writeToFile(new File(pendingShot));
                log("shot " + pendingShot + " fps " + mc.getFps());
            } catch (Exception x) {
                log("fout " + x);
            }
            pendingShot = null;
        }
        if (pendingShot == null && wait <= 0) next(mc);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (wait > 0) wait--;
        if (!made && mc.screen instanceof TitleScreen) {
            made = true;
            mc.options.renderDistance().set(10);
            mc.options.pauseOnLostFocus = false;
            mc.options.onboardAccessibility = false;
            GameRules r = new GameRules();
            r.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
            r.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
            r.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            boolean flat = System.getProperty("ascension.flat") != null;
            mc.createWorldOpenFlows().createFreshLevel("demo" + System.currentTimeMillis(), new LevelSettings("demo", GameType.CREATIVE, false, Difficulty.NORMAL, true, r, WorldDataConfiguration.DEFAULT),
                new WorldOptions(20270101L, true, false), a -> flat ? a.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions() : WorldPresets.createNormalWorldDimensions(a));
            wait = 60;
        }
        Path in = Path.of("in.txt");
        if (mc.level != null && Files.exists(in)) {
            try {
                QUEUE.addAll(Files.readAllLines(in));
                Files.delete(in);
            } catch (Exception x) {
                log("fout " + x);
            }
        }
    }

    private static int step = -1, boss, guard;

    /** Kleine automaat die zonder valsspelen in de modlogica een hele ronde speelt. */
    private static void play(Minecraft mc) {
        var srv = mc.getSingleplayerServer();
        ServerPlayer p = server(mc);
        ServerLevel l = (ServerLevel) p.level();
        nl.ascension.RingGuardian g = srv.submit(() -> {
            for (Entity e : l.getAllEntities()) if (e instanceof nl.ascension.RingGuardian x) return x;
            return null;
        }).join();
        if (++guard > 1400) { log("VASTGELOPEN stap " + step + " " + g); step = -1; guard = 0; return; }
        switch (step) {
            case 0 -> { mc.player.getInventory().selected = 0; mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND); step = 1; wait = 10; }
            case 1 -> {
                if (g == null) { log("geen baas verschenen"); step = -1; return; }
                if (g.ring.boss() != boss) { log("FOUT: " + g.ring + " in plaats van " + boss); step = -1; return; }
                if (g.action() != nl.ascension.RingGuardian.Action.INTRO) { step = 2; log(g.ring + " hp " + g.getMaxHealth()); }
                wait = 5;
            }
            case 2 -> {
                if (g == null) { step = 3; return; }
                String act = srv.submit(() -> { g.hurt(l.damageSources().playerAttack(p), 99999); return (g.first() ? g.phase() + ":" + g.element().id() + ":" : "") + g.action() + (g.enraged() ? "!" : ""); }).join();
                if (!ACTS.contains(act)) ACTS.add(act);
                wait = g.deathTime > 0 ? 5 : 11;
            }
            case 3 -> {
                log("verslagen; gezien: " + ACTS + " hp speler " + p.getHealth());
                ACTS.clear();
                srv.submit(() -> { for (Entity e : l.getAllEntities()) if (e instanceof net.minecraft.world.entity.item.ItemEntity i && loot(i.getItem())) p.teleportTo(i.getX(), i.getY(), i.getZ()); }).join();
                step = 4; wait = 45;
            }
            case 4 -> {
                int slot = -1;
                for (int i = 0; i < 9; i++) if (mc.player.getInventory().getItem(i).getItem() instanceof nl.ascension.RingItem r && r.ring.ordinal() == boss || boss == 10 && mc.player.getInventory().getItem(i).is(Ascension.HEART.get())) slot = i;
                if (slot < 0) { log("FOUT: ring niet in hotbar"); step = -1; return; }
                mc.player.getInventory().selected = slot;
                mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND);
                step = 5; wait = 80;
            }
            case 5 -> { log("ringen nu " + nl.ascension.Progress.get(p) + " tenrings-item: " + p.getInventory().hasAnyMatching(s -> s.getDescriptionId().equals("item.tenrings.ten_rings"))); step = -1; guard = 0; }
            default -> { }
        }
    }

    private static boolean loot(net.minecraft.world.item.ItemStack s) {
        return s.getItem() instanceof nl.ascension.RingItem || s.is(Ascension.HEART.get());
    }

    private static final java.util.List<String> ACTS = new java.util.ArrayList<>();

    private static ServerPlayer server(Minecraft mc) {
        return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
    }

    private static void next(Minecraft mc) {
        if (mc.level == null || mc.player == null) return;
        if (step >= 0) { play(mc); return; }
        if (QUEUE.isEmpty()) return;
        String line = QUEUE.poll().trim();
        if (line.isEmpty()) return;
        String[] a = line.split(" ");
        try {
            switch (a[0]) {
                case "scene" -> { // scene <nr> <t> <bestand> [afstand]
                    Vec3 o = mc.player.position();
                    Vec3 f = Vec3.directionFromRotation(0, 0);
                    double d = a.length > 4 ? Double.parseDouble(a[4]) : 20;
                    int s = Integer.parseInt(a[1]);
                    Vec3 t = s < 40 ? ground(mc, o.add(f.scale(d))) : o;
                    Casts.frozen = Float.parseFloat(a[2]);
                    Casts.receive(new Net.Scene(99, s, s < 40 ? s : Integer.parseInt(a.length > 5 ? a[5] : "0"), mc.player.getId(), Integer.parseInt(a.length > 6 ? a[6] : "1"), o, t));
                    shot(a[3], 3);
                }
                case "stop" -> { Casts.receive(new Net.Stop(99)); Casts.frozen = -1; }
                case "reload" -> Casts.reload();
                case "view" -> shot(a[1], 2);
                case "wait" -> wait = Integer.parseInt(a[1]);
                case "cmd" -> {
                    String c = line.substring(4);
                    var srv = mc.getSingleplayerServer();
                    srv.execute(() -> srv.getCommands().performPrefixedCommand(server(mc).createCommandSourceStack().withPermission(4), c));
                    wait = 2;
                }
                case "cast" -> Net.cast(Integer.parseInt(a[1]));
                case "use" -> { // rechtsklik met het item in de hand
                    mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND);
                    wait = 2;
                }
                case "key" -> { net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(a[1])); wait = 2; }
                case "respawn" -> { mc.player.respawn(); mc.setScreen(null); wait = 20; }
                case "close" -> mc.setScreen(null);
                case "hud" -> mc.options.hideGui = a[1].equals("off");
                case "freeze" -> Casts.frozen = Float.parseFloat(a[1]);
                case "snap", "diff" -> { // vergelijkt elk blok rond x,z (straal r) met de vorige opname
                    var srv = mc.getSingleplayerServer();
                    log(srv.submit(() -> snap((ServerLevel) server(mc).level(), Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]), a[0].equals("diff"))).join());
                }
                case "info" -> {
                    var srv = mc.getSingleplayerServer();
                    log(srv.submit(() -> {
                        StringBuilder b = new StringBuilder("info ringen=" + nl.ascension.Progress.get(server(mc)) + " xp=" + java.util.Arrays.toString(nl.ascension.Progress.xp(server(mc))) + " vorm=" + nl.ascension.Progress.ascended(server(mc)) + " vliegen=" + server(mc).getAbilities().mayfly + "/" + server(mc).getAbilities().flying + " gekozen="+ server(mc).getEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE) + " hp=" + server(mc).getHealth() + " pos=" + server(mc).position());
                        for (Entity e : ((ServerLevel) server(mc).level()).getAllEntities())
                            if (e instanceof nl.ascension.RingGuardian g) b.append(" | ").append(g.ring).append(" hp=").append(g.getHealth()).append('/').append(g.getMaxHealth()).append(' ').append(g.action()).append(" rage=").append(g.enraged()).append(" pos=").append(g.position());
                            else if (e instanceof net.minecraft.world.entity.item.ItemEntity q && loot(q.getItem())) b.append(" | ").append(e.getType().toShortString()).append(e instanceof net.minecraft.world.entity.LivingEntity l ? " hp=" + l.getHealth() : e instanceof net.minecraft.world.entity.item.ItemEntity i ? " " + i.getItem() : "");
                        return b.append(" | tick ").append(srv.getAverageTickTime()).append(" ms").toString();
                    }).join());
                }
                case "act" -> { // act <ring> <actie>: alle bewakers van die ring in een houding
                    var srv = mc.getSingleplayerServer();
                    srv.submit(() -> { for (Entity e : ((ServerLevel) server(mc).level()).getAllEntities()) if (e instanceof nl.ascension.RingGuardian g && (a[1].equals("all") || g.ring.id().equals(a[1]))) g.begin(nl.ascension.RingGuardian.Action.valueOf(a[2])); }).join();
                    wait = 3;
                }
                case "ride" -> { // speelt boss <nr> volledig: oproepen, verslaan, ring oppakken en opnemen
                    step = 0; boss = Integer.parseInt(a[1]); wait = 1;
                    log("boss " + boss + " begint");
                }
                case "select" -> {
                    var f = Class.forName("nl.ascension.client.Hud").getDeclaredField("selected");
                    f.setAccessible(true);
                    f.setInt(null, Integer.parseInt(a[1]));
                }
                case "look" -> { mc.player.setYRot(Float.parseFloat(a[1])); mc.player.setXRot(Float.parseFloat(a[2])); }
                case "camera" -> mc.options.setCameraType(net.minecraft.client.CameraType.values()[Integer.parseInt(a[1])]);
                case "fly" -> { mc.player.getAbilities().flying = true; mc.player.onUpdateAbilities(); mc.player.setDeltaMovement(0, Double.parseDouble(a[1]), 0); }
                case "echo" -> log(line);
                case "quit" -> mc.stop();
                default -> log("onbekend " + line);
            }
        } catch (Exception x) {
            log("fout bij " + line + ": " + x);
        }
    }

    private static int[] image;

    private static String snap(ServerLevel l, int cx, int cz, int r, boolean compare) {
        int side = 2 * r + 1, high = 264, gone = 0, changed = 0, added = 0, fluid = 0, far = 0, low = 999, i = 0;
        int[] now = new int[side * side * high];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            var chunk = l.getChunk((cx + x) >> 4, (cz + z) >> 4);
            for (int y = -64; y < 200; y++, i++) {
                var st = chunk.getBlockState(p.set(cx + x, y, cz + z));
                int id = st.isAir() ? 0 : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getId(st.getBlock()) * 2 + (st.getFluidState().isEmpty() || !st.getCollisionShape(l, p).isEmpty() ? 0 : 1);
                now[i] = id;
                if (!compare || image[i] == id) continue;
                if (image[i] == 0) { added++; continue; }
                if ((image[i] & 1) == 1) { fluid++; continue; }
                if (id == 0 || (id & 1) == 1) { gone++; far = Math.max(far, (int) Math.sqrt(x * x + z * z)); low = Math.min(low, y); } else changed++;
            }
        }
        image = now;
        return compare ? "diff gesloopt=" + gone + " omgezet=" + changed + " bijgekomen=" + added + " vloeistof=" + fluid + " verste=" + far + " diepste y=" + low : "snap klaar";
    }

    private static Vec3 ground(Minecraft mc, Vec3 at) {
        int y = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
        return new Vec3(at.x, y, at.z);
    }

    private static void shot(String file, int after) {
        pendingShot = file;
        frames = after;
    }
}
