package vincent;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.logging.LogUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.SleepStatus;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.*;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;

@Mod("vincent")
public final class VincentMod {
    static final Logger LOG = LogUtils.getLogger();
    static final ForgeConfigSpec.ConfigValue<String> OLLAMA_URL, MODEL;
    static final ForgeConfigSpec.IntValue CONTEXT, LEASH;
    static final ForgeConfigSpec.DoubleValue TALK;
    static final ForgeConfigSpec.BooleanValue JOIN, TELEPORT, DEFEND, CHESTS, WEB;
    static final ForgeConfigSpec.ConfigValue<List<? extends String>> WIKIS;
    private static final ForgeConfigSpec SPEC;

    static {
        ForgeConfigSpec.Builder c = new ForgeConfigSpec.Builder();
        OLLAMA_URL = c.comment("Where Ollama is running").define("ollamaUrl", "http://127.0.0.1:11434");
        MODEL = c.comment("Ollama model. Bigger is smarter but needs more video memory: qwen3.5:2b (2.7 GB), qwen3.5:4b (3.3 GB), qwen3.5:9b (6.6 GB). Change it in game with /vincent brain model <name>").define("model", "qwen3.5:9b");
        CONTEXT = c.comment("How much text the model can look at at once (tokens)").defineInRange("contextTokens", 4096, 2048, 32768);
        TALK = c.comment("How talkative Vincent is by himself: 0 = only answers, 1 = normal, 2 = chatty").defineInRange("talkative", 1.0, 0, 2);
        LEASH = c.comment("How far Vincent may wander from you when he plays on his own (blocks)").defineInRange("leash", 64, 16, 256);
        JOIN = c.comment("Vincent joins by himself when you open a world").define("autoJoin", true);
        TELEPORT = c.comment("Vincent teleports to you when he can't keep up or you change dimension").define("teleportWhenLost", true);
        DEFEND = c.comment("Vincent fights monsters that attack you").define("defendYou", true);
        CHESTS = c.comment("Vincent may take what he needs from your chests").define("useYourChests", true);
        WEB = c.comment("Vincent looks up mods and items on the internet when his guides don't cover them. Only the name is sent").define("lookThingsUpOnline", true);
        WIKIS = c.comment("Wikis to search (the api.php address of any MediaWiki)").defineList("wikis", List.of("https://minecraft.wiki/api.php", "https://ftb.fandom.com/api.php"), o -> o instanceof String s && s.startsWith("https://"));
        SPEC = c.build();
    }

