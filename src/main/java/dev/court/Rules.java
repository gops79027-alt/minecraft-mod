package dev.court;

import static dev.court.Law.*;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.*;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.eventbus.api.*;

final class Rules {
  static final int[] CODES = {6, 7, 8, 15, 16, 17, 18, 19, 20};
  static final String[] LABELS = {
    "Не прыгать",
    "Снять золотую броню",
    "Приветствовать голема",
    "Не ставить блоки",
    "Не торговать с жителями",
    "Не бегать",
    "Не есть на улице",
    "Не брать мобов на поводок",
    "Снять любой шлем"
  };
  static final String[] HINTS = {
    "Даже через забор. Пользуйтесь калиткой.",
    "Любая часть золотого комплекта.",
    "ПКМ по голему за 10 секунд после встречи.",
    "Растения и общественные работы разрешены.",
    "Дождитесь отмены перед покупкой.",
    "Передвигайтесь шагом.",
    "Ешьте под крышей.",
    "Оставьте поводок в сумке.",
    "На заседание приходят без шляпы."
  };
  final Law law;

  Rules(Law l) {
    law = l;
  }

  static int[] current(ServerPlayer p) {
    var g = Gazette.get(p);
    return g.laws.getIntArray("ids");
  }

  static boolean active(ServerPlayer p, int id) {
    var g = Gazette.get(p);
    return contains(g.laws.getIntArray("ids"), id);
  }

  void change(ServerPlayer p, boolean force) {
    var g = Gazette.get(p);
    var st = g.laws;
    long now = p.level().getGameTime();
    if (!force && now < st.getLong("next") && st.getIntArray("ids").length > 0) return;
    var prior = current(p);
    var r = p.getRandom();
    int first;
    do first = r.nextInt(CODES.length);
    while (contains(prior, first));
    int[] ids = new int[3];
    ids[0] = first;
    for (int i = 1; i < 3; i++) {
      if (prior.length >= i) ids[i] = prior[i - 1];
      else {
        int id;
        do id = r.nextInt(CODES.length);
        while (contains(ids, id));
        ids[i] = id;
      }
    }
    int min = law.min.get(), max = Math.max(min, law.max.get());
    st.putIntArray("ids", ids);
    st.putLong("next", now + 20L * (min + r.nextInt(max - min + 1)));
    st.putInt("edition", st.getInt("edition") + 1);
    g.setDirty();
  }

  static boolean contains(int[] xs, int value) {
    for (int i : xs) if (i == value) return true;
    return false;
  }

  void apply(ServerPlayer p, int id) {
    if (!active(p, id) || !Town.inside(p)) return;
    var d = data(p);
    if (d.getInt("edition") != Gazette.get(p).laws.getInt("edition")
        || p.level().getGameTime() < d.getLong("readUntil")) return;
    law.report(p, CODES[id], p.blockPosition());
  }

  void daily(ServerPlayer p) {
    change(p, false);
    var d = data(p);
    var l = p.serverLevel();
    var st = Gazette.get(p).laws;
    if (!Town.inside(p)) return;
    if (d.getInt("edition") != st.getInt("edition")) {
      d.putInt("edition", st.getInt("edition"));
      d.putInt("greet", 0);
      d.putLong("readUntil", l.getGameTime() + 20L * law.grace.get());
      var ids = current(p);
      say(
          p,
          "Указы № "
              + d.getInt("edition")
              + " • "
              + LABELS[ids[0]]
              + " / "
              + LABELS[ids[1]]
              + " / "
              + LABELS[ids[2]]);
      say(p, "На ознакомление " + law.grace.get() + " с. Все правила — /court laws");
      sound(p, SoundEvents.NOTE_BLOCK_CHIME.value());
    }
    if (l.getGameTime() < d.getLong("readUntil") || p.isCreative()) return;
    if (p.tickCount % 100 == 0 && active(p, 1))
      for (var stack : p.getArmorSlots())
        if (stack.getItem() instanceof ArmorItem a && a.getMaterial() == ArmorMaterials.GOLD) {
          apply(p, 1);
          break;
        }
    if (p.tickCount % 100 == 0 && active(p, 8) && !p.getInventory().getArmor(3).isEmpty())
      apply(p, 8);
    if (p.isSprinting()) apply(p, 5);
    if (active(p, 2)
        && !l.getEntitiesOfClass(IronGolem.class, p.getBoundingBox().inflate(6)).isEmpty()) {
      int time = d.getInt("greet");
      if (time == 0) say(p, "Поприветствуйте голема за 10 секунд! ПКМ.");
      if (time >= 0) d.putInt("greet", time + 1);
      if (time == 10) {
        apply(p, 2);
        d.putInt("greet", -1);
      }
    }
  }

  @SubscribeEvent
  public void trade(TradeWithVillagerEvent e) {
    if (e.getEntity() instanceof ServerPlayer p) apply(p, 4);
  }

  @SubscribeEvent
  public void eat(LivingEntityUseItemEvent.Finish e) {
    if (e.getEntity() instanceof ServerPlayer p
        && e.getItem().isEdible()
        && p.level().canSeeSky(p.blockPosition())) apply(p, 6);
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public void leash(PlayerInteractEvent.EntityInteract e) {
    if (e.getEntity() instanceof ServerPlayer p
        && e.getItemStack().is(Items.LEAD)
        && e.getTarget() instanceof Mob m
        && m.canBeLeashed(p)) apply(p, 7);
  }

  static void sheet(ServerPlayer p, CompoundTag out) {
    var st = Gazette.get(p).laws;
    var ids = current(p);
    out.putIntArray("ids", ids);
    out.putString("law", ids.length == 0 ? "Публикация через секунду" : LABELS[ids[0]]);
    out.putLong("nextLaw", st.getLong("next"));
    out.putLong("graceUntil", data(p).getLong("readUntil"));
    out.putInt("edition", st.getInt("edition"));
  }
}
