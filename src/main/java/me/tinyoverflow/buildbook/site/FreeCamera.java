package me.tinyoverflow.buildbook.site;

import java.util.List;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** Flies while the player stays where they are. It is never part of the world, and it cannot go through blocks. */
final class FreeCamera extends Entity {
    private static final float SIZE = .3f;
    private static final double SPEED = .5;
    private static final double SPRINT = 1.2;
    /** How much of the difference is left after a tick. */
    private static final double INERTIA = .55;

    private final Vec3 start;
    private Vec3 velocity = Vec3.ZERO;

    FreeCamera(LocalPlayer player) {
        super(EntityTypes.MARKER, player.level());
        refreshDimensions();
        start = player.getEyePosition().subtract(0, SIZE / 2, 0);
        setPos(start);
        setYRot(player.getYRot());
        setXRot(player.getXRot());
        setOldPosAndRot();
        noPhysics = true;
    }

    void fly(Options options) {
        setOldPosAndRot();
        double forward = axis(options.keyUp.isDown(), options.keyDown.isDown());
        double left = axis(options.keyLeft.isDown(), options.keyRight.isDown());
        double up = axis(options.keyJump.isDown(), options.keyShift.isDown());
        double angle = Math.toRadians(getYRot());
        var wanted = new Vec3(left * Math.cos(angle) - forward * Math.sin(angle), up, left * Math.sin(angle) + forward * Math.cos(angle));
        if (wanted.lengthSqr() > 1) wanted = wanted.normalize();
        velocity = velocity.scale(INERTIA).add(wanted.scale((options.keySprint.isDown() ? SPRINT : SPEED) * (1 - INERTIA)));
        if (velocity.lengthSqr() < 1e-6) velocity = Vec3.ZERO;
        velocity = Entity.collideBoundingBox(this, velocity, getBoundingBox(), level(), List.of());
        Vec3 next = position().add(velocity);
        // The way back is always free. Behind the loaded world there is nothing to bump into.
        boolean tooFar = next.distanceTo(start) > CornerPicker.RANGE && next.distanceTo(start) > position().distanceTo(start);
        if (tooFar || !level().getChunkSource().hasChunk(Mth.floor(next.x) >> 4, Mth.floor(next.z) >> 4)) velocity = Vec3.ZERO;
        else setPos(next);
    }

    private static double axis(boolean positive, boolean negative) {
        return positive == negative ? 0 : positive ? 1 : -1;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return EntityDimensions.fixed(SIZE, SIZE).withEyeHeight(SIZE / 2);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {}
    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float damage) { return false; }
    @Override protected void readAdditionalSaveData(ValueInput input) {}
    @Override protected void addAdditionalSaveData(ValueOutput output) {}
}
