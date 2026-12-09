package dev.kizuna.meridian.villager.fabric;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.trading.MerchantOffer;

/**
 * 拳师做买卖时的手势（12-04 动作表，剪辑由 opus-npc-acts 做）：打开交易时抱拳招呼；卖出上卷时从袖里抽出卷子双手递，
 * 传中卷时凑近塞到对方手里。只写 PA-Mobs 的手势标签（本仓不引用那边的类），剪辑到之前什么也不播，不借别的剪辑。
 */
public final class FistMasterGestures {
    static final String PREFIX = "kizuna_players_animation_mobs.gesture.";
    public static final String GREET = "fist_master_greet";
    public static final String HAND_OUTER = "fist_master_hand_outer";
    public static final String PASS_INNER = "fist_master_pass_inner";
    private static final String OUTER_SCROLL = VillagerFistFabric.id("outer_scroll").toString();
    private static final String INNER_SCROLL = VillagerFistFabric.id("inner_scroll").toString();

    private FistMasterGestures() { }

    /** 交易界面打开（有人开始和他做买卖）。 */
    public static void tradingStarted(AbstractVillager merchant) {
        if (merchant instanceof Villager villager && !villager.level().isClientSide() && FistMasterProfession.is(villager)) {
            villager.addTag(PREFIX + GREET);
        }
    }

    /** 成交一笔：卷子是他亲手递出去的。 */
    public static void traded(AbstractVillager merchant, MerchantOffer offer) {
        if (!(merchant instanceof Villager villager) || villager.level().isClientSide() || !FistMasterProfession.is(villager)) {
            return;
        }
        String item = BuiltInRegistries.ITEM.getKey(offer.getResult().getItem()).toString();
        if (item.equals(OUTER_SCROLL)) {
            villager.addTag(PREFIX + HAND_OUTER);
        } else if (item.equals(INNER_SCROLL)) {
            villager.addTag(PREFIX + PASS_INNER);
        }
    }
}
