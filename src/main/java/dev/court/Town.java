package dev.court;

import static dev.court.Law.*;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;

final class Town {
  static final String[] RULES = {
    "Запрещено прыгать", "Золотая броня вне закона", "Поздоровайтесь с големом (ПКМ)"
  };

  static int rule(ServerLevel l) {
    long day = l.getDayTime() / 24000;
    return Math.floorMod(new java.util.Random(l.getSeed() + day / 2).nextInt(2) + (int) day, 3);
  }

  static boolean inside(ServerPlayer p) {
    return p.serverLevel().isVillage(p.blockPosition())
        || !p.level()
            .getEntitiesOfClass(
                Villager.class,
                p.getBoundingBox().inflate(24),
                v -> v.getTags().contains("court_staff"))
            .isEmpty();
  }

  static void daily(ServerPlayer p, Law law) {
    var d = data(p);
    var l = p.serverLevel();
    if (!inside(p)) {
      d.remove("notice");
      d.remove("greet");
      return;
    }
    int rule = rule(l);
    if (!d.contains("notice") || d.getInt("notice") != rule) {
      say(p, "Мэр: «Указ дня! " + RULES[rule] + "». Доска: /court board");
      d.putInt("notice", rule);
      d.putInt("greet", 0);
    }
    if (rule == 1) {
      for (var stack : p.getArmorSlots())
        if (stack.getItem() instanceof ArmorItem a && a.getMaterial() == ArmorMaterials.GOLD) {
          law.report(p, 7, p.blockPosition());
          break;
        }
    }
    if (rule == 2
        && !l.getEntitiesOfClass(IronGolem.class, p.getBoundingBox().inflate(6)).isEmpty()) {
      int time = d.getInt("greet");
      if (time == 0) say(p, "Поприветствуйте голема за 10 секунд! ПКМ.");
      if (time >= 0) d.putInt("greet", time + 1);
      if (time == 10) {
        law.report(p, 8, p.blockPosition());
        d.putInt("greet", -1);
      }
    }
  }

  static Villager actor(ServerLevel l, BlockPos b, String name, String tag) {
    Villager v = EntityType.VILLAGER.create(l);
    v.moveTo(b.getX() + .5, b.getY(), b.getZ() + .5, 0, 0);
    v.setNoAi(true);
    v.setPersistenceRequired();
    v.setCustomName(Component.literal(name));
    v.setCustomNameVisible(true);
    v.addTag(tag);
    l.addFreshEntity(v);
    return v;
  }

