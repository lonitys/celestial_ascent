"""Fixtures for the toolkit checks (checks.py): one small template per rule, failing and passing.

Run: python tools/ruins/test_checks.py   (or python -m unittest discover -s tools/ruins -p "test_*.py")
"""
import os
import sys
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.dirname(HERE))

import checks  # noqa: E402
from tpl import NS, Tpl  # noqa: E402


def floor(w, d, name='stone'):
    t = Tpl(w, 6, d)
    t.box(0, 0, 0, w - 1, 0, d - 1, name)
    return t


class Gravity(unittest.TestCase):
    def test_sand_over_air_falls(self):
        t = floor(3, 3)
        t.set(1, 1, 1, 'stone')
        t.set(1, 2, 1, 'air')
        t.set(1, 3, 1, 'sand')
        self.assertEqual([(1, 3, 1, 'minecraft:sand')], checks.unsupported_gravity(t))

    def test_gravel_over_structure_void_falls(self):
        t = floor(3, 3)
        t.set(1, 2, 1, 'gravel')  # (1, 1, 1) is structure void: the world's block, likely air
        self.assertEqual(1, len(checks.unsupported_gravity(t)))

    def test_concrete_powder_and_anvils_count(self):
        t = floor(3, 3)
        t.set(0, 2, 0, 'white_concrete_powder')
        t.set(2, 2, 2, 'anvil', facing='north')
        t.set(2, 1, 2, 'water')
        self.assertEqual(2, len(checks.unsupported_gravity(t)))

    def test_sand_on_a_slab_or_the_bottom_layer_stays(self):
        t = floor(3, 3, 'sand')  # the bottom layer stands on the world's ground
        t.slab(1, 1, 1, 'stone_slab')
        t.set(1, 2, 1, 'sand')
        self.assertEqual([], checks.unsupported_gravity(t))

    def test_scaffolding_may_lean_on_scaffolding(self):
        t = floor(3, 3)
        t.set(0, 1, 0, 'scaffolding')
        t.set(0, 2, 0, 'scaffolding')
        t.set(1, 2, 0, 'scaffolding')
        self.assertEqual([], checks.unsupported_gravity(t))

    def test_snow_layers_roots_and_sprouts_let_sand_fall(self):
        for under, props in (('snow', {'layers': '4'}), ('snow', {'layers': '8'}), ('hanging_roots', {}), ('crimson_roots', {}),
                             ('warped_roots', {}), ('nether_sprouts', {})):
            t = floor(3, 3)
            t.set(1, 1, 1, under, **props)
            t.set(1, 2, 1, 'sand')
            self.assertEqual(1, len(checks.unsupported_gravity(t)), under + ' ' + str(props))

    def test_over_void_bottom_layer_sand_falls(self):
        t = floor(3, 3, 'sand')
        self.assertEqual([], checks.unsupported_gravity(t), 'on land the bottom layer stands on the ground')
        t.over_void = True
        self.assertEqual(9, len(checks.unsupported_gravity(t)), 'over the void it falls')

    def test_dripstone_needs_its_support(self):
        t = floor(3, 3)
        t.set(1, 3, 1, 'pointed_dripstone', vertical_direction='down', thickness='tip')
        self.assertEqual(1, len(checks.unsupported(t)), 'hanging dripstone with nothing above')
        t.set(1, 4, 1, 'stone')
        self.assertEqual([], [b for b in checks.unsupported(t) if b[3].endswith('dripstone')])


