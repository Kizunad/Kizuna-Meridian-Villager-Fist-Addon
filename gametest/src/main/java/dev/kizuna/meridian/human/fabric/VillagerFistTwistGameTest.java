package dev.kizuna.meridian.human.fabric;

import static dev.kizuna.meridian.human.fabric.VillagerFistTestPlayer.CENTER;
import static dev.kizuna.meridian.human.fabric.VillagerFistTestPlayer.HEIGHT;

import dev.kizuna.meridian.technique.fabric.TechniqueFabric;
import dev.kizuna.meridian.technique.fabric.world.TechniqueAfflictions;
import dev.kizuna.meridian.technique.fabric.world.TechniqueExploitScope;
import dev.kizuna.meridian.technique.fabric.world.TechniqueSettleFeel;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.EffectIntent;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.LegKnockbackKind;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.LimbStrike;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.LimbStrikeIntent;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.Quantity;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.TargetStatus;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.TechniqueEffect;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.Unit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 第③批（TWIST-WIRING）：袖手拳写了却没生效的式效果逐式各一条，外加崩拳换站位前后推得一样远的对照。
 * 出拳的是卫道士，目录里那一下原样交给 Human 的肢击执行器；对手按需是卫道士或登录的真人。
 * 数据由 handoff/twist-wiring/apply_batch3.py 写进目录；主线目录上跑，逐式那几条全红。
 */
public final class VillagerFistTwistGameTest {
    private static final String PREFIX = VillagerFistTestPlayer.PREFIX;
    private static final String BOOK = PREFIX + "sleeve_fist";
    private static final int TIMEOUT = 160;
    private static final float FACING_SOUTH = 0;
    /** 出拳的人站在真人对手北边这么远，对手背对着它。 */
    private static final double APART = 1.5;
    private static final float TOUGH = 1000;
    /** 对手出撩天：起手 1900 毫秒，隔 10 刻还在起手里。 */
    private static final String WINDUP_FORM = PREFIX + "golem_lift";
    private static final int IN_WINDUP = 10;
    /** 对手出崩拳：1000 毫秒出拳、收势到 3000 毫秒，隔 30 刻在收招里。 */
    private static final String RECOVERY_FORM = PREFIX + "crushing_fist";
    private static final int IN_RECOVERY = 30;
    private static final int SLIDE_TICKS = 40;
    private static final double MOVED = 0.2;
    private static final double NOT_LIFTED = 0.2;
    /**
     * 呼吸已乱：目录把崩退距离写成两倍，但逼退每刻最多滑 2 m，名义 7 m 上下会被压到 5 m 出头，
     * 实测约 1.47 倍；这里只要求明显更远，至少比对照远这么多倍。
     */
    private static final double FARTHER = 1.3;
    /** 改前改后：新写的站位推出的距离和原来的原版击退差不过这个比例。 */
    private static final double SAME_SLIDE = 0.25;
    /** 改前崩拳的击退方式和大小（主线目录原值）。 */
    private static final double OLD_KNOCKBACK = 0.6;
    /**
     * 崩拳几条用的长场地（8×8×24）：默认空结构只有 8 格见方，靶子从中心往南滑 3.2 格就撞到结构边上停住，
     * 改前改后量出来一样远是假的。
     */
    private static final String FIELD = "meridian_villager_test:sortie_field";
    /** 石地从中心往南铺这么多格（长场地南北 24 格，中心在第 4 格）。 */
    private static final int RUNOUT = 16;
    private static final double NEAR = 1;
    private static final int FLOOR = 3;

    @GameTest(structure = FIELD, maxTicks = TIMEOUT)
    public void crushingFistShovesTheTargetBack(GameTestHelper test) {
        // 本体逼退：崩中以后人贴地滑开，不被原版击退抛起来。
        floor(test, 0);
        Mob actor = actor(test, 0);
        Mob target = slider(test, 0);
        Vec3 start = target.position();
        double[] highest = {start.y};
        punch(actor, target, strike("crushing_fist", "crushing_fist"));
        test.startSequence()
                .thenExecuteFor(SLIDE_TICKS, () -> highest[0] = Math.max(highest[0], target.getY()))
                .thenExecute(() -> {
                    double was = flat(start, actor.position());
                    double now = flat(target.position(), actor.position());
                    test.assertTrue(now > was + MOVED, "逼退：人没被推开 " + was + " → " + now);
                    test.assertTrue(highest[0] - start.y < NOT_LIFTED,
                            "逼退：人被原版击退抛起来了，高出 " + (highest[0] - start.y));
                })
                .thenSucceed();
    }

