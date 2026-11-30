package fox.ryukkun_.vividmotion.platform;

import fox.ryukkun_.ParticleUtil;
import fox.ryukkun_.ParticleUtil_1_12_R1;
import fox.ryukkun_.ParticleUtil_1_13_R1;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public final class ParticleManager {
    private static final ParticleUtil PARTICLE_UTIL =
            MCVersion.isNewerThan(MCVersion.v1_13_R1)
                    ? new ParticleUtil_1_13_R1()
                    : new ParticleUtil_1_12_R1();

    private ParticleManager() {}

    public static void spawnSquare(Location start, Location finish, Player player, Particle particle) {
        spawnSquare(start, finish, player, particle, 0, 0, 0);
    }

    public static void spawnSquare(Location start, Location finish, Player player, Particle particle, int r, int g, int b) {
        List<Location> locations = new ArrayList<>();
        locations.add(start);
        locations.add(finish);

        double step = 0.08;
        addAxisPoints(locations, start, finish, step,
                Math.abs(start.getX() - finish.getX()) - step,
                (start.getX() - finish.getX()) < 0 ? step : -step, 0, 0);
        addAxisPoints(locations, start, finish, step,
                Math.abs(start.getY() - finish.getY()) - step,
                0, (start.getY() - finish.getY()) < 0 ? step : -step, 0);
        addAxisPoints(locations, start, finish, step,
                Math.abs(start.getZ() - finish.getZ()) - step,
                0, 0, (start.getZ() - finish.getZ()) < 0 ? step : -step);

        spawnLocations(locations, player, particle, r, g, b);
    }

    private static void spawnLocations(List<Location> locations, Player player, Particle particle, int r, int g, int b) {
        try {
            if (particle == Particle.REDSTONE) {
                for (Location l : locations) {
                    PARTICLE_UTIL.spawnParticle(player, l, r, g, b);
                }
            } else {
                for (Location l : locations) {
                    player.spawnParticle(particle, l, 1, 0, 0, 0, 0);
                }
            }
        } catch (Exception e) {
            Bukkit.getLogger().warning("Failed to spawn particle: " + e.getMessage());
        }
    }

    private static void addAxisPoints(
            List<Location> out,
            Location start,
            Location finish,
            double step,
            double distance,
            double dx,
            double dy,
            double dz
    ) {
        if (distance <= 0.0) {
            return;
        }
        Location a = start.clone();
        Location b = finish.clone();
        for (double d = 0.0; d < distance; d += step) {
            a.add(dx, dy, dz);
            b.add(-dx, -dy, -dz);
            out.add(a.clone());
            out.add(b.clone());
        }
    }
}
