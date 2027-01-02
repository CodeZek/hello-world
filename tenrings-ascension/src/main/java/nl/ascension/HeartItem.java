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

/** Het hart van de Eerste Drager: geeft de Ascended-vorm, en daarna ervaring voor alle ringen. */
public final class HeartItem extends Item {
    HeartItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("ascension.heart.form").withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("ascension.heart.again", Levels.HEART).withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.sidedSuccess(stack, true);
        if (Progress.get(p) < 10) {
            p.displayClientMessage(Component.translatable("ascension.heart.early"), true);
            return InteractionResultHolder.fail(stack);
        }
        boolean fresh = !Progress.ascended(p);
        if (!fresh && java.util.Arrays.stream(Progress.xp(p)).allMatch(x -> Levels.of(x) == Levels.MAX)) {
            p.displayClientMessage(Component.translatable("ascension.heart.full"), true);
            return InteractionResultHolder.fail(stack);
        }
        Net.near(p.serverLevel(), p.position(), new Net.Scene(-1_000_000 - p.getId(), Net.ABSORB, RingType.FIRST.ordinal(), p.getId(), 1, p.position(), p.position()));
        if (fresh) {
            Progress.unlockForm(p);
            p.sendSystemMessage(Component.translatable("ascension.form.unlocked", Component.keybind("key.ascension.form")).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        } else {
            for (RingType ring : RingType.ALL) Progress.gain(p, ring, Levels.HEART);
            p.sendSystemMessage(Component.translatable("ascension.heart.xp", Levels.HEART).withStyle(ChatFormatting.GRAY));
        }
        if (!p.getAbilities().instabuild) stack.shrink(1);
        return InteractionResultHolder.consume(stack);
    }
}
