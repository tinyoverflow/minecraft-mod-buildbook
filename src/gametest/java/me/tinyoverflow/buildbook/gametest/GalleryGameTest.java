package me.tinyoverflow.buildbook.gametest;

import static me.tinyoverflow.buildbook.gametest.Player.active;
import static me.tinyoverflow.buildbook.gametest.Player.check;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.Design;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.selection.Placement;
import me.tinyoverflow.bookbinder.api.settings.BookbinderSettings;
import me.tinyoverflow.bookbinder.internal.ToastOverlay;
import me.tinyoverflow.bookbinder.internal.selection.SelectionTool;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.book.SchematicView;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.preview.Marks;
import me.tinyoverflow.buildbook.preview.Preview;
import me.tinyoverflow.buildbook.schematic.Capture;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import me.tinyoverflow.buildbook.schematic.SchematicFormat;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.BuildSaver;
import me.tinyoverflow.buildbook.site.SitePicker;
import me.tinyoverflow.buildbook.site.Sites;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Takes the pictures for the page of the mod. Only runs if GALLERY is set, and stops after the title if it is "title". */
public class GalleryGameTest implements FabricClientGameTest {
    /** A glade in a flower forest, between a river and mountains. */
    private static final String SEED = "2056734";
    /** Height of the lowest blocks above the grass. */
    static final int FLOOR = 65;
    /** What is in the barrel. */
    String barrel = "glass";
    /** What is in the chest: slot, item and amount. */
    List<String> chest = List.of("2 spruce_stairs 40", "4 bread 12", "10 oak_planks 24", "13 coal 31", "15 lantern 2", "21 string 7");
    private static final BlockBox SITE = BlockBox.between(-5, FLOOR, -15, 5, FLOOR + 8, -7);
    Player player;
    ClientGameTestContext context;
    TestSingleplayerContext game;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (System.getenv("GALLERY") == null) return;
        this.context = context;
        player = new Player(context);
        try (var world = createWorld()) {
            game = world;
            player.window(2560, 1440, 5);
            for (String command : List.of("gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule show_advancement_messages false", "recipe give @a *", "time set 2500")) run(command);
            glade();
            project();
            foundation();
            storage();
            pockets();
            context.waitTicks(200);
            Shaders.use(context);
            quiet();

            run("gamemode spectator @a");
            // The title is cut on all sides, so there is no space for the note.
            player.run(client -> Config.NOTE.set(Config.Note.OFF));
            view(.5, -.6, 180, -4);
            context.takeScreenshot("title-background");
            player.run(client -> Config.NOTE.set(Config.Note.PAPER));
            run("gamemode survival @a");
            if (System.getenv("GALLERY").equals("title")) return;

            view(3.5, -1.5, 164, 0);
            context.takeScreenshot("note");
            book();
            fetch();
            camera();
            schematics();
        }
    }

    void run(String command) { game.getServer().runCommand(command); }

    void set(int x, int y, int z, String block) { run("setblock " + x + " " + (FLOOR + y) + " " + z + " minecraft:" + block); }

    void fill(int ax, int ay, int az, int bx, int by, int bz, String block) {
        run("fill " + ax + " " + (FLOOR + ay) + " " + az + " " + bx + " " + (FLOOR + by) + " " + bz + " minecraft:" + block);
    }

    void view(double x, double z, int yaw, int pitch) {
        run("tp @a " + x + " " + FLOOR + " " + z + " " + yaw + " " + pitch);
        context.waitTicks(60);
    }

    /** Until all messages are gone. */
    void quiet() {
        context.waitFor(client -> ToastOverlay.get().visible().isEmpty(), 1200);
        context.waitTicks(20);
    }

    TestSingleplayerContext createWorld() {
        return context.worldBuilder().adjustSettings(creator -> {
            creator.setWorldType(new WorldCreationUiState.WorldTypeEntry(creator.getSettings().worldgenLoadContext().lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL)));
            creator.setSeed(SEED);
        }).create();
    }

    /** Makes space for the house and the camera, and leaves the rest as it is. */
    void glade() {
        player.run(client -> client.options.renderDistance().set(20));
        run("tp @a 0.5 " + (FLOOR + 1) + " 0.5 180 0");
        run("gamemode spectator @a");
        context.waitTicks(200);
        game.getServer().runOnServer(server -> {
            var level = server.overworld();
            var trunks = new ArrayDeque<BlockPos>();
            for (BlockPos pos : BlockPos.betweenClosed(-12, FLOOR - 1, -18, 11, FLOOR + 25, 9)) if (level.getBlockState(pos).is(BlockTags.LOGS)) trunks.add(pos.immutable());
            while (!trunks.isEmpty()) {
                BlockPos pos = trunks.poll();
                if (!level.getBlockState(pos).is(BlockTags.LOGS)) continue;
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                for (BlockPos next : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) if (level.getBlockState(next).is(BlockTags.LOGS)) trunks.add(next.immutable());
            }
        });
        // The leaves fall by themselves
        run("gamerule random_tick_speed 4000");
        context.waitTicks(100);
        run("gamerule random_tick_speed 0");
        game.getServer().runOnServer(server -> {
            var level = server.overworld();
            var air = Blocks.AIR.defaultBlockState();
            for (int x = -10; x <= 9; x++) for (int z = -17; z <= 7; z++) {
                boolean flat = level.getBlockState(new BlockPos(x, FLOOR - 1, z)).is(Blocks.GRASS_BLOCK) && !level.getBlockState(new BlockPos(x, FLOOR, z)).isSolidRender();
                boolean used = x >= -7 && x <= 6 && z <= 5;
                if (flat && !used) continue;
                for (int y = FLOOR + 4; y >= FLOOR; y--) level.setBlock(new BlockPos(x, y, z), air, 18);
                if (flat) continue;
                level.setBlock(new BlockPos(x, FLOOR - 1, z), Blocks.GRASS_BLOCK.defaultBlockState(), 18);
                for (int y = FLOOR - 2; y > FLOOR - 5; y--) if (!level.getBlockState(new BlockPos(x, y, z)).isSolidRender()) level.setBlock(new BlockPos(x, y, z), Blocks.DIRT.defaultBlockState(), 18);
            }
        });
        for (String flower : List.of("-7 -3 orange_tulip", "-8 -1 orange_tulip", "-9 -4 white_tulip", "-7 -8 azure_bluet", "-6 -2 short_grass", "-8 -5 short_grass", "6 -6 orange_tulip", "7 -4 short_grass", "7 -7 white_tulip", "-2 -5 oxeye_daisy", "8 -2 orange_tulip", "6 -9 short_grass")) {
            String[] it = flower.split(" ");
            set(Integer.parseInt(it[0]), 0, Integer.parseInt(it[1]), it[2] + " keep");
        }
        run("kill @e[type=!player]");
        run("gamemode creative @a");
        run("tp @a 0.5 " + FLOOR + " 0.5 180 0");
        context.waitTicks(400);
    }

    private void project() {
        player.run(client -> {
            me.tinyoverflow.bookbinder.internal.Config.get().setDesign(Design.LIGHT);
            var project = active();
            project.setName("Lake house");
            project.setIcon("minecraft:oak_door");
            project.add("minecraft:stone_bricks", 27);
            project.add("minecraft:oak_planks", 96);
            project.add("minecraft:oak_log", 16);
            project.add("minecraft:spruce_stairs", 72);
            project.add("minecraft:glass", 12);
            project.add("minecraft:lantern", 4);
            project.add("minecraft:oak_door", 1);
            var bridge = Session.getNotebook().create();
            bridge.setName("Bridge over the river");
            bridge.setIcon("minecraft:cobblestone_wall");
            bridge.add("minecraft:stone_bricks", 320);
            bridge.add("minecraft:cobblestone_wall", 64);
            var farm = Session.getNotebook().create();
            farm.setName("Iron farm");
            farm.setIcon("minecraft:iron_ingot");
            farm.add("minecraft:hopper", 12);
            farm.add("minecraft:glass", 180);
            Session.getNotebook().setActive(project);
            Session.changed();
            Sites.choose(project, SITE);
        });
        context.waitTicks(20);
    }

    /** What is finished in most pictures: the stones, the posts and the left part of the walls. */
    void foundation() {
        walls(0, 0, "stone_bricks");
        for (int x : new int[] {-4, 4}) for (int z : new int[] {-14, -8}) fill(x, 0, z, x, 3, z, "oak_log");
        fill(-3, 1, -8, -1, 3, -8, "oak_planks");
        fill(-4, 1, -13, -4, 3, -9, "oak_planks");
        fill(-3, 1, -14, 3, 1, -14, "oak_planks");
        fill(1, 1, -8, 2, 1, -8, "oak_planks");
        fill(-3, 1, -8, -2, 2, -8, "glass");
        fill(0, 0, -8, 0, 1, -8, "air");
        fill(5, 0, -8, 5, 2, -8, "scaffolding");
        fill(5, 0, -9, 5, 2, -9, "scaffolding");
        context.waitTicks(20);
    }

    void walls(int from, int to, String block) {
        fill(-4, from, -14, 4, to, -14, block);
        fill(-4, from, -8, 4, to, -8, block);
        fill(-4, from, -14, -4, to, -8, block);
        fill(4, from, -14, 4, to, -8, block);
    }

    /** The whole house, for the schematic. */
    void house() { house(0); }

    /** On a base with a floor, so its lowest blocks can be seen and clicked. */
    void raisedHouse() {
        fill(-5, 0, -15, 5, 0, -7, "stone_bricks");
        fill(-3, 0, -13, 3, 0, -9, "oak_planks");
        house(1);
        set(-1, 2, -7, "wall_torch[facing=south]");
    }

    private void house(int up) {
        walls(up, up, "stone_bricks");
        walls(up + 1, up + 3, "oak_planks");
        for (int x : new int[] {-4, 4}) for (int z : new int[] {-14, -8}) fill(x, up, z, x, up + 3, z, "oak_log");
        fill(-3, up + 1, -8, -2, up + 2, -8, "glass");
        fill(2, up + 1, -8, 3, up + 2, -8, "glass");
        set(0, up, -8, "oak_door[half=lower,facing=north]");
        set(0, up + 1, -8, "oak_door[half=upper,facing=north]");
        for (int i = 0; i < 4; i++) {
            int y = up + 3 + i;
            fill(-5, y, -7 - i, 5, y, -7 - i, "spruce_stairs[facing=north]");
            fill(-5, y, -15 + i, 5, y, -15 + i, "spruce_stairs[facing=south]");
            if (i > 0) for (int x : new int[] {-4, 4}) fill(x, y, -14 + i, x, y, -8 - i, "oak_planks");
        }
        fill(-5, up + 7, -11, 5, up + 7, -11, "spruce_slab");
        context.waitTicks(20);
    }

    private static final BlockPos CHEST = new BlockPos(-4, FLOOR, -5);

    void storage() {
        set(-4, 0, -5, "chest[facing=south]{Items:[" + chest.stream().map(it -> it.split(" ")).map(it -> "{Slot:" + it[0] + "b,id:\"minecraft:" + it[1] + "\",count:" + it[2] + "}").collect(Collectors.joining(",")) + "]}");
        set(-6, 0, -6, "barrel[facing=up]{Items:[{Slot:0b,id:\"minecraft:" + barrel + "\",count:12},{Slot:1b,id:\"minecraft:sand\",count:50}]}");
        set(-5, 0, -5, "crafting_table");
        for (BlockPos pos : List.of(CHEST, new BlockPos(-6, FLOOR, -6))) {
            run("tp @a " + (pos.getX() + .5) + " " + FLOOR + " -2.5 180 30");
            context.waitTicks(15);
            openContainer(pos);
            player.run(client -> {
                me.tinyoverflow.stashbook.client.Settings.INSTANCE.setToastContainers(false);
                var watch = me.tinyoverflow.stashbook.client.ContainerWatch.INSTANCE;
                watch.toggle(watch.getActive());
            });
            context.waitTicks(3);
            player.close();
        }
    }

    void openContainer(BlockPos pos) {
        player.run(client -> client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
        context.waitFor(client -> client.gui.screen() instanceof AbstractContainerScreen<?>);
        context.waitTicks(10);
    }

    private void pockets() {
        String[] items = {"oak_planks 20", "spruce_stairs 16", "oak_log 4", "iron_axe 1", "bread 9"};
        for (int i = 0; i < items.length; i++) run("item replace entity @p hotbar." + i + " with minecraft:" + items[i]);
        context.waitTicks(10);
    }

    private void book() {
        player.open();
        player.click(player.entry(it -> it.note.left, "list", 1));
        player.away();
        context.takeScreenshot("list");
        player.tab(BuildScreen.PROJECTS);
        player.sheet(player.widget(it -> it.projects.right, "site"));
        player.away();
        context.takeScreenshot("site");
        player.close();
        player.run(client -> me.tinyoverflow.bookbinder.internal.Config.get().setDesign(Design.DARK));
        player.open();
        player.click(player.entry(it -> it.note.left, "list", 3));
        player.away();
        context.takeScreenshot("dark");
        player.close();
        player.run(client -> me.tinyoverflow.bookbinder.internal.Config.get().setDesign(Design.LIGHT));
        context.setScreen(() -> BookbinderSettings.createScreen(null, "buildbook"));
        context.waitTicks(10);
        // The shopping list and its first setting, so the preview is on the sheet.
        player.click(new Area(70, 88, 30, 10));
        context.waitTicks(10);
        player.point(243, 47);
        context.waitTicks(20);
        context.takeScreenshot("settings");
        context.setScreen(() -> null);
    }

    private void fetch() {
        view(-2.2, -.8, 152, 14);
        player.press(InputConstants.KEY_H);
        quiet();
        context.takeScreenshot("fetch");
        run("tp @a -3.5 " + FLOOR + " -2.5 180 30");
        context.waitTicks(20);
        openContainer(CHEST);
        player.away();
        context.takeScreenshot("fetch-slots");
        player.close();
        player.press(InputConstants.KEY_H);
        quiet();
    }

    /** Above the site, with the second corner still to choose. */
    private void camera() {
        view(.5, 1.5, 180, 0);
        player.run(client -> SitePicker.start(active()));
        context.waitTicks(5);
        look(new Vec3(-9.5, FLOOR + 9.5, -1), new BlockPos(-5, FLOOR - 1, -7));
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
        look(new Vec3(-9.5, FLOOR + 9.5, -1), new BlockPos(4, FLOOR + 3, -14));
        for (int i = 0; i < 2; i++) {
            context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            context.waitTicks(3);
        }
        context.waitTicks(60);
        context.takeScreenshot("camera");
        player.press(InputConstants.KEY_ESCAPE);
        context.waitForScreen(BuildScreen.class);
        player.close();
    }

    private void look(Vec3 from, BlockPos to) {
        player.run(client -> {
            var camera = client.getCameraEntity();
            check(camera != client.player, "The camera does not fly");
            camera.setPos(from);
            camera.setOldPosAndRot();
            var way = Vec3.atCenterOf(to).add(0, .5, 0).subtract(camera.getEyePosition());
            camera.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
            camera.setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
        });
        context.waitTicks(3);
    }

    /** Places the windmill, builds a part of it and saves the house. */
    private void schematics() {
        var folder = emptyFolder();
        clear();
        for (int[] at : new int[][] {{-4, -5}, {-6, -6}, {-5, -5}}) set(at[0], 0, at[1], "air");
        run("effect give @a minecraft:haste infinite 3 true");
        var middle = MIDDLE.above(60);
        put(Windmill.blocks(), middle, Rotation.NONE);
        context.waitTicks(40);
        capture("Windmill", new BlockBox(-7, FLOOR + 60, -17, 7, FLOOR + 77, -7));
        fill(-7, 60, -17, 7, 77, -7, "air");
        well(middle);
        context.waitTicks(20);
        capture("Well", new BlockBox(-1, FLOOR + 60, -13, 1, FLOOR + 63, -11));
        removeWell();
        raisedHouse();
        context.waitTicks(20);
        capture("Lake house", new BlockBox(-5, FLOOR, -15, 5, FLOOR + 8, -7));
        try {
            Files.createDirectories(folder.resolve("Village"));
            for (String it : List.of("Windmill", "Well")) Files.move(folder.resolve(it + ".schem"), folder.resolve("Village").resolve(it + ".schem"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        // The frame around the house. The corners are chosen on the ground, so the house has to wait.
        clear();
        player.run(client -> {
            Sites.clear(active());
            Config.NOTE.set(Config.Note.OFF);
        });
        view(.5, 3.5, 180, 0);
        mark();
        raisedHouse();
        stare(new Vec3(8.5, FLOOR + 10, 3), new Vec3(.5, FLOOR + 4.5, -10.5));
        context.waitTicks(60);
        context.takeScreenshot("save");
        player.run(client -> SelectionTool.cancel());
        context.waitTicks(5);
        player.close();
        clear();

        // The book
        player.open();
        player.tab(BuildScreen.SCHEMATICS);
        String mill = "Village/Windmill.schem";
        player.run(client -> ((BuildScreen) client.gui.screen()).schematics.show(mill));
        context.waitFor(client -> ((SchematicView) player.widget(it -> it.schematics.right, "view")).isReady(), 200);
        player.away();
        context.waitTicks(20);
        context.takeScreenshot("schematics");
        // To look at, not for the page
        player.run(client -> Config.MODEL_NIGHT.set(true));
        context.waitTicks(30);
        context.takeScreenshot("schematics-night");
        player.run(client -> Config.MODEL_NIGHT.set(false));
        player.close();

        // The place
        view(.5, 1.5, 180, 0);
        var schematic = SchematicFiles.read(mill).join();
        player.run(client -> SitePicker.placeNew(mill, schematic));
        context.waitFor(client -> SelectionTool.isActive() && Preview.isReady());
        var drawing = new Site.Drawing(mill, Placement.of(new BlockBox(-7, FLOOR, -17, 7, FLOOR + 17, -7)));
        stare(new Vec3(9, FLOOR + 14, 8), player.get(client -> {
            var box = SelectionTool.getBox();
            return new Vec3((box.minX() + box.maxX() + 1) / 2.0, (box.minY() + box.maxY() + 1) / 2.0, (box.minZ() + box.maxZ() + 1) / 2.0);
        }));
        context.waitTicks(60);
        context.takeScreenshot("place");
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitForScreen(BuildScreen.class);
        player.close();
        var project = player.get(client -> Session.getNotebook().getProjects().getLast());
        player.run(client -> {
            Session.getNotebook().setActive(project);
            Sites.choose(project, drawing);
            Config.NOTE.set(Config.Note.PAPER);
        });
        context.waitFor(client -> Preview.isReady());

        // Half of it is built, and one of the steps is the wrong way round
        var part = Windmill.blocks();
        part.keySet().removeIf(it -> it.getY() > 7 || it.getY() > 5 && it.getX() > 0 || it.getZ() == Windmill.FRONT && it.getY() > 0 && !part.get(it).is(Blocks.LANTERN));
        put(part, MIDDLE, Rotation.NONE);
        set(1, 0, -7, "stone_brick_stairs[facing=south]");
        for (String it : List.of("0 calcite 24", "1 spruce_log 32", "2 mangrove_stairs 40", "3 white_wool 30", "4 iron_axe 1")) {
            String[] item = it.split(" ");
            run("item replace entity @p hotbar." + item[0] + " with minecraft:" + item[1] + " " + item[2]);
        }
        view(6.5, 4.5, 155, -14);
        quiet();
        context.takeScreenshot("build");
        player.open();
        player.tab(BuildScreen.PROJECTS);
        player.away();
        context.takeScreenshot("projects");
        player.close();
        player.run(client -> ((Site.Plan) project.getSite()).setHeight(6));
        context.waitTicks(40);
        context.takeScreenshot("layers");
        player.run(client -> ((Site.Plan) project.getSite()).setHeight(Site.Plan.ALL));
        view(1.4, -3.6, 180, 0);
        player.run(client -> client.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new Vec3(1.5, FLOOR + .5, -6.5)));
        context.waitTicks(40);
        player.run(client -> check(Marks.getLooked() != null, "No sign"));
        context.takeScreenshot("sign");
    }

    // What the pictures and the trailer have in common

    /** The middle of the mill on the ground. */
    static final BlockPos MIDDLE = new BlockPos(0, FLOOR, -12);

    /** The folder with the schematics of the test, without anything in it. */
    static Path emptyFolder() {
        var folder = SchematicFiles.getFolder();
        check(folder.toAbsolutePath().toString().contains("clientGameTest"), "Not the folder of the tests: " + folder);
        if (Files.isDirectory(folder)) try (var old = Files.walk(folder)) {
            for (Path it : old.sorted(Comparator.reverseOrder()).toList()) if (!it.equals(folder)) Files.delete(it);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return folder;
    }

    void well(BlockPos middle) {
        fill(-1, 60, -13, 1, 60, -11, "cobblestone");
        // Without a floor it would fall down to the meadow, and flow there for a long time
        set(0, 59, -12, "stone");
        set(0, 60, -12, "water");
        for (int x : new int[] {-1, 1}) for (int z : new int[] {-13, -11}) fill(x, 61, z, x, 62, z, "oak_fence");
        fill(-1, 63, -13, 1, 63, -11, "oak_slab");
    }

    void removeWell() {
        set(0, 60, -12, "air");
        fill(-1, 59, -13, 1, 63, -11, "air");
    }

    String capture(String name, BlockBox box) {
        var saved = player.get(client -> SchematicFiles.save(name, Capture.of(client.level, box, true), false, SchematicFormat.SCHEM));
        return saved.join();
    }

    void put(Map<BlockPos, BlockState> all, BlockPos middle, Rotation rotation) {
        game.getServer().runOnServer(server -> {
            var level = server.overworld();
            // The first time everything is there, and the second time the fences know their neighbours.
            for (int i = 0; i < 2; i++) all.forEach((pos, state) -> level.setBlock(middle.offset(pos.rotate(rotation)), state.rotate(rotation), flags(state)));
        });
    }

    /** Doors would fall apart, and stairs are as they should be. */
    static int flags(BlockState state) { return state.is(Blocks.SPRUCE_FENCE) ? 3 : 18; }

    void clear() {
        fill(-8, 0, -18, 8, 18, -7, "air");
        run("kill @e[type=item]");
    }

    /** Marks where the house stands or will stand, but a bit too high. */
    void mark() {
        player.run(client -> BuildSaver.start(false));
        context.waitFor(client -> SelectionTool.isActive());
        stare(new Vec3(-5, FLOOR + 6, 0), new Vec3(-4.5, FLOOR, -6.5));
        context.getInput().scroll(1);
        context.waitTicks(2);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
        stare(new Vec3(5, FLOOR + 6, -9), new Vec3(5.5, FLOOR, -14.5));
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
        context.getInput().scroll(12);
        context.waitTicks(3);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
        player.run(client -> check(SelectionTool.getBox().equals(new BlockBox(-5, FLOOR, -15, 5, FLOOR + 11, -7)), "Marked: " + SelectionTool.getBox()));
    }

    void stare(Vec3 from, Vec3 at) {
        player.run(client -> {
            var camera = client.getCameraEntity();
            check(camera != client.player, "The camera does not fly");
            camera.setPos(from);
            camera.setOldPosAndRot();
            var way = at.subtract(camera.getEyePosition());
            camera.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
            camera.setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
        });
        context.waitTicks(4);
    }
}
