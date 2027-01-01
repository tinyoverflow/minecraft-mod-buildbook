package me.tinyoverflow.buildbook.preview;

import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.selection.Placement;
import me.tinyoverflow.bookbinder.api.selection.Selection;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.count.BlockItems;
import me.tinyoverflow.buildbook.schematic.Layers;
import me.tinyoverflow.buildbook.schematic.Layout;
import me.tinyoverflow.buildbook.schematic.Schematic;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.Blueprint;
import me.tinyoverflow.buildbook.site.Fittings;
import me.tinyoverflow.buildbook.site.Sites;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;

/** Shows the schematic that the player places right now, and what is still missing of all that were placed in this world. */
public final class Preview {
    private static final float PLACING = .75f;
    private static final float PLACED = .55f;

    /** By the id of the site. */
    private static final Map<UUID, Ghost> GHOSTS = new HashMap<>();
    /** What the player places. Everything about it is null otherwise. */
    private static Ghost placing;
    private static Selection selection;
    private static Schematic schematic;
    private static Placement placement;
    /** The site that is moved, null if it is a new one. */
    private static UUID moved;
    private static long lastFrame;
    /** Since the picture before. */
    private static double seconds;

    private Preview() {}

    public static void register() {
        LevelRenderEvents.BEFORE_RENDER_PASS.register(context -> {
            if (!Shaders.areActive()) prepare(context.levelState().cameraRenderState);
        });
        LevelRenderEvents.AFTER_RENDER_PASS.register(context -> {
            if (!Shaders.areActive()) draw(context.levelState().cameraRenderState);
        });
    }

    /** Shaders would not know what to do with it, so it is drawn when they are done. */
    public static void drawAfterShaders(CameraRenderState camera) {
        if (!Shaders.areActive()) return;
        prepare(camera);
        draw(camera);
    }

    /**
     * Shows it as long as the selection is running.
     *
     * @param moved the site where it was until now, or null
     */
    public static void place(Selection selection, Schematic schematic, Placement placement, UUID moved) {
        endPlacing();
        Preview.selection = selection;
        Preview.schematic = schematic;
        Preview.placement = placement;
        Preview.moved = moved;
        tick();
    }

    /** While the player moves it. */
    public static void move(Placement placement) {
        Preview.placement = placement;
        tick();
    }

    /** Whether there is something, and everything of it can be seen. */
    public static boolean isReady() {
        return (placing != null || !GHOSTS.isEmpty()) && (placing == null || placing.isReady()) && GHOSTS.values().stream().allMatch(Ghost::isReady);
    }

    public static void tick() {
        var level = Minecraft.getInstance().level;
        if (level == null || Session.getNotebook() == null) {
            Marks.clear();
            LastBlocks.clear();
            endPlacing();
            GHOSTS.values().forEach(Ghost::close);
            GHOSTS.clear();
            return;
        }
        var plans = plans();
        if (selection != null) {
            if (Selection.getActive() == selection) placing = show(placing, schematic, placement, Layers.PLAIN, Layers.ALL);
            else finishPlacing(plans);
        }
        GHOSTS.entrySet().removeIf(it -> {
            var plan = plans.get(it.getKey());
            if (plan != null && Sites.getSchematic(plan) == it.getValue().getSchematic() && it.getValue().getLevel() == level) return false;
            it.getValue().close();
            return true;
        });
        plans.forEach((id, plan) -> {
            var known = Sites.getSchematic(plan);
            // It is still read, or it comes from what the player has just placed.
            if (known == null || selection != null && Selection.getActive() != selection) return;
            var before = GHOSTS.get(id);
            var place = plan.getDrawing().placement();
            int top = isPlanning() ? Layers.ALL : top(plan);
            var now = show(before, known, place, Sites.getLayers(plan), top == Layers.ALL ? top : top - place.limit().minY());
            var fittings = Sites.getFittings(plan);
            if (now != null && fittings != null) {
                var unwanted = Sites.unwanted(plan);
                now.setLooks(fittings.getLooks(unwanted));
                now.setMisfits(fittings.getMisfits(unwanted));
            }
            if (now == before) return;
            GHOSTS.put(id, now);
            Sites.look(plan);
        });
        Marks.tick(GHOSTS.values());
        LastBlocks.tick();
    }

    /** The highest layer in the world that can be seen. */
    private static int top(Site.Plan plan) {
        int current = Config.GHOST_LAYERS.get() == Config.Layer.ALL ? Layers.ALL : Sites.getLayer(plan);
        var box = plan.getDrawing().placement().box();
        // Without the slider, nobody could show the rest again.
        if (!Config.GHOST_HEIGHT.get() || plan.getHeight() >= box.height()) return current;
        return Math.min(current, box.minY() + plan.getHeight() - 1);
    }

    /** To put several buildings next to each other one has to see all of them completely, no matter what is chosen for the time after that. */
    private static boolean isPlanning() { return Config.GHOSTS_PLACING.get() && Selection.getActive() != null; }

