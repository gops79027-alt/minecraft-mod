package dev.court;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

record Hearing(int crime, int witness, int level, int file, int event) {
    static final SimpleChannel NET = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(Court.ID,"trial"), () -> "1", "1"::equals, "1"::equals);
    static void init() {
        NET.messageBuilder(Hearing.class, 0, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(Hearing::write).decoder(Hearing::new)
            .consumerMainThread((msg, ctx) -> HearingScreen.show(msg)).add();
    }
    Hearing(FriendlyByteBuf b) {
        this(b.readInt(), b.readInt(), b.readInt(), b.readInt(), b.readInt());
    }
    void write(FriendlyByteBuf b) {
        b.writeInt(crime).writeInt(witness).writeInt(level).writeInt(file).writeInt(event);
    }
    void send(ServerPlayer p) { NET.send(PacketDistributor.PLAYER.with(() -> p), this); }
}
