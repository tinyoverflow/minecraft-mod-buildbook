package me.tinyoverflow.buildbook.gametest;

import static me.tinyoverflow.buildbook.gametest.Player.FLOOR;
import static me.tinyoverflow.buildbook.gametest.Player.active;
import static me.tinyoverflow.buildbook.gametest.Player.check;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.selection.Box;
import fi.dy.masa.litematica.util.FileType;
import fi.dy.masa.litematica.util.PasteLayerBehavior;
import fi.dy.masa.litematica.util.ReplaceBehavior;
import fi.dy.masa.litematica.util.SchematicPlacingUtils;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.buildbook.Progress;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.compat.Schematics;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.schematic.Capture;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import me.tinyoverflow.buildbook.schematic.SchematicFormat;
import me.tinyoverflow.buildbook.site.Sites;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

/** Builds after a schematic. Only with -PwithLitematica. */
public final class LitematicaGameTest implements FabricClientGameTest {
    private static final BlockPos ORIGIN = new BlockPos(-3, FLOOR, 5);
    private static final String BRICKS = "minecraft:stone_bricks";
    private static final String STAIRS = "minecraft:oak_stairs";

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!FabricLoader.getInstance().isModLoaded("litematica")) return;
        var player = new Player(context);
        player.german();
        try (var world = context.worldBuilder().create()) {
            player.window(1680, 944, 4);
            player.platform(world);
            java.util.function.Consumer<String> command = world.getServer()::runCommand;
            build(command, -3, 5, "east");
            context.waitTicks(10);
            player.run(client -> {
                var capture = Capture.of(client.level, BlockBox.between(-3, FLOOR, 5, 1, FLOOR + 1, 6), true);
                for (var format : SchematicFormat.values()) Placements.compare(client.level, SchematicFiles.save("Für Litematica", capture, true, format).join(), format);
            });
            var placement = player.get(client -> Placements.place(client.level, ORIGIN, ORIGIN.offset(4, 1, 1), "Haus am See"));
            command.accept("fill -12 " + FLOOR + " -12 12 " + (FLOOR + 5) + " 12 minecraft:air");
            context.waitTicks(10);

            player.run(client -> {
                active().add("minecraft:torch", 12);
                active().setName("Haus am See");
                check(Schematics.isAvailable() && Schematics.getPlacements().size() == 1, "Placements: " + Schematics.getPlacements());
                Sites.choose(active(), Schematics.getPlacements().getFirst());
            });
            context.waitTicks(30);
            player.run(client -> {
                check(active().find(BRICKS).orElseThrow().getGoal() == 10 && active().find(STAIRS).orElseThrow().getGoal() == 3, "Amounts of the plan");
                check(!Progress.isPlanned(active(), active().find("minecraft:torch").orElseThrow()), "The torch is not in the plan");
            });
            expect(player, BRICKS, 0, 0, "Nothing built");

            command.accept("setblock 5 " + FLOOR + " 5 " + BRICKS);
            command.accept("setblock -3 " + FLOOR + " 5 " + BRICKS);
            expect(player, BRICKS, 1, 0, "Only at the right place");
            command.accept("fill -3 " + FLOOR + " 6 -1 " + FLOOR + " 6 " + STAIRS + "[facing=west]");
            expect(player, STAIRS, 3, 3, "Turned the wrong way");
            command.accept("setblock -3 " + FLOOR + " 6 " + STAIRS + "[facing=east]");
            expect(player, STAIRS, 3, 2, "One turned around");

            player.open();
            player.click(player.entry(it -> it.note.left, "list", player.get(client -> active().getMaterials().indexOf(active().find(STAIRS).orElseThrow()))));
            player.away();
            context.takeScreenshot("plan-wrong");
            player.tab(BuildScreen.PROJECTS);
            context.takeScreenshot("plan-project");
            player.sheet(player.widget(it -> it.projects.right, "site"));
            player.away();
            context.takeScreenshot("plan-site");
            player.close();

            // Litematica places everything again, and Buildbook has to find the same places.
            command.accept("fill -12 " + FLOOR + " -12 12 " + (FLOOR + 5) + " 12 minecraft:air");
            for (var rotation : Rotation.values()) for (var mirror : Mirror.values()) {
                player.run(client -> Placements.turn(placement, rotation, mirror));
                context.waitTicks(25);
                player.run(client -> Placements.paste(client, placement));
                context.waitTicks(10);
                expect(player, BRICKS, 10, 0, rotation + " " + mirror);
                expect(player, STAIRS, 3, 0, rotation + " " + mirror);
                command.accept("fill -12 " + FLOOR + " -12 12 " + (FLOOR + 5) + " 12 minecraft:air");
                context.waitTicks(10);
                expect(player, BRICKS, 0, 0, "Removed after " + rotation + " " + mirror);
            }

            player.run(client -> Placements.remove(placement));
            context.waitTicks(30);
            player.run(client -> check(active().getSite() instanceof Site.Plan && active().find(BRICKS).orElseThrow().isPlanned(), "The site should stay"));
        }
    }

    /** Ten stone bricks and three stairs. */
    private static void build(java.util.function.Consumer<String> command, int x, int z, String facing) {
        command.accept("fill " + x + " " + FLOOR + " " + z + " " + (x + 4) + " " + (FLOOR + 1) + " " + z + " " + BRICKS);
        command.accept("fill " + x + " " + FLOOR + " " + (z + 1) + " " + (x + 2) + " " + FLOOR + " " + (z + 1) + " " + STAIRS + "[facing=" + facing + "]");
    }

    private static void expect(Player player, String item, long built, int wrong, String what) {
        player.context().waitTicks(6);
        player.run(client -> {
            var material = active().find(item).orElseThrow();
            var amounts = Progress.of(active(), material);
            check(amounts.built() == built && Progress.wrong(active(), material) == wrong, what + ", " + item + ": " + amounts.built() + " built, " + Progress.wrong(active(), material) + " wrong");
        });
    }

    /** Only loaded if Litematica is there. */
    static final class Placements {
        /** Without texts in the corner, and with blocks that shine through instead of only their edges. */
        static void pretty(Player player) {
            me.tinyoverflow.buildbook.gametest.film.Ghosts.putOnTop();
            player.run(client -> {
                fi.dy.masa.litematica.config.Configs.InfoOverlays.BLOCK_INFO_LINES_ENABLED.setBooleanValue(false);
                fi.dy.masa.litematica.config.Configs.Colors.SCHEMATIC_OVERLAY_COLOR_MISSING.setValueFromString("#1833B3E6");
                fi.dy.masa.litematica.config.Configs.Visuals.RENDER_BLOCKS_AS_TRANSLUCENT.setBooleanValue(true);
                fi.dy.masa.litematica.config.Configs.Visuals.GHOST_BLOCK_ALPHA.setDoubleValue(.55);
            });
        }

        static Object place(net.minecraft.world.level.Level level, BlockPos from, BlockPos to, String name) {
            var area = new AreaSelection();
            area.setName(name);
            area.addSubRegionBox(new Box(from, to, name), true);
            var schematic = LitematicaSchematic.createFromWorld(level, area, new LitematicaSchematic.SchematicSaveInfo(false, true), "Test", message -> {});
            var placement = SchematicPlacement.createFor(schematic, from, name, true, true);
            DataManager.getSchematicPlacementManager().addSchematicPlacement(placement, false);
            return placement;
        }

        /** Litematica reads what this mod has written. */
        static void compare(net.minecraft.world.level.Level level, String file, SchematicFormat format) {
            boolean own = format == SchematicFormat.LITEMATIC;
            var schematic = LitematicaSchematic.createFromFile(SchematicFiles.getFolder(), file, own ? FileType.LITEMATICA_SCHEMATIC : FileType.SPONGE_SCHEMATIC);
            check(schematic != null, "Litematica cannot read " + file);
            var blocks = schematic.getSubRegionContainer(file.substring(0, file.lastIndexOf('.')) + (own ? "" : " (Converted Sponge)"));
            for (int x = 0; x < 5; x++) for (int y = 0; y < 2; y++) for (int z = 0; z < 2; z++) {
                var there = level.getBlockState(new BlockPos(x - 3, y + FLOOR, z + 5));
                check(blocks.get(x, y, z) == there, "Litematica finds " + blocks.get(x, y, z) + " instead of " + there);
            }
            // It does not count those of other formats.
            check(!own || schematic.getMetadata().getTotalBlocks() == 13, "Blocks: " + schematic.getMetadata().getTotalBlocks());
        }

        static void turn(Object placement, Rotation rotation, Mirror mirror) {
            ((SchematicPlacement) placement).setRotation(rotation, null);
            ((SchematicPlacement) placement).setMirror(mirror, null);
        }

        static void paste(net.minecraft.client.Minecraft client, Object placement) {
            var server = client.getSingleplayerServer();
            var level = server.overworld();
            server.execute(() -> {
                for (int x = -1; x <= 0; x++) for (int z = -1; z <= 0; z++) {
                    SchematicPlacingUtils.placeToWorldWithinChunk(level, new ChunkPos(x, z), (SchematicPlacement) placement, ReplaceBehavior.ALL, PasteLayerBehavior.ALL, false);
                }
            });
        }

        static void remove(Object placement) {
            DataManager.getSchematicPlacementManager().removeSchematicPlacement((SchematicPlacement) placement);
        }
    }
}
