package nl.ascension.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import nl.ascension.RingGuardian;
import nl.ascension.RingType;

/** Skelet van een bewaker. De vorm komt uit guardians/<ring>.json, de beweging uit keyframes hieronder. */
final class GuardianModel extends EntityModel<RingGuardian> {
    private static final Map<RingType, JsonArray> SHAPES = new HashMap<>();
    private final ModelPart root;
    private final Map<String, ModelPart> bones = new HashMap<>();
    private final boolean floats;
    /** Extra hoogte en voorwaartse helling voor de renderer. */
    float height, lean;

    private static JsonArray shape(RingType ring) {
        return SHAPES.computeIfAbsent(ring, r -> {
            try (var in = new InputStreamReader(GuardianModel.class.getResourceAsStream("/assets/tenrings_ascension/guardians/" + r.id() + ".json"), StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(in).getAsJsonArray();
            } catch (Exception e) {
                throw new IllegalStateException("Model van bewaker " + r.id() + " ontbreekt", e);
            }
        });
    }

    static LayerDefinition layer(RingType ring) {
        MeshDefinition mesh = new MeshDefinition();
        Map<String, PartDefinition> made = new HashMap<>();
        for (var el : shape(ring)) {
            JsonObject b = el.getAsJsonObject();
            CubeListBuilder cubes = CubeListBuilder.create();
            for (var c : b.getAsJsonArray("cubes")) {
                JsonArray x = c.getAsJsonObject().getAsJsonArray("box"), uv = c.getAsJsonObject().getAsJsonArray("uv");
                cubes.texOffs(uv.get(0).getAsInt(), uv.get(1).getAsInt()).addBox(f(x, 0), f(x, 1), f(x, 2), f(x, 3), f(x, 4), f(x, 5), new CubeDeformation(c.getAsJsonObject().get("grow").getAsFloat()));
            }
            JsonArray p = b.getAsJsonArray("pivot"), r = b.getAsJsonArray("rot");
            PartDefinition parent = b.get("parent").isJsonNull() ? mesh.getRoot() : made.get(b.get("parent").getAsString());
            String name = b.get("name").getAsString();
            made.put(name, parent.addOrReplaceChild(name, cubes, PartPose.offsetAndRotation(f(p, 0), f(p, 1), f(p, 2), f(r, 0), f(r, 1), f(r, 2))));
        }
        return LayerDefinition.create(mesh, 256, 256);
    }

    private static float f(JsonArray a, int i) {
        return a.get(i).getAsFloat();
    }

    GuardianModel(ModelPart root, RingType ring) {
        this.root = root;
        Map<String, String> parents = new HashMap<>();
        for (var el : shape(ring)) {
            JsonObject b = el.getAsJsonObject();
            String name = b.get("name").getAsString();
            ModelPart up = b.get("parent").isJsonNull() ? root : bones.get(b.get("parent").getAsString());
            bones.put(name, up.getChild(name));
        }
        this.floats = ring == RingType.VOID || ring == RingType.FROST || ring == RingType.ETERNITY || ring == RingType.FIRST;
    }

    // tijd, romp x/y, hoofd x, r-arm x/y/z, r-onderarm x, l-arm x/y/z, l-onderarm x, r-been x, r-scheen x, l-been x, l-scheen x, hoogte
    private static final double[] REST = {0, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0};
    private static final double[][][] KEYS = {
        null,
        { // INTRO: neerkomen op één knie, langzaam oprichten
            {0, 20, 0, 20, -30, 0, 60, -20, -30, 0, -60, -20, -20, 30, 10, 20, 0}, {43, 20, 0, 20, -30, 0, 60, -20, -30, 0, -60, -20, -20, 30, 10, 20, 0}, {46, 48, 0, 10, -60, 0, 15, -40, 30, 0, -50, -20, -85, 88, 20, 62, -6},
            {53, 42, 0, 10, -55, 0, 15, -40, 25, 0, -45, -20, -85, 88, 20, 62, -6}, {60, -6, 0, -8, -20, 0, 35, -30, -20, 0, -35, -30, -6, 8, 4, 6, 0}, {64, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}},
        { // SLASH: twee zwaaien
            {0, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}, {7, -4, 45, 0, -120, 30, 60, -50, 20, 0, -40, -30, 25, 15, -25, 15, 0}, {11, 22, -50, 5, -60, -55, 0, -5, 35, 0, -45, -35, -30, 20, 30, 15, -1},
            {14, 20, -58, 5, -45, -70, 0, -10, 35, 0, -45, -35, -30, 20, 30, 15, -1}, {17, 10, -62, 0, -80, -60, 10, -40, 20, 0, -40, -30, 20, 15, -25, 15, 0}, {21, 24, 48, 5, -75, 45, 30, -5, 40, 0, -45, -35, -35, 20, 32, 15, -1}, {30, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}},
        { // SLAM: boven het hoofd en neer
            {0, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}, {13, -24, 0, -20, -190, 0, 12, -40, -190, 0, -12, -40, 10, 20, -10, 20, 5}, {16, -26, 0, -20, -195, 0, 12, -45, -195, 0, -12, -45, 10, 20, -10, 20, 6},
            {19, 52, 0, -20, -75, -10, 0, 0, -75, 10, 0, 0, -45, 55, 35, 40, -4}, {28, 48, 0, -15, -70, -10, 0, 0, -70, 10, 0, 0, -45, 55, 35, 40, -4}, {38, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}},
        { // THROW
            {0, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}, {9, -6, -45, 0, -20, 0, 20, -20, -95, -30, 0, -80, 20, 15, -25, 15, 0}, {13, 14, 40, 0, 20, 0, 30, -20, -95, 30, -10, 0, -25, 15, 25, 15, 0},
            {24, 12, 30, 0, 20, 0, 30, -20, -90, 25, -10, -5, -25, 15, 25, 15, 0}, {34, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}},
        { // DASH
            {0, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}, {8, 38, 30, -30, 40, 0, 30, -60, -40, 0, -10, -60, -50, 70, 20, 50, -5}, {10, 50, -20, -45, 65, 0, 25, -5, 55, 0, -25, -10, -30, 15, 55, 20, -2},
            {17, 46, -20, -40, 60, 0, 25, -5, 50, 0, -25, -10, -35, 15, 55, 20, -2}, {28, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}},
        { // PATTERN: hand de lucht in, dan naar de grond wijzen
            {0, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}, {11, -14, 0, -25, -165, 0, 25, -20, -40, 0, -40, -40, 5, 5, -8, 8, 2}, {15, 26, 0, -5, -60, -15, 10, 0, 20, 0, -45, -30, -25, 25, 20, 20, -1},
            {34, 22, 0, -5, -58, -15, 10, 0, 18, 0, -45, -30, -25, 25, 20, 20, -1}, {46, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}},
        { // ULTIMATE: zweeft met gespreide armen, laat op driekwart alles neerkomen
            {0, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}, {20, 18, 0, 25, -70, -35, 0, -50, -70, 35, 0, -50, 5, 15, -5, 20, 0}, {44, -16, 0, -28, -110, 0, 65, -20, -110, 0, -65, -20, 18, 25, 2, 30, 14},
            {76, -20, 0, -32, -160, 0, 35, -20, -160, 0, -35, -20, 20, 28, 4, 32, 18}, {84, 30, 0, 10, -50, 0, 20, 0, -50, 0, -20, 0, -20, 30, 20, 20, 6}, {112, 24, 0, 8, -50, 0, 20, 0, -50, 0, -20, 0, -20, 30, 20, 20, 4}, {128, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}},
        { // STAGGER: op de knie, dan een brul
            {0, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}, {8, 44, 0, 30, -20, 0, 10, -30, 10, 0, -10, -40, -80, 88, 15, 60, -6}, {24, 46, 0, 32, -30, -20, 5, -50, -10, 20, -5, -60, -80, 88, 15, 60, -6},
            {30, -26, 0, -38, 20, 0, 75, -35, 20, 0, -75, -35, -5, 10, 5, 10, 3}, {42, -22, 0, -34, 20, 0, 70, -35, 20, 0, -70, -35, -5, 10, 5, 10, 2}, {50, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}},
        { // BLINK: wegduiken, achter de prooi opduiken en doorhalen
            {0, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}, {6, 34, 50, -15, 35, 0, 35, -70, -45, 30, -15, -70, -40, 55, 25, 45, -4}, {12, -12, 55, 0, -165, 25, 45, -60, 30, 0, -45, -35, 30, 20, -25, 15, 1},
            {16, -16, 58, -5, -175, 25, 50, -65, 30, 0, -45, -35, 30, 20, -25, 15, 1}, {19, 34, -55, 5, -40, -65, 0, -5, 40, 0, -50, -30, -35, 25, 32, 20, -2}, {24, 30, -55, 5, -35, -65, 0, -8, 38, 0, -50, -30, -35, 25, 32, 20, -2}, {30, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}},
        { // PHASE: gebroken op de knie, opgetild door de ringen, en weer los
            {0, 30, 0, 20, 10, 0, 20, -30, 10, 0, -20, -30, -30, 40, 10, 30, -2}, {10, 46, 0, 36, -10, 0, 12, -20, -40, 20, 0, -70, -80, 88, 15, 60, -6}, {28, 46, 0, 36, -10, 0, 12, -20, -40, 20, 0, -70, -80, 88, 15, 60, -6},
            {50, 20, 0, 30, -60, -40, 10, -80, -60, 40, -10, -80, 10, 30, -10, 40, 14}, {58, 30, 0, 38, -70, -48, 10, -90, -70, 48, -10, -90, -30, 60, -40, 70, 16}, {63, -30, 0, -42, 20, 0, 80, -10, 20, 0, -80, -10, 12, 20, -4, 24, 18}, {82, -26, 0, -36, 15, 0, 72, -14, 15, 0, -72, -14, 10, 18, -4, 22, 14}, {100, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}},
    };
    private static final double[][] DEATH = {{0, 4, 0, 0, -12, 0, 10, -22, -8, 0, -10, -18, 4, 6, -6, 8, 0}, {12, 30, 10, 25, 0, 0, 15, -20, -40, 20, 0, -60, -80, 88, 15, 60, -6}, {40, 34, 0, 38, 10, 0, 12, -10, 10, 0, -12, -10, -80, 88, 15, 60, -6},
        {56, -30, 0, -45, 25, 0, 70, -10, 25, 0, -70, -10, 10, 20, -4, 22, 12}, {90, -32, 0, -48, 28, 0, 75, -10, 28, 0, -75, -10, 12, 22, -4, 24, 20}};

    private static double[] sample(double[][] keys, double t) {
        int i = 0;
        while (i < keys.length - 2 && t >= keys[i + 1][0]) i++;
        double k = Stage.s(keys[i][0], keys[i + 1][0], t);
        double[] r = new double[REST.length];
        for (int j = 0; j < r.length; j++) r[j] = Mth.lerp(k, keys[i][j], keys[i + 1][j]);
        return r;
    }

    private void set(String bone, double x, double y, double z) {
        ModelPart p = bones.get(bone);
        if (p == null) return;
        p.xRot = (float) Math.toRadians(x);
        p.yRot = (float) Math.toRadians(y);
        p.zRot = (float) Math.toRadians(z);
    }

    @Override
    public void setupAnim(RingGuardian e, float swing, float amount, float age, float headYaw, float headPitch) {
        bones.values().forEach(ModelPart::resetPose);
        float partial = age - e.tickCount, t = Casts.frozen >= 0 && e.action() != RingGuardian.Action.NONE ? Casts.frozen : e.actionAge + partial;
        RingGuardian.Action act = e.action();
        boolean idle = act == RingGuardian.Action.NONE && e.deathTime == 0;
        double[] v = e.deathTime > 0 ? sample(DEATH, e.deathTime + partial) : idle ? REST.clone() : sample(KEYS[act.ordinal()], t);
        double breath = Math.sin(age * .07);
        amount = Math.min(1, amount * 1.5F);
        if (idle) {
            double s = Math.sin(swing * .55), c = Math.cos(swing * .55);
            v[1] += 2 * breath + 12 * amount;
            v[2] += 8 * s * amount;
            v[4] += 3 * breath + 30 * s * amount;
            v[6] += 2 * breath;
            v[7] -= 15 * amount;
            v[8] -= 3 * breath + 30 * s * amount;
            v[10] -= 2 * breath;
            v[11] -= 15 * amount;
            v[12] += -38 * s * amount;
            v[13] += 30 * Math.max(0, c) * amount;
            v[14] += 38 * s * amount;
            v[15] += 30 * Math.max(0, -c) * amount;
        }
        set("body", v[1], v[2], 0);
        set("head", v[3] - v[1] * .8 + (idle ? headPitch : 0), idle ? Mth.clamp(headYaw, -50, 50) : -v[2] * .6, 0);
        set("r_arm", v[4] - v[1] * .5, v[5], v[6]);
        set("r_fore", v[7], 0, 0);
        set("l_arm", v[8] - v[1] * .5, v[9], v[10]);
        set("l_fore", v[11], 0, 0);
        set("r_leg", v[12], 0, 3);
        set("r_shin", v[13], 0, 0);
        set("l_leg", v[14], 0, -3);
        set("l_shin", v[15], 0, 0);
        // De heup zakt mee als de knieën buigen.
        height = (float) v[16] / 16 + (floats ? .28F + .08F * (float) breath : 0);
        lean = amount * 4;
        bones.forEach((name, p) -> {
            if (name.startsWith("sway") || name.equals("cape")) {
                float w = (float) Math.sin(age * .09 + name.hashCode() % 7);
                p.xRot += .05F * w + (name.equals("sway_front") ? (float) Math.toRadians(-Math.max(0, v[1]) * .8 + Math.min(v[12], v[14]) * .8) : .10F + .55F * amountOf(e) + (float) Math.toRadians(-v[1] * (name.startsWith("sway_r") ? .9 : .3)));
                p.zRot += .03F * w;
            } else if (name.equals("spin")) {
                p.zRot = age * (e.enraged() ? .06F : .018F);
            } else if (name.equals("spin2")) {
                p.zRot = -age * (e.enraged() ? .05F : .012F);
            } else if (name.startsWith("float")) {
                p.y += Math.sin(age * .1 + name.charAt(5)) * .6F;
                p.zRot += .04F * (float) Math.sin(age * .06 + name.charAt(5));
            } else if (name.endsWith("arm2")) {
                p.xRot += .25F * (float) Math.sin(age * .06 + name.charAt(0)) - .4F;
            }
        });
    }

    private static float amountOf(RingGuardian e) {
        return Math.min(1, e.walkAnimation.speed());
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer out, int light, int overlay, float r, float g, float b, float a) {
        root.render(pose, out, light, overlay, r, g, b, a);
    }
}
