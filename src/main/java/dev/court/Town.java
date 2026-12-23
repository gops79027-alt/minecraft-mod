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
      return;
    }
    int rule = rule(l);
    if (!d.contains("notice")
        || d.getInt("notice") != rule
        || d.getLong("lastDay") != l.getDayTime() / 24000) {
      say(p, "Мэр: «Указ дня! " + RULES[rule] + "». Доска: /court board");
      d.putInt("notice", rule);
      d.putLong("lastDay", l.getDayTime() / 24000);
      d.putInt("greet", 0);
    }
    if (rule == 1 && p.tickCount % 200 == 0) {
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

  static void municipal(ServerLevel l, BlockPos b, ServerPlayer p) {
    Actors.post(l, b.offset(1, 1, 3), "Мэр Мирон", "mayor");
    for (int i = 0; i < 24; i++) {
      int dx = l.random.nextInt(45) - 22, dz = l.random.nextInt(45) - 22;
      if (Math.abs(dx) < 14 && Math.abs(dz) < 13) continue;
      var t = Hall.site(l, b.offset(dx, 0, dz), true);
      if (t == null) continue;
      prison(l, t);
      say(p, "Караульный двор: " + t.toShortString());
      return;
    }
    say(p, "Для тюрьмы не хватило места. Арест будет проходить на месте.");
  }

  static void prison(ServerLevel l, BlockPos b) {
    Hall.base(l, b, 5, 4, Blocks.STONE_BRICKS);
    for (int x = -5; x <= 5; x++)
      for (int z = -4; z <= 4; z++) {
        var a = b.offset(x, 0, z);
        boolean tower = Math.abs(x) >= 4 && Math.abs(z) >= 3;
        boolean front = z == 4;
        boolean rim = front || z == -4 || Math.abs(x) == 5;
        if (tower || rim && (!front || Math.abs(x) > 1)) {
          for (int y = 1; y <= 4; y++)
            Hall.put(
                l,
                a.above(y),
                tower
                    ? (y == 1 ? Blocks.CHISELED_STONE_BRICKS : Blocks.POLISHED_BASALT)
                    : y == 2 && Math.abs(x) != 2
                        ? Blocks.IRON_BARS
                        : (x + z + y) % 5 == 0 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS);
        } else if (z == 1 || x == 0 && z < 1) {
          if (z == 1 && x == -2) {
            Hall.put(l, a.above(), Blocks.OAK_FENCE_GATE);
            Hall.put(l, a.above(4), Blocks.DARK_OAK_PLANKS);
          } else
            for (int y = 1; y <= 4; y++)
              Hall.put(l, a.above(y), y == 4 ? Blocks.DARK_OAK_PLANKS : Blocks.IRON_BARS);
        }
        Hall.put(
            l, a.above(5), tower ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.DEEPSLATE_BRICKS);
        if (tower || rim && (x + z) % 2 == 0) Hall.put(l, a.above(6), Blocks.STONE_BRICKS);
        if (Math.abs(x) == 5 && Math.abs(z) == 4) Hall.put(l, a.above(7), Blocks.LANTERN);
      }
    for (int x = -1; x <= 1; x++) Hall.put(l, b.offset(x, 4, 4), Blocks.POLISHED_BLACKSTONE_BRICKS);
    for (int x : new int[] {-1, 1}) {
      Hall.lamp(l, b.offset(x, 3, 4));
      Hall.lamp(l, b.offset(2 * x, 4, -2));
      Hall.put(l, b.offset(4 * x, 1, -2), Blocks.SPRUCE_SLAB);
      Hall.put(l, b.offset(4 * x, 1, -1), Blocks.SPRUCE_SLAB);
      Hall.put(l, b.offset(4 * x, 1, -3), Blocks.WHITE_WOOL);
      Hall.put(l, b.offset(3 * x, 1, 3), Blocks.BARREL);
      Hall.put(l, b.offset(3 * x, 2, 3), Blocks.LANTERN);
    }
    Hall.put(l, b.offset(-3, 1, -3), Blocks.COMPOSTER);
    Hall.put(l, b.offset(3, 1, -3), Blocks.CAULDRON);
    var inmate = Actors.post(l, b.offset(2, 1, -1), "Заключённый № 404", "inmate");
    inmate.getPersistentData().putLong("cell", b.offset(-2, 1, -1).asLong());
    var g = EntityType.IRON_GOLEM.create(l);
    g.moveTo(b.getX() + .5, b.getY() + 1, b.getZ() + 2.5, 0, 0);
    g.setCustomName(Component.literal("Надзиратель"));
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
      var memory = v.getPersistentData();
      var cell =
          memory.contains("cell")
              ? BlockPos.of(memory.getLong("cell"))
              : (memory.contains("bench")
                      ? BlockPos.of(memory.getLong("bench"))
                      : v.blockPosition())
                  .west(4);
      if (!l.hasChunksAt(cell, cell.south(4))
          || !l.getEntitiesOfClass(
                  ServerPlayer.class, new net.minecraft.world.phys.AABB(cell).inflate(1.5))
              .isEmpty()) continue;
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
    out.putInt("day", (int) (p.level().getDayTime() / 24000 + 1));
    out.putInt("work", data(p).getInt("work"));
    int i = 0;
    var list = new net.minecraft.nbt.ListTag();
    for (var q : p.getServer().getPlayerList().getPlayers()) {
      var d = data(q);
      if (d.getInt("stars") <= 0 || q.isSpectator()) continue;
      var row = new CompoundTag();
      row.putUUID("face", q.getUUID());
      row.putString("name", q.getScoreboardName());
      row.putInt("stars", d.getInt("stars"));
      row.putBoolean(
          "paid",
          d.getLong("paidUntil") > p.level().getGameTime() || d.getBoolean("caught") || p == q);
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
    present(q);
  }
}