    @GameTest(structure = FIELD, maxTicks = TIMEOUT)
    public void crushingFistShovesAWindedTargetFarther(GameTestHelper test) {
        // 接续：对方呼吸已乱，崩退推得更远（目录写两倍，受每刻滑动上限压低）。同一个卫道士打同一个靶子：先打呼吸平稳的那一下量出本体推多远，
        // 滑停后摆回原处、挂上呼吸已乱再打。两下错开时间打，不在同一刻、也不分两条道并排打。
        floor(test, 0);
        Mob actor = actor(test, 0);
        Mob target = slider(test, 0);
        Vec3 start = target.position();
        var held = ConcurrentHashMap.<UUID>newKeySet();
        double[] near = new double[1];
        try (var ignored = TechniqueExploitScope.listen((entity, exploit) -> held.add(entity.getUUID()))) {
            punch(actor, target, strike("crushing_fist", "crushing_fist"));
        }
        test.assertTrue(held.isEmpty(), "接续：呼吸平稳也成立了");
        test.startSequence().thenIdle(SLIDE_TICKS).thenExecute(() -> {
            near[0] = flat(target.position(), start);
            restart(target, start);
            TechniqueAfflictions.apply(target,
                    TargetStatus.newBuilder().setStatusId("meridian_technique:winded").build(), 1);
            try (var ignored = TechniqueExploitScope.listen((entity, exploit) -> held.add(entity.getUUID()))) {
                punch(actor, target, strike("crushing_fist", "crushing_fist"));
            }
            test.assertTrue(held.contains(target.getUUID()), "接续：对方呼吸已乱，崩拳的接续没成立");
        }).thenIdle(SLIDE_TICKS).thenExecute(() -> {
            double far = flat(target.position(), start);
            System.out.println("[twist] crushing_fist 呼吸平稳推 " + near[0] + " 格，呼吸已乱推 " + far + " 格");
            test.assertTrue(near[0] > MOVED, "呼吸平稳的那一下没推动人 " + near[0]);
            test.assertTrue(far > near[0] * FARTHER, "接续：呼吸已乱只推出 " + far + "，平稳的 " + near[0] + "，没明显更远");
        }).thenSucceed();
    }

    @GameTest(structure = FIELD, maxTicks = TIMEOUT)
    public void crushingFistPushesAsFarAsTheOldKnockback(GameTestHelper test) {
        // 改前改后对照：同一个卫道士打同一个靶子、同一条道，先打还原成主线的原版击退（推 0.6、受伤自带的那一下也在），
        // 滑停量完摆回原处，再打目录里新写的站位；新写的米数要和原来差不过四分之一。
        // 两下错开时间打，不在同一刻、也不分两条道并排打。
        floor(test, 0);
        Mob actor = actor(test, 0);
        Mob target = slider(test, 0);
        Vec3 start = target.position();
        LimbStrike now = strike("crushing_fist", "crushing_fist");
        LimbStrike old = now.toBuilder().clearShove().clearExploit()
                .setKnockbackKind(LegKnockbackKind.PUSH)
                .setKnockback(Quantity.newBuilder().setValue(OLD_KNOCKBACK).setUnit(Unit.RATIO))
                .build();
        double[] before = new double[1];
        float health = target.getHealth();
        punch(actor, target, old);
        test.assertTrue(target.getHealth() < health, "还原的原版击退那一拳没打中");
        test.startSequence().thenIdle(SLIDE_TICKS).thenExecute(() -> {
            before[0] = flat(target.position(), start);
            restart(target, start);
            punch(actor, target, now);
        }).thenIdle(SLIDE_TICKS).thenExecute(() -> {
            double after = flat(target.position(), start);
            // 数字进日志，交付的对照表照抄这一行。
            System.out.println("[twist] crushing_fist 改前原版击退 " + before[0] + " 格，改后站位 " + after + " 格");
            test.assertTrue(before[0] > MOVED, "还原的原版击退没推动人 " + before[0]);
            test.assertTrue(Math.abs(after - before[0]) <= before[0] * SAME_SLIDE,
                    "崩拳改前推 " + before[0] + " 格，改后推 " + after + " 格，差得多了");
        }).thenSucceed();
    }

