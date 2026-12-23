package dev.court;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;

final class HearingScreen extends Docket {
  private final CompoundTag d;
  final int mode, who, clue, stars;
  final boolean asked, looked;
  String selected = "";
  static final String[] EVENTS = {
    "Секретарь: «Нужен переводчик с куриного!»",
    "Судья задремал. Слово секретарю.",
    "Истец требует 64 алмаза за стресс.",
    "Присяжные спорят, кто съел улику."
  };

  HearingScreen(Hearing h) {
    super("Деревенский суд");
    d = h.d();
    mode = d.getInt("mode");
    who = d.getInt("who");
    clue = d.getInt("clue");
    stars = d.getInt("stars");
    asked = d.getBoolean("asked");
    looked = d.getBoolean("looked");
  }

  static void show(Hearing h) {
    var t = h.d();
    Minecraft.getInstance()
        .setScreen(
            t.getBoolean("board")
                ? new Board(t)
                : t.contains("summary") ? new Judgement(t) : new HearingScreen(h));
  }

  void send(String id) {
    onClose();
    minecraft.player.connection.sendCommand("court plea " + d.getInt("file") + " " + id);
  }

  void select(String id) {
    selected = id;
    refresh();
  }

  @Override
  public void onClose() {
    if (!selected.isEmpty()) {
      select("");
      return;
    }
    super.onClose();
  }

  String risk(boolean admit) {
    int fine = Procession.scale(d, Verdict.fine(stars, admit), admit);
    return switch (Verdict.penalty(
        stars, admit, d.getInt("funds") >= fine, d.getBoolean("seizable"))) {
      case 0 -> "Штраф в изумрудах: " + fine + ".";
      case 2 -> "Конфискация: пшеница, перо или земля (1 шт.).";
      case 3 ->
          "Арест на "
              + Math.min(120, Procession.scale(d, Verdict.seconds(stars, admit), admit))
              + " с.";
      default -> "Работы: посадить " + fine + " культур. Амнистия через 5 минут.";
    };
  }

  String counsel() {
    return "Адвокат • " + d.getInt("fee") + " изм.";
  }

  static final String[] STAGES = {"Обвинение", "Улики", "Допрос", "Защита", "Голоса", "Приговор"};

  String label(String action) {
    return switch (action) {
      case "object" -> "Свидетель ненадёжен";
      case "evidence" -> "Исключить улику";
      case "accident" -> "Это случайность";
      case "admit" -> mode == 0 ? "Признать вину" : "Снять защиту";
      case "peace" -> "Мировая";
      default -> counsel();
    };
  }

  String why(String action) {
    return switch (action) {
      case "object" ->
          "Сослаться на чужие слова или найденное противоречие. Учитываются только заданные"
              + " вопросы.";
      case "evidence" -> "Заявить, что улика подделана или не относится к делу.";
      case "accident" ->
          "Объяснить, что урон был случайным. Присяжные сверят тип удара с протоколом.";
      case "admit" ->
          mode == 0
              ? "Признание смягчит наказание. Голосования и апелляции не будет."
              : "Вы теряете единицу репутации и гонорар.";
      case "peace" -> "Сделать Край заповедником. Дракон станет его смотрителем.";
      default -> "Заплатить адвокату. В одном деле из пяти мошенник исчезает вместе с гонораром.";
    };
  }

  void option(String id, int col, int y, int color) {
    action(label(id), why(id), 13 + col * 144, y, 140, color, () -> select(id)).active =
        !id.equals("lawyer") || d.getInt("funds") >= d.getInt("fee");
  }

