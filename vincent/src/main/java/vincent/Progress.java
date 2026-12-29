package vincent;

import net.minecraft.advancements.Advancement;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;

import java.util.*;

/** The road through the game: what Vincent works on by himself, and what the player could do next. */
public final class Progress {
    record Step(String note, Task task) {}

    private final Bot b;
    private final Map<String, Long> cooldown = new HashMap<>();

    Progress(Bot b) { this.b = b; }

    void failed(String note) { cooldown.put(note, System.currentTimeMillis() + 8 * 60_000L); }

    Step next() {
        Inv i = b.inv;
        List<Step> s = new ArrayList<>();
        int pick = level(PickaxeItem.class), sword = level(SwordItem.class);
        if (b.v.getFoodData().getFoodLevel() < 10 && i.foodPoints() < 10) s.add(new Step("get some food", new Task.Food(b)));
        if (pick < 0) s.add(get("craft a wooden pickaxe", Items.WOODEN_PICKAXE, 1));
        if (pick < 1) s.add(get("craft a stone pickaxe", Items.STONE_PICKAXE, 1));
        if (sword < 1) s.add(get("craft a stone sword", Items.STONE_SWORD, 1));
        if (level(AxeItem.class) < 1) s.add(get("craft a stone axe", Items.STONE_AXE, 1));
        if (i.foodPoints() < 24) s.add(new Step("get some food", new Task.Food(b)));
        if (i.count(Items.TORCH) < 8) s.add(get("make torches", Items.TORCH, 16));
        if (pick < 2) s.add(get("make an iron pickaxe", Items.IRON_PICKAXE, 1));
        if (!wears(EquipmentSlot.OFFHAND)) s.add(get("make a shield", Items.SHIELD, 1));
        if (sword < 2) s.add(get("make an iron sword", Items.IRON_SWORD, 1));
        if (!wears(EquipmentSlot.CHEST)) s.add(get("make an iron chestplate", Items.IRON_CHESTPLATE, 1));
        if (!wears(EquipmentSlot.LEGS)) s.add(get("make iron leggings", Items.IRON_LEGGINGS, 1));
        if (!wears(EquipmentSlot.HEAD)) s.add(get("make an iron helmet", Items.IRON_HELMET, 1));
        if (!wears(EquipmentSlot.FEET)) s.add(get("make iron boots", Items.IRON_BOOTS, 1));
        if (pick < 3) s.add(get("find diamonds for a pickaxe", Items.DIAMOND_PICKAXE, 1));
        long now = System.currentTimeMillis();
        for (Step x : s) if (cooldown.getOrDefault(x.note, 0L) < now) return x;
        return null;
    }

    private Step get(String note, Item item, int n) { return new Step(note, new Task.Obtain(b, item, n)); }

    private boolean wears(EquipmentSlot s) { return !b.v.getItemBySlot(s).isEmpty(); }

    private int level(Class<? extends TieredItem> type) {
        int best = -1;
        for (ItemStack s : b.inv.all()) if (type.isInstance(s.getItem())) best = Math.max(best, ((TieredItem) s.getItem()).getTier().getLevel());
        return best;
    }

    /** Open advancements of the player (every mod's own path included) whose parent is already done. */
    static List<String> openGoals(ServerPlayer p, int max) {
        List<String> l = new ArrayList<>();
        Map<String, Integer> perMod = new HashMap<>();
        for (Advancement a : p.server.getAdvancements().getAllAdvancements()) {
            if (a.getDisplay() == null || a.getDisplay().isHidden() || p.getAdvancements().getOrStartProgress(a).isDone()) continue;
            if (a.getParent() != null && !p.getAdvancements().getOrStartProgress(a.getParent()).isDone()) continue;
            String mod = a.getId().getNamespace();
            if (perMod.merge(mod, 1, Integer::sum) > 3) continue;
            l.add("[" + mod + "] " + a.getDisplay().getTitle().getString() + ": " + a.getDisplay().getDescription().getString());
        }
        Collections.shuffle(l);
        return l.subList(0, Math.min(max, l.size()));
    }
}
