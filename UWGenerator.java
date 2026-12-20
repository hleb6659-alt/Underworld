import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

final class UWGenerator extends ChunkGenerator {

    static final class Noise {
        private final int[] p = new int[512];

        Noise(long seed) {
            Random r = new Random(seed);
            int[] a = new int[256];
            for (int i = 0; i < 256; i++) a[i] = i;
            for (int i = 255; i > 0; i--) {
                int j = r.nextInt(i + 1);
                int t = a[i];
                a[i] = a[j];
                a[j] = t;
            }
            for (int i = 0; i < 512; i++) p[i] = a[i & 255];
        }

        private static double fade(double t) {
            return t * t * t * (t * (t * 6 - 15) + 10);
        }

        private static double lerp(double a, double b, double t) {
            return a + t * (b - a);
        }

        private static double grad(int h, double x, double y) {
            switch (h & 7) {
                case 0: return x + y;
                case 1: return -x + y;
                case 2: return x - y;
                case 3: return -x - y;
                case 4: return x;
                case 5: return -x;
                case 6: return y;
                default: return -y;
            }
        }

        double noise(double x, double y) {
            double fx = Math.floor(x);
            double fy = Math.floor(y);
            int xi = ((int) fx) & 255;
            int yi = ((int) fy) & 255;
            double xf = x - fx;
            double yf = y - fy;
            double u = fade(xf);
            double v = fade(yf);
            int aa = p[p[xi] + yi];
            int ab = p[p[xi] + yi + 1];
            int ba = p[p[xi + 1] + yi];
            int bb = p[p[xi + 1] + yi + 1];
            double x1 = lerp(grad(aa, xf, yf), grad(ba, xf - 1, yf), u);
            double x2 = lerp(grad(ab, xf, yf - 1), grad(bb, xf - 1, yf - 1), u);
            return lerp(x1, x2, v) * 1.4;
        }

        double fbm(double x, double y, int oct) {
            double s = 0, a = 1, f = 1, m = 0;
            for (int i = 0; i < oct; i++) {
                s += a * noise(x * f, y * f);
                m += a;
                a *= 0.5;
                f *= 2;
            }
            return s / m;
        }
    }

    static final class Biomes extends BiomeProvider {
        @Override
        public Biome getBiome(WorldInfo info, int x, int y, int z) {
            return Biome.SOUL_SAND_VALLEY;
        }

        @Override
        public List<Biome> getBiomes(WorldInfo info) {
            return Collections.singletonList(Biome.SOUL_SAND_VALLEY);
        }
    }

    private final long seed;
    private final Noise n1, n2, n3, n4, n5, n6;

    UWGenerator(long seed) {
        this.seed = seed;
        n1 = new Noise(seed);
        n2 = new Noise(seed * 31 + 7);
        n3 = new Noise(seed * 131 + 11);
        n4 = new Noise(seed * 257 + 13);
        n5 = new Noise(seed * 523 + 17);
        n6 = new Noise(seed * 977 + 19);
    }

    private static double smooth(double t) {
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        return t * t * (3 - 2 * t);
    }

    private long mix(long a, long b, long c) {
        long z = a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c * 0x165667B19E3779F9L ^ seed;
        z ^= z >>> 32;
        z *= 0xD6E8FEB86659FD93L;
        z ^= z >>> 32;
        return z & Long.MAX_VALUE;
    }

    private static final int ACELL = 450;

    private double[] abyss(int a, int b) {
        long m = mix(a, b, 911);
        if (m % 100 >= 75) return null;
        double px = (double) a * ACELL + 80 + (m >> 8) % (ACELL - 160);
        double pz = (double) b * ACELL + 80 + (m >> 20) % (ACELL - 160);
        if (Math.hypot(px, pz) < 200) return null;
        if (Palace.within(px, pz, 380)) return null;
        return new double[]{px, pz};
    }