    @GameTest(maxTicks = TIMEOUT)
    public void golemLiftInterceptsAWindUp(GameTestHelper test) {
        // 截击：对手正在起手，撩天打中，它那一式当场断掉、响截击声。
        timing(test, WINDUP_FORM, IN_WINDUP, "golem_lift", "WINDUP", "intercept");
    }

    @GameTest(maxTicks = TIMEOUT)
    public void inchPowerPunishesARecovery(GameTestHelper test) {
        // 加重：对手出完拳正在收势，寸劲贴上响一声闷重的。
        timing(test, RECOVERY_FORM, IN_RECOVERY, "inch_power", "RECOVERY", "punish");
    }

    private static void timing(GameTestHelper test, String opponentForm, int delay, String form, String window,
                               String sound) {
        // 真人对手背对出拳的人起式，到窗口里那一刻出这一拳。
        Vec3 feet = Vec3.atBottomCenterOf(new BlockPos(CENTER, HEIGHT, CENTER));
        var opponent = new VillagerFistTestPlayer(test, "twist_" + form, feet, FACING_SOUTH);
        Mob actor = actor(test, 0);
        place(test, actor, 0, -APART);
        opponent.start(opponentForm, "对手");
        test.runAfterDelay(delay, () -> {
            try (opponent) {
                var player = opponent.player;
                test.assertTrue(window.equals(window(player)), "对手此刻不在 " + window + "：" + window(player));
                // 对手出式可能带步子：出手前按它此刻站的地方，重新摆到它身后一臂远。
                actor.snapTo(player.getX(), player.getY(), player.getZ() - APART, FACING_SOUTH, 0);
                actor.setYHeadRot(FACING_SOUTH);
                player.invulnerableTime = 0;
                float before = player.getHealth();
                var heard = heard(player, () -> punch(actor, player, strike(form, form)));
                test.assertTrue(player.getHealth() < before, form + " 没打中对手");
                test.assertTrue(heard.contains(sound), form + " 没响 " + sound + "：" + heard);
                if (sound.equals("intercept")) {
                    test.assertTrue(window(player).isEmpty(), "截击：对手那一式没断 " + window(player));
                }
                test.succeed();
            }
        });
    }

    private static LimbStrike strike(String form, String group) {
        // 从启动后的功法服务取这一式，按防重组挑出目录里那一下。
        var definition = TechniqueFabric.service().registry().findLatest(PREFIX + form).orElseThrow();
        return definition.getEffectsList().stream()
                .filter(TechniqueEffect::hasLimbStrike).map(TechniqueEffect::getLimbStrike)
                .filter(strike -> strike.getDedupGroup().equals(group))
                .findFirst().orElseThrow(() -> new IllegalStateException(form + " 没有 " + group + " 这一下"));
    }

    private static void punch(Mob actor, LivingEntity target, LimbStrike strike) {
        // 带上书级拳掌规则，交给 Human 的肢击执行器；只认这一个目标。
        var rules = TechniqueFabric.service().registry().books().stream()
                .filter(book -> book.getId().equals(BOOK)).findFirst().orElseThrow().getArmRules();
        String id = UUID.randomUUID().toString();
        EffectIntent intent = EffectIntent.newBuilder()
                .setCastId(id)
                .setEffectId(id)
                .setTargetId(target.getStringUUID())
                .setLimbStrike(LimbStrikeIntent.newBuilder().setStrike(strike).setArmRules(rules))
                .build();
        new HumanLimbStrikes(actor, new OnlyTarget(target)).strike(intent);
    }

