package vincent;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.lang.reflect.Field;
import java.util.*;

/** Development only: plays scenarios on a server with a stand-in friend. Not part of the released jar. */
public final class TestHook {
    private final String name;
    private final boolean fast;
    private final int limit;
    private final List<String> script;
    private int t, at;
    private ServerPlayer friend;
    private String last = "";

    public TestHook(String spec) { this(spec.split(";")); }

    /** name;ticks;fast|real;command;command... where a command is "tick=text". */
    private TestHook(String[] p) { name = p[0]; limit = Integer.parseInt(p[1]); fast = p[2].equals("fast"); script = List.of(p).subList(3, p.length); }


    @SubscribeEvent public void tick(TickEvent.ServerTickEvent e) throws Exception {
        MinecraftServer s = VincentMod.server;
        if (e.phase != TickEvent.Phase.END || s == null) return;
        if (fast) { Field f = net.minecraftforge.fml.util.ObfuscationReflectionHelper.findField(MinecraftServer.class, "f_129726_"); f.setAccessible(true); f.setLong(s, f.getLong(s) - 49); }
        t++;
        if (t == 5) {
            friend = new ServerPlayer(s, s.overworld(), new GameProfile(UUIDUtil.createOfflinePlayerUUID("Friend"), "Friend")) {
                @Override public void sendSystemMessage(Component c, boolean b) { VincentMod.LOG.info("CHAT {}", c.getString()); }
            };
            s.getPlayerList().placeNewPlayer(new FakeConnection(), friend);
            friend.setGameMode(GameType.CREATIVE);
            BlockPos w = s.overworld().getSharedSpawnPos();
            var p = Bot.safeSpotNear(s.overworld(), s.overworld().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, w));
            friend.teleportTo(s.overworld(), p.x, p.y, p.z, 0, 0);
        }
        Vincent v = VincentMod.vincent;
        while (at < script.size() && v != null && t >= Integer.parseInt(script.get(at).split("=")[0])) run(script.get(at++).split("=", 2)[1], v);
        if (v != null && t % 100 == 0) {
            String now = v.bot.taskName();
            if (!now.equals(last) || t % 400 == 0) VincentMod.LOG.info("T{} {} hp{} food{} | {} | {} | {}", t, v.blockPosition().toShortString(), Math.round(v.getHealth()), v.getFoodData().getFoodLevel(), now + " " + v.bot.nav.debug(), v.bot.inv.summary(10), armor(v) + (Powers.flying(v) ? " FLYING" : ""));
            last = now;
        }
        if (t >= limit) { VincentMod.LOG.info("TEST {} END", name); s.halt(false); }
    }

    private static String armor(Vincent v) { StringJoiner j = new StringJoiner(","); v.getAllSlots().forEach(x -> { if (!x.isEmpty()) j.add(Knowledge.name(x.getItem())); }); return j.toString(); }

    private void run(String c, Vincent v) {
        VincentMod.LOG.info("T{} TEST> {}", t, c);
        String[] a = c.split(" ");
        switch (a[0]) {
            case "give" -> v.bot.inv.give(new ItemStack(Knowledge.find(a[1]), Integer.parseInt(a[2])));
            case "zombie" -> { var z = EntityType.ZOMBIE.create(v.level()); z.setPos(v.position().add(6, 0, 0)); z.setTarget(v); z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET)); v.level().addFreshEntity(z); }
            case "kill" -> v.kill();
            case "time" -> v.serverLevel().setDayTime(Long.parseLong(a[1]));
            case "move" -> friend.teleportTo(friend.serverLevel(), friend.getX() + Integer.parseInt(a[1]), friend.serverLevel().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, friend.getBlockX() + Integer.parseInt(a[1]), friend.getBlockZ()), friend.getZ(), 0, 0);
            case "chest" -> { BlockPos p = v.blockPosition().offset(3, 0, 0); v.level().setBlock(p, Blocks.CHEST.defaultBlockState(), 3); }
            case "nether" -> friend.teleportTo(v.server.getLevel(net.minecraft.world.level.Level.NETHER), 0, 70, 0, 0, 0);
            case "power" -> { var be = friend.level().getBlockEntity(friend.blockPosition().offset(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]))); for (var d : net.minecraft.core.Direction.values()) be.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY, d).ifPresent(e -> VincentMod.LOG.info("power accepted {}", e.receiveEnergy(100000, false))); }
            case "look" -> VincentMod.brain.looked = friend.blockPosition().offset(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
            case "friendfly" -> { friend.getAbilities().flying = true; friend.teleportTo(friend.serverLevel(), friend.getX() + 60, 110, friend.getZ(), 0, 0); }
            case "powers" -> VincentMod.LOG.info("POWERS {} canFly {} flying {}", Powers.usable(v).stream().map(x -> x.name() + "/" + x.type() + "/" + x.press() + (x.on() ? "/on" : "") + (x.offensive() ? "/attack" : "")).toList(), Powers.canFly(v), Powers.flying(v));
            case "cmd" -> v.server.getCommands().performPrefixedCommand(friend.createCommandSourceStack().withPermission(4), c.substring(4));
            default -> { VincentMod.LOG.info("CHAT <Friend> {}", c); VincentMod.brain.heard(friend, c); }
        }
    }
}
