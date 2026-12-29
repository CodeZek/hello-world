package vincent;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

/** A connection without a real client behind it: everything sent to Vincent is dropped. */
final class FakeConnection extends Connection {
    FakeConnection() {
        super(PacketFlow.SERVERBOUND);
        // Registering this handler makes the embedded channel call channelActive, which sets Connection.channel.
        new EmbeddedChannel(this);
    }

    @Override public void send(Packet<?> packet) {}

    @Override public void send(Packet<?> packet, PacketSendListener listener) {
        if (listener != null) listener.onSuccess();
    }

    @Override public void setReadOnly() {}

    @Override public void handleDisconnection() {}
}
