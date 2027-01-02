package nl.ascension.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import nl.ascension.Ascension;
import nl.ascension.RingGuardian;
import nl.ascension.RingProjectile;
import nl.ascension.RingType;

@Mod.EventBusSubscriber(modid = Ascension.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class Renderers {
    private static final Map<RingType, ModelLayerLocation> LAYERS = new EnumMap<>(RingType.class);

    static {
        for (RingType r : RingType.BOSSES) LAYERS.put(r, new ModelLayerLocation(Ascension.id("guardian_" + r.id()), "main"));
    }

    private Renderers() {}

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        for (RingType r : RingType.BOSSES) e.registerLayerDefinition(LAYERS.get(r), () -> GuardianModel.layer(r));
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        for (RingType r : RingType.BOSSES) e.registerEntityRenderer(Ascension.GUARDIANS.get(r.boss()).get(), c -> new Guardian(c, r));
        e.registerEntityRenderer(Ascension.PROJECTILE.get(), Nothing::new);
    }

    @SubscribeEvent
    public static void players(EntityRenderersEvent.AddLayers e) {
        for (String skin : e.getSkins()) {
            LivingEntityRenderer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> r = e.getSkin(skin);
            if (r != null) r.addLayer(new Bracelets(r));
        }
    }

    /** De ringprojectielen worden in Casts getekend. */
    private static final class Nothing extends EntityRenderer<RingProjectile> {
        Nothing(EntityRendererProvider.Context c) {
            super(c);
        }

        @Override
        public ResourceLocation getTextureLocation(RingProjectile e) {
            return Ascension.id("textures/entity/storm.png");
        }
    }

    private static final class Guardian extends MobRenderer<RingGuardian, GuardianModel> {
        private final ResourceLocation skin;
        private final RingType ring;

        Guardian(EntityRendererProvider.Context c, RingType ring) {
            super(c, new GuardianModel(c.bakeLayer(LAYERS.get(ring)), ring), .55F * ring.scale);
            this.ring = ring;
            this.skin = Ascension.id("textures/entity/" + ring.id() + ".png");
            ResourceLocation glow = Ascension.id("textures/entity/" + ring.id() + "_glow.png");
            addLayer(new RenderLayer<>(this) {
                @Override
                public void render(PoseStack pose, MultiBufferSource buf, int light, RingGuardian e, float a, float b, float partial, float d, float f, float g) {
                    float k = e.hurtTime > 0 ? 1 : .8F + .2F * Mth.sin((e.tickCount + partial) * .12F);
                    getParentModel().renderToBuffer(pose, buf.getBuffer(RenderType.eyes(glow)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, k, k, k, 1);
                }
            });
        }

        @Override
        public void render(RingGuardian e, float yaw, float partial, PoseStack pose, MultiBufferSource buf, int light) {
            float t = Casts.frozen >= 0 ? Casts.frozen : e.actionAge + partial;
            boolean intro = e.action() == RingGuardian.Action.INTRO;
            if (intro && t < 30) return; // nog achter de poort
            if (e.deathTime > 62) return; // opgelost in licht
            boolean blink = e.action() == RingGuardian.Action.BLINK && t > 6 && t < 12;
            if (blink) {
                halo(e, partial, .02);
                return;
            }
            pose.pushPose();
            if (intro && t < 44) pose.translate(0, 27 * (1 - Stage.in((t - 30) / 14)), 0);
            super.render(e, yaw, partial, pose, buf, Math.max(light, LightTexture.pack(6, 0)));
            pose.popPose();
            halo(e, partial, e.action() == RingGuardian.Action.BLINK ? Math.max(Stage.s(6, 2, t), Stage.s(11, 17, t)) : 1);
        }

        /** Ringen die om de bewaker zweven: zoveel als zijn rang. */
        private void halo(RingGuardian e, float partial, double size) {
            if (!Casts.collecting()) return;
            if (e.first()) {
                crown(e, partial, size);
                return;
            }
            Fx fx = Casts.FX;
            float age = e.tickCount + partial;
            Vec3 at = e.getPosition(partial);
            double s = ring.scale, rage = e.enraged() ? 1 : 0;
            int n = ring.ordinal() + 1;
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n + age * (.03 + .03 * rage), y = s * (1.1 + .5 * Math.sin(a * 2 + age * .02));
                fx.ring(ring.colorA, ring.colorB, at.add(Math.cos(a) * s * 1.25, y, Math.sin(a) * s * 1.25), .24 * s, .034 * s, 1.4 + rage).ry(-a).rz(Math.PI / 2 - .3).ry(age * .1);
            }
            if (rage > 0) fx.sparks(Fx.RISE, ring.colorA, ring.colorB, at, 160, .04).p(.9 * s, 2.6 * s, .014, 0).seed(e.getId());
            fx.light(at.add(0, 1.4 * s, 0), 7 * s, ring.colorA, .55 + .5 * rage);
        }

        /** De Eerste Drager: alle tien de ringen als zonnekroon achter de rug; het actieve element licht op. */
        private void crown(RingGuardian e, float partial, double size) {
            Fx fx = Casts.FX;
            float age = e.tickCount + partial;
            double yaw = Math.toRadians(Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot)), sc = ring.scale;
            Vec3 front = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), side = new Vec3(-front.z, 0, front.x), at = e.getPosition(partial);
            int phase = e.phase();
            RingType now = e.element();
            Vec3 mid = at.add(0, 1.75 * sc + getModel().height * sc * .6, 0).subtract(front.scale(.62 * sc));
            double wide = 1.28 * sc * size;
            for (int i = 0; i < 10; i++) {
                RingType r = RingType.ALL[i];
                double a = i * Math.PI / 5 + age * (.012 + .008 * phase), live = r == now ? 1 : 0;
                Vec3 p = mid.add(side.scale(Math.cos(a) * wide)).add(0, Math.sin(a) * wide, 0);
                fx.ring(r.colorA, r.colorB, p, (.21 + .11 * live) * sc * (.3 + .7 * size), .03 * sc, 1.5 + 1.6 * live).along(front).ry(age * .1).alpha(size);
                if (live > 0) fx.glow(r.colorA, r.colorB, p, .7 * sc, 2).alpha(.8 * size);
            }
            fx.ring(ring.colorA, ring.colorB, mid, wide, .022 * sc, 2).along(front).alpha(size);
            fx.draw(Fx.DISC, Fx.RUNE, now.colorA, now.colorB, mid.subtract(front.scale(.08))).pr(1).along(front).ry(-age * .01).scale(wide * .93).alpha(.5 * size);
            if (size < .9) fx.sparks(Fx.BURST, now.colorA, now.colorB, at.add(0, 1.2 * sc, 0), 400, .05).p(6, 2, 0, 0).pr(1 - size).seed(3);
            if (phase > 1) {
                fx.sparks(Fx.RISE, now.colorA, now.colorB, at, 260, .05).p(1.2 * sc, 3.2 * sc, .014, 0).seed(4).alpha(size);
                for (int i = 0; i < 3; i++) { // linten van het actieve element
                    java.util.List<Vec3> w = new java.util.ArrayList<>();
                    for (int j = 0; j < 9; j++) {
                        double b = age * .09 + i * 2.09 - j * .28;
                        w.add(at.add(Math.cos(b) * 1.15 * sc, sc * (.25 + i * .5 + .12 * j), Math.sin(b) * 1.15 * sc));
                    }
                    fx.ribbon(now.colorA, now.colorB, w, .09 * sc, .01).alpha(.9 * size);
                }
            }
            double near = Mth.clamp(1.4 - at.distanceTo(fx.cam) / 40, 0, 1);
            fx.dark = Math.max(fx.dark, (float) ((phase - 1) * .16 * near));
            if (phase == 3) Stage.wings(fx, at.add(0, 1.5 * sc + getModel().height * sc, 0).subtract(front.scale(.3 * sc)), front.scale(-1), side, 3.1 * sc, size, Math.sin(age * .1), now.colorA, ring.colorA, 1.1 * size);
            fx.light(at.add(0, 1.6 * sc, 0), 9 * sc, now.colorA, (.6 + .2 * phase) * size);
        }

        @Override
        protected void scale(RingGuardian e, PoseStack pose, float partial) {
            pose.scale(ring.scale, ring.scale, ring.scale);
        }

        @Override
        protected void setupRotations(RingGuardian e, PoseStack pose, float bob, float yaw, float partial) {
            pose.mulPose(Axis.YP.rotationDegrees(180 - yaw));
            pose.translate(0, getModel().height * ring.scale, 0);
            pose.mulPose(Axis.XP.rotationDegrees(-getModel().lean));
        }

        @Override
        protected boolean shouldShowName(RingGuardian e) {
            return false;
        }

        @Override
        public boolean shouldRender(RingGuardian e, net.minecraft.client.renderer.culling.Frustum f, double x, double y, double z) {
            return e.action() == RingGuardian.Action.INTRO || super.shouldRender(e, f, x, y, z);
        }

        @Override
        public ResourceLocation getTextureLocation(RingGuardian e) {
            return skin;
        }
    }

    /** De opgenomen ringen om de onderarmen van de speler, vijf per arm. */
    private static final class Bracelets extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Bracelets(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buf, int light, AbstractClientPlayer p, float a, float b, float partial, float age, float d, float f) {
            int n = Casts.rings(p);
            if (n == 0 || p.isInvisible() || !Casts.collecting()) return;
            Casts.Active act = Casts.of(p);
            if (act != null && act.skill()) { // tijdens een skill zijn ze van de armen af
                float t = Casts.time(act, partial);
                if (t > 4 && t < act.length - 8) return;
            }
            for (int i = 0; i < n; i++) {
                boolean right = i % 2 == 0;
                ModelPart arm = right ? getParentModel().rightArm : getParentModel().leftArm;
                pose.pushPose();
                arm.translateAndRotate(pose);
                pose.translate((right ? -1 : 1) / 16F, .58F - (i / 2) * .085F, 0);
                RingType r = RingType.of(i);
                Fx.Draw q = Casts.FX.ring(r.colorA, r.colorB, Casts.FX.cam, .172, .025, .55);
                q.m.set(Casts.world(pose.last().pose()));
                q.ry(age * .03 * (right ? 1 : -1));
                pose.popPose();
            }
        }
    }
}
