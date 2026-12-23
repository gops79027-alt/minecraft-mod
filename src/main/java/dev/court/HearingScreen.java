package dev.court;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class HearingScreen extends Screen {
    private final Hearing h;
    private static final String[] LINES = {
        "Он сделал из курицы ужин!", "Видел, как он дёргал урожай!",
        "Слышал звон стекла. Дзынь!", "Храпел в чужой кровати!",
        "Строил дом из грязи. Без вкуса!", "Дышал криперу в затылок!"};
    private static final String[] EVENTS = {
        "Курица под присягой (перевод)", "Судья храпит. Слово свидетелю.",
        "Истец просит 64 алмаза за стресс.", "Показания местного жителя"};
    HearingScreen(Hearing h) {
        super(Component.literal("Деревенский суд"));
        this.h = h;
    }
    static void show(Hearing h) { Minecraft.getInstance().setScreen(new HearingScreen(h)); }
    @Override public boolean isPauseScreen() { return false; }
    @Override protected void init() {
        int y = height/2+21;
        choice("Признать вину", "admit", width/2-132, y, 130);
        choice("Оспорить показания", "object", width/2+2, y, 130);
        choice("Нанять адвоката • 3 изумруда", "lawyer", width/2-132, y+23, 264);
    }
    private void choice(String name, String id, int x, int y, int w) {
        addRenderableWidget(Button.builder(Component.literal(name), b -> {
            minecraft.player.connection.sendCommand("court plea "+h.file()+" "+id);
            onClose();
        }).bounds(x,y,w,20).build());
    }
    @Override public void render(GuiGraphics g, int mx, int my, float tick) {
        renderBackground(g);
        int x=width/2, y=height/2;
        g.fill(x-145,y-90,x+145,y+90,0xff361b21);
        g.fill(x-142,y-87,x+142,y+87,0xffd49d50);
        g.fill(x-140,y-85,x+140,y+85,0xfff9e7bd);
        g.fill(x-140,y-85,x+140,y-61,0xff712637);
        g.renderItem(Court.GAVEL.get().getDefaultInstance(),x-133,y-81);
        g.drawCenteredString(font,"ДЕРЕВЕНСКИЙ СУД   /   Дело № "+h.file(),x,y-77,0xffe6aa);
        g.drawString(font,"Прокурор: "+Law.CRIMES[h.crime()],x-130,y-53,0x672035,false);
        g.drawString(font,EVENTS[h.event()],x-130,y-37,0x794329,false);
        g.drawString(font,"«"+LINES[h.witness()]+"»",x-130,y-23,0x291e1a,false);
        g.drawString(font,"Розыск: "+"★".repeat(h.level())+"    •    Признание смягчит приговор",x-130,y-4,0x71302a,false);
        g.drawString(font,"Адвокат может сбежать с гонораром.",x-130,y+70,0x794329,false);
        super.render(g,mx,my,tick);
    }
}
