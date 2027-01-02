package nl.ascension;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(Ascension.ID)
public final class Ascension {
    public static final String ID = "tenrings_ascension";

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    public static final RegistryObject<Item> GONG = ITEMS.register("celestial_gong", GongItem::new), HEART = ITEMS.register("first_heart", HeartItem::new);
    public static final List<RegistryObject<Item>> RINGS = new ArrayList<>();
    public static final List<RegistryObject<Item>> EGGS = new ArrayList<>();
    public static final List<RegistryObject<EntityType<RingGuardian>>> GUARDIANS = new ArrayList<>();
    public static final RegistryObject<EntityType<RingProjectile>> PROJECTILE = ENTITIES.register("flying_ring", () ->
        EntityType.Builder.<RingProjectile>of(RingProjectile::new, MobCategory.MISC).sized(1.2F, 0.6F).clientTrackingRange(8).updateInterval(1).fireImmune().build("flying_ring"));

    public static final RegistryObject<SoundEvent> CHARGE = sound("charge"), IMPACT = sound("impact"), WHIRL = sound("whirl"),
        BEAM = sound("beam"), CHIME = sound("chime"), STOP = sound("time_stop"), SLASH = sound("slash"), FUSION = sound("fusion"), ASCEND = sound("ascend");

    static {
        for (RingType ring : RingType.BOSSES) {
            if (ring != RingType.FIRST) RINGS.add(ITEMS.register("ring_" + ring.id(), () -> new RingItem(ring)));
            RegistryObject<EntityType<RingGuardian>> type = ENTITIES.register("guardian_" + ring.id(), () ->
                EntityType.Builder.<RingGuardian>of((t, l) -> new RingGuardian(t, l, ring), MobCategory.MONSTER)
                    .sized(0.8F * ring.scale, 2.1F * ring.scale).clientTrackingRange(10).fireImmune().build("guardian_" + ring.id()));
            GUARDIANS.add(type);
            if (ring != RingType.FIRST) EGGS.add(ITEMS.register("guardian_" + ring.id() + "_spawn_egg", () -> new ForgeSpawnEggItem(type, 0x1B1B22, ring.colorA, new Item.Properties())));
        }
        TABS.register("main", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup." + ID))
            .icon(() -> GONG.get().getDefaultInstance()).displayItems((p, out) -> {
                out.accept(GONG.get());
                RINGS.forEach(r -> out.accept(r.get()));
                out.accept(HEART.get());
                EGGS.forEach(r -> out.accept(r.get()));
            }).build());
    }

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createFixedRangeEvent(id(name), 96));
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(ID, path);
    }

    public Ascension() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        TABS.register(bus);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SERVER);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, Config.CLIENT);
        Net.register();
        bus.addListener(Ascension::attributes);
        MinecraftForge.EVENT_BUS.addListener(Ascension::commands);
    }

    private static void attributes(EntityAttributeCreationEvent e) {
        for (RingType ring : RingType.BOSSES) {
            e.put(GUARDIANS.get(ring.boss()).get(), Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, ring.health).add(Attributes.ATTACK_DAMAGE, ring.damage)
                .add(Attributes.MOVEMENT_SPEED, ring == RingType.STONE ? 0.27 : 0.32).add(Attributes.FOLLOW_RANGE, 64)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.ARMOR, 4 + ring.boss()).build());
        }
    }

    private static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("ascension").requires(s -> s.hasPermission(2))
            .then(Commands.literal("rings").then(Commands.argument("aantal", IntegerArgumentType.integer(0, 10))
                .executes(c -> set(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "aantal")))
                .then(Commands.argument("speler", EntityArgument.player())
                    .executes(c -> set(EntityArgument.getPlayer(c, "speler"), IntegerArgumentType.getInteger(c, "aantal"))))))
            .then(Commands.literal("levels").then(Commands.argument("level", IntegerArgumentType.integer(1, Levels.MAX)).executes(c -> {
                int level = IntegerArgumentType.getInteger(c, "level");
                Progress.setLevels(c.getSource().getPlayerOrException(), level);
                c.getSource().sendSystemMessage(Component.translatable("ascension.command.levels", level));
                return level;
            })))
            .then(Commands.literal("form").executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                Progress.set(p, 10);
                Progress.unlockForm(p);
                p.sendSystemMessage(Component.translatable("ascension.form.unlocked", Component.keybind("key.ascension.form")));
                return 1;
            }))
            .then(Commands.literal("cooldowns").executes(c -> {
                Progress.resetCooldowns(c.getSource().getPlayerOrException());
                return 1;
            })));
    }

    private static int set(ServerPlayer p, int count) {
        Progress.set(p, count);
        p.sendSystemMessage(Component.translatable("ascension.command.rings", count));
        return count;
    }
}
