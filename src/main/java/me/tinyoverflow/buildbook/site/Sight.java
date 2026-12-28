package me.tinyoverflow.buildbook.site;

import net.minecraft.world.phys.Vec3;

/** Where the player looks from, and in which direction. The direction has the length 1. */
record Sight(Vec3 eye, Vec3 direction) {
    /**
     * The place on a line that is closest to where the player looks, as a distance from the start. NaN if there is none in front of them.
     * Never far away, although they can look almost along the line.
     */
    double along(Vec3 start, Vec3 line) {
        Vec3 way = eye.subtract(start);
        double both = line.dot(direction);
        double apart = 1 - both * both;
        // They look along the line, so every place on it is the same to them.
        if (apart < 1e-3) return Double.NaN;
        double middle = line.dot(way);
        double ahead = (both * middle - direction.dot(way)) / apart;
        if (ahead < 0) return Double.NaN;
        double reach = reach(way.subtract(line.scale(middle)).length());
        return middle + Math.clamp(ahead * both, -reach, reach);
    }

    /** Where they look at this height. Null if that is nowhere, or too far away. */
    Vec3 at(double y, double range) {
        double distance = (y - eye.y) / direction.y;
        return distance >= 0 && distance <= range ? eye.add(direction.scale(distance)) : null;
    }

    /** The place this far away, not counting the height: to look up means up, and to look aside means aside. */
    Vec3 around(double distance) {
        double flat = Math.max(direction.horizontalDistance(), 1e-6);
        double reach = reach(distance);
        return eye.add(direction.x / flat * distance, Math.clamp(direction.y / flat * distance, -reach, reach), direction.z / flat * distance);
    }

    /** How far something can be pulled at once. For more they have to fly there. */
    static double reach(double distance) { return 2 * distance + 8; }

    /** How far away a place is from the middle of the screen, compared to its distance. */
    double miss(Vec3 place) {
        Vec3 way = place.subtract(eye);
        double ahead = way.dot(direction);
        return ahead <= 0 ? Double.MAX_VALUE : way.subtract(direction.scale(ahead)).length() / ahead;
    }
}
