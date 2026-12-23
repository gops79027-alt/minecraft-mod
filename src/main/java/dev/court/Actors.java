package dev.court;

import static dev.court.Law.*;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

final class Actors {
  static Villager post(ServerLevel l, BlockPos a, String name, String role) {
    Villager v = EntityType.VILLAGER.create(l);
    v.moveTo(a.getX() + .5, a.getY(), a.getZ() + .5, 0, 0);
    v.setCustomName(Component.literal(name));
    v.addTag(role);
    if (!role.equals("mayor") && !role.equals("inmate")) v.addTag("court_staff");
    // Run the courthouse schedule instead of vanilla job-site and breeding goals.
    v.setNoAi(true);
    v.setPersistenceRequired();
    v.getPersistentData().putLong("bench", a.asLong());
    l.addFreshEntity(v);
    return v;
  }

  static String role(Villager v) {
    if (!v.hasCustomName()) return "";
    String name = v.getCustomName().getString();
    if (name.startsWith("Судья ")) return "judge";
    if (name.startsWith("Прокурор ")) return "prosecutor";
    if (name.startsWith("Адвокат ")) return "counsel";
    if (name.startsWith("Мэр ")) return "mayor";
    if (name.startsWith("Заключённый №")) return "inmate";
    for (String n : Jury.NAMES) if (n.equals(name)) return "juror";
    return "";
  }

  static void speak(ServerPlayer p, Villager v) {
    String name = v.getName().getString();
    String line =
        switch (name) {
          case "Строгий" -> "Возражения без допроса в протокол не внесу.";
          case "Добряк" -> "Пусть каждый получит второй шанс. Даже лиса.";
          case "Соня" -> "Разбудите меня на слове «оправдан».";
          case "Скептик" -> "А попугай сам это видел?";
          default ->
              switch (role(v)) {
                case "judge" -> "Прошу тишины. Особенно на насесте.";
                case "counsel" -> "Выслушайте свидетеля, потом проверьте печать.";
                case "inmate" -> "Сдай землю на клумбу. Пять секунд как не бывало!";
                case "mayor" -> "Всё по закону. Закон я дописал за завтраком.";
                default -> "У меня три улики. Две я съел по дороге.";
              };
        };
    say(p, name + " » " + line);
    sound(p, SoundEvents.VILLAGER_AMBIENT);
    focus(v, p, 80);
  }

  static void focus(Villager v, LivingEntity target, int ticks) {
    v.getPersistentData().putInt("attention", target.getId());
    v.getPersistentData().putLong("until", v.level().getGameTime() + ticks);
  }

  static void question(ServerPlayer p, boolean ask) {
    for (var v :
        p.level()
            .getEntitiesOfClass(
                Villager.class,
                p.getBoundingBox().inflate(13),
                v -> v.getTags().contains("court_staff"))) {
      focus(v, p, 65);
      if (v.getTags().contains(ask ? "prosecutor" : "counsel")) v.setUnhappyCounter(35);
    }
  }

  static void respond(ServerPlayer p, boolean win) {
    for (var v :
        p.level()
            .getEntitiesOfClass(
                Villager.class,
                p.getBoundingBox().inflate(13),
                v -> v.getTags().contains("court_staff"))) {
      focus(v, p, 80);
      if (v.getTags().contains("judge")) v.playSound(SoundEvents.WOOD_HIT, 1, .7f);
      if (v.getTags().contains(win ? "counsel" : "prosecutor"))
        v.level().broadcastEntityEvent(v, (byte) 14);
    }
  }

  static void call(ServerPlayer p) {
    if (p.getPersistentData().contains("courtIntro")) return;
    p.getPersistentData().putInt("courtIntro", 60);
    data(p).putLong("hearingUntil", p.level().getGameTime() + 80);
    sound(p, SoundEvents.BELL_BLOCK);
    p.displayClientMessage(
        Component.literal("§6Встать! Суд идёт. Дело № " + data(p).getInt("file")), true);
    question(p, true);
  }

