package cn.arqiuowo.origolds.compat.jei;

import java.util.ArrayList;
import java.util.List;

import cn.arqiuowo.origolds.CoatingRecipe;
import cn.arqiuowo.origolds.GildingRecipe;
import cn.arqiuowo.origolds.GildingUtil;
import cn.arqiuowo.origolds.ModItems;
import cn.arqiuowo.origolds.OriGolds;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import mezz.jei.api.recipe.category.extensions.vanilla.smithing.ISmithingCategoryExtension;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.SlotDisplay;

/**
 * JEI 兼容：镀板合成与锻造台镀金都是代码写的配方，JEI 默认不认识，不会显示。
 * 这里告诉 JEI 怎么画它们。只有装了 JEI 才会加载这个类。
 */
@JeiPlugin
public final class OrigoldsJeiPlugin implements IModPlugin {
    private static final Identifier UID = Identifier.fromNamespaceAndPath(OriGolds.MOD_ID, "jei_plugin");

    @Override
    public Identifier getPluginUid() {
        return UID;
    }

    @Override
    public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration registration) {
        registration.getCraftingCategory().addExtension(CoatingRecipe.class, new CoatingExtension());
        registration.getSmithingCategory().addExtension(GildingRecipe.class, new GildingExtension());
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registration.addIngredientInfo(List.of(
                        new ItemStack(ModItems.ORIGOLD_MOLD.get()),
                        new ItemStack(ModItems.COMPOUND_ORIGOLD_MOLD.get()),
                        new ItemStack(ModItems.POLYFUSIVE_ORIGOLD_MOLD.get())),
                VanillaTypes.ITEM_STACK,
                Component.translatable("jei.origolds.mold_info"));
    }

    /** 镀板：模具 + 金块，无序合成，模具返还。 */
    private static final class CoatingExtension implements ICraftingCategoryExtension<CoatingRecipe> {
        @Override
        public List<SlotDisplay> getIngredients(RecipeHolder<CoatingRecipe> holder) {
            return List.of(new SlotDisplay.ItemSlotDisplay(holder.value().mold()),
                    new SlotDisplay.ItemSlotDisplay(Items.GOLD_BLOCK));
        }

        @Override
        public void setRecipe(RecipeHolder<CoatingRecipe> holder, IRecipeLayoutBuilder builder,
                ICraftingGridHelper craftingGridHelper, IFocusGroup focuses) {
            craftingGridHelper.createAndSetIngredientsFromDisplays(builder, getIngredients(holder), 0, 0);
            craftingGridHelper.createAndSetOutputs(builder, List.of(new ItemStack(holder.value().resultItem())));
        }
    }

    /** 镀金 I/II/III：模板 + 上一级的装备 + 对应镀板。 */
    private static final class GildingExtension implements ISmithingCategoryExtension<GildingRecipe> {
        private static List<ItemStack> eligibleItems;

        /** 所有能镀金的物品（未镀金状态），第一次用到时再算，此时标签已经加载好。 */
        private static List<ItemStack> eligibleItems() {
            if (eligibleItems == null) {
                List<ItemStack> list = new ArrayList<>();
                for (Item item : BuiltInRegistries.ITEM) {
                    ItemStack stack = new ItemStack(item);
                    if (stack.is(ItemTags.DURABILITY_ENCHANTABLE) && GildingUtil.isEligible(stack)) {
                        list.add(stack);
                    }
                }
                eligibleItems = List.copyOf(list);
            }
            return eligibleItems;
        }

        private static List<ItemStack> bases(GildingRecipe recipe) {
            int fromLevel = recipe.level() - 1;
            if (fromLevel <= 0) {
                return eligibleItems();
            }
            return eligibleItems().stream().map(stack -> GildingUtil.applyGilding(stack, fromLevel)).toList();
        }

        @Override
        public <T extends IIngredientAcceptor<T>> void setTemplate(GildingRecipe recipe, T acceptor) {
            acceptor.add(new ItemStack(ModItems.ORIGOLD_COATING_SMITHING_TEMPLATE.get()));
        }

        @Override
        public <T extends IIngredientAcceptor<T>> void setBase(GildingRecipe recipe, T acceptor) {
            acceptor.addItemStacks(bases(recipe));
        }

        @Override
        public <T extends IIngredientAcceptor<T>> void setAddition(GildingRecipe recipe, T acceptor) {
            acceptor.add(coatboard(recipe.level()));
        }

        @Override
        public <T extends IIngredientAcceptor<T>> void setOutput(GildingRecipe recipe, T acceptor) {
            acceptor.addItemStacks(eligibleItems().stream()
                    .map(stack -> GildingUtil.applyGilding(stack, recipe.level())).toList());
        }

        @Override
        public void onDisplayedIngredientsUpdate(GildingRecipe recipe, IRecipeSlotDrawable templateSlot,
                IRecipeSlotDrawable baseSlot, IRecipeSlotDrawable additionSlot, IRecipeSlotDrawable outputSlot,
                IFocusGroup focuses) {
            // 产物跟着当前显示的基底物品走，否则轮播时两边对不上。
            baseSlot.getDisplayedItemStack().ifPresent(base -> outputSlot.createDisplayOverrides()
                    .add(GildingUtil.applyGilding(base, recipe.level())));
        }

        private static ItemStack coatboard(int level) {
            return new ItemStack(level == 2
                    ? ModItems.COMPOUND_ORIGOLD_COATBOARD.get()
                    : level == 3
                            ? ModItems.POLYFUSIVE_ORIGOLD_COATBOARD.get()
                            : ModItems.ORIGOLD_COATBOARD.get());
        }
    }
}
