package dev.starbridge.client.orbit;

import dev.starbridge.flight.Vec3d;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

import java.util.Random;

/**
 * The visual sky is projected from server-space positions; steering rotates the star field and
 * thrust creates parallax. Every loop here submits its rectangles as one batch: an unbatched
 * {@link GuiGraphics#fill} flushes once per call.
 */
final class OrbitSky {
    private static final Vec3d[] STARS = new Vec3d[1050];
    private static final float[] MAGNITUDE = new float[STARS.length];
    private static final double[] DUST = new double[180 * 3];
    /** Fixed direction of the system's star; bodies are lit from here. */
    static final Vec3d SUN = new Vec3d(.55, .38, -.74).normalized();
    private static final int[] TINTS = {0xd8e4ff, 0xfff1d6, 0xc9d6ef, 0xffd9b0, 0xe9eef7};

    static {
        var random = new Random(42653);
        for (int i = 0; i < STARS.length; i++) {
            double y = random.nextDouble() * 2 - 1,
                    a = random.nextDouble() * Math.PI * 2,
                    r = Math.sqrt(1 - y * y);
            STARS[i] = new Vec3d(Math.cos(a) * r, y, Math.sin(a) * r);
            double u = random.nextDouble();
            MAGNITUDE[i] = (float) (.22 + .78 * u * u * u);
        }
        for (int i = 0; i < DUST.length; i++) DUST[i] = random.nextDouble() * 800;
    }

    private OrbitSky() {}

    static void draw(
            GuiGraphics g,
            FlightCamera camera,
            Vec3d pos,
            Vec3d velocity,
            int width,
            int top,
            int bottom,
            int cx,
            int cy,
            double focal,
            long millis) {
        g.fillGradient(0, top, width, bottom, 0xff03060d, 0xff0d1d2c);
        g.drawManaged(() -> {
            stars(g, camera, width, top, bottom, cx, cy, focal, millis);
            dust(g, camera, pos, velocity, width, top, bottom, cx, cy, focal);
        });
    }

    private static void stars(GuiGraphics g, FlightCamera camera, int width, int top, int bottom, int cx, int cy, double focal, long millis) {
        double time = millis / 1000.0;
        for (int i = 0; i < STARS.length; i++) {
            var aim = camera.transform(STARS[i]);
            if (aim.depth() < .13) continue;
            int x = aim.x(cx, focal), y = aim.y(cy, focal);
            if (x < 0 || x >= width || y < top || y >= bottom) continue;
            float bright = MAGNITUDE[i];
            // Only the brighter stars shimmer, and only slightly.
            if (bright > .5f) bright *= (float) (.88 + .12 * Math.sin(time * (1.3 + i % 7 * .37) + i));
            int tint = TINTS[i % TINTS.length];
            int color = rgb(tint, bright);
            if (bright > .86f) {
                g.fill(x, y, x + 2, y + 2, color);
                int flare = argb(tint, bright * .9f, .35f);
                g.fill(x - 2, y, x, y + 2, flare);
                g.fill(x + 2, y, x + 4, y + 2, flare);
                g.fill(x, y - 2, x + 2, y, flare);
                g.fill(x, y + 2, x + 2, y + 4, flare);
            } else {
                g.fill(x, y, x + 1, y + 1, color);
            }
        }
    }

    /** Near dust drifts past the ship; at speed it smears into streaks along the motion. */
    private static void dust(GuiGraphics g, FlightCamera camera, Vec3d pos, Vec3d velocity, int width, int top, int bottom, int cx, int cy, double focal) {
        double speed = velocity.length();
        double trail = Math.min(6, speed * .45);
        for (int i = 0; i < DUST.length; i += 3) {
            double lx = wrap(DUST[i] - pos.x()), ly = wrap(DUST[i + 1] - pos.y()), lz = wrap(DUST[i + 2] - pos.z());
            var aim = camera.transform(lx, ly, lz);
            if (aim.depth() < 9) continue;
            int x = aim.x(cx, focal), y = aim.y(cy, focal);
            if (x < 0 || x >= width || y < top || y >= bottom) continue;
            boolean near = aim.depth() < 120;
            int color = near ? 0xff94b7be : 0xff4a5969;
            if (trail < .3) {
                g.fill(x, y, x + 1, y + 1, color);
                continue;
            }
            var tail = camera.transform(lx - velocity.x() * trail, ly - velocity.y() * trail, lz - velocity.z() * trail);
            if (tail.depth() < 9) { g.fill(x, y, x + 1, y + 1, color); continue; }
            int tx = tail.x(cx, focal), ty = tail.y(cy, focal);
            int steps = Math.min(28, Math.max(Math.abs(tx - x), Math.abs(ty - y)));
            for (int s = 0; s <= steps; s++) {
                float fade = 1 - s / (float) (steps + 1);
                int px = x + (tx - x) * s / Math.max(1, steps), py = y + (ty - y) * s / Math.max(1, steps);
                if (px < 0 || px >= width || py < top || py >= bottom) break;
                g.fill(px, py, px + 1, py + 1, argb(near ? 0x94b7be : 0x4a5969, 1, fade * (near ? .9f : .6f)));
            }
        }
    }

    private static double wrap(double n) {
        return n - Math.floor((n + 400) / 800) * 800;
    }

    static int hue(String target) {
        return switch (target) {
            case "home" -> 0x78b6d0;
            case "moon" -> 0xcec8b8;
            case "mars" -> 0xd98162;
            case "belt" -> 0xa49f8a;
            default -> (target.hashCode() & 0x3f3f3f) | 0x909090;
        };
    }

