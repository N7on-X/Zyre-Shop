package io.github.n7onx.astershop;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.StonecuttingRecipe;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Follows the server's recipes to find items that can be bought, crafted or smelted, and sold for more. */
final class Prices {
    /** Each ingredient is a set of materials that all fit. */
    private record Step(List<Set<Material>> ingredients, Material result, int amount) {}

    private final List<Step> steps = new ArrayList<>();

    Prices() {
        for (Iterator<Recipe> recipes = Bukkit.recipeIterator(); recipes.hasNext(); ) {
            Recipe recipe = recipes.next();
            List<RecipeChoice> choices = switch (recipe) {
                case ShapedRecipe shaped -> {
                    List<RecipeChoice> used = new ArrayList<>();
                    for (String row : shaped.getShape()) {
                        for (char c : row.toCharArray()) {
                            RecipeChoice choice = shaped.getChoiceMap().get(c);
                            if (choice != null) used.add(choice);
                        }
                    }
                    yield used;
                }
                case ShapelessRecipe shapeless -> shapeless.getChoiceList();
                case CookingRecipe<?> cooking -> List.of(cooking.getInputChoice());
                case StonecuttingRecipe cutting -> List.of(cutting.getInputChoice());
                default -> List.of();
            };
            List<Set<Material>> ingredients = new ArrayList<>();
            for (RecipeChoice choice : choices) {
                Set<Material> materials = new HashSet<>();
                if (choice instanceof RecipeChoice.MaterialChoice m) materials.addAll(m.getChoices());
                else if (choice instanceof RecipeChoice.ExactChoice e) for (ItemStack item : e.getChoices()) materials.add(item.getType());
                ingredients.add(materials);
            }
            if (!ingredients.isEmpty()) steps.add(new Step(ingredients, recipe.getResult().getType(), recipe.getResult().getAmount()));
        }
        // Rockets are a special recipe that the server doesn't list with ingredients.
        steps.add(new Step(List.of(Set.of(Material.PAPER), Set.of(Material.GUNPOWDER)), Material.FIREWORK_ROCKET, 3));
    }

    /** The cheapest way to get each item starting from what the shop sells. */
    Map<Material, Double> cheapest(Map<Material, Double> buy) {
        Map<Material, Double> cost = new EnumMap<>(Material.class);
        cost.putAll(buy);
        boolean changed = true;
        // Every pass follows the chain one recipe further. Real chains are short.
        for (int pass = 0; changed && pass < 12; pass++) {
            changed = false;
            for (Step step : steps) {
                double total = 0;
                for (Set<Material> options : step.ingredients()) {
                    total += options.stream().mapToDouble(m -> cost.getOrDefault(m, Double.POSITIVE_INFINITY)).min().orElse(Double.POSITIVE_INFINITY);
                }
                double each = total / step.amount();
                if (each + 1e-9 < cost.getOrDefault(step.result(), Double.POSITIVE_INFINITY)) {
                    cost.put(step.result(), each);
                    changed = true;
                }
            }
        }
        return cost;
    }

    /** What each item is worth when turned into something the shop buys, like an iron block into nine ingots. */
    Map<Material, Double> worth(Map<Material, Double> sell) {
        Map<Material, Double> worth = new EnumMap<>(Material.class);
        worth.putAll(sell);
        for (int pass = 0; pass < 6; pass++) {
            for (Step step : steps) {
                Double result = worth.get(step.result());
                if (result == null) continue;
                for (Material material : step.ingredients().getFirst()) {
                    if (!step.ingredients().stream().allMatch(options -> options.contains(material))) continue;
                    worth.merge(material, result * step.amount() / step.ingredients().size(), Math::max);
                }
            }
        }
        return worth;
    }
}
