package ru.endcontrol;

/**
 * Расчёт дуги отскока по физике игрока в воздухе. Чистая математика без классов Minecraft.
 * За тик: позиция += скорость; vy = (vy - 0.08) * 0.98; горизонтальная скорость *= 0.91.
 */
final class Trajectory {
    /** Насколько выше точки старта (или приземления) поднимается игрок, в блоках. */
    static final double APEX = 1.55;

    private static final double GRAVITY = 0.08;
    private static final double VERTICAL_DRAG = 0.98;
    private static final double HORIZONTAL_DRAG = 0.91;

    final double vx;
    final double vy;
    final double vz;
    final int ticks;

    private Trajectory(double vx, double vy, double vz, int ticks) {
        this.vx = vx;
        this.vy = vy;
        this.vz = vz;
        this.ticks = ticks;
    }

    /** Начальная скорость, чтобы из (0,0,0) прилететь в (dx,dy,dz). */
    static Trajectory to(double dx, double dy, double dz) {
        double height = Math.max(0, dy) + APEX;
        double vy = 0.2;
        while (peak(vy) < height) {
            vy += 0.01;
        }
        // Сколько тиков лететь до высоты приземления на спуске.
        double y = 0;
        double v = vy;
        int ticks = 0;
        do {
            y += v;
            v = (v - GRAVITY) * VERTICAL_DRAG;
            ticks++;
        } while (v > 0 || y > dy);
        // Сумма геометрической прогрессии 1 + 0.91 + 0.91^2 + ...
        double reach = (1 - Math.pow(HORIZONTAL_DRAG, ticks)) / (1 - HORIZONTAL_DRAG);
        return new Trajectory(dx / reach, vy, dz / reach, ticks);
    }

    /** Смещения от точки старта после каждого тика: {x, y, z}. */
    double[][] path() {
        double[][] points = new double[ticks][];
        double x = 0, y = 0, z = 0;
        double sx = vx, sy = vy, sz = vz;
        for (int i = 0; i < ticks; i++) {
            x += sx;
            y += sy;
            z += sz;
            points[i] = new double[] {x, y, z};
            sx *= HORIZONTAL_DRAG;
            sz *= HORIZONTAL_DRAG;
            sy = (sy - GRAVITY) * VERTICAL_DRAG;
        }
        return points;
    }

    private static double peak(double vy) {
        double y = 0;
        for (double v = vy; v > 0; v = (v - GRAVITY) * VERTICAL_DRAG) {
            y += v;
        }
        return y;
    }
}
