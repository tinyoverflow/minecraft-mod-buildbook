package me.tinyoverflow.buildbook.gametest.film;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.Skins;
import me.tinyoverflow.buildbook.gametest.film.mixin.MouseHandlerInvoker;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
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
    private static PrintWriter sounds;
    /** How dark the picture is, for the change to another scene. */
    private static double dark;

    /** Where the player looks, moved like with a hand on a mouse. */
    private static Supplier<Vec3> gaze;
    private static Entity eye;
    private static double yaw, pitch, yawSpeed, pitchSpeed, softYaw, softPitch, quickness;
    /** Where the free camera flies to, and how fast it is right now. */
    private static Vec3 flight;
    private static Vec3 flightSpeed = Vec3.ZERO;
    private static double pace;

    private final ClientGameTestContext context;
    private final Random random = new Random(4);
    private Vec3 goal;
    private final Set<Function<Options, KeyMapping>> held = new HashSet<>();

    public Film(ClientGameTestContext context) {
        this.context = context;
    }

    private static long now() {
        if (Thread.currentThread() != renderThread) return System.nanoTime();
        return running ? start + frame * 1_000_000_000L / RATE : System.nanoTime() + offset;
    }

    public static boolean isRunning() { return running; }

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
                sounds = new PrintWriter(Files.newBufferedWriter(Path.of(file + ".tsv")), true);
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
                sounds.close();
                output.close();
                if (encoder.waitFor() != 0) throw new AssertionError("ffmpeg failed");
            } catch (IOException | InterruptedException e) {
                throw new AssertionError(e);
            }
        });
    }

    /** Ends the recording after an error, so that the game can close. */
    public static void abort() {
        running = false;
        if (encoder != null) encoder.destroyForcibly();
    }

    /** Nobody sees what happens in between. */
    public void cut(Runnable change) {
        move(.4, at -> dark = at);
        stay();
        context.runOnClient(client -> {
            offset = now() - System.nanoTime();
            running = false;
            caption = null;
            gaze = null;
            eye = null;
        });
        change.run();
        context.runOnClient(client -> {
            start = now() - frame * 1_000_000_000L / RATE;
            running = true;
        });
    }

    /** After a cut, when the player already moves again. */
    public void fadeIn() {
        move(.5, at -> dark = 1 - at);
    }

    public void fadeOut(double seconds) {
        move(seconds, at -> dark = at);
    }

    public void type(String text) {
        for (char letter : text.toCharArray()) {
            context.getInput().typeChar(letter);
            // Nobody types like a machine.
            ticks(letter == ' ' ? 3 : 1 + random.nextInt(3));
        }
    }

    public void hold(double seconds) {
        ticks((int) Math.round(seconds * 20));
    }

    private void ticks(int count) {
        for (int i = 0; i < count; i++) tick();
    }

    private void tick() {
        steer();
        context.waitTick();
    }

    public void until(Predicate<Minecraft> done, int ticks) {
        for (int i = 0; !context.<Boolean, RuntimeException>computeOnClient(done::test); i++) {
            if (i >= ticks) throw new AssertionError("This did not happen in the film");
            tick();
        }
    }

    // Walking

    /** Starts to walk there, while the player can look somewhere else and work. */
    public void walk(double x, double z) {
        goal = new Vec3(x, 0, z);
    }

    public void arrive() {
        for (int i = 0; goal != null; i++) {
            if (i >= 200) throw new AssertionError("The player does not get to " + goal);
            tick();
        }
    }

    public void stay() {
        goal = null;
        for (var key : Set.copyOf(held)) hold(key, false);
    }

    /** Holds the keys that lead to the goal, whatever the direction of the view is. */
    private void steer() {
        if (goal == null) return;
        double[] way = context.computeOnClient(client -> {
            var player = client.player;
            // It slides a bit after the keys are released.
            double x = goal.x - player.getX() - 1.2 * player.getDeltaMovement().x;
            double z = goal.z - player.getZ() - 1.2 * player.getDeltaMovement().z;
            double turn = Math.toRadians(player.getYRot());
            return new double[] {-x * Math.sin(turn) + z * Math.cos(turn), x * Math.cos(turn) + z * Math.sin(turn)};
        });
        double length = Math.hypot(way[0], way[1]);
        if (length < .2) {
            stay();
            return;
        }
        double forward = way[0] / length, left = way[1] / length;
        hold(FORWARD, forward > .39);
        hold(BACK, forward < -.39);
        hold(LEFT, left > .39);
        hold(RIGHT, left < -.39);
    }

    private static final Function<Options, KeyMapping> FORWARD = options -> options.keyUp, BACK = options -> options.keyDown,
        LEFT = options -> options.keyLeft, RIGHT = options -> options.keyRight;

    private void hold(Function<Options, KeyMapping> key, boolean down) {
        if (down && held.add(key)) context.getInput().holdKey(key);
        else if (!down && held.remove(key)) context.getInput().releaseKey(key);
    }

    // Looking

    /** Starts to look there, and stays there while the player walks. */
    public void look(Vec3 at) {
        context.runOnClient(client -> {
            gaze = () -> at;
            adopt(client);
            double[] to = angles(client);
            double way = Math.hypot(to[0] - yaw, to[1] - pitch);
            quickness = Math.clamp(11 - way / 12, 4.2, 10);
        });
    }

    /** Until the view rests at its target. */
    public void aim(Vec3 at) {
        look(at);
        tick();
        until(client -> {
            double[] to = angles(client);
            return Math.hypot(to[0] - yaw, to[1] - pitch) < .8 && Math.hypot(yawSpeed, pitchSpeed) < 6;
        }, 100);
    }

    /** The free camera starts to fly there. */
    public void fly(Vec3 to, double pace) {
        context.runOnClient(client -> {
            flight = to;
            Film.pace = pace;
        });
    }

    public void land() {
        context.runOnClient(client -> {
            flight = null;
            flightSpeed = Vec3.ZERO;
        });
    }

    private static void adopt(Minecraft client) {
        var entity = client.getCameraEntity();
        if (entity == eye) return;
        eye = entity;
        double[] shake = shake();
        yaw = softYaw = entity.getYRot() - shake[0];
        pitch = softPitch = entity.getXRot() - shake[1];
        yawSpeed = pitchSpeed = 0;
    }

    private static double[] angles(Minecraft client) {
        Vec3 way = gaze.get().subtract(client.gameRenderer.mainCamera().position());
        double to = Math.toDegrees(Math.atan2(-way.x, way.z));
        return new double[] {yaw + Mth.wrapDegrees(to - yaw), -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()))};
    }

    /** No hand is completely still. */
    private static double[] shake() {
        double t = frame / (double) RATE;
        return new double[] {
            .22 * Math.sin(1.13 * t) + .13 * Math.sin(2.71 * t + 1) + .04 * Math.sin(7.3 * t + 2),
            .15 * Math.sin(.93 * t + 4) + .09 * Math.sin(2.23 * t + 3) + .03 * Math.sin(6.1 * t)};
    }

    /** One picture further. The view starts quickly, slows down early and goes a tiny bit too far, like a hand does. */
    private static void turn() {
        var client = Minecraft.getInstance();
        if (gaze == null || client.gui.screen() != null || client.player == null) return;
        adopt(client);
        double dt = 1.0 / RATE;
        if (flight != null && eye != client.player) {
            Vec3 pull = flight.subtract(eye.position()).scale(pace * pace).subtract(flightSpeed.scale(2 * pace));
            // Speeds up gently, as if a key was pressed
            if (pull.length() > 14) pull = pull.normalize().scale(14);
            flightSpeed = flightSpeed.add(pull.scale(dt));
            eye.setPos(eye.position().add(flightSpeed.scale(dt)));
        }
        double[] to = angles(client);
        double soft = 1 - Math.exp(-dt / .07);
        softYaw += (to[0] - softYaw) * soft;
        softPitch += (to[1] - softPitch) * soft;
        yawSpeed += (quickness * quickness * (softYaw - yaw) - 2 * .82 * quickness * yawSpeed) * dt;
        pitchSpeed += (quickness * quickness * (softPitch - pitch) - 2 * .9 * quickness * pitchSpeed) * dt;
        yaw += yawSpeed * dt;
        pitch += pitchSpeed * dt;
        double[] shake = shake();
        eye.setYRot((float) (yaw + shake[0]));
        eye.setXRot((float) Math.clamp(pitch + shake[1], -90, 90));
        if (eye == client.player) {
            eye.yRotO = eye.getYRot();
            eye.xRotO = eye.getXRot();
        } else eye.setOldPosAndRot();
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
        until(client -> motion == null, 400);
    }

    /** In pixels of the window. The way is slightly bent, and long ways take longer. */
    public void point(double x, double y) {
        double[] from = context.computeOnClient(client -> new double[] {client.mouseHandler.xpos(), client.mouseHandler.ypos(), client.getWindow().getGuiScale()});
        double wayX = x - from[0], wayY = y - from[1];
        double length = Math.hypot(wayX, wayY) / from[2];
        double bend = (random.nextBoolean() ? 1 : -1) * (.05 + .07 * random.nextDouble());
        double tooFar = length > 60 ? 1 + (2 + 3 * random.nextDouble()) / length : 1;
        double seconds = (.2 + .1 * Math.log(1 + length / 10) / Math.log(2)) * (.9 + .25 * random.nextDouble());
        move(seconds, at -> {
            // Most of the way is quick, the rest is for the exact place.
            double t = 1 - Math.pow(1 - at, 1.7);
            double along = t < .8 ? tooFar * ease(t / .8) : tooFar + (1 - tooFar) * ease((t - .8) / .2);
            double side = bend * Math.sin(Math.PI * Math.min(1, along));
            moveMouse(from[0] + wayX * along - wayY * side, from[1] + wayY * along + wayX * side);
        });
    }

    private static double ease(double t) { return t * t * t * (t * (6 * t - 15) + 10); }

    private static void moveMouse(double x, double y) {
        var client = Minecraft.getInstance();
        ((MouseHandlerInvoker) client.mouseHandler).film$onMove(client.getWindow().handle(), x, y, x - client.mouseHandler.xpos(), y - client.mouseHandler.ypos());
    }

    public void click() {
        ticks(2 + random.nextInt(3));
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ticks(3 + random.nextInt(3));
    }

    // What the game calls

    /** Writes down what sounds when, because the game plays it at the wrong speed. */
    public static void hear(SoundInstance sound) {
        if (!running || Thread.currentThread() != renderThread || sound.getSource() == SoundSource.MUSIC || sound.isLooping()) return;
        var client = Minecraft.getInstance();
        if (sound.getOrResolve(client.getSoundManager()) == null) return;
        double volume = Math.clamp(sound.getVolume(), 0, 1);
        double side = 0;
        if (!sound.isRelative() && sound.getAttenuation() == SoundInstance.Attenuation.LINEAR) {
            var ear = client.gameRenderer.mainCamera();
            Vec3 way = new Vec3(sound.getX(), sound.getY(), sound.getZ()).subtract(ear.position());
            volume *= Math.max(0, 1 - way.length() / sound.getSound().getAttenuationDistance(sound.getVolume()));
            double yaw = Math.toRadians(ear.yRot());
            if (way.length() > .5) side = way.normalize().dot(new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw)));
        }
        if (volume > 0) sounds.println(String.join("\t", "" + frame / (double) RATE, sound.getSound().getPath().toString(), "" + volume, "" + Math.clamp(sound.getPitch(), .5, 2), "" + side));
    }

    /** Before each picture. */
    public static void before() {
        if (!running) return;
        frame++;
        turn();
        var current = motion;
        if (current == null) return;
        double at = Math.clamp((now() - current.from) / (double) current.length, 0, 1);
        current.step.accept(at);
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
        if (client.gui.screen() != null) drawMouse(g, client);
        if (dark > 0) g.fill(0, 0, g.guiWidth(), g.guiHeight(), (int) Math.round(dark * 255) << 24);
    }

    private static void drawMouse(GuiGraphicsExtractor g, Minecraft client) {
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
