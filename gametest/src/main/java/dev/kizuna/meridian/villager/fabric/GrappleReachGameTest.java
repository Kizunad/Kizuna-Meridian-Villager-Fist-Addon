package dev.kizuna.meridian.villager.fabric;

import dev.kizuna.meridian.technique.fabric.testing.TestPlayers;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 云端审查 C3 的擒摔条目：擒谁（视线、敌我、PvP、声明目标也要在身前）、同一目标不能两人同擒、
 * 被擒生物卸载后锁要解、背摔落点不能穿过栅栏、抛起的弧线不能顶进天花板。
 */
public final class GrappleReachGameTest {
    private static final double REACH = 2.5;
    private static final float FACING_SOUTH = 0;
    private static final int TIMEOUT_TICKS = 20;
    private static final int SETTLE_TICKS = 2;
    private static final long HOLD_MILLIS = 5_000;
    private static final double THROW_DISTANCE = 3;
    private static final double APEX_RISE = 1;
    private static final int ARC_SAMPLES = 40;

    @GameTest(maxTicks = TIMEOUT_TICKS)
    public void glassBetweenBlocksTheGrab(GameTestHelper context) {
        // 身前 2 格、彼此为敌，中间一面两格高的玻璃：看不见就擒不到；拆掉玻璃就擒得到。
        Mob caster = still(context, EntityTypes.ZOMBIE, new Vec3(1.5, 2, 1.5), FACING_SOUTH);
        Mob target = still(context, EntityTypes.ZOMBIE, new Vec3(1.5, 2, 3.5), FACING_SOUTH);
        caster.setTarget(target);
        context.setBlock(new BlockPos(1, 2, 2), Blocks.GLASS);
        context.setBlock(new BlockPos(1, 3, 2), Blocks.GLASS);
        context.assertTrue(GrappleTargets.find(caster, "", REACH).isEmpty(), "隔着玻璃把人擒过来了");
        context.assertTrue(GrappleTargets.find(caster, target.getStringUUID(), REACH).isEmpty(),
                "隔着玻璃把声明的目标擒过来了");
        context.setBlock(new BlockPos(1, 2, 2), Blocks.AIR);
        context.setBlock(new BlockPos(1, 3, 2), Blocks.AIR);
        context.assertTrue(GrappleTargets.find(caster, "", REACH).filter(found -> found == target).isPresent(),
                "拆掉玻璃以后身前的敌人擒不到");
        context.succeed();
    }

    @GameTest(maxTicks = TIMEOUT_TICKS)
    public void declaredTargetBehindIsNotGrabbed(GameTestHelper context) {
        // 声明的目标在身后：不在身前 60° 扇形里，不能瞬移到身前锁住。
        Mob caster = still(context, EntityTypes.ZOMBIE, new Vec3(1.5, 2, 3.5), FACING_SOUTH);
        Mob target = still(context, EntityTypes.ZOMBIE, new Vec3(1.5, 2, 1.5), FACING_SOUTH);
        caster.setTarget(target);
        context.assertTrue(GrappleTargets.find(caster, target.getStringUUID(), REACH).isEmpty(),
                "身后的声明目标被擒了");
        context.succeed();
    }

    @GameTest(maxTicks = TIMEOUT_TICKS)
    public void villagerDoesNotGrabAFellowVillager(GameTestHelper context) {
        // 拳师村民身前站着同村村民，彼此无仇：不擒。村民把它当成对手以后才擒。
        Mob caster = still(context, EntityTypes.VILLAGER, new Vec3(1.5, 2, 1.5), FACING_SOUTH);
        Mob neighbour = still(context, EntityTypes.VILLAGER, new Vec3(1.5, 2, 3), FACING_SOUTH);
        context.assertTrue(GrappleTargets.find(caster, "", REACH).isEmpty(), "村民擒了同村的村民");
        caster.setTarget(neighbour);
        context.assertTrue(GrappleTargets.find(caster, "", REACH).filter(found -> found == neighbour).isPresent(),
                "村民擒不到自己盯着的对手");
        context.succeed();
    }

    @GameTest(environment = "meridian_villager_test:no_pvp", maxTicks = TIMEOUT_TICKS)
    public void playersCannotGrabPlayersWithPvpOff(GameTestHelper context) {
        // 关了 PvP：玩家不能擒玩家（伤害本就被拦，瞬移和僵直也不能生效）；擒僵尸照常。
        ServerPlayer caster = TestPlayers.detached(context.getLevel(), "grapple_pvp_a");
        ServerPlayer other = TestPlayers.detached(context.getLevel(), "grapple_pvp_b");
        Zombie zombie = new Zombie(context.getLevel());
        context.assertFalse(GrappleTargets.mayGrab(caster, other, false), "关了 PvP 玩家还能擒玩家");
        context.assertFalse(GrappleTargets.mayGrab(caster, other, true), "关了 PvP 玩家还能擒声明的玩家");
        context.assertTrue(GrappleTargets.mayGrab(caster, zombie, false), "关了 PvP 玩家擒不了僵尸");
        context.succeed();
    }

