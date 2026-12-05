package dev.kizuna.meridian.villager.fabric;

import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 擒和摔的位置计算：拉到身前、身后落点、过头弧线。只算位置和移动，不管锁和伤害。 */
final class GrappleMotion {
    private static final float HALF_TURN = 180;
    private static final double ARC_CONTROL_WEIGHT = 2;
    /** 二次贝塞尔中间项的系数。 */
    private static final double BEZIER_MIDDLE = 2;
    private static final double LANDING_STEP = 1;
    private static final double HALF = 0.5;
    /** 落点扫描的最小步长，身宽极小的目标也不至于步长为零。 */
    private static final double MIN_LANDING_STEP = 0.05;
    /** 弧线躲天花板时最高点每次往下压的距离。 */
    private static final double APEX_STEP = 0.25;
    /** 查弧线净空时沿弧线取的段数。 */
    private static final int ARC_SAMPLES = 24;

    private GrappleMotion() {
        // 纯计算加一次瞬移。
    }

    static void pull(LivingEntity caster, LivingEntity target, double distance) {
        // 目标放到施放者正前方 distance 处，面朝施放者。
        Vec3 spot = caster.position().add(horizontalForward(caster).scale(distance));
        place(target, spot, caster.getYRot() + HALF_TURN);
    }

    static Vec3 landing(LivingEntity caster, LivingEntity target, double distance) {
        // 从施放者脚下朝身后一小步一小步扫过去，被方块挡住就停在挡住之前的最后一处；第一步就挡住则落在脚边。
        // 步长不超过目标半个身宽，前后两步的碰撞箱首尾相接，栅栏、玻璃板这类薄方块漏不过去。
        Vec3 back = horizontalForward(caster).scale(-1);
        double step = Mth.clamp(target.getBbWidth() * HALF, MIN_LANDING_STEP, LANDING_STEP);
        Vec3 last = caster.position();
        for (double travelled = step; travelled < distance; travelled += step) {
            Vec3 candidate = caster.position().add(back.scale(travelled));
            if (!fits(target, candidate)) {
                return last;
            }
            last = candidate;
        }
        Vec3 full = caster.position().add(back.scale(distance));
        return fits(target, full) ? full : last;
    }

    static Arc throwArc(LivingEntity target, Vec3 start, Vec3 end, Vec3 over, double apexY) {
        // 过头弧线：头顶有天花板时把最高点一档一档往下压，直到整条弧线的碰撞箱都不和方块重叠；
        // 压到两端较高的那一端还不行，就贴着两端走最低的那条，不再往方块里抛。
        double lowest = Math.max(start.y, end.y);
        for (double apex = apexY; apex > lowest; apex -= APEX_STEP) {
            Arc arc = new Arc(start, end, over, apex);
            if (clear(target, arc)) {
                return arc;
            }
        }
        return new Arc(start, end, over, lowest);
    }

    private static boolean clear(LivingEntity target, Arc arc) {
        // 沿弧线取点，每点放下目标的碰撞箱查方块。
        for (int i = 0; i <= ARC_SAMPLES; i++) {
            if (!fits(target, arc(arc, (double) i / ARC_SAMPLES))) {
                return false;
            }
        }
        return true;
    }

    static Vec3 arc(Arc arc, double progress) {
        // 二次贝塞尔：起点、施放者头顶上方的控制点、落点；控制点取 2×最高点减去两端平均高度，正中正好在最高点。
        double ease = Mth.clamp(progress, 0, 1);
        double ends = (arc.start().y + arc.end().y) / 2;
        Vec3 control = new Vec3(arc.over().x, ARC_CONTROL_WEIGHT * arc.apexY() - ends, arc.over().z);
        double rest = 1 - ease;
        Vec3 start = arc.start().scale(rest * rest);
        Vec3 middle = control.scale(BEZIER_MIDDLE * rest * ease);
        Vec3 end = arc.end().scale(ease * ease);
        return start.add(middle).add(end);
    }

    static void place(LivingEntity target, Vec3 spot, float yaw) {
        // 瞬移并清掉速度和摔落距离：玩家走服务端瞬移同步客户端，生物直接改位置。
        ServerLevel level = (ServerLevel) target.level();
        target.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), yaw, target.getXRot(), false /* setCamera */);
        target.setYHeadRot(yaw);
        target.setYBodyRot(yaw);
        target.setDeltaMovement(Vec3.ZERO);
        target.resetFallDistance();
    }

    private static boolean fits(LivingEntity target, Vec3 spot) {
        // 目标的碰撞箱放在这里不和方块重叠。
        return target.level().noCollision(target, target.getDimensions(target.getPose()).makeBoundingBox(spot));
    }

    private static Vec3 horizontalForward(LivingEntity caster) {
        // 施放者水平朝向，忽略俯仰。
        float yaw = caster.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    /** 一段抛物：起点、落点、经过的施放者位置和最高点高度。 */
    record Arc(Vec3 start, Vec3 end, Vec3 over, double apexY) {
    }
}
