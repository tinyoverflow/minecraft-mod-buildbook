package me.tinyoverflow.buildbook.site;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import me.tinyoverflow.bookbinder.api.Skins;
import me.tinyoverflow.bookbinder.api.TextLayout;
import me.tinyoverflow.buildbook.Names;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.core.Box;
import me.tinyoverflow.buildbook.core.Handle;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.mixin.CameraAccessor;
import me.tinyoverflow.buildbook.settings.Config;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Lets the player mark out a building site in the world: two corners on the ground, then the height, and at the end they can pull at each corner and side.
 * The mouse wheel moves everything block by block.
 */
public final class CornerPicker {
    private enum Step { FIRST, SECOND, HEIGHT, ADJUST }

    /** Blocks that the camera can be away from the player, and that it can see. */
    static final int RANGE = 128;
    /** How far away the corner is if there is nothing in sight. */
    private static final int AHEAD = 8;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int WIDTH = 150;
    /** Bright enough to stand out from grass, also with shaders. */
    static final int GREEN = 0x7dffa8;

    private static Project project;
    private static ClientLevel level;
    /** Null on foot. */
    private static FreeCamera camera;
    private static CameraType before;
    private static Step step;
    private static BlockPos first;
    /** What a click would choose, null while there is nothing to choose. */
    private static BlockPos target;
    /** The block below or above it that the player looks at. */
    private static BlockPos aim;
    /** Blocks between the two, negative if the corner is below. */
    private static int raised;
    /** Some mice and touchpads scroll less than a whole step at once. */
    private static double scrolled;
    /** Null until there is a corner. */
    private static Box box;
    /** Follows the box smoothly. */
    private static AABB shown;
    private static Fittings fittings;
    private static Handle hovered;
    /** What the player pulls at, and the box and the place where they began. */
    private static Handle held;
    private static Box heldBox;
    private static Vec3 heldAt;
    /** Where they looked at that moment. The height uses the first one too. */
    private static double heldAlong;
    private static Vec3 heldPlace;
    private static double heldDistance;
    /** Whether they looked almost straight down at a corner, or straight at a side. */
    private static boolean heldAhead;
    /** Set if an existing site is changed. */
    private static Box old;
    private static long lastFrame;
    private static float health;
    private static int hurtTime;
    private static boolean tooLarge;

    private CornerPicker() {}

    public static boolean isActive() { return project != null; }
    /** Whether the player stays behind while the camera flies. */
    public static boolean isFlying() { return camera != null; }
    public static Entity getCamera() { return camera; }
    /** What is marked so far, null if there is nothing yet. */
    public static Box getBox() { return box; }
    /** False while the camera is still inside of the player, or almost. */
    public static boolean isPlayerInView() {
        var player = Minecraft.getInstance().player;
        return camera != null && player != null && !player.getBoundingBox().inflate(.4).contains(camera.getEyePosition());
    }

    /** Whether the site of a project is close enough to change it. */
    public static boolean canAdjust(Project project) {
        var player = Minecraft.getInstance().player;
        return player != null && project.getSite() instanceof Site.Corners site && site.getPlace().equals(Sites.getPlace())
            && boundsOf(site.getBox()).distanceToSqr(player.getEyePosition()) < RANGE * RANGE;
    }

    /** The player pulls at the site that is there already. */
    public static void adjust(Project chosen) {
        start(chosen);
        old = box = ((Site.Corners) chosen.getSite()).getBox();
        step = Step.ADJUST;
    }

    public static void start(Project chosen) {
        Minecraft client = Minecraft.getInstance();
        stop();
        project = chosen;
        level = client.level;
        step = Step.FIRST;
        first = target = aim = null;
        raised = 0;
        scrolled = 0;
        box = old = null;
        shown = null;
        fittings = new Fittings();
        hovered = held = null;
        tooLarge = false;
        health = client.player.getHealth();
        hurtTime = client.player.hurtTime;
        client.gui.setScreen(null);
        if (!Config.CAMERA.get()) return;
        before = client.options.getCameraType();
        client.options.setCameraType(CameraType.FIRST_PERSON);
        camera = new FreeCamera(client.player);
        see(client, camera);
    }

    /** At once, otherwise the view would sink or rise for a moment. */
    private static void see(Minecraft client, Entity entity) {
        client.setCameraEntity(entity);
        var view = (CameraAccessor) client.gameRenderer.mainCamera();
        view.setEyeHeight(entity.getEyeHeight());
        view.setEyeHeightOld(entity.getEyeHeight());
    }

    public static void stop() {
        project = null;
        level = null;
        if (camera == null) return;
        Minecraft client = Minecraft.getInstance();
        if (client.getCameraEntity() == camera && client.player != null) see(client, client.player);
        client.options.setCameraType(before);
        camera = null;
    }

