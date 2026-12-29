package me.tinyoverflow.buildbook.compat;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.container.LitematicaBlockStateContainer;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.placement.SubRegionPlacement;
import fi.dy.masa.litematica.util.PositionUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import me.tinyoverflow.buildbook.schematic.Schematic;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.Blueprint;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.Util;

/** Reads what Litematica has placed. The schematic itself is used and not its preview, which only exists near the player. */
final class Litematica implements Schematics.Source {
    /** Where a part of a placement is and how it is turned. */
    private record Region(String name, BlockPos position, Rotation rotation, Mirror mirror) {}

    private record State(BlockPos origin, Rotation rotation, Mirror mirror, List<Region> regions, long modified) {}

    Litematica() {
        // Fails right away if these are missing, and not only when the player needs them.
        DataManager.getSchematicPlacementManager().getAllSchematicsPlacements();
    }

    private static State state(SchematicPlacement placement) {
        var regions = new ArrayList<Region>();
        for (SubRegionPlacement it : placement.getAllSubRegionsPlacements()) {
            if (it.isEnabled()) regions.add(new Region(it.getName(), it.getPos().immutable(), it.getRotation(), it.getMirror()));
        }
        return new State(placement.getOrigin().immutable(), placement.getRotation(), placement.getMirror(), regions, placement.getSchematic().getMetadata().getTimeModified());
    }

    @Override
    public List<Schematics.Placement> placements() {
        return DataManager.getSchematicPlacementManager().getAllSchematicsPlacements().stream()
            .map(it -> new Schematics.Placement(it.getHashId(), it.getName(), state(it))).toList();
    }

    @Override
    public CompletableFuture<Blueprint> read(UUID id) {
        for (SchematicPlacement it : DataManager.getSchematicPlacementManager().getAllSchematicsPlacements()) {
            if (!it.getHashId().equals(id)) continue;
            State state = state(it);
            var schematic = it.getSchematic();
            var containers = state.regions.stream().map(region -> schematic.getSubRegionContainer(region.name)).toList();
            var sizes = state.regions.stream().map(region -> schematic.getAreaSizes().get(region.name)).toList();
            return CompletableFuture.supplyAsync(() -> {
                var blueprint = new Blueprint();
                for (int i = 0; i < containers.size(); i++) {
                    if (containers.get(i) != null && sizes.get(i) != null) add(blueprint, state, state.regions.get(i), containers.get(i), sizes.get(i));
                }
                return blueprint;
            }, Util.backgroundExecutor());
        }
        return null;
    }

    /** The same steps as when Litematica pastes a schematic. */
    private static void add(Blueprint blueprint, State placement, Region region, LitematicaBlockStateContainer container, Vec3i areaSize) {
        Mirror mirror = region.mirror;
        if (mirror != Mirror.NONE && (placement.rotation == Rotation.CLOCKWISE_90 || placement.rotation == Rotation.COUNTERCLOCKWISE_90)) {
            mirror = mirror == Mirror.FRONT_BACK ? Mirror.LEFT_RIGHT : Mirror.FRONT_BACK;
        }
        Rotation rotation = placement.rotation.getRotated(region.rotation);
        // Sizes can be negative, then the blocks start at the other corner.
        BlockPos end = PositionUtils.getRelativeEndPositionFromAreaSize(areaSize);
        BlockPos start = new BlockPos(Math.min(0, end.getX()), Math.min(0, end.getY()), Math.min(0, end.getZ()));
        BlockPos corner = PositionUtils.getTransformedBlockPos(region.position, placement.mirror, placement.rotation).offset(placement.origin);
        Vec3i size = container.getSize();
        for (int y = 0; y < size.getY(); y++) for (int z = 0; z < size.getZ(); z++) for (int x = 0; x < size.getX(); x++) {
            BlockState state = Config.INVISIBLE.get() ? container.get(x, y, z) : Schematic.visible(container.get(x, y, z));
            if (state.isAir()) continue;
            if (placement.mirror != Mirror.NONE) state = state.mirror(placement.mirror);
            if (mirror != Mirror.NONE) state = state.mirror(mirror);
            if (rotation != Rotation.NONE) state = state.rotate(rotation);
            BlockPos pos = PositionUtils.getTransformedBlockPos(start.offset(x, y, z), placement.mirror, placement.rotation);
            pos = PositionUtils.getTransformedBlockPos(pos, region.mirror, region.rotation).offset(corner);
            blueprint.add(pos.getX(), pos.getY(), pos.getZ(), state);
        }
    }
}
