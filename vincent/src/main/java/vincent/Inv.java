package vincent;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;
import java.util.function.Predicate;

/** Helpers around Vincent's own inventory. */
public final class Inv {
    private final Vincent v;

    Inv(Vincent v) { this.v = v; }

    Inventory raw() { return v.getInventory(); }

    List<ItemStack> all() {
        List<ItemStack> l = new ArrayList<>(raw().items);
        l.addAll(raw().offhand);
        return l;
    }

    int count(Predicate<ItemStack> p) {
        int n = 0;
        for (ItemStack s : all()) if (!s.isEmpty() && p.test(s)) n += s.getCount();
        return n;
    }

    int count(Item i) { return count(s -> s.is(i)); }

    int freeSlots() {
        int n = 0;
        for (ItemStack s : raw().items) if (s.isEmpty()) n++;
        return n;
    }

    ItemStack take(Predicate<ItemStack> p, int n) {
        ItemStack out = ItemStack.EMPTY;
        for (ItemStack s : all()) {
            if (n <= 0) break;
            if (s.isEmpty() || !p.test(s) || !out.isEmpty() && !ItemStack.isSameItemSameTags(out, s)) continue;
            ItemStack part = s.split(n);
            n -= part.getCount();
            if (out.isEmpty()) out = part; else out.grow(part.getCount());
        }
        raw().setChanged();
        return out;
    }

    void give(ItemStack s) {
        if (!s.isEmpty() && !raw().add(s)) v.drop(s, false);
    }

    int slot(Predicate<ItemStack> p) {
        for (int i = 0; i < raw().items.size(); i++) {
            ItemStack s = raw().items.get(i);
            if (!s.isEmpty() && p.test(s)) return i;
        }
        return -1;
    }

    boolean hold(Predicate<ItemStack> p) {
        if (!v.getMainHandItem().isEmpty() && p.test(v.getMainHandItem())) return true;
        int i = slot(p);
        if (i < 0) return false;
        holdSlot(i);
        return true;
    }

    void holdSlot(int i) {
        Inventory inv = raw();
        if (i < 9) { inv.selected = i; return; }
        int hot = -1;
        for (int h = 0; h < 9 && hot < 0; h++) if (inv.items.get(h).isEmpty()) hot = h;
        if (hot < 0) hot = 8;
        ItemStack a = inv.items.get(i);
        inv.items.set(i, inv.items.get(hot));
        inv.items.set(hot, a);
        inv.selected = hot;
    }

    int bestTool(BlockState s) {
        int best = -1;
        double top = 1;
        for (int i = 0; i < raw().items.size(); i++) {
            ItemStack t = raw().items.get(i);
            if (t.isEmpty()) continue;
            double sp = t.getDestroySpeed(s);
            if (s.requiresCorrectToolForDrops() && t.isCorrectToolForDrops(s)) sp += 1000;
            if (sp > top) { top = sp; best = i; }
        }
        return best;
    }

    boolean canHarvest(BlockState s) {
        return !s.requiresCorrectToolForDrops() || count(t -> t.isCorrectToolForDrops(s)) > 0;
    }

    static double damage(ItemStack s) {
        double d = 0;
        for (AttributeModifier m : s.getAttributeModifiers(EquipmentSlot.MAINHAND).get(Attributes.ATTACK_DAMAGE))
            if (m.getOperation() == AttributeModifier.Operation.ADDITION) d += m.getAmount();
        return d;
    }

    void holdWeapon() {
        int best = -1;
        double top = 0;
        for (int i = 0; i < raw().items.size(); i++) {
            ItemStack s = raw().items.get(i);
            if (s.isEmpty()) continue;
            double d = damage(s) + (s.getItem() instanceof SwordItem ? 1.5 : 0);
            if (d > top) { top = d; best = i; }
        }
        if (best >= 0) holdSlot(best);
    }

    static boolean goodFood(ItemStack s) {
        FoodProperties f = s.getFoodProperties(null);
        if (f == null || f.getNutrition() <= 0 || s.is(Items.CHORUS_FRUIT) || s.is(Items.SUSPICIOUS_STEW)) return false;
        return f.getEffects().stream().noneMatch(e -> e.getFirst().getEffect().getCategory() == MobEffectCategory.HARMFUL && e.getSecond() > 0.5f);
    }

