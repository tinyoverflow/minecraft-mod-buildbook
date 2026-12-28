package me.tinyoverflow.buildbook.site;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.joml.Matrix4d;
import org.joml.Vector3d;

/**
 * A project of Blockbench with its cubes, groups, textures and keyframes, so that a resource pack can bring its own one.
 * Everything that is not a cube is left out, and values of keyframes have to be numbers.
 */
final class AnimatedModel {
    /** @param parent -1 if it is not inside of another one */
    private record Bone(int parent, Vector3d origin, Vector3d rotation) {}

    /**
     * @param points clockwise, as seen from outside, and with their place in the texture from 0 to 1 in the same order
     * @param bone -1 if it does not move
     */
    record Face(Vector3d[] points, float[] u, float[] v, int texture, int bone) {}

    private record Key(double time, String curve, Vector3d before, Vector3d after, boolean split, double[][] handles) {}

    /** The keys of each bone for its place, rotation and size, null if there are none. */
    record Clip(double length, boolean loops, Map<Integer, List<List<Key>>> bones) {}

    /** Place, rotation and size of each bone, compared to how the model was built. */
    static final class Pose {
        private final Vector3d[][] values;

        private Pose(int bones) {
            values = new Vector3d[bones][];
            for (int i = 0; i < bones; i++) values[i] = new Vector3d[] {new Vector3d(), new Vector3d(), new Vector3d(1)};
        }

        /** @param part 0 is this one, 1 is the other one */
        Pose mix(Pose other, double part) {
            var mixed = new Pose(values.length);
            for (int i = 0; i < values.length; i++) for (int k = 0; k < 3; k++) values[i][k].lerp(other.values[i][k], part, mixed.values[i][k]);
            return mixed;
        }
    }

    private static final String[] CHANNELS = {"position", "rotation", "scale"};
    private static final String[] SIDES = {"north", "south", "west", "east", "up", "down"};
    /** Where the texture of each side has its upper end and its right end. */
    private static final Vector3d[][] DIRECTIONS = {
        {new Vector3d(0, 0, -1), new Vector3d(0, 1, 0), new Vector3d(-1, 0, 0)}, {new Vector3d(0, 0, 1), new Vector3d(0, 1, 0), new Vector3d(1, 0, 0)},
        {new Vector3d(-1, 0, 0), new Vector3d(0, 1, 0), new Vector3d(0, 0, 1)}, {new Vector3d(1, 0, 0), new Vector3d(0, 1, 0), new Vector3d(0, 0, -1)},
        {new Vector3d(0, 1, 0), new Vector3d(0, 0, -1), new Vector3d(1, 0, 0)}, {new Vector3d(0, -1, 0), new Vector3d(0, 0, 1), new Vector3d(1, 0, 0)}};

    private final List<Bone> bones = new ArrayList<>();
    private final List<Face> faces = new ArrayList<>();
    private final List<byte[]> textures = new ArrayList<>();
    private final Map<String, Clip> clips = new HashMap<>();
    private final Map<String, Integer> boneIds = new HashMap<>();
    private final Map<String, Integer> boneOfElement = new HashMap<>();
    private final Map<String, Integer> textureIds = new HashMap<>();

    List<Face> faces() { return faces; }
    /** As PNG files. */
    List<byte[]> textures() { return textures; }

    /** @throws RuntimeException if something is missing or cannot be used here */
    AnimatedModel(JsonObject project) {
        // Older versions of Blockbench save some directions of the movements the other way round.
        boolean old = Integer.parseInt(project.getAsJsonObject("meta").get("format_version").getAsString().split("\\.")[0]) < 5;
        for (var it : list(project, "textures")) {
            var texture = it.getAsJsonObject();
            String source = text(texture, "source", "");
            if (!source.startsWith("data:image/png;base64,")) throw new IllegalArgumentException("A texture is not saved inside of the project");
            if (texture.has("uuid")) textureIds.put(texture.get("uuid").getAsString(), textures.size());
            textures.add(Base64.getDecoder().decode(source.substring(source.indexOf(',') + 1)));
        }
        Map<String, JsonObject> groups = new HashMap<>();
        for (var it : list(project, "groups")) groups.put(it.getAsJsonObject().get("uuid").getAsString(), it.getAsJsonObject());
        addGroups(list(project, "outliner"), -1, groups);
        var size = project.getAsJsonObject("resolution");
        for (var it : list(project, "elements")) addCube(it.getAsJsonObject(), number(size, "width", 16), number(size, "height", 16));
        for (var it : list(project, "animations")) addClip(it.getAsJsonObject(), old);
        if (faces.isEmpty()) throw new IllegalArgumentException("There are no cubes with a texture");
    }

    Clip clip(String name) {
        var clip = clips.get(name);
        if (clip == null) throw new IllegalArgumentException("There is no animation with the name " + name);
        return clip;
    }

