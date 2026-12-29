package me.tinyoverflow.buildbook.gametest;

import static me.tinyoverflow.buildbook.gametest.Player.FLOOR;
import static me.tinyoverflow.buildbook.gametest.Player.active;
import static me.tinyoverflow.buildbook.gametest.Player.check;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.List;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.selection.Placement;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.count.Misfit;
import me.tinyoverflow.buildbook.preview.Marks;
import me.tinyoverflow.buildbook.preview.Preview;
import me.tinyoverflow.buildbook.schematic.Capture;
import me.tinyoverflow.buildbook.schematic.Fitting;
import me.tinyoverflow.buildbook.schematic.Layout;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import me.tinyoverflow.buildbook.schematic.SchematicFormat;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.Fittings;
import me.tinyoverflow.buildbook.site.Sites;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.decoration.painting.PaintingVariant;
import net.minecraft.world.entity.decoration.painting.PaintingVariants;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Saves a wall with frames, paintings, signs and an armor stand, and builds it again. */
public final class FittingsGameTest implements FabricClientGameTest {
    private static final String FILE = "Galerie.schem";
    /** 9 x 5 x 4, with the wall in the back. */
    private static final BlockPos CORNER = new BlockPos(-4, FLOOR, 5);
    private static final Vec3i SIZE = new Vec3i(9, 5, 4);
    private static final BlockPos SIGN = new BlockPos(-4, FLOOR + 1, 7);
    private static final BlockPos LARGE = new BlockPos(3, FLOOR + 1, 7);
    /** Lies on the floor. */
    private static final BlockPos LYING = new BlockPos(-1, FLOOR, 6);

