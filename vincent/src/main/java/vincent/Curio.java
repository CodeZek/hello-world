package vincent;

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.function.Predicate;

/** Rings, bracelets, watches and other things worn in the extra slots of the Curios mod. */
final class Curio {
    static final boolean ON = ModList.get().isLoaded("curios");

    /** Whether this can be worn in some extra slot. */
    static boolean fits(Vincent v, ItemStack s) { return ON && Link.fits(v, s); }
    /** Put one of these on; true if it found a free slot. */
    static boolean wear(Vincent v, Predicate<ItemStack> which) { return ON && Link.wear(v, which); }
    static boolean wears(Vincent v, Predicate<ItemStack> which) { return ON && Link.wears(v, which); }
    static boolean takeOff(Vincent v) { return ON && Link.takeOff(v); }

    private static final class Link {
        static boolean fits(Vincent v, ItemStack s) {
            var h = CuriosApi.getCuriosInventory(v).resolve();
            return h.isPresent() && CuriosApi.getItemStackSlots(s, v).keySet().stream().anyMatch(h.get().getCurios()::containsKey);
        }

        static boolean wear(Vincent v, Predicate<ItemStack> which) {
            int at = v.bot.inv.slot(which);
            var h = CuriosApi.getCuriosInventory(v).resolve();
            if (at < 0 || h.isEmpty()) return false;
            ItemStack s = v.bot.inv.raw().items.get(at);
            for (String slot : CuriosApi.getItemStackSlots(s, v).keySet()) {
                var c = h.get().getCurios().get(slot);
                if (c == null) continue;
                for (int i = 0; i < c.getSlots(); i++) if (c.getStacks().getStackInSlot(i).isEmpty()) { c.getStacks().setStackInSlot(i, s.split(1)); return true; }
            }
            return false;
        }

        static boolean wears(Vincent v, Predicate<ItemStack> which) {
            return CuriosApi.getCuriosInventory(v).resolve().map(h -> h.findFirstCurio(which).isPresent()).orElse(false);
        }

        static boolean takeOff(Vincent v) {
            boolean[] any = {false};
            CuriosApi.getCuriosInventory(v).ifPresent(h -> h.getCurios().values().forEach(c -> {
                for (int i = 0; i < c.getSlots(); i++) {
                    ItemStack s = c.getStacks().getStackInSlot(i);
                    if (s.isEmpty()) continue;
                    c.getStacks().setStackInSlot(i, ItemStack.EMPTY);
                    v.bot.inv.give(s);
                    any[0] = true;
                }
            }));
            return any[0];
        }
    }
}
