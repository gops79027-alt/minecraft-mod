package dev.court;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.nbt.*;
import net.minecraft.world.item.Items;

final class Board extends Docket {
  final CompoundTag data;
  final ListTag wanted;
  int page;
  boolean posters;

  Board(CompoundTag t) {
    super("Вестник деревни");
    data = t;
    wanted = data.getList("wanted", 10);
  }

  void tab(boolean show) {
    posters = show;
    age = 0;
    refresh();
  }

  void buttons() {
    action(
        "Газета",
        "Свежий номер и указ мэра.",
        12,
        195,
        102,
        posters ? NAVY : TEAL,
        () -> tab(false));
    action(
        "Розыск • " + wanted.size(),
        "Плакаты игроков, которые сейчас в мире.",
        118,
        195,
        104,
        posters ? WINE : NAVY,
        () -> tab(true));
    action("Закрыть", "Вернуться в мир.", 226, 195, 72, NAVY, this::onClose);
    if (posters && wanted.size() > 1) {
      action(
          "‹",
          "Предыдущий плакат.",
          17,
          155,
          25,
          NAVY,
          () -> {
            page = Math.floorMod(page - 1, wanted.size());
            age = 0;
          });
      action(
          "›",
          "Следующий плакат.",
          268,
          155,
          25,
          NAVY,
          () -> {
            page = (page + 1) % wanted.size();
            age = 0;
          });
    }
  }

  void portrait(GuiGraphics g, CompoundTag story) {
    var id = story.getUUID("face");
    var player = minecraft.getConnection().getPlayerInfo(id);
    rect(g, 20, 78, 56, 56, INK);
    rect(g, 22, 80, 52, 52, 0xffac7c4a);
    PlayerFaceRenderer.draw(
        g,
        player == null ? DefaultPlayerSkin.getDefaultSkin(id) : player.getSkinLocation(),
        left + 24,
        top + 82,
        48);
    center(g, story.getString("name"), 16, 140, 64, INK);
  }

  void page(GuiGraphics g) {
    CompoundTag s =
        posters && !wanted.isEmpty() ? wanted.getCompound(page) : data.getCompound("story");
    banner(
        g,
        posters ? "Доска розыска" : "Вестник деревни",
        posters
            ? (wanted.isEmpty() ? "Тишина" : (page + 1) + " / " + wanted.size())
            : "Выпуск " + s.getInt("number"),
        posters ? Court.CUFFS.get() : Items.WRITABLE_BOOK,
        posters ? WINE : TEAL);
    icon(g, Items.BELL, 11, 34);
    text(g, "Указ дня", 31, 38, 51, WINE);
    text(g, data.getString("law"), 85, 38, 210, INK);
    rect(g, 12, 52, 286, 1, 0xff8b603e);
    well(g, 12, 58, 286, 124);
    if (posters && wanted.isEmpty() || !s.hasUUID("face")) {
      icon(g, posters ? Items.POPPY : Items.FEATHER, 147, 82);
      center(
          g,
          posters ? "Сегодня никто не разыскивается." : "Редакция ждёт первого дела.",
          18,
          108,
          274,
          TEAL);
      center(g, "Мэр уже подписал пустую полосу.", 18, 127, 274, MUTED);
    } else {
      portrait(g, s);
      if (posters) {
        text(g, "РАЗЫСКИВАЕТСЯ", 86, 70, 201, WINE);
        text(g, "★".repeat(s.getInt("stars")), 86, 86, 180, 0xff995414);
        paragraph(g, s.getString("case"), 86, 103, 198, 2, INK);
        text(
            g,
            s.getBoolean("paid")
                ? "Награда недоступна"
                : "Изумрудов за поимку: " + s.getInt("stars"),
            86,
            132,
            205,
            TEAL);
        center(g, "ПКМ наручниками по беглецу", 45, 160, 220, MUTED);
      } else {
        text(g, s.getString("title"), 85, 69, 205, WINE);
        text(
            g,
            s.getString("result")
                + (s.contains("day") ? " • День " + s.getLong("day") : " • Архив"),
            85,
            85,
            205,
            TEAL);
        paragraph(g, "Дело: " + s.getString("case"), 85, 102, 205, 2, INK);
        paragraph(g, s.getString("report"), 85, 127, 205, 2, MUTED);
        rect(g, 23, 154, 264, 1, 0xffb39263);
        center(g, s.getString("voice") + " • " + s.getString("clue"), 20, 162, 270, INK);
      }
    }
    center(
        g,
        "Репутация " + data.getInt("rep") + "   •   Посадок осталось: " + data.getInt("work"),
        12,
        184,
        286,
        INK);
  }
}
