"""Worldgen JSON for ruins: template pools, processor lists, the ruin structure, its structure set and tags."""
import json
import os

from tpl import DATA, NS


def dump(rel, obj, ns=NS):
    """Writes data/<ns>/<rel>.json."""
    path = os.path.join(DATA, ns, rel + '.json')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(obj, f, indent=2)
        f.write('\n')
    return path


def rl(s):
    return s if ':' in s else NS + ':' + s


# What this run wrote, for checks.run(): pool elements (template location, processor list, projection), processor lists,
# pools (name -> element locations and fallback) and the ruins' start pools (their elements are cores).
ELEMENTS = []
LISTS = {}
POOLS = {}
STARTS = []


def element(location, weight=1, processors='minecraft:empty', projection='rigid'):
    """One single-pool element: a template, its processor list, rigid or terrain_matching."""
    ELEMENTS.append((rl(location), rl(processors) if processors != 'minecraft:empty' else processors, projection))
    return {'weight': weight, 'element': {'element_type': 'minecraft:single_pool_element', 'location': rl(location),
                                          'processors': rl(processors) if processors != 'minecraft:empty' else processors,
                                          'projection': projection}}


def pool(name, elements, fallback='minecraft:empty'):
    """worldgen/template_pool/<name>.json."""
    POOLS[rl(name)] = {'elements': [e['element']['location'] for e in elements],
                       'fallback': rl(fallback) if fallback != 'minecraft:empty' else fallback}
    return dump('worldgen/template_pool/' + name, {'fallback': rl(fallback) if fallback != 'minecraft:empty' else fallback,
                                                   'elements': elements})


def processor_list(name, processors):
    """worldgen/processor_list/<name>.json."""
    LISTS[rl(name)] = processors
    return dump('worldgen/processor_list/' + name, {'processors': processors})


# ---------------------------------------------------------------------- processors
def state(name, **props):
    s = {'Name': name if ':' in name else 'minecraft:' + name}
    if props:
        s['Properties'] = {k: str(v).lower() for k, v in props.items()}
    return s


def simple(name, **props):
    return {'type': 'minecraft:simple_state_provider', 'state': state(name, **props)}


def weighted(*entries):
    """weighted(('cobblestone', 5), (state('snow', layers=2), 1))"""
    return {'type': 'minecraft:weighted_state_provider',
            'entries': [{'weight': w, 'data': n if isinstance(n, dict) else state(n)} for n, w in entries]}


def rule(input_block, output, probability=1.0, location=None):
    """One rule of a minecraft:rule processor: a share of ``input_block`` becomes ``output`` (a state dict or name)."""
    r = {'input_predicate': {'predicate_type': 'minecraft:random_block_match', 'block': input_block if ':' in input_block else 'minecraft:' + input_block,
                             'probability': probability} if probability < 1 else
         {'predicate_type': 'minecraft:block_match', 'block': input_block if ':' in input_block else 'minecraft:' + input_block},
         'location_predicate': location or {'predicate_type': 'minecraft:always_true'},
         'output_state': output if isinstance(output, dict) else state(output)}
    return r


def rules(*rs):
    return {'processor_type': 'minecraft:rule', 'rules': list(rs)}


def block_rot(integrity, rottable=None):
    p = {'processor_type': 'minecraft:block_rot', 'integrity': integrity}
    if rottable:
        p['rottable_blocks'] = rottable
    return p


def block_age(mossiness):
    return {'processor_type': 'minecraft:block_age', 'mossiness': mossiness}


def foundation(top, fill, bottom=None, pillar=None, top_depth=1, bottom_depth=2, max_depth=40, solid_depth=6, stilt_spacing=4,
               layers=1, arches=True):
    """celestialascent:foundation (see ruins.FoundationProcessor)."""
    p = {'processor_type': NS + ':foundation', 'top': top, 'top_depth': top_depth, 'fill': fill, 'bottom_depth': bottom_depth,
         'max_depth': max_depth, 'solid_depth': solid_depth, 'stilt_spacing': stilt_spacing, 'layers': layers, 'arches': arches}
    if bottom:
        p['bottom'] = bottom
    if pillar:
        p['pillar'] = pillar
    return p


