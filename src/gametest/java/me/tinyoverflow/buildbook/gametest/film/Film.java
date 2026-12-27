package me.tinyoverflow.buildbook.gametest.film;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import me.tinyoverflow.bookbinder.api.Skins;
import me.tinyoverflow.buildbook.gametest.film.mixin.MouseHandlerInvoker;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;

/**
 * Records the game as a video. While it runs, the clock of the game only moves by one picture at a time,
 * so the video is smooth no matter how long a picture takes.
 */
public final class Film {
    private static final int RATE = Integer.getInteger("film.rate", 60);
    private static final String[] ARROW = {
        "X", "XX", "XoX", "XooX", "XoooX", "XooooX", "XoooooX", "XooooooX", "XoooooooX", "XooooXXXXX", "XooXooX", "XoX XooX", "XX  XooX", "X    XooX", "     XooX", "      XX"
    };

    /** Something that moves for some time. Gets the progress from 0 to 1. */
    private record Motion(long from, long length, Consumer<Double> step) {}

    private static Thread renderThread;
    private static boolean running;
    private static long frame;
    private static long start;
    private static long offset;
    private static Motion motion;
    private static String caption;
    private static String key;
    private static long captionSince;
    private static Process encoder;
    private static WritableByteChannel output;
    private static long startedAt;

    private final ClientGameTestContext context;

    public Film(ClientGameTestContext context) {
        this.context = context;
    }

    private static long now() {
        if (Thread.currentThread() != renderThread) return System.nanoTime();
        return running ? start + frame * 1_000_000_000L / RATE : System.nanoTime() + offset;
    }

    // What the test calls

    public void start(Path file) {
        context.runOnClient(client -> {
            if (renderThread == null) {
                renderThread = Thread.currentThread();
                Util.setTimeSource(Film::now);
            }
            client.options.framerateLimit().set(260);
            var target = client.gameRenderer.mainRenderTarget();
            try {
                encoder = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pixel_format", "rgba", "-video_size", target.width + "x" + target.height,
                    "-framerate", "" + RATE, "-i", "-", "-vf", "vflip,scale=out_color_matrix=bt709", "-c:v", "libx264", "-preset", "medium", "-crf", "16", "-pix_fmt", "yuv420p",
                    "-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709", "-movflags", "+faststart", file.toString())
                    .redirectError(ProcessBuilder.Redirect.INHERIT).redirectOutput(ProcessBuilder.Redirect.INHERIT).start();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            output = Channels.newChannel(encoder.getOutputStream());
            start = now();
            frame = 0;
            startedAt = System.nanoTime();
            running = true;
        });
    }

    public void stop() {
        context.runOnClient(client -> {
            offset = now() - System.nanoTime();
            running = false;
            caption = null;
            System.out.printf("FILM %d pictures, %.2f s each%n", frame, (System.nanoTime() - startedAt) / 1e9 / frame);
        });
        // The last pictures are still on their way from the graphics card.
        context.waitTicks(20);
        context.runOnClient(client -> {
            try {
                output.close();
                if (encoder.waitFor() != 0) throw new AssertionError("ffmpeg failed");
            } catch (IOException | InterruptedException e) {
                throw new AssertionError(e);
            }
        });
    }

    public void hold(double seconds) {
        context.waitTicks((int) Math.round(seconds * 20));
    }

    /** With a key in front of the text, or null. */
    public void say(String key, String text) {
        context.runOnClient(client -> {
            Film.key = key;
            caption = text;
            captionSince = now();
        });
    }

    private void move(double seconds, Consumer<Double> step) {
        context.runOnClient(client -> motion = new Motion(now(), (long) (seconds * 1e9), step));
        context.waitFor(client -> motion == null);
    }

    public void look(double yaw, double pitch, double seconds) {
        float[] from = context.computeOnClient(client -> new float[] {client.player.getYRot(), client.player.getXRot()});
        double turn = net.minecraft.util.Mth.wrapDegrees(yaw - from[0]);
        move(seconds, at -> {
            var player = Minecraft.getInstance().player;
            player.setYRot((float) (from[0] + turn * at));
            player.setXRot((float) (from[1] + (pitch - from[1]) * at));
            player.yRotO = player.getYRot();
            player.xRotO = player.getXRot();
        });
    }

