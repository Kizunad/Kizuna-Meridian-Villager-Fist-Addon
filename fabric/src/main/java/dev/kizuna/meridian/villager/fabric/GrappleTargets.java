package dev.kizuna.meridian.villager.fabric;

import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 擒的选人：先取施放声明的目标，再取正前方 60° 内最近的一个。两者都要看得见、在身前、可以下手，
 * 而且没被别人擒着或正被抛在空中；不查盾，举着盾也抓得住。
 */
final class GrappleTargets {
    private static final double HALF_CONE_DEGREES = 30;

    private GrappleTargets() {
        // 纯查询。
    }

    static Optional<LivingEntity> find(LivingEntity caster, String declaredId, double reach) {
        // 声明目标在够得着、看得见的身前就用它，否则在前方扇形里找最近的可擒目标。
        Optional<LivingEntity> declared = declared(caster, declaredId)
                .filter(target -> grabbable(caster, target, reach, true /* declared */));
        if (declared.isPresent()) {
            return declared;
        }
        return caster.level().getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(reach),
                        target -> grabbable(caster, target, reach, false /* declared */))
                .stream()
                .min(Comparator.<LivingEntity>comparingDouble(caster::distanceToSqr)
                        .thenComparing(LivingEntity::getStringUUID));
    }

    /**
     * 敌我：施放者是玩家时照原版近战，对玩家看 PvP 开关和队伍友伤，对其余不擒同队的；
     * 施放者是 NPC 时，声明的就是宿主挑定的对手，照擒；没声明的只擒正互相为敌的，不擒同村、同伴和路人。
     */
    static boolean mayGrab(LivingEntity caster, LivingEntity target, boolean declared) {
        if (caster instanceof ServerPlayer player) {
            if (target instanceof Player other) {
                return player.canHarmPlayer(other);
            }
            return !player.isAlliedTo(target);
        }
        if (declared) {
            return true;
        }
        return !caster.isAlliedTo(target) && hostile(caster, target);
    }

    private static boolean grabbable(LivingEntity caster, LivingEntity target, double reach, boolean declared) {
        // 能擒的全部条件；视线最贵，放在最后。
        return eligible(caster, target, reach)
                && inFront(caster, target)
                && !Grapples.heldByOther(target.getUUID(), caster.getUUID())
                && mayGrab(caster, target, declared)
                && caster.hasLineOfSight(target);
    }

    private static boolean hostile(LivingEntity caster, LivingEntity target) {
        // NPC 认作敌人的：它盯着的、盯着它的、刚打过它的。
        if (caster instanceof Mob mob && mob.getTarget() == target) {
            return true;
        }
        if (target instanceof Mob hunter && hunter.getTarget() == caster) {
            return true;
        }
        return caster.getLastHurtByMob() == target;
    }

    private static Optional<LivingEntity> declared(LivingEntity caster, String declaredId) {
        // 声明目标是实体 UUID；空或解析不了就当没有。
        if (declaredId.isEmpty()) {
            return Optional.empty();
        }
        try {
            Entity entity = ((ServerLevel) caster.level()).getEntity(UUID.fromString(declaredId));
            return entity instanceof LivingEntity living ? Optional.of(living) : Optional.empty();
        } catch (IllegalArgumentException malformed) {
            return Optional.empty();
        }
    }

    private static boolean eligible(LivingEntity caster, LivingEntity target, double reach) {
        // 活着、不是自己、不是旁观者和盔甲架，而且在够得着的距离内。
        return target != caster
                && target.isAlive()
                && !target.isSpectator()
                && !(target instanceof ArmorStand)
                && caster.distanceTo(target) <= reach;
    }

    private static boolean inFront(LivingEntity caster, LivingEntity target) {
        // 水平朝向和指向目标的方向夹角不超过 30°。
        Vec3 toTarget = target.position().subtract(caster.position());
        double targetYaw = Math.toDegrees(Math.atan2(-toTarget.x, toTarget.z));
        return Math.abs(Mth.wrapDegrees(targetYaw - caster.getYRot())) <= HALF_CONE_DEGREES;
    }
}
