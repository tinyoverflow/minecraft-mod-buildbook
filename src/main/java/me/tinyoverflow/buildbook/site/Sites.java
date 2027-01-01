package me.tinyoverflow.buildbook.site;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import me.tinyoverflow.buildbook.Announcer;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.compat.Schematics;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.buildbook.core.Contents;
import me.tinyoverflow.buildbook.core.Material;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.core.Section;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.core.Tally;
import me.tinyoverflow.buildbook.count.Aging;
import me.tinyoverflow.buildbook.count.BlockItems;
import me.tinyoverflow.buildbook.preview.Preview;
import me.tinyoverflow.buildbook.schematic.Layers;
import me.tinyoverflow.buildbook.schematic.Schematic;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import me.tinyoverflow.buildbook.settings.Config;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Util;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Counts what is built at the sites of all projects that are not in the archive, section by section and only where something has changed. */
public final class Sites {
    /** For the corners. That many sections take about a tenth of a second when the site is created. */
    public static final int MAX_SECTIONS = 2048;
    /** How long it may work in each tick, in nanoseconds. */
    private static final long BUDGET = 2_000_000;
    private static final int PLAN_INTERVAL = 20;
    private static final int FITTINGS_INTERVAL = 10;

    /** What is known of a schematic in this world. */
    private static final class Known {
        private Object state;
        /** Whether frames, paintings, armor stands and texts on signs belong to it. */
        private boolean complete;
        /** Whether light and barriers belong to it. */
        private boolean invisible;
        /** Whether it was somewhere else before it was read. */
        private boolean moved;
        private Blueprint blueprint;
        /** Null if it is from another mod. */
        private Schematic schematic;
        /** Null if it is not read right now. */
        private CompletableFuture<Read> reading;
    }

    private record Read(Blueprint blueprint, Schematic schematic) {}

    /**
     * The layer that is built right now.
     *
     * @param number counted from the bottom of the schematic, beginning with 1
     * @param needed all items of it, even those that are built
     */
    public record Phase(int number, Map<String, Integer> needed, Tally tally) {}

    private static final Set<Long> DIRTY = new LinkedHashSet<>();
    private static final Map<UUID, Known> PLANS = new HashMap<>();
    /** What was excluded the last time, by the id of the project. */
    private static final Map<UUID, Set<String>> UNWANTED = new HashMap<>();
    /** The last one that was asked for. It stays the same until something changes. */
    private static Phase phase;
    private static Site.Plan phaseOf;
    private static int phaseLayer;
    private static ClientLevel level;
    private static Site.Place place;
    private static int ticks;

    private Sites() {}

    public static void register() {
        ClientChunkEvents.CHUNK_LOAD.register((where, chunk) -> {
            if (where == level) addAll(chunk.getPos().x(), chunk.getPos().z());
        });
    }

    /** The world the player is in, null outside of one. */
    public static Site.Place getPlace() { return place; }

    public static void blockChanged(BlockPos pos) {
        if (level != null && isBuiltIn(SectionPos.asLong(pos))) DIRTY.add(SectionPos.asLong(pos));
    }

    private static boolean isBuiltIn(long section) {
        if (Session.getNotebook() == null) return false;
        for (Project project : Session.getNotebook().getOpen()) if (touches(project.getSite(), section)) return true;
        return false;
    }

    /** Null if the schematic is not in this world. The worlds of a server can have the same schematics at the same place. */
    private static Known known(Site.Plan plan) {
        return plan.getPlace().equals(place) ? PLANS.get(plan.getId()) : null;
    }

    private static boolean touches(Site site, long section) {
        return switch (site) {
            case null -> false;
            case Site.Corners corners -> corners.getPlace().equals(place) && touches(corners.getBox(), section);
            case Site.Plan plan -> {
                Known known = known(plan);
                yield known != null && known.blueprint != null && known.blueprint.has(section);
            }
        };
    }

