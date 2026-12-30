package me.tinyoverflow.buildbook.preview;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;

/**
 * Where a schematic is drawn on the screen, and from which side it is seen.
 *
 * @param lit whether some parts are darker than others
 * @param night 0 is noon, 1 is midnight
 * @param moving whether fire and water move
 * @param right how far its middle is next to the one of the area, in pixels
 * @param down the same, to the bottom
 */
record SchematicPicture(SchematicModel model, boolean lit, double night, boolean moving, double turn, double tilt, float scale, float right, float down, int x0, int y0, int x1, int y1, ScreenRectangle scissorArea, ScreenRectangle bounds)
    implements PictureInPictureRenderState {
    static SchematicPicture of(SchematicModel model, boolean lit, double night, boolean moving, double turn, double tilt, float scale, float right, float down, int x0, int y0, int x1, int y1, ScreenRectangle scissor) {
        return new SchematicPicture(model, lit, night, moving, turn, tilt, scale, right, down, x0, y0, x1, y1, scissor, PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissor));
    }
}
