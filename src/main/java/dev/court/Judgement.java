package dev.court;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Items;

final class Judgement extends Docket {
  final CompoundTag d;

  Judgement(CompoundTag t) {
    super("Решение суда");
    d = t;
  }

  void buttons() {
    if (d.getBoolean("jailed"))
      action(
          "Работа: −5 с",
          "Сдать один блок земли на клумбу.",
          13,
          194,
          138,
          TEAL,
          () -> {
            onClose();
            minecraft.player.connection.sendCommand("court work");
          });
    else
      action(
          "Газета",
          "Прочитать заметку о процессе.",
          13,
          194,
          138,
          TEAL,
          () -> {
            onClose();
            minecraft.player.connection.sendCommand("court board");
          });
    action("Закрыть", "Вернуться в мир.", 156, 194, 141, NAVY, this::onClose);
  }

  void page(GuiGraphics g) {
    int color = d.getBoolean("win") ? TEAL : WINE;
    banner(g, "Решение суда", "№ " + d.getInt("file"), Court.GAVEL.get(), color);
    well(g, 13, 39, 284, 143);
    icon(g, d.getBoolean("win") ? Items.EMERALD : Court.PAPER.get(), 147, 49);
    center(g, d.getString("title"), 22, 71, 266, color);
    rect(g, 51, 86, 208, 1, 0xffbb955a);
    center(g, d.getString("reason"), 21, 95, 268, INK);
    center(g, d.getString("votes"), 21, 112, 268, MUTED);
    paragraph(g, d.getString("summary"), 28, 133, 254, 4, INK);
  }
}
