package dev.court;

import static dev.court.Law.*;

import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

final class Custody {
  static final ResourceKey<Level> DISTRICT =
      ResourceKey.create(Registries.DIMENSION, new ResourceLocation(Court.ID, "district"));
  static final BlockPos HUB = new BlockPos(8, -60, 8);

  // Each room is prepared once. Never replace a building or a player's blocks on a later visit.
  static ServerLevel reserve(ServerPlayer p) {
    ServerLevel l = p.getServer().getLevel(DISTRICT);
    if (l == null) return null;
    for (int x = 0; x <= 1; x++) for (int z = 0; z <= 1; z++) l.getChunk(x, z);
    if (!Gazette.get(p).hasHall(l, HUB)) {
      var yard = HUB.east(15);
      if (Hall.site(l, HUB, false) == null || Hall.site(l, yard, true) == null) return null;
      Hall.erect(l, HUB);
      Actors.post(l, HUB.offset(1, 1, 3), "Мэр Мирон", "mayor");
      Town.prison(l, yard);
      Gazette.get(p).remember(l, HUB);
    }
    return l;
  }

  static boolean safe(ServerPlayer p, ServerLevel l, BlockPos a) {
    if (!l.hasChunkAt(a)
        || !l.getWorldBorder().isWithinBounds(a)
        || l.isOutsideBuildHeight(a.above())) return false;
    var floor = l.getBlockState(a.below());
    if (!floor.isFaceSturdy(l, a.below(), Direction.UP)
        || floor.is(Blocks.MAGMA_BLOCK)
        || floor.is(Blocks.CAMPFIRE)
        || floor.is(Blocks.SOUL_CAMPFIRE)
        || floor.is(Blocks.CACTUS)
        || !floor.getFluidState().isEmpty()) return false;
    if ((!l.isEmptyBlock(a) && !l.getBlockState(a).is(Blocks.RED_CARPET))
        || !l.isEmptyBlock(a.above())) return false;
    var box =
        new AABB(
            a.getX() + .16,
            a.getY() + .07,
            a.getZ() + .16,
            a.getX() + .84,
            a.getY() + 2.1,
            a.getZ() + .84);
    return l.noCollision(p, box)
        && l.getEntitiesOfClass(
                LivingEntity.class, box, e -> e != p && e.isAlive() && !e.isSpectator())
            .isEmpty();
  }

  static boolean move(ServerPlayer p, ServerLevel l, BlockPos a, float yaw, float pitch) {
    if (!safe(p, l, a) || !p.isAlive() || p.isSleeping()) return false;
    p.closeContainer();
    p.stopRiding();
    p.stopFallFlying();
    p.setDeltaMovement(0, 0, 0);
    p.fallDistance = 0;
    p.teleportTo(l, a.getX() + .5, a.getY() + .07, a.getZ() + .5, yaw, pitch);
    return p.level() == l && p.blockPosition().equals(a);
  }

  static void remember(ServerPlayer p) {
    var d = data(p);
    if (p.level().dimension() == DISTRICT || d.contains("origin")) return;
    d.putLong("origin", p.blockPosition().asLong());
    d.putString("from", p.level().dimension().location().toString());
    d.putFloat("facing", p.getYRot());
  }

  static void clear(ServerPlayer p) {
    var d = data(p);
    d.remove("origin");
    d.remove("from");
    d.remove("facing");
  }

  static boolean home(ServerPlayer p) {
    var d = data(p);
    if (p.level().dimension() != DISTRICT) {
      clear(p);
      return false;
    }
    if (d.getInt("jail") > 0) return false;
    var server = p.getServer();
    var id = ResourceLocation.tryParse(d.getString("from"));
    var origin = id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    for (int pass = 0; pass < 2; pass++) {
      if (pass == 0 && (origin == null || origin.dimension() == DISTRICT)) continue;
      ServerLevel l = pass == 0 ? origin : server.overworld();
      var center = pass == 0 ? BlockPos.of(d.getLong("origin")) : l.getSharedSpawnPos();
      l.getChunkAt(center);
      for (var a : BlockPos.withinManhattan(center, 7, 5, 7)) {
        if (move(p, l, a.immutable(), d.getFloat("facing"), 0)) {
          clear(p);
          return true;
        }
      }
    }
    say(p, "Точка возврата перекрыта. Повторите /court return.");
    return false;
  }

  static boolean hall(ServerPlayer p, ServerLevel l, BlockPos center) {
    var staff =
        l.getEntitiesOfClass(
            Villager.class,
            new AABB(center).inflate(96),
            v -> v.isAlive() && v.getTags().contains("court_staff"));
    staff.sort(java.util.Comparator.comparingDouble(v -> v.blockPosition().distSqr(center)));
    for (var v : staff) {
      if (!v.getTags().contains("judge")) continue;
      if (staff.stream()
              .noneMatch(n -> n.distanceToSqr(v) < 64 && n.getTags().contains("prosecutor"))
          || staff.stream()
                  .filter(n -> n.distanceToSqr(v) < 81 && n.getTags().contains("juror"))
                  .count()
              < 4) continue;
      var pos =
          v.getPersistentData().contains("bench")
              ? BlockPos.of(v.getPersistentData().getLong("bench"))
              : v.blockPosition();
      for (int z : new int[] {4, 3, 2})
        for (int x : new int[] {0, -1, 1})
          if (move(p, l, pos.offset(x, -1, z), 180, -12)) return true;
    }
    return false;
  }