  void buttons() {
    if (!selected.isEmpty()) {
      action("Назад", "Изменить решение.", 13, 193, 138, NAVY, () -> select(""));
      action(
          "Подтвердить",
          "Передать ответ судье.",
          157,
          193,
          140,
          TEAL,
          () -> {
            var id = selected;
            selected = "";
            send(id);
          });
      return;
    }
    switch (d.getInt("stage")) {
      case 0 -> {
        action("Перерыв", "Продолжить через /court.", 13, 193, 138, NAVY, this::onClose);
        action(
            "Слушать дело",
            "Перейти к исследованию улик.",
            157,
            193,
            140,
            TEAL,
            () -> send("begin"));
      }
      case 1 -> {
        action(
                    looked ? "Проверено" : "Осмотреть",
                    "Изучить детали предмета.",
                    13,
                    193,
                    138,
                    NAVY,
                    () -> send("look"))
                .active =
            !looked;
        action(
                    "Вызвать свидетеля",
                    "Сначала проверьте улику.",
                    157,
                    193,
                    140,
                    TEAL,
                    () -> send("witness"))
                .active =
            looked;
      }
      case 2 -> {
        action("Вы видели сами?", "Проверить источник.", 13, 161, 138, NAVY, () -> send("source"))
                .active =
            !d.getBoolean("source");
        action("Что произошло?", "Сопоставить события.", 157, 161, 140, NAVY, () -> send("detail"))
                .active =
            !d.getBoolean("detail");
        action(
                    "К защитной речи",
                    "Задайте хотя бы один вопрос.",
                    13,
                    193,
                    284,
                    TEAL,
                    () -> send("defend"))
                .active =
            d.getBoolean("source") || d.getBoolean("detail");
      }
      case 3 -> {
        option("object", 0, 145, NAVY);
        option("evidence", 1, 145, NAVY);
        if (mode == 0) {
          option("lawyer", 0, 168, TEAL);
          if (d.getCompound("facts").getInt("hits") > 0) option("accident", 1, 168, TEAL);
        }
        option(mode == 2 ? "peace" : "admit", 0, 193, WINE);
        action("Перерыв", "Вернуться к делу командой /court.", 157, 193, 140, NAVY, this::onClose);
      }
      case 5 -> {
        action(
                    d.getBoolean("appeal") ? "Пересмотр завершён" : "Апелляция",
                    "Один пересмотр до исполнения приговора.",
                    13,
                    193,
                    138,
                    NAVY,
                    () -> send("appeal"))
                .active =
            Procession.canAppeal(d);
        action(
            "Принять решение", "Суд исполнит приговор.", 157, 193, 140, TEAL, () -> send("accept"));
      }
    }
  }

  String source() {
    if (!d.getBoolean("source")) return "Источник не проверен";
    if (who == 1) return "Пересказал слова соседа.";
    if (who == 2) return "Мне луна рассказала!";
    if (d.contains("facts") && !d.getCompound("facts").getBoolean("seen"))
      return "Сам не видел. Слышал слухи.";
    return "Я был рядом и всё видел.";
  }

  String detail() {
    return !d.getBoolean("detail")
        ? "События не сверены"
        : d.getInt("crime") == d.getInt("witness")
            ? "Показания совпали."
            : "Ой, это соседнее дело!";
  }

  String victim() {
    var f = d.getCompound("facts");
    var key = net.minecraft.resources.ResourceLocation.tryParse(f.getString("mob"));
    if (key == null) return "";
    var mob = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValue(key);
    return mob == null ? "" : mob.getDescription().getString();
  }

