package dev.court;

import static dev.court.Law.*;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.*;

final class Jury {
  static final String[] NAMES = {"Строгий", "Добряк", "Скептик", "Соня"};
  static final String[] VOICES = {"Житель", "Попугай", "Овца", "Курица"};
  static final String[] CLUES = {
    "Протокол с печатью", "Орудие: варёная морковь", "Снимок с фермы", "Подписанный акт"
  };
  static final String[] DETAILS = {
    "Чернила свежие. Печать настоящая.",
    "На ней следы зубов прокурора.",
    "Дата снимка — завтра. Подделка!",
    "Подпись заверена нотариусом."
  };

  static void prepare(ServerPlayer p, int mode) {
    var d = data(p);
    var r = p.getRandom();
    d.putInt("mode", mode);
    d.putInt("clue", r.nextInt(4));
    d.putBoolean("asked", false);
    d.putBoolean("looked", false);
    d.putBoolean("nap", r.nextBoolean());
    int who = r.nextInt(4);
    var box = p.getBoundingBox().inflate(12);
    if (!p.level().getEntitiesOfClass(Parrot.class, box).isEmpty()) who = 1;
    else if (!p.level().getEntitiesOfClass(Sheep.class, box).isEmpty()) who = 2;
    else if (!p.level().getEntitiesOfClass(Chicken.class, box).isEmpty()) who = 3;
    d.putInt("who", who);
    int crime = d.getInt("crime");
    int words = d.getInt("witness");
    if (who == 1 && d.contains("heard")) words = d.getInt("heard");
    if (who == 2) words = (crime + 1 + r.nextInt(5)) % 6;
    d.putInt("heard", crime);
    d.putInt("witness", words);
  }

  static int start(ServerPlayer p, boolean dragon, boolean test) {
    var d = data(p);
    if (d.getInt("mode") != 0 || d.getInt("stars") != 0 || d.getInt("jail") > 0) {
      say(p, "Сначала завершите текущее дело.");
      return 0;
    }
    if (!test) {
      if (dragon) {
        if (p.level().dimension() != net.minecraft.world.level.Level.END || d.getBoolean("final")) {
          say(p, "Высший суд заседает в Крае один раз.");
          return 0;
        }
      } else {
        if (p.level().getGameTime() < d.getLong("retainer")) {
          say(p, "Перерыв между делами — две минуты.");
          return 0;
        }
        var clients =
            p.level()
                .getEntitiesOfClass(
                    Villager.class,
                    p.getBoundingBox().inflate(10),
                    v -> !v.getTags().contains("court_staff") && !v.isBaby());
        if (clients.isEmpty()) {
          say(p, "Подойдите к взрослому жителю вне судейской коллегии.");
          return 0;
        }
        d.putString(
            "client",
            clients
                .get(0)
                .getDisplayName()
                .getString()
                .substring(0, Math.min(16, clients.get(0).getDisplayName().getString().length())));
      }
    }
    if (test) d.putString("client", "Фермер Федот");
    d.putInt("file", d.getInt("file") + 1);
    d.putInt("crime", dragon ? 9 : p.getRandom().nextInt(5));
    d.putInt("witness", p.getRandom().nextBoolean() ? d.getInt("crime") : 5);
    prepare(p, dragon ? 2 : 1);
    if (!dragon && d.getInt("witness") == d.getInt("crime") && !fake(d.getInt("clue")))
      d.putInt("clue", 1 + p.getRandom().nextInt(2));
    new Hearing(d).send(p);
    return 1;
  }

  static int investigate(ServerPlayer p, String answer) {
    var d = data(p);
    d.putBoolean(answer.equals("ask") ? "asked" : "looked", true);
    new Hearing(d).send(p);
    return 1;
  }

  static boolean fake(int clue) {
    return clue == 1 || clue == 2;
  }

  static boolean decide(ServerPlayer p, String answer, boolean fraud) {
    var d = data(p);
    boolean expert = answer.equals("lawyer") && !fraud;
    boolean contradiction = answer.equals("object") && d.getInt("crime") != d.getInt("witness");
    boolean forged = answer.equals("evidence") && fake(d.getInt("clue")) && d.getBoolean("looked");
    boolean weak = d.getInt("who") == 1 && d.getBoolean("asked") && answer.equals("object");
    boolean[] votes =
        Verdict.votes(
            expert, contradiction, forged, weak, d.getBoolean("asked"), d.getBoolean("nap"));
    int yes = 0;
    String line = "";
    for (int i = 0; i < 4; i++) {
      boolean asleep = i == 3 && d.getBoolean("nap");
      if (votes[i] && !asleep) yes++;
      line += NAMES[i] + (asleep ? " zZ " : votes[i] ? " §a+ §r" : " §c− §r");
    }
    say(p, line + " • За защиту: " + yes);
    return yes >= 2 && !answer.equals("admit");
  }

  static int close(ServerPlayer p, boolean win, String answer) {
    var d = data(p);
    int mode = d.getInt("mode");
    d.putInt("mode", 0);
    if (mode == 2) {
      d.putBoolean("final", true);
      String ending =
          answer.equals("peace")
              ? "Мировая! Край становится заповедником. Дракон — смотритель."
              : win
                  ? "Дракон оправдан. Первая запись в кадастре сделана когтем."
                  : "Край передан общине эндерменов. Дракон подаёт апелляцию.";
      d.putString("ending", ending);
      say(p, ending);
    } else {
      int rep = Math.max(-10, Math.min(20, d.getInt("rep") + (win ? 1 : -1)));
      d.putInt("rep", rep);
      d.putLong("retainer", p.level().getGameTime() + 2400);
      int pay = 2 + Math.max(0, rep / 4);
      if (win) p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, pay));
      say(
          p,
          (win ? "Подзащитный свободен! Гонорар: " + pay : "Дело проиграно. Гонорар отменён.")
              + " • Репутация: "
              + rep);
    }
    return 1;
  }
}
