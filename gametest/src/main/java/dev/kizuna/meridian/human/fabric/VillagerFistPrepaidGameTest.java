package dev.kizuna.meridian.human.fabric;

import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;

/**
 * 袖手拳的伤害类型带 #meridian:prepaid_melee：起手时目录已收过两臂两腿的做功，打中时 Vanilla-Damage 只取肌力系数、
 * 不再给出手臂记第二笔（VanillaDamageFabric.strikeCoefficient）。不带这个标签时，打中一次会多一条 ExertTissues 回执。
 */
public final class VillagerFistPrepaidGameTest {
    private static final String CRUSHING = VillagerFistTestPlayer.PREFIX + "crushing_fist";
    /** 牛站在玩家正前方 2 格，在崩拳 2.5 格的出拳距离内。 */
    private static final double TARGET_DISTANCE = 2;
    /** 崩拳 1.0 秒出拳；再等几 tick，让命中结算和做功回执都落定。 */
    private static final int CRUSHING_STRIKE_TICKS = 20;
    private static final int SETTLE_TICKS = 5;
    private static final int TIMEOUT_TICKS = 100;

    @GameTest(maxTicks = TIMEOUT_TICKS)
    public void crushingFistHitChargesOnlyTheCastWork(GameTestHelper context) {
        // 起手那一笔：施放后做功回执多一条；打中以后不能再多。
        var fixture = new VillagerFistTestPlayer(context);
        var target = new VillagerFistStrikeGameTest.Target(context.getLevel());
        Vec3 position = context.absoluteVec(new Vec3(VillagerFistTestPlayer.CENTER + 0.5, VillagerFistTestPlayer.HEIGHT,
                VillagerFistTestPlayer.CENTER + 0.5 + TARGET_DISTANCE));
        target.snapTo(position.x, position.y, position.z, 0, 0);
        target.setNoAi(true /* aiDisabled */);
        target.setNoGravity(true /* noGravity */);
        context.assertTrue(context.getLevel().addFreshEntity(target), "目标牛生成失败");
        UUID id = fixture.player.getUUID();
        int before = paidWork(id);
        fixture.start(CRUSHING, "崩拳");
        int afterCast = paidWork(id);
        context.assertTrue(afterCast == before + 1, "崩拳起手应记一笔做功，实际 " + (afterCast - before));
        context.runAfterDelay(CRUSHING_STRIKE_TICKS + SETTLE_TICKS, () -> {
            try (fixture) {
                context.assertTrue(target.firstHurtTick >= 0, "崩拳没有打中");
                int afterHit = paidWork(id);
                context.assertTrue(afterHit == afterCast,
                        "打中一次又多扣了 " + (afterHit - afterCast) + " 笔做功（伤害类型缺 #meridian:prepaid_melee）");
                context.succeed();
            }
        });
    }

    private static int paidWork(UUID player) {
        // 身体已提交的做功命令：功法活动里有肌肉做功的，加上普通挥击的 ExertTissues。
        HumanPlayerBody body = HumanTechniqueHost.state().find(player);
        return (int) body.receipts().stream()
                .map(receipt -> receipt.getCommand())
                .filter(command -> command.hasExertTissues() || command.getExecuteActivity().getEffortsCount() > 0)
                .count();
    }
}
