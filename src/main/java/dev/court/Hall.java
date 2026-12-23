package dev.court;

import static net.minecraft.world.level.block.Blocks.*;

import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

final class Hall {
  static boolean build(ServerPlayer p, boolean manual) {
    var l = p.serverLevel();
    if (!manual && !l.isVillage(p.blockPosition())) return false;
    if (!l.getEntitiesOfClass(
            Villager.class,
            p.getBoundingBox().inflate(96),
            v -> v.getTags().contains("court_staff"))
        .isEmpty()) return false;
    if (Gazette.get(p).hasHall(l, p.blockPosition())) return false;
    for (int i = 0; i < (manual ? 48 : 12); i++) {
      int dx = l.random.nextInt(57) - 28, dz = l.random.nextInt(57) - 28;
      if (Math.max(Math.abs(dx), Math.abs(dz)) < 11) continue;
      var b = site(l, p.blockPosition().offset(dx, 0, dz), false);
      if (b == null || !manual && !l.isVillage(b) || Gazette.get(p).hasHall(l, b)) continue;
      erect(l, b);
      Gazette.get(p).remember(l, b);
      p.sendSystemMessage(
          Component.literal("Суд открыт! Координаты " + b.toShortString() + ". Вход с юга."));
      Town.municipal(l, b, p);
      return true;
    }
    return false;
  }

  static boolean soil(ServerLevel l, BlockPos a) {
    var s = l.getBlockState(a);
    return s.is(GRASS_BLOCK) || s.is(DIRT) || s.is(COARSE_DIRT) || s.is(PODZOL);
  }