    /** All that can be seen from here. */
    private static Map<UUID, Site.Plan> plans() {
        var all = new HashMap<UUID, Site.Plan>();
        if (!Config.GHOST.get() && !isPlanning()) return all;
        var notebook = Session.getNotebook();
        for (var project : notebook.getOpen()) {
            if (Config.GHOSTS.get() == Config.Shown.ACTIVE && project != notebook.getActive() && !isPlanning()) continue;
            if (project.getSite() instanceof Site.Plan plan && plan.getDrawing() != null && plan.getPlace().equals(Sites.getPlace()) && isNear(plan.getDrawing().placement().box())) all.put(plan.getId(), plan);
        }
        return all;
    }

    private static boolean isNear(BlockBox box) {
        var client = Minecraft.getInstance();
        var eye = client.gameRenderer.mainCamera().position();
        double x = Math.max(0, Math.max(box.minX() - eye.x, eye.x - box.maxX() - 1));
        double z = Math.max(0, Math.max(box.minZ() - eye.z, eye.z - box.maxZ() - 1));
        double reach = client.options.getEffectiveRenderDistance() * 16 + 16;
        return x * x + z * z < reach * reach;
    }

    /** Null if it does not fit to its place, because the file was changed. */
    private static Ghost show(Ghost ghost, Schematic schematic, Placement placement, Layers layers, int top) {
        var layout = Layout.of(schematic, placement);
        if (layout == null) {
            if (ghost != null) ghost.close();
            return null;
        }
        if (ghost == null) {
            ghost = new Ghost(schematic, Minecraft.getInstance().level);
            if (!Config.FITTINGS.get()) {
                var hidden = new byte[schematic.getFittings().size()];
                Arrays.fill(hidden, Fittings.HIDDEN);
                ghost.setLooks(hidden);
            }
        }
        ghost.setLayout(layout);
        ghost.setTop(layers, top);
        return ghost;
    }

    /** What was placed stays where it is, without making all of it again. */
    private static void finishPlacing(Map<UUID, Site.Plan> plans) {
        var plan = plans.values().stream().filter(it -> it.getDrawing().placement().equals(placement) && !GHOSTS.containsKey(it.getId())).findFirst().orElse(null);
        // It is read again.
        if (plan != null && Sites.isReading(plan)) return;
        if (plan != null && placing != null && Sites.getSchematic(plan) == schematic) {
            GHOSTS.put(plan.getId(), placing);
            placing = null;
            Sites.look(plan);
        }
        endPlacing();
    }

    private static void endPlacing() {
        if (placing != null) placing.close();
        placing = null;
        selection = null;
        schematic = null;
        placement = null;
        moved = null;
    }

    /** What a schematic wants at this place, or null. */
    static BlockState getPlanned(BlockPos pos) {
        for (Ghost ghost : GHOSTS.values()) {
            if (!ghost.getLayout().placement().box().contains(pos.getX(), pos.getY(), pos.getZ())) continue;
            var wanted = ghost.getWanted(pos);
            if (!wanted.isAir()) return wanted;
        }
        return null;
    }

    /** What is built correctly is not shown, and what is not wanted neither. Called with what stands in a section of the world. */
    public static void compare(Site.Plan site, long section, Blueprint.Blocks blocks, Set<String> unwanted) {
        Ghost ghost = GHOSTS.get(site.getId());
        if (ghost == null) return;
        Layout layout = ghost.getLayout();
        BlockBox box = layout.placement().box();
        var rotation = layout.rotation();
        var built = new HashMap<Long, BitSet>();
        var wrong = new HashMap<Long, BitSet>();
        int left = SectionPos.x(section) * 16;
        int bottom = SectionPos.y(section) * 16;
        int front = SectionPos.z(section) * 16;
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            if (!box.contains(left + x, bottom + y, front + z)) continue;
            int localX = layout.localX(left + x, front + z);
            int localY = layout.localY(bottom + y);
            int localZ = layout.localZ(left + x, front + z);
            BlockState wanted = ghost.getSchematic().get(localX, localY, localZ);
            if (wanted.isAir()) continue;
            long part = SectionPos.asLong(localX >> 4, localY >> 4, localZ >> 4);
            int index = GhostBlocks.index(localX, localY, localZ);
            var fit = BlockItems.fit(blocks.get(x, y, z), wanted.rotate(rotation), unwanted);
            built.computeIfAbsent(part, it -> copy(ghost.getBuilt(it))).set(index, fit == BlockItems.Fit.RIGHT);
            wrong.computeIfAbsent(part, it -> copy(ghost.getWrong(it))).set(index, fit == BlockItems.Fit.WRONG || fit == BlockItems.Fit.OTHER);
        }
        built.forEach((part, done) -> ghost.setBuilt(part, done, wrong.get(part)));
    }

    private static BitSet copy(BitSet known) { return known == null ? new BitSet() : (BitSet) known.clone(); }

    private static void prepare(CameraRenderState camera) {
        long now = System.nanoTime();
        seconds = Math.min((now - lastFrame) / 1e9, .1);
        lastFrame = now;
        Marks.prepare(camera, seconds);
        LastBlocks.prepare(camera, seconds);
    }

    private static void draw(CameraRenderState camera) {
        // First, so that the schematic lies above those that are behind it.
        Marks.drawLast();
        GHOSTS.forEach((id, ghost) -> {
            if (!id.equals(moved)) ghost.draw(camera.pos, camera.cullFrustum, seconds, PLACED);
        });
        if (placing != null) placing.draw(camera.pos, camera.cullFrustum, seconds, PLACING);
        LastBlocks.draw();
    }
}