    public void look(Vec3 to, double seconds) {
        Vec3 way = context.computeOnClient(client -> to.subtract(client.player.getEyePosition()));
        look(Math.toDegrees(Math.atan2(-way.x, way.z)), -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())), seconds);
    }

    /** In pixels of the window. */
    public void point(double x, double y, double seconds) {
        double[] from = context.computeOnClient(client -> new double[] {client.mouseHandler.xpos(), client.mouseHandler.ypos()});
        move(seconds, at -> {
            var client = Minecraft.getInstance();
            double nextX = from[0] + (x - from[0]) * at;
            double nextY = from[1] + (y - from[1]) * at;
            ((MouseHandlerInvoker) client.mouseHandler).film$onMove(client.getWindow().handle(), nextX, nextY, nextX - client.mouseHandler.xpos(), nextY - client.mouseHandler.ypos());
        });
    }

    public void click() {
        hold(.15);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        hold(.2);
    }

    // What the game calls

    /** Before each picture. */
    public static void before() {
        if (!running) return;
        frame++;
        var current = motion;
        if (current == null) return;
        double at = Math.clamp((now() - current.from) / (double) current.length, 0, 1);
        current.step.accept(at * at * at * (at * (6 * at - 15) + 10));
        if (at >= 1) motion = null;
    }

    /** After each picture. */
    public static void after() {
        if (!running) return;
        GpuTexture texture = Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTexture();
        long size = (long) texture.getWidth(0) * texture.getHeight(0) * texture.getFormat().blockSize();
        GpuBuffer buffer = RenderSystem.getDevice().createBuffer(() -> "Film", 9, size);
        RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(texture, buffer, 0L, () -> {
            try (GpuBufferSlice.MappedView read = buffer.map(true, false)) {
                var data = read.data();
                while (data.hasRemaining()) output.write(data);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            buffer.close();
        }, 0);
    }

    /** Above everything else: what is explained, and the mouse, which is not part of the picture otherwise. */
    public static void draw(GuiGraphicsExtractor g) {
        if (!running) return;
        var client = Minecraft.getInstance();
        g.nextStratum();
        if (caption != null) drawCaption(g, client);
        if (client.gui.screen() == null) return;
        double scale = client.getWindow().getGuiScale();
        g.pose().pushMatrix();
        g.pose().translate((float) (client.mouseHandler.xpos() / scale), (float) (client.mouseHandler.ypos() / scale));
        g.pose().scale((float) (Math.max(1, Math.round(scale / 2)) / scale));
        for (int y = 0; y < ARROW.length; y++) for (int x = 0; x < ARROW[y].length(); x++) {
            char pixel = ARROW[y].charAt(x);
            if (pixel != ' ') g.fill(x, y, x + 1, y + 1, pixel == 'X' ? 0xff000000 : 0xffffffff);
        }
        g.pose().popMatrix();
    }

    private static void drawCaption(GuiGraphicsExtractor g, Minecraft client) {
        var skin = Skins.active();
        var colors = skin.getPage();
        var font = client.font;
        int cap = key == null ? 0 : font.width(key) + 8;
        int width = font.width(caption) + 20 + (cap == 0 ? 0 : cap + 6);
        double in = Math.clamp((now() - captionSince) / 3e8, 0, 1);
        int x = (g.guiWidth() - width) / 2;
        double scale = client.getWindow().getGuiScale();
        g.pose().pushMatrix();
        g.pose().translate(0, (float) (Math.round((1 - 32 * Math.pow(1 - in, 3)) * scale) / scale));
        skin.note(g, x, 0, width, 18, 1);
        int text = x + 10;
        if (key != null) {
            g.fill(text, 2, text + cap, 16, 0xff5a4a3a);
            g.fill(text + 1, 3, text + cap - 1, 13, 0xfffbf4e2);
            g.text(font, key, text + 4, 4, 0xff3f3023, false);
            text += cap + 6;
        }
        g.text(font, caption, text, 5, colors.heading(), colors.shadow());
        g.pose().popMatrix();
    }
}
