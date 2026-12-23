package dev.court;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;

final class Board extends Screen {
  final CompoundTag data;
  int page;

  Board(CompoundTag t) {
    super(Component.literal("Доска объявлений"));
    data = t;
  }

  @Override
  protected void init() {
    int n = data.getList("wanted", 10).size() + 1;
    addRenderableWidget(
        Button.builder(Component.literal("Газета / плакаты  ›"), b -> page = (page + 1) % n)
            .bounds(width / 2 - 105, height / 2 + 78, 210, 20)
            .build());
  }

  void line(GuiGraphics g, String s, int y) {
    String t = font.plainSubstrByWidth(s, 278);
    g.drawString(font, t, (width - font.width(t)) / 2, height / 2 + y, 0x46232a, false);
  }

  @Override
  public void render(GuiGraphics g, int mx, int my, float tick) {
    renderBackground(g);
    int x = width / 2, y = height / 2;
    g.fill(x - 148, y - 109, x + 148, y + 105, 0xff653b29);
    g.fill(x - 144, y - 105, x + 144, y + 101, 0xffffedc6);
    g.fill(x - 144, y - 105, x + 144, y - 84, 0xff1d4642);
    g.drawCenteredString(font, "УКАЗ • " + data.getString("law"), x, y - 99, 0xffffda);
    var list = data.getList("wanted", 10);
    var s = page == 0 ? data.getCompound("story") : list.getCompound(page - 1);
    line(g, page == 0 ? "◆  ВЕСТНИК МАЙНКРАФТА  ◆" : "★  РАЗЫСКИВАЕТСЯ  ★", -76);
    if (s.hasUUID("face")) {
      var id = s.getUUID("face");
      var player = minecraft.getConnection().getPlayerInfo(id);
      PlayerFaceRenderer.draw(
          g,
          player == null ? DefaultPlayerSkin.getDefaultSkin(id) : player.getSkinLocation(),
          x - 18,
          y - 59,
          36);
      if (page == 0) {
        g.renderItem(Items.WRITABLE_BOOK.getDefaultInstance(), x - 105, y - 49);
        g.renderItem(Court.GAVEL.get().getDefaultInstance(), x + 89, y - 49);
        line(g, s.getString("title"), -17);
        line(
            g,
            (s.getInt("mode") == 0 ? "Обвиняемый: " : "Защитник: ")
                + s.getString("name")
                + " • "
                + s.getString("result"),
            -3);
        line(g, "Дело: " + s.getString("case"), 11);
        line(g, "Свидетель: " + s.getString("voice") + " • " + s.getString("clue"), 25);
      } else {
        int n = s.getInt("stars");
        line(g, s.getString("name") + "   " + "★".repeat(n), -16);
        line(g, s.getString("case"), 0);
        line(g, "Награда в изумрудах: " + n, 16);
        line(g, "ПКМ наручниками по разыскиваемому", 32);
      }
    } else line(g, "Первый выпуск выйдет после суда.", 0);
    line(g, "Репутация: " + data.getInt("rep") + "   •   В розыске: " + list.size(), 57);
    super.render(g, mx, my, tick);
  }
}
