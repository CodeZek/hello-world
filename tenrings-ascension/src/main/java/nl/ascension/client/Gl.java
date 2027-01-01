package nl.ascension.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.system.MemoryUtil;

/** Dunne laag om OpenGL: programma's, meshes en het bewaren van de toestand van Minecraft. */
final class Gl {
    private Gl() {}

    static final class Program {
        final int id;
        private final Map<String, Integer> at = new HashMap<>();
        private static final float[] M4 = new float[16], M3 = new float[9];

        Program(String vertex, String fragment) throws IOException {
            int v = compile(GL32C.GL_VERTEX_SHADER, vertex), f = compile(GL32C.GL_FRAGMENT_SHADER, fragment);
            id = GL32C.glCreateProgram();
            GL32C.glAttachShader(id, v);
            GL32C.glAttachShader(id, f);
            GL32C.glBindAttribLocation(id, 0, "Pos");
            GL32C.glBindAttribLocation(id, 1, "Nrm");
            GL32C.glBindAttribLocation(id, 2, "UV");
            GL32C.glLinkProgram(id);
            GL32C.glDeleteShader(v);
            GL32C.glDeleteShader(f);
            if (GL32C.glGetProgrami(id, GL32C.GL_LINK_STATUS) == 0) throw new IOException(vertex + "+" + fragment + ": " + GL32C.glGetProgramInfoLog(id));
        }

        private static String read(String name) throws IOException {
            String dev = System.getProperty("ascension.shaders");
            if (dev != null) return Files.readString(Path.of(dev, name));
            try (InputStream in = Gl.class.getResourceAsStream("/assets/tenrings_ascension/shaders/fx/" + name)) {
                if (in == null) throw new IOException("ontbreekt: " + name);
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        }

        private static int compile(int type, String name) throws IOException {
            int s = GL32C.glCreateShader(type);
            GL32C.glShaderSource(s, "#version 150\n" + read("noise.glsl") + "\n" + read(name));
            GL32C.glCompileShader(s);
            if (GL32C.glGetShaderi(s, GL32C.GL_COMPILE_STATUS) == 0) {
                String log = GL32C.glGetShaderInfoLog(s);
                GL32C.glDeleteShader(s);
                throw new IOException(name + ": " + log);
            }
            return s;
        }

        private int loc(String n) {
            return at.computeIfAbsent(n, k -> GL32C.glGetUniformLocation(id, k));
        }

        void use() { GL32C.glUseProgram(id); }
        void set(String n, int v) { GL32C.glUniform1i(loc(n), v); }
        void set(String n, float v) { GL32C.glUniform1f(loc(n), v); }
        void set(String n, float a, float b) { GL32C.glUniform2f(loc(n), a, b); }
        void set(String n, float a, float b, float c) { GL32C.glUniform3f(loc(n), a, b, c); }
        void set(String n, float a, float b, float c, float d) { GL32C.glUniform4f(loc(n), a, b, c, d); }
        void color(String n, int rgb) { set(n, lin(rgb >> 16), lin(rgb >> 8), lin(rgb)); }
        void set(String n, Matrix4f m) { GL32C.glUniformMatrix4fv(loc(n), false, m.get(M4)); }
        void set(String n, Matrix3f m) { GL32C.glUniformMatrix3fv(loc(n), false, m.get(M3)); }
        void vec4s(String n, List<float[]> v) {
            if (v.isEmpty()) return;
            float[] all = new float[v.size() * 4];
            for (int i = 0; i < v.size(); i++) System.arraycopy(v.get(i), 0, all, i * 4, 4);
            GL32C.glUniform4fv(loc(n), all);
        }
        void close() { GL32C.glDeleteProgram(id); }
    }

    static float lin(int c) {
        return (c & 255) / 255F;
    }

    /** Vertexindeling: positie (3), normaal (3), uv (2). */
    static final class Mesh {
        final int vao = GL32C.glGenVertexArrays(), vbo = GL32C.glGenBuffers();
        int count;