    /** Escape goes back to the book. */
    public static void cancel() {
        Project chosen = project;
        stop();
        Minecraft.getInstance().gui.setScreen(BuildScreen.at(chosen, false));
    }

    private static void finish(Minecraft client) {
        Project chosen = project;
        boolean asks = !box.equals(old);
        if (asks && old == null) Sites.choose(chosen, box);
        else if (asks) asks = Sites.resize(chosen, box);
        stop();
        client.gui.setScreen(BuildScreen.at(chosen, asks));
    }

    /** Before anything else in a tick can move the camera away. */
    public static void tick(Minecraft client) {
        if (project == null) return;
        boolean hurt = client.player == null || client.player.getHealth() < health || client.player.hurtTime > hurtTime || client.player.isDeadOrDying();
        boolean gone = Session.getNotebook() == null || !Session.getNotebook().getProjects().contains(project);
        // Something else can take the camera too, for example the server.
        if (hurt || gone || client.level != level || camera != null && client.getCameraEntity() != camera) {
            stop();
            return;
        }
        health = client.player.getHealth();
        hurtTime = client.player.hurtTime;
        if (camera != null && client.gui.screen() == null) camera.fly(client.options);
        else if (camera != null) camera.setOldPosAndRot();
    }

    /** Before each frame, so that everything follows the mouse smoothly. */
    public static void frame(float partial) {
        Shapes.clear();
        Minecraft client = Minecraft.getInstance();
        if (project == null || client.player == null || client.level != level) return;
        long now = System.nanoTime();
        double seconds = Math.min((now - lastFrame) / 1e9, .1);
        lastFrame = now;
        Entity from = client.getCameraEntity();
        var sight = new Sight(from.getEyePosition(partial), from.getViewVector(partial));
        if (client.gui.screen() == null) {
            switch (step) {
                case FIRST -> {
                    aim = look(client, sight);
                    if (aim == null) aim = ahead(sight);
                    raise(0);
                }
                case SECOND -> {
                    aim = look(client, sight);
                    if (aim == null) {
                        // In the air at the same height as the first corner.
                        Vec3 level = sight.at(first.getY() + .5, RANGE);
                        aim = level == null ? ahead(sight) : BlockPos.containing(level.x, first.getY(), level.z);
                    }
                    target = aim;
                    box = between(first, aim.atY(first.getY()));
                    tooLarge = isTooLarge(box);
                }
                case HEIGHT -> {
                    double along = sight.along(Vec3.atCenterOf(aim), UP);
                    if (Double.isNaN(heldAlong)) heldAlong = along;
                    if (!Double.isNaN(along)) target = aim.above((int) Math.round(along - heldAlong));
                    target = target.atY(Math.clamp(target.getY(), level.getMinY(), level.getMaxY()));
                    raise(0);
                    tooLarge = isTooLarge(box);
                }
                case ADJUST -> pull(client, sight);
            }
        }
        draw(sight, seconds);
    }

    private static BlockPos ahead(Sight sight) { return BlockPos.containing(sight.eye().add(sight.direction().scale(AHEAD))); }