class Fluids(unittest.TestCase):
    def test_enclosed_pool_is_fine(self):
        t = floor(5, 5)
        t.walls(0, 1, 0, 4, 2, 4, 'stone')
        t.box(1, 1, 1, 3, 1, 3, 'water')
        t.box(1, 2, 1, 3, 2, 3, 'air')  # air over the water is fine: water does not flow up
        self.assertEqual([], checks.spills(t))

    def test_water_beside_air_spills(self):
        t = floor(5, 5)
        t.walls(0, 1, 0, 4, 1, 4, 'stone')
        t.box(1, 1, 1, 3, 1, 3, 'water')
        t.set(2, 1, 3, 'air')  # a gap in the pool's side
        self.assertTrue(any('into air' in e[-1] for e in checks.spills(t)))

    def test_water_over_air_spills_down(self):
        t = floor(3, 3)
        t.set(1, 1, 1, 'air')
        t.walls(0, 2, 0, 2, 2, 2, 'stone')
        t.set(1, 2, 1, 'water')
        self.assertEqual('down', checks.spills(t)[0][4])

    def test_waterlogged_block_at_the_edge_is_open(self):
        t = floor(3, 3)
        t.set(0, 1, 1, 'stone_brick_slab', type='bottom', waterlogged='true')  # x = 0: the template's edge
        self.assertEqual('open', checks.spills(t)[0][-1])

    def test_open_water_pieces_may_touch_the_sea(self):
        t = floor(3, 3)
        t.set(0, 1, 1, 'water')
        t.open_water = True
        self.assertEqual([], checks.spills(t), 'the sea around keeps it')
        t.set(1, 1, 1, 'air')  # but a dry pocket beside it floods
        self.assertEqual(1, len(checks.spills(t)))

    def test_lava_counts_too(self):
        t = floor(3, 3)
        t.set(1, 1, 1, 'lava')
        self.assertEqual(1, len(checks.spills(t)), 'lava beside structure void')

    def test_water_washes_out_torches_flowers_rails_buttons_and_redstone(self):
        for name, props in (('torch', {}), ('poppy', {}), ('rail', {'shape': 'north_south'}), ('stone_button', {'face': 'floor', 'facing': 'north'}),
                            ('redstone_wire', {}), ('white_carpet', {}), ('oak_sapling', {})):
            t = floor(5, 5)
            t.walls(0, 1, 0, 4, 1, 4, 'stone')
            t.box(1, 1, 1, 3, 1, 3, 'water')
            t.set(2, 1, 2, name, **props)
            self.assertTrue(any('washes out' in e[-1] for e in checks.spills(t)), name)

    def test_waterlogged_neighbours_and_kelp_are_fine(self):
        t = floor(5, 5)
        t.walls(0, 1, 0, 4, 1, 4, 'stone')
        t.box(1, 1, 1, 3, 1, 3, 'water')
        t.set(2, 1, 2, 'kelp')
        t.set(1, 1, 1, 'stone_brick_slab', type='bottom', waterlogged='true')
        self.assertEqual([], checks.spills(t))

    def test_lava_beside_wood_can_burn_it(self):
        t = floor(5, 5)
        t.walls(0, 1, 0, 4, 1, 4, 'blackstone')
        t.box(1, 1, 1, 3, 1, 3, 'lava')
        self.assertEqual([], checks.lava_fire(t))
        t.set(0, 3, 2, 'spruce_planks')  # beside the lava's edge, two up: within a block of three lava blocks
        self.assertEqual(3, len(checks.lava_fire(t)))
        t.set(0, 3, 2, 'crimson_planks')  # nether wood does not burn
        self.assertEqual([], checks.lava_fire(t))

    def test_over_void_bottom_layer_fluids_and_torches(self):
        t = floor(3, 3)
        t.set(1, 0, 1, 'water')
        t.walls(0, 1, 0, 2, 1, 2, 'stone')
        self.assertEqual([], [e for e in checks.spills(t) if e[4] == 'down'], 'on land nothing is checked under the bottom layer')
        t.over_void = True
        self.assertTrue(any(e[4] == 'down' for e in checks.spills(t)), 'over the void it drains away')
        t.set(1, 0, 1, 'torch')
        self.assertEqual([(1, 0, 1, 'minecraft:torch')], checks.void_floor(t))


