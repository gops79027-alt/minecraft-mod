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
    return ITEMS.register(name, () -> new Item(new Item.Properties().stacksTo(1)));
  }

  public Court() {
    var bus = FMLJavaModLoadingContext.get().getModEventBus();
    ITEMS.register(bus);
    Hearing.init();
    net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new Law());
    bus.addListener(this::tab);
  }

  private void tab(BuildCreativeModeTabContentsEvent e) {
    if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES)
      ITEMS.getEntries().forEach(i -> e.accept(i.get()));
  }
}
