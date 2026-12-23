package dev.court;

import static dev.court.Law.*;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;

final class Town {
  static boolean inside(ServerPlayer p) {
    return p.serverLevel().isVillage(p.blockPosition())
        || !p.level()
            .getEntitiesOfClass(
                Villager.class,
                p.getBoundingBox().inflate(24),
                v -> v.getTags().contains("court_staff"))
            .isEmpty();
  }

  static void municipal(ServerLevel l, BlockPos b, ServerPlayer p) {
    Actors.post(l, b.offset(1, 1, 3), "Мэр Мирон", "mayor");
    for (int i = 0; i < 24; i++) {
      int dx = l.random.nextInt(45) - 22, dz = l.random.nextInt(45) - 22;
      if (Math.abs(dx) < 14 && Math.abs(dz) < 13) continue;
      var t = Hall.site(l, b.offset(dx, 0, dz), true);
      if (t == null) continue;
      prison(l, t);
      Gazette.get(p).rememberCell(l, t.offset(-2, 1, -1));
      say(p, "Караульный двор: " + t.toShortString());
      return;
    }
    say(p, "Для тюрьмы не хватило места. Доступна окружная тюрьма.");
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
    return board(p, false);
  }

  static int board(ServerPlayer p, boolean laws) {
    var out = new CompoundTag();
    out.putBoolean("board", true);
    Rules.sheet(p, out);
    out.putBoolean("laws", laws);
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
    Custody.arrest(q);
    if (!d.getBoolean("caught")) return;
    q.addEffect(
        new net.minecraft.world.effect.MobEffectInstance(
            net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 100, 3));
    if (d.getLong("paidUntil") <= p.level().getGameTime()) {
      p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, stars));
      d.putLong("paidUntil", p.level().getGameTime() + 12000);
      say(p, "Награда за поимку: " + stars);
    }
    say(q, "Задержаны! Дело передано в суд.");
  }
}