def cover(top=None, top_chance=0.0, side=None, side_chance=0.0, only_on=None, not_on=None, max_y=None, medium=None):
    """celestialascent:cover (see ruins.CoverProcessor). medium 'water': kelp, seagrass, sea pickles in water (use structure
    void, not air, where an underwater piece should keep the sea)."""
    p = {'processor_type': NS + ':cover'}
    if medium:
        p['medium'] = medium
    if top:
        p['top'], p['top_chance'] = top, top_chance
    if side:
        p['side'], p['side_chance'] = side, side_chance
    if only_on:
        p['only_on'] = only_on
    if not_on:
        p['not_on'] = not_on
    if max_y is not None:
        p['max_y'] = max_y
    return p


def steps(stairs, layer=0):
    """celestialascent:terrain_steps (see ruins.StepsProcessor): FIRST in every terrain_matching list (checks.run fails
    otherwise). It also puts each path column on the real ground (snow layers, the ruin's skirt)."""
    return {'processor_type': NS + ':terrain_steps', 'layer': layer,
            'stairs': {(k if ':' in k else 'minecraft:' + k): (v if ':' in v else 'minecraft:' + v) for k, v in stairs.items()}}


# ---------------------------------------------------------------------- the structure
def ruin_structure(sid, start_pool, size, max_distance, site, biomes_tag=None, terrain='beard_thin', step='surface_structures',
                   ground_level=0, skirt=None, avoid=None, liquid_settings=None, solid_zones=None):
    """worldgen/structure/<sid>.json of type celestialascent:ruin (see ruins.RuinStructure, ruins.SiteRules). skirt: a dict
    {margin, building_margin, max_cut, max_fill} (ruins.RuinSkirtPiece), used with terrain 'none'. solid_zones: rectangles
    [{x0, z0, x1, z1}] in the core's frame (offsets from its middle) that must stand on ground (RuinStructure.Zone)."""
    STARTS.append(rl(start_pool))
    obj = {'type': NS + ':ruin', 'biomes': biomes_tag or '#%s:has_structure/%s' % (NS, sid), 'step': step, 'spawn_overrides': {},
           'terrain_adaptation': terrain, 'start_pool': rl(start_pool), 'size': size, 'max_distance_from_center': max_distance,
           'ground_level': ground_level, 'site': site}
    if skirt is not None:
        obj['skirt'] = skirt
    if avoid:  # R-2a: other structure sets to keep away from, [(set id, chunks)] or [(set id, chunks, box margin)]
        obj['avoid'] = [dict({'set': a[0], 'chunks': a[1]}, **({'box_margin': a[2]} if len(a) > 2 else {})) for a in avoid]
    if liquid_settings:  # R-2a: 'ignore_waterlogging' for a ruin whose dry rooms can lie in the sea
        obj['liquid_settings'] = liquid_settings
    if solid_zones:
        obj['solid_zones'] = solid_zones
    return dump('worldgen/structure/' + sid, obj)


def structure_set(sid, spacing, separation, salt, exclusion=None):
    placement = {'type': 'minecraft:random_spread', 'spacing': spacing, 'separation': separation, 'salt': salt}
    if exclusion:
        placement['exclusion_zone'] = {'other_set': exclusion[0], 'chunk_count': exclusion[1]}
    return dump('worldgen/structure_set/' + sid, {'structures': [{'structure': NS + ':' + sid, 'weight': 1}], 'placement': placement})


def tags(sid, biomes):
    dump('tags/worldgen/biome/has_structure/' + sid, {'values': biomes})
    dump('tags/worldgen/structure/' + sid, {'values': [NS + ':' + sid]})