    boolean nearAbyss(int x, int z, double radius) {
        int a = Math.floorDiv(x, ACELL);
        int b = Math.floorDiv(z, ACELL);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                double[] c = abyss(a + dx, b + dz);
                if (c != null && Math.hypot(x - c[0], z - c[1]) <= radius) return true;
            }
        }
        return false;
    }

    double[] nearestAbyss(int x, int z) {
        int a = Math.floorDiv(x, ACELL);
        int b = Math.floorDiv(z, ACELL);
        double[] best = null;
        double bd = Double.MAX_VALUE;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                double[] c = abyss(a + dx, b + dz);
                if (c == null) continue;
                double d = Math.hypot(x - c[0], z - c[1]);
                if (d < bd) {
                    bd = d;
                    best = c;
                }
            }
        }
        return best;
    }

    boolean isShaft(int x, int z) {
        return nearAbyss(x, z, 4.5);
    }

    private double mega(int x, int z) {
        double c = Math.abs(n5.noise(x * 0.0012 + 17.3, z * 0.0012));
        double wall = 1 - smooth((c - 0.07) / 0.008);
        if (wall <= 0) return 0;
        wall *= smooth(n4.noise(x * 0.0007 + 233.1, z * 0.0007) / 0.12);
        if (wall <= 0) return 0;
        double r = n6.noise(x * 0.0016 + 91.7, z * 0.0016);
        double ramp = smooth((r - 0.25) / 0.35);
        return 34 * wall * (1 - ramp);
    }

    private double carve(int x, int z) {
        double c = Math.abs(n3.noise(x * 0.002, z * 0.002));
        double k = 1 - c / 0.12;
        double dep = k > 0 ? 24 * smooth(k * 0.9) : 0;
        int cell = 110;
        int cx0 = Math.floorDiv(x, cell);
        int cz0 = Math.floorDiv(z, cell);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int a = cx0 + dx;
                int b = cz0 + dz;
                long m = mix(a, b, 7);
                if (m % 100 >= 55) continue;
                double px = (double) a * cell + 20 + (m >> 8) % (cell - 40);
                double pz = (double) b * cell + 20 + (m >> 20) % (cell - 40);
                double r = 20 + (m >> 32) % 14;
                double depth = Math.min(10 + (m >> 40) % 8, 0.6 * r);
                double t = 1 - Math.hypot(x - px, z - pz) / r;
                if (t > 0) dep = Math.max(dep, depth * smooth(t));
            }
        }
        dep = Math.max(dep, mega(x, z));
        int ab = Math.floorDiv(x, ACELL);
        int bb = Math.floorDiv(z, ACELL);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                double[] ac = abyss(ab + dx, bb + dz);
                if (ac == null) continue;
                double t = 1 - Math.hypot(x - ac[0], z - ac[1]) / 34.0;
                if (t > 0) dep = Math.max(dep, 18 * smooth(t));
            }
        }
        return dep;
    }

    double lowered(int x, int z) {
        double d = Math.hypot(x, z);
        double w = smooth((d - 100.0) / 60.0);
        return w <= 0 ? 0 : carve(x, z) * w;
    }

    int surfaceY(int x, int z) {
        double d = Math.hypot(x, z);
        double w = smooth((d - 100.0) / 60.0);
        if (w <= 0) return Tower.GY;
        double h = 62 + 14 * n1.fbm(x * 0.006 + 0.5, z * 0.006, 4) + 4 * n2.fbm(x * 0.03, z * 0.03, 2);
        h -= carve(x, z);
        h = Tower.GY * (1 - w) + h * w;
        double pw = Palace.plateau(x, z);
        if (pw > 0) h = h * (1 - pw) + Palace.GY * pw;
        if (h < 20) h = 20;
        if (h > 110) h = 110;
        return (int) Math.round(h);
    }

    private Material topMaterial(int x, int z) {
        double d = Math.hypot(x, z);
        if (d < 110) return Material.MUD;
        double n = n4.noise(x * 0.015 + 300, z * 0.015);
        double v = n4.fbm(x * 0.04, z * 0.04, 2);
        if (n > 0.45) return n > 0.65 ? Material.SOUL_SOIL : Material.SOUL_SAND;
        if (v < -0.45) return Material.GRAVEL;
        if (n < -0.62) return Material.COARSE_DIRT;
        return Material.MUD;
    }

    @Override
    public void generateNoise(WorldInfo info, Random random, int cx, int cz, ChunkData data) {
        int minY = data.getMinHeight();
        int maxY = data.getMaxHeight();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int wx = cx * 16 + x;
                int wz = cz * 16 + z;
                if (isShaft(wx, wz)) {
                    data.setRegion(x, maxY - 5, z, x + 1, maxY, z + 1, Material.BEDROCK);
                    continue;
                }
                int s = surfaceY(wx, wz);
                Material top = topMaterial(wx, wz);
                Material sub = top == Material.SOUL_SAND || top == Material.SOUL_SOIL ? Material.SOUL_SOIL
                        : top == Material.GRAVEL ? Material.GRAVEL
                        : top == Material.COARSE_DIRT ? Material.DIRT : Material.MUD;
                data.setBlock(x, minY, z, Material.BEDROCK);
                data.setRegion(x, minY + 1, z, x + 1, s - 5, z + 1, Material.DEEPSLATE);
                data.setRegion(x, s - 5, z, x + 1, s, z + 1, sub);
                data.setBlock(x, s, z, top);
                for (int y = minY + 1; y < minY + 4; y++) {
                    if (random.nextInt(4) > y - minY - 1) data.setBlock(x, y, z, Material.BEDROCK);
                }
                data.setRegion(x, maxY - 5, z, x + 1, maxY, z + 1, Material.BEDROCK);
            }
        }
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        int x = (int) Tower.FIELD_R + 15;
        return new Location(world, x + 0.5, surfaceY(x, 0) + 1, 0.5);
    }
}
