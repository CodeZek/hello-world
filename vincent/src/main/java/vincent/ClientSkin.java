package vincent;

import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/** Gives Vincent his own skin; a normal player's skin would have to come from Mojang's servers. */
@Mod.EventBusSubscriber(modid = "vincent", value = Dist.CLIENT)
final class ClientSkin {
    private static final ResourceLocation SKIN = new ResourceLocation("vincent", "textures/skin.png");
    private static final UUID ID = Vincent.profile().getId();

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        var net = Minecraft.getInstance().getConnection();
        PlayerInfo i = net == null ? null : net.getPlayerInfo(ID);
        if (i == null || SKIN.equals(i.textureLocations.get(MinecraftProfileTexture.Type.SKIN))) return;
        i.getSkinLocation(); // starts the normal lookup first, so it cannot overwrite ours later
        i.textureLocations.put(MinecraftProfileTexture.Type.SKIN, SKIN);
        i.skinModel = "default";
    }
}
