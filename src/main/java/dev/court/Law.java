package dev.court;

import static com.mojang.brigadier.arguments.IntegerArgumentType.*;
import static net.minecraft.commands.Commands.*;

import com.mojang.brigadier.arguments.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraftforge.common.*;
import net.minecraftforge.event.*;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

public class Law {
  static final String[] CRIMES = {
    "убийство курицы",
    "кража урожая",
    "разбитое окно",
    "сон в чужой кровати",
    "дом из грязи",
    "тесный контакт с крипером",
    "запрещённый прыжок",
    "золотая броня",
    "невежливость к голему",
    "незаконное владение Краем",
    "побег из-под ареста"
  };
  final ForgeConfigSpec.IntValue chance, creeper, delay;
  final ForgeConfigSpec.BooleanValue halls;

  public Law() {
    var b = new ForgeConfigSpec.Builder();
    chance = b.comment("Вероятность доноса в процентах").defineInRange("report", 75, 0, 100);
    creeper =
        b.comment("Вероятность иска крипера каждые 5 секунд рядом")
            .defineInRange("creeper", 8, 0, 100);
    delay = b.comment("Пауза между доносами в секундах").defineInRange("cooldown", 30, 1, 600);
    halls = b.comment("Строить суды в деревнях").define("courts", true);
    ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, b.build());
  }

  static CompoundTag data(ServerPlayer p) {
    var root = p.getPersistentData();
    if (!root.contains(Player.PERSISTED_NBT_TAG))
      root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
    var saved = root.getCompound(Player.PERSISTED_NBT_TAG);
    if (!saved.contains(Court.ID)) saved.put(Court.ID, new CompoundTag());
    return saved.getCompound(Court.ID);
  }

  static void say(ServerPlayer p, String text) {
    p.sendSystemMessage(Component.literal("§6⚖ §r" + text));
  }

  static void sound(ServerPlayer p, SoundEvent s) {
    p.serverLevel().playSound(null, p.blockPosition(), s, SoundSource.PLAYERS, 0.8f, 1);
  }

  void report(ServerPlayer p, int crime, BlockPos pos) {
    var l = p.serverLevel();
    if (p.isCreative()
        || p.isSpectator()
        || data(p).getInt("jail") > 0
        || data(p).getLong("next") > l.getGameTime()) return;
    if (crime != 5) {
      if (l.random.nextInt(100) >= chance.get()) return;
      boolean seen =
          !l.getEntitiesOfClass(
                  Villager.class,
                  new net.minecraft.world.phys.AABB(pos).inflate(20),
                  v -> v.isAlive() && v.hasLineOfSight(p))
              .isEmpty();
      if (!seen && crime != 0) return;
      say(p, seen ? "Житель: «Алло, голем? Записывайте!»" : "Куриная почта донесла на вас.");
    }
    charge(p, crime);
  }

  void charge(ServerPlayer p, int crime) {
    var d = data(p);
    if (d.getInt("mode") != 0) {
      say(p, "Заседание прервано новым обвинением.");
      d.putInt("mode", 0);
    }
    var r = p.getRandom();
    int stars = Math.max(crime == 0 ? 2 : 1, Verdict.stars(d.getInt("stars")));
    d.putBoolean("caught", false);
    d.putInt("stars", stars);
    d.putInt("file", d.getInt("file") + 1);
    d.putInt("crime", crime);
    d.putInt("witness", r.nextBoolean() ? crime : (crime + 1 + r.nextInt(5)) % 6);
    d.putInt("event", r.nextInt(4));
    Jury.prepare(p, 0);
    d.putInt("wait", 0);
    d.putLong("next", p.level().getGameTime() + 20L * delay.get());
    if (!p.getInventory().contains(new ItemStack(Court.PAPER.get())))
      p.getInventory().placeItemBackInInventory(new ItemStack(Court.PAPER.get()));
    say(
        p,
        "§c"
            + "★".repeat(stars)
            + " §fПовестка: "
            + CRIMES[crime]
            + ". ПКМ по повестке или /court");
    sound(p, SoundEvents.BELL_BLOCK);
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public void death(LivingDeathEvent e) {
    if (e.getEntity() instanceof Chicken c && e.getSource().getEntity() instanceof ServerPlayer p)
      report(p, 0, c.blockPosition());
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public void broken(BlockEvent.BreakEvent e) {
    if (!(e.getPlayer() instanceof ServerPlayer p)) return;
    var s = e.getState();
    if (s.getBlock() instanceof CropBlock c && c.isMaxAge(s)) report(p, 1, e.getPos());
    if (s.is(Tags.Blocks.GLASS) || s.is(Tags.Blocks.GLASS_PANES)) report(p, 2, e.getPos());
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public void placed(BlockEvent.EntityPlaceEvent e) {
    if (!(e.getEntity() instanceof ServerPlayer p)) return;
    var s = e.getPlacedBlock();
    var d = data(p);
    if (s.getBlock() instanceof CropBlock && d.getInt("work") > 0) {
      d.putInt("work", d.getInt("work") - 1);
      say(
          p,
          d.getInt("work") == 0
              ? "Общественные работы завершены. Картошка вами гордится."
              : "Осталось посадок: " + d.getInt("work"));
    }
    if (!s.is(Blocks.DIRT)) return;
    int n = 0;
    var a = e.getPos();
    for (var b : BlockPos.betweenClosed(a.offset(-3, -2, -3), a.offset(3, 2, 3))) {
      if (e.getLevel().getBlockState(b).is(Blocks.DIRT)
          && e.getLevel().getBlockState(b.below()).isAir()) n++;
    }
    if (n >= 6) report(p, 4, a);
  }

  @SubscribeEvent
  public void sleep(PlayerSleepInBedEvent e) {
    if (e.getEntity() instanceof ServerPlayer p && e.getPos() != null) {
      BlockPos a = e.getPos();
      if (!a.equals(p.getRespawnPosition()) && p.level().isNight()) report(p, 3, a);
    }
  }

  @SubscribeEvent
  public void use(PlayerInteractEvent.RightClickItem e) {
    if (!(e.getEntity() instanceof ServerPlayer p)) return;
    var stack = e.getItemStack();
    if (stack.is(Court.GAVEL.get())) sound(p, SoundEvents.ANVIL_LAND);
    if (stack.is(Court.PAPER.get()) || stack.is(Court.GAVEL.get())) open(p);
    if (stack.is(Court.CUFFS.get()))
      say(p, "Розыск: " + data(p).getInt("stars") + "/5. ПКМ по беглецу для задержания.");
  }

  @SubscribeEvent
  public void jump(net.minecraftforge.event.entity.living.LivingEvent.LivingJumpEvent e) {
    if (e.getEntity() instanceof ServerPlayer p
        && Town.rule(p.serverLevel()) == 0
        && Town.inside(p)) report(p, 6, p.blockPosition());
  }

  @SubscribeEvent
  public void board(PlayerInteractEvent.RightClickBlock e) {
    if (e.getEntity() instanceof ServerPlayer p
        && p.level().getBlockState(e.getPos()).is(Blocks.LECTERN)
        && !p.level()
            .getEntitiesOfClass(
                Villager.class,
                new net.minecraft.world.phys.AABB(e.getPos()).inflate(6),
                v -> v.getTags().contains("mayor"))
            .isEmpty()) {
      e.setCancellationResult(InteractionResult.SUCCESS);
      e.setCanceled(true);
      Town.board(p);
    }
  }

  @SubscribeEvent
  public void talk(PlayerInteractEvent.EntityInteract e) {
    if (e.getTarget().getTags().contains("mayor")) {
      e.setCancellationResult(InteractionResult.SUCCESS);
      e.setCanceled(true);
      if (e.getEntity() instanceof ServerPlayer p) Town.board(p);
      return;
    }
    if (e.getEntity() instanceof ServerPlayer p) {
      if (e.getTarget() instanceof IronGolem && data(p).getInt("greet") >= 0) {
        data(p).putInt("greet", -1);
        say(p, "Голем: «Здравия желаю, гражданин!»");
      }
      if (e.getTarget() instanceof ServerPlayer q && e.getItemStack().is(Court.CUFFS.get()))
        Town.catchPlayer(p, q);
    }
    if (e.getTarget().getTags().contains("court_staff")
        || (e.getTarget() instanceof IronGolem && e.getItemStack().is(Court.CUFFS.get()))) {
      e.setCancellationResult(InteractionResult.SUCCESS);
      e.setCanceled(true);
      if (e.getEntity() instanceof ServerPlayer p) open(p);
    }
  }

  int open(ServerPlayer p) {
    var d = data(p);
    if (d.getInt("stars") == 0 && d.getInt("mode") == 0)
      say(p, "Открытых дел нет. Осталось посадок: " + d.getInt("work"));
    else if (d.getInt("jail") > 0) say(p, "Сначала отбытие срока или /court escape");
    else new Hearing(d).send(p);
    return 1;
  }

  static boolean take(ServerPlayer p, Item item, int count) {
    var inv = p.getInventory();
    if (inv.items.stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum() < count)
      return false;
    for (var s : inv.items) {
      if (!s.is(item)) continue;
      int n = Math.min(count, s.getCount());
      s.shrink(n);
      count -= n;
      if (count == 0) break;
    }
    return count == 0;
  }

  int plea(ServerPlayer p, int file, String answer) {
    var d = data(p);
    int stars = d.getInt("stars");
    int mode = d.getInt("mode");
    if ((stars == 0 && mode == 0) || file != d.getInt("file") || d.getInt("jail") > 0) return 0;
    if (answer.equals("ask") || answer.equals("look")) return Jury.investigate(p, answer);
    if (!java.util.Set.of("object", "admit", "lawyer", "evidence", "peace").contains(answer))
      return 0;
    if ((answer.equals("peace") && mode != 2) || (answer.equals("lawyer") && mode != 0)) return 0;
    if (answer.equals("evidence") && !d.getBoolean("looked")) return 0;
    boolean lawyer = answer.equals("lawyer");
    if (lawyer && !take(p, Items.EMERALD, 3)) {
      say(p, "Адвокат: «В долг защищаю только родственников». Нужно 3 изумруда.");
      return 0;
    }
    boolean fraud = lawyer && p.getRandom().nextInt(5) == 0;
    if (fraud) say(p, "Адвокат исчез. На стуле осталась накладная борода.");
    boolean won = Jury.decide(p, answer, fraud);
    Gazette.publish(p, won, answer);
    if (mode != 0) return Jury.close(p, won, answer);
    d.putInt("stars", 0);
    take(p, Court.PAPER.get(), 1);
    sound(p, SoundEvents.ANVIL_USE);
    if (won)
      say(
          p,
          "§aОправдан! "
              + (lawyer ? "Адвокат нашёл опечатку в законе." : "Присяжные приняли возражение."));
    else sentence(p, stars, answer.equals("admit"), p.getRandom().nextInt(4));
    return 1;
  }

  void sentence(ServerPlayer p, int stars, boolean admit, int kind) {
    var d = data(p);
    int n = Verdict.fine(stars, admit);
    if (kind == 0 && take(p, Items.EMERALD, n)) say(p, "Штраф уплачен. Изумрудов: " + n);
    else if (kind == 2
        && !admit
        && (take(p, Items.WHEAT, 1) || take(p, Items.FEATHER, 1) || take(p, Items.DIRT, 1)))
      say(p, "Один предмет конфискован в пользу музея улик.");
    else if (kind == 3) {
      int sec = Verdict.seconds(stars, admit);
      d.putInt("jail", sec);
      Town.enter(p);
      d.putLong("center", p.blockPosition().asLong());
      d.putString("world", p.level().dimension().location().toString());
      d.putInt("old", stars);
      say(p, "Вы под арестом на " + sec + " с. Выход за 4 блока или /court escape — побег!");
    } else {
      d.putInt("work", Math.min(20, d.getInt("work") + n));
      say(
          p,
          "Общественные работы. Посадите культуры: "
              + d.getInt("work")
              + ". Срок давности — 5 минут.");
      d.putInt("timeout", 300);
    }
  }

  int escape(ServerPlayer p) {
    var d = data(p);
    if (d.getInt("jail") <= 0) return 0;
    d.putInt("jail", 0);
    Town.leave(p);
    d.putInt("stars", Math.max(d.getInt("stars"), d.getInt("old")));
    say(p, "Побег! Объявлен новый розыск.");
    charge(p, 10);
    return 1;
  }

  @SubscribeEvent
  public void tick(TickEvent.PlayerTickEvent e) {
    if (e.phase != TickEvent.Phase.END
        || !(e.player instanceof ServerPlayer p)
        || p.tickCount % 20 != 0
        || !p.isAlive()
        || p.isSpectator()) return;
    var d = data(p);
    var l = p.serverLevel();
    if (d.getInt("work") > 0) {
      int t = d.getInt("timeout") - 1;
      d.putInt("timeout", t);
      if (t <= 0) {
        d.putInt("work", 0);
        say(p, "Амнистия по случаю дня картофеля.");
      } else if (t % 30 == 0) say(p, "Общественные работы. Осталось посадок: " + d.getInt("work"));
    }
    int jail = d.getInt("jail");
    if (jail > 0) {
      var b = BlockPos.of(d.getLong("center"));
      if (!d.getString("world").equals(l.dimension().location().toString())
          || !p.blockPosition().closerThan(b, 4.1)
          || d.contains("exit") && p.getZ() > b.getZ() + 2.85) {
        escape(p);
        return;
      }
      if (!d.contains("exit"))
        for (int i = 0; i < 32; i++) {
          double angle = i * Math.PI / 16;
          l.sendParticles(
              net.minecraft.core.particles.ParticleTypes.END_ROD,
              b.getX() + .5 + 4 * Math.cos(angle),
              b.getY() + .8,
              b.getZ() + .5 + 4 * Math.sin(angle),
              4,
              0,
              .7,
              0,
              0);
        }
      String period =
          l.getDayTime() % 24000 < 6000
              ? "Подъём"
              : l.getDayTime() % 24000 < 12000 ? "Работы" : "Отбой";
      if (l.getDayTime() % 24000 < 6000 && jail % 10 == 0) p.getFoodData().eat(1, .2f);
      p.displayClientMessage(
          Component.literal(period + " • Арест • " + jail + " с   |   Побег: /court escape"), true);
      d.putInt("jail", jail - 1);
      if (jail == 1) {
        Town.leave(p);
        say(p, "Срок окончен! Вы свободны.");
      }
      return;
    }
    Town.daily(p, this);
    if (p.tickCount % 600 == 0
        && halls.get()
        && l.dimension() == net.minecraft.world.level.Level.OVERWORLD) Hall.build(p, false);
    if (p.tickCount % 100 == 0
        && l.random.nextInt(100) < creeper.get()
        && !l.getEntitiesOfClass(
                Creeper.class, p.getBoundingBox().inflate(4), c -> c.hasLineOfSight(p))
            .isEmpty()) report(p, 5, p.blockPosition());
    int stars = d.getInt("stars");
    if (stars == 0) return;
    int wait = d.getInt("wait") + 1;
    d.putInt("wait", wait);
    if (wait % 60 == 0 && stars < 5) d.putInt("stars", ++stars);
    p.displayClientMessage(
        Component.literal("§6" + "★".repeat(stars) + "  §fРозыск   /court"), true);
    if (p.isCreative()) return;
    int patrol = 0;
    for (var g :
        l.getEntitiesOfClass(IronGolem.class, p.getBoundingBox().inflate(10 + stars * 6))) {
      if (g.getTags().contains("guard")) continue;
      if (++patrol > stars) break;
      if (g.getTarget() != null) continue;
      g.getNavigation().moveTo(p, 1 + stars * .08);
      if (g.distanceTo(p) < 3 && wait % 10 == 1) {
        say(p, "Голем: «Стоять! Предъявите ваши лапы. В суд — /court»");
        if (!p.getInventory().contains(new ItemStack(Court.PAPER.get())))
          p.getInventory().placeItemBackInInventory(new ItemStack(Court.PAPER.get()));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, stars - 1));
        sound(p, SoundEvents.IRON_GOLEM_STEP);
        break;
      }
    }
  }

  @SubscribeEvent
  public void commands(RegisterCommandsEvent e) {
    e.getDispatcher()
        .register(
            literal("court")
                .executes(c -> open(c.getSource().getPlayerOrException()))
                .then(
                    literal("board")
                        .executes(c -> Town.board(c.getSource().getPlayerOrException())))
                .then(
                    literal("work").executes(c -> Town.work(c.getSource().getPlayerOrException())))
                .then(
                    literal("defend")
                        .executes(
                            c -> Jury.start(c.getSource().getPlayerOrException(), false, false)))
                .then(
                    literal("dragon")
                        .executes(
                            c -> Jury.start(c.getSource().getPlayerOrException(), true, false)))
                .then(
                    literal("demo")
                        .requires(s -> s.hasPermission(2))
                        .then(
                            argument("mode", integer(1, 2))
                                .executes(
                                    c ->
                                        Jury.start(
                                            c.getSource().getPlayerOrException(),
                                            getInteger(c, "mode") == 2,
                                            true))))
                .then(literal("escape").executes(c -> escape(c.getSource().getPlayerOrException())))
                .then(
                    literal("plea")
                        .then(
                            argument("file", integer())
                                .then(
                                    argument("answer", StringArgumentType.word())
                                        .executes(
                                            c ->
                                                plea(
                                                    c.getSource().getPlayerOrException(),
                                                    getInteger(c, "file"),
                                                    StringArgumentType.getString(c, "answer"))))))
                .then(
                    literal("test")
                        .requires(s -> s.hasPermission(2))
                        .then(
                            argument("crime", integer(0, 8))
                                .executes(
                                    c -> {
                                      var p = c.getSource().getPlayerOrException();
                                      charge(p, getInteger(c, "crime"));
                                      return 1;
                                    })))
                .then(
                    literal("hall")
                        .requires(s -> s.hasPermission(2))
                        .executes(
                            c -> {
                              var p = c.getSource().getPlayerOrException();
                              if (!Hall.build(p, true))
                                say(p, "Нужна свободная ровная трава 9×8 вдали от другого суда.");
                              return 1;
                            }))
                .then(
                    literal("jail")
                        .requires(s -> s.hasPermission(2))
                        .executes(
                            c -> {
                              var p = c.getSource().getPlayerOrException();
                              sentence(p, 1, false, 3);
                              return 1;
                            })));
  }
}
