package me.tinyoverflow.buildbook.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

class AnimatedModelTest {
    private static JsonObject read(String name) {
        return JsonParser.parseReader(new InputStreamReader(AnimatedModelTest.class.getResourceAsStream("/assets/buildbook/blockbench/" + name + ".bbmodel"))).getAsJsonObject();
    }

    /** The outermost point in a direction. */
    private static double reach(AnimatedModel model, String clip, double seconds, Vector3d way) {
        var moves = model.move(model.pose(model.clip(clip), seconds));
        double most = Double.NEGATIVE_INFINITY;
        for (var face : model.faces()) for (var it : face.points()) most = Math.max(most, moves[face.bone()].transformPosition(new Vector3d(it)).dot(way));
        return most;
    }

    @Test
    void allFacesLookOutwards() {
        for (var name : new String[] {"corner", "side"}) {
            var model = new AnimatedModel(read(name));
            // Six for each cube, whose center is in the middle of them.
            for (int i = 0; i < model.faces().size(); i += 6) {
                var middle = new Vector3d();
                for (int k = i; k < i + 6; k++) for (var it : model.faces().get(k).points()) middle.add(it);
                middle.div(24);
                for (int k = i; k < i + 6; k++) {
                    var it = model.faces().get(k).points();
                    var outside = new Vector3d(it[2]).sub(it[0]).cross(new Vector3d(it[1]).sub(it[0]));
                    assertTrue(outside.dot(new Vector3d(it[0]).sub(middle)) > 0, name + " " + k);
                }
            }
        }
    }

    @Test
    void theArrowOfASideBouncesOnlyOnItsWayOut() {
        var model = new AnimatedModel(read("side"));
        var up = new Vector3d(0, 1, 0);
        assertEquals(14, reach(model, "show", 9, up), 1e-6);
        assertTrue(reach(model, "show", .15, up) > 16);
        assertEquals(1.2, reach(model, "hide", 9, up), 1e-6);
        double last = reach(model, "hide", 0, up);
        assertEquals(14, last, 1e-6);
        for (double time = 0; time < .3; time += .005) {
            double now = reach(model, "hide", time, up);
            assertTrue(now <= last + 1e-6, "comes out again at " + time);
            last = now;
        }
    }

    @Test
    void nothingIsBehindThePlate() {
        var model = new AnimatedModel(read("side"));
        for (var clip : new String[] {"show", "hide"}) for (double time = 0; time < .5; time += .01)
            assertTrue(reach(model, clip, time, new Vector3d(0, -1, 0)) <= -.2 + 1e-6, clip + " " + time);
    }

    @Test
    void theArrowsOfACornerBounceOnlyOnTheirWayOut() {
        var model = new AnimatedModel(read("corner"));
        for (var way : new Vector3d[] {new Vector3d(1, 0, 0), new Vector3d(0, -1, 0), new Vector3d(0, 0, 1)}) {
            var back = new Vector3d(way).negate();
            // Only the knot is left, which is 3 to each side.
            assertEquals(3, reach(model, "show", 0, way), 1e-6);
            assertTrue(reach(model, "show", .15, way) > 19);
            assertEquals(16, reach(model, "show", 9, way), 1e-6);
            assertEquals(3, reach(model, "hide", 9, way), 1e-6);
            double last = 16;
            for (double time = 0; time < .5; time += .005) {
                double now = reach(model, "hide", time, way);
                assertTrue(now <= last + 1e-6, "comes out again at " + time);
                last = now;
                for (var clip : new String[] {"show", "hide"}) assertTrue(reach(model, clip, time, back) < 3.8, "sticks out behind at " + time);
            }
        }
    }

    @Test
    void saysWhatIsMissing() {
        var model = new AnimatedModel(read("side"));
        assertThrows(IllegalArgumentException.class, () -> model.clip("wobble"));
        var noTexture = read("side");
        noTexture.getAsJsonArray("textures").get(0).getAsJsonObject().remove("source");
        assertThrows(IllegalArgumentException.class, () -> new AnimatedModel(noTexture));
        assertThrows(RuntimeException.class, () -> new AnimatedModel(new JsonObject()));
    }
}
