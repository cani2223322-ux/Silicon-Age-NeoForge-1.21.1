package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.init.SCContent1;
import com.sc.init.SCContent7;
import com.sc.init.SCContent10;
import com.sc.machine.MachineType;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.recipe.MachineRecipe;
import com.sc.recipe.MachineRecipe.ChancedOutput;
import com.sc.recipe.MachineRecipe.CountedIngredient;
import com.sc.substrate.SubstrateMobEnumsSC.CombatLootKind;
import com.sc.substrate.SubstrateMobEnumsSC.TrophyKind;
import java.util.List;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.client.model.generators.ItemModelProvider;
import net.neoforged.neoforge.fluids.FluidStack;

public final class SCPhase10DataGen {
    private SCPhase10DataGen() {}

    public static void registerItemModels(ItemModelProvider p) {
        p.withExistingParent(SCContent10.SINGULAR_CRUMB.getId().getPath(),
                        p.mcLoc("item/generated"))
                .texture("layer0", p.modLoc("item/singular_crumb"));

        p.withExistingParent(SCContent10.SINGULAR_CLOT.getId().getPath(),
                        p.mcLoc("item/generated"))
                .texture("layer0", p.modLoc("item/singular_clot"));

        for (CombatLootKind kind : CombatLootKind.values()) {
            p.withExistingParent(kind.itemId(), p.mcLoc("item/generated"))
                    .texture("layer0", p.modLoc(kind.textureName()));
        }

        for (TrophyKind kind : TrophyKind.values()) {
            p.withExistingParent(kind.itemId(), p.mcLoc("item/generated"))
                    .texture("layer0", p.modLoc(kind.layer0Texture()))
                    .texture("layer1", p.modLoc(TrophyKind.OVERLAY_TEXTURE));
        }

        for (var holder : SCContent10.SPAWN_EGGS.values()) {
            p.withExistingParent(holder.getId().getPath(),
                    p.mcLoc("item/template_spawn_egg"));
        }
    }

    public static void addRecipes(RecipeOutput out) {
        Item crumb = SCContent10.SINGULAR_CRUMB.get();
        Item clot = SCContent10.SINGULAR_CLOT.get();

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, clot)
                .pattern("AAA")
                .pattern("AAA")
                .pattern("AAA")
                .define('A', crumb)
                .unlockedBy("has_singular_crumb",
                        InventoryChangeTrigger.TriggerInstance.hasItems(crumb))
                .save(out, SiliconAgeMod.id("phase10/singular_clot"));

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, crumb, 9)
                .requires(clot)
                .unlockedBy("has_singular_clot",
                        InventoryChangeTrigger.TriggerInstance.hasItems(clot))
                .save(out, SiliconAgeMod.id("phase10/singular_crumb_unpack"));

        crush(out, "crush_shell_firmware", CombatLootKind.SHELL_FIRMWARE,
                dust(Material.COPPER),
                new ChancedOutput(new ItemStack(
                        SCContent1.siliconItem(SiliconMaterial.TRANSISTOR).get()),
                        0.20F));

        crush(out, "crush_nano_scrap", CombatLootKind.NANO_SCRAP,
                dust(Material.TITANIUM));

        crush(out, "crush_quantum_scrap", CombatLootKind.QUANTUM_SCRAP,
                dust(Material.TUNGSTEN));

        crush(out, "crush_exo_scrap", CombatLootKind.EXO_SCRAP,
                dust(Material.NIOBIUM));

        crush(out, "crush_singular_scrap", CombatLootKind.SINGULAR_SCRAP,
                crumb);

        naniteDustToPaste(out);
    }

    private static Item dust(Material material) {
        return SCContent1.materialItem(material, MaterialItemKind.DUST).get();
    }

    private static CountedIngredient loot(CombatLootKind kind, int count) {
        return new CountedIngredient(
                Ingredient.of(SCContent10.combatLoot(kind).get()), count);
    }

    private static void crush(RecipeOutput out, String id, CombatLootKind input,
                              Item result, ChancedOutput... secondary) {
        var recipe = new MachineRecipe(
                MachineType.CRUSHER,
                List.of(loot(input, 4)),
                FluidStack.EMPTY,
                FluidStack.EMPTY,
                List.of(new ItemStack(result)),
                List.of(secondary),
                FluidStack.EMPTY,
                FluidStack.EMPTY,
                200,
                0.0F,
                false
        );
        out.accept(SiliconAgeMod.id("phase10/" + id), recipe, null);
    }

    private static void naniteDustToPaste(RecipeOutput out) {
        var developer = BuiltInRegistries.FLUID
                .getOptional(SiliconAgeMod.id("developer"))
                .orElseThrow();

        var recipe = new MachineRecipe(
                MachineType.CHEM_REACTOR,
                List.of(loot(CombatLootKind.NANITE_DUST, 2)),
                new FluidStack(developer, 250),
                FluidStack.EMPTY,
                List.of(new ItemStack(SCContent7.NANITE_PASTE.get())),
                List.of(),
                FluidStack.EMPTY,
                FluidStack.EMPTY,
                160,
                0.0F,
                false
        );
        out.accept(SiliconAgeMod.id("phase10/nanite_dust_to_paste"), recipe, null);
    }
}
