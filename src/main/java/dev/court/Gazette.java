package dev.court;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

final class Gazette extends SavedData {
  CompoundTag story = new CompoundTag();

  static Gazette get(ServerPlayer p) {
    return p.getServer()
        .overworld()
        .getDataStorage()
        .computeIfAbsent(
            t -> {
              var g = new Gazette();
              g.story = t.getCompound("story");
              return g;
            },
            Gazette::new,
            "chickencourt_news");
  }

  @Override
  public CompoundTag save(CompoundTag t) {
    t.put("story", story);
    return t;
  }

  static void publish(ServerPlayer p, boolean win, String answer) {
    var d = Law.data(p);
    var g = get(p);
    var s = new CompoundTag();
    s.putUUID("face", p.getUUID());
    s.putString("name", p.getScoreboardName());
    s.putString("case", Law.CRIMES[d.getInt("crime")]);
    s.putString("voice", Jury.VOICES[d.getInt("who")]);
    s.putString("clue", Jury.CLUES[d.getInt("clue")]);
    s.putString(
        "title",
        answer.equals("peace")
            ? "Дракон принят на работу!"
            : win ? "Прокурор съел свой протокол!" : "Фемида стукнула по кошельку!");
    s.putString(
        "result",
        answer.equals("peace") ? "Мировая в Крае" : win ? "Оправдание" : "Обвинительный приговор");
    s.putInt("mode", d.getInt("mode"));
    g.story = s;
    g.setDirty();
    for (var q : p.getServer().getPlayerList().getPlayers())
      if (q == p || Town.inside(q))
        Law.say(q, "Свежая газета! " + s.getString("title") + " /court board");
  }
}