    /** Null if nothing is in sight. */
    private static BlockPos look(Minecraft client, Sight sight) {
        var hit = level.clip(new ClipContext(sight.eye(), sight.eye().add(sight.direction().scale(RANGE)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, client.player));
        return hit.getType() == HitResult.Type.MISS ? null : hit.getBlockPos();
    }

    private static boolean sees(Vec3 eye, Vec3 place) {
        return level.clip(new ClipContext(eye, place, ClipContext.Block.VISUAL, ClipContext.Fluid.ANY, Minecraft.getInstance().player)).getType() == HitResult.Type.MISS;
    }

    public static void submit(LevelRenderContext context) { Shapes.submit(context); }

    /** One block for each step of the mouse wheel. */
    public static void scroll(double amount) {
        scrolled += amount;
        int steps = (int) scrolled;
        scrolled -= steps;
        if (steps == 0) return;
        if (step == Step.FIRST || step == Step.HEIGHT) raise(steps);
        if (step != Step.ADJUST || hovered == null) return;
        Box before = box;
        change(hovered.step(box, steps));
        if (held != null && !box.equals(before)) heldBox = hovered.step(heldBox, steps);
    }

    /** Moves what the player would choose now up or down, but never out of the world. */
    private static void raise(int steps) {
        BlockPos base = step == Step.HEIGHT ? target : aim;
        if (base == null) return;
        if (step == Step.HEIGHT) {
            int y = Math.clamp(base.getY() + raised + steps, level.getMinY(), level.getMaxY());
            if (steps != 0) raised = y - base.getY();
            box = between(first, base.atY(y));
            return;
        }
        int y = Math.clamp(aim.getY() + raised + steps, level.getMinY(), level.getMaxY());
        if (steps != 0) raised = y - aim.getY();
        target = aim.atY(y);
    }

    /** Only if it is still in the world and not too large. */
    private static void change(Box wanted) {
        var next = new Box(wanted.minX(), Math.clamp(wanted.minY(), level.getMinY(), level.getMaxY()), wanted.minZ(), wanted.maxX(), Math.clamp(wanted.maxY(), level.getMinY(), level.getMaxY()), wanted.maxZ());
        tooLarge = isTooLarge(next);
        if (!tooLarge) box = next;
    }

    private static boolean isTooLarge(Box box) { return Sites.countSections(box) > Sites.MAX_SECTIONS; }

    private static void pull(Minecraft client, Sight sight) {
        if (held != null && !client.options.keyAttack.isDown()) {
            held = null;
            tooLarge = false;
        }
        if (held == null) {
            hovered = Fittings.find(boundsOf(box), sight);
            if (hovered == null) tooLarge = false;
            return;
        }
        if (held.isCorner()) {
            Vec3 place = follow(sight);
            if (place == null) return;
            change(held.move(heldBox, (int) Math.round(place.x - heldPlace.x), (int) Math.round(place.y - heldPlace.y), (int) Math.round(place.z - heldPlace.z)));
        } else {
            double along = slide(sight);
            if (Double.isNaN(along)) return;
            int blocks = (int) Math.round(along - heldAlong);
            change(held.move(heldBox, held.x() * blocks, held.y() * blocks, held.z() * blocks));
        }
    }

    private static Vec3 directionOf(Handle handle) { return new Vec3(handle.x(), handle.y(), handle.z()); }

    private static void grab(Sight sight) {
        held = hovered;
        fittings.focus(held);
        heldBox = box;
        heldAt = Fittings.place(held, boundsOf(box));
        Vec3 way = heldAt.subtract(sight.eye());
        if (held.isCorner()) {
            heldAhead = sight.direction().y < -.85;
            heldDistance = heldAhead ? -way.y : way.horizontalDistance();
            heldPlace = follow(sight);
        } else {
            heldAhead = Math.abs(sight.direction().dot(directionOf(held))) > .92;
            heldDistance = way.length();
            heldAlong = slide(sight);
        }
    }

    /** Where a corner is pulled to: on an upright wall around the player, or on the ground if they look down at it. Null if that is too far away. */
    private static Vec3 follow(Sight sight) {
        return heldAhead ? sight.at(heldAt.y, Sight.reach(heldDistance)) : sight.around(heldDistance);
    }

    /** How far a side is pulled. If they look straight at it, it keeps its distance to them, so they can push it by flying. */
    private static double slide(Sight sight) {
        Vec3 way = directionOf(held);
        return heldAhead ? sight.eye().add(sight.direction().scale(heldDistance)).subtract(heldAt).dot(way) : sight.along(heldAt, way);
    }

    private static AABB boundsOf(Box box) { return new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1); }

    private static Box between(BlockPos a, BlockPos b) {
        return Box.between(a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ());
    }

    private static void draw(Sight sight, double seconds) {
        // As wide as the outline of a block, which is wider on large screens.
        float line = Minecraft.getInstance().gameRenderer.gameRenderState().windowRenderState.appropriateLineWidth;
        if (target != null && (step == Step.FIRST || step == Step.SECOND)) {
            var outline = Gizmos.cuboid(new AABB(target).inflate(.004), GizmoStyle.stroke(0xffffffff, line));
            if (!target.equals(aim)) {
                // Also below the ground, and with a line to the block that belongs to it.
                outline.setAlwaysOnTop();
                Gizmos.line(Vec3.atCenterOf(aim), Vec3.atCenterOf(target), 0xffffffff, line).setAlwaysOnTop();
            }
        }
        Box now = box;
        // The old one, until there is a new corner.
        if (step == Step.FIRST && project.getSite() instanceof Site.Corners site && site.getPlace().equals(Sites.getPlace())) now = site.getBox();
        if (now == null) return;
        AABB goal = boundsOf(now);
        if (shown == null) shown = goal;
        double part = 1 - Math.exp(-seconds * 22);
        shown = new AABB(Mth.lerp(part, shown.minX, goal.minX), Mth.lerp(part, shown.minY, goal.minY), Mth.lerp(part, shown.minZ, goal.minZ),
            Mth.lerp(part, shown.maxX, goal.maxX), Mth.lerp(part, shown.maxY, goal.maxY), Mth.lerp(part, shown.maxZ, goal.maxZ));
        drawFrame(shown.inflate(.01));
        if (step == Step.ADJUST) fittings.draw(shown, held != null ? held : hovered, held != null, sight.eye(), it -> sees(sight.eye(), it), level, seconds);
    }

