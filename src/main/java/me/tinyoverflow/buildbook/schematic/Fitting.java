package me.tinyoverflow.buildbook.schematic;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import me.tinyoverflow.buildbook.core.Contents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;

/**
 * Something in a schematic that is not a block: a frame, a painting, an armor stand, or what is written on a sign.
 * What is in it is only understood in a world, because items and paintings can be different in each of them.
 *
 * @param pos the block it is in. For a painting that is where the player clicks
 * @param at its exact place
 * @param facing away from the wall, null for signs and armor stands
 * @param data like Minecraft saves it, but only what can be built. So there are no names of players in it, for example
 */
public record Fitting(Kind kind, BlockPos pos, Vec3 at, Direction facing, CompoundTag data) {
    public enum Kind {
        SIGN("sign", "front_text", "back_text"),
        FRAME("item_frame", "Item", "ItemRotation", "Invisible"),
        GLOW_FRAME("glow_item_frame", "Item", "ItemRotation", "Invisible"),
        PAINTING("painting", "variant"),
        STAND("armor_stand", "equipment", "Rotation", "Pose", "Small", "ShowArms", "NoBasePlate", "Invisible");

        private final String id;
        private final List<String> keys;

        Kind(String id, String... keys) {
            this.id = "minecraft:" + id;
            this.keys = List.of(keys);
        }

        /** Of the entity and also of its item. */
        public String getId() { return id; }

        private static Kind find(String id) {
            String full = id.contains(":") ? id : "minecraft:" + id;
            for (Kind it : values()) if (it != SIGN && it.id.equals(full)) return it;
            return null;
        }
    }

    /** Without the hands, because in the normal game nobody can give something to them. */
    private static final List<String> ARMOR = List.of("head", "chest", "legs", "feet");

    private static CompoundTag only(CompoundTag tag, List<String> keys) {
        var data = new CompoundTag();
        for (String it : keys) if (tag.get(it) instanceof Tag value) data.put(it, value.copy());
        return data;
    }

    /** Null if nothing is written on it. */
    static Fitting ofSign(CompoundTag tag, BlockPos pos) {
        var data = only(tag, Kind.SIGN.keys);
        for (String side : Kind.SIGN.keys) data.getCompound(side).ifPresent(it -> it.remove("filtered_messages"));
        return Kind.SIGN.keys.stream().anyMatch(it -> hasText(data.getCompoundOrEmpty(it).get("messages"))) ? new Fitting(Kind.SIGN, pos, Vec3.atCenterOf(pos), null, data) : null;
    }

    private static boolean hasText(Tag text) {
        return switch (text) {
            case null -> false;
            case StringTag it -> !it.asString().orElse("").isBlank();
            case ListTag it -> it.stream().anyMatch(Fitting::hasText);
            // Everything else that can be in a text is always there, for example the name of a key.
            case CompoundTag it -> hasText(it.get("text")) || hasText(it.get("extra")) || Stream.of("translate", "keybind", "selector", "score", "nbt", "object").anyMatch(it::contains);
            default -> false;
        };
    }

    /** Whether there is a kind for an entity. */
    static boolean isKnown(String id) { return Kind.find(id) != null; }

    /** Null if it is something else, or broken. */
    static Fitting ofEntity(String id, CompoundTag tag, Vec3 at) {
        var kind = Kind.find(id);
        if (kind == null || !Double.isFinite(at.x) || !Double.isFinite(at.y) || !Double.isFinite(at.z)) return null;
        var data = only(tag, kind.keys);
        if (kind == Kind.STAND) return new Fitting(kind, BlockPos.containing(at), at, null, data);
        if (kind != Kind.PAINTING) return new Fitting(kind, BlockPos.containing(at), at, Direction.from3DDataValue(tag.getByteOr("Facing", (byte) 0)), data);
        if (data.getString("variant").isEmpty()) return null;
        var facing = Direction.from2DDataValue(tag.getByteOr("facing", tag.getByteOr("Facing", (byte) 0)));
        // Its place is in the middle, which is between two blocks if it is two or four blocks wide.
        var side = facing.getCounterClockWise();
        return new Fitting(kind, BlockPos.containing(at.x - side.getStepX() * .25, at.y - .25, at.z - side.getStepZ() * .25), at, facing, data);
    }

    Fitting moved(int x, int y, int z) { return new Fitting(kind, pos.offset(x, y, z), at.add(x, y, z), facing, data); }

    /** As Minecraft saves an entity. Not for signs. */
    public CompoundTag toEntity() {
        var tag = data.copy();
        tag.putString("id", kind.id);
        var place = new ListTag();
        for (double it : new double[] {at.x, at.y, at.z}) place.add(DoubleTag.valueOf(it));
        tag.put("Pos", place);
        if (facing == null) return tag;
        tag.putIntArray("block_pos", new int[] {pos.getX(), pos.getY(), pos.getZ()});
        if (kind == Kind.PAINTING) tag.putByte("facing", (byte) facing.get2DDataValue());
        else tag.putByte("Facing", (byte) facing.get3DDataValue());
        return tag;
    }

    /** The items it is made of. */
    public Contents items() {
        if (kind == Kind.SIGN) return Contents.NOTHING;
        var items = new HashMap<>(Map.of(kind.id, 1));
        var inside = kind == Kind.STAND ? ARMOR.stream().map(it -> data.getCompoundOrEmpty("equipment").getCompoundOrEmpty(it)) : Stream.of(data.getCompoundOrEmpty("Item"));
        for (var it : inside.collect(Collectors.toList())) it.getString("id").ifPresent(id -> items.merge(id, 1, Integer::sum));
        return new Contents(items);
    }
}