    /** Whether some of the box is in this section of 16 x 16 x 16 blocks. */
    private static boolean touches(BlockBox box, long section) {
        int x = SectionPos.x(section);
        int y = SectionPos.y(section);
        int z = SectionPos.z(section);
        return x >= box.minX() >> 4 && x <= box.maxX() >> 4 && y >= box.minY() >> 4 && y <= box.maxY() >> 4 && z >= box.minZ() >> 4 && z <= box.maxZ() >> 4;
    }

    private static Set<Long> sectionsOf(Site site) {
        return switch (site) {
            case null -> Set.of();
            case Site.Corners corners when corners.getPlace().equals(place) -> sectionsOf(corners.getBox());
            case Site.Corners corners -> Set.of();
            case Site.Plan plan -> {
                Known known = known(plan);
                yield known == null || known.blueprint == null ? Set.of() : known.blueprint.getSections();
            }
        };
    }

    private static Set<Long> sectionsOf(BlockBox box) {
        var all = new HashSet<Long>();
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++)
            for (int y = box.minY() >> 4; y <= box.maxY() >> 4; y++)
                for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) all.add(SectionPos.asLong(x, y, z));
        return all;
    }

    public static long countSections(BlockBox box) {
        return (long) ((box.maxX() >> 4) - (box.minX() >> 4) + 1) * ((box.maxY() >> 4) - (box.minY() >> 4) + 1) * ((box.maxZ() >> 4) - (box.minZ() >> 4) + 1);
    }

    private static void addAll(int chunkX, int chunkZ) {
        if (Session.getNotebook() == null) return;
        for (int y = level.getMinSectionY(); y <= level.getMaxSectionY(); y++) {
            long section = SectionPos.asLong(chunkX, y, chunkZ);
            if (isBuiltIn(section)) DIRTY.add(section);
        }
    }

    private static void enter(ClientLevel now) {
        level = now;
        place = now == null ? null : Session.getPlace(now);
        DIRTY.clear();
        PLANS.clear();
        UNWANTED.clear();
        phaseOf = null;
        ticks = 0;
        if (now != null) Session.getNotebook().getOpen().forEach(it -> DIRTY.addAll(sectionsOf(it.getSite())));
    }

    public static void tick(Minecraft client) {
        if (client.level != level) enter(client.level);
        if (level == null) return;
        if (ticks++ % PLAN_INTERVAL == 0) findPlans();
        finishReading();
        followWishes();
        if (ticks % FITTINGS_INTERVAL == 0) compareFittings(client.gameRenderer.mainCamera().position());
        long end = System.nanoTime() + BUDGET;
        var waiting = DIRTY.iterator();
        while (waiting.hasNext() && System.nanoTime() < end) {
            long section = waiting.next();
            waiting.remove();
            scan(section);
        }
    }

    /** Looks again at a schematic when the player has excluded something from it, or brought it back, and when note blocks matter or not. */
    private static void followWishes() {
        boolean changed = BlockItems.setTuned(Config.TUNING.get());
        for (Project project : Session.getNotebook().getOpen()) {
            if (!(project.getSite() instanceof Site.Plan plan)) continue;
            var before = UNWANTED.put(project.getId(), project.getUnwanted());
            if (!changed && (before == null || before.equals(project.getUnwanted()))) continue;
            look(plan);
            Announcer.skip();
        }
    }

    private static void compareFittings(Vec3 eye) {
        for (Project project : Session.getNotebook().getOpen()) {
            if (!(project.getSite() instanceof Site.Plan plan)) continue;
            var fittings = getFittings(plan);
            if (fittings == null || !fittings.compare(level, eye)) continue;
            if (fittings.isFresh()) Announcer.skip();
            plan.setFittings(new Site.Fittings(fittings.getRight(), fittings.getTally()));
            Session.changed();
        }
    }

    /** Null if it is not in this world, or not read yet. */
    public static Fittings getFittings(Site.Plan plan) {
        Known known = known(plan);
        return known == null || known.blueprint == null ? null : known.blueprint.getFittings();
    }

    /** What should be written on a sign. Null if that is not planned. */
    public static List<String> getText(BlockPos pos, SignTextSlot side) {
        for (Known it : PLANS.values()) {
            var text = it.blueprint == null ? null : it.blueprint.getFittings().getText(level, pos, side);
            if (text != null) return text;
        }
        return null;
    }

    /** The painting that is missing at this place on a wall, or null. */
    static Painting findPainting(BlockPos pos, Direction facing) {
        for (Known it : PLANS.values()) {
            var painting = it.blueprint == null ? null : it.blueprint.getFittings().findPainting(level, pos, facing);
            if (painting != null) return painting;
        }
        return null;
    }

    /** Null if it is not in this world, or not read yet. */
    public static Schematic getSchematic(Site.Plan plan) {
        Known known = known(plan);
        return known == null ? null : known.schematic;
    }

    /** See {@link Blueprint#getLayers}. */
    public static Layers getLayers(Site.Plan plan) {
        Known known = known(plan);
        return known == null || known.blueprint == null ? Layers.PLAIN : known.blueprint.getLayers();
    }

    /** The lowest height in the world where something is missing, {@link Layers#ALL} if nothing is. Where nobody was yet, nothing is built. */
    public static int getLayer(Site.Plan plan) {
        Known known = known(plan);
        if (known == null || known.blueprint == null) return Layers.ALL;
        int lowest = Layers.ALL;
        var unwanted = unwanted(plan);
        for (long section : known.blueprint.getSections()) {
            Integer open = plan.getOpen(section);
            lowest = Math.min(lowest, open == null ? known.blueprint.getLowest(section, unwanted) : open);
        }
        return lowest;
    }

    /** What belongs to the layer of {@link #getLayer}. Null if no block is missing, or if that is not known. */
    public static Phase getPhase(Site.Plan plan) {
        int layer = getLayer(plan);
        if (layer == Layers.ALL) return null;
        if (plan == phaseOf && layer == phaseLayer) return phase;
        var blueprint = known(plan).blueprint;
        var needed = new HashMap<String, Integer>();
        var tally = new Tally();
        for (long section : blueprint.getSections()) {
            if (!blueprint.reaches(section, layer)) continue;
            LevelChunk chunk = chunk(section);
            boolean loaded = chunk != null && !chunk.isEmpty();
            // Far away, only what was seen the last time is known.
            Integer open = plan.getOpen(section);
            if (!loaded && open != null && open > layer) continue;
            blueprint.count(section, layer, loaded ? blocks(chunk, section) : null, needed, tally);
        }
        int bottom = plan.getDrawing() == null ? blueprint.getLowest() : plan.getDrawing().placement().box().minY();
        phase = new Phase(layer - bottom + 1, needed, tally);
        phaseOf = plan;
        phaseLayer = layer;
        return phase;
    }

    /** Where an item is still missing, in all chunks that are loaded. Only quick if there are not many left. */
    public static List<BlockPos> findOpen(Site.Plan plan, String item) {
        Known known = known(plan);
        if (level == null || known == null || known.blueprint == null) return List.of();
        var open = new ArrayList<BlockPos>();
        for (long section : known.blueprint.getSections()) {
            int needed = known.blueprint.getNeeded(section, item);
            var seen = plan.getSections().get(section);
            if (needed == 0 || seen != null && seen.get(item).built() - seen.get(item).wrong() >= needed) continue;
            LevelChunk chunk = chunk(section);
            if (chunk != null && !chunk.isEmpty()) open.addAll(known.blueprint.findOpen(section, blocks(chunk, section), item));
        }
        open.addAll(known.blueprint.getFittings().findOpen(item));
        return open;
    }

    /** What the player has excluded from it. */
    public static Set<String> unwanted(Site.Plan plan) {
        for (Project project : Session.getNotebook().getProjects()) if (project.getSite() == plan) return project.getUnwanted();
        return Set.of();
    }

    /** Takes something out of the schematic of a project, or brings it back. */
    public static void exclude(Project project, Material material, boolean excluded) {
        if (excluded) project.exclude(material);
        else project.include(material);
        finish();
    }

    /** Null if the site is in another world, or not known. */
    private static BlockBox boundsOf(Site site) {
        return switch (site) {
            case null -> null;
            case Site.Corners corners -> corners.getPlace().equals(place) ? corners.getBox() : null;
            case Site.Plan plan when !plan.getPlace().equals(place) -> null;
            case Site.Plan plan when plan.getDrawing() != null -> plan.getDrawing().placement().box();
            case Site.Plan plan -> {
                Known known = known(plan);
                yield known == null || known.blueprint == null ? null : known.blueprint.getBounds();
            }
        };
    }

    /** Whether it is at most that many blocks to the site of a project. */
    public static boolean isNear(Project project, Vec3 from, double reach) {
        BlockBox box = boundsOf(project.getSite());
        return box != null && new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1).distanceToSqr(from) <= reach * reach;
    }

    /** Whether its schematic will be there soon. */
    public static boolean isReading(Site.Plan plan) {
        Known known = known(plan);
        return known != null && known.reading != null;
    }

    /** Compares all of it again. */
    public static void look(Site.Plan plan) { DIRTY.addAll(sectionsOf(plan)); }

    private static CompletableFuture<Read> read(Site.Drawing drawing, boolean complete) {
        return SchematicFiles.read(drawing.file()).thenApplyAsync(schematic -> {
            var blueprint = Blueprint.of(schematic, drawing.placement(), complete);
            if (blueprint == null) throw new IllegalStateException(drawing.file() + " has another size now");
            return new Read(blueprint, schematic);
        }, Util.backgroundExecutor());
    }

    /** Looks for what the player has done in Litematica, and reads the files of what was placed with this mod. */
    private static void findPlans() {
        var used = new HashMap<UUID, Site.Plan>();
        for (Project project : Session.getNotebook().getOpen()) if (project.getSite() instanceof Site.Plan plan && plan.getPlace().equals(place)) used.put(plan.getId(), plan);
        if (used.isEmpty()) {
            PLANS.clear();
            return;
        }
        var placements = Schematics.getPlacements().stream().collect(Collectors.toMap(Schematics.Placement::id, it -> it, (a, b) -> a));
        // In another world, or removed. What was seen last stays.
        PLANS.keySet().removeIf(it -> !used.containsKey(it) || used.get(it).getDrawing() == null && !placements.containsKey(it));
        used.forEach((id, own) -> {
            if (own.getDrawing() != null) {
                Known known = PLANS.computeIfAbsent(id, it -> new Known());
                boolean same = own.getDrawing().equals(known.state);
                if (same && known.complete == Config.FITTINGS.get() && known.invisible == Config.INVISIBLE.get()) return;
                known.moved |= !same && known.state != null;
                known.state = own.getDrawing();
                known.complete = Config.FITTINGS.get();
                known.invisible = Config.INVISIBLE.get();
                known.reading = read(own.getDrawing(), known.complete);
                return;
            }
            var placement = placements.get(id);
            if (placement == null) return;
            for (Project project : Session.getNotebook().getOpen()) {
                if (!(project.getSite() instanceof Site.Plan plan) || known(plan) != PLANS.get(id) || plan.getName().equals(placement.name())) continue;
                plan.setName(placement.name());
                Session.changed();
            }
            Known known = PLANS.computeIfAbsent(id, it -> new Known());
            boolean same = Objects.equals(known.state, placement.state());
            if (same && known.invisible == Config.INVISIBLE.get()) return;
            known.moved |= !same && known.state != null;
            known.state = placement.state();
            known.invisible = Config.INVISIBLE.get();
            var reading = Schematics.read(id);
            known.reading = reading == null ? null : reading.thenApply(it -> new Read(it, null));
        });
    }

    private static void finishReading() {
        PLANS.forEach((id, known) -> {
            if (known.reading == null || !known.reading.isDone()) return;
            var read = known.reading;
            known.reading = null;
            if (read.isCompletedExceptionally()) {
                Buildbook.LOGGER.error("The schematic could not be read", read.exceptionNow());
                return;
            }
            boolean moved = known.moved;
            known.moved = false;
            known.blueprint = read.join().blueprint;
            known.schematic = read.join().schematic;
            phaseOf = null;
            for (Project project : Session.getNotebook().getOpen()) {
                if (!(project.getSite() instanceof Site.Plan plan) || known(plan) != known) continue;
                if (moved) plan.clear();
                else plan.retain(known.blueprint.getSections());
                project.plan(known.blueprint.getNeeded());
                if (known.schematic == null) continue;
                known.blueprint.getFittings().restore(plan.getFittings().right());
                if (!known.complete) plan.setFittings(Site.Fittings.NONE);
            }
            DIRTY.addAll(known.blueprint.getSections());
            Announcer.skip();
            Session.changed();
        });
    }

    private static LevelChunk chunk(long section) {
        return level.getChunkSource().getChunk(SectionPos.x(section), SectionPos.z(section), ChunkStatus.FULL, false);
    }

    private static Blueprint.Blocks blocks(LevelChunk chunk, long section) {
        int index = level.getSectionIndexFromSectionY(SectionPos.y(section));
        if (index < 0 || index >= chunk.getSections().length) return (x, y, z) -> Blocks.AIR.defaultBlockState();
        LevelChunkSection blocks = chunk.getSection(index);
        return blocks.hasOnlyAir() ? (x, y, z) -> Blocks.AIR.defaultBlockState() : blocks::getBlockState;
    }

    private static void scan(long section) {
        LevelChunk chunk = chunk(section);
        // It comes back when the chunk is loaded.
        if (chunk == null || chunk.isEmpty()) return;
        var blocks = blocks(chunk, section);
        boolean changed = false;
        for (Project project : Session.getNotebook().getOpen()) {
            if (!touches(project.getSite(), section)) continue;
            switch (project.getSite()) {
                case Site.Corners corners -> changed |= scan(corners, section, blocks);
                case Site.Plan plan -> {
                    if (plan == phaseOf) phaseOf = null;
                    Preview.compare(plan, section, blocks, project.getUnwanted());
                    var found = PLANS.get(plan.getId()).blueprint.compare(section, blocks, project.getUnwanted());
                    var before = plan.getSections().get(section);
                    if (found.tally().equals(before) && Integer.valueOf(found.open()).equals(plan.getOpen(section))) continue;
                    // What was there before the player came is not worth a message.
                    if (before == null) Announcer.skip();
                    plan.put(section, found.tally(), found.open());
                    changed = true;
                }
            }
        }
        if (changed) Session.changed();
    }

    private static boolean scan(Site.Corners site, long section, Blueprint.Blocks blocks) {
        Contents[] now = contents(site.getBox(), section, blocks);
        Section known = site.getSection(section);
        if (known == null) {
            site.put(section, new Section(now));
            return true;
        }
        if (!known.update(now, Aging::isSame)) return false;
        site.updated();
        return true;
    }

    private static Contents[] contents(BlockBox box, long section, Blueprint.Blocks blocks) {
        var now = new Contents[Section.SIZE];
        Arrays.fill(now, Contents.NOTHING);
        int left = SectionPos.x(section) << 4;
        int bottom = SectionPos.y(section) << 4;
        int front = SectionPos.z(section) << 4;
        BlockState last = null;
        Contents contents = Contents.NOTHING;
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            if (!box.contains(left + x, bottom + y, front + z)) continue;
            BlockState state = blocks.get(x, y, z);
            if (state != last) {
                last = state;
                contents = BlockItems.of(state);
            }
            now[Blueprint.index(x, y, z)] = contents;
        }
        return now;
    }

    /** Everything between two corners in this world. What stands there now does not count. */
    public static void choose(Project project, BlockBox box) {
        var site = new Site.Corners(place, box);
        project.setSite(site);
        for (long section : sectionsOf(box)) scan(section);
        finish();
    }

    /**
     * Moves the corners of a site. What was built inside of both stays built, and what stands in the new part does not count.
     * True if there is something in the new part that could count too.
     */
    public static boolean resize(Project project, BlockBox box) {
        var old = (Site.Corners) project.getSite();
        int before = countBefore(project);
        var site = new Site.Corners(place, box);
        for (long section : sectionsOf(box)) {
            Section known = old.getSection(section);
            LevelChunk chunk = chunk(section);
            if (known == null) continue;
            if (chunk != null && !chunk.isEmpty()) {
                site.put(section, known.resized(contents(box, section, blocks(chunk, section)), it -> contains(box, section, it), it -> contains(old.getBox(), section, it)));
            } else if (isSame(old.getBox(), box, section)) site.put(section, known);
        }
        project.setSite(site);
        for (long section : sectionsOf(box)) scan(section);
        finish();
        return countBefore(project) > before;
    }

    /** Whether both contain the same blocks of a section. */
    private static boolean isSame(BlockBox a, BlockBox b, long section) {
        for (int i = 0; i < Section.SIZE; i++) if (contains(a, section, i) != contains(b, section, i)) return false;
        return true;
    }

    /** @param block see {@link Blueprint#index} */
    private static boolean contains(BlockBox box, long section, int block) {
        return box.contains((SectionPos.x(section) << 4) + (block & 15), (SectionPos.y(section) << 4) + (block >> 8), (SectionPos.z(section) << 4) + (block >> 4 & 15));
    }

    /** What stood at the site before and is needed for the project. */
    public static int countBefore(Project project) {
        if (!(project.getSite() instanceof Site.Corners site)) return 0;
        var items = itemsOf(project);
        return site.getSections().values().stream().mapToInt(it -> it.countBefore(items)).sum();
    }

    /** It counts after all. */
    public static void includeBefore(Project project) {
        if (!(project.getSite() instanceof Site.Corners site)) return;
        var items = itemsOf(project);
        site.getSections().forEach((key, section) -> {
            section.include(items);
            scan(key);
        });
        finish();
    }

    private static Set<String> itemsOf(Project project) {
        return project.getMaterials().stream().map(Material::getItem).collect(Collectors.toSet());
    }

    /** The schematic decides about materials and amounts as soon as it is read. */
    public static void choose(Project project, Schematics.Placement placement) {
        project.setSite(new Site.Plan(place, placement.id(), placement.name(), null));
        PLANS.remove(placement.id());
        findPlans();
        finish();
    }

    /** Like above, but from a file. */
    public static void choose(Project project, Site.Drawing drawing) {
        project.setSite(new Site.Plan(place, UUID.randomUUID(), SchematicFiles.nameOf(drawing.file()), drawing));
        findPlans();
        finish();
    }

    /** Files were renamed or moved, so all projects have to look for them somewhere else. */
    public static void follow(UnaryOperator<String> paths) {
        if (Session.getNotebook() == null) return;
        for (Project project : Session.getNotebook().getProjects()) {
            if (!(project.getSite() instanceof Site.Plan plan) || plan.getDrawing() == null) continue;
            var before = plan.getDrawing();
            String file = paths.apply(before.file());
            if (file.equals(before.file())) continue;
            plan.setDrawing(new Site.Drawing(file, before.placement()));
            plan.setName(SchematicFiles.nameOf(file));
            Known known = known(plan);
            // Still the same blocks, unless the file was not found in the middle of it.
            if (known != null && known.reading == null && before.equals(known.state)) known.state = plan.getDrawing();
            Session.changed();
        }
    }

    /** How many projects of this server use a file. */
    public static int countUses(String file) {
        return (int) Session.getShown().getProjects().stream().filter(it -> it.getSite() instanceof Site.Plan plan && plan.getDrawing() != null && plan.getDrawing().file().equals(file)).count();
    }

    public static void clear(Project project) {
        project.setSite(null);
        finish();
    }

    /** Nobody looked at the site while the project was in the archive. */
    public static void comeBack(Project project) {
        findPlans();
        DIRTY.addAll(sectionsOf(project.getSite()));
        finish();
    }

    private static void finish() {
        Announcer.skip();
        Session.changed();
    }
}
