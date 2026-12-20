package com.jpigeon.ridebattleparallelworlds.common.registry.worldgen.dimension.mirror;

import com.jpigeon.ridebattleparallelworlds.server.util.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

/**
 * 蓝白色粒子在玩家侧与反光表面之间移动的镜世界进出效果。
 */
public final class MirrorPortalParticles {


    // 每格镜面生成的粒子数。
    public static final int PARTICLES_PER_BLOCK = 12;

    // 粒子起点沿镜面横向的最大散布距离，单位为格。
    public static final double MAX_TANGENT_SPREAD = 0.5D;

    // 粒子起点到镜面的距离，沿玩家所在侧的法线计算，单位为格。
    public static final double PLAYER_SIDE_DISTANCE = 1.5D;

    // 粒子初速度下限，单位为格/刻。
    public static final double PARTICLE_SPEED_MIN = 0.10D;

    // 粒子初速度上限，单位为格/刻。
    public static final double PARTICLE_SPEED_MAX = 0.20D;

    // 粒子起点与效果区域上下边缘的留白，单位为格。
    public static final double EDGE_MARGIN = 0.00D;

    // 粒子落点沿镜面横向的总随机范围，单位为格。
    public static final double TARGET_TANGENT_JITTER = 0.5D;

    // 粒子落点沿镜面高度方向的总随机范围，单位为格。
    public static final double TARGET_VERTICAL_JITTER = 0.25D;

    // 落点中心沿镜面法线向镜内偏移的距离；负值会移向玩家，单位为格。
    public static final double TARGET_NORMAL_OFFSET = 0.0D;

    // 落点中心沿镜面横向偏移的距离，单位为格。
    public static final double TARGET_TANGENT_OFFSET = 0.0D;

    // 落点中心向上偏移的距离，单位为格。
    public static final double TARGET_VERTICAL_OFFSET = 0.0D;

    private MirrorPortalParticles() {
    }

    public static void emitTowardMirror(
            ServerLevel level,
            BlockPos clickedPos,
            Direction face
    ) {
        emit(level, clickedPos, face, false);
    }

    public static void emitAwayFromMirror(
            ServerLevel level,
            BlockPos clickedPos,
            Direction face
    ) {
        emit(level, clickedPos, face, true);
    }

    private static void emit(
            ServerLevel level,
            BlockPos clickedPos,
            Direction face,
            boolean reversePath
    ) {
        int bottomY = getEffectBottomY(level, clickedPos);
        int height = getEffectHeight(level, clickedPos, bottomY);
        int count = PARTICLES_PER_BLOCK * height;

        double normalX = face.getStepX();
        double normalZ = face.getStepZ();
        double tangentX = -normalZ;
        double tangentZ = normalX;

        double surfaceX = clickedPos.getX() + 0.5D + normalX * 0.5D;
        double surfaceY = bottomY + height * 0.5D;
        double surfaceZ = clickedPos.getZ() + 0.5D + normalZ * 0.5D;

        RandomSource random = level.getRandom();

        for (int i = 0; i < count; i++) {
            double outsideLateral = (random.nextDouble() * 2.0D - 1.0D)
                    * MAX_TANGENT_SPREAD;
            double outsideY = bottomY + EDGE_MARGIN
                    + random.nextDouble() * (height - EDGE_MARGIN * 2.0D);
            double outsideX = surfaceX + normalX * PLAYER_SIDE_DISTANCE
                    + tangentX * outsideLateral;
            double outsideZ = surfaceZ + normalZ * PLAYER_SIDE_DISTANCE
                    + tangentZ * outsideLateral;

            double mirrorX = surfaceX - normalX * TARGET_NORMAL_OFFSET
                    + tangentX * (TARGET_TANGENT_OFFSET
                    + (random.nextDouble() - 0.5D) * TARGET_TANGENT_JITTER);
            double mirrorY = surfaceY + TARGET_VERTICAL_OFFSET
                    + (random.nextDouble() - 0.5D) * TARGET_VERTICAL_JITTER;
            double mirrorZ = surfaceZ - normalZ * TARGET_NORMAL_OFFSET
                    + tangentZ * (TARGET_TANGENT_OFFSET
                    + (random.nextDouble() - 0.5D) * TARGET_TANGENT_JITTER);

            double x = reversePath ? mirrorX : outsideX;
            double y = reversePath ? mirrorY : outsideY;
            double z = reversePath ? mirrorZ : outsideZ;
            double targetX = reversePath ? outsideX : mirrorX;
            double targetY = reversePath ? outsideY : mirrorY;
            double targetZ = reversePath ? outsideZ : mirrorZ;

            double dx = targetX - x;
            double dy = targetY - y;
            double dz = targetZ - z;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double speed = PARTICLE_SPEED_MIN
                    + random.nextDouble() * (PARTICLE_SPEED_MAX - PARTICLE_SPEED_MIN);

            ParticleOptions particle = i % 4 == 0
                    ? ParticleTypes.END_ROD
                    : ParticleTypes.CLOUD;

            // count=0 发送单个带指定速度的粒子，方向由入镜或出镜决定。
            level.sendParticles(
                    particle,
                    x,
                    y,
                    z,
                    0,
                    dx / distance * speed,
                    dy / distance * speed,
                    dz / distance * speed,
                    1.0D
            );
        }
    }

    private static int getEffectBottomY(ServerLevel level, BlockPos clickedPos) {
        if (isReflective(level, clickedPos.below())
                && !isReflective(level, clickedPos.above())) {
            return clickedPos.getY() - 1;
        }

        return clickedPos.getY();
    }

    private static int getEffectHeight(ServerLevel level, BlockPos clickedPos, int bottomY) {
        BlockPos secondBlock = bottomY == clickedPos.getY()
                ? clickedPos.above()
                : clickedPos;

        return isReflective(level, secondBlock) ? 2 : 1;
    }

    private static boolean isReflective(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).is(
                ModTags.Blocks.REFLECTIVE_BLOCKS
        );
    }
}
