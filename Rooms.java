import org.bukkit.Material;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class Rooms {

    record Room(int x1, int x2, int z1, int z2, int floor, int height, boolean hall) {
        int cx() {
            return (x1 + x2) / 2;
        }

        int cz() {
            return (z1 + z2) / 2;
        }
    }

    private static int find(int[] uf, int a) {
        while (uf[a] != a) {
            uf[a] = uf[uf[a]];
            a = uf[a];
        }
        return a;
    }

    /** hallMode: 0 нет зала, 1 зал-комната (с доп. высотой), 2 зал-пустота (на этом уровне не строится). */
    static List<Room> build(Plan p, int x0, int z0, int nx, int nz, int pitch, int floor, int height,
                            int[] hall, int hallMode, int hallExtra, double loop) {
        p.fillWall(x0, floor, z0, x0 + pitch * nx, floor + height + 1, z0 + pitch * nz);
        boolean[][] isHall = new boolean[nx][nz];
        int hallNode = -1;
        if (hall != null && hallMode != 0) {
            for (int i = hall[0]; i <= hall[2]; i++) {
                for (int j = hall[1]; j <= hall[3]; j++) isHall[i][j] = true;
            }
            hallNode = hall[1] * nx + hall[0];
        }
        List<Room> rooms = new ArrayList<>();
        for (int i = 0; i < nx; i++) {
            for (int j = 0; j < nz; j++) {
                if (isHall[i][j]) continue;
                int rx1 = x0 + pitch * i + 1;
                int rx2 = x0 + pitch * (i + 1) - 1;
                int rz1 = z0 + pitch * j + 1;
                int rz2 = z0 + pitch * (j + 1) - 1;
                p.carve(rx1, floor + 1, rz1, rx2, floor + height, rz2);
                rooms.add(new Room(rx1, rx2, rz1, rz2, floor, height, false));
            }
        }
        if (hallMode == 1) {
            int hx1 = x0 + pitch * hall[0] + 1;
            int hx2 = x0 + pitch * (hall[2] + 1) - 1;
            int hz1 = z0 + pitch * hall[1] + 1;
            int hz2 = z0 + pitch * (hall[3] + 1) - 1;
            p.carve(hx1, floor + 1, hz1, hx2, floor + height + hallExtra, hz2);
            rooms.add(new Room(hx1, hx2, hz1, hz2, floor, height + hallExtra, true));
        }
        int[] uf = new int[nx * nz];
        for (int k = 0; k < uf.length; k++) uf[k] = k;
        if (hallMode == 1) {
            for (int i = 0; i < nx; i++) {
                for (int j = 0; j < nz; j++) {
                    if (isHall[i][j]) uf[find(uf, j * nx + i)] = find(uf, hallNode);
                }
            }
        }
        List<int[]> edges = new ArrayList<>();
        for (int i = 0; i < nx; i++) {
            for (int j = 0; j < nz; j++) {
                if (i + 1 < nx) edges.add(new int[]{i, j, i + 1, j, 0});
                if (j + 1 < nz) edges.add(new int[]{i, j, i, j + 1, 1});
            }
        }
        Collections.shuffle(edges, p.r);
        for (int[] e : edges) {
            boolean ha = isHall[e[0]][e[1]];
            boolean hb = isHall[e[2]][e[3]];
            if (hallMode == 2 && (ha || hb)) continue;
            if (hallMode == 1 && ha && hb) continue;
            int ra = find(uf, e[1] * nx + e[0]);
            int rb = find(uf, e[3] * nx + e[2]);
            if (ra == rb && p.r.nextDouble() >= loop) continue;
            uf[ra] = rb;
            if (e[4] == 0) {
                int wx = x0 + pitch * (e[0] + 1);
                int zc = z0 + pitch * e[1] + pitch / 2;
                p.carve(wx, floor + 1, zc - 1, wx, floor + 3, zc + 1);
            } else {
                int wz = z0 + pitch * (e[1] + 1);
                int xc = x0 + pitch * e[0] + pitch / 2;
                p.carve(xc - 1, floor + 1, wz, xc + 1, floor + 3, wz);
            }
        }
        return rooms;
    }
}
