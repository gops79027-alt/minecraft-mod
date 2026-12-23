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
    int fine = Verdict.fine(stars, admit);
    return switch (Verdict.penalty(
        stars, admit, d.getInt("funds") >= fine, d.getBoolean("seizable"))) {
      case 0 -> "Штраф в изумрудах: " + fine + ".";
      case 2 -> "Конфискация: пшеница, перо или земля (1 шт.).";
      case 3 -> "Арест на " + Verdict.seconds(stars, admit) + " с.";
      default -> "Работы: посадить " + fine + " культур. Амнистия через 5 минут.";
    };
  }

  String counsel() {
    return "Адвокат • " + d.getInt("fee") + " изм.";
  }

  void buttons() {
    if (!selected.isEmpty()) {
      action("Назад", "Изменить решение.", 13, 193, 138, NAVY, () -> select(""));
      action(
          "Подтвердить",
          "Завершить дело.",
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
    action(
                asked ? "Допрос завершён" : "Допросить",
                "Узнать, откуда свидетелю известны подробности.",
                16,
                130,
                130,
                TEAL,
                () -> send("ask"))
            .active =
        !asked;
    action(
                looked ? "Улика изучена" : "Проверить улику",
                "Проверить происхождение и подлинность.",
                164,
                130,
                130,
                TEAL,
                () -> send("look"))
            .active =
        !looked;
    action(
                "Оспорить показания",
                asked
                    ? "Сверьте рассказ с обвинением. Попугай может повторять слухи."
                    : "Сначала допросите свидетеля.",
                16,
                150,
                130,
                NAVY,
                () -> select("object"))
            .active =
        asked;
    action(
                "Исключить улику",
                looked ? "Заявить, что доказательство подложное." : "Сначала изучите улику.",
                164,
                150,
                130,
                NAVY,
                () -> select("evidence"))
            .active =
        looked;
    action(
        mode == 0 ? "Признать вину" : mode == 1 ? "Снять защиту" : "Мировая",
        mode == 0
            ? risk(true)
            : mode == 1 ? "Потеря одного балла репутации." : "Предложить дракону договор.",
        13,
        193,
        138,
        WINE,
        () -> select(mode == 2 ? "peace" : "admit"));
    if (mode == 0)
      action(
                  counsel(),
                  "В кошельке: " + d.getInt("funds") + ". Риск мошенничества: 20%.",
                  157,
                  193,
                  140,
                  TEAL,
                  () -> select("lawyer"))
              .active =
          d.getInt("funds") >= d.getInt("fee");
    else action("Перерыв", "Продолжить можно командой /court.", 157, 193, 140, NAVY, this::onClose);
  }

  void page(GuiGraphics g) {
    banner(
        g,
        mode == 0
            ? "Дело № " + d.getInt("file")
            : mode == 1 ? "Защита • " + d.getString("client") : "Верховный суд Края",
        mode == 0 ? "★".repeat(stars) : mode == 1 ? "Репутация " + d.getInt("rep") : "Финал",
        Court.GAVEL.get(),
        NAVY);
    text(g, "Обвинение", 13, 38, 64, WINE);
    text(g, Law.CRIMES[d.getInt("crime")], 82, 38, 214, INK);
    text(
        g,
        mode == 2 ? "Дракон: «Я здесь жил до появления портала!»" : EVENTS[d.getInt("event")],
        13,
        51,
        282,
        MUTED);
    if (!selected.isEmpty()) {
      well(g, 13, 67, 284, 116);
      icon(g, Court.PAPER.get(), 24, 76);
      text(
          g,
          switch (selected) {
            case "admit" -> mode == 0 ? "Признать вину" : "Отозвать защиту";
            case "peace" -> "Заключить мировую";
            case "object" -> "Оспорить показания";
            case "evidence" -> "Исключить улику";
            default -> counsel();
          },
          48,
          80,
          237,
          WINE);
      String explain =
          switch (selected) {
            case "peace" -> "Дракон сохранит дом и станет смотрителем Края. Изменить финал нельзя.";
            case "admit" ->
                mode == 0
                    ? "Суд учтёт признание. Присяжные голосовать не будут."
                    : "Дело будет проиграно. Гонорар не выплачивается.";
            case "lawyer" ->
                "Гонорар спишется сразу. В одном деле из пяти адвокат исчезает с оплатой.";
            case "object" -> "Заявить, что свидетель перепутал дело или пересказал чужие слова.";
            default ->
                "Потребовать исключить доказательство как поддельное или не относящееся к делу.";
          };
      paragraph(g, explain, 24, 101, 255, 4, INK);
      paragraph(
          g,
          mode == 0
              ? (selected.equals("admit")
                  ? "Приговор: " + risk(true)
                  : "При проигрыше: " + risk(false))
              : mode == 1 ? "Репутация: победа +1, проигрыш −1." : "Это окончательное решение.",
          24,
          149,
          255,
          3,
          WINE);
      return;
    }
    well(g, 12, 65, 138, 107);
    well(g, 160, 65, 138, 107);
    icon(
        g,
        switch (who) {
          case 1 -> Items.COCOA_BEANS;
          case 2 -> Items.WHITE_WOOL;
          case 3 -> Items.FEATHER;
          default -> Items.WRITABLE_BOOK;
        },
        17,
        69);
    text(g, Jury.VOICES[who] + " • свидетель", 37, 73, 109, TEAL);
    icon(
        g,
        switch (clue) {
          case 1 -> Items.CARROT;
          case 2 -> Items.MAP;
          case 3 -> Items.WRITTEN_BOOK;
          default -> Items.PAPER;
        },
        165,
        69);
    text(g, "Улика № " + (clue + 1), 185, 73, 105, WINE);
    String quote =
        switch (who) {
          case 1 -> "Кар-р! ";
          case 2 -> "Бе-е! ";
          case 3 -> "Ко-ко! ";
          default -> "Видел: ";
        };
    paragraph(g, quote + Law.CRIMES[d.getInt("witness")], 18, 88, 126, 2, INK);
    paragraph(g, Jury.CLUES[clue], 166, 88, 126, 2, INK);
    paragraph(
        g,
        asked
            ? switch (who) {
              case 1 -> "Повторяю за соседом. Сам не видел.";
              case 2 -> "Мне луна рассказала!";
              default ->
                  d.getInt("witness") == d.getInt("crime")
                      ? "Подтверждаю запись."
                      : "Ой, это соседнее дело!";
            }
            : "Источник неизвестен",
        18,
        109,
        126,
        2,
        asked ? TEAL : MUTED);
    paragraph(
        g, looked ? Jury.DETAILS[clue] : "Пакет опечатан", 166, 109, 126, 2, looked ? WINE : MUTED);
    center(g, "Для оправдания нужны два голоса. Esc — перерыв.", 10, 178, 290, MUTED);
  }
}