    int bestFood(boolean emergency) {
        int best = -1;
        double top = -1;
        for (int i = 0; i < raw().items.size(); i++) {
            ItemStack s = raw().items.get(i);
            boolean starving = s.is(Items.ROTTEN_FLESH) && v.getFoodData().getFoodLevel() <= 6;
            if (s.isEmpty() || !goodFood(s) && !starving) continue;
            FoodProperties f = s.getFoodProperties(null);
            if (starving) { if (best < 0) best = i; continue; }
            boolean special = !f.getEffects().isEmpty();
            double val = f.getNutrition() + (special ? emergency ? 50 : -20 : 0);
            if (best < 0 || val > top) { top = val; best = i; }
        }
        return best;
    }

    int foodPoints() {
        int n = 0;
        for (ItemStack s : all()) if (!s.isEmpty() && goodFood(s)) n += s.getCount() * s.getFoodProperties(null).getNutrition();
        return n;
    }

    /** Throw out surplus rubble when the bag fills up. */
    void dropJunk() {
        int kept = 0;
        for (int i = 0; i < raw().items.size(); i++) {
            ItemStack s = raw().items.get(i);
            boolean junk = Bot.isScaffold(s) || s.is(Items.GRAVEL) || s.is(Items.DEEPSLATE) || s.is(Items.CALCITE) || s.is(Items.WHEAT_SEEDS) || s.is(Items.ROTTEN_FLESH);
            if (s.isEmpty() || !junk) continue;
            if (Bot.isScaffold(s) && (kept += s.getCount()) <= 128) continue;
            raw().items.set(i, ItemStack.EMPTY);
            var e = v.drop(s, false);
            if (e != null) { e.setNeverPickUp(); e.lifespan = 200; }
        }
    }

    /** True while the player asked for ordinary clothes. */
    boolean noSuit;

    void wear(Item i) {
        int at = slot(s -> s.is(i));
        if (at < 0) return;
        ItemStack s = raw().items.get(at);
        if (Curio.fits(v, s) && Curio.wear(v, x -> x.is(i))) return;
        EquipmentSlot e = net.minecraft.world.entity.Mob.getEquipmentSlotForItem(s);
        if (!e.isArmor()) return;
        raw().items.set(at, v.getItemBySlot(e));
        v.setItemSlot(e, s);
    }

    /** Returns false if there was nothing to take off. */
    boolean undress() {
        boolean any = false;
        for (EquipmentSlot e : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack s = v.getItemBySlot(e);
            if (s.isEmpty() || net.minecraft.world.item.enchantment.EnchantmentHelper.hasBindingCurse(s)) continue;
            v.setItemSlot(e, ItemStack.EMPTY);
            give(s);
            any = true;
        }
        return Curio.takeOff(v) | any;
    }

    void wearBestArmor() {
        if (Powers.ON) {
            boolean suited = false;
            for (ItemStack s : v.getArmorSlots()) suited |= !s.isEmpty() && Powers.suitOf(s.getItem()) != null;
            if (suited) return;
            // A complete superhero suit beats any armor.
            if (!noSuit) for (Powers.Suit s : Powers.suits()) if (s.pieces().stream().allMatch(i -> count(i) > 0)) { s.pieces().forEach(this::wear); return; }
        }
        for (int i = 0; i < raw().items.size(); i++) {
            ItemStack s = raw().items.get(i);
            if (s.getItem() instanceof ArmorItem a && !(noSuit && Powers.suitOf(a) != null)) {
                EquipmentSlot slot = a.getEquipmentSlot();
                ItemStack now = v.getItemBySlot(slot);
                double have = now.getItem() instanceof ArmorItem b ? b.getDefense() + b.getToughness() : now.isEmpty() ? -1 : 99;
                if (a.getDefense() + a.getToughness() > have) {
                    raw().items.set(i, now);
                    v.setItemSlot(slot, s);
                }
            } else if (s.getItem() instanceof ShieldItem && v.getOffhandItem().isEmpty()) {
                raw().items.set(i, ItemStack.EMPTY);
                v.setItemSlot(EquipmentSlot.OFFHAND, s);
            }
        }
    }

    String summary(int max) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (ItemStack s : all()) if (!s.isEmpty()) m.merge(Knowledge.name(s.getItem()), s.getCount(), Integer::sum);
        if (m.isEmpty()) return "nothing";
        StringJoiner j = new StringJoiner(", ");
        m.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(max).forEach(e -> j.add(e.getValue() + " " + e.getKey()));
        return j.toString();
    }
}