    @GameTest(maxTicks = TIMEOUT_TICKS)
    public void someoneElsesCaptiveCannotBeGrabbed(GameTestHelper context) {
        // 甲正擒着这个僵尸，乙再擒同一个：擒不到，免得先放手的一方把另一方的锁一起解掉。
        Mob first = still(context, EntityTypes.ZOMBIE, new Vec3(1.5, 2, 4.5), FACING_SOUTH);
        Mob second = still(context, EntityTypes.ZOMBIE, new Vec3(1.5, 2, 1.5), FACING_SOUTH);
        Mob captive = still(context, EntityTypes.ZOMBIE, new Vec3(1.5, 2, 3), FACING_SOUTH);
        second.setTarget(captive);
        long now = context.getLevel().getServer().getTickCount();
        Grapples.hold(first.getUUID(), "grapple_reach_first", captive.getUUID(), 1, now + TIMEOUT_TICKS);
        try {
            context.assertTrue(GrappleTargets.find(second, "", REACH).isEmpty(), "别人擒着的又被擒了一次");
            context.assertTrue(GrappleTargets.find(second, captive.getStringUUID(), REACH).isEmpty(),
                    "别人擒着的声明目标又被擒了一次");
        } finally {
            Grapples.letGo(first.getUUID());
        }
        context.assertTrue(GrappleTargets.find(second, "", REACH).filter(found -> found == captive).isPresent(),
                "甲放手以后乙擒不到");
        context.succeed();
    }

    @GameTest(maxTicks = TIMEOUT_TICKS)
    public void heldMobUnloadedMidHoldComesBackFree(GameTestHelper context) {
        // 被擒的牛所在区块卸载：本仓的锁随之撤掉；同一 UUID 读回来以后大脑照常转。
        // 用牛：僵尸这类有类人宿主，僵直记在功法库，不走本仓的锁。
        Mob cow = still(context, EntityTypes.COW, new Vec3(1.5, 2, 1.5), FACING_SOUTH);
        GrappleLocks.hold(cow, HOLD_MILLIS);
        context.assertTrue(GrappleLocks.lockedBodiless(cow), "牛没被本仓锁住");
        cow.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        context.runAfterDelay(SETTLE_TICKS, () -> {
            context.assertFalse(GrappleLocks.lockedBodiless(cow), "卸载以后锁还留着，读回来大脑一直停着");
            Mob reloaded = EntityTypes.COW.create(context.getLevel(), EntitySpawnReason.LOAD);
            reloaded.setUUID(cow.getUUID());
            reloaded.snapTo(context.absoluteVec(new Vec3(1.5, 2, 1.5)), 0, 0);
            context.assertTrue(context.getLevel().addFreshEntity(reloaded), "读回来的牛加不进世界");
            context.assertFalse(GrappleLocks.lockedBodiless(reloaded), "读回来的牛仍被锁着");
            reloaded.discard();
            context.succeed();
        });
    }

    @GameTest(maxTicks = TIMEOUT_TICKS)
    public void throwDoesNotLandBeyondAFence(GameTestHelper context) {
        // 身后 2 格一根栅栏，按整格采样会跳过它落到外面；落点必须留在栅栏这一侧。
        Mob caster = still(context, EntityTypes.ZOMBIE, new Vec3(1.5, 2, 4), FACING_SOUTH);
        Mob target = still(context, EntityTypes.ZOMBIE, new Vec3(1.5, 2, 5), FACING_SOUTH);
        context.setBlock(new BlockPos(1, 2, 2), Blocks.OAK_FENCE);
        Vec3 landing = context.relativeVec(GrappleMotion.landing(caster, target, THROW_DISTANCE));
        double fenceFarSide = 2 + 6 / 16.0;
        double fenceNearSide = 2 + 10 / 16.0;
        context.assertTrue(landing.z > fenceNearSide, "落点 " + landing + " 穿过了 z " + fenceFarSide + "～"
                + fenceNearSide + " 的栅栏");
        context.succeed();
    }

    @GameTest(maxTicks = TIMEOUT_TICKS)
    public void throwArcStaysBelowTheCeiling(GameTestHelper context) {
        // 头顶 3 格是石头天花板：抛起的弧线每一点都不能和方块重叠，落点照旧。
        Mob caster = still(context, EntityTypes.ZOMBIE, new Vec3(1.5, 2, 3.5), FACING_SOUTH);
        Mob target = still(context, EntityTypes.ZOMBIE, new Vec3(1.5, 2, 4.5), FACING_SOUTH);
        for (int x = 0; x <= 3; x++) {
            for (int z = 0; z <= 6; z++) {
                context.setBlock(new BlockPos(x, 5, z), Blocks.STONE);
            }
        }
        Vec3 end = GrappleMotion.landing(caster, target, 1);
        double apex = caster.getY() + caster.getBbHeight() + APEX_RISE;
        GrappleMotion.Arc arc = GrappleMotion.throwArc(target, target.position(), end, caster.position(), apex);
        for (int i = 0; i <= ARC_SAMPLES; i++) {
            Vec3 point = GrappleMotion.arc(arc, (double) i / ARC_SAMPLES);
            var box = target.getDimensions(target.getPose()).makeBoundingBox(point);
            context.assertTrue(context.getLevel().noCollision(target, box),
                    "弧线第 " + i + " 点 " + context.relativeVec(point) + " 顶进了天花板");
        }
        context.assertTrue(arc.end().equals(end), "躲天花板改了落点");
        context.succeed();
    }

    private static Mob still(GameTestHelper context, EntityType<? extends Mob> type,
                             Vec3 relative, float yaw) {
        // 不动、不落、朝向固定的生物，放在结构内的相对位置。
        Mob mob = type.create(context.getLevel(), EntitySpawnReason.COMMAND);
        mob.setNoAi(true /* aiDisabled */);
        mob.setNoGravity(true /* noGravity */);
        mob.snapTo(context.absoluteVec(relative), yaw, 0);
        mob.setYHeadRot(yaw);
        mob.setYBodyRot(yaw);
        context.assertTrue(context.getLevel().addFreshEntity(mob), "生物生成失败");
        return mob;
    }
}
