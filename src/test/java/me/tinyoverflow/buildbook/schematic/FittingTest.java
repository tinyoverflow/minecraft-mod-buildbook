package me.tinyoverflow.buildbook.schematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import me.tinyoverflow.buildbook.schematic.Fitting.Kind;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FittingTest {
    private static final String SIGN = "front_text:{messages:[\"Lager\",\"\",\"\",\"\"],color:\"red\",has_glowing_text:1b},back_text:{messages:[\"\",\"\",\"\",\"\"]}";

    @TempDir
    Path folder;

    @BeforeAll
    static void start() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static CompoundTag tag(String text) {
        try {
            return TagParser.parseCompoundFully(text);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalArgumentException(e);
        }
    }

    private Schematic read(String ending, String text) throws IOException {
        Path file = Files.createTempFile(folder, "a", ending);
        NbtIo.writeCompressed(tag(text), file);
        return SchematicReader.read(file);
    }

    @Test
    void knowsWhereThePlayerClicked() {
        // Its middle is one half to the right and up if it has an even size, seen from the front.
        for (Direction it : Direction.Plane.HORIZONTAL) {
            var right = it.getCounterClockWise();
            for (double shift : new double[] {0, .5}) {
                var at = new Vec3(5.5 - it.getStepX() * .46875 + right.getStepX() * shift, 5.5 + shift, 5.5 - it.getStepZ() * .46875 + right.getStepZ() * shift);
                assertEquals(new BlockPos(5, 5, 5), Fitting.ofEntity("minecraft:painting", tag("{variant:\"minecraft:kebab\",facing:" + it.get2DDataValue() + "b}"), at).pos(), it + " " + shift);
            }
        }
        assertEquals(new BlockPos(1, 2, 3), Fitting.ofEntity("item_frame", tag("{Facing:1b}"), new Vec3(1.5, 2.03125, 3.5)).pos());
    }

    @Test
    void forgetsWhatCannotBeBuilt() {
        var frame = Fitting.ofEntity("minecraft:item_frame", tag("{Facing:3b,UUID:[I;1,2,3,4],CustomName:\"Alex\",Item:{id:\"minecraft:clock\",count:1}}"), Vec3.ZERO);
        assertEquals(tag("{Item:{id:\"minecraft:clock\",count:1}}"), frame.data());
        assertNull(Fitting.ofEntity("minecraft:cow", new CompoundTag(), Vec3.ZERO));
        assertNull(Fitting.ofEntity("minecraft:armor_stand", new CompoundTag(), new Vec3(Double.NaN, 0, 0)));
        assertNull(Fitting.ofSign(tag("{front_text:{messages:[\"\",\" \",{text:\"\"},\"\"]}}"), BlockPos.ZERO));
        assertFalse(Fitting.ofSign(tag("{front_text:{messages:[\"a\",\"\",\"\",\"\"],filtered_messages:[\"b\",\"\",\"\",\"\"]}}"), BlockPos.ZERO).data().toString().contains("filtered"));
    }

    @Test
    void needsItems() {
        assertEquals(Map.of("minecraft:item_frame", 1, "minecraft:clock", 1), Fitting.ofEntity("item_frame", tag("{Item:{id:\"minecraft:clock\",count:1}}"), Vec3.ZERO).items().items());
        assertEquals(Map.of("minecraft:armor_stand", 1, "minecraft:iron_helmet", 1),
            Fitting.ofEntity("armor_stand", tag("{equipment:{head:{id:\"minecraft:iron_helmet\"},mainhand:{id:\"minecraft:stick\"}}}"), Vec3.ZERO).items().items());
    }

    @Test
    void comesBackFromAFile() throws IOException {
        var schematic = new Schematic(20, 4, 4);
        schematic.set(1, 0, 1, Blocks.OAK_SIGN.defaultBlockState());
        schematic.add(Fitting.ofSign(tag("{" + SIGN + "}"), new BlockPos(1, 0, 1)));
        schematic.add(Fitting.ofEntity("item_frame", tag("{Facing:5b,ItemRotation:3b,Item:{id:\"minecraft:clock\",count:1}}"), new Vec3(18.03125, 1.5, 2.5)));
        schematic.add(Fitting.ofEntity("painting", tag("{facing:2b,variant:\"minecraft:pool\"}"), new Vec3(3, 1.5, .96875)));
        schematic.add(Fitting.ofEntity("armor_stand", tag("{Rotation:[45f,0f]}"), new Vec3(3.5, 0, 2.5)));
        // Not on a sign, and outside.
        schematic.add(Fitting.ofSign(tag("{" + SIGN + "}"), new BlockPos(2, 0, 1)));
        schematic.add(Fitting.ofEntity("armor_stand", new CompoundTag(), new Vec3(-.5, 0, 2.5)));
        assertEquals(4, schematic.getFittings().size());
        assertEquals(2, schematic.getSections().size());
        for (var format : SchematicFormat.values()) {
            var read = SchematicReader.read(folder.resolve(SchematicWriter.write(folder, "a", schematic, format)));
            assertEquals(schematic.getFittings(), read.getFittings());
        }
    }

    @Test
    void readsLitematica() throws IOException {
        // The second corner is the lower one.
        var read = read(".litematic", "{MinecraftDataVersion:" + SharedConstants.getCurrentVersion().dataVersion().version() + ",Regions:{a:{Position:{x:0,y:0,z:0},Size:{x:-2,y:1,z:1},"
            + "BlockStatePalette:[{id:\"minecraft:air\"},{id:\"minecraft:oak_sign\"}],BlockStates:[L;1l],TileEntities:[{id:\"minecraft:sign\",x:0,y:0,z:0," + SIGN + "}],"
            + "Entities:[{id:\"minecraft:item_frame\",Pos:[.5d,.5d,.03125d],Facing:3b},{id:\"minecraft:painting\"},{id:\"minecraft:cow\",Pos:[0d,0d,0d]}]}}}");
        assertEquals(List.of(Kind.SIGN, Kind.FRAME), read.getFittings().stream().map(Fitting::kind).toList());
        assertEquals(List.of(new BlockPos(0, 0, 0), new BlockPos(1, 0, 0)), read.getFittings().stream().map(Fitting::pos).toList());
    }

    @Test
    void readsOldStructures() throws IOException {
        // From 1.16.5, when signs had only one side and motives had another name.
        var read = read(".nbt", "{DataVersion:2586,size:[2,1,2],palette:[{Name:\"minecraft:oak_sign\"}],blocks:[{pos:[1,0,1],state:0,nbt:{id:\"minecraft:sign\",Text1:'{\"text\":\"Hallo\"}',Text2:'{\"text\":\"\"}',Text3:'{\"text\":\"\"}',Text4:'{\"text\":\"\"}',Color:\"black\"}}],"
            + "entities:[{pos:[.5d,.5d,.03125d],blockPos:[0,0,0],nbt:{id:\"minecraft:painting\",Motive:\"minecraft:kebab\",Facing:0b,Pos:[0d,0d,0d]}}]}");
        assertEquals(List.of(Kind.SIGN, Kind.PAINTING), read.getFittings().stream().map(Fitting::kind).toList());
        assertEquals("{text:\"Hallo\"}", read.getFittings().getFirst().data().getCompoundOrEmpty("front_text").getListOrEmpty("messages").getFirst().toString());
        assertEquals("minecraft:kebab", read.getFittings().getLast().data().getString("variant").orElseThrow());
        assertEquals(Direction.SOUTH, read.getFittings().getLast().facing());
    }

    @Test
    void readsWorldEdit() throws IOException {
        int now = SharedConstants.getCurrentVersion().dataVersion().version();
        String sign = "BlockEntities:[{Pos:[I;0,0,0],Id:\"minecraft:sign\",Data:{" + SIGN + "}}]";
        var three = read(".schem", "{Schematic:{Version:3,DataVersion:" + now + ",Width:1s,Height:1s,Length:1s,Offset:[I;9,9,9],Blocks:{Palette:{\"minecraft:oak_sign\":0},Data:[B;0b]," + sign + "},"
            + "Entities:[{Id:\"minecraft:armor_stand\",Pos:[.5d,0d,.5d],Data:{}}]}}");
        assertEquals(List.of(Kind.SIGN, Kind.STAND), three.getFittings().stream().map(Fitting::kind).toList());
        // There the places are those in the world.
        var two = read(".schem", "{Version:2,DataVersion:" + now + ",Width:1s,Height:1s,Length:1s,Offset:[I;100,64,-20],Palette:{\"minecraft:stone\":0},BlockData:[B;0b],"
            + "Entities:[{Id:\"minecraft:armor_stand\",Pos:[100.5d,64d,-19.5d]}]}");
        assertEquals(BlockPos.ZERO, two.getFittings().getFirst().pos());
    }
}
