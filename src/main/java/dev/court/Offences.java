package dev.court;

import static dev.court.Law.*;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.eventbus.api.*;

final class Offences {
  final Law law;

  Offences(Law law) {
    this.law = law;
  }

  static boolean protectedFight(ServerPlayer p, Mob m) {
    var history = p.getPersistentData();
    return history.hasUUID("aggressor")
        && m.getUUID().equals(history.getUUID("aggressor"))
        && history.getLong("defendUntil") >= p.level().getGameTime();
  }

  static boolean seen(ServerPlayer p, Mob m) {
    return !p.level()
        .getEntitiesOfClass(
            Villager.class,
            m.getBoundingBox().inflate(20),
            v -> v != m && v.isAlive() && v.hasLineOfSight(p))
        .isEmpty();
  }

  void record(ServerPlayer p, Mob m, int crime, boolean accidental, int hits) {
    boolean witness = seen(p, m);
    var facts = new CompoundTag();
    facts.putString(
        "mob",
        net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(m.getType()).toString());
    facts.putBoolean("seen", witness);
    facts.putBoolean("indirect", accidental);
    facts.putInt("hits", hits);
    facts.putBoolean("hostile", m instanceof net.minecraft.world.entity.monster.Enemy);
    law.report(p, crime, m.blockPosition(), facts);
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public void hurt(LivingDamageEvent e) {
    if (e.getAmount() <= 0) return;
    if (e.getEntity() instanceof ServerPlayer p && e.getSource().getEntity() instanceof Mob m) {
      p.getPersistentData().putUUID("aggressor", m.getUUID());
      p.getPersistentData().putLong("defendUntil", p.level().getGameTime() + 300);
    }
    if (!(e.getEntity() instanceof Mob m)
        || !(e.getSource().getEntity() instanceof ServerPlayer p)
        || p.isCreative()
        || p.isSpectator()) return;
    var log = m.getPersistentData();
    long now = p.level().getGameTime();
    boolean same =
        log.hasUUID("courtAttacker")
            && p.getUUID().equals(log.getUUID("courtAttacker"))
            && now - log.getLong("courtHit") < 300;
    if (!same) {
      log.putUUID("courtAttacker", p.getUUID());
      log.putInt("courtBlows", 0);
      log.putBoolean("courtDefensive", m.getTarget() == p || protectedFight(p, m));
    }
    int n = log.getInt("courtBlows") + 1;
    log.putInt("courtBlows", n);
    log.putLong("courtHit", now);
    boolean indirect = e.getSource().getDirectEntity() != p || e.getAmount() <= 1;
    log.putBoolean("courtAccident", indirect && n == 1);
    if (log.getBoolean("courtDefensive") || e.getAmount() >= m.getHealth()) return;
    if (n == 1 && indirect) {
      say(p, "Случайный урон? Пристав ограничился предупреждением.");
      return;
    }
    if (n <= 3 || n % 4 == 0) record(p, m, n >= 3 ? 13 : 11, false, n);
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public void death(LivingDeathEvent e) {
    if (!(e.getEntity() instanceof Mob m) || !(e.getSource().getEntity() instanceof ServerPlayer p))
      return;
    var d = m.getPersistentData();
    boolean tracked =
        d.hasUUID("courtAttacker")
            && p.getUUID().equals(d.getUUID("courtAttacker"))
            && p.level().getGameTime() - d.getLong("courtHit") < 300;
    if (tracked ? d.getBoolean("courtDefensive") : protectedFight(p, m) || m.getTarget() == p)
      return;
    record(
        p,
        m,
        m instanceof Chicken ? 0 : 12,
        tracked ? d.getBoolean("courtAccident") : e.getSource().getDirectEntity() != p,
        tracked ? d.getInt("courtBlows") : 1);
  }

  void transport(ServerPlayer p) {
    if (p.isCreative() || p.isSpectator()) return;
    for (var m :
        p.level()
            .getEntitiesOfClass(
                Mob.class,
                p.getBoundingBox().inflate(12),
                v ->
                    v.getLeashHolder() == p
                        || p.getVehicle() instanceof Boat
                            && v.getVehicle() == p.getVehicle()
                            && p.getVehicle().getControllingPassenger() == p)) {
      if (m instanceof TamableAnimal t && t.isOwnedBy(p)) continue;
      var d = m.getPersistentData();
      long now = p.level().getGameTime();
      if (!d.hasUUID("carrier")
          || !d.getUUID("carrier").equals(p.getUUID())
          || now - d.getLong("carried") > 35) {
        d.putUUID("carrier", p.getUUID());
        d.putLong("startTrip", m.blockPosition().asLong());
        d.putBoolean("abducted", false);
      }
      d.putLong("carried", now);
      if (!d.getBoolean("abducted")
          && !BlockPos.of(d.getLong("startTrip")).closerThan(m.blockPosition(), 12)) {
        d.putBoolean("abducted", true);
        record(p, m, 14, false, 0);
      }
    }
  }
}
