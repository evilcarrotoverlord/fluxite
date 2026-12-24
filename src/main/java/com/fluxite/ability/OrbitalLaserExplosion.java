package com.fluxite.ability;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** The orbital laser's initial impact blast.
 *
 *  <p>This used to be a hand-rolled sphere: iterate every cell within the radius, apply a custom
 *  hardness-scaled damage figure and call {@code destroyBlock} on each. It carved a geometrically
 *  perfect crater with no explosion presentation at all - no flash, no smoke, no boom, no fire -
 *  which is why it read as "the laser quietly deleted a sphere" rather than as an impact.
 *
 *  <p>It is now a real explosion, driven through {@link ServerLevel#explode}, with the firer as
 *  the exploder and {@link Level.ExplosionInteraction#TNT} so blocks break and drop their items
 *  exactly as they would around a lit charge. That buys three things a hand-rolled loop could not:
 *
 *  <ul>
 *  <li>Real presentation - particles, sound and the irregular, ray-cast crater shape that makes an
 *      explosion look like an explosion rather than a boolean cutout.
 *  <li>Player attribution. Passing the shooter as the exploder is what lets a claim system see
 *      who did it. The old loop asked about chunk claims per block by hand; a real explosion goes
 *      through the normal path, so protection mods apply their own rules and it falls out for free.
 *  <li>Correct interaction with everything else - mob damage, block entities, the drop merger and
 *      the block update cascade all behave, because this is the ordinary explosion path.
 *  </ul>
 *
 *  <p><b>Behaviour change worth knowing:</b> blast damage is now decided by vanilla's blast
 *  <em>resistance</em>, not the laser's hardness ceiling. That means tough blocks survive a blast
 * that the old rule would have chewed through - obsidian, for instance, which is what TNT does
 * too. The beam's own boring is unaffected: that is
 *  {@link OrbitalLaserBlockDestroyer}, a separate code path that still uses the laser's hardness
 *  rules. So the impact opens the crater and the beam then digs through it. */
public final class OrbitalLaserExplosion {

    /** How far out the four corner-filling charges sit, as a fraction of the blast power.
     *
     *  <p>The crater's outer radius ends up roughly {@code power + offset}. At 0.5 the charges sit
     *  halfway to the surface and the crater reached 1.5x the power, which was too much; 0.35 keeps
     *  the sideways reach that rounds the corners while pulling the edge back in. One number, so the
     *  spread is tunable without touching the loop. */
    private static final float OFFSET_FRACTION = 0.35F;

    private OrbitalLaserExplosion() {}

    /** Detonates the impact blast at {@code centre}.
     *
     *  @param power blast radius of the central charge; the caller derives this from the shot's
     *               width via {@link OrbitalLaserAbility#impactPower}.
     *  @param owner the firer, used as the explosion's source so the blast is attributed to them.
     *               Null when the shot has no known owner, in which case it is unattributed.
     *  @param destruction true for a boring shot, false for a damage-only one. Damage-only keeps the
     *                     blast - it still hurts whatever is standing there - but leaves the terrain
     *                     alone, which is the whole point of having the two modes. */
    public static void detonate(ServerLevel level, Vec3 centre, float power, UUID owner,
                                boolean destruction, OrbitalLaserResidue.Collector residue) {
        if (power <= 0.0F) return;

        Entity firer = owner == null ? null
                : level.getServer().getPlayerList().getPlayer(owner);
        if (firer != null && firer.isSpectator()) return;

        // TNT interaction: break blocks and drop their items, as a lit charge would. NONE leaves
        // the world untouched while still applying the full entity damage, particles and sound -
        // which is what a destruction shot must not do and a damage-only shot must.
        Level.ExplosionInteraction interaction = destruction
                ? Level.ExplosionInteraction.TNT
                : Level.ExplosionInteraction.NONE;

        // With residue on, the blast's drops go into the shot's crystal instead of spawning as
        // entities; the marker covers exactly the five synchronous explosions below.
        if (residue != null && destruction) OrbitalLaserResidue.beginBlast(residue, firer);
        try {
            blastAll(level, firer, centre, power, destruction, interaction);
        } finally {
            OrbitalLaserResidue.endBlast();
        }
    }

    private static void blastAll(ServerLevel level, Entity firer, Vec3 centre, float power,
                                 boolean destruction, Level.ExplosionInteraction interaction) {
        blast(level, firer, centre, power, destruction, interaction);

        // Four half-power charges, each pulled in toward the centre rather than sitting halfway out
        // to the surface.
        //
        // A single explosion walks an axis-aligned cube of candidate blocks, so its crater comes out
        // noticeably square - flat faces of removed blocks stack into straight walls. Pushing
        // half-power blasts out along +/-X and +/-Z fills the corners that the central blast leaves
        // behind, because each reaches sideways past the middle one's edge, and their union reads
        // round. Four rather than six: an up/down pair would only deepen an already-open hole and
        // would not touch the rim that reads as square.
        float half = power * 0.5F;
        float offset = power * OFFSET_FRACTION;
        for (int axis = 0; axis < 2; axis++) {
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 delta = axis == 0
                        ? new Vec3(sign * offset, 0.0D, 0.0D)
                        : new Vec3(0.0D, 0.0D, sign * offset);
                blast(level, firer, centre.add(delta), half, destruction, interaction);
            }
        }
    }

    private static void blast(ServerLevel level, Entity firer, Vec3 at, float power,
                              boolean destruction, Level.ExplosionInteraction interaction) {
        // Fire only matters when blocks are being destroyed; with NONE nothing is placed anyway.
        level.explode(firer, at.x, at.y, at.z, power, destruction, interaction);
    }
}
