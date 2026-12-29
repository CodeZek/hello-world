package vincent;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.Block;

import java.util.*;

/** If JEI is installed it knows exactly which block handles which kind of recipe; remember that for Vincent. */
@JeiPlugin
public final class JeiLink implements IModPlugin {
    @Override public ResourceLocation getPluginUid() { return new ResourceLocation("vincent", "machines"); }

    @Override public void onRuntimeAvailable(IJeiRuntime jei) {
        Map<String, Set<Block>> found = new HashMap<>();
        var m = jei.getRecipeManager();
        m.createRecipeCategoryLookup().get().forEach(c -> {
            try { read(m, c, found); } catch (RuntimeException | LinkageError ignored) {}
        });
        VincentMod.onServer(() -> { Machines.fromJei = found; Machines.forget(); });
        VincentMod.LOG.info("Vincent learned from JEI which blocks handle {} kinds of recipes", found.size());
    }

    private static <T> void read(mezz.jei.api.recipe.IRecipeManager m, IRecipeCategory<T> c, Map<String, Set<Block>> out) {
        Set<Block> blocks = new LinkedHashSet<>();
        m.createRecipeCatalystLookup(c.getRecipeType()).getItemStack().map(ItemStack::getItem).forEach(i -> { if (i instanceof BlockItem b) blocks.add(b.getBlock()); });
        if (blocks.isEmpty()) return;
        out.computeIfAbsent(c.getRecipeType().getUid().toString(), k -> new LinkedHashSet<>()).addAll(blocks);
        m.createRecipeLookup(c.getRecipeType()).get().limit(1).forEach(r -> {
            if (r instanceof Recipe<?> x) out.computeIfAbsent(String.valueOf(BuiltInRegistries.RECIPE_TYPE.getKey(x.getType())), k -> new LinkedHashSet<>()).addAll(blocks);
        });
    }
}