    private void addGroups(JsonArray items, int parent, Map<String, JsonObject> groups) {
        for (var it : items) {
            if (it.isJsonPrimitive()) {
                boneOfElement.put(it.getAsString(), parent);
                continue;
            }
            var item = it.getAsJsonObject();
            String id = item.get("uuid").getAsString();
            // Since version 5 the rest of a group is in a list of its own.
            var group = groups.getOrDefault(id, item);
            boneIds.put(id, bones.size());
            bones.add(new Bone(parent, vector(group, "origin"), vector(group, "rotation")));
            addGroups(list(item, "children"), bones.size() - 1, groups);
        }
    }

    private void addCube(JsonObject cube, double width, double height) {
        if (!text(cube, "type", "cube").equals("cube") || !flag(cube, "visibility", true) || !flag(cube, "export", true) || !cube.has("faces")) return;
        double more = number(cube, "inflate", 0);
        var from = vector(cube, "from").sub(more, more, more);
        var to = vector(cube, "to").add(more, more, more);
        var middle = new Vector3d(from).lerp(to, .5);
        var half = new Vector3d(to).sub(from).mul(.5);
        var turn = turned(new Matrix4d(), vector(cube, "origin"), new Vector3d(), vector(cube, "rotation"), new Vector3d(1));
        for (int side = 0; side < SIDES.length; side++) {
            var face = cube.getAsJsonObject("faces").getAsJsonObject(SIDES[side]);
            Integer texture = face == null ? null : textureOf(face.get("texture"));
            if (texture == null) continue;
            var uv = face.getAsJsonArray("uv");
            float[] u = {uv.get(0).getAsFloat(), uv.get(2).getAsFloat(), uv.get(2).getAsFloat(), uv.get(0).getAsFloat()};
            float[] v = {uv.get(1).getAsFloat(), uv.get(1).getAsFloat(), uv.get(3).getAsFloat(), uv.get(3).getAsFloat()};
            int quarters = (int) Math.round(number(face, "rotation", 0) / 90);
            var directions = DIRECTIONS[side];
            var points = new Vector3d[4];
            var us = new float[4];
            var vs = new float[4];
            for (int i = 0; i < 4; i++) {
                var way = new Vector3d(directions[0]).fma(i < 2 ? 1 : -1, directions[1]).fma(i == 1 || i == 2 ? 1 : -1, directions[2]);
                points[i] = turn.transformPosition(way.mul(half).add(middle));
                int k = Math.floorMod(i - quarters, 4);
                us[i] = (float) (u[k] / width);
                vs[i] = (float) (v[k] / height);
            }
            faces.add(new Face(points, us, vs, texture, boneOfElement.getOrDefault(text(cube, "uuid", ""), -1)));
        }
    }

    /** Null if a side has none. */
    private Integer textureOf(JsonElement json) {
        if (json == null || json.isJsonNull() || json.getAsJsonPrimitive().isBoolean()) return null;
        Integer texture = json.getAsJsonPrimitive().isNumber() ? Integer.valueOf(json.getAsInt()) : textureIds.get(json.getAsString());
        return texture != null && texture >= 0 && texture < textures.size() ? texture : null;
    }

    private void addClip(JsonObject json, boolean old) {
        Map<Integer, List<List<Key>>> tracks = new HashMap<>();
        if (json.has("animators")) for (var it : json.getAsJsonObject("animators").entrySet()) {
            Integer bone = boneIds.get(it.getKey());
            if (bone == null) continue;
            List<List<Key>> channels = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
            for (var key : list(it.getValue().getAsJsonObject(), "keyframes")) {
                int channel = List.of(CHANNELS).indexOf(text(key.getAsJsonObject(), "channel", ""));
                if (channel >= 0) channels.get(channel).add(readKey(key.getAsJsonObject(), channel, old));
            }
            channels.forEach(keys -> keys.sort(Comparator.comparingDouble(Key::time)));
            tracks.put(bone, channels);
        }
        clips.put(text(json, "name", ""), new Clip(number(json, "length", 0), text(json, "loop", "once").equals("loop"), tracks));
    }

    private static Key readKey(JsonObject json, int channel, boolean old) {
        double usual = channel == 2 ? 1 : 0;
        var signs = !old || channel == 2 ? new Vector3d(1) : new Vector3d(-1, channel == 1 ? -1 : 1, 1);
        var points = json.getAsJsonArray("data_points");
        var values = new Vector3d[points.size()];
        for (int i = 0; i < values.length; i++) {
            var point = points.get(i).getAsJsonObject();
            values[i] = new Vector3d(number(point, "x", usual), number(point, "y", usual), number(point, "z", usual)).mul(signs);
        }
        double[][] handles = {handle(json, "bezier_left_time", -.1), handle(json, "bezier_left_value", 0), handle(json, "bezier_right_time", .1), handle(json, "bezier_right_value", 0)};
        for (int i = 1; i < 4; i += 2) for (int axis = 0; axis < 3; axis++) handles[i][axis] *= signs.get(axis);
        return new Key(number(json, "time", 0), text(json, "interpolation", "linear"), values[0], values[values.length - 1], values.length > 1, handles);
    }

    private static double[] handle(JsonObject json, String name, double usual) {
        if (!json.has(name)) return new double[] {usual, usual, usual};
        var it = vector(json, name);
        return new double[] {it.x, it.y, it.z};
    }