  static void municipal(ServerLevel l, BlockPos b) {
    actor(l, b.offset(2, 1, 2), "Мэр • Указы и газета", "mayor");
    Hall.put(l, b.offset(-2, 1, 2), Blocks.LECTERN);
    for (int i = 0; i < 100; i++) {
      int x = l.random.nextInt(39) - 19, z = l.random.nextInt(39) - 19;
      var t = b.offset(x, 0, z);
      if (!l.hasChunksAt(t.offset(-5, 0, -5), t.offset(5, 0, 5))) continue;
      t = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, t);
      if (Math.abs(t.getY() - b.getY()) > 6 || !Hall.free(l, t)) continue;
      prison(l, t);
      return;
    }
  }

  static void prison(ServerLevel l, BlockPos b) {
    for (int x = -4; x <= 4; x++)
      for (int z = -3; z <= 3; z++) {
        var a = b.offset(x, 0, z);
        Hall.put(l, a, Blocks.STONE_BRICKS);
        Hall.put(l, a.above(4), Blocks.DEEPSLATE_TILES);
        if (Math.abs(x) == 4 || z == -3 || z == 1 || x == 0 && z < 1) {
          if (z == 1 && x == -2) continue;
          for (int h = 1; h <= 3; h++)
            Hall.put(
                l, a.above(h), z == 1 || x == 0 || h == 2 ? Blocks.IRON_BARS : Blocks.STONE_BRICKS);
        }
      }
    Hall.put(l, b.offset(-2, 1, 1), Blocks.OAK_FENCE_GATE);
    Hall.put(l, b.offset(-3, 1, -2), Blocks.COMPOSTER);
    Hall.put(l, b.offset(2, 3, 2), Blocks.GLOWSTONE);
    Hall.put(l, b.offset(-2, 3, -2), Blocks.GLOWSTONE);
    actor(l, b.offset(2, 1, -1), "Заключённый № 404", "inmate");
    var g = EntityType.IRON_GOLEM.create(l);
    g.moveTo(b.getX() + .5, b.getY() + 1, b.getZ() + 2.5, 180, 0);
    g.setCustomName(Component.literal("Надзиратель"));
    g.setCustomNameVisible(true);
    g.setPersistenceRequired();
    g.addTag("guard");
    g.restrictTo(b.above(), 6);
    l.addFreshEntity(g);
  }

  static boolean safe(ServerLevel l, BlockPos b) {
    return l.getWorldBorder().isWithinBounds(b)
        && l.getBlockState(b.below()).is(Blocks.STONE_BRICKS)
        && l.isEmptyBlock(b)
        && l.isEmptyBlock(b.above());
  }

  static void enter(ServerPlayer p) {
    var d = data(p);
    d.remove("exit");
    d.remove("labor");
    var l = p.serverLevel();
    for (var v :
        l.getEntitiesOfClass(
            Villager.class, p.getBoundingBox().inflate(96), a -> a.getTags().contains("inmate"))) {
      var cell = v.blockPosition().west(4);
      var exit = cell.south(4);
      if (!safe(l, cell)
          || !safe(l, exit)
          || !l.getBlockState(cell.south(2)).is(Blocks.OAK_FENCE_GATE)) continue;
      d.putLong("exit", exit.asLong());
      p.stopRiding();
      p.teleportTo(cell.getX() + .5, cell.getY(), cell.getZ() + .5);
      say(p, "Труд в камере: сдайте землю командой /court work. Открытая калитка ведёт на выход.");
      return;
    }
  }

  static void leave(ServerPlayer p) {
    var d = data(p);
    if (!d.contains("exit")) return;
    var a = BlockPos.of(d.getLong("exit"));
    d.remove("exit");
    if (d.getString("world").equals(p.level().dimension().location().toString())
        && p.blockPosition().closerThan(a, 10)
        && safe(p.serverLevel(), a)) p.teleportTo(a.getX() + .5, a.getY(), a.getZ() + .5);
  }

  static int work(ServerPlayer p) {
    var d = data(p);
    if (d.getInt("jail") <= 1 || d.getBoolean("labor") || !take(p, Items.DIRT, 1)) {
      say(p, "Одна земля за пять секунд срока. Один раз за арест.");
      return 0;
    }
    d.putBoolean("labor", true);
    d.putInt("jail", Math.max(1, d.getInt("jail") - 5));
    say(p, "Принято на клумбу. Минус пять секунд!");
    return 1;
  }

  static int board(ServerPlayer p) {
    var out = new CompoundTag();
    out.putBoolean("board", true);
    out.putString("law", RULES[rule(p.serverLevel())]);
    out.putInt("rep", data(p).getInt("rep"));
    int i = 0;
    var list = new net.minecraft.nbt.ListTag();
    for (var q : p.getServer().getPlayerList().getPlayers()) {
      var d = data(q);
      if (d.getInt("stars") <= 0 || q.isSpectator()) continue;
      var row = new CompoundTag();
      row.putUUID("face", q.getUUID());
      row.putString("name", q.getScoreboardName());
      row.putInt("stars", d.getInt("stars"));
      row.putString("case", CRIMES[d.getInt("crime")]);
      list.add(row);
      if (++i == 64) break;
    }
    out.put("wanted", list);
    out.put("story", Gazette.get(p).story.copy());
    new Hearing(out).send(p);
    return 1;
  }

  static void catchPlayer(ServerPlayer p, ServerPlayer q) {
    var d = data(q);
    int stars = d.getInt("stars");
    if (stars == 0
        || p == q
        || p.isSpectator()
        || p.isCreative()
        || p.distanceTo(q) > 4
        || q.isSpectator()
        || q.isCreative()
        || d.getInt("jail") > 0
        || d.getBoolean("caught")) return;
    d.putBoolean("caught", true);
    q.addEffect(
        new net.minecraft.world.effect.MobEffectInstance(
            net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 100, 3));
    if (d.getLong("paidUntil") <= p.level().getGameTime()) {
      p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, stars));
      d.putLong("paidUntil", p.level().getGameTime() + 12000);
      say(p, "Награда за поимку: " + stars);
    }
    say(q, "Задержаны! Дело передано в суд.");
    new Hearing(d).send(q);
  }
}
