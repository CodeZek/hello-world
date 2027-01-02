package nl.ascension;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

/** Rechtsklik neemt de ring op en ontgrendelt zijn skill. */
public final class RingItem extends Item {
    public final RingType ring;

    RingItem(RingType ring) {
        super(new Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
        this.ring = ring;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(getDescriptionId()).withStyle(s -> s.withColor(ring.colorA));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("ascension.ring.number", ring.ordinal() + 1).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.translatable("ascension.ring.unlocks", Component.translatable("ascension.skill." + ring.id()).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("ascension.ring.use").withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("ascension.ring.again").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.sidedSuccess(stack, true);
        int have = Progress.get(p);
        boolean again = have > ring.ordinal(); // een ring van een revanche maakt je eigen ring sterker
        if (have < ring.ordinal() || again && Progress.level(p, ring) == Levels.MAX) {
            p.displayClientMessage(Component.translatable(again ? "ascension.ring.full" : "ascension.ring.early", have + 1), true);
            return InteractionResultHolder.fail(stack);
        }
        Net.near(p.serverLevel(), p.position(), new Net.Scene(-1_000_000 - p.getId(), Net.ABSORB, ring.ordinal(), p.getId(), 1, p.position(), p.position()));
        if (again) {
            Progress.gain(p, ring, Levels.RING);
            p.sendSystemMessage(Component.translatable("ascension.ring.xp", Component.translatable("ascension.ring." + ring.id()).withStyle(s -> s.withColor(ring.colorA)), Levels.RING).withStyle(ChatFormatting.GRAY));
            if (!p.getAbilities().instabuild) stack.shrink(1);
            return InteractionResultHolder.consume(stack);
        }
        Progress.set(p, have + 1);
        p.sendSystemMessage(Component.translatable("ascension.unlocked", Component.translatable("ascension.skill." + ring.id()).withStyle(s -> s.withColor(ring.colorA).withBold(true)))
            .append(" ").append(Component.translatable("ascension.unlocked.keys", Component.keybind("key.ascension.cast"), Component.keybind("key.ascension.wheel")).withStyle(ChatFormatting.GRAY)));
        if (!p.getAbilities().instabuild) stack.shrink(1);
        if (have == 9) {
            // De tiende ring maakt het geheel compleet: de originele Ten Rings met de Doomsday-ultimate.
            Item original = ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation("tenrings", "ten_rings"));
            if (original != null) {
                ItemStack prize = new ItemStack(original);
                p.sendSystemMessage(Component.translatable("ascension.complete").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                p.sendSystemMessage(Component.translatable("ascension.whisper").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
                // De hand is net leeg: Minecraft zet het resultaat daarin terug, dus geef de prijs langs die weg.
                if (stack.isEmpty()) return InteractionResultHolder.consume(prize);
                if (!p.getInventory().add(prize)) p.drop(prize, false);
            }
        }
        return InteractionResultHolder.consume(stack);
    }
}