def piece(*jigsaws):
    t = floor(3, 3)
    for (x, y, z, orient, name, target, pool) in jigsaws:
        t.jigsaw(x, y, z, orient, name, target, pool)
    return t


class Jigsaws(unittest.TestCase):
    def setUp(self):
        self.pools = {}
        self.written = {}

    def add(self, loc, t):
        self.written[NS + ':' + loc] = t
        return NS + ':' + loc

    def pool(self, name, *locs, fallback='minecraft:empty'):
        self.pools[NS + ':' + name] = {'elements': [NS + ':' + l for l in locs], 'fallback': fallback}

    def test_paired_vertical_joint(self):
        self.add('hall', piece((1, 0, 1, 'down_north', 'test/down', 'test/top', NS + ':stairs')))
        self.add('stair', piece((1, 5, 1, 'up_north', 'test/top', 'test/down', 'minecraft:empty')))
        self.pool('stairs', 'stair')
        self.assertEqual([], checks.jigsaw_errors(self.written, self.pools))

    def test_vertical_joint_facing_the_same_way(self):
        self.add('hall', piece((1, 0, 1, 'down_north', 'test/down', 'test/top', NS + ':stairs')))
        self.add('stair', piece((1, 5, 1, 'down_north', 'test/top', 'test/down', 'minecraft:empty')))
        self.pool('stairs', 'stair')
        errors = checks.jigsaw_errors(self.written, self.pools)
        self.assertEqual(1, len(errors))
        self.assertIn('vertical joint', errors[0])

    def test_missing_pool(self):
        self.add('hall', piece((1, 0, 0, 'north_up', 'test/door', 'test/path', NS + ':no_such_pool_anywhere')))
        self.assertIn('does not exist', checks.jigsaw_errors(self.written, self.pools)[0])

    def test_missing_target_name(self):
        self.add('hall', piece((1, 0, 0, 'north_up', 'test/door', 'test/path', NS + ':paths')))
        self.add('path', piece((1, 0, 2, 'south_up', 'test/other', 'test/door', 'minecraft:empty')))
        self.pool('paths', 'path')
        self.assertIn('no jigsaw named', checks.jigsaw_errors(self.written, self.pools)[0])

    def test_target_found_in_the_fallback(self):
        self.add('room', piece((1, 1, 2, 'south_up', 'test/out', 'test/in', NS + ':rooms')))
        self.add('cap', piece((1, 1, 0, 'north_up', 'test/in', 'test/out', 'minecraft:empty')))
        self.pool('rooms', fallback=NS + ':caps')
        self.pool('caps', 'cap')
        self.assertEqual([], checks.jigsaw_errors(self.written, self.pools))

    def test_horizontal_socket_against_only_vertical_ones(self):
        self.add('hall', piece((1, 0, 0, 'north_up', 'test/door', 'test/top', NS + ':stairs')))
        self.add('stair', piece((1, 5, 1, 'up_north', 'test/top', 'test/door', 'minecraft:empty')))
        self.pool('stairs', 'stair')
        self.assertIn('is vertical', checks.jigsaw_errors(self.written, self.pools)[0])


class CoreEdge(unittest.TestCase):
    def core(self, disc_radius):
        t = Tpl(15, 4, 15)
        for x in range(15):
            for z in range(15):
                if (x - 7) ** 2 + (z - 7) ** 2 <= disc_radius ** 2 or abs(x - 7) <= 2 and z == 0:
                    t.set(x, 0, z, 'stone_bricks')
        t.jigsaw(7, 0, 0, 'north_up', 'test/gate', 'test/path', 'minecraft:empty')
        return t

    def test_disc_inside_with_a_paved_socket(self):
        self.assertEqual([], checks.core_edge(self.core(6)))

    def test_disc_touching_the_sides(self):
        bad = checks.core_edge(self.core(7.5))
        self.assertTrue(bad)
        self.assertTrue(all(x in (0, 14) or z in (0, 14) for x, z in bad))
        self.assertNotIn((7, 0), bad, 'the socket itself is allowed')

    def test_cores_are_the_start_pool_elements(self):
        pools = {NS + ':r/core': {'elements': [NS + ':r/core_a', NS + ':r/core_b'], 'fallback': 'minecraft:empty'}}
        self.assertEqual({NS + ':r/core_a', NS + ':r/core_b'}, checks.cores([NS + ':r/core'], pools))


