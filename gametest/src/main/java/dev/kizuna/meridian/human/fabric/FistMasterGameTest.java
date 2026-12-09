package dev.kizuna.meridian.human.fabric;

import dev.kizuna.meridian.humanoid.fabric.FistMasterDutyGameTest;
import static dev.kizuna.meridian.human.fabric.VillagerFistTestPlayer.CENTER;
import static dev.kizuna.meridian.human.fabric.VillagerFistTestPlayer.HEIGHT;

import dev.kizuna.playeranimation.mobs.MobAnimationServer;
import dev.kizuna.playeranimation.protocol.pb.EntityAnimationProtocol.EntityAnimationRequest;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 原版村民大脑：无业村民认领木人桩成为拳师，等级和类型不变；上班时间在桩前循环打桩动作。 */
public final class FistMasterGameTest {
    private static final ResourceKey<VillagerProfession> FIST_MASTER = ResourceKey.create(
            Registries.VILLAGER_PROFESSION, Identifier.parse("meridian_villager:fist_master"));
    private static final ResourceKey<PoiType> FIST_MASTER_SITE = ResourceKey.create(
            Registries.POINT_OF_INTEREST_TYPE, Identifier.parse("meridian_villager:fist_master"));
    private static final Identifier WOODEN_DUMMY = Identifier.parse("meridian_villager:wooden_dummy");
    private static final String ANIMATION = "villager_dummy_drill";
    private static final String GESTURE = "kizuna_players_animation_mobs.gesture.";
    /** 桩在结构一头，村民从另一头走过去认领。 */
    private static final BlockPos POST = new BlockPos(CENTER, HEIGHT, CENTER + 2);
    private static final BlockPos VILLAGER = new BlockPos(CENTER, HEIGHT, CENTER - 2);
    /** 默认空结构 8×8×8 全是空气：在桩脚下铺一层石地板，村民和桩站在同一层，站点范围 1 格才走得到。 */
    private static final int STRUCTURE_SIZE = 8;
    private static final int FLOOR_Y = HEIGHT - 1;
    /** 原版工作行为过了 300 tick 冷却后每次 50% 起手，留足两分钟。 */
    private static final int TIMEOUT_TICKS = 2400;
    /** 原版找工作站点最远看 48 格，清得比它大一圈。 */
    private static final double CLEAR_RADIUS = 64;

    @GameTest(environment = "meridian_villager_test:work_hours", maxTicks = TIMEOUT_TICKS)
    public void unemployedVillagerBecomesAFistMasterAndDrillsAtWork(GameTestHelper context) {
        // 时钟停在 3000（村民日程 2000–9000 是上班）；先确认桩是可认领站点，成为拳师后原版工作行为换成打桩，PA Mobs 记下循环动作。
        floor(context);
        // 别的批次留下的拳师（有职业、没站点、开着 AI）会抢先把这根桩认领走，开场先把附近的生物清掉。
        context.getLevel().getEntitiesOfClass(Mob.class, new AABB(context.absolutePos(POST)).inflate(CLEAR_RADIUS),
                mob -> true).forEach(Entity::discard);
        context.setBlock(POST, BuiltInRegistries.BLOCK.getValue(WOODEN_DUMMY));
        var site = context.getLevel().getPoiManager().getType(context.absolutePos(POST));
        boolean acquirable = site.isPresent() && site.get().is(FIST_MASTER_SITE)
                && site.get().is(PoiTypeTags.ACQUIRABLE_JOB_SITE);
        context.assertTrue(acquirable, "木人桩没有登记成可认领的拳师工作站点：" + site);
        Villager villager = context.spawn(EntityTypes.VILLAGER, VILLAGER);
        VillagerData before = villager.getVillagerData();
        context.assertTrue(before.profession().is(VillagerProfession.NONE), "测试村民一开始就有职业");
        context.succeedWhen(() -> {
            VillagerData data = villager.getVillagerData();
            context.assertTrue(data.profession().is(FIST_MASTER), "村民还没认领木人桩：" + data.profession());
            context.assertTrue(data.level() == before.level(), "成为拳师后等级变了：" + data.level());
            context.assertTrue(data.type().equals(before.type()), "成为拳师后类型变了：" + data.type());
            boolean drilling = MobAnimationServer.snapshot(villager).stream()
                    .anyMatch(FistMasterGameTest::isDrillLoop);
            context.assertTrue(drilling, "上班时间拳师没有循环打桩动作" + whereabouts(context, villager)
                    + FistMasterDutyGameTest.engagement(villager) + FistMasterDutyGameTest.trail(villager));
        });
    }