        Mesh() {
            GL32C.glBindVertexArray(vao);
            GL32C.glBindBuffer(GL32C.GL_ARRAY_BUFFER, vbo);
            for (int i = 0; i < 3; i++) GL32C.glEnableVertexAttribArray(i);
            GL32C.glVertexAttribPointer(0, 3, GL32C.GL_FLOAT, false, 32, 0);
            GL32C.glVertexAttribPointer(1, 3, GL32C.GL_FLOAT, false, 32, 12);
            GL32C.glVertexAttribPointer(2, 2, GL32C.GL_FLOAT, false, 32, 24);
        }

        Mesh fill(Build b, int usage) {
            FloatBuffer buf = MemoryUtil.memAllocFloat(b.size);
            try {
                buf.put(b.data, 0, b.size).flip();
                GL32C.glBindBuffer(GL32C.GL_ARRAY_BUFFER, vbo);
                GL32C.glBufferData(GL32C.GL_ARRAY_BUFFER, buf, usage);
            } finally {
                MemoryUtil.memFree(buf);
            }
            count = b.size / 8;
            return this;
        }

        void draw(int n) {
            GL32C.glBindVertexArray(vao);
            GL32C.glDrawArrays(GL32C.GL_TRIANGLES, 0, Math.min(n, count));
        }

        void close() {
            GL32C.glDeleteVertexArrays(vao);
            GL32C.glDeleteBuffers(vbo);
        }
    }

    static final class Build {
        float[] data = new float[4096];
        int size;

        Build v(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
            if (size + 8 > data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
            data[size++] = x; data[size++] = y; data[size++] = z;
            data[size++] = nx; data[size++] = ny; data[size++] = nz;
            data[size++] = u; data[size++] = v;
            return this;
        }

        interface Surface { void at(float u, float v, float[] out); }

        /** Raster van nu bij nv vakken over een parametrisch oppervlak. */
        Build grid(int nu, int nv, Surface s) {
            float[] a = new float[6];
            int[][] corners = {{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}};
            for (int i = 0; i < nu; i++) for (int j = 0; j < nv; j++) for (int[] c : corners) {
                float u = (i + c[0]) / (float) nu, v = (j + c[1]) / (float) nv;
                s.at(u, v, a);
                v(a[0], a[1], a[2], a[3], a[4], a[5], u, v);
            }
            return this;
        }

        void tri(Vector3f a, Vector3f b, Vector3f c, float va, float vb, float vc) {
            Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a)).normalize();
            v(a.x, a.y, a.z, n.x, n.y, n.z, 0, va);
            v(b.x, b.y, b.z, n.x, n.y, n.z, 1, vb);
            v(c.x, c.y, c.z, n.x, n.y, n.z, .5F, vc);
        }
    }

    private static float cos(double a) { return (float) Math.cos(a); }
    private static float sin(double a) { return (float) Math.sin(a); }
    private static final double TAU = Math.PI * 2;

    static Mesh torus() {
        return new Mesh().fill(new Build().grid(96, 12, (u, v, o) -> {
            float a = cos(u * TAU), b = sin(u * TAU), c = cos(v * TAU), d = sin(v * TAU);
            o[0] = a; o[1] = 0; o[2] = b; o[3] = a * c; o[4] = d; o[5] = b * c;
        }), GL32C.GL_STATIC_DRAW);
    }

    static Mesh tube() {
        return new Mesh().fill(new Build().grid(48, 24, (u, v, o) -> {
            float a = cos(u * TAU), b = sin(u * TAU);
            o[0] = a; o[1] = v; o[2] = b; o[3] = a; o[4] = 0; o[5] = b;
        }), GL32C.GL_STATIC_DRAW);
    }

    static Mesh disc() {
        return new Mesh().fill(new Build().grid(72, 16, (u, v, o) -> {
            o[0] = cos(u * TAU) * v; o[1] = 0; o[2] = sin(u * TAU) * v; o[3] = 0; o[4] = 1; o[5] = 0;
        }), GL32C.GL_STATIC_DRAW);
    }

