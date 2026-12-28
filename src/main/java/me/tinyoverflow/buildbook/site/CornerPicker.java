package me.tinyoverflow.buildbook.site;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import me.tinyoverflow.bookbinder.api.Skins;
import me.tinyoverflow.bookbinder.api.TextLayout;
import me.tinyoverflow.buildbook.Names;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.core.Box;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.mixin.CameraAccessor;
import me.tinyoverflow.buildbook.settings.Config;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Lets the player choose two corners in the world: the block they look at, or one above or below it with the mouse wheel. */
public final class CornerPicker {
    /** Blocks that the camera can be away from the player, and that it can see. */
    static final int RANGE = 128;
    /** How far away the corner is if there is nothing in sight. */
    private static final int AHEAD = 8;
    private static final int WIDTH = 150;
    /** Ticks in which the player sees the finished site before the book opens again. */
    private static final int LOOK = 20;
    /** Bright enough to stand out from grass, also with shaders. */
    private static final int GREEN = 0x7dffa8;

    private static Project project;
    private static ClientLevel level;
    /** Null on foot. */
    private static FreeCamera camera;
    private static CameraType before;
    private static BlockPos first;
    /** What a click would choose, null while there is nothing to choose. */
    private static BlockPos target;
    /** The block below or above it that the player looks at. */
    private static BlockPos aim;
    /** Blocks between the two, negative if the corner is below. */
    private static int raised;
    /** Some mice and touchpads scroll less than a whole step at once. */
    private static double scrolled;
    private static float health;
    private static int hurtTime;
    private static boolean tooLarge;
    /** Ticks until the book opens, 0 while there are corners to choose. */
    private static int finishing;

    private CornerPicker() {}

    public static boolean isActive() { return project != null; }
    /** Whether the player stays behind while the camera flies. */
    public static boolean isFlying() { return camera != null; }
    public static Entity getCamera() { return camera; }
    /** False while the camera is still inside of the player, or almost. */
    public static boolean isPlayerInView() {
        var player = Minecraft.getInstance().player;
        return camera != null && player != null && !player.getBoundingBox().inflate(.4).contains(camera.getEyePosition());
    }

    public static void start(Project chosen) {
        Minecraft client = Minecraft.getInstance();
        stop();
        project = chosen;
        level = client.level;
        first = target = aim = null;
        raised = 0;
        scrolled = 0;
        tooLarge = false;
        finishing = 0;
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
        boolean finished = finishing > 0;
        stop();
        Minecraft.getInstance().gui.setScreen(BuildScreen.at(chosen, finished));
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
        if (finishing > 0 && --finishing == 0) {
            Project chosen = project;
            stop();
            client.gui.setScreen(BuildScreen.at(chosen, true));
            return;
        }
        aim = finishing > 0 ? null : look(client);
        raise(0);
        draw();
    }

    private static BlockPos look(Minecraft client) {
        Entity from = client.getCameraEntity();
        var eye = from.getEyePosition();
        var hit = level.clip(new ClipContext(eye, eye.add(from.getLookAngle().scale(RANGE)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, client.player));
        return hit.getType() == HitResult.Type.MISS ? BlockPos.containing(eye.add(from.getLookAngle().scale(AHEAD))) : hit.getBlockPos();
    }

    /** One block for each step of the mouse wheel. */
    public static void scroll(double amount) {
        if (aim == null) return;
        scrolled += amount;
        int steps = (int) scrolled;
        scrolled -= steps;
        raise(steps);
    }

    /** Never out of the world. */
    private static void raise(int steps) {
        if (aim == null) {
            target = null;
            return;
        }
        int y = Math.clamp(aim.getY() + raised + steps, level.getMinY(), level.getMaxY());
        if (steps != 0) raised = y - aim.getY();
        target = aim.atY(y);
    }

    private static Box between(BlockPos a, BlockPos b) {
        return Box.between(a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ());
    }

    private static void draw() {
        // As wide as the outline of a block, which is wider on large screens.
        float line = Minecraft.getInstance().gameRenderer.gameRenderState().windowRenderState.appropriateLineWidth;
        if (target != null) {
            var outline = Gizmos.cuboid(new AABB(target).inflate(.004), GizmoStyle.stroke(0xffffffff, line));
            if (!target.equals(aim)) {
                // Also below the ground, and with a line to the block that belongs to it.
                outline.setAlwaysOnTop();
                Gizmos.line(Vec3.atCenterOf(aim), Vec3.atCenterOf(target), 0xffffffff, line).setAlwaysOnTop();
            }
        }
        Box box = null;
        if (first != null) box = between(first, target == null ? first : target);
        // The old one, until there is a new corner.
        else if (project.getSite() instanceof Site.Corners site && site.getPlace().equals(Sites.getPlace())) box = site.getBox();
        if (box != null) drawFrame(new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1).inflate(.01));
    }

