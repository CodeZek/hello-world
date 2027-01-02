package nl.ascension;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Roept de volgende bewaker op. Sluipen + rechtsklik kiest een eerder verslagen bewaker. */
public final class GongItem extends Item {
    private static final String PICK = "Rematch";

    GongItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.RARE).fireResistant());
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("ascension.gong.use").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("ascension.gong.pick").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.sidedSuccess(stack, true);
        int next = Progress.get(p); // met alle tien ringen: de Eerste Drager
        int pick = stack.hasTag() && stack.getTag().contains(PICK) ? Math.min(next, stack.getTag().getInt(PICK)) : next;
        if (p.isShiftKeyDown()) {
            pick = pick >= next ? 0 : pick + 1;
            if (pick == next) stack.removeTagKey(PICK);
            else stack.getOrCreateTag().putInt(PICK, pick);
            p.displayClientMessage(Component.translatable("ascension.gong.picked", name(RingType.BOSSES[pick])), true);
            return InteractionResultHolder.consume(stack);
        }
        ServerLevel world = p.serverLevel();
        if (world.getDifficulty() == Difficulty.PEACEFUL) return refuse(p, stack, "ascension.gong.peaceful");
        if (!world.getEntitiesOfClass(RingGuardian.class, p.getBoundingBox().inflate(96)).isEmpty()) return refuse(p, stack, "ascension.gong.busy");

        RingType ring = RingType.BOSSES[pick];
        double yaw = Math.toRadians(p.getYRot());
        Vec3 at = SkillCast.ground(world, p.position().add(-Math.sin(yaw) * 13, 2, Math.cos(yaw) * 13), p);
        RingGuardian boss = Ascension.GUARDIANS.get(pick).get().create(world);
        if (boss == null) return InteractionResultHolder.fail(stack);
        boss.moveTo(at.x, at.y, at.z, p.getYRot() + 180, 0);
        boss.yBodyRot = boss.yHeadRot = boss.getYRot();
        if (!world.noCollision(boss)) return refuse(p, stack, "ascension.gong.space");
        boss.begin(RingGuardian.Action.INTRO);
        boss.setTarget(p);
        world.addFreshEntity(boss);
        Net.near(world, at, new Net.Scene(-boss.getId(), Net.DESCEND, ring.ordinal(), boss.getId(), 1, at, at));
        world.playSound(null, p.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 3, 0.5F);
        world.playSound(null, p.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 3, 0.4F);
        p.getCooldowns().addCooldown(this, 100);
        return InteractionResultHolder.consume(stack);
    }

    private static InteractionResultHolder<ItemStack> refuse(ServerPlayer p, ItemStack stack, String key) {
        p.displayClientMessage(Component.translatable(key), true);
        return InteractionResultHolder.fail(stack);
    }

    static Component name(RingType ring) {
        return Ascension.GUARDIANS.get(ring.boss()).get().getDescription().copy().withStyle(s -> s.withColor(ring.colorA));
    }
}
