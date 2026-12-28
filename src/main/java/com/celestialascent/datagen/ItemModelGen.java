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
    /** The item property that picks an evolution stage (client.WeaponsClient registers it). */
    private static final ResourceLocation STAGE = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "stage");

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
     * crossbows are 3D ({@link #ranged}).
     */
    private void weapons() {
        for (net.minecraft.world.item.Item item : com.celestialascent.weapons.Weapons.all()) {
            String id = BuiltInRegistries.ITEM.getKey(item).getPath();
            var kind = ((com.celestialascent.weapons.CelestialWeapon) item).kind();
            if (kind.ranged()) {
                ranged(id, kind);
                continue;
            }
            boolean gem = com.celestialascent.weapons.CelestialWeapon.infusable(new net.minecraft.world.item.ItemStack(item));
            var base = weaponModel(id, id, 1, gem);
            for (int st = 2; st <= com.celestialascent.evolution.Stages.MAX_STAGE; st++) {
                base.override().predicate(STAGE, st).model(weaponModel(id + "_stage" + st, id, st, gem)).end();
            }
        }
    }

    /** A look a bow or crossbow has beside its idle one: the geometry's name and the vanilla item properties that pick it. */
    private record Draw(String state, String property, float pull) {}

    /** In vanilla's order, with vanilla's marks: of all that fit, the last one listed is shown. */
    private static final java.util.List<Draw> BOW = java.util.List.of(
            new Draw("pull0", "pulling", 0), new Draw("pull1", "pulling", 0.65f), new Draw("pull2", "pulling", 0.9f));
    private static final java.util.List<Draw> CROSSBOW = java.util.List.of(
            new Draw("pull0", "pulling", 0), new Draw("pull1", "pulling", 0.58f), new Draw("pull2", "pulling", 1), new Draw("arrow", "charged", 0));

    /**
     * A bow or crossbow: one 3D look for each stage and draw state (models/item/weapon3d, tools/art/weapons3d/build.py), picked
     * by the item properties in one flat list, as an override's own overrides are never asked. A weapon that has none of these
     * files takes vanilla's idle look (until every set has its own); one that has some but not all stops the run.
     */
    private void ranged(String id, com.celestialascent.weapons.WeaponKind kind) {
        java.util.List<Draw> draws = kind == com.celestialascent.weapons.WeaponKind.BOW ? BOW : CROSSBOW;
        java.util.List<String> files = new java.util.ArrayList<>();
        for (int st = 1; st <= com.celestialascent.evolution.Stages.MAX_STAGE; st++) {
            for (String part : new String[]{"", "_glow"}) {
                files.add(st + "_idle" + part);
                for (Draw d : draws) files.add(st + "_" + d.state() + part);
            }
        }
        java.util.List<String> missing = files.stream().filter(f -> !existingFileHelper.exists(modLoc("item/weapon3d/" + id + "/" + f),
                net.minecraft.server.packs.PackType.CLIENT_RESOURCES, ".json", "models")).toList();
        if (missing.size() == files.size()) {
            withExistingParent(id, mcLoc("item/" + kind.key));
            return;
        }
        if (!missing.isEmpty()) throw new IllegalStateException(id + " has a 3D look, but not all of it. Missing in models/item/weapon3d/" + id + ": " + missing);
        var base = look(id, id, 1, "idle");
        for (int st = 1; st <= com.celestialascent.evolution.Stages.MAX_STAGE; st++) {
            boolean first = st == 1;
            String name = first ? id : id + "_stage" + st;
            if (!first) base.override().predicate(STAGE, st).model(look(name, id, st, "idle")).end();
            for (Draw d : draws) {
                var o = base.override();
                if (!first) o.predicate(STAGE, st);
                o.predicate(mcLoc(d.property()), 1);
                if (d.pull() > 0) o.predicate(mcLoc("pull"), d.pull());
                o.model(look(name + "_" + d.state(), id, st, d.state())).end();
            }
        }
    }

    /**
     * One look: in a hand, a frame and on the ground the body and what glows on it (without the light by direction, which would
     * leave its sides dark, and through a shader pack's own shader: client.WeaponGlow), in the inventory the flat icon (a loaded
     * crossbow's shows its bolt).
     */
    private net.neoforged.neoforge.client.model.generators.ItemModelBuilder look(String name, String id, int st, String state) {
        String geometry = "item/weapon3d/" + id + "/" + st + "_" + state;
        String icon = st + (state.equals("arrow") ? "_arrow" : "");
        var body = getExistingFile(modLoc(geometry));
        var in3d = nested().parent(body).customLoader(net.neoforged.neoforge.client.model.generators.loaders.CompositeModelBuilder::begin)
                .child("body", nested().parent(body))
                .child("glow", nested().parent(getExistingFile(modLoc(geometry + "_glow"))).renderType(modLoc("weapon_glow"))).end();
        var flat = nested().parent(getExistingFile(mcLoc("item/generated"))).texture("layer0", modLoc("item/weapons/" + id + "_" + icon));
        if (existingFileHelper.exists(modLoc("item/weapons/" + id + "_gem_" + icon), TEXTURE)) flat.texture("layer1", modLoc("item/weapons/" + id + "_gem_" + icon));
        return getBuilder(name).guiLight(net.minecraft.client.renderer.block.model.BlockModel.GuiLight.FRONT)
                .texture("particle", modLoc("item/weapon3d/" + id + "_" + st))
                .customLoader(net.neoforged.neoforge.client.model.generators.loaders.SeparateTransformsModelBuilder::begin)
                .base(in3d).perspective(net.minecraft.world.item.ItemDisplayContext.GUI, flat).end();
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