    static Mesh sphere() {
        return new Mesh().fill(new Build().grid(48, 24, (u, v, o) -> {
            float s = sin(v * Math.PI);
            o[0] = o[3] = cos(u * TAU) * s; o[1] = o[4] = -cos(v * Math.PI); o[2] = o[5] = sin(u * TAU) * s;
        }), GL32C.GL_STATIC_DRAW);
    }

    static Mesh quad() {
        return new Mesh().fill(new Build().grid(1, 1, (u, v, o) -> {
            o[0] = u * 2 - 1; o[1] = v * 2 - 1; o[2] = 0; o[3] = 0; o[4] = 0; o[5] = 1;
        }), GL32C.GL_STATIC_DRAW);
    }

    /** Golfprofiel: x loopt van -1 tot 1, de doorsnede wordt in de shader gebogen. */
    static Mesh wave() {
        return new Mesh().fill(new Build().grid(64, 28, (u, v, o) -> {
            o[0] = u * 2 - 1; o[1] = v; o[2] = 0; o[3] = 0; o[4] = 0; o[5] = 1;
        }), GL32C.GL_STATIC_DRAW);
    }

    /** Sikkel in het XZ-vlak, voor zwaardsneden. */
    static Mesh crescent() {
        return new Mesh().fill(new Build().grid(40, 4, (u, v, o) -> {
            double a = (u - .5) * 2.6;
            float w = (float) Math.sin(u * Math.PI) * .16F, r = 1 + (v - .5F) * 2 * w - w * .6F;
            o[0] = sin(a) * r; o[1] = 0; o[2] = cos(a) * r; o[3] = 0; o[4] = 1; o[5] = 0;
        }), GL32C.GL_STATIC_DRAW);
    }

    /** Kristal: zeszijdige schacht met punt, voet op y = 0 en top op y = 1. */
    static Mesh shard() {
        Build b = new Build();
        for (int i = 0; i < 6; i++) {
            double p = i * TAU / 6, q = (i + 1) * TAU / 6;
            Vector3f a0 = new Vector3f(cos(p) * .16F, 0, sin(p) * .16F), b0 = new Vector3f(cos(q) * .16F, 0, sin(q) * .16F);
            float hp = .62F + .12F * (i % 3), hq = .62F + .12F * ((i + 1) % 3);
            Vector3f a1 = new Vector3f(cos(p) * .2F, hp, sin(p) * .2F), b1 = new Vector3f(cos(q) * .2F, hq, sin(q) * .2F), top = new Vector3f(.03F, 1, -.02F);
            b.tri(a0, a1, b0, 0, hp, 0);
            b.tri(b0, a1, b1, 0, hp, hq);
            b.tri(a1, top, b1, hp, 1, hq);
        }
        return new Mesh().fill(b, GL32C.GL_STATIC_DRAW);
    }

    /** Hoekige rots: bol met weinig vlakken en willekeurige deuken. */
    /** Blok met afgeronde randen. */
    static Mesh block() {
        Build b = new Build();
        int nu = 32, nv = 16;
        Vector3f[][] p = new Vector3f[nu + 1][nv + 1];
        for (int i = 0; i <= nu; i++) for (int j = 0; j <= nv; j++) {
            double v = j * Math.PI / nv, u = (i % nu + .5) * TAU / nu;
            Vector3f q = new Vector3f(cos(u) * sin(v), -cos(v), sin(u) * sin(v));
            float m = Math.max(Math.abs(q.x), Math.max(Math.abs(q.y), Math.abs(q.z)));
            p[i][j] = q.lerp(new Vector3f(q).div(m), .82F);
        }
        for (int i = 0; i < nu; i++) for (int j = 0; j < nv; j++) {
            if (j > 0) b.tri(p[i][j], p[i + 1][j + 1], p[i + 1][j], 0, 1, 0);
            if (j < nv - 1) b.tri(p[i][j], p[i][j + 1], p[i + 1][j + 1], 0, 1, 1);
        }
        return new Mesh().fill(b, GL32C.GL_STATIC_DRAW);
    }

