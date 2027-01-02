package nl.ascension.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import nl.ascension.Config;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL32C;

/** Verzamelt per frame alle effecten en tekent ze in één keer over de wereld. */
final class Fx {
    // Materialen uit fx.fsh
    static final int METAL = 0, ENERGY = 1, SHOCK = 2, SHIELD = 3, FIRE = 4, ICE = 5, ROCK = 6, RIBBON = 7, GLOW = 8, VOID = 9, ACCRETION = 10,
        RUNE = 11, SMOKE = 12, WATER = 13, DOME = 14, WIND = 15, CUT = 16, SCALES = 17, AURORA = 18, CORONA = 19, FIRESPIN = 20;
    // Vormen
    static final int TORUS = 0, TUBE = 1, DISC = 2, SPHERE = 3, QUAD = 4, WAVE = 5, SHARD = 6, STONE = 7, ARC = 8, BLOCK = 9;
    // Deeltjesbewegingen uit spark.vsh
    static final int BURST = 0, INFLOW = 1, TWISTER = 2, RISE = 3, RAIN = 4, SPREAD = 5, STREAM = 6;
    private static final int MAX_SPARKS = 3000;

    static final class Draw {
        int mesh, mode, a, b, sparks = -1, count = MAX_SPARKS;
        float alpha = 1, pr, seed, size = .05F, p0, p1, p2, p3;
        final Matrix4f m = new Matrix4f();
        Gl.Build custom;
        double scaleLater = 1;

