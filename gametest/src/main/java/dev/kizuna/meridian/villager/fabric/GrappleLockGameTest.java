package dev.kizuna.meridian.villager.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.monster.zombie.Zombie;

/** 验证无功法宿主生物被再次擒住后仍保留首段倒地时限。 */
public final class GrappleLockGameTest {
    private static final int DOWN_TICKS = 30;
    private static final int HOLD_TICKS = 5;
    private static final int DEADLINE_MARGIN_TICKS = 3;
    private static final long MILLIS_PER_TICK = 50;

    @GameTest(maxTicks = DOWN_TICKS + DEADLINE_MARGIN_TICKS * 2)
    public void firstDownRemainsAfterGrappleEndsBeforeItsDeadline(GameTestHelper context) {
        Zombie zombie = new Zombie(context.getLevel());
        context.assertTrue(context.getLevel().addFreshEntity(zombie), "僵尸生成失败");

        long now = context.getLevel().getServer().getTickCount();
        long downUntilTick = now + DOWN_TICKS;
        long downMillis = DOWN_TICKS * MILLIS_PER_TICK;
        long holdMillis = HOLD_TICKS * MILLIS_PER_TICK;
        GrappleLocks.down(zombie, downMillis, downUntilTick);
        GrappleLocks.hold(zombie, holdMillis);
        context.assertTrue(GrappleLocks.lockedBodiless(zombie), "二次擒住后僵尸锁丢失");
        context.assertTrue(!GrappleLocks.downedBodiless(zombie), "擒住期间应保持擒住状态");

        context.runAfterDelay(HOLD_TICKS, () -> {
            GrappleLocks.releaseHold(zombie);
            context.assertTrue(GrappleLocks.lockedBodiless(zombie), "第二次擒住结束时丢掉了未到期的首段倒地锁");
            context.assertTrue(GrappleLocks.downedBodiless(zombie), "第二次擒住结束后未恢复首段倒地状态");
        });
        context.runAfterDelay(DOWN_TICKS - DEADLINE_MARGIN_TICKS, () -> {
            context.assertTrue(GrappleLocks.downedBodiless(zombie), "首段倒地期限前僵尸提前恢复");
        });
        context.runAfterDelay(DOWN_TICKS + DEADLINE_MARGIN_TICKS, () -> {
            context.assertTrue(!GrappleLocks.lockedBodiless(zombie), "首段倒地期限过后僵尸仍被锁住");
            context.succeed();
        });
    }
}