    Pose pose(Clip clip, double seconds) {
        double time = clip.loops && clip.length > 0 ? seconds % clip.length : Math.min(seconds, clip.length);
        var pose = new Pose(bones.size());
        clip.bones.forEach((bone, channels) -> {
            for (int channel = 0; channel < 3; channel++) {
                var keys = channels.get(channel);
                if (!keys.isEmpty()) for (int axis = 0; axis < 3; axis++) pose.values[bone][channel].setComponent(axis, value(keys, time, axis));
            }
        });
        return pose;
    }

    /** The same curves as in Blockbench. */
    private static double value(List<Key> keys, double time, int axis) {
        int next = 0;
        while (next < keys.size() && keys.get(next).time <= time) next++;
        if (next == 0) return keys.getFirst().before.get(axis);
        Key a = keys.get(next - 1);
        if (next == keys.size() || a.curve.equals("step")) return a.after.get(axis);
        Key b = keys.get(next);
        double part = (time - a.time) / (b.time - a.time);
        double from = a.after.get(axis);
        double to = b.before.get(axis);
        if (a.curve.equals("catmullrom") || b.curve.equals("catmullrom")) {
            double before = next > 1 && !a.split ? keys.get(next - 2).after.get(axis) : from;
            double after = next + 1 < keys.size() && !b.split ? keys.get(next + 1).before.get(axis) : to;
            double start = (to - before) / 2;
            double end = (after - from) / 2;
            return ((2 * (from - to) + start + end) * part + 3 * (to - from) - 2 * start - end) * part * part + start * part + from;
        }
        if (a.curve.equals("bezier") || b.curve.equals("bezier")) return bezier(a, b, part, axis);
        return from + (to - from) * part;
    }

    private static double bezier(Key a, Key b, double part, int axis) {
        double gap = b.time - a.time;
        boolean right = a.curve.equals("bezier");
        boolean left = b.curve.equals("bezier");
        double t1 = right ? Math.clamp(a.handles[2][axis] / gap, 0, 1) : 0;
        double t2 = left ? 1 + Math.clamp(b.handles[0][axis] / gap, -1, 0) : 1;
        double low = 0;
        double high = 1;
        for (int i = 0; i < 30; i++) {
            double middle = (low + high) / 2;
            if (cubic(0, t1, t2, 1, middle) < part) low = middle;
            else high = middle;
        }
        double from = a.after.get(axis);
        double to = b.before.get(axis);
        return cubic(from, from + (right ? a.handles[3][axis] : 0), to + (left ? b.handles[1][axis] : 0), to, low);
    }

    private static double cubic(double a, double b, double c, double d, double t) {
        double rest = 1 - t;
        return rest * rest * rest * a + 3 * rest * rest * t * b + 3 * rest * t * t * c + t * t * t * d;
    }

    /** How each bone moves the points of its faces. */
    Matrix4d[] move(Pose pose) {
        var moves = new Matrix4d[bones.size()];
        for (int i = 0; i < moves.length; i++) {
            var bone = bones.get(i);
            var values = pose.values[i];
            // A group always comes after the one it is in.
            var start = bone.parent < 0 ? new Matrix4d() : new Matrix4d(moves[bone.parent]);
            moves[i] = turned(start, bone.origin, values[0], new Vector3d(bone.rotation).add(values[1]), values[2]);
        }
        return moves;
    }

    /** The outermost group that a bone is in. */
    int root(int bone) {
        while (bone >= 0 && bones.get(bone).parent >= 0) bone = bones.get(bone).parent;
        return bone;
    }

    int countBones() { return bones.size(); }

    private static Matrix4d turned(Matrix4d start, Vector3d origin, Vector3d moved, Vector3d rotation, Vector3d scale) {
        return start.translate(origin).translate(moved).rotateZYX(Math.toRadians(rotation.z), Math.toRadians(rotation.y), Math.toRadians(rotation.x)).scale(scale).translate(-origin.x, -origin.y, -origin.z);
    }

    private static boolean has(JsonObject json, String name) { return json.has(name) && !json.get(name).isJsonNull(); }
    private static JsonArray list(JsonObject json, String name) { return has(json, name) ? json.getAsJsonArray(name) : new JsonArray(); }
    private static String text(JsonObject json, String name, String usual) { return has(json, name) ? json.get(name).getAsString() : usual; }
    private static boolean flag(JsonObject json, String name, boolean usual) { return has(json, name) ? json.get(name).getAsBoolean() : usual; }

    /** Blockbench also saves numbers as text. */
    private static double number(JsonObject json, String name, double usual) {
        String text = text(json, name, "").strip();
        return text.isEmpty() ? usual : Double.parseDouble(text);
    }

    private static Vector3d vector(JsonObject json, String name) {
        var list = list(json, name);
        return list.isEmpty() ? new Vector3d() : new Vector3d(list.get(0).getAsDouble(), list.get(1).getAsDouble(), list.get(2).getAsDouble());
    }
}
