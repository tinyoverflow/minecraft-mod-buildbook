package me.tinyoverflow.buildbook.preview;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.schematic.Layers;
import me.tinyoverflow.buildbook.schematic.Schematic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Util;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3d;
import org.joml.Vector4f;

/** A whole schematic as a small model, for example on a page of the book. Only for the render thread. */
public final class SchematicModel implements AutoCloseable {
    /** Parts of 16 x 16 x 16 blocks. More would take too much memory of the graphics card for a picture that small. */
    private static final int MOST = 4096;
    /** So many milliseconds it waits for the light. */
    private static final long PATIENCE = 250;

    private final Schematic schematic;
    private final GhostMeshes meshes;
    private final CompletableFuture<SchematicLight> light;
    private final long since = Util.getMillis();
    private GhostBlocks blocks;

    private SchematicModel(Schematic schematic) {
        var client = Minecraft.getInstance();
        this.schematic = schematic;
        meshes = new GhostMeshes(schematic, client.level);
        light = CompletableFuture.supplyAsync(() -> SchematicLight.of(schematic), Util.backgroundExecutor()).exceptionally(it -> {
            Buildbook.LOGGER.error("The light of the schematic is not known", it);
            return null;
        });
        blocks = blocks(null);
    }

    private GhostBlocks blocks(SchematicLight light) {
        var client = Minecraft.getInstance();
        return new GhostBlocks(schematic, new BlockBox(0, 0, 0, schematic.getWidth() - 1, schematic.getHeight() - 1, schematic.getDepth() - 1), Map.of(), Map.of(), Layers.PLAIN, Layers.ALL, new byte[schematic.getFittings().size()], client.level,
            client.player == null ? BlockPos.ZERO : client.player.blockPosition(), light);
    }

    /** Whether it is small enough. */
    public static boolean fits(Schematic schematic) { return schematic.getSections().size() <= MOST; }

    /** Null outside of a world, because the color of the grass comes from there. */
    public static SchematicModel of(Schematic schematic) { return Minecraft.getInstance().level == null ? null : new SchematicModel(schematic); }

    public Schematic getSchematic() { return schematic; }
    /** Whether all of it can be seen. */
    public boolean isReady() { return light.isDone() && meshes.isReady(); }

    /** Whether there is something like fire or water, which looks different all the time. */
    boolean isMoving() { return meshes.isMoving(); }

    /** From the middle to the corners, seen from above. */
    public double getRadius() { return Math.hypot(schematic.getWidth(), schematic.getDepth()) / 2; }

    /** Pixels for each block with which it fits into an area, no matter how it is turned. */
    public double fit(double width, double height, double tilt) {
        double sin = Math.abs(Math.sin(Math.toRadians(tilt)));
        double cos = Math.abs(Math.cos(Math.toRadians(tilt)));
        return Math.min(width / 2 / getRadius(), height / 2 / (schematic.getHeight() / 2.0 * cos + getRadius() * sin));
    }

    /**
     * With its middle in the middle of the area.
     *
     * @param turn from which side it is seen, in degrees
     * @param tilt from how far above it is seen, in degrees
     * @param size pixels for each block
     * @param lit whether some parts are darker than others
     * @param night 0 is noon, 1 is midnight, and between them is the evening
     * @param moving whether fire and water move
     */
    public void draw(GuiGraphicsExtractor g, double x, double y, double width, double height, double turn, double tilt, double size, boolean lit, double night, boolean moving) {
        // The game only knows whole pixels here, and nothing about the position and the size of the book.
        var from = g.pose().transformPosition(new Vector2f((float) x, (float) y));
        var to = g.pose().transformPosition(new Vector2f((float) (x + width), (float) (y + height)));
        int x0 = (int) Math.floor(from.x);
        int y0 = (int) Math.floor(from.y);
        int x1 = (int) Math.ceil(to.x);
        int y1 = (int) Math.ceil(to.y);
        if (x1 <= x0 || y1 <= y0) return;
        g.guiRenderState.addPicturesInPictureState(SchematicPicture.of(this, lit, lit ? night : 0, moving, turn, tilt, (float) size * g.pose().m00(), (from.x + to.x - x0 - x1) / 2, (from.y + to.y - y0 - y1) / 2, x0, y0, x1, y1, g.scissorStack.peek()));
    }

    /** Makes the faces that are missing. Returns a number that changes as soon as it looks different. */
    int work(boolean lit) {
        // Most are so small that nobody has to see them without light first.
        if (lit && !light.isDone() && Util.getMillis() - since < PATIENCE) return meshes.getVersion();
        var wanted = lit && light.isDone() ? light.join() : null;
        if (wanted != blocks.light()) {
            blocks = blocks(wanted);
            meshes.renew();
        }
        // From the outside to the inside there is no nearest, so from the bottom to the top.
        meshes.work(blocks, SectionPos::y);
        return meshes.getVersion();
    }

    /**
     * @param light how each level of light looks
     * @param view for something with its middle at 0, 0, 0
     */
    void paint(GpuTextureView image, GpuTextureView depth, GpuTextureView light, Matrix4f view) {
        meshes.draw(image, depth, light, view, new Vector4f(1), new Vector3d(schematic.getWidth() / 2.0, schematic.getHeight() / 2.0, schematic.getDepth() / 2.0), section -> true);
    }

    @Override
    public void close() { meshes.close(); }
}
