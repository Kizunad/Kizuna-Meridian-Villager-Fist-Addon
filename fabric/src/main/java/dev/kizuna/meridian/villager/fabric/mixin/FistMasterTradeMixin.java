package dev.kizuna.meridian.villager.fabric.mixin;

import dev.kizuna.meridian.villager.fabric.FistMasterGestures;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 拳师做买卖时的手势：开始交易抱拳招呼，成交卷子时递卷（见 {@link FistMasterGestures}）。 */
@Mixin(AbstractVillager.class)
abstract class FistMasterTradeMixin {
    @Inject(method = "setTradingPlayer", at = @At("TAIL"))
    private void meridianVillager$greetOnTrade(Player player, CallbackInfo callback) {
        if (player != null) {
            FistMasterGestures.tradingStarted((AbstractVillager) (Object) this);
        }
    }

    @Inject(method = "notifyTrade", at = @At("HEAD"))
    private void meridianVillager$handOverScroll(MerchantOffer offer, CallbackInfo callback) {
        FistMasterGestures.traded((AbstractVillager) (Object) this, offer);
    }
}