    static Mesh rock() {
        Build b = new Build();
        Random r = new Random(7);
        int nu = 9, nv = 6;
        Vector3f[][] p = new Vector3f[nu + 1][nv + 1];
        for (int i = 0; i <= nu; i++) for (int j = 0; j <= nv; j++) {
            if (i == nu) { p[i][j] = p[0][j]; continue; }
            if ((j == 0 || j == nv) && i > 0) { p[i][j] = p[0][j]; continue; }
            double v = j * Math.PI / nv, u = (i + (j % 2) * .5) * TAU / nu;
            float k = .74F + r.nextFloat() * .34F;
            p[i][j] = new Vector3f(cos(u) * sin(v) * k, -cos(v) * k, sin(u) * sin(v) * k);
        }
        for (int i = 0; i < nu; i++) for (int j = 0; j < nv; j++) {
            if (j > 0) b.tri(p[i][j], p[i + 1][j + 1], p[i + 1][j], 0, 1, 0);
            if (j < nv - 1) b.tri(p[i][j], p[i][j + 1], p[i + 1][j + 1], 0, 1, 1);
        }
        return new Mesh().fill(b, GL32C.GL_STATIC_DRAW);
    }

    /** Vierkantjes met willekeurige zaden; de beweging zit volledig in de vertexshader. */
    static Mesh sparks(int n) {
        Build b = new Build();
        Random r = new Random(42);
        float[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}};
        for (int i = 0; i < n; i++) {
            float x = r.nextFloat(), y = r.nextFloat(), z = r.nextFloat(), a = r.nextFloat(), c = r.nextFloat(), d = r.nextFloat();
            for (float[] q : uv) b.v(x, y, z, a, c, d, q[0], q[1]);
        }
        return new Mesh().fill(b, GL32C.GL_STATIC_DRAW);
    }

    /** Bewaart de GL-toestand en zet hem exact terug, zodat Minecraft niets merkt. */
    static final class Saved implements AutoCloseable {
        private final int draw = i(GL32C.GL_DRAW_FRAMEBUFFER_BINDING), read = i(GL32C.GL_READ_FRAMEBUFFER_BINDING), program = i(GL32C.GL_CURRENT_PROGRAM),
            vao = i(GL32C.GL_VERTEX_ARRAY_BINDING), vbo = i(GL32C.GL_ARRAY_BUFFER_BINDING), active = i(GL32C.GL_ACTIVE_TEXTURE),
            src = i(GL32C.GL_BLEND_SRC_RGB), dst = i(GL32C.GL_BLEND_DST_RGB), srcA = i(GL32C.GL_BLEND_SRC_ALPHA), dstA = i(GL32C.GL_BLEND_DST_ALPHA),
            eq = i(GL32C.GL_BLEND_EQUATION_RGB), eqA = i(GL32C.GL_BLEND_EQUATION_ALPHA), func = i(GL32C.GL_DEPTH_FUNC);
        private final boolean mask = GL32C.glGetBoolean(GL32C.GL_DEPTH_WRITEMASK), blend = GL32C.glIsEnabled(GL32C.GL_BLEND),
            depth = GL32C.glIsEnabled(GL32C.GL_DEPTH_TEST), cull = GL32C.glIsEnabled(GL32C.GL_CULL_FACE), scissor = GL32C.glIsEnabled(GL32C.GL_SCISSOR_TEST);
        private final int[] view = new int[4], tex = new int[4];
        private final float[] clear = new float[4];

        Saved() {
            GL32C.glGetIntegerv(GL32C.GL_VIEWPORT, view);
            GL32C.glGetFloatv(GL32C.GL_COLOR_CLEAR_VALUE, clear);
            for (int k = 0; k < 4; k++) {
                GL32C.glActiveTexture(GL32C.GL_TEXTURE0 + k);
                tex[k] = i(GL32C.GL_TEXTURE_BINDING_2D);
            }
        }

        private static int i(int what) { return GL32C.glGetInteger(what); }
        private static void flag(int what, boolean on) { if (on) GL32C.glEnable(what); else GL32C.glDisable(what); }

        @Override
        public void close() {
            for (int k = 0; k < 4; k++) {
                GL32C.glActiveTexture(GL32C.GL_TEXTURE0 + k);
                GL32C.glBindTexture(GL32C.GL_TEXTURE_2D, tex[k]);
            }
            GL32C.glActiveTexture(active);
            GL32C.glBindFramebuffer(GL32C.GL_DRAW_FRAMEBUFFER, draw);
            GL32C.glBindFramebuffer(GL32C.GL_READ_FRAMEBUFFER, read);
            GL32C.glUseProgram(program);
            GL32C.glBindVertexArray(vao);
            GL32C.glBindBuffer(GL32C.GL_ARRAY_BUFFER, vbo);
            GL32C.glBlendEquationSeparate(eq, eqA);
            GL32C.glBlendFuncSeparate(src, dst, srcA, dstA);
            GL32C.glDepthFunc(func);
            GL32C.glDepthMask(mask);
            GL32C.glClearColor(clear[0], clear[1], clear[2], clear[3]);
            flag(GL32C.GL_BLEND, blend);
            flag(GL32C.GL_DEPTH_TEST, depth);
            flag(GL32C.GL_CULL_FACE, cull);
            flag(GL32C.GL_SCISSOR_TEST, scissor);
            GL32C.glViewport(view[0], view[1], view[2], view[3]);
        }
    }

    /** Kleurbuffer met halve floats, zodat licht feller dan wit kan zijn. */
    static final class Target {
        int fbo, color, w, h;

        void size(int w, int h) {
            if (this.w == w && this.h == h) return;
            close();
            this.w = w;
            this.h = h;
            color = texture(GL32C.GL_RGBA16F, w, h, GL32C.GL_RGBA, GL32C.GL_FLOAT, GL32C.GL_LINEAR);
            fbo = GL32C.glGenFramebuffers();
            GL32C.glBindFramebuffer(GL32C.GL_FRAMEBUFFER, fbo);
            GL32C.glFramebufferTexture2D(GL32C.GL_FRAMEBUFFER, GL32C.GL_COLOR_ATTACHMENT0, GL32C.GL_TEXTURE_2D, color, 0);
        }

        void bind() {
            GL32C.glBindFramebuffer(GL32C.GL_FRAMEBUFFER, fbo);
            GL32C.glViewport(0, 0, w, h);
        }

        void close() {
            if (fbo != 0) {
                GL32C.glDeleteFramebuffers(fbo);
                GL32C.glDeleteTextures(color);
            }
            fbo = color = w = h = 0;
        }
    }

    static int texture(int internal, int w, int h, int format, int type, int filter) {
        int t = GL32C.glGenTextures();
        GL32C.glBindTexture(GL32C.GL_TEXTURE_2D, t);
        GL32C.glTexImage2D(GL32C.GL_TEXTURE_2D, 0, internal, w, h, 0, format, type, 0L);
        GL32C.glTexParameteri(GL32C.GL_TEXTURE_2D, GL32C.GL_TEXTURE_MIN_FILTER, filter);
        GL32C.glTexParameteri(GL32C.GL_TEXTURE_2D, GL32C.GL_TEXTURE_MAG_FILTER, filter);
        GL32C.glTexParameteri(GL32C.GL_TEXTURE_2D, GL32C.GL_TEXTURE_WRAP_S, GL32C.GL_CLAMP_TO_EDGE);
        GL32C.glTexParameteri(GL32C.GL_TEXTURE_2D, GL32C.GL_TEXTURE_WRAP_T, GL32C.GL_CLAMP_TO_EDGE);
        return t;
    }

    static void bind(int unit, int texture) {
        GL32C.glActiveTexture(GL32C.GL_TEXTURE0 + unit);
        GL32C.glBindTexture(GL32C.GL_TEXTURE_2D, texture);
    }

    static List<float[]> list() {
        return new ArrayList<>();
    }
}
