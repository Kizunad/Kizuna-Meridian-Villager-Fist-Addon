package dev.kizuna.meridian.human.fabric;

import dev.kizuna.meridian.humanoid.fabric.HumanoidBirthPlan;
import dev.kizuna.meridian.humanoid.server.HumanoidTier;
import dev.kizuna.meridian.technique.fabric.TechniqueFabric;
import dev.kizuna.meridian.technique.fabric.world.TechniqueStatusBenefits;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.CastPhase;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.CastRequest;
import dev.kizuna.meridian.technique.server.TechniqueService.StaggerKind;
import dev.kizuna.meridian.villager.fabric.Grapples;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class GoldStatueThrowGameTest {
    private static final String STATUE = "meridian_piglin:gold_cast";
    private static final String THROW = VillagerFistTestPlayer.PREFIX + "shoulder_throw";
    private static final String TEST_PREFIX = "[GameTest] meridian_villager_test:gold_statue_throw_game_test_";
    private static final Vec3 FEET = Vec3.atBottomCenterOf(new BlockPos(VillagerFistTestPlayer.CENTER,
            VillagerFistTestPlayer.HEIGHT, VillagerFistTestPlayer.CENTER));
    private static final double REACH = 1.7;
    private static final double TOLERANCE = 0.15;
    private static final int GRABBED = 27;
    private static final int IN_FLIGHT = 48;
    private static final int LANDED = 55;
    private static final int EXPIRED = 120;
    private static final int BEFORE_GRAB = 18;
    private static final int AFTER_CHANGE = 36;
    private static final int TIMEOUT = EXPIRED + LANDED + 1;

    @GameTest(maxTicks = TIMEOUT)
    public void statueRefusesThrowUntilExpiry(GameTestHelper test) {
        // 同一只猪灵先以金像承受背摔，效果自然到期后再由另一名玩家背摔。
        System.out.println(TEST_PREFIX + "statue_refuses_throw_until_expiry");
        var first = fighter(test, "statue_first");
        Piglin target = target(test, first);
        Vec3 origin = target.position();
        castStatue(test, target);
        first.start(THROW, "金像前背摔");
        test.runAfterDelay(GRABBED, () -> assertStatueStill(test, target, origin));
        test.runAfterDelay(IN_FLIGHT, () -> assertStatueStill(test, target, origin));
        test.runAfterDelay(LANDED, () -> {
            try (first) {
                assertStatueStill(test, target, origin);
                test.assertTrue(first.sawOverlay("message.meridian_villager.grapple.too_heavy"), "应实际抓到金像并改为一靠");
            }
        });
        test.runAfterDelay(EXPIRED, () -> throwAfterExpiry(test, target));
    }

    @GameTest(maxTicks = LANDED + 1)
    public void formingStatueReleasesExistingHold(GameTestHelper test) {
        // 铸金先起手，背摔先抓住，随后金像生效应在抛出前放手。
        System.out.println(TEST_PREFIX + "forming_statue_releases_existing_hold");
        var fighter = fighter(test, "statue_held");
        Piglin target = target(test, fighter);
        fighter.start(THROW, "背摔");
        test.runAfterDelay(BEFORE_GRAB, () -> castStatue(test, target));
        test.runAfterDelay(GRABBED, () -> {
            test.assertTrue(!statue(target), "抓取时铸金应仍在起手");
            test.assertTrue(Grapples.held(target.getUUID()), "成像前应已抓住");
        });
        var heldAt = fighter.player.position().add(0, 0, 1);
        test.runAfterDelay(AFTER_CHANGE, () -> assertStatueStill(test, target, heldAt));
        test.runAfterDelay(IN_FLIGHT, () -> {
            try (fighter) {
                assertStatueStill(test, target, heldAt);
                test.succeed();
            }
        });
    }

    private static void throwAfterExpiry(GameTestHelper test, Piglin target) {
        // 在通常的擒、抛和落地时刻分别核对锁和实际位置。
        test.assertTrue(!statue(target), "铸金应自然到期");
        var second = fighter(test, "statue_second");
        Vec3 feet = second.player.position();
        second.start(THROW, "铸金到期后背摔");
        test.runAfterDelay(GRABBED, () -> {
            test.assertTrue(Grapples.held(target.getUUID()), "到期后的同一目标应能抓住");
            test.assertTrue(target.position().distanceTo(feet.add(0, 0, 1)) < TOLERANCE, "应拉到身前一格");
        });
        test.runAfterDelay(IN_FLIGHT, () -> test.assertTrue(target.getY() > feet.y + 1, "目标应已被抛到空中"));
        test.runAfterDelay(LANDED, () -> {
            try (second) {
                test.assertTrue(target.getZ() < feet.z && !Grapples.held(target.getUUID()), "目标应落在施放者身后");
                test.succeed();
            }
        });
    }

    private static void assertStatueStill(GameTestHelper test, Piglin target, Vec3 expected) {
        // 同时核对金像、擒持或飞行记录、宿主锁与位置。
        test.assertTrue(statue(target), "目标应处在铸金成像期间");
        var uuid = target.getUUID();
        test.assertTrue(!Grapples.held(uuid), "金像不应进入或留在擒持、腾空状态");
        test.assertTrue(TechniqueFabric.service().staggerRemainingMillis(uuid, StaggerKind.HOLD) == 0, "金像应已解除擒持锁");
        test.assertTrue(target.position().distanceTo(expected) < TOLERANCE, "金像位置变化 " + target.position());
    }

    private static boolean statue(Piglin target) {
        return target.hasEffect(TechniqueStatusBenefits.get(STATUE).effect());
    }

    private static VillagerFistTestPlayer fighter(GameTestHelper test, String name) {
        var caster = new VillagerFistTestPlayer(test, name, FEET, 0);
        caster.player.getAbilities().invulnerable = true;
        return caster;
    }

    private static Piglin target(GameTestHelper test, VillagerFistTestPlayer fighter) {
        var level = test.getLevel();
        Piglin target = EntityTypes.PIGLIN.create(level, EntitySpawnReason.COMMAND);
        Vec3 pos = fighter.player.position().add(0, 0, REACH);
        var floor = BlockPos.containing(fighter.player.position()).below();
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        target.setPos(pos);
        target.setBaby(false /* baby */);
        target.setNoAi(true /* noAi */);
        target.setNoGravity(true /* noGravity */);
        var difficulty = level.getCurrentDifficultyAt(target.blockPosition());
        HumanoidBirthPlan.captureSpawner(target, difficulty, HumanoidTier.TRUE_QI);
        test.assertTrue(level.addFreshEntity(target), "测试猪灵应进世界");
        return target;
    }

    private static void castStatue(GameTestHelper test, Piglin target) {
        var service = TechniqueFabric.service();
        var uuid = target.getUUID();
        var reference = service.learn(uuid, STATUE).stream()
                .filter(entry -> STATUE.equals(entry.technique().getId()))
                .findFirst().orElseThrow().technique();
        var body = service.observe(uuid).orElseThrow().body();
        var request = CastRequest.newBuilder()
                .setBodyId(body.id().value())
                .setCastId(UUID.randomUUID().toString())
                .setTechnique(reference)
                .build();
        var outcome = service.cast(uuid, request);
        test.assertTrue(outcome.getPhase() == CastPhase.WARMUP, "铸金应正式起式 " + outcome.getReason());
    }
}
