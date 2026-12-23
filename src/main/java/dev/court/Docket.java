package dev.court;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.*;
import net.minecraft.world.item.*;

abstract class Docket extends Screen {
  static final int INK = 0xff33262d,
      MUTED = 0xff70503e,
      GOLD = 0xffffd477,
      IVORY = 0xfffff1cb,
      PAPER = 0xffefdbac,
      WINE = 0xff792839,
      TEAL = 0xff185750,
      NAVY = 0xff252c42;
  int left, top, age;

  Docket(String title) {
    super(Component.literal(title));
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  public void tick() {
    age++;
  }

  @Override
  protected void init() {
    left = (width - 310) / 2;
    top = (height - 226) / 2;
    buttons();
  }

  abstract void buttons();

  abstract void page(GuiGraphics g);

  void refresh() {
    clearWidgets();
    buttons();
  }

  void rect(GuiGraphics g, int x, int y, int w, int h, int color) {
    g.fill(left + x, top + y, left + x + w, top + y + h, color);
  }

  void text(GuiGraphics g, String value, int x, int y, int w, int color) {
    if (value.isEmpty()) return;
    float scale = Math.min(1f, (float) w / Math.max(1, font.width(value)));
    g.pose().pushPose();
    g.pose().translate(left + x, top + y + (1 - scale) * 4, 0);
    g.pose().scale(scale, scale, 1);
    g.drawString(font, value, 0, 0, color, false);
    g.pose().popPose();
  }

  void center(GuiGraphics g, String value, int x, int y, int w, int color) {
    text(g, value, x + (w - Math.min(w, font.width(value))) / 2, y, w, color);
  }

  void paragraph(GuiGraphics g, String value, int x, int y, int w, int max, int color) {
    List<FormattedCharSequence> lines = font.split(Component.literal(value), w);
    if (lines.size() > max) {
      text(g, value, x, y, w, color);
      return;
    }
    for (var line : lines) {
      g.drawString(font, line, left + x, top + y, color, false);
      y += 10;
    }
  }

  void icon(GuiGraphics g, Item item, int x, int y) {
    g.renderItem(item.getDefaultInstance(), left + x, top + y);
  }

  void well(GuiGraphics g, int x, int y, int w, int h) {
    rect(g, x, y, w, h, 0xffbc905d);
    rect(g, x + 1, y + 1, w - 2, h - 2, IVORY);
    rect(g, x + 1, y + 2, w - 2, h - 3, 0xfff8e6bf);
  }

  void banner(GuiGraphics g, String name, String mark, Item emblem, int color) {
    rect(g, 5, 5, 300, 26, color);
    rect(g, 5, 29, Math.min(300, (age + 1) * 32), 2, 0xffda963f);
    icon(g, emblem, 12, 9);
    text(g, name, 34, 13, 181, IVORY);
    center(g, mark, 217, 13, 80, GOLD);
  }

  Button action(String name, String hint, int x, int y, int w, int tone, Runnable run) {
    Button button =
        new Button(
            left + x,
            top + y,
            w,
            18,
            Component.literal(name),
            b -> run.run(),
            supplier -> supplier.get()) {
          @Override
          protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            int c = !active ? 0xff857467 : isHoveredOrFocused() ? 0xffa35430 : tone;
            g.fill(getX(), getY(), getX() + getWidth(), getY() + 18, INK);
            g.fill(getX() + 1, getY() + 1, getX() + getWidth() - 1, getY() + 16, c);
            g.fill(
                getX() + 1,
                getY() + 1,
                getX() + getWidth() - 1,
                getY() + 2,
                isHoveredOrFocused() ? GOLD : 0x50ffffff);
            center(
                g,
                name,
                getX() - left + 4,
                getY() - top + 5,
                getWidth() - 8,
                active ? 0xfffff6dc : 0xffe6d5bd);
          }
        };
    button.setTooltip(Tooltip.create(Component.literal(hint)));
    button.setTooltipDelay(350);
    return addRenderableWidget(button);
  }

  @Override
  public void render(GuiGraphics g, int mx, int my, float tick) {
    renderBackground(g);
    rect(g, 2, 4, 311, 226, 0x80000000);
    rect(g, 0, 0, 310, 226, 0xff211820);
    rect(g, 1, 1, 308, 224, 0xff925733);
    rect(g, 3, 3, 304, 220, 0xff583527);
    rect(g, 5, 5, 300, 216, PAPER);
    for (int i : new int[] {1, 303})
      for (int j : new int[] {1, 219}) {
        rect(g, i, j, 6, 6, INK);
        rect(g, i + 1, j + 1, 4, 4, 0xffcb893a);
        rect(g, i + 1, j + 1, 3, 2, GOLD);
      }
    page(g);
    super.render(g, mx, my, tick);
  }
}
