package dev.court;

import net.minecraft.world.item.*;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.*;

@Mod(Court.ID)
public class Court {
  static final String ID = "chickencourt";
  static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
  static final RegistryObject<Item> PAPER = item("summons");
  static final RegistryObject<Item> GAVEL = item("gavel");
  static final RegistryObject<Item> CUFFS = item("cuffs");
  static final RegistryObject<Item> UNIFORM =
      ITEMS.register(
          "uniform",
          () ->
              new ArmorItem(
                  ArmorMaterials.CHAIN, ArmorItem.Type.CHESTPLATE, new Item.Properties()) {
                @Override
                public String getArmorTexture(
                    ItemStack stack,
                    net.minecraft.world.entity.Entity entity,
                    net.minecraft.world.entity.EquipmentSlot slot,
                    String type) {
                  return ID + ":textures/models/armor/uniform.png";
                }
              });

  static RegistryObject<Item> item(String name) {
    return ITEMS.register(
        name,
        () ->
            new Item(new Item.Properties().stacksTo(1)) {
              @Override
              public void appendHoverText(
                  ItemStack s,
                  net.minecraft.world.level.Level level,
                  java.util.List<net.minecraft.network.chat.Component> lines,
                  TooltipFlag flags) {
                lines.add(
                    net.minecraft.network.chat.Component.translatable("tip.chickencourt." + name)
                        .withStyle(net.minecraft.ChatFormatting.GRAY));
                if (name.equals("gavel"))
                  lines.add(
                      net.minecraft.network.chat.Component.translatable("tip.chickencourt.board")
                          .withStyle(net.minecraft.ChatFormatting.GOLD));
              }
            });
  }

  private static final DeferredRegister<CreativeModeTab> TABS =
      DeferredRegister.create(net.minecraft.core.registries.Registries.CREATIVE_MODE_TAB, ID);

  static {
    TABS.register(
        "court",
        () ->
            CreativeModeTab.builder()
                .title(net.minecraft.network.chat.Component.translatable("tab.chickencourt"))
                .icon(() -> GAVEL.get().getDefaultInstance())
                .displayItems((ctx, out) -> ITEMS.getEntries().forEach(i -> out.accept(i.get())))
                .build());
  }

  public Court() {
    var bus = FMLJavaModLoadingContext.get().getModEventBus();
    ITEMS.register(bus);
    TABS.register(bus);
    Hearing.init();
    net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new Law());
    net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new Actors());
    bus.addListener(this::tab);
  }

  private void tab(BuildCreativeModeTabContentsEvent e) {
    if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES)
      ITEMS.getEntries().forEach(i -> e.accept(i.get()));
  }
}
