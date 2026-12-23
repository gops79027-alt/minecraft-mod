package dev.court;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

final class Gazette extends SavedData {
  CompoundTag story = new CompoundTag();
  CompoundTag laws = new CompoundTag();

  private net.minecraft.nbt.ListTag halls = new net.minecraft.nbt.ListTag();

  private net.minecraft.nbt.ListTag prisons = new net.minecraft.nbt.ListTag();

  void rememberCell(ServerLevel l, net.minecraft.core.BlockPos a) {
    var t = new CompoundTag();
    t.putString("dim", l.dimension().location().toString());
    t.putLong("cell", a.asLong());
    prisons.add(t);
    setDirty();
  }

  java.util.List<net.minecraft.core.BlockPos> cells(ServerLevel l, net.minecraft.core.BlockPos b) {
    var result = new java.util.ArrayList<net.minecraft.core.BlockPos>();
    for (int i = 0; i < prisons.size(); i++) {
      var row = prisons.getCompound(i);
      var a = net.minecraft.core.BlockPos.of(row.getLong("cell"));
      if (row.getString("dim").equals(l.dimension().location().toString()) && a.closerThan(b, 96))
        result.add(a);
    }
    return result;
  }

  boolean hasHall(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos) {
    for (int i = 0; i < halls.size(); i++) {
      var entry = halls.getCompound(i);
      if (entry.getString("dim").equals(level.dimension().location().toString())
          && net.minecraft.core.BlockPos.of(entry.getLong("pos")).closerThan(pos, 96)) return true;
    }
    return false;
  }

  void remember(net.minecraft.server.level.ServerLevel l, net.minecraft.core.BlockPos b) {
    var row = new CompoundTag();
    row.putString("dim", l.dimension().location().toString());
    row.putLong("pos", b.asLong());
    halls.add(row);
    setDirty();
  }

  static Gazette get(ServerPlayer p) {
    return p.getServer()
        .overworld()
        .getDataStorage()
        .computeIfAbsent(
            t -> {
              var g = new Gazette();
              g.halls = t.getList("halls", 10);
              g.prisons = t.getList("prisons", 10);
              g.laws = t.getCompound("laws");
              g.story = t.getCompound("story");
              return g;
            },
            Gazette::new,
            "chickencourt_news");
  }

  @Override
  public CompoundTag save(CompoundTag t) {
    t.put("laws", laws);
    t.put("story", story);
    t.put("prisons", prisons);
    t.put("halls", halls);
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
    s.putLong("day", p.level().getDayTime() / 24000 + 1);
    s.putInt("number", g.story.getInt("number") + 1);
    s.putString("report", d.getString("reason"));
    g.story = s;
    g.setDirty();
    for (var q : p.getServer().getPlayerList().getPlayers())
      if (q == p
          || q.distanceToSqr(p) < 4096
              && q.level() == p.level()
              && Town.inside(q)
              && q.level().getGameTime() > Law.data(q).getLong("newsAfter")) {
        Law.data(q).putLong("newsAfter", q.level().getGameTime() + 2400);
        Law.say(q, "Свежая газета! " + s.getString("title") + " /court board");
      }
  }
}
