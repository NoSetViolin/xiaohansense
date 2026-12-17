package meteordevelopment.meteorclient.renderer;

import java.util.Deque;

import static meteordevelopment.meteorclient.renderer.NightWispMotion.*;

/** Integrate a round brush along the trail. There are no polygon joins to invert at a U-turn. */
public final class NightTrailPath {
    @FunctionalInterface
    public interface Brush {
        void draw(double x, double y, double radius, double weight);
    }

    public static void draw(Deque<Sample> samples, Point head, long now, double life, double aspect,
                            double width, Brush brush) {
        var history = samples.descendingIterator();
        Point start = head;
        long startTime = now;
        double distance = 0;
        double directionX = 0, directionY = 0;
        double visibility = 1;
        // Bound the visible arc during rapid swings. Fade it out before the cap, even on a single long frame.
        double limit = Math.min(1.35, width * 38);
        while (history.hasNext() && distance < limit) {
            Sample sample = history.next();
            double dx = (sample.point.x - start.x) * aspect;
            double dy = sample.point.y - start.y;
            double length = Math.hypot(dx, dy);
            if (length > 1e-8) {
                // Damp an older branch when a fast reversal folds it back onto the new stroke.
                // The reference tangent follows broad curves over a few brush radii.
                double tx = dx / length, ty = dy / length;
                double alignment = directionX * tx + directionY * ty;
                double turn = Math.max(0, -alignment);
                double attenuation = Math.exp(-3 * turn * turn * length / width);
                double follow = distance == 0 ? 1 : -Math.expm1(-length / (2.5 * width));
                directionX += (tx - directionX) * follow;
                directionY += (ty - directionY) * follow;
                double visible = Math.min(length, limit - distance);
                int steps = (int) Math.ceil(visible / (width * 0.32));
                double step = visible / steps;
                for (int i = 0; i < steps; i++) {
                    double along = (i + 0.5) * step;
                    double t = along / length;
                    double age = (now - startTime + (startTime - sample.time) * t) / (life * 1e9);
                    double travel = (distance + along) / limit;
                    double fade = Math.max(0, 1 - age) * (1 - travel * travel);
                    double radius = width * (0.54 + 0.46 * fade);
                    double weight = visibility * (1 - t * (1 - attenuation)) * fade * fade * step / radius;
                    brush.draw(start.x + (sample.point.x - start.x) * t,
                        start.y + (sample.point.y - start.y) * t, radius, weight);
                }
                visibility *= attenuation;
                if (visibility < 0.002) break;
                distance += length;
            }
            start = sample.point;
            startTime = sample.time;
        }
    }
}
