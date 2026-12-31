package de.erethon.aether.creature.boss;

import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

/** What the porcelain figures of Strix can do. The animations are made for exactly these ticks. */
final class StrixPorcelainMoves {

    // Distances are for models of the normal size. The guardians have it, and the gladiators are 1.2 times as large.

    // -- Both guardians

    /** Frame in which a piece breaks off, and the length of that. */
    static final int BREAKS_AT = 6;
    private static final int BREAK_TICKS = 30;
    private static final int KNEELS = 80;

    /** The moment in which it loses a piece. It cannot do anything else then. */
    private static BossMove breaks() {
        return BossMove.of("break", BREAK_TICKS, 0, 0, 0).often(0).opening();
    }

    /** The names of the bones say with which piece they go: break1_ or break2_. */
    static boolean isLost(String bone, int pieces) {
        for (int piece = 1; piece <= pieces; piece++) if (bone.startsWith("break" + piece + "_")) return true;
        return false;
    }

    // -- The bailiff

    static final int CHARGE_FROM = 24;
    static final int CHARGE_UNTIL = 40;
    /** Blocks per tick. Together with his shoulder he comes 12 blocks far. */
    private static final double CHARGE_SPEED = 0.6;
    private static final double SHOULDER = 2.4;
    /** How far the back of his hand reaches. */
    static final double HAND = 4.5;

    static final BossForm BAILIFF = BossForm.of("strix_bailiff",
                    BossMove.of("fist", 64, 0, 5.4, 16, Strike.circle(28, 3.5, 2.5, 0.4)).often(3),
                    BossMove.of("charge", 80, 5.5, 12, 20, Strike.line(CHARGE_UNTIL, SHOULDER, 3, 0.45))
                            .dash(CHARGE_FROM, CHARGE_UNTIL, CHARGE_SPEED).tramples().often(3).rests(160),
                    // Who gets it and when is up to StrixBailiff.
                    BossMove.of("backhand", 50, 0, HAND, 12, Strike.sweep(22, HAND, 200, 0.3)).often(0).rests(110),
                    breaks())
            .walks(1, 3, 10).pauses(20).staggers(KNEELS).sounds("minecraft:entity.iron_golem.attack", "minecraft:block.decorated_pot.hit");

    // -- The figurine

    /** The shards leave her hands in that frame. */
    static final int THROWS_AT = 28;
    static final int THROW_AIMS = 17;
    static final double LANE = 12;
    static final double LANE_WIDTH = 1.8;
    static final double SHARD_DAMAGE = 0.3;
    /** Whoever is closer than that has got hold of her. */
    static final double HELD = 4.4;

    static final BossForm FIGURINE = BossForm.of("strix_figurine",
                    // The two outer lanes come from StrixFigurine.
                    BossMove.of("fan", 60, HELD, 13, THROW_AIMS, Strike.line(THROWS_AT, LANE, LANE_WIDTH, SHARD_DAMAGE)),
                    BossMove.of("spin", 56, 0, HELD, 0, Strike.circle(28, 4, 0, 0.35)),
                    breaks())
            .walks(1, 8, 9).pauses(22).staggers(KNEELS).sounds("minecraft:entity.player.attack.sweep", "minecraft:block.glass.break");

    // -- The murmillo

    static final int BASH_AT = 22;
    private static final int BASH_FROM = 13;
    /** He pushes forward behind his shield, or nobody would have to be afraid of him who only walks backwards. */
    private static final double BASH_SPEED = 0.16;
    private static final double BASH_PUSH = 0.9;
    private static final int GLADIATOR_KNEELS = 60;
    /** How often a gladiator attacks a second time without a pause. */
    static final double SECOND_ATTACK = 0.6;

    static final int RUSH_FROM = 20;
    static final int RUSH_AT = 34;
    /** Whoever steps aside later than that is not followed any more. */
    private static final int RUSH_AIMS = 16;
    /** Blocks per tick. Together with his shield he comes less than eight blocks far in the game. */
    private static final double RUSH_SPEED = 0.385;
    private static final double RUSH_SHIELD = 1.2;
    private static final double RUSH_PUSH = 0.9;
    /** He slips if he has run into nobody, and has caught himself in the last frame. */
    static final int RUSH_SLIPS = 40;
    static final int RUSH_TICKS = 70;

    /** The shield stands in the sand in front of him. */
    static final int GUARD_FROM = 10;
    static final int GUARD_UNTIL = 60;
    /** Opening in degrees that it covers. */
    private static final double GUARD_COVERS = 150;

