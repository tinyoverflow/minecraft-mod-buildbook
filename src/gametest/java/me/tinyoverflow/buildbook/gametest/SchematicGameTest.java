package me.tinyoverflow.buildbook.gametest;

import static me.tinyoverflow.buildbook.gametest.Player.FLOOR;
import static me.tinyoverflow.buildbook.gametest.Player.active;
import static me.tinyoverflow.buildbook.gametest.Player.check;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.widget.EntryView;
import me.tinyoverflow.bookbinder.internal.selection.SelectionTool;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.Progress;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.preview.Marks;
import me.tinyoverflow.buildbook.preview.Preview;
import me.tinyoverflow.buildbook.schematic.Layers;
import me.tinyoverflow.buildbook.schematic.Layout;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.Sites;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Places a small house from a file, turns and cuts it, and builds a part of it. */
public final class SchematicGameTest implements FabricClientGameTest {
    private static final String BRICKS = "minecraft:bricks";

    @Override
    public void runTest(ClientGameTestContext context) {
        var player = new Player(context);
        player.german();
        write();
        try (var world = context.worldBuilder().create()) {
            player.window(1680, 944, 4);
            player.platform(world);
            Shaders.use(context);
            player.run(client -> active().setName("Haus am See"));
            choose(player);
            place(player);
            build(player, world.getServer()::runCommand);
            note(player, world.getServer()::runCommand);
            excluded(player);
            last(player, world.getServer()::runCommand);
            others(player);
            again(player);
            chosen(player);
            turned(player, world.getServer()::runCommand);
            layers(player, world.getServer()::runCommand);
            archive(player, world.getServer()::runCommand);
        }
        player.run(client -> check(!Preview.isReady(), "The preview is still there after leaving"));
    }

