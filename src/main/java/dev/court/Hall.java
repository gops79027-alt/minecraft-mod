package dev.court;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.npc.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

final class Hall {
  static boolean build(ServerPlayer p, boolean manual) {
    ServerLevel l = p.serverLevel();
    if (!manual && !l.isVillage(p.blockPosition())) return false;
    if (!l.getEntitiesOfClass(
            Villager.class,
            p.getBoundingBox().inflate(96),
            v -> v.getTags().contains("court_staff"))
        .isEmpty()) return false;
    for (int i = 0; i < 80; i++) {
      int x = p.getBlockX() + l.random.nextInt(49) - 24;
      int z = p.getBlockZ() + l.random.nextInt(49) - 24;
      BlockPos b = new BlockPos(x, p.getBlockY(), z);
      if (!l.hasChunksAt(b.offset(-5, 0, -5), b.offset(5, 0, 5))) continue;
      b = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, b);
      if (Math.abs(b.getY() - p.getY()) > 6 || (!manual && !l.isVillage(b))) continue;
      if (!free(l, b)) continue;
      erect(l, b);
      p.sendSystemMessage(
          Component.literal("Суд открыт! Координаты " + b.toShortString() + ". Вход с юга."));
      return true;
    }
    return false;
  }

  static boolean free(ServerLevel l, BlockPos b) {
    if (!l.getEntities(null, new AABB(b).inflate(4, 5, 4)).isEmpty()) return false;
    for (BlockPos a : BlockPos.betweenClosed(b.offset(-4, 0, -3), b.offset(4, 0, 4))) {
      if (!l.getBlockState(a.below()).is(BlockTags.DIRT)) return false;
      for (int y = 0; y < 6; y++) {
        var s = l.getBlockState(a.above(y));
        if (!s.isAir() && !s.is(Blocks.GRASS) && !s.is(Blocks.TALL_GRASS)) return false;
      }
    }
    return true;
  }

  static void erect(ServerLevel l, BlockPos b) {
    for (int x = -4; x <= 4; x++)
      for (int z = -3; z <= 3; z++) {
        BlockPos a = b.offset(x, 0, z);
        put(l, a, Blocks.POLISHED_ANDESITE);
        put(l, a.above(4), Blocks.DARK_OAK_PLANKS);
        if (Math.abs(x) <= 3 && Math.abs(z) <= 2) put(l, a.above(5), Blocks.DEEPSLATE_TILES);
        if (Math.abs(x) == 4 || z == -3 || (z == 3 && Math.abs(x) % 2 == 1)) {
          for (int y = 1; y <= 3; y++)
            put(
                l,
                a.above(y),
                z == 3
                    ? Blocks.QUARTZ_PILLAR
                    : y == 2 && Math.abs(x) + Math.abs(z) < 7 ? Blocks.GLASS : Blocks.STONE_BRICKS);
        } else if (z == -1 && Math.abs(x) <= 2) put(l, a.above(), Blocks.DARK_OAK_PLANKS);
        else if (x == 0 && z >= 0) put(l, a.above(), Blocks.RED_CARPET);
      }
    put(l, b.offset(0, 4, 3), Blocks.GOLD_BLOCK);
    for (int x : new int[] {-2, 2}) put(l, b.offset(x, 3, 1), Blocks.GLOWSTONE);
    for (int j = 0; j < 4; j++) {
      Villager juror = EntityType.VILLAGER.create(l);
      juror.moveTo(
          b.getX() + (j < 2 ? -2.5 : 3.5),
          b.getY() + 1,
          b.getZ() + .5 + 2 * (j % 2),
          j < 2 ? -90 : 90,
          0);
      juror.setCustomName(Component.literal(Jury.NAMES[j]));
      juror.setNoAi(true);
      juror.setPersistenceRequired();
      juror.addTag("court_staff");
      l.addFreshEntity(juror);
    }
    Town.municipal(l, b);
    int i = 0;
    for (String role : new String[] {"Прокурор Буряк", "Судья Клюев", "Адвокат Лис"}) {
      Villager v = EntityType.VILLAGER.create(l);
      v.moveTo(b.getX() - 1.5 + 2 * i, b.getY() + 1, b.getZ() - 1.5, 0, 0);
      v.setCustomName(Component.literal(role));
      v.setCustomNameVisible(true);
      v.setVillagerData(
          v.getVillagerData()
              .setProfession(
                  new VillagerProfession[] {
                        VillagerProfession.LIBRARIAN,
                        VillagerProfession.CLERIC,
                        VillagerProfession.CARTOGRAPHER
                      }
                      [i]));
      v.setNoAi(true);
      v.setPersistenceRequired();
      v.addTag("court_staff");
      l.addFreshEntity(v);
      i++;
    }
  }

  static void put(ServerLevel l, BlockPos a, Block block) {
    l.setBlockAndUpdate(a, block.defaultBlockState());
  }
}
