package com.celestialascent.datagen;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.Content;
import com.celestialascent.stars.Stars;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.model.generators.ItemModelProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

public class ItemModelGen extends ItemModelProvider {
    public ItemModelGen(PackOutput out, ExistingFileHelper files) {
        super(out, CelestialAscent.MODID, files);
    }

    @Override
    protected void registerModels() {
        for (var item : Content.FLAT_ITEMS) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item.get());
            if (BlockStateGen.LENIENT && !existingFileHelper.exists(modLoc("item/" + id.getPath()), net.minecraft.server.packs.PackType.CLIENT_RESOURCES, ".png", "textures")) continue;
            basicItem(item.get());
        }
        weapons();
        // B2a: the splitter's white glints (untinted), and its crystal shard tinted with its boss's colour (client.AscensionClient).
        withExistingParent("ascension_splitter", mcLoc("item/generated"))
                .texture("layer0", modLoc("item/ascension_splitter")).texture("layer1", modLoc("item/ascension_splitter_crystal"));
        for (var block : Content.BLOCKS) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block.get());
            if (BlockStateGen.SKIPPED.contains(id.getPath())) continue;
            if (block.get() == com.celestialascent.trial.TrialItems.RUSH_TROPHY.get()) {
                rushTrophy();
            } else if (block.get() == Stars.STAR_CRYSTAL.get()) {
                withExistingParent(id.getPath(), mcLoc("item/generated")).texture("layer0", modLoc("block/" + id.getPath()));
            } else {
                withExistingParent(id.getPath(), modLoc("block/" + id.getPath()));
            }
        }
    }

    /**
     * Weapons: held like tools, one sprite per evolution stage (textures/item/weapons/&lt;id&gt;_&lt;stage&gt;.png) picked by
     * the item property celestialascent:stage. Titan swords and battleaxes add a gem layer tinted with the element. Bows and
     * crossbows take vanilla's idle look.
     */
    private void weapons() {
        ResourceLocation stage = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "stage");
        for (net.minecraft.world.item.Item item : com.celestialascent.weapons.Weapons.all()) {
            String id = BuiltInRegistries.ITEM.getKey(item).getPath();
            var kind = ((com.celestialascent.weapons.CelestialWeapon) item).kind();
            if (kind.ranged()) {
                withExistingParent(id, mcLoc("item/" + kind.key));
                continue;
            }
            boolean gem = com.celestialascent.weapons.CelestialWeapon.infusable(new net.minecraft.world.item.ItemStack(item));
            var base = weaponModel(id, id, 1, gem);
            for (int st = 2; st <= com.celestialascent.evolution.Stages.MAX_STAGE; st++) {
                base.override().predicate(stage, st).model(weaponModel(id + "_stage" + st, id, st, gem)).end();
            }
        }
    }

    /** B2b: the rush trophy's item: the Titans' medallion, and per rush (the item property celestialascent:rush, client.TrialClient) its own. */
    private void rushTrophy() {
        ResourceLocation rush = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "rush");
        var base = withExistingParent("rush_trophy", modLoc("block/rush_trophy_titans"));
        for (com.celestialascent.trial.Rush r : com.celestialascent.trial.Rush.values()) {
            if (r.ordinal() == 0) continue;
            base.override().predicate(rush, r.ordinal()).model(withExistingParent("rush_trophy_" + r.key(), modLoc("block/rush_trophy_" + r.key()))).end();
        }
    }

    private net.neoforged.neoforge.client.model.generators.ItemModelBuilder weaponModel(String name, String id, int st, boolean gem) {
        var b = withExistingParent(name, mcLoc("item/handheld")).texture("layer0", modLoc("item/weapons/" + id + "_" + st));
        if (gem) b.texture("layer1", modLoc("item/weapons/" + id + "_gem_" + st));
        return b;
    }
}
