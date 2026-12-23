package dev.court;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

final class HearingScreen extends Screen {
  private final CompoundTag d;
  private static final String[] EVENTS = {
    "Курица требует переводчика.",
    "Судья заснул. Ведёт секретарь.",
    "Истец просит 64 алмаза за стресс.",
    "Присяжные спорят о перерыве."
  };

  HearingScreen(Hearing h) {
    super(Component.literal("Деревенский суд"));
    d = h.d();
  }

  static void show(Hearing h) {
    Minecraft.getInstance()
        .setScreen(h.d().getBoolean("board") ? new Board(h.d()) : new HearingScreen(h));
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  protected void init() {
    int y = height / 2 + 34, x = width / 2 - 145;
    choice("Допросить", "ask", x, y);
    choice("Изучить улику", "look", x + 146, y);
    choice("Оспорить показания", "object", x, y + 22);
    choice("Оспорить улику", "evidence", x + 146, y + 22).active = d.getBoolean("looked");
    int mode = d.getInt("mode");
    if (mode == 0) {
      choice("Признать вину", "admit", x, y + 44);
      choice("Адвокат • 3 изумруда", "lawyer", x + 146, y + 44);
    } else {
      choice(mode == 2 ? "Мировая" : "Отказ от защиты", mode == 2 ? "peace" : "admit", x, y + 44);
      choice("Перерыв", "pause", x + 146, y + 44);
    }
  }

  private Button choice(String name, String id, int x, int y) {
    return addRenderableWidget(
        Button.builder(
                Component.literal(name),
                b -> {
                  onClose();
                  if (!id.equals("pause"))
                    minecraft.player.connection.sendCommand(
                        "court plea " + d.getInt("file") + " " + id);
                })
            .bounds(x, y, 144, 20)
            .build());
  }

  @Override
  public void render(GuiGraphics g, int mx, int my, float tick) {
    renderBackground(g);
    int x = width / 2, y = height / 2;
    g.fill(x - 153, y - 115, x + 153, y + 115, 0xff361b21);
    g.fill(x - 150, y - 112, x + 150, y + 112, 0xffd49d50);
    g.fill(x - 148, y - 110, x + 148, y + 110, 0xfff9e7bd);
    g.fill(x - 148, y - 110, x + 148, y - 88, 0xff712637);
    g.renderItem(Court.GAVEL.get().getDefaultInstance(), x - 143, y - 107);
    int mode = d.getInt("mode"), who = d.getInt("who"), clue = d.getInt("clue");
    String title =
        switch (mode) {
          case 1 -> "Защита • " + d.getString("client") + "   /   Репутация " + d.getInt("rep");
          case 2 -> "ВЕРХОВНЫЙ СУД КРАЯ";
          default -> "ДЕЛО № " + d.getInt("file") + "   /   " + "★".repeat(d.getInt("stars"));
        };
    g.drawCenteredString(font, title, x, y - 103, 0xffe6aa);
    String voice =
        Jury.VOICES[who]
            + new String[] {": «Видел: ", ": «Кар-р! ", ": «Бе-е! Луна сказала: ", ": «Ко-ко! "}
                [who];
    String line =
        d.getBoolean("asked")
            ? switch (who) {
              case 1 -> "Повторяю прошлый донос. Сам не видел.";
              case 2 -> "Очков не было. Я вообще облако.";
              default ->
                  d.getInt("crime") == d.getInt("witness")
                      ? "Показания совпали с протоколом."
                      : "В протоколе другое дело. Свидетель врёт.";
            }
            : "Допрос поможет проверить показания.";
    String[] rows = {
      "Прокурор: " + Law.CRIMES[d.getInt("crime")],
      mode == 2 ? "Дракон: «Я тут жил до появления портала!»" : EVENTS[d.getInt("event")],
      voice + Law.CRIMES[d.getInt("witness")] + "»",
      line,
      "Улика • " + Jury.CLUES[clue],
      d.getBoolean("looked") ? Jury.DETAILS[clue] : "Улика опечатана. Изучите её до возражения.",
      "Присяжные: Строгий, Добряк, Скептик и Соня."
    };
    for (int i = 0; i < rows.length; i++)
      g.drawString(
          font,
          font.plainSubstrByWidth(rows[i], 288),
          x - 144,
          y - 81 + i * 16,
          i % 2 == 0 ? 0x672035 : 0x594029,
          false);
    g.drawString(
        font,
        mode == 0
            ? "Признание смягчит приговор. Адвокат может сбежать."
            : "Два голоса за защиту — оправдание.",
        x - 144,
        y + 101,
        0x71412a,
        false);
    super.render(g, mx, my, tick);
  }
}