    /** @return whether the shield is between the murmillo and that place, seen from him */
    static boolean isCovered(@NotNull Vector facing, double x, double z) {
        Vector way = new Vector(x, 0, z);
        return way.lengthSquared() < 1e-6 || Math.toDegrees(way.angle(facing)) <= GUARD_COVERS / 2;
    }

    static final BossForm MURMILLO = BossForm.of("strix_murmillo",
                    BossMove.of("bash", 50, 1.5, 4.2, 10, new Strike(BASH_AT, Strike.Shape.SWEEP, 2.5, 120, 0, 0.25, BASH_PUSH))
                            .dash(BASH_FROM, BASH_AT, BASH_SPEED).rests(110).then(36, "thrust", "slash"),
                    BossMove.of("thrust", 40, 0, 3.1, 5, Strike.line(16, 3, 1.6, 0.2)).often(3).then(28, "slash"),
                    BossMove.of("slash", 60, 0, 3, 16, Strike.sweep(28, 3, 160, 0.35)).then(44, "thrust"),
                    BossMove.of("rush", RUSH_TICKS, 3.4, 6.4, RUSH_AIMS, new Strike(RUSH_AT, Strike.Shape.LINE, RUSH_SHIELD, 2.2, 0, 0.4, RUSH_PUSH))
                            .dash(RUSH_FROM, RUSH_AT, RUSH_SPEED).tramples().often(3).rests(170),
                    // What bounces off meanwhile is up to StrixMurmillo.
                    BossMove.of("guard", 80, 0, 4, GUARD_FROM, Strike.sweep(68, 3.3, 200, 0.367)).often(1.5).rests(240))
            .walks(1, 2.1, 11).pauses(10).staggers(GLADIATOR_KNEELS).sounds("minecraft:entity.player.attack.sweep", "minecraft:block.decorated_pot.hit");

    // -- The retiarius

    /** The net leaves his hand, and lies on the ground. */
    static final int NET_THROWS = 30;
    static final int NET_AT = 36;
    /** From then on he does not follow anybody. */
    static final int NET_AIMS = 24;
    static final int NET_TICKS = 60;
    /** It falls that far in front of him. */
    static final double NET_AHEAD = 4.5;
    private static final double NET_RADIUS = 1.7;
    private static final double NET_DAMAGE = 0.1;
    /** How long it holds somebody. They have to be free again some time before the thrust lands. */
    static final int HOLD_TICKS = 38;
    static final int LONG_THRUST_AT = 28;
    /** The trident leaves his hand, and he does not aim any more some time before that. */
    static final int HURL_AT = 26;
    private static final int HURL_AIMS = 16;
    /** From then on he hauls it in on its rope and has nothing to defend himself with. */
    static final int HURL_HAULS = 30;
    static final int HURL_ARMED = 56;
    /** The net hangs down behind his arm, so it passes over whoever stands right in front of him. */
    static final int NET_WHIRLS = 30;
    static final double NET_SAFE = 2;

    static final BossForm RETIARIUS = BossForm.of("strix_retiarius",
                    BossMove.of("thrust", 56, 2.4, 5.2, 16, Strike.line(LONG_THRUST_AT, 5, 1.6, 0.35)).often(3).then(42, "sweep"),
                    // The thrust begins in its last frame, but only if it has caught somebody.
                    BossMove.of("net", NET_TICKS, 3, 6.4, NET_AIMS, new Strike(NET_AT, Strike.Shape.CIRCLE, NET_RADIUS, 0, NET_AHEAD, NET_DAMAGE, 0))
                            .often(3).rests(220).then(NET_TICKS - 1, "thrust"),
                    BossMove.of("sweep", 54, 0, 4.2, 12, Strike.sweep(24, 4.2, 180, 0.28)).then(40, "thrust"),
                    BossMove.of("hurl", 64, 3, 6.6, HURL_AIMS, Strike.line(HURL_AT, 6.6, 1.4, 0.4)).often(2.5).rests(150),
                    BossMove.of("whirl", 66, NET_SAFE, 6, 0, Strike.ring(NET_WHIRLS, NET_SAFE, 5.8, 0.333)).rests(180))
            .walks(1, 3.7, 11).pauses(10).staggers(GLADIATOR_KNEELS).sounds("minecraft:entity.player.attack.sweep", "minecraft:item.trident.hit");

    private StrixPorcelainMoves() {
    }
}