  void page(GuiGraphics g) {
    int stage = d.getInt("stage");
    String title =
        mode == 0
            ? "Дело № " + d.getInt("file")
            : mode == 1 ? "Защита • " + d.getString("client") : "Верховный суд Края";
    banner(
        g,
        (d.getBoolean("appeal") ? "Апелляция • " : "") + title,
        mode == 0 ? "★".repeat(stars) : mode == 1 ? "Репутация " + d.getInt("rep") : "Финал",
        Court.GAVEL.get(),
        NAVY);
    for (int i = 0; i < 6; i++) {
      int x = 11 + i * 48;
      rect(g, x, 49, 46, 2, i < stage ? TEAL : i == stage ? WINE : 0xffbc905d);
      center(g, STAGES[i], x, 36, 46, i == stage ? WINE : MUTED);
    }
    var f = d.getCompound("facts");
    String charge = Law.CRIMES[d.getInt("crime")] + (d.contains("facts") ? " • " + victim() : "");
    text(
        g,
        charge + (d.getBoolean("appeal") ? " • " + Procession.JUDGES[d.getInt("judge")] : ""),
        14,
        57,
        282,
        INK);
    if (!selected.isEmpty()) {
      well(g, 13, 72, 284, 111);
      icon(g, Court.PAPER.get(), 21, 79);
      text(g, label(selected), 44, 83, 242, WINE);
      paragraph(g, why(selected), 23, 104, 261, 4, INK);
      paragraph(
          g,
          mode == 0
              ? (selected.equals("admit")
                  ? "Признание • " + risk(true)
                  : "При проигрыше • " + risk(false))
              : mode == 1
                  ? "Победа +1, проигрыш −1 к репутации."
                  : "Решение определит судьбу Края.",
          23,
          152,
          261,
          2,
          WINE);
      return;
    }
    switch (stage) {
      case 0 -> {
        well(g, 13, 72, 284, 79);
        icon(g, Items.WRITABLE_BOOK, 21, 80);
        text(g, "Судья " + Procession.JUDGES[d.getInt("judge")], 43, 84, 245, WINE);
        text(g, Procession.BENCH[d.getInt("judge")], 21, 104, 268, INK);
        paragraph(
            g,
            mode == 2
                ? "Дракон: «Я здесь жил до появления портала!»"
                : f.getBoolean("hostile")
                    ? "Прокурор: «Даже у чудовищ есть профсоюз!»"
                    : EVENTS[d.getInt("event")],
            21,
            121,
            268,
            2,
            MUTED);
        text(
            g,
            d.contains("extra")
                ? "Ещё один эпизод • " + Law.CRIMES[d.getInt("extra")]
                : "Повторных нарушений • "
                    + d.getInt("repeat")
                    + "    Репутация в суде • "
                    + d.getInt("standing"),
            14,
            158,
            282,
            INK);
        text(
            g,
            mode == 0 ? "Риск • " + risk(false) : "Для победы достаточно двух голосов.",
            14,
            174,
            282,
            WINE);
      }
      case 1 -> {
        well(g, 13, 72, 284, 70);
        icon(
            g,
            switch (clue) {
              case 1 -> Items.CARROT;
              case 2 -> Items.FILLED_MAP;
              case 3 -> Items.WRITTEN_BOOK;
              default -> Items.PAPER;
            },
            23,
            81);
        text(g, Jury.CLUES[clue], 47, 85, 239, WINE);
        paragraph(
            g,
            looked ? Jury.DETAILS[clue] : "Прокурор положил на стол запечатанный пакет.",
            23,
            109,
            263,
            2,
            INK);
        text(
            g,
            d.contains("facts")
                ? (f.getBoolean("seen") ? "Есть очевидец" : "Очевидцев среди жителей нет")
                    + " • Ударов "
                    + f.getInt("hits")
                : "Секретарь заверил опись. Почти разборчиво.",
            15,
            153,
            279,
            MUTED);
        text(
            g,
            d.contains("facts")
                ? (f.getBoolean("indirect")
                    ? "Отмечен слабый или косвенный урон."
                    : f.getInt("hits") == 0
                        ? "Перемещение минимум на 12 блоков."
                        : "Зафиксировано прямое нападение.")
                : "Сравните находку с обвинением.",
            15,
            170,
            279,
            TEAL);
      }
      case 2 -> {
        well(g, 13, 72, 284, 81);
        icon(
            g,
            switch (who) {
              case 1 -> Items.COCOA_BEANS;
              case 2 -> Items.WHITE_WOOL;
              case 3 -> Items.FEATHER;
              default -> Items.BOOK;
            },
            20,
            77);
        text(g, "Свидетель • " + Jury.VOICES[who], 43, 81, 245, WINE);
        text(g, "«Помню точно! " + Law.CRIMES[d.getInt("witness")] + "!»", 21, 99, 266, INK);
        text(g, source(), 21, 118, 266, TEAL);
        text(g, detail(), 21, 133, 266, MUTED);
      }
      case 3 -> {
        well(g, 13, 71, 284, 65);
        text(g, Jury.VOICES[who] + " • " + source(), 21, 79, 265, TEAL);
        text(g, detail(), 21, 92, 265, INK);
        text(g, Jury.DETAILS[clue], 21, 106, 267, WINE);
        text(
            g,
            "Нужно два голоса. Изумрудов в кошельке • " + d.getInt("funds"),
            21,
            120,
            265,
            MUTED);
      }
      case 5 -> {
        boolean won = d.getBoolean("ruling");
        String id = d.getString("answer");
        well(g, 13, 72, 284, 92);
        center(
            g,
            id.equals("peace")
                ? "Мировая"
                : won ? "Оправдание" : id.equals("admit") ? "Признание" : "Виновен",
            20,
            81,
            270,
            won ? TEAL : WINE);
        center(g, d.getString("reason"), 18, 99, 274, INK);
        center(g, d.getString("votes"), 18, 117, 274, MUTED);
        center(
            g,
            mode == 0
                ? (won ? "Дело будет закрыто." : risk(id.equals("admit")))
                : mode == 1
                    ? (won ? "Клиент оправдан." : "Гонорар отменён.")
                    : "Решается судьба Края.",
            18,
            139,
            274,
            WINE);
        center(
            g,
            "Исполнение через "
                + Math.max(0, (d.getLong("deadline") - minecraft.level.getGameTime() + 19) / 20)
                + " с",
            14,
            174,
            282,
            MUTED);
      }
    }
  }
}