  static void arrest(ServerPlayer p) {
    var d = data(p);
    if (d.getInt("stars") == 0
        || d.getInt("jail") > 0
        || p.isSpectator()
        || p.isSleeping()
        || d.getBoolean("caught")) return;
    if (d.getInt("stage") >= 4) return;
    d.putBoolean("caught", true);
    if (hall(p, p.serverLevel(), p.blockPosition())) {
      arrived(p);
      return;
    }
    var backup = reserve(p);
    if (backup != null) {
      backup
          .getChunkSource()
          .addRegionTicket(TicketType.PORTAL, new net.minecraft.world.level.ChunkPos(HUB), 3, HUB);
      d.putInt("transport", 80);
      say(p, "Пристав вызвал конвой в окружной суд.");
    } else failed(p);
  }

  static void escort(ServerPlayer p) {
    var d = data(p);
    int left = d.getInt("transport") - 1;
    if (d.getInt("stars") <= 0 || d.getInt("stage") >= 4 || d.getInt("jail") > 0) {
      d.remove("transport");
      return;
    }
    d.putInt("transport", left);
    if (left % 5 != 0) return;
    var l = p.getServer().getLevel(DISTRICT);
    if (l != null) {
      remember(p);
      if (hall(p, l, HUB)) {
        arrived(p);
        return;
      }
    }
    if (left <= 0) failed(p);
  }

  static void failed(ServerPlayer p) {
    data(p).remove("transport");
    if (p.level().dimension() != DISTRICT) clear(p);
    say(p, "Зал перекрыт. Выездное заседание по повестке.");
    present(p);
  }

  static void arrived(ServerPlayer p) {
    data(p).remove("transport");
    say(p, "Пристав доставил вас в зал суда. Esc — перерыв, /court — продолжить.");
    Actors.call(p);
  }

  static boolean cell(ServerPlayer p, ServerLevel l, BlockPos a) {
    var exit = a.south(4);
    if (!l.hasChunksAt(a, exit)
        || !safe(p, l, exit)
        || !l.getBlockState(a.south(2)).is(Blocks.OAK_FENCE_GATE)
        || !l.getBlockState(a.below()).is(Blocks.STONE_BRICKS)
        || !l.getBlockState(a.east(2)).is(Blocks.IRON_BARS)
        || !l.getEntitiesOfClass(ServerPlayer.class, new AABB(a).inflate(1.7), v -> v != p)
            .isEmpty()) return false;
    if (!move(p, l, a, 0, 18)) return false;
    var gate = a.south(2);
    var state = l.getBlockState(gate);
    if (state.is(Blocks.OAK_FENCE_GATE)
        && state.getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN)
        && !l.hasNeighborSignal(gate)
        && l.getEntitiesOfClass(LivingEntity.class, new AABB(gate).expandTowards(0, 1, 0))
            .isEmpty())
      l.setBlock(
          gate, state.setValue(net.minecraft.world.level.block.FenceGateBlock.OPEN, false), 3);
    data(p).putLong("exit", exit.asLong());
    say(p, "Вы в камере. Сдайте землю командой /court work или откройте калитку для побега.");
    return true;
  }

  static boolean enter(ServerPlayer p) {
    var d = data(p);
    d.remove("exit");
    d.remove("labor");
    var l = p.serverLevel();
    for (var a : Gazette.get(p).cells(l, p.blockPosition())) if (cell(p, l, a)) return true;
    for (var v :
        l.getEntitiesOfClass(
            Villager.class, p.getBoundingBox().inflate(96), a -> a.getTags().contains("inmate"))) {
      var memory = v.getPersistentData();
      if (memory.contains("cell") && cell(p, l, BlockPos.of(memory.getLong("cell")))) return true;
    }
    var backup = reserve(p);
    if (backup != null) {
      remember(p);
      if (cell(p, backup, HUB.offset(13, 1, -1))) return true;
    }
    if (p.level().dimension() != DISTRICT) clear(p);
    return false;
  }

  static void leave(ServerPlayer p) {
    var d = data(p);
    if (!d.contains("exit")) return;
    var a = BlockPos.of(d.getLong("exit"));
    d.remove("exit");
    if (p.level().dimension() == DISTRICT && home(p)) return;
    if (!d.getString("world").equals(p.level().dimension().location().toString())
        || !p.blockPosition().closerThan(a, 10)) return;
    // The gate is offset from the central passage. Prefer the public path beyond the facade.
    for (int z = 3; z <= 5; z++)
      for (int x : new int[] {2, 1, 3})
        for (int y : new int[] {-1, 0, -2})
          if (move(p, p.serverLevel(), a.offset(x, y, z), 180, -10)) return;
    for (int dz = 0; dz < 6; dz++)
      for (int x : new int[] {0, 1, -1, 2, -2})
        if (move(p, p.serverLevel(), a.offset(x, 0, dz), -90, 0)) return;
    say(p, "Вы свободны. Выход перекрыт, откройте калитку или сломайте решётку.");
  }
}
