package dev.court;

import static dev.court.Law.*;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Items;

final class Procession {
  static final String[] JUDGES = {"Клюев • строгий", "Клюев • милосердный", "Клюев • педант"};
  static final String[] BENCH = {
    "«Рецидив? Прибавлю четверть к наказанию!»",
    "«Скидка за честность. Четверть срока долой!»",
    "«Каждую печать проверить. Даже на морковке!»"
  };

  static void reset(CompoundTag d, int judge) {
    for (String key :
        new String[] {
          "stage",
          "appeal",
          "source",
          "detail",
          "answer",
          "votes",
          "reason",
          "voteMask",
          "ruling",
          "deliberation",
          "deadline",
          "fraud"
        }) d.remove(key);
    d.putInt("judge", judge);
  }

  static int scale(CompoundTag d, int base, boolean admit) {
    int amount =
        Verdict.adjust(base, d.getInt("severity"), d.getInt("judge"), d.getInt("repeat"), admit);
    return d.getBoolean("credit") ? Math.max(1, amount - Math.max(1, amount / 10)) : amount;
  }

  static int step(Law law, ServerPlayer p, String id) {
    var d = data(p);
    int stage = d.getInt("stage"), mode = d.getInt("mode");
    if (stage == 0 && id.equals("begin")) d.putInt("stage", 1);
    else if (stage == 1 && id.equals("look") && !d.getBoolean("looked"))
      return Jury.investigate(p, id);
    else if (stage == 1 && id.equals("witness") && d.getBoolean("looked")) d.putInt("stage", 2);
    else if (stage == 2 && (id.equals("source") || id.equals("detail")) && !d.getBoolean(id)) {
      d.putBoolean(id, true);
      if (!d.getBoolean("asked")) return Jury.investigate(p, "ask");
      Actors.question(p, true);
    } else if (stage == 2
        && id.equals("defend")
        && (d.getBoolean("source") || d.getBoolean("detail"))) d.putInt("stage", 3);
    else if (stage == 3) {
      if (!java.util.Set.of("object", "evidence", "lawyer", "admit", "peace", "accident")
          .contains(id)) return 0;
      if (id.equals("peace") && mode != 2
          || id.equals("admit") && mode == 2
          || id.equals("lawyer") && mode != 0
          || id.equals("accident") && d.getCompound("facts").getInt("hits") == 0) return 0;
      if (id.equals("lawyer") && !take(p, Items.EMERALD, Jury.fee(d.getInt("rep")))) {
        say(p, "Не хватает изумрудов.");
        present(p);
        return 0;
      }
      boolean fraud = id.equals("lawyer") && p.getRandom().nextInt(5) == 0;
      d.putString("answer", id);
      d.putBoolean("ruling", Jury.decide(p, id, fraud));
      d.putInt("stage", 4);
      d.putInt("deliberation", id.equals("admit") || id.equals("peace") ? 22 : 96);
      sound(p, SoundEvents.BELL_BLOCK);
      p.displayClientMessage(
          Component.literal(
              "§6"
                  + (id.equals("admit") || id.equals("peace")
                      ? "Судья готовит решение"
                      : "Присяжные совещаются…")),
          true);
      return 1;
    } else if (stage == 5 && id.equals("appeal") && canAppeal(d)) {
      d.putBoolean("appeal", true);
      d.putInt("stage", 1);
      d.putInt("judge", (d.getInt("judge") + 1) % 3);
      d.putBoolean("nap", false);
      d.remove("answer");
      d.remove("deadline");
      say(p, "Апелляция принята. Другая смена судьи, те же улики. Соню разбудили.");
    } else if (stage == 5 && id.equals("accept")) return law.conclude(p);
    else return 0;
    sound(p, SoundEvents.BOOK_PAGE_TURN);
    present(p);
    return 1;
  }

  static boolean canAppeal(CompoundTag d) {
    return !d.getBoolean("appeal")
        && !d.getBoolean("ruling")
        && !d.getString("answer").equals("peace")
        && !d.getString("answer").equals("admit");
  }

  static void tick(Law law, ServerPlayer p) {
    var d = data(p);
    if (d.getInt("stage") == 5) {
      if (p.level().getGameTime() >= d.getLong("deadline")) law.conclude(p);
      return;
    }
    if (d.getInt("stage") != 4) return;
    int t = d.getInt("deliberation") - 1;
    d.putInt("deliberation", t);
    if (t <= 0) {
      d.putInt("stage", 5);
      d.putLong("deadline", p.level().getGameTime() + 1200);
      sound(p, SoundEvents.WOOD_HIT);
      present(p);
      return;
    }
    if (t % 20 != 0 || d.getString("votes").isEmpty()) return;
    int index = 4 - t / 20;
    if (index < 0 || index >= 4) return;
    String name = Jury.NAMES[index];
    boolean yes = (d.getInt("voteMask") & (1 << index)) != 0,
        nap = index == 3 && d.getBoolean("nap");
    var line =
        Component.literal(
            "§6" + name + " §f» " + (nap ? "Хр-р-р…" : yes ? "§aЗа защиту!" : "§cЗа обвинение!"));
    p.displayClientMessage(line, true);
    p.sendSystemMessage(line);
    sound(
        p,
        nap
            ? SoundEvents.VILLAGER_AMBIENT
            : yes ? SoundEvents.VILLAGER_YES : SoundEvents.VILLAGER_NO);
    for (var v :
        p.level()
            .getEntitiesOfClass(
                Villager.class,
                p.getBoundingBox().inflate(10),
                a -> a.getTags().contains("juror") && a.getName().getString().equals(name))) {
      Actors.focus(v, p, 35);
      p.serverLevel()
          .sendParticles(
              nap
                  ? ParticleTypes.CLOUD
                  : yes ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.ANGRY_VILLAGER,
              v.getX(),
              v.getY() + 2.1,
              v.getZ(),
              6,
              .2,
              .1,
              .2,
              0);
    }
  }
}