  // Inspect the entire foundation, eaves and entrance before placing a single block.
  static BlockPos site(ServerLevel l, BlockPos pos, boolean prison) {
    int w = prison ? 5 : 6, r = prison ? 4 : 5, h = prison ? 7 : 10;
    if (!l.hasChunksAt(pos.offset(-w - 1, 0, -r - 1), pos.offset(w + 1, 0, r + 2))) return null;
    var b = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos);
    if (Math.abs(b.getY() - pos.getY()) > 6
        || b.getY() + h >= l.getMaxBuildHeight()
        || b.getY() - 2 <= l.getMinBuildHeight()) return null;
    var min = b.offset(-w, 0, -r);
    var max = b.offset(w, h, r + 1);
    if (!l.getWorldBorder().isWithinBounds(min) || !l.getWorldBorder().isWithinBounds(max))
      return null;
    if (!l.getEntities(null, new AABB(min, max.offset(1, 1, 1))).isEmpty()) return null;
    for (var a : BlockPos.betweenClosed(min, b.offset(w, 0, r + 1))) {
      if (!soil(l, a.below()) && (!l.isEmptyBlock(a.below()) || !soil(l, a.below(2)))) return null;
      for (int y = 0; y <= h; y++) {
        var s = l.getBlockState(a.above(y));
        if (!s.isAir() && !s.is(GRASS) && !s.is(TALL_GRASS)) return null;
      }
    }
    return b;
  }

  static void put(ServerLevel l, BlockPos p, Block block) {
    l.setBlock(
        p,
        block == IRON_BARS || block == DARK_OAK_FENCE
            ? Block.updateFromNeighbourShapes(block.defaultBlockState(), l, p)
            : block.defaultBlockState(),
        block == IRON_BARS || block == DARK_OAK_FENCE ? 3 : 2);
  }

  static void base(ServerLevel l, BlockPos b, int w, int r, Block floor) {
    for (int x = -w; x <= w; x++)
      for (int z = -r; z <= r; z++) {
        var a = b.offset(x, 0, z);
        if (l.isEmptyBlock(a.below())) put(l, a.below(), COBBLESTONE);
        if (!l.isEmptyBlock(a)) put(l, a, AIR);
        if (l.getBlockState(a.above()).is(TALL_GRASS)) put(l, a.above(), AIR);
        put(l, a, Math.abs(x) == w || Math.abs(z) == r ? STONE_BRICKS : floor);
      }
    for (int i = -1; i <= 1; i++) stairs(l, b.offset(i, 0, r), STONE_BRICK_STAIRS, Direction.NORTH);
  }

  static void stairs(ServerLevel l, BlockPos a, Block block, Direction dir) {
    l.setBlock(a, block.defaultBlockState().setValue(StairBlock.FACING, dir), 2);
  }

  static void lamp(ServerLevel l, BlockPos a) {
    l.setBlock(a, LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true), 2);
  }

  static void erect(ServerLevel l, BlockPos b) {
    base(l, b, 6, 5, SPRUCE_PLANKS);
    // Limewashed walls, timber corners and leaded glass.
    for (int x = -5; x <= 5; x++)
      for (int z = -4; z <= 3; z++) {
        if (Math.abs(x) != 5 && z != -4 && z != 3) continue;
        if (z == 3 && Math.abs(x) <= 1) continue;
        boolean post = Math.abs(x) == 5 && (z == -4 || z == 3 || z == 0) || Math.abs(x) == 2;
        for (int y = 1; y <= 5; y++) {
          Block material =
              post
                  ? STRIPPED_DARK_OAK_LOG
                  : y == 1
                      ? STONE_BRICKS
                      : y == 5
                          ? DARK_OAK_PLANKS
                          : (Math.abs(x) == 5 || Math.abs(x) >= 3) && y <= 3
                              ? LIGHT_BLUE_STAINED_GLASS
                              : CALCITE;
          put(l, b.offset(x, y, z), material);
        }
      }
    // Broad south portico with carved plinths.
    for (int x : new int[] {-5, -2, 2, 5}) {
      for (int y = 1; y <= 5; y++)
        put(
            l,
            b.offset(x, y, 4),
            y == 1 ? CHISELED_STONE_BRICKS : y == 5 ? SMOOTH_SANDSTONE : QUARTZ_PILLAR);
      if (Math.abs(x) == 5)
        l.setBlock(
            b.offset(x, 1, 5),
            FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
            2);
    }
    for (int x = -5; x <= 5; x++) {
      put(l, b.offset(x, 5, 4), SMOOTH_SANDSTONE);
      put(l, b.offset(x, 5, 3), DARK_OAK_PLANKS);
    }
    for (int x = -6; x <= 6; x++) {
      int rise = (6 - Math.abs(x)) / 2;
      for (int z = -5; z <= 5; z++) {
        var a = b.offset(x, 6 + rise, z);
        if (Math.abs(x) % 2 == 0 && x != 0)
          stairs(l, a, DEEPSLATE_TILE_STAIRS, x < 0 ? Direction.EAST : Direction.WEST);
        else put(l, a, DEEPSLATE_TILES);
        if (z == -4 || z == 4)
          for (int y = 6; y < 6 + rise; y++) put(l, b.offset(x, y, z), CALCITE);
        if (Math.abs(x) < 5 && z > -4 && z < 4) put(l, b.offset(x, 5, z), STRIPPED_SPRUCE_WOOD);
      }
    }
    // Brass scales silhouetted on the pediment.
    for (int x = -2; x <= 2; x++) put(l, b.offset(x, 7, 5), DARK_OAK_FENCE);
    for (int x : new int[] {-2, 2}) put(l, b.offset(x, 6, 5), GOLD_BLOCK);
    put(l, b.offset(0, 6, 5), CHISELED_STONE_BRICKS);
    put(l, b.offset(0, 7, 5), GOLD_BLOCK);
    for (int side : new int[] {-1, 1}) {
      lamp(l, b.offset(side, 4, 4));
      lamp(l, b.offset(3 * side, 4, 1));
      lamp(l, b.offset(2 * side, 4, -2));
      for (int h = 1; h <= 3; h++) put(l, b.offset(4 * side, h, -3), BOOKSHELF);
      for (int z = 0; z <= 2; z += 2) {
        for (int i = 2; i <= 3; i++)
          stairs(l, b.offset(i * side, 1, z), DARK_OAK_STAIRS, Direction.SOUTH);
        put(l, b.offset(side * 4, 1, z), DARK_OAK_FENCE);
      }
      put(l, b.offset(side * 4, 1, -1), BARREL);
      put(l, b.offset(side * 4, 2, -1), LANTERN);
    }
    for (int x = -3; x <= 3; x++)
      for (int z = -3; z <= -2; z++) put(l, b.offset(x, 1, z), POLISHED_ANDESITE);
    for (int x = -3; x <= 3; x++) {
      put(l, b.offset(x, 1, -1), DARK_OAK_PLANKS);
      put(l, b.offset(x, 2, -1), x == 0 ? LECTERN : DARK_OAK_SLAB);
    }
    for (int z = 0; z <= 4; z++) put(l, b.offset(0, 1, z), RED_CARPET);
    for (int y = 1; y <= 4; y++) put(l, b.offset(0, y, -4), RED_TERRACOTTA);
    put(l, b.offset(0, 4, -4), CHISELED_POLISHED_BLACKSTONE);
    put(l, b.offset(0, 3, -4), GOLD_BLOCK);
    put(l, b.offset(-1, 1, 3), LECTERN);
    Actors.post(l, b.offset(-2, 2, -2), "Прокурор Буряк", "prosecutor");
    Actors.post(l, b.offset(0, 2, -2), "Судья Клюев", "judge");
    Actors.post(l, b.offset(2, 2, -2), "Адвокат Лис", "counsel");
    var officer = net.minecraft.world.entity.EntityType.IRON_GOLEM.create(l);
    officer.moveTo(b.getX() + 4, b.getY() + 1, b.getZ() + 5.0, 0, 0);
    officer.setCustomName(Component.literal("Пристав"));
    officer.setPersistenceRequired();
    officer.restrictTo(b, 18);
    if (l.noCollision(officer)) l.addFreshEntity(officer);
    for (int j = 0; j < 4; j++)
      Actors.post(l, b.offset(j < 2 ? -3 : 3, 1, 1 + 2 * (j % 2)), Jury.NAMES[j], "juror");
  }
}
