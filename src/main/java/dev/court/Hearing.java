package dev.court;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

record Hearing(net.minecraft.nbt.CompoundTag d) {
  static final SimpleChannel NET =
      NetworkRegistry.newSimpleChannel(
          new ResourceLocation(Court.ID, "trial"), () -> "2", "2"::equals, "2"::equals);

  static void init() {
    NET.messageBuilder(Hearing.class, 0, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Hearing::write)
        .decoder(Hearing::new)
        .consumerMainThread((msg, ctx) -> HearingScreen.show(msg))
        .add();
  }

  Hearing(FriendlyByteBuf b) {
    this(b.readNbt());
  }

  void write(FriendlyByteBuf b) {
    b.writeNbt(d);
  }

  void send(ServerPlayer p) {
    NET.send(PacketDistributor.PLAYER.with(() -> p), this);
  }
}