    /** Background work. The threads need the game's class loader, or mod classes cannot be found from them. */
    static final java.util.concurrent.ExecutorService POOL = java.util.concurrent.Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "Vincent");
        t.setDaemon(true);
        t.setContextClassLoader(VincentMod.class.getClassLoader());
        return t;
    });

    static MinecraftServer server;
    static Vincent vincent;
    static Knowledge know;
    static Brain brain = new Brain();
    private static int joinIn = -1, saveIn;
    private record Heard(ServerPlayer from, String text, int at) {}
    private static final java.util.ArrayDeque<Heard> heard = new java.util.ArrayDeque<>();

    public VincentMod() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, SPEC);
        MinecraftForge.EVENT_BUS.register(this);
        String test = System.getProperty("vincent.selftest");
        if (test != null) try { Class.forName("vincent.test.SelfTest").getMethod("start", String.class).invoke(null, test); } catch (ReflectiveOperationException e) { LOG.error("No self test in this build", e); }
    }

    static void onServer(Runnable r) {
        MinecraftServer s = server;
        if (s != null) s.execute(() -> { if (server == s) r.run(); });
    }

    @SubscribeEvent public void started(ServerStartedEvent e) {
        server = e.getServer();
        know = new Knowledge();
        brain = new Brain();
        Path dir = server.getWorldPath(LevelResource.ROOT).resolve("vincent");
        brain.memory = Memory.load(dir);
        brain.library.load();
        Brain b = brain;
        CompletableFuture.runAsync(() -> { try { b.guides.load(dir); } catch (Throwable t) { LOG.error("Reading the mod guides failed", t); } }, POOL);
        b.check(null);
    }

    @SubscribeEvent public void stopping(ServerStoppingEvent e) {
        brain.memory.save();
        if (brain.library.dirty) brain.library.save();
    }

    @SubscribeEvent public void stopped(ServerStoppedEvent e) { vincent = null; server = null; joinIn = -1; heard.clear(); }

    /** Vincent never keeps the night from being skipped. */
    @SubscribeEvent public void levelLoad(LevelEvent.Load e) {
        if (e.getLevel() instanceof ServerLevel l) l.sleepStatus = new SleepStatus() {
            @Override public boolean update(List<ServerPlayer> p) { return super.update(p.stream().filter(x -> !(x instanceof Vincent)).toList()); }
        };
    }

    @SubscribeEvent public void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || server == null || know == null) return;
        know.tick(server);
        if (joinIn > 0 && --joinIn == 0) join(null);
        if (vincent != null) {
            if (vincent.isRemoved()) { vincent = null; return; }
            while (!heard.isEmpty() && server.getTickCount() >= heard.peek().at) { Heard h = heard.poll(); brain.heard(h.from, h.text); }
            brain.tick(vincent);
            if (++saveIn % 6000 == 0) brain.memory.save();
            if (saveIn % 1200 == 0 && brain.library.dirty) brain.library.save();
        }
    }

    static boolean join(ServerPlayer owner) {
        if (vincent != null) return false;
        if (owner == null) for (ServerPlayer p : server.getPlayerList().getPlayers()) if (!(p instanceof Vincent)) owner = p;
        vincent = Vincent.join(server, owner);
        brain.memory.inWorld = true;
        boolean first = brain.memory.chat.isEmpty();
        brain.check(owner);
        brain.event(first ? "You joined your friend's world for the first time. Say hi." : "You joined the world again to keep playing. Greet your friend, maybe mention something you remember.", 1, first ? "Hey! Vincent here. So, what are we building?" : "Back again. Where were we?");
        return true;
    }

    static boolean leave() {
        if (vincent == null) return false;
        brain.say("Alright, I'm out. See ya!");
        Vincent v = vincent;
        vincent = null;
        brain.memory.inWorld = false;
        brain.memory.save();
        server.getPlayerList().broadcastSystemMessage(Component.translatable("multiplayer.player.left", v.getDisplayName()).withStyle(net.minecraft.ChatFormatting.YELLOW), false);
        server.getPlayerList().remove(v);
        return true;
    }

    @SubscribeEvent public void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof Vincent) && vincent == null && JOIN.get() && brain.memory.inWorld) joinIn = 60;
    }

    @SubscribeEvent public void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof Vincent || vincent == null || vincent.server.isSingleplayer()) return;
        MinecraftServer s = vincent.server;
        s.execute(() -> { if (vincent != null && vincent.bot.owner() == null) { s.getPlayerList().remove(vincent); vincent = null; } });
    }

    @SubscribeEvent public void chat(ServerChatEvent e) {
        if (e.getPlayer() instanceof Vincent) return;
        ServerPlayer p = e.getPlayer();
        String text = e.getRawText();
        // The event comes before the message is shown; answering a moment later keeps the chat in order.
        onServer(() -> { brain.looked = Machines.looked(p); heard.add(new Heard(p, text, server.getTickCount() + 12)); });
    }

    @SubscribeEvent public void death(LivingDeathEvent e) {
        if (vincent == null || !(e.getEntity() instanceof ServerPlayer p) || p instanceof Vincent) return;
        brain.event("Your friend just died: " + e.getSource().getLocalizedDeathMessage(p).getString() + ".", 1, "Rip.");
    }

    @SubscribeEvent public void advancement(AdvancementEvent.AdvancementEarnEvent e) {
        if (vincent == null || e.getEntity() instanceof Vincent || e.getAdvancement().getDisplay() == null || !e.getAdvancement().getDisplay().shouldAnnounceChat()) return;
        brain.event("Your friend just got the advancement \"" + e.getAdvancement().getDisplay().getTitle().getString() + "\" (" + e.getAdvancement().getDisplay().getDescription().getString() + ").", 0.7f, "Nice one!");
    }

    @SubscribeEvent public void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (vincent != null && !(e.getEntity() instanceof Vincent)) brain.event("Your friend went to the dimension " + e.getTo().location().getPath().replace('_', ' ') + ".", 0.6f, null);
    }

    // ---- /vincent ----

    @SubscribeEvent public void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("vincent")
            .then(Commands.literal("join").executes(c -> tell(c.getSource(), join(c.getSource().getPlayer()) ? "Vincent is joining." : "Vincent is already here.")))
            .then(Commands.literal("leave").executes(c -> tell(c.getSource(), leave() ? "Vincent left. /vincent join brings him back." : "Vincent isn't here.")))
            .then(Commands.literal("come").executes(c -> {
                if (vincent == null || c.getSource().getPlayer() == null) return tell(c.getSource(), "Vincent isn't here.");
                vincent.bot.endTaskQuietly();
                vincent.warpTo(c.getSource().getPlayer());
                return 1;
            }))
            .then(Commands.literal("stop").executes(c -> { if (vincent != null) vincent.bot.endTaskQuietly(); return tell(c.getSource(), "Stopped."); }))
            .then(Commands.literal("status").executes(c -> tell(c.getSource(), vincent == null ? "Vincent isn't here." : "Doing: " + vincent.bot.taskName() + " | mode " + vincent.bot.mode.name().toLowerCase() + " | at " + vincent.blockPosition().toShortString()
                + " | health " + Math.round(vincent.getHealth()) + ", food " + vincent.getFoodData().getFoodLevel() + " | bag: " + vincent.bot.inv.summary(12) + " | brain: " + (brain.online() ? brain.model() : "offline")
                + " | guides read: " + brain.guides.pages.size() + " pages from " + brain.guides.perMod.size() + " mods")))
            .then(Commands.literal("guides").then(Commands.argument("question", StringArgumentType.greedyString()).executes(c -> {
                var l = brain.guides.search(StringArgumentType.getString(c, "question"), 3);
                for (var p : l) tell(c.getSource(), "[" + p.mod() + ", " + p.title() + "] " + p.text());
                return l.isEmpty() ? tell(c.getSource(), "Nothing about that in the guides.") : l.size();
            })))
            .then(Commands.literal("lookup").then(Commands.argument("name", StringArgumentType.greedyString()).executes(c -> {
                String q = StringArgumentType.getString(c, "name");
                brain.web.lookup(q, false).thenAccept(l -> onServer(() -> {
                    if (l.isEmpty()) tell(c.getSource(), "Found nothing online about " + q + ".");
                    for (var h : l) tell(c.getSource(), "[" + h.source() + ", " + h.title() + "] " + h.text().substring(0, Math.min(300, h.text().length())));
                }));
                return 1;
            })))
            .then(Commands.literal("study").executes(c -> tell(c.getSource(), brain.cram())))
            .then(Commands.literal("forget").executes(c -> { brain.memory.facts.clear(); brain.memory.diary.clear(); brain.memory.chat.clear(); brain.memory.save(); return tell(c.getSource(), "Vincent forgot your conversations."); }))
            .then(Commands.literal("brain").executes(c -> { brain.check(c.getSource().getPlayer()); return tell(c.getSource(), "Checking Ollama..."); })
                .then(Commands.literal("model").then(Commands.argument("name", StringArgumentType.greedyString()).executes(c -> {
                    MODEL.set(StringArgumentType.getString(c, "name").trim());
                    if (c.getSource().getPlayer() != null) brain.download(c.getSource().getPlayer());
                    return 1;
                })))
                .then(Commands.literal("download").executes(c -> { if (c.getSource().getPlayer() != null) brain.download(c.getSource().getPlayer()); return 1; }))));
    }

    private static int tell(CommandSourceStack s, String text) { s.sendSuccess(() -> Component.literal(text), false); return 1; }
}
