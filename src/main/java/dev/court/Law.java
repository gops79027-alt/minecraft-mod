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
    "побег из-под ареста",
    "нападение на моба",
    "убийство моба",
    "жестокое обращение",
    "похищение моба",
    "стройка без разрешения",
    "торговля в тихий час",
    "превышение скорости",
    "обед под открытым небом",
    "незаконный поводок",
    "головной убор"
  };
  final ForgeConfigSpec.IntValue chance, creeper, delay;
  final ForgeConfigSpec.BooleanValue halls;

  final ForgeConfigSpec.IntValue min, max, grace, strict;
  final Rules laws = new Rules(this);
  final Offences offences = new Offences(this);

  public Law() {
    var b = new ForgeConfigSpec.Builder();
    chance = b.comment("Вероятность доноса в процентах").defineInRange("report", 75, 0, 100);
    creeper =
        b.comment("Вероятность иска крипера каждые 5 секунд рядом")
            .defineInRange("creeper", 4, 0, 100);
    delay = b.comment("Пауза между доносами в секундах").defineInRange("cooldown", 60, 1, 600);
    halls = b.comment("Строить суды в деревнях").define("courts", true);
    min = b.comment("Минимальный интервал указов, секунд").defineInRange("lawMin", 120, 30, 3600);
    max = b.comment("Максимальный интервал указов, секунд").defineInRange("lawMax", 300, 30, 3600);
    grace = b.comment("Время на ознакомление").defineInRange("lawGrace", 20, 5, 120);
    strict =
        b.comment("Размер штрафов и сроков в процентах").defineInRange("severity", 100, 50, 200);
    MinecraftForge.EVENT_BUS.register(laws);
    MinecraftForge.EVENT_BUS.register(offences);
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
    report(p, crime, pos, null);
  }

  void report(ServerPlayer p, int crime, BlockPos pos, CompoundTag facts) {
    var l = p.serverLevel();
    var d = data(p);
    long now = l.getGameTime();
    if (p.isCreative()
        || p.isSpectator()
        || d.getInt("jail") > 0
        || d.contains("pendingCharge")
        || d.getLong("hearingUntil") > now
        || d.getInt("stage") >= 4 && d.getInt("stars") > 0) return;
    boolean urgent = facts != null && (crime == 12 || crime == 13 || crime == 0);
    if (d.getLong("next") > now && (!urgent || d.getInt("stars") == 0)) return;
    boolean seen =
        facts != null
            ? facts.getBoolean("seen")
            : !l.getEntitiesOfClass(
                    Villager.class,
                    new net.minecraft.world.phys.AABB(pos).inflate(20),
                    v -> v.isAlive() && v.hasLineOfSight(p))
                .isEmpty();
    if (crime != 5) {
      if (facts == null && !seen) return;
      int roll = chance.get();
      if (facts != null) {
        if (!seen && crime != 0) roll = roll * (facts.getBoolean("hostile") ? 1 : 2) / 4;
        if (facts.getBoolean("indirect")) roll /= 2;
      }
      if (l.random.nextInt(100) >= roll) return;
    }
    if (d.getInt("mode") != 0) {
      d.putInt("pendingCharge", crime);
      if (facts != null) d.put("pendingFacts", facts);
      say(p, "Жалоба отложена до окончания защиты. Дело клиента сохранено.");
      return;
    }
    if (d.getInt("stars") > 0) {
      if (urgent && now < d.getLong("lastUrgent") && Verdict.severity(crime) <= d.getInt("stars"))
        return;
      if (urgent) d.putLong("lastUrgent", now + 100);
      d.putInt("stars", Math.min(5, Math.max(Verdict.severity(crime), d.getInt("stars") + 1)));
      d.putInt("repeat", Math.min(5, d.getInt("repeat") + 1));
      d.putLong("next", now + 20L * delay.get());
      d.putInt("extra", crime);
      say(p, "Дополнительный эпизод — " + CRIMES[crime] + ". Розыск " + d.getInt("stars") + "/5.");
      return;
    }
    say(
        p,
        seen
            ? "Житель: «Алло, голем? Записывайте!»"
            : crime == 5 ? "Крипер требует дистанции." : "Поступила жалоба без очевидцев.");
    charge(p, crime);
    if (facts != null) d.put("facts", facts);
  }

  void charge(ServerPlayer p, int crime) {
    var d = data(p);
    if (d.getInt("mode") != 0 || d.getInt("stage") >= 4) {
      say(p, "Завершите защиту перед проверкой.");
      return;
    }
    d.remove("pendingCharge");
    d.remove("extra");
    d.remove("transport");
    d.remove("lastUrgent");
    d.remove("facts");
    if (d.contains("pendingFacts")) {
      d.put("facts", d.getCompound("pendingFacts"));
      d.remove("pendingFacts");
    }
    d.putInt("repeat", d.getLong("recordUntil") > p.level().getGameTime() ? d.getInt("record") : 0);
    var r = p.getRandom();
    int stars = Math.max(Verdict.severity(crime), Verdict.stars(d.getInt("stars")));
    if (d.getInt("repeat") > 0) stars = Math.min(5, stars + 1);
    d.putBoolean("caught", false);
    d.putInt("stars", stars);
    d.putInt("file", d.getInt("file") + 1);
    d.putInt("crime", crime);
    d.putInt("witness", r.nextBoolean() ? crime : (crime + 1 + r.nextInt(5)) % 6);
    d.putInt("event", r.nextInt(4));
    Jury.prepare(p, 0);
    d.putInt("severity", strict.get());
    d.putBoolean("credit", d.getInt("standing") >= 3);
    d.putInt("wait", 0);
    d.remove("hearingUntil");
    d.remove("arrested");
    d.remove("grace");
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
    if (!(s.getBlock() instanceof CropBlock)) laws.apply(p, 3);
    var d = data(p);
    if (s.getBlock() instanceof CropBlock && d.getInt("work") > 0) {
      d.putInt("work", d.getInt("work") - 1);
      say(
          p,
          d.getInt("work") == 0
              ? "Общественные работы завершены. Картошка вами гордится."
              : "Осталось посадок: " + d.getInt("work"));
    }
    if (!s.is(Blocks.DIRT)
        || p.isCreative()
        || d.getLong("next") > p.level().getGameTime()
        || !p.level().hasChunksAt(e.getPos().offset(-3, 0, -3), e.getPos().offset(3, 0, 3))) return;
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
      if (!a.equals(p.getRespawnPosition())
          && p.level().isNight()
          && p.serverLevel().isVillage(a)
          && p.serverLevel()
              .getPoiManager()
              .existsAtPosition(net.minecraft.world.entity.ai.village.poi.PoiTypes.HOME, a)
          && p.serverLevel().getPoiManager().getFreeTickets(a) == 0
          && p.level().getBlockState(a).getBlock() instanceof BedBlock) report(p, 3, a);
    }
  }

  @SubscribeEvent
  public void use(PlayerInteractEvent.RightClickItem e) {
    if (!(e.getEntity() instanceof ServerPlayer p)) return;
    var stack = e.getItemStack();
    if (stack.is(Court.GAVEL.get()) && p.isShiftKeyDown()) {
      Town.board(p);
      return;
    }
    if (stack.is(Court.PAPER.get()) || stack.is(Court.GAVEL.get())) open(p);
    if (stack.is(Court.CUFFS.get()))
      say(p, "Розыск: " + data(p).getInt("stars") + "/5. ПКМ по беглецу для задержания.");
  }

  @SubscribeEvent
  public void jump(net.minecraftforge.event.entity.living.LivingEvent.LivingJumpEvent e) {
    if (e.getEntity() instanceof ServerPlayer p && !p.isCreative()) laws.apply(p, 0);
  }

  @SubscribeEvent
  public void board(PlayerInteractEvent.RightClickBlock e) {
    if (e.getEntity() instanceof ServerPlayer p
        && (e.getItemStack().is(Court.PAPER.get()) || e.getItemStack().is(Court.GAVEL.get()))
        && !p.level().getBlockState(e.getPos()).is(Blocks.LECTERN)) {
      if (p.isShiftKeyDown() && e.getItemStack().is(Court.GAVEL.get())) Town.board(p);
      else open(p);
      e.setCancellationResult(InteractionResult.SUCCESS);
      e.setCanceled(true);
      return;
    }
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
    if (e.getTarget() instanceof Villager v && e.getEntity() instanceof ServerPlayer player) {
      if (v.getTags().contains("inmate")
          || v.getTags().contains("court_staff")
          || v.getTags().contains("mayor")) {
        e.setCancellationResult(InteractionResult.SUCCESS);
        e.setCanceled(true);
        if (v.getTags().contains("court_staff")
            && data(player).getInt("jail") == 0
            && (data(player).getInt("stars") > 0 || data(player).getInt("mode") != 0)) {
          Actors.call(player);
          return;
        }
        Actors.speak(player, v);
        if (v.getTags().contains("mayor")) Town.board(player);
        else if (v.getTags().contains("inmate")) {
          if (data(player).getInt("jail") > 0) Town.work(player);
        } else if (v.getTags().contains("counsel")
            && data(player).getInt("stars") == 0
            && data(player).getInt("mode") == 0) Jury.start(player, false, false);
        else open(player);
        return;
      }
      if (e.getItemStack().is(Court.GAVEL.get()) && !v.isBaby()) {
        e.setCancellationResult(InteractionResult.SUCCESS);
        e.setCanceled(true);
        if (data(player).getInt("mode") == 0 && data(player).getInt("stars") == 0)
          Jury.start(player, false, false, v);
        else open(player);
        return;
      }
    }
    if (e.getTarget().getTags().contains("mayor")) {
      e.setCancellationResult(InteractionResult.SUCCESS);
      e.setCanceled(true);
      if (e.getEntity() instanceof ServerPlayer p) Town.board(p);
      return;
    }
    if (e.getEntity() instanceof ServerPlayer p) {
      if (e.getTarget() instanceof IronGolem g
          && !g.getTags().contains("guard")
          && data(p).getInt("stars") > 0
          && !data(p).getBoolean("caught")) {
        e.setCancellationResult(InteractionResult.SUCCESS);
        e.setCanceled(true);
        Custody.arrest(p);
        return;
      }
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
    if (d.getInt("jail") > 0) say(p, "Сначала отбытие срока или /court escape");
    else if (d.getInt("stars") == 0 && d.getInt("mode") == 0)
      say(p, "Открытых дел нет. Осталось посадок: " + d.getInt("work"));
    else present(p);
    return 1;
  }

  static void present(ServerPlayer p) {
    p.getPersistentData().remove("courtIntro");
    var d = data(p);
    if (d.contains("transport")) return;
    if (d.getInt("mode") == 0 && !d.getBoolean("grace")) {
      d.putLong("hearingUntil", p.level().getGameTime() + 900);
      d.putBoolean("grace", true);
    }
    if (d.getInt("stage") == 4) {
      say(p, "Присяжные совещаются.");
      return;
    }
    var sheet = d.copy();
    sheet.putInt("funds", count(p, Items.EMERALD));
    sheet.putBoolean("seizable", seizable(p) != null);
    sheet.putInt("fee", Jury.fee(d.getInt("rep")));
    new Hearing(sheet).send(p);
  }

  static int count(ServerPlayer p, Item item) {
    return p.getInventory().items.stream()
        .filter(s -> s.is(item) && !s.hasTag())
        .mapToInt(ItemStack::getCount)
        .sum();
  }

  static Item seizable(ServerPlayer p) {
    for (Item i : new Item[] {Items.WHEAT, Items.FEATHER, Items.DIRT})
      if (count(p, i) > 0) return i;
    return null;
  }

  static boolean take(ServerPlayer p, Item item, int count) {
    var inv = p.getInventory();
    if (count(p, item) < count) return false;
    for (var s : inv.items) {
      if (!s.is(item) || s.hasTag()) continue;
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
    if (d.contains("transport") || d.getInt("stage") == 4) return 0;
    return Procession.step(this, p, answer);
  }

  int conclude(ServerPlayer p) {
    var d = data(p);
    if (d.getInt("stage") != 5) return 0;
    String answer = d.getString("answer");
    boolean won = d.getBoolean("ruling"), lawyer = answer.equals("lawyer");
    int stars = d.getInt("stars"), mode = d.getInt("mode");
    d.putInt("stage", 0);
    Gazette.publish(p, won, answer);
    d.remove("hearingUntil");
    d.putLong("next", p.level().getGameTime() + 20L * delay.get());
    Actors.respond(p, won || answer.equals("peace"));
    if (mode != 0) {
      Jury.close(p, won, answer);
      return finish(p, won, answer);
    }
    d.putInt("stars", 0);
    d.putInt("standing", Math.max(-20, Math.min(20, d.getInt("standing") + (won ? 1 : -1))));
    if (!won) {
      d.putInt("record", Math.min(5, d.getInt("repeat") + 1));
      d.putLong("recordUntil", p.level().getGameTime() + 12000);
    } else {
      d.putInt("record", 0);
      d.remove("recordUntil");
    }
    take(p, Court.PAPER.get(), 1);
    if (won)
      d.putString(
          "result", lawyer ? "Адвокат нашёл опечатку в законе." : "Присяжные приняли возражение.");
    else {
      boolean admit = answer.equals("admit");
      sentence(
          p,
          stars,
          admit,
          Verdict.penalty(
              stars,
              admit,
              count(p, Items.EMERALD) >= Procession.scale(d, Verdict.fine(stars, admit), admit),
              seizable(p) != null));
    }
    return finish(p, won, answer);
  }

  int finish(ServerPlayer p, boolean won, String answer) {
    var d = data(p);
    if (d.getInt("jail") == 0 && p.level().dimension() == Custody.DISTRICT) Custody.home(p);
    var result = new CompoundTag();
    result.putString(
        "title",
        answer.equals("peace")
            ? "Мировая"
            : won ? "Оправдание" : answer.equals("admit") ? "Дело закрыто" : "Виновен");
    result.putBoolean("win", won || answer.equals("peace"));
    result.putString("summary", d.getString("result"));
    result.putString("votes", d.getString("votes"));
    result.putString("reason", d.getString("reason"));
    result.putBoolean("jailed", d.getInt("jail") > 0);
    result.putInt("file", d.getInt("file"));
    sound(p, won ? SoundEvents.PLAYER_LEVELUP : SoundEvents.WOODEN_BUTTON_CLICK_ON);
    say(p, result.getString("title") + ". " + d.getString("result"));
    new Hearing(result).send(p);
    return 1;
  }

  void sentence(ServerPlayer p, int stars, boolean admit, int kind) {
    var d = data(p);
    int n = Procession.scale(d, Verdict.fine(stars, admit), admit);
    Item confiscated = seizable(p);
    if (kind == 0 && take(p, Items.EMERALD, n))
      d.putString("result", "Уплачен штраф. Изумрудов: " + n + ". Квитанцию съела курица.");
    else if (kind == 2 && confiscated != null && take(p, confiscated, 1))
      d.putString(
          "result",
          "В музей улик передан один предмет: "
              + (confiscated == Items.WHEAT
                  ? "пшеница"
                  : confiscated == Items.FEATHER ? "перо" : "земля")
              + ".");
    else if (kind == 3) {
      int sec = Math.min(120, Procession.scale(d, Verdict.seconds(stars, admit), admit));
      d.putInt("jail", sec);
      if (!Custody.enter(p)) {
        d.putInt("jail", 0);
        d.putInt("work", Math.min(20, d.getInt("work") + n));
        d.putInt("timeout", 300);
        d.putString(
            "result",
            "Нет свободной безопасной камеры. Вместо ареста назначены посадки: "
                + d.getInt("work"));
        return;
      }
      d.putLong("center", p.blockPosition().asLong());
      d.putString("world", p.level().dimension().location().toString());
      d.putInt("old", stars);
      d.putString(
          "result",
          "Арест на "
              + sec
              + " с. "
              + (d.contains("exit") ? "За калиткой начинается побег." : "Оставайтесь внутри круга.")
              + " Побег: /court escape");

    } else {
      d.putInt("work", Math.min(20, d.getInt("work") + n));
      d.putString(
          "result",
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
    Custody.leave(p);
    d.putInt("stars", Math.max(d.getInt("stars"), d.getInt("old")));
    say(p, "Побег! Объявлен новый розыск.");
    charge(p, 10);
    d.putInt("arrested", 20);
    return 1;
  }

  @SubscribeEvent
  public void tick(TickEvent.PlayerTickEvent e) {
    if (e.phase != TickEvent.Phase.END
        || !(e.player instanceof ServerPlayer p)
        || !p.isAlive()
        || p.isSpectator()) return;
    var d = data(p);
    var l = p.serverLevel();
    if (d.contains("transport")) {
      Custody.escort(p);
      return;
    }
    if (d.getInt("stage") >= 4) {
      Procession.tick(this, p);
      return;
    }
    if (p.tickCount % 20 != 0) return;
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
        Custody.leave(p);
        say(p, "Срок окончен! Вы свободны.");
      }
      return;
    }
    if (d.contains("pendingCharge") && d.getInt("mode") == 0 && d.getInt("stars") == 0)
      charge(p, d.getInt("pendingCharge"));
    laws.daily(p);
    offences.transport(p);
    if ((p.tickCount + p.getId() * 20) % 600 == 0
        && halls.get()
        && l.dimension() == net.minecraft.world.level.Level.OVERWORLD) Hall.build(p, false);
    if (!p.isCreative()
        && p.tickCount % 100 == 0
        && l.random.nextInt(100) < creeper.get()
        && !l.getEntitiesOfClass(
                Creeper.class, p.getBoundingBox().inflate(4), c -> c.hasLineOfSight(p))
            .isEmpty()) report(p, 5, p.blockPosition());
    int stars = d.getInt("stars");
    if (stars == 0 || d.getInt("stage") >= 4) return;
    if (d.getLong("hearingUntil") > l.getGameTime() || p.getPersistentData().contains("courtIntro"))
      return;
    int wait = d.getInt("wait") + 1;
    d.putInt("wait", wait);
    if (!d.getBoolean("caught") && wait % 120 == 0 && stars < 5) d.putInt("stars", ++stars);
    p.displayClientMessage(
        Component.literal("§6" + "★".repeat(stars) + "  §fРозыск   /court"), true);
    if (p.isCreative() || d.getBoolean("caught")) return;
    int patrol = 0;
    for (var g :
        l.getEntitiesOfClass(IronGolem.class, p.getBoundingBox().inflate(10 + stars * 6))) {
      if (g.getTags().contains("guard")) continue;
      if (g.getTarget() != null || !g.hasLineOfSight(p)) continue;
      if (++patrol > stars) break;
      g.getNavigation().moveTo(p, 1 + stars * .08);
      if (g.distanceTo(p) < 3 && wait > d.getInt("arrested")) {
        d.putInt("arrested", wait + 45);
        g.getLookControl().setLookAt(p);
        sound(p, SoundEvents.IRON_GOLEM_STEP);
        Custody.arrest(p);
        break;
      }
    }
  }

  @SubscribeEvent
  public void login(PlayerEvent.PlayerLoggedInEvent e) {
    if (e.getEntity() instanceof ServerPlayer p) {
      p.getPersistentData().remove("courtIntro");
      var d = data(p);
      if (p.level().dimension() == Custody.DISTRICT)
        say(p, "Окружной суд. Вернуться можно через /court return после освобождения.");
      if (!d.getBoolean("welcome4")) {
        d.putBoolean("welcome4", true);
        p.awardRecipesByKey(
            new net.minecraft.resources.ResourceLocation[] {
              new net.minecraft.resources.ResourceLocation(Court.ID, "gavel"),
              new net.minecraft.resources.ResourceLocation(Court.ID, "uniform"),
              new net.minecraft.resources.ResourceLocation(Court.ID, "cuffs")
            });
        say(p, "Судный день • ПКМ молотком по жителю — защита. Газета и розыск: /court board");
      }
      if (d.getInt("jail") > 0)
        say(p, "Осталось секунд под арестом: " + d.getInt("jail") + ". Побег: /court escape");
      else if (d.getInt("mode") != 0 || d.getInt("stars") > 0)
        say(p, "Дело № " + d.getInt("file") + " ждёт решения. Продолжить: /court");
    }
  }

  @SubscribeEvent
  public void commands(RegisterCommandsEvent e) {
    e.getDispatcher()
        .register(
            literal("court")
                .then(
                    literal("return")
                        .executes(
                            c -> {
                              var p = c.getSource().getPlayerOrException();
                              if (p.level().dimension() != Custody.DISTRICT
                                  || data(p).getInt("jail") > 0) return 0;
                              return Custody.home(p) ? 1 : 0;
                            }))
                .then(
                    literal("laws")
                        .executes(
                            c -> {
                              var p = c.getSource().getPlayerOrException();
                              laws.change(p, false);
                              return Town.board(p, true);
                            }))
                .then(
                    literal("decree")
                        .requires(s -> s.hasPermission(2))
                        .executes(
                            c -> {
                              var p = c.getSource().getPlayerOrException();
                              laws.change(p, true);
                              laws.daily(p);
                              return Town.board(p, true);
                            }))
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
                                say(
                                    p,
                                    "Нужен свободный участок 13×12 в 96 блоках от другого суда.");
                              return 1;
                            }))
                .then(
                    literal("jail")
                        .requires(s -> s.hasPermission(2))
                        .executes(
                            c -> {
                              var p = c.getSource().getPlayerOrException();
                              if (data(p).getInt("mode") != 0 || data(p).getInt("jail") > 0)
                                return 0;
                              sentence(p, 1, false, 3);
                              say(p, data(p).getString("result"));
                              return 1;
                            })));
  }
}
