package kc.f14.mixin;

import kc.f14.Peer;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
abstract class ConnectionProbe {
    @Inject(method = "doSendPacket", at = @At("HEAD"))
    private void observeSend(Packet<?> packet, PacketSendListener callback, boolean flush, CallbackInfo ci) {
        Connection connection = (Connection) (Object) this;
        if (connection.isMemoryConnection()) Peer.observeSend(packet, connection.getSending());
    }

    @Inject(method = "disconnect(Lnet/minecraft/network/DisconnectionDetails;)V", at = @At("HEAD"))
    private void observeDisconnect(DisconnectionDetails details, CallbackInfo ci) {
        Connection connection = (Connection) (Object) this;
        if (connection.isMemoryConnection() && connection.getReceiving() == PacketFlow.CLIENTBOUND) {
            Peer.observeDisconnect(details.reason().getString());
        }
    }
}