    /** Thin blue air for the home world, dusty air for Mars and Venus; airless bodies have none. */
    static int atmosphere(String target) {
        if (target.equals("home")) return 0x8cc8ff;
        if (target.equals("mars")) return 0xe8a47c;
        if (target.contains("venus")) return 0xf2d9a0;
        return -1;
    }

    /** A lit sphere: shading follows {@link #SUN} in view space, darkens at the limb, with a soft rim. */
    static void body(GuiGraphics g, FlightCamera camera, int cx, int cy, int radius, String target) {
        int hue = hue(target), air = atmosphere(target);
        var light = camera.transform(SUN);
        g.drawManaged(() -> {
            if (air >= 0) halo(g, cx, cy, radius, air, light);
            int segments = Mth.clamp(radius / 5, 4, 28);
            for (int dy = -radius; dy <= radius; dy++) {
                double ny = -dy / (double) radius;
                double halfExact = radius * Math.sqrt(Math.max(0, 1 - ny * ny));
                int half = (int) Math.floor(halfExact);
                if (half <= 0) continue;
                float band = (float) (.95 + .05 * Math.sin(ny * 14));
                int y = cy + dy;
                for (int s = 0; s < segments; s++) {
                    int x0 = cx - half + 2 * half * s / segments, x1 = cx - half + 2 * half * (s + 1) / segments;
                    if (x1 <= x0) continue;
                    double nx = ((x0 + x1) * .5 - cx) / radius;
                    double nz = Math.sqrt(Math.max(0, 1 - nx * nx - ny * ny));
                    // View space: +side right, +vertical up, +depth away from the viewer.
                    double lit = Math.max(0, nx * light.side() + ny * light.vertical() - nz * light.depth());
                    float shade = (float) ((.10 + .90 * lit) * (.72 + .28 * nz) * band);
                    g.fill(x0, y, x1, y + 1, rgb(hue, shade));
                }
                // One translucent pixel past each end softens the stair-stepped edge.
                float cover = (float) (halfExact - half);
                if (cover > .1f) {
                    int edge = argb(hue, .35f, cover);
                    g.fill(cx - half - 1, y, cx - half, y + 1, edge);
                    g.fill(cx + half, y, cx + half + 1, y + 1, edge);
                }
            }
        });
    }

    private static void halo(GuiGraphics g, int cx, int cy, int radius, int air, FlightCamera.Aim light) {
        int depth = Mth.clamp(radius / 7, 2, 9);
        for (int k = 1; k <= depth; k++) {
            int inner = radius + k - 1, outer = radius + k;
            float fall = 1 - (k - 1) / (float) depth;
            for (int dy = -outer; dy <= outer; dy++) {
                int out = (int) Math.round(Math.sqrt(Math.max(0, outer * (double) outer - dy * (double) dy)));
                int in = Math.abs(dy) > inner ? 0 : (int) Math.round(Math.sqrt(Math.max(0, inner * (double) inner - dy * (double) dy)));
                if (out <= in) continue;
                // The sunward limb scatters more light.
                double ny = -dy / (double) outer;
                for (int side : new int[] {-1, 1}) {
                    double lit = Math.max(0, side * light.side() + ny * light.vertical());
                    float alpha = fall * fall * (float) (.12 + .38 * lit);
                    int x0 = side < 0 ? cx - out : cx + in, x1 = side < 0 ? cx - in : cx + out;
                    g.fill(x0, cy + dy, x1, cy + dy + 1, argb(air, 1, alpha));
                }
            }
        }
    }

    /** Engine glow behind the hull; strength 0–1 follows thrust and fades when released. */
    static void plume(GuiGraphics g, int x, int y, float size, float strength) {
        if (strength < .03f) return;
        int radius = Math.max(3, (int) (size * (.07 + .09 * strength)));
        g.drawManaged(() -> {
            for (int ring = radius; ring >= 1; ring--) {
                float t = ring / (float) radius;
                float alpha = strength * (.05f + .22f * (1 - t) * (1 - t));
                int color = t < .35f ? argb(0xfff6e0, 1, alpha * 1.6f) : argb(0x7fc8ff, 1, alpha);
                for (int dy = -ring; dy <= ring; dy++) {
                    int half = (int) Math.round(Math.sqrt(Math.max(0, ring * (double) ring - dy * (double) dy)) * 1.6);
                    g.fill(x - half, y + dy, x + half + 1, y + dy + 1, color);
                }
            }
        });
    }

    private static int rgb(int base, float light) {
        return argb(base, light, 1);
    }

    private static int argb(int base, float light, float alpha) {
        int a = Mth.clamp((int) (alpha * 255), 0, 255);
        return a << 24
                | Mth.clamp((int) ((base >> 16 & 255) * light), 0, 255) << 16
                | Mth.clamp((int) ((base >> 8 & 255) * light), 0, 255) << 8
                | Mth.clamp((int) ((base & 255) * light), 0, 255);
    }

    static void marker(GuiGraphics g, int x, int y, int r, int color) {
        int edge = Mth.clamp(r / 2, 2, 5);
        g.drawManaged(() -> {
            for (int dir = -1; dir <= 1; dir += 2) {
                int left = x - r, right = x + r, at = y + dir * r;
                g.hLine(left, left + edge, at, color);
                g.hLine(right - edge, right, at, color);
                g.vLine(left, Math.min(at, at - dir * edge), Math.max(at, at - dir * edge), color);
                g.vLine(right, Math.min(at, at - dir * edge), Math.max(at, at - dir * edge), color);
            }
        });
    }
}