    @Override
    public void runTest(ClientGameTestContext context) {
        var player = new Player(context);
        player.german();
        try {
            Files.deleteIfExists(SchematicFiles.getFolder().resolve(FILE));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        try (var world = context.worldBuilder().create()) {
            player.window(1680, 944, 4);
            player.platform(world);
            Shaders.use(context);
            var template = new StructureTemplate();
            world.getServer().runOnServer(server -> {
                furnish(server.overworld());
                template.fillFromWorld(server.overworld(), CORNER, SIZE, true, List.of());
            });
            context.waitTicks(20);
            context.takeScreenshot("fittings-original");
            save(player);
            same(player, world);
            turned(player, world, template);
            wrong(player, world);
            creative(player, world);
            sign(player, world);
            off(player);
        }
    }

    private static void furnish(ServerLevel level) {
        run(level, "fill -4 " + FLOOR + " 8 4 " + (FLOOR + 4) + " 8 stone_bricks");
        run(level, "setblock -4 " + (FLOOR + 1) + " 7 oak_wall_sign[facing=north]");
        run(level, "setblock -4 " + FLOOR + " 6 birch_sign[rotation=8]");
        write(level, SIGN, DyeColor.BLACK, false, "Lager", "", "Holz & Stein", "→ links");
        write(level, new BlockPos(-4, FLOOR, 6), DyeColor.RED, true, "Eingang", "猫", "", "");
        hang(level, new BlockPos(-3, FLOOR + 3, 7), PaintingVariants.KEBAB);
        hang(level, new BlockPos(0, FLOOR + 2, 7), PaintingVariants.MATCH);
        hang(level, LARGE, PaintingVariants.FIGHTERS);
        frame(new ItemFrame(level, new BlockPos(-2, FLOOR + 1, 7), Direction.NORTH), Items.CLOCK, 1);
        frame(new GlowItemFrame(level, new BlockPos(-1, FLOOR, 7), Direction.NORTH), Items.GRASS_BLOCK, 0);
        frame(new ItemFrame(level, new BlockPos(-3, FLOOR + 1, 7), Direction.NORTH), Items.AIR, 0);
        frame(new ItemFrame(level, LYING, Direction.UP), Items.DIAMOND_SWORD, 3);
        var stand = new ArmorStand(EntityTypes.ARMOR_STAND, level);
        stand.snapTo(2.5, FLOOR, 6.5, 135, 0);
        stand.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
        stand.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        level.addFreshEntity(stand);
    }

    private static void run(ServerLevel level, String command) { level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), command); }

    private static void write(ServerLevel level, BlockPos pos, DyeColor color, boolean glowing, String... lines) {
        var text = SignText.EMPTY.asMutable().setColor(color).setTextGlowing(glowing);
        for (int i = 0; i < lines.length; i++) text.setLine(i, Component.literal(lines[i]));
        ((SignBlockEntity) level.getBlockEntity(pos)).setText(text.asImmutable(), SignTextSlot.FRONT);
    }

    private static void hang(ServerLevel level, BlockPos pos, ResourceKey<PaintingVariant> variant) {
        level.addFreshEntity(new Painting(level, pos, Direction.NORTH, level.registryAccess().lookupOrThrow(Registries.PAINTING_VARIANT).getOrThrow(variant)));
    }

    private static void frame(ItemFrame frame, Item item, int rotation) {
        frame.setItem(new ItemStack(item));
        frame.setRotation(rotation);
        frame.level().addFreshEntity(frame);
    }

    private static void clear(TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            var level = server.overworld();
            run(level, "fill -12 " + (FLOOR - 1) + " 13 12 " + (FLOOR - 1) + " 15 smooth_stone");
            for (int i = 0; i < 2; i++) {
                run(level, "kill @e[type=!player]");
                run(level, "fill -12 " + FLOOR + " -12 12 " + (FLOOR + 8) + " 15 air");
            }
        });
    }

    private static void save(Player player) {
        player.run(client -> {
            var capture = Capture.of(client.level, new BlockBox(-4, FLOOR, 5, 4, FLOOR + 4, 8), true);
            check(SchematicFiles.save("Galerie", capture, false, SchematicFormat.SCHEM).join().equals(FILE), "Another file: " + SchematicFiles.list());
            check(SchematicFiles.read(FILE).join().getFittings().size() == 10, "Saved: " + SchematicFiles.read(FILE).join().getFittings());
        });
    }

    private static void plan(Player player, int turns) {
        boolean across = turns % 2 != 0;
        var box = new BlockBox(-4, FLOOR, 5, -4 + (across ? 3 : 8), FLOOR + 4, 5 + (across ? 8 : 3));
        player.run(client -> Sites.choose(active(), new Site.Drawing(FILE, new Placement(box, box, turns))));
        wait(player);
    }

    private static void wait(Player player) {
        player.context().waitTicks(45);
        player.context().waitFor(client -> Preview.isReady());
        player.context().waitTicks(5);
    }

    private static Fittings fittings() { return Sites.getFittings((Site.Plan) active().getSite()); }
    private static int count(byte look) {
        int count = 0;
        for (byte it : fittings().getLooks()) if (it == look) count++;
        return count;
    }

    private static int built(String item) { return active().getSite().getTally().get("minecraft:" + item).built(); }

    private static void same(Player player, TestSingleplayerContext world) {
        plan(player, 0);
        player.run(client -> {
            check(count(Fittings.HIDDEN) == 10, "It is not the same: " + fittings().getMisfits());
            check(built("painting") == 3 && built("item_frame") == 3 && built("glow_item_frame") == 1 && built("clock") == 1 && built("golden_helmet") == 1 && built("armor_stand") == 1, "Built: " + active().getSite().getTally());
            check(active().getMaterials().stream().anyMatch(it -> it.getItem().equals("minecraft:painting") && it.getGoal() == 3), "The paintings are not needed");
        });
        clear(world);
        wait(player);
        player.context().takeScreenshot("fittings-ghost");
        player.run(client -> check(count(Fittings.SHOWN) == 10 && built("painting") == 0, "Something is still there: " + active().getSite().getTally()));
    }

    /** Minecraft turns it too, and it has to be the same. */
    private static void turned(Player player, TestSingleplayerContext world, StructureTemplate template) {
        for (int turns = 1; turns < 4; turns++) {
            clear(world);
            plan(player, turns);
            player.run(client -> check(count(Fittings.SHOWN) == 10, "Something is still there"));
            player.context().takeScreenshot("fittings-ghost-" + turns);
            var rotation = Rotation.values()[turns];
            int now = turns;
            world.getServer().runOnServer(server -> {
                var settings = new StructurePlaceSettings().setRotation(rotation).setIgnoreEntities(false);
                template.placeInWorld(server.overworld(), template.getZeroPositionWithTransform(CORNER, Mirror.NONE, rotation), CORNER, settings, RandomSource.create(0), Block.UPDATE_ALL);
            });
            wait(player);
            player.context().takeScreenshot("fittings-built-" + turns);
            player.run(client -> {
                // Minecraft does not turn what lies on the floor, and rounds the place of paintings with an even size.
                var all = fittings().getMisfits().values();
                check(count(Fittings.HIDDEN) == 7 && all.size() == 3 && all.stream().filter(Misfit::turned).count() == 1 && all.stream().filter(it -> it.placed().text().getString().endsWith("1 nach oben")).count() == 2, now + " turns: " + all);
                var layout = Layout.of(SchematicFiles.read(FILE).join(), ((Site.Plan) active().getSite()).getDrawing().placement());
                for (var it : SchematicFiles.read(FILE).join().getFittings()) {
                    if (it.kind() == Fitting.Kind.SIGN) continue;
                    var placed = it.placed(layout);
                    var there = placed.create(client.level).position();
                    check(there.distanceTo(placed.at()) < .01, placed + " is at " + there);
                }
                check(active().getSite().getTally().get("minecraft:diamond_sword").wrong() == 1, "The sword counts");
            });
        }
        clear(world);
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

    private static <T extends Entity> T first(ServerLevel level, Class<T> type, BlockPos pos) { return level.getEntitiesOfClass(type, new AABB(pos)).getFirst(); }

    private static void wrong(Player player, TestSingleplayerContext world) {
        plan(player, 0);
        world.getServer().runOnServer(server -> {
            var level = server.overworld();
            furnish(level);
            first(level, ItemFrame.class, new BlockPos(-2, FLOOR + 1, 7)).setItem(new ItemStack(Items.COMPASS));
            first(level, ItemFrame.class, LYING).setRotation(5);
            first(level, ArmorStand.class, new BlockPos(2, FLOOR, 6)).snapTo(2.5, FLOOR, 6.5, 0, 0);
            first(level, Painting.class, new BlockPos(-3, FLOOR + 3, 7)).discard();
            hang(level, new BlockPos(-3, FLOOR + 3, 7), PaintingVariants.AZTEC);
            first(level, Painting.class, new BlockPos(0, FLOOR + 2, 7)).discard();
            hang(level, new BlockPos(0, FLOOR + 1, 7), PaintingVariants.MATCH);
            write(level, SIGN, DyeColor.BLACK, false, "Küche", "", "", "");
        });
        wait(player);
        player.context().takeScreenshot("fittings-wrong");
        player.run(client -> check(fittings().getMisfits().size() == 6, "Wrong: " + fittings().getMisfits()));
        problem(player, new BlockPos(-2, FLOOR + 1, 7), "item");
        problem(player, new BlockPos(-3, FLOOR + 3, 7), "painting");
        problem(player, new BlockPos(0, FLOOR + 2, 7), "place");
        problem(player, SIGN, "text");
        problem(player, new BlockPos(2, FLOOR, 6), "turned");
    }

    private static void problem(Player player, BlockPos pos, String title) {
        look(player, Vec3.atCenterOf(pos));
        player.context().waitTicks(20);
        player.context().takeScreenshot("fittings-mark-" + title);
        player.run(client -> check(Marks.getProblem() instanceof Misfit it && it.title().equals(title), "Not " + title + ": " + Marks.getProblem()));
    }

    /** The server would choose a random painting. */
    private static void creative(Player player, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            var level = server.overworld();
            run(level, "kill @e[type=painting]");
            run(level, "gamemode creative @a");
            run(level, "tp @a 1.5 " + FLOOR + " 5.2 0 0");
            run(level, "item replace entity @a weapon.mainhand with painting");
        });
        wait(player);
        // Not where a painting of this size begins.
        look(player, new Vec3(1.7, FLOOR + 2.5, 8));
        player.context().getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        player.context().waitTicks(30);
        player.context().takeScreenshot("fittings-creative");
        world.getServer().runOnServer(server -> {
            var all = server.overworld().getEntitiesOfClass(Painting.class, new AABB(CORNER).inflate(16));
            check(all.size() == 1 && all.getFirst().getVariant().is(PaintingVariants.FIGHTERS) && all.getFirst().getPos().equals(LARGE), "Another painting: " + all.stream().map(it -> it.getVariant() + " " + it.getPos()).toList());
            var held = server.getPlayerList().getPlayers().getFirst().getMainHandItem();
            check(ItemStack.isSameItemSameComponents(held, new ItemStack(Items.PAINTING)), "The item stays changed: " + held);
        });
        player.run(client -> check(built("painting") == 1 && active().getSite().getTally().get("minecraft:painting").wrong() == 0, "Paintings: " + active().getSite().getTally()));
    }

    private static void sign(Player player, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            var level = server.overworld();
            run(level, "setblock " + SIGN.getX() + " " + SIGN.getY() + " " + SIGN.getZ() + " air");
            run(level, "tp @a -2.5 " + FLOOR + " 5.2 0 0");
            run(level, "item replace entity @a weapon.mainhand with oak_sign");
        });
        wait(player);
        look(player, new Vec3(-3.5, FLOOR + 1.5, 8));
        player.context().getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        player.context().waitFor(client -> client.gui.screen() instanceof AbstractSignEditScreen);
        player.context().waitTicks(3);
        player.context().takeScreenshot("fittings-sign");
        player.press(InputConstants.KEY_ESCAPE);
        wait(player);
        world.getServer().runOnServer(server -> {
            var text = ((SignBlockEntity) server.overworld().getBlockEntity(SIGN)).getText(SignTextSlot.FRONT).getMessages(false).stream().map(Component::getString).toList();
            check(text.equals(List.of("Lager", "", "Holz & Stein", "→ links")), "Written: " + text);
        });
        player.run(client -> check(!fittings().getMisfits().containsKey(SIGN), "The sign is wrong: " + fittings().getMisfits()));
    }

    private static void off(Player player) {
        player.run(client -> Config.FITTINGS.set(false));
        wait(player);
        player.run(client -> {
            check(count(Fittings.HIDDEN) == 10 && fittings().getMisfits().isEmpty(), "They are still there");
            check(active().getMaterials().stream().noneMatch(it -> it.getItem().equals("minecraft:painting") && it.isPlanned()), "The paintings are still needed");
            check(built("stone_bricks") == 45, "The blocks are forgotten: " + active().getSite().getTally());
            Config.FITTINGS.set(true);
        });
        wait(player);
        player.run(client -> check(built("painting") == 1, "They do not come back: " + active().getSite().getTally()));
    }
}