        Draw p(double a, double b, double c, double d) { p0 = (float) a; p1 = (float) b; p2 = (float) c; p3 = (float) d; return this; }
        Draw material(int m) { mode = m; return this; }
        Draw pr(double v) { pr = (float) v; return this; }
        Draw alpha(double v) { alpha = (float) v; return this; }
        Draw seed(double v) { seed = (float) v; return this; }
        Draw size(double v) { size = (float) v; return this; }
        Draw count(int n) { count = n; return this; }
        Draw move(double x, double y, double z) { m.translate((float) x, (float) y, (float) z); return this; }
        Draw scale(double s) { m.scale((float) s); return this; }
        Draw scale(double x, double y, double z) { m.scale((float) x, (float) y, (float) z); return this; }
        Draw rx(double a) { m.rotateX((float) a); return this; }
        Draw ry(double a) { m.rotateY((float) a); return this; }
        Draw rz(double a) { m.rotateZ((float) a); return this; }
        /** Draait de Y-as naar deze richting. */
        Draw along(Vec3 d) {
            Vector3f to = new Vector3f((float) d.x, (float) d.y, (float) d.z);
            if (to.lengthSquared() > 1e-8F) m.rotate(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), to.normalize()));
            return this;
        }
        boolean solid() { return sparks < 0 && (mode == METAL || mode == ICE || mode == ROCK || mode == VOID || mode == SCALES); }
    }

    private final List<Draw> draws = new ArrayList<>();
    final List<float[]> lightPos = Gl.list(), lightCol = Gl.list(), wavePos = Gl.list(), waveCol = Gl.list(), zonePos = Gl.list(), zoneCol = Gl.list(), groundPos = Gl.list(), groundCol = Gl.list();

    Vec3 cam = Vec3.ZERO;
    final Matrix4f view = new Matrix4f(), proj = new Matrix4f(), vp = new Matrix4f();
    float time, day = 1;

    // Beeldeffecten, elk frame opnieuw gevuld
    int flashColor, tintColor;
    float flash, tint, desat, chroma, vignette, bars, dark, shake, radial, lensRadius, lensPower;
    Vec3 radialAt, lensAt;

    private Gl.Program fx, spark, bloom, light, post;
    private Gl.Mesh[] meshes;
    private Gl.Mesh sparkMesh, stream, screen;
    private final Gl.Target target = new Gl.Target(), copy = new Gl.Target(), lit = new Gl.Target();
    private final Gl.Target[] chain = {new Gl.Target(), new Gl.Target(), new Gl.Target(), new Gl.Target(), new Gl.Target()};
    private int depth, dw, dh;
    private boolean broken;

    void clear() {
        draws.clear();
        for (List<float[]> l : List.of(lightPos, lightCol, wavePos, waveCol, zonePos, zoneCol, groundPos, groundCol)) l.clear();
        flash = tint = desat = chroma = vignette = bars = dark = shake = radial = lensPower = 0;
        radialAt = lensAt = null;
    }

    boolean idle() {
        return draws.isEmpty() && zonePos.isEmpty() && wavePos.isEmpty() && lightPos.isEmpty() && groundPos.isEmpty()
            && flash < .003F && tint < .003F && desat < .003F && vignette < .003F && bars < .0005F && dark < .003F;
    }

    Draw draw(int mesh, int mode, int a, int b, Vec3 at) {
        Draw d = new Draw();
        d.mesh = mesh;
        d.mode = mode;
        d.a = a;
        d.b = b;
        d.m.translation((float) (at.x - cam.x), (float) (at.y - cam.y), (float) (at.z - cam.z));
        draws.add(d);
        return d;
    }

    Draw sparks(int kind, int a, int b, Vec3 at, int count, double size) {
        Draw d = draw(0, 0, a, b, at);
        d.sparks = kind;
        d.count = Math.min(MAX_SPARKS, count);
        d.size = (float) size;
        return d;
    }

    /** Ring met dikte thick (absoluut) en gloed. De as is Y tot je hem draait. */
    Draw ring(int a, int b, Vec3 at, double radius, double thick, double glow) {
        Draw d = draw(TORUS, METAL, a, b, at);
        d.p0 = (float) (thick / Math.max(radius, .001));
        d.p1 = (float) glow;
        d.scaleLater = radius;
        return d;
    }

    Draw glow(int a, int b, Vec3 at, double size, double rays) {
        Draw d = draw(QUAD, GLOW, a, b, at);
        d.p1 = (float) rays;
        d.m.mul(new Matrix4f(view).invert().setTranslation(0, 0, 0));
        d.m.scale((float) size);
        return d;
    }

    Draw smoke(int a, int b, Vec3 at, double size, double seed) {
        Draw d = draw(QUAD, SMOKE, a, b, at);
        d.m.mul(new Matrix4f(view).invert().setTranslation(0, 0, 0));
        d.m.scale((float) size);
        d.seed = (float) seed;
        return d;
    }

    /** Lint langs punten, altijd met de brede kant naar de camera. */
    Draw ribbon(int a, int b, List<Vec3> pts, double w0, double w1) {
        Draw d = draw(0, RIBBON, a, b, cam);
        d.p1 = 6;
        d.p2 = .15F;
        Gl.Build g = new Gl.Build();
        int n = pts.size();
        Vector3f[] l = new Vector3f[n], r = new Vector3f[n];
        for (int i = 0; i < n; i++) {
            Vec3 p = pts.get(i).subtract(cam), t = pts.get(Math.min(n - 1, i + 1)).subtract(pts.get(Math.max(0, i - 1)));
            double w = Mth.lerp(i / (double) Math.max(1, n - 1), w0, w1);
            Vec3 s = t.cross(p).normalize().scale(w);
            l[i] = p.subtract(s).toVector3f();
            r[i] = p.add(s).toVector3f();
        }
        for (int i = 0; i + 1 < n; i++) {
            float u = i / (n - 1F), v = (i + 1) / (n - 1F);
            put(g, l[i], u, 0); put(g, r[i], u, 1); put(g, r[i + 1], v, 1);
            put(g, l[i], u, 0); put(g, r[i + 1], v, 1); put(g, l[i + 1], v, 0);
        }
        d.custom = g;
        return d;
    }

    private static void put(Gl.Build g, Vector3f p, float u, float v) {
        g.v(p.x, p.y, p.z, 0, 1, 0, u, v);
    }

    /** Bliksemschicht met vertakkingen; verspringt zes keer per seconde. */
    void bolt(int a, int b, Vec3 from, Vec3 to, double width, double chaos, long seed, double alpha) {
        if (alpha <= .01) return;
        Random r = new Random(seed * 7919 + (long) (time / 3));
        bolt(a, b, from, to, width, chaos, r, alpha, 2);
    }

    private void bolt(int a, int b, Vec3 from, Vec3 to, double width, double chaos, Random r, double alpha, int depth) {
        int n = 14;
        List<Vec3> pts = new ArrayList<>();
        Vec3 d = to.subtract(from);
        double amp = d.length() * chaos;
        for (int i = 0; i <= n; i++) {
            double k = i / (double) n, e = Math.sin(k * Math.PI) * .8 + .2;
            Vec3 p = from.add(d.scale(k));
            if (i > 0 && i < n) p = p.add((r.nextDouble() - .5) * amp * e, (r.nextDouble() - .5) * amp * e * .5, (r.nextDouble() - .5) * amp * e);
            pts.add(p);
            if (depth > 0 && i > 2 && i < n - 1 && r.nextInt(4) == 0) {
                Vec3 side = d.normalize().scale(d.length() * .22).add((r.nextDouble() - .5) * amp * 2.4, (r.nextDouble() - .5) * amp, (r.nextDouble() - .5) * amp * 2.4);
                bolt(a, b, p, p.add(side), width * .5, chaos * 1.2, r, alpha * .7, depth - 1);
            }
        }
        ribbon(a, b, pts, width, width * .6).alpha(alpha);
    }

    void light(Vec3 at, double radius, int color, double power) {
        if (lightPos.size() >= 10 || power <= .01) return;
        lightPos.add(rel(at, radius));
        lightCol.add(new float[] {Gl.lin(color >> 16) * (float) power, Gl.lin(color >> 8) * (float) power, Gl.lin(color) * (float) power, 0});
    }

    /** Lichtgolf die over het landschap rolt. */
    void wave(Vec3 at, double radius, double width, int color, double power) {
        if (wavePos.size() >= 10 || power <= .01) return;
        wavePos.add(rel(at, radius));
        waveCol.add(new float[] {Gl.lin(color >> 16) * (float) power, Gl.lin(color >> 8) * (float) power, Gl.lin(color) * (float) power, (float) width});
    }

    void zone(Vec3 at, double radius, int color, double progress, double power) {
        if (zonePos.size() >= 40) return;
        zonePos.add(rel(at, radius));
        zoneCol.add(new float[] {Gl.lin(color >> 16) * (float) power, Gl.lin(color >> 8) * (float) power, Gl.lin(color) * (float) power, (float) progress});
    }

    static final int RIME = 0, CRACKS = 1, SIGIL = 2;

    void ground(Vec3 at, double radius, int kind, int color, double power) {
        if (groundPos.size() >= 4 || power <= .01 || radius < .1) return;
        groundPos.add(rel(at, radius));
        groundCol.add(new float[] {Gl.lin(color >> 16) * (float) power, Gl.lin(color >> 8) * (float) power, Gl.lin(color) * (float) power, kind});
    }

    private float[] rel(Vec3 at, double w) {
        return new float[] {(float) (at.x - cam.x), (float) (at.y - cam.y), (float) (at.z - cam.z), (float) w};
    }

    void flash(int color, double amount) {
        if (amount > flash) {
            flash = (float) Math.min(1, amount);
            flashColor = color;
        }
    }

    private float[] project(Vec3 at) {
        Vector4f p = new Vector4f((float) (at.x - cam.x), (float) (at.y - cam.y), (float) (at.z - cam.z), 1).mul(vp);
        return p.w < .1F ? null : new float[] {p.x / p.w * .5F + .5F, p.y / p.w * .5F + .5F, p.w};
    }

    private void init() throws Exception {
        fx = new Gl.Program("fx.vsh", "fx.fsh");
        spark = new Gl.Program("spark.vsh", "spark.fsh");
        bloom = new Gl.Program("screen.vsh", "bloom.fsh");
        light = new Gl.Program("screen.vsh", "light.fsh");
        post = new Gl.Program("screen.vsh", "final.fsh");
        meshes = new Gl.Mesh[] {Gl.torus(), Gl.tube(), Gl.disc(), Gl.sphere(), Gl.quad(), Gl.wave(), Gl.shard(), Gl.rock(), Gl.crescent(), Gl.block()};
        sparkMesh = Gl.sparks(MAX_SPARKS);
        stream = new Gl.Mesh();
        screen = new Gl.Mesh();
        screen.count = 3;
    }

    void reload() {
        for (Gl.Program p : new Gl.Program[] {fx, spark, bloom, light, post}) if (p != null) p.close();
        if (meshes != null) {
            for (Gl.Mesh m : meshes) m.close();
            sparkMesh.close();
            stream.close();
            screen.close();
        }
        meshes = null;
        broken = false;
    }

    void render(RenderTarget main) {
        if (broken || idle() || main.width < 1 || main.height < 1) return;
        try (Gl.Saved saved = new Gl.Saved()) {
            if (meshes == null) init();
            frame(main);
        } catch (Exception e) {
            broken = true;
            LogUtils.getLogger().error("Ten Rings: Ascension kan de effecten niet tekenen", e);
        }
    }

    private void frame(RenderTarget main) {
        int w = main.width, h = main.height;
        target.size(w, h);
        // Diepte van de wereld overnemen, zodat effecten achter bergen verdwijnen.
        GL32C.glActiveTexture(GL32C.GL_TEXTURE0);
        if (depth == 0 || dw != w || dh != h) {
            if (depth != 0) GL32C.glDeleteTextures(depth);
            depth = Gl.texture(GL32C.GL_DEPTH_COMPONENT24, dw = w, dh = h, GL32C.GL_DEPTH_COMPONENT, GL32C.GL_UNSIGNED_INT, GL32C.GL_NEAREST);
        }
        GL32C.glBindFramebuffer(GL32C.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GL32C.glBindTexture(GL32C.GL_TEXTURE_2D, depth);
        GL32C.glCopyTexSubImage2D(GL32C.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);

        target.bind();
        GL32C.glFramebufferTexture2D(GL32C.GL_FRAMEBUFFER, GL32C.GL_DEPTH_ATTACHMENT, GL32C.GL_TEXTURE_2D, depth, 0);
        GL32C.glDisable(GL32C.GL_SCISSOR_TEST);
        GL32C.glDisable(GL32C.GL_CULL_FACE);
        GL32C.glClearColor(0, 0, 0, 0);
        GL32C.glClear(GL32C.GL_COLOR_BUFFER_BIT);
        GL32C.glEnable(GL32C.GL_DEPTH_TEST);
        GL32C.glDepthFunc(GL32C.GL_LEQUAL);
        GL32C.glEnable(GL32C.GL_BLEND);
        GL32C.glBlendEquation(GL32C.GL_FUNC_ADD);
        GL32C.glBlendFunc(GL32C.GL_ONE, GL32C.GL_ONE_MINUS_SRC_ALPHA);
        pass(true);
        // Nu alleen nog licht en rook: wel dieptetest, niet schrijven.
        pass(false);
        GL32C.glFramebufferTexture2D(GL32C.GL_FRAMEBUFFER, GL32C.GL_DEPTH_ATTACHMENT, GL32C.GL_TEXTURE_2D, 0, 0);

        GL32C.glDisable(GL32C.GL_DEPTH_TEST);
        GL32C.glDepthMask(false);
        GL32C.glDisable(GL32C.GL_BLEND);
        boolean glowing = Config.BLOOM.get() && !draws.isEmpty();
        if (glowing) bloom(w, h);

        // Kopie van het beeld, zodat we eruit kunnen lezen terwijl we erin schrijven.
        copy.size(w, h);
        GL32C.glBindFramebuffer(GL32C.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GL32C.glBindTexture(GL32C.GL_TEXTURE_2D, copy.color);
        GL32C.glCopyTexSubImage2D(GL32C.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);
        float ratio = w / (float) h;
        lit.size(w, h);
        lit.bind();
        light.use();
        Gl.bind(0, copy.color);
        Gl.bind(1, depth);
        Gl.bind(2, target.color);
        light.set("Main", 0);
        light.set("Depth", 1);
        light.set("Fx", 2);
        light.set("Inv", new Matrix4f(vp).invert());
        light.set("T", time % 100000);
        light.set("Ratio", ratio);
        light.set("Desat", desat);
        light.set("Dark", dark);
        float[] l = lensAt == null || lensPower <= 0 ? null : project(lensAt);
        light.set("Lens", l == null ? 0 : l[0], l == null ? 0 : l[1], l == null ? 1 : lensRadius * proj.m11() * .5F / l[2], l == null ? 0 : lensPower);
        light.set("Ln", lightPos.size());
        light.set("Wn", wavePos.size());
        light.set("Zn", zonePos.size());
        light.set("Gn", groundPos.size());
        light.vec4s("Lp", lightPos); light.vec4s("Lc", lightCol);
        light.vec4s("Wp", wavePos); light.vec4s("Wc", waveCol);
        light.vec4s("Zp", zonePos); light.vec4s("Zc", zoneCol);
        light.vec4s("Gp", groundPos); light.vec4s("Gc", groundCol);
        screen.draw(3);

        GL32C.glBindFramebuffer(GL32C.GL_FRAMEBUFFER, main.frameBufferId);
        GL32C.glViewport(0, 0, w, h);
        post.use();
        Gl.bind(0, lit.color);
        Gl.bind(1, chain[0].color);
        post.set("Lit", 0);
        post.set("Bloom", 1);
        post.set("T", time % 100000);
        post.set("Chroma", chroma);
        post.set("Vig", vignette);
        post.set("Bars", bars);
        post.set("BloomAmt", glowing ? .30F : 0);
        // Een flits is vooral wit licht, met een zweem van de ringkleur.
        float bright = Config.FLASH.get().floatValue();
        post.set("Flash", .6F + .4F * Gl.lin(flashColor >> 16), .6F + .4F * Gl.lin(flashColor >> 8), .6F + .4F * Gl.lin(flashColor), flash * bright);
        post.set("Tint", Gl.lin(tintColor >> 16) * 1.4F, Gl.lin(tintColor >> 8) * 1.4F, Gl.lin(tintColor) * 1.4F, tint);
        float[] q = radialAt == null ? null : project(radialAt);
        post.set("Radial", q == null ? .5F : Mth.clamp(q[0], -.5F, 1.5F), q == null ? .5F : Mth.clamp(q[1], -.5F, 1.5F), q == null && radialAt != null ? 0 : radial);
        screen.draw(3);
    }

    private void pass(boolean solid) {
        GL32C.glDepthMask(solid);
        int mode = -1;
        for (Draw d : draws) {
            if (d.solid() != solid || d.alpha <= .003F || d.scaleLater < 1e-4) continue;
            Gl.Program p = d.sparks >= 0 ? spark : fx;
            if (mode != p.id) {
                p.use();
                mode = p.id;
                p.set("VP", vp);
                p.set("T", time % 100000);
                p.set("Day", day);
                p.set("Ratio", target.w / (float) target.h);
            }
            if (d.scaleLater != 1) {
                d.m.scale((float) d.scaleLater);
                d.scaleLater = 1;
            }
            if (Math.abs(d.m.determinant3x3()) < 1e-9F) continue;
            p.set("M", d.m);
            p.color("A", d.a);
            p.color("B", d.b);
            p.set("Alpha", d.alpha);
            p.set("Pr", d.pr);
            p.set("Seed", d.seed);
            p.set("P", d.p0, d.p1, d.p2, d.p3);
            if (d.sparks >= 0) {
                p.set("Kind", d.sparks);
                p.set("Size", d.size);
                sparkMesh.draw(d.count * 6);
            } else {
                p.set("Mode", d.mode);
                p.set("N", new Matrix3f(d.m).invert().transpose());
                p.set("Kind", d.custom != null ? 0 : d.mesh == TORUS ? 1 : d.mesh == TUBE ? 2 : d.mesh == WAVE ? 3 : 0);
                if (d.custom != null) {
                    if (d.custom.size > 0) stream.fill(d.custom, GL32C.GL_STREAM_DRAW).draw(Integer.MAX_VALUE);
                } else {
                    meshes[d.mesh].draw(Integer.MAX_VALUE);
                }
            }
        }
    }

    private void bloom(int w, int h) {
        bloom.use();
        bloom.set("Src", 0);
        GL32C.glActiveTexture(GL32C.GL_TEXTURE0);
        int src = target.color, sw = w, sh = h;
        for (int i = 0; i < chain.length; i++) {
            chain[i].size(Math.max(1, sw / 2), Math.max(1, sh / 2));
            chain[i].bind();
            GL32C.glBindTexture(GL32C.GL_TEXTURE_2D, src);
            bloom.set("Px", .75F / sw, .75F / sh);
            bloom.set("Up", i == 0 ? 2 : 0);
            screen.draw(3);
            src = chain[i].color;
            sw = chain[i].w;
            sh = chain[i].h;
        }
        GL32C.glEnable(GL32C.GL_BLEND);
        GL32C.glBlendFunc(GL32C.GL_ONE, GL32C.GL_ONE);
        bloom.set("Up", 1);
        for (int i = chain.length - 1; i > 0; i--) {
            chain[i - 1].bind();
            GL32C.glBindTexture(GL32C.GL_TEXTURE_2D, chain[i].color);
            bloom.set("Px", 1F / chain[i].w, 1F / chain[i].h);
            screen.draw(3);
        }
        GL32C.glDisable(GL32C.GL_BLEND);
    }

    static Minecraft mc() {
        return Minecraft.getInstance();
    }
}