class LegacyPools(unittest.TestCase):
    def test_the_generators_name_their_legacy_pools(self):
        legacy = checks.legacy_pools()
        for p in (NS + ':shrines/frost', NS + ':empire/capital', NS + ':stars/star_gate', NS + ':stars/herald_sanctum'):
            self.assertIn(p, legacy)

    def test_a_ruin_may_not_write_a_legacy_pool(self):
        pools = {NS + ':empire/capital': {'elements': [], 'fallback': 'minecraft:empty'},
                 NS + ':ruins/capital/core': {'elements': [], 'fallback': 'minecraft:empty'}}
        errors = checks.legacy_errors(pools, checks.legacy_pools())
        self.assertEqual(1, len(errors))
        self.assertIn('empire/capital', errors[0])


class Signs(unittest.TestCase):
    def test_hanging_sign_hangs_from_above(self):
        t = floor(3, 3)
        t.set(1, 3, 1, 'oak_hanging_sign', rotation=0, attached='false')
        self.assertEqual(1, len(checks.unsupported(t)), 'nothing above it')
        t.set(1, 2, 1, 'stone')  # a block under it does not hold a hanging sign
        self.assertEqual(1, len(checks.unsupported(t)))
        t.set(1, 4, 1, 'stone')
        self.assertEqual([], checks.unsupported(t))

    def test_wall_hanging_sign_hangs_from_its_side(self):
        t = floor(3, 3)
        t.set(1, 3, 1, 'spruce_wall_hanging_sign', facing='north')
        self.assertEqual(1, len(checks.unsupported(t)))
        t.set(2, 3, 1, 'stone')  # east of a sign facing north: one end of its board
        self.assertEqual([], checks.unsupported(t))

    def test_standing_sign_still_stands(self):
        t = floor(3, 3)
        t.set(1, 1, 1, 'oak_sign', rotation=0)
        self.assertEqual([], checks.unsupported(t))
        t.set(1, 2, 1, 'oak_sign', rotation=0)
        t.set(1, 1, 1, 'air')
        self.assertEqual(1, len(checks.unsupported(t)))



class StarCrystals(unittest.TestCase):
    """R-2c: the Fallen Stars' star crystal is an amethyst cluster block: it needs the block behind its facing."""

    def test_star_crystal_needs_the_block_it_grows_from(self):
        t = floor(3, 3)
        t.set(1, 2, 1, NS + ':star_crystal', facing='up', waterlogged='false')
        self.assertEqual(1, len(checks.unsupported(t)), 'standing on air')
        t.set(1, 1, 1, NS + ':starstone')
        self.assertEqual([], checks.unsupported(t))
        t.set(0, 3, 1, NS + ':star_crystal', facing='east', waterlogged='false')  # grows east out of the block west of it
        self.assertEqual(1, len(checks.unsupported(t)))

    def test_starstone_counts_as_a_full_block_when_asked(self):
        import tpl
        self.assertFalse(tpl.is_full(NS + ':starstone_bricks'), 'off by default: other generators stay as they were')
        tpl.use_mod_full_blocks()
        try:
            self.assertTrue(tpl.is_full(NS + ':starstone_bricks'))
            self.assertFalse(tpl.is_full(NS + ':star_crystal'))
            self.assertFalse(tpl.is_full(NS + ':lore_tablet'))
        finally:
            tpl.use_mod_full_blocks(False)

if __name__ == '__main__':
    unittest.main()
