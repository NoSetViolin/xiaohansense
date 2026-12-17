package meteordevelopment.meteorclient.renderer;

// Adapted from Matr1ze/NeoRaven 5206cbb (GPL-3.0). See META-INF/licenses/NeoRaven-NightMode.md.

import java.util.ArrayDeque;
import java.util.Deque;

/** Independent blade drift and continuous flight/trail history. No game state. */
public final class NightWispMotion {
    public static final int COUNT = 3;
    private static final double TAU = Math.PI * 2;
    private static final long SAMPLE = 8_333_333L;
    private static final double RESPONSE = 36;
    public final Point[] points = new Point[COUNT];
    public final Deque<Sample>[] trails;
    private final Point[] targets = new Point[COUNT];
    private final Point[] velocity = new Point[COUNT];
    private long key, previousTime, sampled;

    @SuppressWarnings("unchecked")
    public NightWispMotion() {
        trails = (Deque<Sample>[]) new Deque<?>[COUNT];
        for (int i = 0; i < COUNT; i++) trails[i] = new ArrayDeque<>();
    }

    public static Point weapon(int orb, double seconds, double speed, double radius, long seed) {
        // Stagger three gently precessing ellipses. Phase always advances, even as the orbits breathe.
        double t = seconds * speed;
        double phase = orb * TAU / COUNT + seed * 0.37;
        double angle = phase + t * 2.85 + 0.27 * Math.sin(t * (1.1 + 0.13 * orb) + phase);
        double tilt = 0.38 * Math.sin(t * 0.61 + phase);
        double x = radius * (0.31 + 0.05 * Math.sin(t * 0.83 + phase)) * Math.cos(angle);
        double z = radius * (0.23 + 0.04 * Math.cos(t * 1.07 + phase)) * Math.sin(angle);
        return new Point(x * Math.cos(tilt) - z * Math.sin(tilt), 0, x * Math.sin(tilt) + z * Math.cos(tilt));
    }

    public void clear() {
        for (int i = 0; i < COUNT; i++) {
            points[i] = targets[i] = velocity[i] = null;
            trails[i].clear();
        }
    }

    public void update(long now, long destination, Point[] desired, double lifetime) {
        if (points[0] == null || key != destination || now < previousTime || now - previousTime > 250_000_000L) {
            clear();
            key = destination;
            previousTime = sampled = now;
            for (int i = 0; i < COUNT; i++) {
                points[i] = targets[i] = desired[i];
                velocity[i] = new Point(0, 0, 0);
                trails[i].addLast(new Sample(points[i], now));
            }
            return;
        }
        if (now == previousTime) return;

        // Solve the critically damped response to a linearly moving blade at actual sample times.
        // A turn changes the attraction, never the current position or velocity.
        long oldest = now - (long) (lifetime * 1e9);
        double duration = (now - previousTime) * 1e-9;
        for (int i = 0; i < COUNT; i++) {
            Point travel = desired[i].minus(targets[i]).times(1 / duration);
            Point offset = points[i].minus(targets[i]).plus(travel.times(2 / RESPONSE));
            Point slope = velocity[i].minus(travel).plus(offset.times(RESPONSE));
            for (long time = sampled + SAMPLE; time <= now; time += SAMPLE) {
                double dt = (time - previousTime) * 1e-9;
                Point point = position(points[i], travel, offset, slope, dt);
                trails[i].addLast(new Sample(point, time));
            }
            points[i] = position(points[i], travel, offset, slope, duration);
            double decay = Math.exp(-RESPONSE * duration);
            velocity[i] = travel.plus(velocity[i].minus(travel).minus(slope.times(RESPONSE * duration)).times(decay));
            targets[i] = desired[i];
            while (!trails[i].isEmpty() && (trails[i].getFirst().time < oldest || trails[i].size() > 160)) {
                trails[i].removeFirst();
            }
        }
        sampled += (now - sampled) / SAMPLE * SAMPLE;
        previousTime = now;
    }

    private static Point position(Point start, Point travel, Point offset, Point slope, double dt) {
        double decay = Math.exp(-RESPONSE * dt);
        return start.plus(travel.times(dt)).plus(offset.times(decay - 1)).plus(slope.times(dt * decay));
    }

    public static final class Point {
        public final double x, y, z;

        public Point(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public Point plus(Point p) { return new Point(x + p.x, y + p.y, z + p.z); }
        public Point minus(Point p) { return new Point(x - p.x, y - p.y, z - p.z); }
        public Point times(double s) { return new Point(x * s, y * s, z * s); }
        public double length() { return Math.sqrt(x * x + y * y + z * z); }
    }

    public static final class Sample {
        public final Point point;
        public final long time;

        public Sample(Point point, long time) {
            this.point = point;
            this.time = time;
        }
    }
}