    /** The edges are thin bars, because some shaders draw every line equally thin. */
    private static void drawFrame(AABB box) {
        Gizmos.cuboid(box, GizmoStyle.fill(0x38000000 | GREEN));
        var edge = GizmoStyle.fill(0xff000000 | GREEN);
        // About equally wide on the screen, no matter how far away.
        double half = Math.clamp(Math.sqrt(box.distanceToSqr(Minecraft.getInstance().gameRenderer.mainCamera().position())) * .002, .012, .15);
        // The lower edges lie on the ground instead of half inside of it.
        for (double y : new double[] {box.minY + half, box.maxY}) {
            for (double z : new double[] {box.minZ, box.maxZ}) Gizmos.cuboid(new AABB(box.minX, y, z, box.maxX, y, z).inflate(half), edge);
            for (double x : new double[] {box.minX, box.maxX}) Gizmos.cuboid(new AABB(x, y, box.minZ, x, y, box.maxZ).inflate(half), edge);
        }
        for (double x : new double[] {box.minX, box.maxX}) for (double z : new double[] {box.minZ, box.maxZ}) {
            Gizmos.cuboid(new AABB(x, box.minY, z, x, box.maxY, z).inflate(half), edge);
        }
    }

    /** Instead of what Minecraft does with its keys. */
    public static void handleKeys(Minecraft client) {
        boolean attack = pressed(client.options.keyAttack);
        // Otherwise it would all happen afterwards.
        for (KeyMapping key : client.options.keyMappings) while (key.consumeClick()) {}
        if (finishing > 0) return;
        if (attack && target != null) choose(client, target);
    }

    private static boolean pressed(KeyMapping key) {
        boolean pressed = false;
        while (key.consumeClick()) pressed = true;
        return pressed;
    }

    private static void choose(Minecraft client, BlockPos corner) {
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
        if (first == null) {
            first = corner;
            raised = 0;
            return;
        }
        Box box = between(first, corner);
        tooLarge = Sites.countSections(box) > Sites.MAX_SECTIONS;
        if (tooLarge) return;
        Sites.choose(project, box);
        first = target = aim = null;
        finishing = LOOK;
    }

    /** A small sheet of paper that says what to do. */
    public static void drawHint(GuiGraphicsExtractor g) {
        if (project == null || finishing > 0) return;
        var font = Minecraft.getInstance().font;
        var skin = Skins.active();
        var colors = skin.getPage();
        int y = 6;
        String name = TextLayout.fit(Component.translatable("buildbook.pick.title", Names.of(project)).getString(), WIDTH - 12, font::width);
        var lines = List.of(name, Component.translatable(tooLarge ? "buildbook.pick.large" : first == null ? "buildbook.pick.first" : "buildbook.pick.second").getString(),
            (raised == 0 ? Component.translatable("buildbook.pick.height") : Component.translatable(raised > 0 ? "buildbook.pick.higher" : "buildbook.pick.lower", Math.abs(raised))).getString(),
            Component.translatable("buildbook.pick.cancel", InputConstants.getKey("key.keyboard.escape").getDisplayName()).getString());
        int width = Math.max(WIDTH, lines.stream().mapToInt(font::width).max().orElse(0) + 12);
        int x = (g.guiWidth() - width) / 2;
        skin.note(g, x, y, width, 48, 1);
        for (int i = 0; i < lines.size(); i++) {
            int color = i == 0 ? colors.heading() : i > 1 ? colors.muted() : tooLarge ? skin.getNo() : colors.text();
            g.text(font, lines.get(i), x + (width - font.width(lines.get(i))) / 2, y + 5 + i * 10, color, colors.shadow());
        }
    }
}
