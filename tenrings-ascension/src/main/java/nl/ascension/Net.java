package nl.ascension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Net {
    private static final String VERSION = "2";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(Ascension.id("main"), () -> VERSION, VERSION::equals, VERSION::equals);

    /** Extra scènes naast de skills (die hebben het nummer van hun RingType). */
    public static final int ABSORB = 40, DESCEND = 41, DEFEAT = 42, TRANSFORM = 43, PHASE = 44, LEVEL = 45;

    private Net() {}

    static void register() {
        client(0, Rings.class, Rings::encode, Rings::new);
        client(1, Cooldown.class, Cooldown::encode, Cooldown::new);
        client(2, Scene.class, Scene::encode, Scene::new);
        client(3, Stop.class, Stop::encode, Stop::new);
        client(4, Zones.class, Zones::encode, Zones::new);
        client(6, Combo.class, Combo::encode, Combo::new);
        client(7, Form.class, Form::encode, Form::new);
        CHANNEL.registerMessage(5, Use.class, Use::encode, Use::new, (m, c) -> {
            c.get().enqueueWork(() -> {
                ServerPlayer p = c.get().getSender();
                if (p == null) return;
                if (m.ring == Progress.FORM_SLOT) Ascended.toggle(p);
                else if (m.ring >= 0 && m.ring < 10) SkillCast.request(p, RingType.ALL[m.ring]);
            });
            c.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    private static <T> void client(int id, Class<T> type, BiConsumer<T, FriendlyByteBuf> enc, Function<FriendlyByteBuf, T> dec) {
        CHANNEL.registerMessage(id, type, enc, dec, (m, c) -> {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> nl.ascension.client.Casts.receive(m)));
            c.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    static void to(ServerPlayer p, Object msg) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), msg);
    }

    static void toTracking(Entity e, Object msg) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> e), msg);
    }

    static void near(ServerLevel level, Vec3 at, Object msg) {
        CHANNEL.send(PacketDistributor.NEAR.with(PacketDistributor.TargetPoint.p(at.x, at.y, at.z, 192, level.dimension())), msg);
    }

    public static void cast(int ring) {
        CHANNEL.sendToServer(new Use(ring));
    }

    private static void vec(FriendlyByteBuf b, Vec3 v) {
        b.writeDouble(v.x).writeDouble(v.y).writeDouble(v.z);
    }

    private static Vec3 vec(FriendlyByteBuf b) {
        return new Vec3(b.readDouble(), b.readDouble(), b.readDouble());
    }

    /** Stand van een speler: aantal ringen, ervaring per ring en of de Ascended-vorm verdiend is. */
    public record Rings(int entity, int count, int[] xp, boolean form) {
        Rings(FriendlyByteBuf b) { this(b.readVarInt(), b.readByte(), b.readVarIntArray(10), b.readBoolean()); }
        void encode(FriendlyByteBuf b) { b.writeVarInt(entity).writeByte(count); b.writeVarIntArray(xp); b.writeBoolean(form); }
    }

    /** Zolang dit loopt geeft de partner van deze ring een combo. */
    public record Combo(int ring, int ticks) {
        Combo(FriendlyByteBuf b) { this(b.readByte(), b.readVarInt()); }
        void encode(FriendlyByteBuf b) { b.writeByte(ring); b.writeVarInt(ticks); }
    }

    /** Resterende en totale tijd van de Ascended-vorm; 0 = gewoon. */
    public record Form(int entity, int ticks, int total) {
        Form(FriendlyByteBuf b) { this(b.readVarInt(), b.readVarInt(), b.readVarInt()); }
        void encode(FriendlyByteBuf b) { b.writeVarInt(entity).writeVarInt(ticks).writeVarInt(total); }
    }

    public record Cooldown(int ring, int ticks) {
        Cooldown(FriendlyByteBuf b) { this(b.readByte(), b.readVarInt()); }
        void encode(FriendlyByteBuf b) { b.writeByte(ring); b.writeVarInt(ticks); }
    }

    /** scene onder ABSORB = skill van dat RingType. level 5 = de meesterversie. */
    public record Scene(int id, int scene, int ring, int caster, int level, Vec3 origin, Vec3 target) {
        Scene(FriendlyByteBuf b) { this(b.readInt(), b.readByte(), b.readByte(), b.readVarInt(), b.readByte(), vec(b), vec(b)); }
        void encode(FriendlyByteBuf b) {
            b.writeInt(id).writeByte(scene).writeByte(ring);
            b.writeVarInt(caster).writeByte(level);
            vec(b, origin);
            vec(b, target);
        }
    }

    public record Stop(int id) {
        Stop(FriendlyByteBuf b) { this(b.readInt()); }
        void encode(FriendlyByteBuf b) { b.writeInt(id); }
    }

    public record Zone(Vec3 at, float radius, int delay) {}

    public record Zones(int ring, List<Zone> zones) {
        Zones(FriendlyByteBuf b) {
            this(b.readByte(), b.readCollection(ArrayList::new, x -> new Zone(vec(x), x.readFloat(), x.readVarInt())));
        }
        void encode(FriendlyByteBuf b) {
            b.writeByte(ring);
            b.writeCollection(zones, (x, z) -> { vec(x, z.at); x.writeFloat(z.radius); x.writeVarInt(z.delay); });
        }
    }

    /** ring 0..9 = skill, 10 = Ascended-vorm. */
    public record Use(int ring) {
        Use(FriendlyByteBuf b) { this(b.readByte()); }
        void encode(FriendlyByteBuf b) { b.writeByte(ring); }
    }
}