    @GameTest(maxTicks = 100)
    public void noviceFistMasterSellsTheOuterScrollForCopper(GameTestHelper context) {
        // 走查 4M（12-04）：新人开局只有铜钱，上卷在拳师新手那一级就买得到；熟手（三级）才传中卷，收碎银。
        floor(context);
        sells(context, 1, "meridian_villager:outer_scroll", "meridian_currency:copper_cash", 60);
        sells(context, 3, "meridian_villager:inner_scroll", "meridian_currency:silver_fragment", 3);
        context.succeed();
    }

    private static void sells(GameTestHelper context, int level, String scroll, String price, int count) {
        Villager master = context.spawn(EntityTypes.VILLAGER, VILLAGER);
        master.setNoAi(true /* noAi */);
        var profession = context.getLevel().registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION)
                .getOrThrow(FIST_MASTER);
        master.setVillagerData(master.getVillagerData().withProfession(profession).withLevel(level));
        boolean found = master.getOffers().stream().anyMatch(offer ->
                BuiltInRegistries.ITEM.getKey(offer.getResult().getItem()).toString().equals(scroll)
                        && BuiltInRegistries.ITEM.getKey(offer.getCostA().getItem()).toString().equals(price)
                        && offer.getCostA().getCount() == count);
        context.assertTrue(found, level + " 级拳师没有用 " + count + " 个 " + price + " 卖 " + scroll + "："
                + master.getOffers().stream().map(offer -> offer.getCostA() + "→" + offer.getResult()).toList());
        // 开始交易抱拳招呼，成交卷子时递卷（12-04 动作表）：写给 PA-Mobs 的手势标签，同一刻就在。
        var customer = context.makeMockServerPlayerInLevel();
        master.setTradingPlayer(customer);
        context.assertTrue(master.entityTags().contains(GESTURE + "fist_master_greet"), "开始交易拳师没抱拳招呼");
        var offer = master.getOffers().stream().filter(candidate ->
                BuiltInRegistries.ITEM.getKey(candidate.getResult().getItem()).toString().equals(scroll)).findFirst()
                .orElseThrow();
        master.notifyTrade(offer);
        String handed = level == 1 ? "fist_master_hand_outer" : "fist_master_pass_inner";
        context.assertTrue(master.entityTags().contains(GESTURE + handed), "成交 " + scroll + " 没有递卷的手势");
        master.setTradingPlayer(null);
        context.getLevel().getServer().getPlayerList().remove(customer);
        master.discard();
    }

    private static String whereabouts(GameTestHelper context, Villager villager) {
        // 人在哪、离桩多远、记不记得工作站点、原版现在排的是哪个活动：分得出是走不到桩前，还是到了桩前不开工。
        var post = context.absolutePos(POST);
        var brain = villager.getBrain();
        return "；位置 " + villager.blockPosition() + " 桩 " + post + " 离桩 "
                + String.format("%.2f", Math.sqrt(villager.distanceToSqr(Vec3.atCenterOf(post))))
                + " 着地=" + villager.onGround() + " 记得站点=" + brain.getMemory(MemoryModuleType.JOB_SITE)
                + " 活动=" + brain.getActiveNonCoreActivity() + " 走向=" + brain.getMemory(MemoryModuleType.WALK_TARGET)
                + " 睡着=" + villager.isSleeping();
    }

    private static void floor(GameTestHelper context) {
        // 整个结构底下铺满一层石头。
        for (int x = 0; x < STRUCTURE_SIZE; x++) {
            for (int z = 0; z < STRUCTURE_SIZE; z++) {
                context.setBlock(new BlockPos(x, FLOOR_Y, z), Blocks.STONE);
            }
        }
    }

    private static boolean isDrillLoop(EntityAnimationRequest request) {
        // 打桩动作按循环播放登记。
        return request.hasPlay()
                && request.getPlay().getAnimationId().equals(ANIMATION)
                && request.getPlay().getLoop();
    }
}