    /** The edges are thin bars, because some shaders draw every line equally thin. */
    private static void drawFrame(AABB box) {
        Gizmos.cuboid(box, GizmoStyle.fill(0x38000000 | GREEN));
        double half = Fittings.thickness(box, Minecraft.getInstance().gameRenderer.mainCamera().position());
        // The lower edges lie on the ground instead of half inside of it.
        for (double y : new double[] {box.minY + half, box.maxY}) {
            for (double z : new double[] {box.minZ, box.maxZ}) Shapes.addBar(new AABB(box.minX, y, z, box.maxX, y, z).inflate(half), GREEN);
            for (double x : new double[] {box.minX, box.maxX}) Shapes.addBar(new AABB(x, y, box.minZ, x, y, box.maxZ).inflate(half), GREEN);
        }
        for (double x : new double[] {box.minX, box.maxX}) for (double z : new double[] {box.minZ, box.maxZ}) {
            Shapes.addBar(new AABB(x, box.minY, z, x, box.maxY, z).inflate(half), GREEN);
        }
    }

    /** Instead of what Minecraft does with its keys. */
    public static void handleKeys(Minecraft client) {
        boolean attack = pressed(client.options.keyAttack);
        boolean use = pressed(client.options.keyUse);
        // Otherwise it would all happen afterwards.
        for (KeyMapping key : client.options.keyMappings) while (key.consumeClick()) {}
        if (attack) choose(client);
        else if (use && step == Step.ADJUST && held == null) {
            click(client);
            finish(client);
        }
    }

    private static boolean pressed(KeyMapping key) {
        boolean pressed = false;
        while (key.consumeClick()) pressed = true;
        return pressed;
    }

    private static void click(Minecraft client) {
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    private static void choose(Minecraft client) {
        // Not even one frame yet.
        if (step != Step.ADJUST && target == null || step == Step.ADJUST && hovered == null) return;
        click(client);
        var sight = new Sight(client.getCameraEntity().getEyePosition(), client.getCameraEntity().getLookAngle());
        switch (step) {
            case FIRST -> {
                first = target;
                box = between(first, first);
                shown = boundsOf(box);
                raised = 0;
                step = Step.SECOND;
            }
            case SECOND -> {
                if (tooLarge) return;
                heldAlong = sight.along(Vec3.atCenterOf(aim), UP);
                step = Step.HEIGHT;
            }
            case HEIGHT -> {
                if (tooLarge) return;
                step = Step.ADJUST;
            }
            case ADJUST -> grab(sight);
        }
    }

    /** A small sheet of paper that says what to do. */
    public static void drawHint(GuiGraphicsExtractor g) {
        if (project == null) return;
        var font = Minecraft.getInstance().font;
        var skin = Skins.active();
        var colors = skin.getPage();
        var lines = new ArrayList<String>();
        lines.add(TextLayout.fit(Component.translatable("buildbook.pick.title", Names.of(project)).getString(), WIDTH - 12, font::width));
        lines.add(text(tooLarge ? "large" : switch (step) {
            case FIRST -> "first";
            case SECOND -> "second";
            case HEIGHT -> "top";
            case ADJUST -> hovered == null ? "adjust" : "handle";
        }));
        if (step == Step.FIRST) lines.add(raised == 0 ? text("height") : text(raised > 0 ? "higher" : "lower", Math.abs(raised)));
        else if (box != null) lines.add(Component.translatable("buildbook.site.size", box.width(), box.height(), box.depth()).getString());
        if (step == Step.ADJUST) lines.add(text("done", Minecraft.getInstance().options.keyUse.getTranslatedKeyMessage()));
        lines.add(text("cancel", InputConstants.getKey("key.keyboard.escape").getDisplayName()));
        int width = Math.max(WIDTH, lines.stream().mapToInt(font::width).max().orElse(0) + 12);
        int x = (g.guiWidth() - width) / 2;
        int y = 6;
        skin.note(g, x, y, width, 8 + lines.size() * 10, 1);
        for (int i = 0; i < lines.size(); i++) {
            int color = i == 0 ? colors.heading() : i > 1 ? colors.muted() : tooLarge ? skin.getNo() : colors.text();
            g.text(font, lines.get(i), x + (width - font.width(lines.get(i))) / 2, y + 5 + i * 10, color, colors.shadow());
        }
    }

    private static String text(String key, Object... values) { return Component.translatable("buildbook.pick." + key, values).getString(); }
}
