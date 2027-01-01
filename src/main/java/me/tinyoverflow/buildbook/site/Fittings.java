package me.tinyoverflow.buildbook.site;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.buildbook.core.Contents;
import me.tinyoverflow.buildbook.core.Tally;
import me.tinyoverflow.buildbook.count.BlockItems;
import me.tinyoverflow.buildbook.count.Misfit;
import me.tinyoverflow.buildbook.count.Misfit.Side;
import me.tinyoverflow.buildbook.schematic.Fitting;
import me.tinyoverflow.buildbook.schematic.Layout;
import me.tinyoverflow.buildbook.schematic.Schematic;
import me.tinyoverflow.buildbook.settings.Config;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Compares frames, paintings, armor stands and texts on signs with those of a schematic.
 * Unlike blocks, the server only tells about them if they are near. The numbers are those of {@link Schematic#getFittings}.
 */
public final class Fittings {
    /** How something is shown in the preview. */
    public static final byte SHOWN = 0;
    public static final byte HIDDEN = 1;
    public static final byte WRONG = 2;

    private enum State { MISSING, PARTIAL, RIGHT, WRONG }

    /** In blocks. Some servers do not tell about frames that are farther away, so there it is not known whether one is missing. */
    private static final double NEAR = 28;
    /** Players place armor stands in steps of 45 degrees. */
    private static final float YAW = 23;
    private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private static final Tally NOTHING = new Tally();

    private record Found(State state, Tally tally, Misfit misfit) {
        private static final Found MISSING = new Found(State.MISSING, NOTHING, null);
    }

    private record Wall(BlockPos pos, Direction side) {}

    private static final class Entry {
        /** In the world. */
        private final Fitting fitting;
        /** The block of a sign, otherwise null. */
        private final BlockState block;
        /** Null if nobody was there yet. */
        private State state;
        private Tally tally = NOTHING;
        private Misfit misfit;
        /** What it seems to be now. It counts if it is still the same the next time, because the server tells about it a bit later. */
        private State next;
        /** Like it should be in the world, but not a part of it. */
        private Entity entity;
        private SignBlockEntity sign;
        private boolean broken;

        private Entry(Fitting fitting, BlockState block) {
            this.fitting = fitting;
            this.block = block;
        }

        private Entity getEntity(ClientLevel level) {
            if (entity == null && !broken) entity = fitting.create(level);
            broken = entity == null;
            return entity;
        }

        private SignBlockEntity getSign(ClientLevel level) {
            if (sign == null && !broken) sign = fitting.createSign(level, block);
            broken = sign == null;
            return sign;
        }
    }

    /** Null for what was cut off. */
    private final List<Entry> all = new ArrayList<>();
    private final Map<BlockPos, Entry> signs = new HashMap<>();
    private AABB bounds;
    private byte[] looks;
    /** What was found out the last time. */
    private byte[] wanted;
    private byte[] wantedOf;
    private Set<String> unwanted;
    private Map<BlockPos, Misfit> misfits = Map.of();
    private Tally tally = NOTHING;
    private boolean fresh;

    private Fittings() {}

    /** @param wanted whether they belong to the site. Otherwise they are only hidden */
    static Fittings of(Schematic schematic, Layout layout, boolean wanted) {
        var fittings = new Fittings();
        BlockBox box = layout.localBox();
        for (Fitting it : schematic.getFittings()) {
            var pos = it.pos();
            if (!wanted || !box.contains(pos.getX(), pos.getY(), pos.getZ())) {
                fittings.all.add(null);
                continue;
            }
            boolean sign = it.kind() == Fitting.Kind.SIGN;
            var entry = new Entry(it.placed(layout), sign ? schematic.get(pos.getX(), pos.getY(), pos.getZ()).rotate(layout.rotation()) : null);
            fittings.all.add(entry);
            if (sign) fittings.signs.put(entry.fitting.pos(), entry);
            var around = new AABB(entry.fitting.pos());
            fittings.bounds = fittings.bounds == null ? around : fittings.bounds.minmax(around);
        }
        fittings.looks = new byte[fittings.all.size()];
        for (int i = 0; i < fittings.looks.length; i++) if (fittings.all.get(i) == null) fittings.looks[i] = HIDDEN;
        return fittings;
    }

    static Fittings none() {
        var none = new Fittings();
        none.looks = new byte[0];
        return none;
    }

    /** The items of all of them. */
    List<Contents> getItems() { return all.stream().filter(it -> it != null).map(it -> it.fitting.items()).toList(); }

    /** How each one is shown. It is another array as soon as something changes. */
    public byte[] getLooks() { return looks; }

    /** Like above, but without those of which nothing is wanted. */
    public byte[] getLooks(Set<String> unwanted) {
        if (unwanted.isEmpty()) return looks;
        if (looks != wantedOf || !unwanted.equals(this.unwanted)) {
            wantedOf = looks;
            this.unwanted = unwanted;
            wanted = looks.clone();
            for (int i = 0; i < wanted.length; i++) if (all.get(i) != null && isUnwanted(all.get(i), unwanted)) wanted[i] = HIDDEN;
        }
        return wanted;
    }

    private static boolean isUnwanted(Entry entry, Set<String> unwanted) {
        // The text of a sign has no items, but goes with the sign.
        return entry.block != null ? BlockItems.isUnwanted(entry.block, unwanted) : !entry.fitting.items().isEmpty() && entry.fitting.items().without(unwanted).isEmpty();
    }

    public Map<BlockPos, Misfit> getMisfits() { return misfits; }

    public Map<BlockPos, Misfit> getMisfits(Set<String> unwanted) {
        if (unwanted.isEmpty() || misfits.isEmpty()) return misfits;
        var left = new HashMap<>(misfits);
        for (Entry it : all) if (it != null && it.misfit != null && isUnwanted(it, unwanted)) left.remove(it.fitting.pos());
        return left;
    }
    /** What is built of them. */
    Tally getTally() { return tally; }
    /** Whether something was seen for the first time in the last comparison. */
    boolean isFresh() { return fresh; }

    /** Where an item is missing. */
    List<BlockPos> findOpen(String item) {
        return all.stream().filter(it -> it != null && it.state != State.RIGHT && it.fitting.items().count(item) > it.tally.get(item).built() - it.tally.get(item).wrong()).map(it -> it.fitting.pos()).toList();
    }

    /** Those that are as they should be. */
    BitSet getRight() {
        var right = new BitSet();
        for (int i = 0; i < all.size(); i++) if (all.get(i) != null && all.get(i).state == State.RIGHT) right.set(i);
        return right;
    }

    /** What was known before the player left. */
    void restore(BitSet right) {
        right.stream().filter(it -> it < all.size() && all.get(it) != null).forEach(it -> {
            var entry = all.get(it);
            entry.state = State.RIGHT;
            entry.tally = built(entry.fitting.items());
        });
        update();
    }

    private static Tally built(Contents items) {
        var tally = new Tally();
        items.items().forEach((item, count) -> tally.add(item, count, 0));
        return tally;
    }

    private void update() {
        var looks = new byte[all.size()];
        var misfits = new HashMap<BlockPos, Misfit>();
        var tally = new Tally();
        for (int i = 0; i < looks.length; i++) {
            var entry = all.get(i);
            // A text on top of another one could not be read.
            boolean covered = entry != null && entry.state == State.WRONG && entry.block != null;
            looks[i] = entry == null || entry.state == State.RIGHT || covered ? HIDDEN : entry.state == State.WRONG ? WRONG : SHOWN;
            if (entry == null) continue;
            tally.add(entry.tally);
            if (entry.misfit != null) misfits.put(entry.fitting.pos(), entry.misfit);
        }
        if (!Arrays.equals(looks, this.looks)) this.looks = looks;
        this.misfits = Map.copyOf(misfits);
        this.tally = tally;
    }

    /** True if something is different than before. */
    boolean compare(ClientLevel level, Vec3 eye) {
        fresh = false;
        if (bounds == null) return false;
        var frames = new HashMap<Wall, ItemFrame>();
        var stands = new HashMap<BlockPos, ArmorStand>();
        var paintings = new ArrayList<Painting>();
        // A painting can begin outside of it.
        for (Entity it : level.getEntitiesOfClass(Entity.class, bounds.inflate(4))) {
            switch (it) {
                case ItemFrame frame -> frames.put(new Wall(frame.getPos(), frame.getDirection()), frame);
                case Painting painting -> paintings.add(painting);
                case ArmorStand stand -> stands.put(stand.blockPosition(), stand);
                default -> {}
            }
        }
        boolean changed = false;
        for (Entry entry : all) {
            if (entry == null) continue;
            var pos = entry.fitting.pos();
            boolean near = pos.distToCenterSqr(eye) < NEAR * NEAR && level.hasChunkAt(pos);
            var found = switch (entry.fitting.kind()) {
                case SIGN -> near ? compareSign(level, entry) : null;
                case FRAME, GLOW_FRAME -> compareFrame(level, entry, frames.get(new Wall(pos, entry.fitting.facing())));
                case PAINTING -> comparePainting(level, entry, paintings);
                case STAND -> compareStand(level, entry, stands.get(pos));
            };
            if (found == null || !near && found.state != State.RIGHT) continue;
            if (found.state != State.RIGHT && found.state != entry.state && found.state != entry.next) {
                entry.next = found.state;
                continue;
            }
            entry.next = found.state;
            // What is wrong is made of new items each time.
            if (found.state == entry.state && found.state != State.WRONG && found.tally.equals(entry.tally)) continue;
            changed |= found.state != entry.state || !found.tally.equals(entry.tally);
            fresh |= entry.state == null && found.state != State.MISSING;
            entry.state = found.state;
            entry.tally = found.tally;
            entry.misfit = found.misfit;
        }
        update();
        return changed;
    }

    private static Found compareFrame(ClientLevel level, Entry entry, ItemFrame there) {
        if (there == null || !(entry.getEntity(level) instanceof ItemFrame planned)) return Found.MISSING;
        String id = entry.fitting.kind().getId();
        var wanted = planned.getItem();
        var item = there.getItem();
        if (there.getType() != planned.getType()) return new Found(State.WRONG, NOTHING, new Misfit("frame", side(frameOf(there)), side(frameOf(planned))));
        var tally = new Tally().add(id, 1, 0);
        if (!ItemStack.isSameItem(item, wanted)) {
            return item.isEmpty() ? new Found(State.PARTIAL, tally, null) : new Found(State.WRONG, tally, new Misfit("item", side(item), side(wanted)));
        }
        if (wanted.isEmpty()) return new Found(State.RIGHT, tally, null);
        // Maps only have four ways.
        int ways = wanted.has(DataComponents.MAP_ID) ? 4 : 8;
        boolean turned = there.getRotation() % ways != planned.getRotation() % ways;
        tally.add(idOf(wanted), 1, turned ? 1 : 0);
        return !turned ? new Found(State.RIGHT, tally, null) : new Found(State.WRONG, tally, new Misfit(Misfit.TURNED,
            new Side(item.copy(), Component.literal(there.getRotation() % ways * 360 / ways + "°")), new Side(wanted, Component.literal(planned.getRotation() % ways * 360 / ways + "°"))));
    }

    private static ItemStack frameOf(ItemFrame frame) { return new ItemStack(frame.getType() == net.minecraft.world.entity.EntityTypes.GLOW_ITEM_FRAME ? Items.GLOW_ITEM_FRAME : Items.ITEM_FRAME); }
    private static String idOf(ItemStack item) { return BuiltInRegistries.ITEM.getKey(item.getItem()).toString(); }
    private static Side side(ItemStack item) { return new Side(item.copy(), item.isEmpty() ? Component.translatable("buildbook.mark.empty") : item.getHoverName()); }

    private static Found comparePainting(ClientLevel level, Entry entry, List<Painting> there) {
        Painting covering = null;
        for (Painting it : there) {
            if (it.getDirection() != entry.fitting.facing() || !it.getBoundingBox().inflate(4).contains(entry.fitting.at()) || !(entry.getEntity(level) instanceof Painting planned)) continue;
            if (it.getPos().equals(planned.getPos()) && it.getVariant().equals(planned.getVariant())) return new Found(State.RIGHT, built(entry.fitting.items()), null);
            boolean same = covering != null && covering.getVariant().equals(planned.getVariant());
            if (!same && it.getBoundingBox().deflate(.01).intersects(planned.getBoundingBox())) covering = it;
        }
        if (covering == null) return Found.MISSING;
        var planned = (Painting) entry.getEntity(level);
        var icon = new ItemStack(Items.PAINTING);
        var tally = new Tally().add(entry.fitting.kind().getId(), 1, 1);
        if (!covering.getVariant().equals(planned.getVariant())) return new Found(State.WRONG, tally, new Misfit("painting", new Side(icon, titleOf(covering)), new Side(icon, titleOf(planned))));
        return new Found(State.WRONG, tally, new Misfit("place", new Side(icon, shift(covering.getPos().subtract(planned.getPos()), planned.getDirection())), new Side(icon, Component.translatable("buildbook.mark.shift.none"))));
    }

    private static Component titleOf(Painting painting) {
        var variant = painting.getVariant();
        return variant.value().title().orElseGet(() -> Component.literal(variant.getRegisteredName()));
    }

    /** Seen from the front. */
    private static Component shift(BlockPos way, Direction facing) {
        var side = facing.getCounterClockWise();
        int right = way.getX() * side.getStepX() + way.getZ() * side.getStepZ();
        var parts = new ArrayList<String>();
        if (right != 0) parts.add(Component.translatable("buildbook.mark.shift." + (right > 0 ? "right" : "left"), Math.abs(right)).getString());
        if (way.getY() != 0) parts.add(Component.translatable("buildbook.mark.shift." + (way.getY() > 0 ? "up" : "down"), Math.abs(way.getY())).getString());
        return Component.literal(String.join(", ", parts));
    }

    private static Found compareStand(ClientLevel level, Entry entry, ArmorStand there) {
        if (there == null || !(entry.getEntity(level) instanceof ArmorStand planned)) return Found.MISSING;
        boolean turned = Math.abs(Mth.degreesDifference(there.getYRot(), planned.getYRot())) > YAW;
        var tally = new Tally().add(entry.fitting.kind().getId(), 1, turned ? 1 : 0);
        var icon = new ItemStack(Items.ARMOR_STAND);
        Misfit misfit = turned ? new Misfit(Misfit.TURNED, new Side(icon, way(there.getYRot())), new Side(icon, way(planned.getYRot()))) : null;
        boolean complete = true;
        for (EquipmentSlot slot : ARMOR) {
            var wanted = planned.getItemBySlot(slot);
            var item = there.getItemBySlot(slot);
            if (wanted.isEmpty()) continue;
            if (ItemStack.isSameItem(wanted, item)) tally.add(idOf(wanted), 1, 0);
            else if (item.isEmpty()) complete = false;
            else if (misfit == null) misfit = new Misfit("item", side(item), side(wanted));
        }
        return new Found(misfit != null ? State.WRONG : complete ? State.RIGHT : State.PARTIAL, tally, misfit);
    }

    /** The word for a direction, see the ways of {@link me.tinyoverflow.buildbook.count.Mistake}. */
    private static Component way(float yaw) {
        var winds = List.of("south", "southwest", "west", "northwest", "north", "northeast", "east", "southeast");
        return Component.translatable("buildbook.mark.way." + winds.get(Math.floorMod(Math.round(yaw / 45), winds.size())));
    }

    private static Found compareSign(ClientLevel level, Entry entry) {
        if (BlockItems.fit(level.getBlockState(entry.fitting.pos()), entry.block) != BlockItems.Fit.RIGHT || !(level.getBlockEntity(entry.fitting.pos()) instanceof SignBlockEntity there)) return Found.MISSING;
        var planned = entry.getSign(level);
        if (planned == null || !Config.SIGNS.get()) return new Found(State.RIGHT, NOTHING, null);
        boolean missing = false;
        for (SignTextSlot it : SignTextSlot.values()) {
            var wanted = lines(planned, it);
            var now = lines(there, it);
            if (now.equals(wanted)) continue;
            if (now.stream().allMatch(String::isEmpty)) {
                missing = true;
                continue;
            }
            var icon = new ItemStack(entry.block.getBlock());
            return new Found(State.WRONG, NOTHING, new Misfit("text", new Side(icon, inOne(now)), new Side(icon, inOne(wanted))));
        }
        return missing ? Found.MISSING : new Found(State.RIGHT, NOTHING, null);
    }

    private static List<String> lines(SignBlockEntity sign, SignTextSlot side) { return sign.getText(side).getMessages(false).stream().map(it -> it.getString().strip()).toList(); }

    private static Component inOne(List<String> lines) {
        String text = lines.stream().filter(it -> !it.isEmpty()).collect(Collectors.joining(" / "));
        return text.isEmpty() ? CommonComponents.EMPTY.copy().append(Component.translatable("buildbook.mark.empty")) : Component.literal(text);
    }

    /** What should be written on a sign, null if there is none or if it stays empty. */
    List<String> getText(ClientLevel level, BlockPos pos, SignTextSlot side) {
        var entry = signs.get(pos);
        var sign = entry == null ? null : entry.getSign(level);
        if (sign == null) return null;
        var lines = lines(sign, side);
        return lines.stream().allMatch(String::isEmpty) ? null : lines;
    }

    /** The painting that should cover this place on a wall, but is not there yet. Null if there is none. */
    Painting findPainting(ClientLevel level, BlockPos pos, Direction facing) {
        var point = Vec3.atCenterOf(pos).relative(facing, -.46875);
        for (Entry it : all) {
            if (it == null || it.fitting.kind() != Fitting.Kind.PAINTING || it.state == State.RIGHT || it.fitting.facing() != facing || it.fitting.at().distanceToSqr(point) > 256) continue;
            if (it.getEntity(level) instanceof Painting painting && painting.getBoundingBox().inflate(.01).contains(point)) return painting;
        }
        return null;
    }
}
