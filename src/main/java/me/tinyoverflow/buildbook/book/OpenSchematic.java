package me.tinyoverflow.buildbook.book;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import me.tinyoverflow.buildbook.ItemIds;
import me.tinyoverflow.buildbook.Numbers;
import me.tinyoverflow.buildbook.preview.SchematicModel;
import me.tinyoverflow.buildbook.schematic.Schematic;
import me.tinyoverflow.buildbook.schematic.SchematicInfo;
import me.tinyoverflow.buildbook.settings.Config;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/** A schematic the player looks at, or that is still read. */
public final class OpenSchematic {
    /** Exactly from a corner. */
    private static final double TURN = 45;
    /** A little from the side, otherwise it would look flat. */
    private static final double TURN_FRONT = 30;

    public record Material(String item, int count) {
        public ItemStack getIcon() { return ItemIds.icon(item); }
        public Component getName() { return ItemIds.name(item); }
        public String getShort() { return Numbers.compact(count); }
        public String getAmount() { return Numbers.format(count); }
    }

    private record Read(Schematic schematic, SchematicInfo info, List<Material> materials) {}

    private final CompletableFuture<Read> reading;
    private SchematicModel model;

    OpenSchematic(CompletableFuture<Schematic> reading) {
        this.reading = reading.thenApplyAsync(it -> {
            var info = SchematicInfo.of(it);
            return new Read(it, info, info.materials().stream().map(material -> new Material(material.item(), material.count())).toList());
        }, Util.backgroundExecutor());
    }

    boolean isBroken() { return reading.isCompletedExceptionally(); }

    private Read get() { return reading.isDone() && !isBroken() ? reading.join() : null; }

    /** Null while it is read, and if it cannot be read. The same for the others. */
    SchematicInfo getInfo() { return get() == null ? null : get().info; }
    Schematic getSchematic() { return get() == null ? null : get().schematic; }
    List<Material> getMaterials() { return get() == null ? List.of() : get().materials; }

    /** Also null if it is too large, or if the player does not want it. */
    SchematicModel getModel() {
        var now = Config.MODEL.get() ? get() : null;
        if (model == null && now != null && SchematicModel.fits(now.schematic)) model = SchematicModel.of(now.schematic);
        return model;
    }

    /** From where the model is seen first, in degrees. */
    double getTurn() {
        var now = Config.MODEL_FRONT.get() ? get() : null;
        return now == null || now.info.front() == null ? TURN : now.info.front().toYRot() + TURN_FRONT;
    }

    /** Why there is no model. */
    Component getText() {
        if (isBroken()) return Component.translatable("buildbook.schematics.unreadable");
        var now = get();
        if (now == null) return Component.translatable("buildbook.schematics.reading");
        return SchematicModel.fits(now.schematic) ? Component.empty() : Component.translatable("buildbook.schematics.large");
    }

    /** Frees the memory of the graphics card. The model is made again as soon as it is needed. */
    void close() {
        if (model != null) model.close();
        model = null;
    }
}
