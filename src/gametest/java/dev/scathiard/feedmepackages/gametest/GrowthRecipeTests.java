package dev.scathiard.feedmepackages.gametest;

import com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import dev.scathiard.feedmepackages.FeedMePackages;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@GameTestHolder(FeedMePackages.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GrowthRecipeTests {
    private static final String FMP = FeedMePackages.MOD_ID + ":";

    private static ItemStack stack(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow());
    }

    private static List<ItemStack> pattern(String rows, Map<Character, String> materials) {
        var stacks = new ArrayList<ItemStack>();
        for (String row : rows.split("/"))
            for (char cell : row.toCharArray())
                stacks.add(cell == ' ' ? ItemStack.EMPTY : stack(materials.get(cell)));
        return stacks;
    }

    @GameTest(template = "empty")
    public static void tableRecipesAndCreatePropellerHaveUniqueTakeableOutputs(GameTestHelper h) {
        var player = TestPlayers.create(h, ItemStack.EMPTY);
        TestPlayers.nativePackets(player);
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        h.getLevel().setBlockAndUpdate(pos, Blocks.CRAFTING_TABLE.defaultBlockState());
        var menu = new CraftingMenu(11, player.getInventory(), ContainerLevelAccess.create(h.getLevel(), pos));
        player.containerMenu = menu;
        craft(h, player, menu, FMP + "crafting/supply_chain_pendant", FMP + "supply_chain_pendant", " C /ILI/ V ",
                Map.of('C', "minecraft:chain", 'I', "create:iron_sheet", 'L', "create:stock_link", 'V', "create:item_vault"));
        craft(h, player, menu, FMP + "crafting/assembly_template", FMP + "assembly_template", "APA/PBP/APA",
                Map.of('A', "create:andesite_alloy", 'P', "minecraft:paper", 'B', "minecraft:lapis_lazuli"));
        craft(h, player, menu, "create:crafting/kinetics/propeller", "create:propeller", " I /IAI/ I ",
                Map.of('I', "create:iron_sheet", 'A', "create:andesite_alloy"));
        craft(h, player, menu, FMP + "crafting/link_frame_2", FMP + "link_frame_2", "ICI/CAC/ICI",
                Map.of('I', "create:iron_sheet", 'C', "minecraft:chain", 'A', "create:andesite_alloy"));
        craft(h, player, menu, FMP + "crafting/link_frame_3", FMP + "link_frame_3", "BEB/CFC/BEB",
                Map.of('B', "create:brass_sheet", 'E', "create:electron_tube", 'C', "minecraft:chain", 'F', FMP + "link_frame_2"));
        craft(h, player, menu, FMP + "mechanical_crafting/link_frame_4", FMP + "link_frame_4", "MPM/PFP/MPM",
                Map.of('M', "create:brass_casing", 'P', "create:precision_mechanism", 'F', FMP + "link_frame_3"));
        menu.removed(player);
        player.containerMenu = player.inventoryMenu;
        h.succeed();
    }

    private static void craft(GameTestHelper h, ServerPlayer player, CraftingMenu menu, String id, String result,
                              String rows, Map<Character, String> materials) {
        var grid = pattern(rows, materials);
        var matches = h.getLevel().getRecipeManager().getRecipesFor(RecipeType.CRAFTING, CraftingInput.of(3, 3, grid), h.getLevel());
        h.assertTrue(matches.stream().map(RecipeHolder::id).toList().equals(List.of(ResourceLocation.parse(id))),
                id + " grid has unexpected matching recipes: " + matches);
        for (int i = 0; i < grid.size(); i++) menu.getSlot(i + 1).set(grid.get(i));
        h.assertTrue(menu.getSlot(0).getItem().is(stack(result).getItem()), id + " missing in workbench result slot");
        menu.clicked(0, 0, ClickType.PICKUP, player);
        h.assertTrue(menu.getCarried().is(stack(result).getItem()) && menu.getCarried().getCount() == 1, id + " could not be taken");
        for (int i = 1; i <= 9; i++) h.assertTrue(!menu.getSlot(i).hasItem(), id + " did not consume cell " + i);
        menu.setCarried(ItemStack.EMPTY);
    }

    @GameTest(template = "empty")
    public static void bothFiveByFiveRecipesRequireTheApprovedMaterialGrid(GameTestHelper h) {
        checkMechanical(h, "link_frame_5", "  S  / SNS /SNFNS/ SPS /  S  ",
                Map.of('S', "create:sturdy_sheet", 'N', "minecraft:netherite_scrap", 'P', "create:precision_mechanism", 'F', FMP + "link_frame_4"));
        checkMechanical(h, "expansion_link", "  N  / FHF /PKDLP/ FHF /  V  ",
                Map.of('N', "minecraft:netherite_ingot", 'F', FMP + "expansion_frame", 'H', "minecraft:shulker_shell",
                        'P', "create:brass_block", 'K', "create:packager", 'D', "minecraft:dragon_head", 'L', "create:stock_link", 'V', "create:item_vault"));
        h.succeed();
    }

    private static void checkMechanical(GameTestHelper h, String name, String rows, Map<Character, String> materials) {
        var id = ResourceLocation.parse(FMP + "mechanical_crafting/" + name);
        var recipe = (MechanicalCraftingRecipe) h.getLevel().getRecipeManager().byKey(id).orElseThrow().value();
        h.assertTrue(recipe.getWidth() == 5 && recipe.getHeight() == 5 && !recipe.acceptsMirrored(), name + " size or mirroring changed");
        var grid = pattern(rows, materials);
        for (int i = 0; i < grid.size(); i++) {
            var ingredient = recipe.getIngredients().get(i);
            var expected = grid.get(i);
            h.assertTrue(expected.isEmpty() ? ingredient.isEmpty() : ingredient.getItems().length == 1 && ingredient.test(expected),
                    name + " incorrect ingredient at cell " + (i + 1));
        }
    }

    @GameTest(template = "empty")
    public static void loadedSequencesPreserveIngredientsOrderTimeFluidsAndWeights(GameTestHelper h) {
        checkSequence(h, "upgrade_link_2", FMP + "link_frame_2", "incomplete_link_2", 1, "minecraft:iron_nugget",
                "pressing", "deploying create:item_vault", "pressing");
        checkSequence(h, "upgrade_link_3", FMP + "link_frame_3", "incomplete_link_3", 2, "create:brass_nugget",
                "deploying create:cogwheel", "deploying create:item_vault", "deploying create:electron_tube", "pressing");
        checkSequence(h, "upgrade_link_4", FMP + "link_frame_4", "incomplete_link_4", 3, "create:brass_nugget",
                "cutting 80", "deploying create:item_vault", "deploying create:brass_sheet", "deploying create:electron_tube", "pressing");
        checkSequence(h, "upgrade_link_5", FMP + "link_frame_5", "incomplete_link_5", 4, "create:powdered_obsidian",
                "filling minecraft:lava 1000", "pressing", "filling minecraft:water 1000", "cutting 80", "deploying create:item_vault", "pressing");
        checkSequence(h, "expansion_frame", "create:sturdy_sheet", "incomplete_expansion_frame", 2, "create:powdered_obsidian",
                "deploying minecraft:chain", "deploying create:item_vault", "deploying create:precision_mechanism", "pressing");
        h.succeed();
    }

    private static void checkSequence(GameTestHelper h, String product, String base, String part, int loops, String scrap, String... steps) {
        var id = ResourceLocation.parse(FMP + "sequenced_assembly/" + product);
        var recipe = (SequencedAssemblyRecipe) h.getLevel().getRecipeManager().byKey(id).orElseThrow().value();
        h.assertTrue(recipe.getIngredient().getItems().length == 1 && recipe.getIngredient().test(stack(base))
                && recipe.getTransitionalItem().is(stack(FMP + part).getItem()), product + " incorrect base or intermediate");
        h.assertTrue(recipe.getLoops() == loops && recipe.getSequence().size() == steps.length, product + " incorrect loops or step count");
        h.assertTrue(recipe.resultPool.size() == 2, product + " unexpected result pool");
        var success = recipe.resultPool.getFirst();
        var failure = recipe.resultPool.getLast();
        h.assertTrue(success.getChance() == 4 && ItemStack.matches(success.getStack(), stack(FMP + product))
                && failure.getChance() == 1 && ItemStack.matches(failure.getStack(), stack(scrap)), product + " incorrect outputs or weights");
        for (int i = 0; i < steps.length; i++) {
            var step = recipe.getSequence().get(i).getRecipe();
            h.assertTrue(step.getIngredients().getFirst().test(stack(FMP + part)), product + " wrong intermediate at " + i);
            String actual = describe(step);
            h.assertTrue(actual.equals(steps[i]), product + " at step " + (i + 1) + " expected " + steps[i] + ", got " + actual);
        }
    }

    private static String describe(ProcessingRecipe<?, ?> step) {
        var type = BuiltInRegistries.RECIPE_TYPE.getKey(step.getType());
        if (!type.getNamespace().equals("create")) return type.toString();
        return switch (type.getPath()) {
            case "deploying" -> "deploying " + BuiltInRegistries.ITEM.getKey(step.getIngredients().get(1).getItems()[0].getItem());
            case "cutting" -> "cutting " + step.getProcessingDuration();
            case "filling" -> {
                var fluid = step.getFluidIngredients().getFirst();
                yield "filling " + BuiltInRegistries.FLUID.getKey(fluid.getFluids()[0].getFluid()) + " " + fluid.amount();
            }
            default -> type.getPath();
        };
    }
}