    /** 测试用施放者一侧：只打点名的那个，没有靴子，声音按敌对生物。 */
    private record OnlyTarget(LivingEntity target) implements HumanLimbStrikes.Host {
        @Override
        public boolean hittable(LivingEntity candidate) {
            // 只打点名的那个。
            return candidate == target;
        }

        @Override
        public Optional<LivingEntity> declaredTarget(EffectIntent effect, double reach) {
            // 点名的那个。
            return Optional.of(target);
        }

        @Override
        public double bootArmor() {
            // 拳不看靴子。
            return 0;
        }

        @Override
        public void wearBoots(int durabilityCost) {
            // 拳不磨鞋。
        }

        @Override
        public SoundSource soundSource() {
            // 卫道士是敌对生物。
            return SoundSource.HOSTILE;
        }
    }

    private static String window(LivingEntity entity) {
        // 此刻在起手（WINDUP）、收招（RECOVERY）还是都不在（NONE）；没在出式是空串。
        return TechniqueFabric.service().castWindow(entity.getUUID())
                .map(window -> window.window().name()).orElse("");
    }

    private static List<String> heard(LivingEntity near, Runnable strike) {
        // 只在这一下期间听结算音，只收响在这个人身上的。
        List<String> heard = new CopyOnWriteArrayList<>();
        try (var ignored = TechniqueSettleFeel.listen((name, at) -> {
            if (at.distanceTo(near.position()) < NEAR) {
                heard.add(name);
            }
        })) {
            strike.run();
        }
        return heard;
    }

    private static Mob actor(GameTestHelper test, double east) {
        // 卫道士空手朝南站定，不动、不落。
        Vindicator actor = test.spawnWithNoFreeWill(EntityTypes.VINDICATOR, new BlockPos(CENTER, HEIGHT, CENTER));
        actor.setNoAi(true /* noAi */);
        actor.setNoGravity(true /* noGravity */);
        actor.getAttribute(Attributes.MAX_HEALTH).setBaseValue(TOUGH);
        actor.setHealth(TOUGH);
        place(test, actor, east, -APART);
        return actor;
    }

    private static Mob slider(GameTestHelper test, double east) {
        // 另一个卫道士当靶子：没有自主行动（目标已清空），但有物理，推得动；血给足。
        Vindicator target = test.spawnWithNoFreeWill(EntityTypes.VINDICATOR, new BlockPos(CENTER, HEIGHT, CENTER));
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(TOUGH);
        target.setHealth(TOUGH);
        place(test, target, east, 0);
        // 刚摆好的这一刻还没落地判定；靶子就站在石地上，按站稳算，免得站位按腾空折算、推得近。
        target.setOnGround(true /* onGround */);
        return target;
    }

    private static void place(GameTestHelper test, LivingEntity entity, double east, double south) {
        // 以结构中心为原点摆好，朝南。
        Vec3 origin = test.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(CENTER, HEIGHT, CENTER)));
        entity.snapTo(origin.x + east, origin.y, origin.z + south, FACING_SOUTH, 0);
        entity.setYHeadRot(FACING_SOUTH);
    }

    private static void restart(Mob target, Vec3 start) {
        // 摆回原处、站稳、清掉速度和无敌时间，好打下一下。
        target.snapTo(start.x, start.y, start.z, FACING_SOUTH, 0);
        target.setDeltaMovement(Vec3.ZERO);
        target.setOnGround(true /* onGround */);
        target.invulnerableTime = 0;
    }

    private static void floor(GameTestHelper test, double east) {
        // 结构中心那一列往南铺一条石地，让靶子站稳、滑得动；往南铺到长场地快到头。
        for (int x = -1; x <= 1; x++) {
            for (int z = -FLOOR; z <= RUNOUT; z++) {
                test.setBlock(new BlockPos(CENTER + (int) east + x, HEIGHT - 1, CENTER + z), Blocks.STONE);
            }
        }
    }

    private static double flat(Vec3 a, Vec3 b) {
        // 水平距离。
        return Math.hypot(a.x - b.x, a.z - b.z);
    }
}
