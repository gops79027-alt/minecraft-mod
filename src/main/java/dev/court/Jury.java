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
    Procession.reset(d, r.nextInt(3));
    if (mode != 0) {
      d.remove("facts");
      d.remove("extra");
      d.remove("repeat");
    }
    d.putInt("mode", mode);
    d.putInt("event", r.nextInt(4));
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

  static int fee(int rep) {
    return rep >= 4 ? 2 : 3;
  }

  static int start(ServerPlayer p, boolean dragon, boolean test) {
    return start(p, dragon, test, null);
  }

  static int start(ServerPlayer p, boolean dragon, boolean test, Villager selected) {
    var d = data(p);
    if (d.contains("pendingCharge")
        || d.getInt("mode") != 0
        || d.getInt("stars") != 0
        || d.getInt("jail") > 0) {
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
                    v ->
                        !v.getTags().contains("court_staff")
                            && !v.getTags().contains("mayor")
                            && !v.getTags().contains("inmate")
                            && !v.isBaby()
                            && v.isAlive());
        if (clients.isEmpty()) {
          say(p, "Подойдите к взрослому жителю вне судейской коллегии.");
          return 0;
        }
        var client =
            clients.contains(selected)
                ? selected
                : clients.stream()
                    .min(java.util.Comparator.comparingDouble(v -> v.distanceToSqr(p)))
                    .orElseThrow();
        d.putString(
            "client",
            client.hasCustomName() ? client.getCustomName().getString() : "Житель деревни");
        client.getLookControl().setLookAt(p);
        say(p, "Подзащитный: «Ручаюсь бородой, я этого не делал!»");
      }
    }
    if (test) d.putString("client", "Фермер Федот");
    d.putInt("file", d.getInt("file") + 1);
    d.putInt("crime", dragon ? 9 : p.getRandom().nextInt(5));
    d.putInt("witness", p.getRandom().nextBoolean() ? d.getInt("crime") : 5);
    prepare(p, dragon ? 2 : 1);
    if (!dragon && d.getInt("witness") == d.getInt("crime") && !fake(d.getInt("clue")))
      d.putInt("clue", 1 + p.getRandom().nextInt(2));
    if (!test
        && !dragon
        && !p.level()
            .getEntitiesOfClass(
                Villager.class, p.getBoundingBox().inflate(9), v -> v.getTags().contains("judge"))
            .isEmpty()) Actors.call(p);
    else present(p);
    return 1;
  }

  static int investigate(ServerPlayer p, String answer) {
    var d = data(p);
    boolean ask = answer.equals("ask");
    String key = ask ? "asked" : "looked";
    if (!d.getBoolean(key)) {
      d.putBoolean(key, true);
      sound(
          p,
          ask
              ? switch (d.getInt("who")) {
                case 1 -> net.minecraft.sounds.SoundEvents.PARROT_AMBIENT;
                case 2 -> net.minecraft.sounds.SoundEvents.SHEEP_AMBIENT;
                case 3 -> net.minecraft.sounds.SoundEvents.CHICKEN_AMBIENT;
                default -> net.minecraft.sounds.SoundEvents.VILLAGER_AMBIENT;
              }
              : net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN);
      Actors.question(p, ask);
    }
    present(p);
    return 1;
  }

  static boolean fake(int clue) {
    return clue == 1 || clue == 2;
  }

  static boolean decide(ServerPlayer p, String answer, boolean fraud) {
    var d = data(p);
    boolean expert = answer.equals("lawyer") && !fraud;
    boolean contradiction =
        answer.equals("object")
            && d.getBoolean("detail")
            && d.getInt("crime") != d.getInt("witness");
    boolean forged = answer.equals("evidence") && fake(d.getInt("clue")) && d.getBoolean("looked");
    boolean weak =
        d.getBoolean("source")
            && answer.equals("object")
            && (d.getInt("who") == 1
                || d.getInt("who") == 2
                || d.contains("facts") && !d.getCompound("facts").getBoolean("seen"));
    boolean accident = answer.equals("accident") && d.getCompound("facts").getBoolean("indirect");
    weak |= accident;
    boolean[] votes =
        Verdict.votes(
            expert, contradiction, forged, weak, d.getBoolean("asked"), d.getBoolean("nap"));
    if (d.getInt("judge") == 2 && forged) votes[3] = true;
    boolean direct = answer.equals("peace") || answer.equals("admit");
    if (!direct) d.putBoolean("nap", d.getBoolean("nap") && !(d.getInt("judge") == 2 && forged));
    int mask = 0;
    for (int i = 0; i < 4; i++) if (votes[i]) mask |= 1 << i;
    d.putInt("voteMask", mask);
    int yes = 0;
    String line = "";
    for (int i = 0; i < 4; i++) {
      boolean asleep = i == 3 && d.getBoolean("nap");
      if (votes[i] && !asleep) yes++;
      line += NAMES[i] + (asleep ? " zZ " : votes[i] ? " §a+ §r" : " §c− §r");
    }

    d.putString("votes", direct ? "" : line);
    d.putString(
        "reason",
        switch (answer) {
          case "peace" -> "Стороны договорились без голосования.";
          case "admit" ->
              d.getInt("mode") == 0 ? "Признание смягчило наказание." : "Защита отозвана.";
          case "lawyer" ->
              fraud ? "Адвокат скрылся с гонораром!" : "Адвокат нашёл ошибку в протоколе.";
          case "accident" ->
              accident
                  ? "Косвенный урон. Умысел не доказан."
                  : "Протокол указывает на прямое нападение.";
          case "object" ->
              contradiction
                  ? "Свидетель описал другое дело."
                  : weak ? "Нет надёжного очевидца." : "Противоречие не доказано.";
          default -> forged ? "Суд исключил поддельную улику." : "Экспертиза подтвердила улику.";
        });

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
      d.putString("result", ending);
    } else {
      int rep = Math.max(-10, Math.min(20, d.getInt("rep") + (win ? 1 : -1)));
      d.putInt("rep", rep);
      d.putLong("retainer", p.level().getGameTime() + 2400);
      int pay = 2 + Math.max(0, rep / 4);
      if (win) p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, pay));
      d.putString(
          "result",
          (win ? "Победа! Изумрудов: " + pay : "Дело проиграно. Гонорар отменён.")
              + " • Репутация: "
              + rep);
    }
    return 1;
  }
}