  @SubscribeEvent
  public void opening(net.minecraftforge.event.TickEvent.PlayerTickEvent e) {
    if (e.phase != net.minecraftforge.event.TickEvent.Phase.END
        || !(e.player instanceof ServerPlayer p)) return;
    var state = p.getPersistentData();
    if (!state.contains("courtIntro")) return;
    int left = state.getInt("courtIntro") - 1;
    if (!p.isAlive()
        || p.isSpectator()
        || data(p).getInt("jail") > 0
        || data(p).getInt("mode") == 0 && data(p).getInt("stars") == 0) {
      state.remove("courtIntro");
      return;
    }
    state.putInt("courtIntro", left);
    if (left == 34) {
      p.displayClientMessage(
          Component.literal("§eПрокурор Буряк: §f" + CRIMES[data(p).getInt("crime")]), true);
      sound(p, SoundEvents.VILLAGER_NO);
    }
    if (left <= 0) {
      sound(p, SoundEvents.WOOD_HIT);
      present(p);
    }
  }

  @SubscribeEvent
  public void update(LivingEvent.LivingTickEvent e) {
    if (!(e.getEntity() instanceof Villager v)
        || !(v.level() instanceof ServerLevel l)
        || !v.isNoAi()) return;
    if (!v.getTags().contains("court_staff")
        && !v.getTags().contains("inmate")
        && !v.getTags().contains("mayor")) return;
    var d = v.getPersistentData();
    if (!d.contains("bench")) {
      d.putLong("bench", v.blockPosition().asLong());
      if (v.getTags().contains("inmate")) d.putLong("cell", v.blockPosition().west(4).asLong());
      if (v.getTags().contains("court_staff") && !role(v).isEmpty()) v.addTag(role(v));
    }
    long time = l.getGameTime(), day = l.getDayTime() % 24000;
    int offset = v.tickCount + v.getId() * 13;
    boolean attentive = time < d.getLong("until");
    if (offset % 40 == 0 && !attentive) {
      var visitor = l.getNearestPlayer(v, 6);
      if (visitor != null && v.hasLineOfSight(visitor)) focus(v, visitor, 42);
      else if (offset % 160 == 0 && day < 12500) {
        var peers =
            l.getEntitiesOfClass(
                Villager.class,
                v.getBoundingBox().inflate(4),
                a -> a != v && a.getTags().contains("court_staff"));
        if (!peers.isEmpty()) {
          var other = peers.get(l.random.nextInt(peers.size()));
          focus(v, other, 50);
          focus(other, v, 36);
          if (l.random.nextInt(8) == 0) v.playSound(SoundEvents.VILLAGER_AMBIENT, .35f, 1);
        }
      }
    }
    boolean asleep =
        !attentive
            && (day >= 13000 && day < 23000
                || offset % 340 < 70 && v.getName().getString().equals("Соня"));
    BlockPos home = BlockPos.of(d.getLong("bench"));
    if (offset % 4 == 0) {
      var target = attentive ? l.getEntity(d.getInt("attention")) : null;
      double dx = target == null ? Math.sin(offset * .028) * .5 : target.getX() - v.getX();
      double dz = target == null ? 1 : target.getZ() - v.getZ();
      float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
      v.setYRot(Mth.approachDegrees(v.getYRot(), yaw, 16));
      v.setYHeadRot(Mth.approachDegrees(v.getYHeadRot(), yaw, 32));
      v.setXRot(asleep ? 33 : attentive ? (float) Math.sin(offset * .23) * 7 : day < 6000 ? 12 : 0);
    }
    if (offset % 2 != 0 || !l.hasChunkAt(home) || v.distanceToSqr(Vec3.atBottomCenterOf(home)) > 36)
      return;
    double span = v.getTags().contains("inmate") ? .78 : v.getTags().contains("juror") ? .16 : .52;
    double shift = attentive || asleep ? 0 : ((offset / 108) % 3 - 1) * span;
    double x = home.getX() + .5 + shift - v.getX(), z = home.getZ() + .5 - v.getZ();
    Vec3 step = new Vec3(Mth.clamp(x, -.075, .075), 0, Mth.clamp(z, -.075, .075));
    if (step.lengthSqr() > .0004
        && l.noCollision(v, v.getBoundingBox().move(step))
        && !l.getBlockState(v.blockPosition().below()).isAir()) v.move(MoverType.SELF, step);
  }
}
