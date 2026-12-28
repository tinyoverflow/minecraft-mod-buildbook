package me.tinyoverflow.buildbook.gametest;

import static me.tinyoverflow.buildbook.gametest.Player.active;
import static me.tinyoverflow.buildbook.gametest.Player.check;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayDeque;
import java.util.List;
import me.tinyoverflow.bookbinder.api.Design;
import me.tinyoverflow.bookbinder.api.settings.BookbinderSettings;
import me.tinyoverflow.bookbinder.internal.ToastOverlay;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.SitePicker;
import me.tinyoverflow.buildbook.site.Sites;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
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
            if (FabricLoader.getInstance().isModLoaded("litematica")) plan();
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
    void house() {
        walls(0, 0, "stone_bricks");
        walls(1, 3, "oak_planks");
        for (int x : new int[] {-4, 4}) for (int z : new int[] {-14, -8}) fill(x, 0, z, x, 3, z, "oak_log");
        fill(-3, 1, -8, -2, 2, -8, "glass");
        fill(2, 1, -8, 3, 2, -8, "glass");
        set(0, 0, -8, "oak_door[half=lower,facing=north]");
        set(0, 1, -8, "oak_door[half=upper,facing=north]");
        for (int i = 0; i < 4; i++) {
            fill(-5, 3 + i, -7 - i, 5, 3 + i, -7 - i, "spruce_stairs[facing=north]");
            fill(-5, 3 + i, -15 + i, 5, 3 + i, -15 + i, "spruce_stairs[facing=south]");
            if (i > 0) for (int x : new int[] {-4, 4}) fill(x, 3 + i, -14 + i, x, 3 + i, -8 - i, "oak_planks");
        }
        fill(-5, 7, -11, 5, 7, -11, "spruce_slab");
        context.waitTicks(20);
    }

    private static final BlockPos CHEST = new BlockPos(-4, FLOOR, -5);

    void storage() {
        set(-4, 0, -5, "chest[facing=south]{Items:[{Slot:2b,id:\"minecraft:spruce_stairs\",count:40},{Slot:4b,id:\"minecraft:bread\",count:12},{Slot:10b,id:\"minecraft:oak_planks\",count:24},{Slot:13b,id:\"minecraft:coal\",count:31},{Slot:15b,id:\"minecraft:lantern\",count:2},{Slot:21b,id:\"minecraft:string\",count:7}]}");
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

    private void openContainer(BlockPos pos) {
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
        context.takeScreenshot("projects");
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
        // The first setting, so its preview is on the sheet.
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

    /** The same house as a schematic, with some stairs the wrong way round. */
    private void plan() {
        LitematicaGameTest.Placements.pretty(player);
        fill(5, 0, -9, 5, 2, -8, "air");
        house();
        player.run(client -> LitematicaGameTest.Placements.place(client.level, new BlockPos(-5, FLOOR, -15), new BlockPos(5, FLOOR + 7, -7), "Lake house"));
        fill(-5, 0, -15, 5, 8, -7, "air");
        foundation();
        // A window belongs there, and Litematica would paint the scaffolding pink.
        fill(2, 1, -8, 2, 1, -8, "air");
        fill(5, 0, -9, 5, 2, -8, "air");
        fill(-5, 3, -7, -1, 3, -7, "spruce_stairs[facing=north]");
        fill(-5, 4, -8, -3, 4, -8, "spruce_stairs[facing=south]");
        player.run(client -> {
            for (var material : active().getMaterials()) active().remove(material);
            Sites.choose(active(), me.tinyoverflow.buildbook.compat.Schematics.getPlacements().getFirst());
        });
        context.waitTicks(60);
        quiet();
        view(3.5, 1.5, 164, -6);
        context.waitTicks(60);
        context.takeScreenshot("plan");
        player.open();
        player.click(player.entry(it -> it.note.left, "list", player.get(client -> active().getMaterials().indexOf(active().find("minecraft:spruce_stairs").orElseThrow()))));
        player.away();
        context.takeScreenshot("wrong");
        player.close();
    }
}