    /** 7 x 6 x 5: walls of bricks, windows, a door, a roof, a chest, leaves and water. */
    static Map<BlockPos, BlockState> house() {
        var all = new LinkedHashMap<BlockPos, BlockState>();
        for (int x = 0; x < 7; x++) for (int z = 0; z < 5; z++) {
            all.put(new BlockPos(x, 0, z), Blocks.OAK_PLANKS.defaultBlockState());
            boolean wall = x == 0 || x == 6 || z == 0 || z == 4;
            for (int y = 1; y < 4; y++) if (wall) all.put(new BlockPos(x, y, z), (y == 2 && (x == 1 || x == 5) ? Blocks.GLASS : Blocks.BRICKS).defaultBlockState());
            if (z == 0 || z == 4) all.put(new BlockPos(x, 4, z), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, z == 0 ? Direction.SOUTH : Direction.NORTH));
            else if (z == 1 || z == 3) all.put(new BlockPos(x, 5, z), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, z == 1 ? Direction.SOUTH : Direction.NORTH));
            else all.put(new BlockPos(x, 5, z), Blocks.OAK_PLANKS.defaultBlockState());
        }
        var door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        all.put(new BlockPos(3, 1, 0), door);
        all.put(new BlockPos(3, 2, 0), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        all.put(new BlockPos(1, 1, 3), Blocks.CHEST.defaultBlockState());
        all.put(new BlockPos(5, 1, 3), Blocks.WATER.defaultBlockState());
        // The door has to be visible through it.
        all.put(new BlockPos(4, 5, 0), Blocks.WATER.defaultBlockState());
        all.put(new BlockPos(2, 5, 0), Blocks.STAINED_GLASS.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState());
        // They have no model but a figure.
        all.put(new BlockPos(1, 5, 0), Blocks.CHEST.defaultBlockState());
        all.put(new BlockPos(3, 5, 0), Blocks.BANNER.pick(net.minecraft.world.item.DyeColor.BLUE).defaultBlockState());
        all.put(new BlockPos(5, 5, 0), Blocks.DECORATED_POT.defaultBlockState());
        all.put(new BlockPos(6, 5, 0), Blocks.SKELETON_SKULL.defaultBlockState());
        all.put(new BlockPos(0, 5, 2), Blocks.OAK_LEAVES.defaultBlockState());
        return all;
    }

    private static ListTag numbers(int... numbers) {
        var list = new ListTag();
        for (int it : numbers) list.add(IntTag.valueOf(it));
        return list;
    }

    private static void write() {
        write("Dorf/Kleines Haus.nbt", house(), 7, 6, 5);
        try {
            Files.writeString(SchematicFiles.getFolder().resolve("Kaputt.litematic"), "?");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** As the structure blocks of the game do it. */
    static void write(String file, Map<BlockPos, BlockState> all, int width, int height, int depth) {
        var ids = new LinkedHashMap<BlockState, Integer>();
        var palette = new ListTag();
        var blocks = new ListTag();
        all.forEach((pos, state) -> {
            var block = new CompoundTag();
            block.put("pos", numbers(pos.getX(), pos.getY(), pos.getZ()));
            block.putInt("state", ids.computeIfAbsent(state, it -> {
                palette.add(NbtUtils.writeBlockState(it));
                return palette.size() - 1;
            }));
            blocks.add(block);
        });
        var tag = new CompoundTag();
        tag.putInt("DataVersion", SharedConstants.getCurrentVersion().dataVersion().version());
        tag.put("size", numbers(width, height, depth));
        tag.put("palette", palette);
        tag.put("blocks", blocks);
        try {
            Files.createDirectories(SchematicFiles.getFolder().resolve(file).getParent());
            NbtIo.writeCompressed(tag, SchematicFiles.getFolder().resolve(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** From the button in the book to the list of files. */
    @SuppressWarnings("unchecked")
    private static void choose(Player player) {
        var context = player.context();
        player.open();
        player.tab(BuildScreen.PROJECTS);
        var button = player.widget(it -> it.projects.right, "site");
        var sheet = player.sheet(button);
        context.takeScreenshot("schematic-sheet");
        var area = player.get(client -> sheet.getArea());
        player.click(new Area(area.x(), area.y() + area.h() * 2 / 3, area.w(), area.h() / 3));
        context.waitTicks(10);
        player.away();
        context.takeScreenshot("schematic-files");
        var list = (EntryView<String>) player.get(client -> Player.tree(button.getOverlay().getChildren()).stream().filter(it -> it instanceof EntryView).findFirst().orElseThrow());
        player.run(client -> check(list.getEntries().equals(java.util.List.of("Dorf/Kleines Haus.nbt", "Kaputt.litematic")), "Files: " + list.getEntries()));
        player.click(player.get(client -> list.getEntryArea("Kaputt.litematic")));
        player.toast("schematic", "Bauplan nicht lesbar: Kaputt");
        player.open();
        player.tab(BuildScreen.PROJECTS);
        var next = player.widget(it -> it.projects.right, "site");
        var again = player.sheet(next);
        var place = player.get(client -> again.getArea());
        player.click(new Area(place.x(), place.y() + place.h() * 2 / 3, place.w(), place.h() / 3));
        context.waitTicks(10);
        var files = (EntryView<String>) player.get(client -> Player.tree(next.getOverlay().getChildren()).stream().filter(it -> it instanceof EntryView).findFirst().orElseThrow());
        player.click(player.get(client -> files.getEntryArea("Dorf/Kleines Haus.nbt")));
        context.waitFor(client -> SelectionTool.isActive() && client.gui.screen() == null);
        context.waitFor(client -> Preview.isReady());
        context.waitTicks(20);
        context.takeScreenshot("schematic-start");
        player.run(client -> check(SelectionTool.getBox().equals(new BlockBox(-3, FLOOR, 7, 3, FLOOR + 5, 11)), "Placed at " + SelectionTool.getBox()));
    }

    private static void look(Player player, Vec3 at) {
        player.run(client -> {
            var camera = client.getCameraEntity();
            var way = at.subtract(camera.getEyePosition());
            camera.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
            camera.setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
        });
        player.context().waitTicks(3);
    }

    private static void place(Player player) {
        var context = player.context();
        var input = context.getInput();
        input.holdKeyFor(InputConstants.KEY_SPACE, 14);
        context.waitTicks(10);
        var middle = new Vec3(.5, FLOOR + 3, 9.5);
        look(player, middle);
        context.waitTicks(12);
        context.takeScreenshot("schematic-middle");
        // Two steps away and back, and a turn.
        input.scroll(2);
        context.waitTicks(15);
        player.run(client -> check(SelectionTool.getBox().minY() == FLOOR && SelectionTool.getBox().minZ() == 9, "Not moved: " + SelectionTool.getBox()));
        input.scroll(-2);
        context.waitTicks(15);
        double distance = player.get(client -> client.getCameraEntity().getEyePosition().distanceTo(middle));
        double size = 1.25 * Math.max(1, Math.sqrt(distance / 10));
        look(player, middle.add(0, 0, -22 / 16.0 * size));
        context.waitTicks(12);
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(2);
        context.takeScreenshot("schematic-turning");
        context.waitTicks(20);
        context.takeScreenshot("schematic-turned");
        player.run(client -> check(SelectionTool.getPlacement().turns() == 1, "Not turned: " + SelectionTool.getPlacement()));
        // The roof is cut off.
        double top = player.get(client -> SelectionTool.getBox().maxY() + 1.0);
        var box = player.get(client -> SelectionTool.getBox());
        look(player, new Vec3((box.minX() + box.maxX() + 1) / 2.0, top, (box.minZ() + box.maxZ() + 1) / 2.0));
        context.waitTicks(3);
        input.scroll(-2);
        context.waitFor(client -> Preview.isReady());
        context.waitTicks(20);
        context.takeScreenshot("schematic-cut");
        player.run(client -> check(SelectionTool.getBox().height() == 4, "Not cut: " + SelectionTool.getBox()));
        input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitForScreen(BuildScreen.class);
        context.waitTicks(20);
        player.away();
        context.takeScreenshot("schematic-list");
        player.run(client -> {
            check(active().getSite() instanceof Site.Plan plan && plan.getDrawing().placement().turns() == 1, "No schematic: " + active().getSite());
            check(active().find("minecraft:oak_stairs").isEmpty(), "What was cut off is needed");
            // 20 blocks around the house, three rows of them, without four windows and a door.
            check(active().find(BRICKS).orElseThrow().getGoal() == 3 * 20 - 4 - 2, "Bricks: " + active().find(BRICKS).orElseThrow().getGoal());
        });
        player.close();
    }

    /** The first row of a wall disappears from the preview, and it is counted. */
    private static void build(Player player, java.util.function.Consumer<String> run) {
        var context = player.context();
        context.waitFor(client -> Preview.isReady());
        context.waitTicks(20);
        context.takeScreenshot("schematic-placed");
        var box = player.get(client -> ((Site.Plan) active().getSite()).getDrawing().placement().box());
        run.accept("fill " + box.minX() + " " + (FLOOR + 1) + " " + box.minZ() + " " + box.minX() + " " + (FLOOR + 1) + " " + box.maxZ() + " " + BRICKS);
        context.waitTicks(20);
        context.waitFor(client -> Preview.isReady());
        context.waitTicks(20);
        context.takeScreenshot("schematic-building");
        // With nothing in the inventory, it is about the lowest layer, and then about the next one.
        shows(player, "minecraft:oak_planks 0 / 35");
        layer(player, 1);
        run.accept("fill " + box.minX() + " " + FLOOR + " " + box.minZ() + " " + box.maxX() + " " + FLOOR + " " + box.maxZ() + " minecraft:oak_planks");
        context.waitTicks(25);
        context.takeScreenshot("schematic-next-layer");
        shows(player, "minecraft:bricks 7 / 19", "minecraft:chest 0 / 1", "minecraft:oak_door 0 / 1", "minecraft:water_bucket 0 / 1");
        layer(player, 2);
        run.accept("fill " + box.minX() + " " + FLOOR + " " + box.minZ() + " " + box.maxX() + " " + FLOOR + " " + box.maxZ() + " minecraft:air");
        context.waitTicks(25);
        player.run(client -> check(active().getSite().getTally().get(BRICKS).built() == 7, "Built: " + active().getSite().getTally().get(BRICKS)));
    }

    /** The note counts what is built, and starts with the hotbar. After that comes the rest of the inventory. */
    private static void note(Player player, java.util.function.Consumer<String> run) {
        var context = player.context();
        run.accept("item replace entity @p hotbar.1 with minecraft:glass 4");
        run.accept("item replace entity @p hotbar.2 with minecraft:dirt 4");
        run.accept("item replace entity @p hotbar.4 with minecraft:diamond_sword");
        run.accept("item replace entity @p hotbar.5 with minecraft:bricks 20");
        run.accept("item replace entity @p inventory.3 with minecraft:chest");
        run.accept("item replace entity @p inventory.5 with minecraft:oak_planks 64");
        run.accept("item replace entity @p inventory.7 with minecraft:glass 64");
        run.accept("item replace entity @p inventory.9 with minecraft:shulker_box[container=[{slot:0,item:{id:'minecraft:oak_door'}}]]");
        context.waitTicks(5);
        player.press(InputConstants.KEY_6);
        context.waitTicks(5);
        context.takeScreenshot("schematic-note");
        shows(player, "minecraft:glass 0 / 4", "minecraft:bricks 7 / 54 *", "minecraft:chest 0 / 1", "minecraft:oak_planks 0 / 35", "minecraft:oak_door 0 / 1");
        // Not needed, even if it is in the hand.
        player.press(InputConstants.KEY_3);
        context.waitTicks(5);
        shows(player, "minecraft:glass 0 / 4", "minecraft:bricks 7 / 54", "minecraft:chest 0 / 1", "minecraft:oak_planks 0 / 35", "minecraft:oak_door 0 / 1");
        player.press(InputConstants.KEY_5);
        context.waitTicks(5);
        shows(player, "minecraft:glass 0 / 4", "minecraft:bricks 7 / 54", "minecraft:chest 0 / 1", "minecraft:oak_planks 0 / 35", "minecraft:oak_door 0 / 1");
        player.run(client -> Config.ROWS.set(3));
        context.waitTicks(3);
        shows(player, "minecraft:glass 0 / 4", "minecraft:bricks 7 / 54", "minecraft:chest 0 / 1");
        player.run(client -> {
            Config.ROWS.set(6);
            Config.BUILDING_CARRIED.set(false);
        });
        context.waitTicks(3);
        shows(player, "minecraft:glass 0 / 4", "minecraft:bricks 7 / 54", "minecraft:chest 0 / 1", "minecraft:oak_planks 0 / 35", "minecraft:oak_door 0 / 1", "minecraft:water_bucket 0 / 1");
        player.run(client -> Config.BUILDING_CARRIED.set(true));
        // Away from the site it is about collecting again.
        run.accept("tp @p 0.5 " + (FLOOR + 60) + " 0.5");
        context.waitTicks(5);
        player.run(client -> check(!me.tinyoverflow.buildbook.NoteHud.isBuilding(), "Still building far away"));
        run.accept("tp @p 0.5 " + FLOOR + " 0.5 0 0");
        run.accept("clear @p");
        context.waitTicks(10);
    }

    private static void layer(Player player, int number) {
        int shown = player.get(client -> me.tinyoverflow.buildbook.NoteHud.getShown().layer());
        check(shown == number, "The note is about layer " + shown + " instead of " + number);
    }

    private static void shows(Player player, String... lines) {
        var shown = player.get(client -> me.tinyoverflow.buildbook.NoteHud.getShown().lines().stream().map(it -> it.item() + " " + it.count() + (it.held() ? " *" : "")).toList());
        check(shown.equals(java.util.List.of(lines)), "On the note: " + shown);
    }

    /** What the player does not want from the schematic is not counted and not shown, until they bring it back. */
    private static void excluded(Player player) {
        var context = player.context();
        int goal = player.get(client -> (int) Progress.of(active()).goal());
        int count = player.get(client -> active().getMaterials().size());
        player.open();
        player.tab(BuildScreen.PROJECTS);
        player.point(corner(player, 0));
        context.takeScreenshot("schematic-exclude");
        player.click(corner(player, 0));
        player.run(client -> check(active().getUnwanted().equals(java.util.Set.of(BRICKS)) && active().getMaterials().size() == count - 1, "Not excluded: " + active().getUnwanted()));
        player.run(client -> check(Progress.of(active()).goal() == goal - 54, "They still count: " + Progress.of(active()).goal()));
        player.point(player.entry(it -> it.projects.right, "materials", 2));
        context.getInput().scroll(-50);
        context.waitTicks(15);
        player.away();
        context.takeScreenshot("schematic-excluded-book");
        player.close();
        context.waitTicks(10);
        context.waitFor(client -> Preview.isReady());
        context.waitTicks(10);
        context.takeScreenshot("schematic-excluded");
        // The same from the page of a material, and back by adding it.
        player.open();
        player.tab(BuildScreen.NOTE);
        player.point(it -> it.note.right, "exclude");
        context.takeScreenshot("schematic-exclude-item");
        player.click(it -> it.note.right, "exclude");
        player.run(client -> {
            check(active().getUnwanted().size() == 2, "Excluded: " + active().getUnwanted());
            java.util.List.copyOf(active().getUnwanted()).forEach(it -> active().add(it, 1));
        });
        player.run(client -> check(active().getMaterials().getFirst().getItem().equals(BRICKS) && Progress.of(active()).goal() == goal, "Not back at its place"));
        player.close();
        context.waitTicks(10);
        context.waitFor(client -> Preview.isReady());
        player.run(client -> check(active().getSite().getTally().get(BRICKS).built() == 7, "Built: " + active().getSite().getTally().get(BRICKS)));
    }

    /** Where the small button of a material is. */
    private static me.tinyoverflow.bookbinder.api.Area corner(Player player, int index) {
        var entry = player.entry(it -> it.projects.right, "materials", index);
        return new me.tinyoverflow.bookbinder.api.Area(entry.x() + entry.w() - 11, entry.y() + 3, 8, 8);
    }

    /** The places of the block in the hand, as soon as only a few are missing. */
    private static void last(Player player, java.util.function.Consumer<String> run) {
        var context = player.context();
        run.accept("item replace entity @p hotbar.1 with minecraft:glass 4");
        run.accept("item replace entity @p hotbar.2 with minecraft:bricks 20");
        player.press(InputConstants.KEY_2);
        highlighted(player, 4);
        context.takeScreenshot("schematic-last");
        player.press(InputConstants.KEY_3);
        highlighted(player, 0);
        player.press(InputConstants.KEY_2);
        highlighted(player, 4);
        var place = player.get(client -> me.tinyoverflow.buildbook.preview.LastBlocks.getPlaces().getFirst());
        String at = place.getX() + " " + place.getY() + " " + place.getZ();
        run.accept("setblock " + at + " minecraft:glass");
        highlighted(player, 3);
        player.run(client -> Config.LAST_COUNT.set(2));
        highlighted(player, 0);
        player.run(client -> Config.LAST_COUNT.set(5));
        run.accept("tp @p 0.5 " + (FLOOR + 12) + " -40.5 facing " + at);
        highlighted(player, 3);
        context.takeScreenshot("schematic-last-far");
        run.accept("setblock " + at + " minecraft:air");
        run.accept("tp @p 0.5 " + FLOOR + " 0.5 0 0");
        run.accept("clear @p");
        highlighted(player, 0);
        player.press(InputConstants.KEY_5);
    }

    private static void highlighted(Player player, int count) {
        player.context().waitTicks(25);
        int shown = player.get(client -> me.tinyoverflow.buildbook.preview.LastBlocks.getPlaces().size());
        check(shown == count, "Highlighted " + shown + " instead of " + count);
    }

    /** Another project on the note does not hide it, and neither does taking the note off. */
    private static void others(Player player) {
        var context = player.context();
        var house = player.get(client -> active());
        player.run(client -> {
            var other = me.tinyoverflow.buildbook.Session.getNotebook().create();
            other.setName("Strandhaus");
            me.tinyoverflow.buildbook.Session.getNotebook().setActive(other);
        });
        context.waitTicks(10);
        player.run(client -> check(Preview.isReady(), "Another project hides it"));
        context.takeScreenshot("schematic-other");
        player.run(client -> me.tinyoverflow.buildbook.Session.getNotebook().setActive(house));
    }

    /** It can still be moved, and Escape leaves it where it was. */
    private static void again(Player player) {
        var context = player.context();
        var before = player.get(client -> active().getSite());
        player.run(client -> {
            check(me.tinyoverflow.buildbook.site.SitePicker.canMove(active()), "It cannot be moved");
            me.tinyoverflow.buildbook.site.SitePicker.move(active());
        });
        context.waitTicks(10);
        player.run(client -> check(SelectionTool.getPlacement().box().height() == 4, "The cut is lost"));
        player.press(InputConstants.KEY_ESCAPE);
        context.waitForScreen(BuildScreen.class);
        player.run(client -> check(active().getSite() == before, "It was changed"));
        player.close();
    }

    private static Site.Plan plan() { return (Site.Plan) active().getSite(); }

    private static int layer(Player player) { return player.get(client -> Sites.getLayer(plan())) - FLOOR; }

    /** Only the schematic of the active project, but all of them while something is placed. */
    private static void chosen(Player player) {
        var context = player.context();
        var house = player.get(client -> active());
        player.run(client -> {
            Config.GHOSTS.set(Config.Shown.ACTIVE);
            Session.getNotebook().setActive(Session.getNotebook().getProjects().getLast());
        });
        context.waitTicks(5);
        player.run(client -> check(active() != house && !Preview.isReady(), "The other schematic can still be seen"));
        player.run(client -> me.tinyoverflow.buildbook.site.SitePicker.start(active()));
        context.waitFor(client -> Preview.isReady());
        player.run(client -> Config.GHOSTS_PLACING.set(false));
        context.waitTicks(5);
        player.run(client -> check(!Preview.isReady(), "The option does nothing while placing"));
        player.press(InputConstants.KEY_ESCAPE);
        context.waitForScreen(BuildScreen.class);
        player.close();
        player.run(client -> {
            Config.GHOSTS_PLACING.set(true);
            Config.GHOSTS.set(Config.Shown.ALL);
            Session.getNotebook().setActive(house);
        });
    }

    /** A door that opens to the wrong side is not built. */
    private static void turned(Player player, java.util.function.Consumer<String> run) {
        var context = player.context();
        var commands = player.get(client -> {
            var layout = Layout.of(Sites.getSchematic(plan()), plan().getDrawing().placement());
            var all = new java.util.ArrayList<String>();
            house().forEach((pos, state) -> {
                if (state.getBlock() instanceof DoorBlock) all.add("setblock " + layout.worldX(pos.getX(), pos.getZ()) + " " + layout.worldY(pos.getY()) + " " + layout.worldZ(pos.getX(), pos.getZ()) + " "
                    + BlockStateParser.serialize(state.rotate(layout.rotation()).rotate(net.minecraft.world.level.block.Rotation.CLOCKWISE_90)));
            });
            // In front of it.
            all.add("tp @p " + (layout.worldX(4, -3) + .5) + " " + FLOOR + " " + (layout.worldZ(4, -3) + .5) + " facing " + (layout.worldX(3, 0) + .5) + " " + (FLOOR + 2) + " " + (layout.worldZ(3, 0) + .5));
            return all;
        });
        commands.forEach(run);
        run.accept("item replace entity @p hotbar.7 with minecraft:oak_door");
        context.waitTicks(10);
        context.waitFor(client -> Preview.isReady());
        context.waitTicks(5);
        context.takeScreenshot("schematic-wrong");
        player.run(client -> {
            check(Progress.wrong(active()) == 1, "Wrong: " + Progress.wrong(active()));
            var line = me.tinyoverflow.buildbook.NoteHud.getShown().lines().stream().filter(it -> it.item().equals("minecraft:oak_door")).findFirst().orElseThrow();
            check(line.count().equals("0 / 1 !") && line.wrong(), "The door counts as built: " + line);
            Config.GHOST_WRONG.set(false);
        });
        context.waitTicks(5);
        context.waitFor(client -> Preview.isReady());
        context.waitTicks(5);
        context.takeScreenshot("schematic-wrong-off");
        player.run(client -> Config.GHOST_WRONG.set(true));
        run.accept("clear @p");
        signs(player, run);
        run.accept("tp @p 0.5 " + FLOOR + " 0.5 0 0");
    }

    /** Signs in the door and in a block that does not belong there. */
    private static void signs(Player player, java.util.function.Consumer<String> run) {
        var context = player.context();
        var door = player.get(client -> at(3, 1, 0));
        var stone = player.get(client -> at(5, 1, 0));
        var front = player.get(client -> at(4, 2, -2));
        run.accept("setblock " + stone.getX() + " " + stone.getY() + " " + stone.getZ() + " stone");
        context.waitTicks(30);
        look(player, Vec3.atCenterOf(door));
        context.waitTicks(20);
        context.takeScreenshot("schematic-sign-turned");
        player.run(client -> {
            check(Marks.count() == 2, "Signs: " + Marks.count());
            check(Marks.getLooked() != null && Marks.getLooked().turned() && Marks.getLooked().getWay() != null, "Not the door: " + Marks.getLooked());
        });
        look(player, Vec3.atCenterOf(stone));
        context.waitTicks(2);
        context.takeScreenshot("schematic-sign-changing");
        context.waitTicks(20);
        context.takeScreenshot("schematic-sign-other");
        player.run(client -> check(Marks.getLooked() != null && !Marks.getLooked().turned() && Marks.getLooked().placed().is(Blocks.STONE) && Marks.getLooked().wanted().is(Blocks.BRICKS), "Not the stone: " + Marks.getLooked()));
        // The world shakes while the player walks, and the sign has to stay where it is.
        var before = player.get(client -> client.player.position());
        context.getInput().holdKey(options -> options.keyDown);
        context.waitTicks(7);
        look(player, Vec3.atCenterOf(stone));
        context.waitTick();
        context.takeScreenshot("schematic-sign-walking");
        context.getInput().releaseKey(options -> options.keyDown);
        // The planned water is lava, and the chest looks to the wrong side.
        var inside = player.get(client -> at(3, 1, 2));
        var water = player.get(client -> at(5, 1, 3));
        var chest = player.get(client -> at(1, 1, 3));
        run.accept("tp @p " + (inside.getX() + .5) + " " + inside.getY() + " " + (inside.getZ() + .5));
        run.accept("setblock " + water.getX() + " " + water.getY() + " " + water.getZ() + " lava");
        run.accept("setblock " + chest.getX() + " " + chest.getY() + " " + chest.getZ() + " chest[facing=south]");
        context.waitTicks(8);
        look(player, Vec3.atCenterOf(water));
        context.waitTicks(15);
        context.takeScreenshot("schematic-sign-liquid");
        player.run(client -> check(Marks.getLooked() != null && Marks.getLooked().placed().is(Blocks.LAVA), "Not the lava: " + Marks.getLooked()));
        run.accept("setblock " + water.getX() + " " + water.getY() + " " + water.getZ() + " air");
        look(player, Vec3.atCenterOf(chest));
        context.waitTicks(80);
        context.takeScreenshot("schematic-sign-chest");
        player.run(client -> check(Marks.getLooked() != null && Marks.getLooked().turned() && Marks.getLooked().getWay() != null, "Not the chest: " + Marks.getLooked()));
        // Stained glass and water are as clear as normal glass.
        var from = player.get(client -> at(2, 1, 2));
        var to = player.get(client -> at(2, 2, 3));
        String between = from.getX() + " " + from.getY() + " " + from.getZ() + " " + to.getX() + " " + to.getY() + " " + to.getZ();
        for (String clear : List.of("glass", "blue_stained_glass", "red_stained_glass_pane", "ice", "water", "stone")) {
            run.accept("fill " + between + " " + clear);
            context.waitTicks(4);
            context.takeScreenshot("schematic-sign-behind-" + clear);
            player.run(client -> check(clear.equals("stone") == (Marks.getLooked() == null), "Behind " + clear + ": " + Marks.getLooked()));
        }
        run.accept("fill " + between + " air");
        // Two of them meet at a corner, and the chest is right behind it.
        var corner = player.get(client -> at(2, 1, 2));
        var one = player.get(client -> at(1, 1, 2));
        var two = player.get(client -> at(2, 1, 3));
        // There is no floor yet, only water that is still flowing away.
        String floor = corner.getX() + " " + (corner.getY() - 1) + " " + corner.getZ();
        run.accept("setblock " + floor + " oak_planks");
        run.accept("tp @p " + (corner.getX() + .5) + " " + corner.getY() + " " + (corner.getZ() + .55));
        context.waitTicks(20);
        for (String clear : List.of("blue_stained_glass", "red_stained_glass_pane", "ice", "stone", "air")) {
            for (var it : List.of(one, two)) run.accept("fill " + it.getX() + " " + it.getY() + " " + it.getZ() + " " + it.getX() + " " + (it.getY() + 1) + " " + it.getZ() + " " + clear);
            context.waitTicks(4);
            look(player, Vec3.atCenterOf(chest));
            context.waitTicks(20);
            context.takeScreenshot("schematic-sign-corner-" + clear);
            player.run(client -> check(clear.equals("stone") == (Marks.getLooked() == null), "Around the corner of " + clear + ": " + Marks.getLooked()));
        }
        // Only a half of it is behind the edge of a wall.
        run.accept("fill " + one.getX() + " " + one.getY() + " " + one.getZ() + " " + one.getX() + " " + (one.getY() + 1) + " " + one.getZ() + " stone");
        context.waitTicks(15);
        context.takeScreenshot("schematic-sign-half");
        run.accept("fill " + one.getX() + " " + one.getY() + " " + one.getZ() + " " + one.getX() + " " + (one.getY() + 1) + " " + one.getZ() + " air");
        run.accept("setblock " + floor + " air");
        context.waitTicks(30);
        run.accept("setblock " + chest.getX() + " " + chest.getY() + " " + chest.getZ() + " air");
        run.accept("tp @p " + before.x + " " + before.y + " " + before.z);
        context.waitTicks(10);
        look(player, Vec3.atCenterOf(stone));
        // Something is in front of it.
        run.accept("fill " + (front.getX() - 1) + " " + FLOOR + " " + (front.getZ() - 1) + " " + (front.getX() + 1) + " " + (FLOOR + 2) + " " + (front.getZ() + 1) + " oak_planks replace air");
        run.accept("execute at @p run fill ~ ~ ~ ~ ~1 ~ air");
        context.waitTicks(20);
        // The planks have pushed the player.
        look(player, Vec3.atCenterOf(stone));
        context.takeScreenshot("schematic-sign-covered");
        player.run(client -> {
            check(Marks.getLooked() == null, "Seen through blocks: " + Marks.getLooked());
            Config.MARKS.set(Config.Mark.THROUGH);
        });
        context.waitTicks(20);
        context.takeScreenshot("schematic-sign-through");
        player.run(client -> {
            check(Marks.getLooked() != null, "Not seen through blocks");
            Config.MARKS.set(Config.Mark.OFF);
        });
        context.waitTicks(20);
        player.run(client -> {
            check(Marks.count() == 0, "There are still signs");
            Config.MARKS.set(Config.Mark.VISIBLE);
        });
        run.accept("fill " + (front.getX() - 1) + " " + FLOOR + " " + (front.getZ() - 1) + " " + (front.getX() + 1) + " " + (FLOOR + 2) + " " + (front.getZ() + 1) + " air replace oak_planks");
    }

    /** A place of the house in the world. */
    private static BlockPos at(int x, int y, int z) {
        var layout = Layout.of(Sites.getSchematic(plan()), plan().getDrawing().placement());
        return new BlockPos(layout.worldX(x, z), layout.worldY(y), layout.worldZ(x, z));
    }

    /** The slider of the project hides everything above. */
    private static void height(Player player) {
        var context = player.context();
        player.open();
        player.tab(BuildScreen.PROJECTS);
        var row = player.area(player.widget(it -> it.projects.right, "height"));
        player.click(new me.tinyoverflow.bookbinder.api.Area(row.x() + 8, row.y() + 18, 2, 6));
        player.run(client -> check(plan().getHeight() == 1, "Not the lowest layer: " + plan().getHeight()));
        context.getInput().scroll(1);
        context.waitTicks(5);
        context.waitFor(client -> Preview.isReady());
        player.run(client -> check(plan().getHeight() == 2, "The wheel leads to " + plan().getHeight()));
        player.away();
        context.takeScreenshot("schematic-height-book");
        player.close();
        context.waitTicks(5);
        context.takeScreenshot("schematic-height");
        player.open();
        player.tab(BuildScreen.PROJECTS);
        player.click(new me.tinyoverflow.bookbinder.api.Area(row.x() + row.w() - 10, row.y() + 18, 2, 6));
        player.away();
        context.takeScreenshot("schematic-height-all");
        player.run(client -> check(plan().getHeight() == Site.Plan.ALL, "Not everything: " + plan().getHeight()));
        player.close();
        context.waitTicks(5);
        context.waitFor(client -> Preview.isReady());
    }

    /** One after the other from the bottom to the top, and a message at the end. */
    private static void layers(Player player, java.util.function.Consumer<String> run) {
        var context = player.context();
        height(player);
        player.run(client -> Config.GHOST_LAYERS.set(Config.Layer.CURRENT));
        check(layer(player) == 0, "Layer " + layer(player));
        for (int y = 0; y < 4; y++) {
            context.waitTicks(10);
            context.waitFor(client -> Preview.isReady());
            context.waitTicks(5);
            context.takeScreenshot("schematic-layer-" + y);
            check(layer(player) == y, "Layer " + layer(player) + " instead of " + y);
            player.run(client -> check(!Progress.isBuilt(active()), "Finished too early"));
            int now = y;
            var commands = player.get(client -> {
                var layout = Layout.of(Sites.getSchematic(plan()), plan().getDrawing().placement());
                var all = new java.util.ArrayList<String>();
                house().forEach((pos, state) -> {
                    // Both halves of the door at once, and the water when there are walls around it.
                    if (pos.getY() != now && !(state.getBlock() instanceof DoorBlock && now == 1 && pos.getY() == 2) || state.getBlock() instanceof DoorBlock && now == 2) return;
                    all.add("setblock " + layout.worldX(pos.getX(), pos.getZ()) + " " + layout.worldY(pos.getY()) + " " + layout.worldZ(pos.getX(), pos.getZ()) + " " + BlockStateParser.serialize(state.rotate(layout.rotation())));
                });
                return all;
            });
            commands.forEach(run);
        }
        context.waitTicks(20);
        player.run(client -> check(Sites.getLayer(plan()) == Layers.ALL && Progress.isBuilt(active()), "Not finished: " + Sites.getLayer(plan()) + " " + active().getSite().getTally()));
        player.toast("built." + player.get(client -> active().getId()), "Haus am See: Fertig gebaut");
        player.run(client -> check(me.tinyoverflow.buildbook.NoteHud.getShown() == null, "The note is still there"));
        context.takeScreenshot("schematic-built");
    }

    /** Nothing is counted in the archive. Back again, it knows what has changed since then. */
    private static void archive(Player player, java.util.function.Consumer<String> run) {
        var context = player.context();
        var house = player.get(client -> active());
        var id = player.get(client -> plan().getId());
        player.open();
        player.tab(BuildScreen.PROJECTS);
        player.click(it -> it.projects.right, "archive");
        context.waitTicks(10);
        player.away();
        context.takeScreenshot("schematic-archive");
        player.run(client -> check(house.isArchived() && active() != house && Session.getNotebook().getOpen().size() == 1, "Not in the archive"));
        player.run(client -> check(!Preview.isReady(), "It can still be seen"));
        var box = player.get(client -> ((Site.Plan) house.getSite()).getDrawing().placement().box());
        run.accept("setblock " + box.minX() + " " + (FLOOR + 3) + " " + box.minZ() + " air");
        context.waitTicks(30);
        player.run(client -> check(house.getSite().getTally().get(BRICKS).built() == 54, "It is still counted"));
        // Only the other one is in the list, until those in the archive are shown.
        player.run(client -> check(((BuildScreen) client.gui.screen()).projects.getProjects().size() == 1, "It is still in the list"));
        player.click(it -> it.projects.left, "archived");
        context.waitTicks(5);
        player.click(player.entry(it -> it.projects.left, "list", 1));
        player.away();
        context.takeScreenshot("schematic-archive-shown");
        player.click(it -> it.projects.right, "restore");
        context.waitTicks(30);
        context.waitFor(client -> Preview.isReady());
        player.run(client -> check(!house.isArchived() && house.getSite().getTally().get(BRICKS).built() == 53 && ((Site.Plan) house.getSite()).getId().equals(id), "Not counted again: " + house.getSite().getTally()));
        player.away();
        context.takeScreenshot("schematic-restored");
        player.run(client -> Config.GHOST_LAYERS.set(Config.Layer.ALL));
        player.close();
    }
}
