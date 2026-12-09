#!/usr/bin/env python3
"""Writes the blockstates, models, item models, loot tables and lang file for
every door in WOODS. Run it after adding a name here or in DiagonalDoors.java.

Each door reuses vanilla textures, so no texture files are needed:
  posts       -> minecraft:block/<log> and <log>_top
  door leaves -> minecraft:block/<wood>_door_top and <wood>_door_bottom
"""
import json
import os

ROOT = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(ROOT, "assets", "diagonaldoors")
DATA = os.path.join(ROOT, "data", "diagonaldoors")
NS = "diagonaldoors"

# id, display name, log texture, log top texture, door top, door bottom
DOORS = [
    ("diagonaldoor",            "Diagonal Door",       "oak_log",      "oak_log_top",      "oak_door_top",      "oak_door_bottom"),
    ("spruce_diagonaldoor",     "Spruce Diagonal Door","spruce_log",   "spruce_log_top",   "spruce_door_top",   "spruce_door_bottom"),
    ("birch_diagonaldoor",      "Birch Diagonal Door", "birch_log",    "birch_log_top",    "birch_door_top",    "birch_door_bottom"),
    ("jungle_diagonaldoor",     "Jungle Diagonal Door","jungle_log",   "jungle_log_top",   "jungle_door_top",   "jungle_door_bottom"),
    ("acacia_diagonaldoor",     "Acacia Diagonal Door","acacia_log",   "acacia_log_top",   "acacia_door_top",   "acacia_door_bottom"),
    ("dark_oak_diagonaldoor",   "Dark Oak Diagonal Door","dark_oak_log","dark_oak_log_top","dark_oak_door_top","dark_oak_door_bottom"),
    ("mangrove_diagonaldoor",   "Mangrove Diagonal Door","mangrove_log","mangrove_log_top","mangrove_door_top","mangrove_door_bottom"),
    ("cherry_diagonaldoor",     "Cherry Diagonal Door","cherry_log",   "cherry_log_top",   "cherry_door_top",   "cherry_door_bottom"),
    ("bamboo_diagonaldoor",     "Bamboo Diagonal Door","bamboo_block", "bamboo_block_top", "bamboo_door_top",   "bamboo_door_bottom"),
    ("crimson_diagonaldoor",    "Crimson Diagonal Door","crimson_stem","crimson_stem_top","crimson_door_top",  "crimson_door_bottom"),
    ("warped_diagonaldoor",     "Warped Diagonal Door","warped_stem",  "warped_stem_top",  "warped_door_top",   "warped_door_bottom"),
    ("iron_diagonaldoor",       "Iron Diagonal Door",  "iron_block",   "iron_block",       "iron_door_top",     "iron_door_bottom"),
]

FACINGS = {"north": 0, "east": 90, "south": 180, "west": 270}

TEMPLATE_CLOSED = json.load(open(os.path.join(ASSETS, "models/block/diagonaldoor_model.json")))
TEMPLATE_OPEN = json.load(open(os.path.join(ASSETS, "models/block/diagonaldoor_model_powered.json")))


def write(path, data):
    full = os.path.join(ASSETS if path.startswith("assets/") else DATA, path.split("/", 2)[2])
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, "w") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


def strip_cullface(model):
    """
    Drop every "cullface" tag. Blockbench writes them for the leaf, but the leaf is turned 45
    degrees, so its faces never sit on a block boundary: a solid block beside the door just
    deletes that face and you see the dark inside of the leaf. The posts have no cullface,
    which is why only the door part went dark.
    """
    for element in model.get("elements", []):
        for face in element.get("faces", {}).values():
            face.pop("cullface", None)
    return model


POST_NUDGE = 0.32  # 0.02 blocks: closes the hairline gap between a post and the next block


def nudge_posts(model):
    """
    Push the two posts 0.02 blocks out along the diagonal.

    Only a post that is still exactly on the block edge moves, so running the generator twice
    cannot walk them further and further out.
    """
    for element in model["elements"][2:]:
        low, high = element["from"], element["to"]

        # "sitting on the edge" with a little slack: a couple of the faces are 0.025 inside it.
        # Already nudged posts are outside 0..16, so they never move twice.
        if 0 <= low[0] <= 0.1:
            low[0] -= POST_NUDGE
            high[0] -= POST_NUDGE
        elif 15.9 <= high[0] <= 16:
            low[0] += POST_NUDGE
            high[0] += POST_NUDGE

        if 0 <= low[2] <= 0.1:
            low[2] -= POST_NUDGE
            high[2] -= POST_NUDGE
        elif 15.9 <= high[2] <= 16:
            low[2] += POST_NUDGE
            high[2] += POST_NUDGE

    return model


def textured(template, log, log_top, top, bottom):
    model = nudge_posts(strip_cullface(json.loads(json.dumps(template))))
    model["textures"]["2"] = "minecraft:block/" + log
    model["textures"]["3"] = "minecraft:block/" + log_top
    model["textures"]["top"] = "minecraft:block/" + top
    model["textures"]["bottom"] = "minecraft:block/" + bottom
    model["textures"]["particle"] = "minecraft:block/" + bottom
    return model


MIRRORS = {
    # across x + z = 16: swaps the hinge post, keeps the leaf on the same side of the post line
    "flip": (lambda p: [16 - p[2], p[1], 16 - p[0]],
             {"north": "east", "east": "north", "south": "west", "west": "south",
              "up": "up", "down": "down"},
             -1),
    # across the post line x = z: keeps the hinge post, moves the leaf to the other half
    "side": (lambda p: [p[2], p[1], p[0]],
             {"north": "west", "west": "north", "east": "south", "south": "east",
              "up": "up", "down": "down"},
             -1),
    # both together, which comes out as a 180 degree turn
    "both": (lambda p: [16 - p[0], p[1], 16 - p[2]],
             {"north": "south", "south": "north", "east": "west", "west": "east",
              "up": "up", "down": "down"},
             1),
}


def mirror_element(element, mode):
    """
    Mirror one element of the open leaf.

    Up and down stay up and down; the four sides swap, a rotation about y flips its angle about
    the mirrored origin, and the mirror of a rotated box is exactly another rotated box.
    """
    point, faces, sign = MIRRORS[mode]

    a, b = point(element["from"]), point(element["to"])

    out = {
        "from": [min(a[0], b[0]), min(a[1], b[1]), min(a[2], b[2])],
        "to": [max(a[0], b[0]), max(a[1], b[1]), max(a[2], b[2])],
        "faces": {faces[side]: dict(face) for side, face in element["faces"].items()},
    }

    if "rotation" in element:
        rotation = element["rotation"]
        out["rotation"] = {
            "angle": sign * rotation["angle"],
            "axis": rotation["axis"],
            "origin": point(rotation["origin"]),
        }
        if "rescale" in rotation:
            out["rotation"]["rescale"] = rotation["rescale"]

    if "shade" in element:
        out["shade"] = element["shade"]

    return out


def mirror_leaf(model, mode):
    """The leaf mirrored; the posts are on neither mirror's moving part, so they never change."""
    copy = json.loads(json.dumps(model))
    copy["elements"][:2] = [mirror_element(element, mode) for element in copy["elements"][:2]]
    return copy


def without_posts(model):
    """The same model minus the post elements - used once a camo replaces the posts."""
    copy = json.loads(json.dumps(model))
    copy["elements"] = copy["elements"][:2]  # elements 0 and 1 are the two leaf halves
    return copy


def blockstate(models):
    """
    models maps (flip, side) -> (plain model, camo model).

    The model is turned for the facing only. Flip and side pick one of the four mirrored open
    leaves; closed, all four look the same.
    """
    variants = {}

    for facing, y in FACINGS.items():
        for flip in (False, True):
            for side in (False, True):
                plain, camo = models[(flip, side)]

                # camo=false: the model carries the posts; camo=true: the renderer draws them
                for is_camo in (False, True):
                    key = "facing=%s,flip=%s,side=%s,camo=%s" % (
                        facing,
                        "true" if flip else "false",
                        "true" if side else "false",
                        "true" if is_camo else "false",
                    )
                    model = camo if is_camo else plain
                    variants[key] = {"model": "%s:block/%s" % (NS, model), "y": y}

    return {"variants": variants}


def loot(door_id):
    return {
        "type": "minecraft:block",
        "pools": [{
            "rolls": 1,
            "entries": [{"type": "minecraft:item", "name": "%s:%s" % (NS, door_id)}],
            "conditions": [{"condition": "minecraft:survives_explosion"}],
        }],
    }


def recipe(door_id, vanilla_door):
    """One plain door, dropped anywhere in the grid, becomes the matching diagonal door."""
    return {
        "type": "minecraft:crafting_shapeless",
        "category": "building",
        "group": "diagonal_doors",
        # 1.21.4 writes a plain item id here, the same way the vanilla recipes do
        "ingredients": ["minecraft:" + vanilla_door],
        "result": {"id": "%s:%s" % (NS, door_id), "count": 1},
    }


def unlock(door_id, vanilla_door):
    """Makes the recipe show up in the recipe book once you are holding the plain door."""
    return {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_door": {
                "trigger": "minecraft:inventory_changed",
                "conditions": {"items": [{"items": "minecraft:" + vanilla_door}]},
            }
        },
        "requirements": [["has_door"]],
        "rewards": {"recipes": ["%s:%s" % (NS, door_id)]},
    }


# the invisible upper half every door shares: no state, no model, just a click box
write("assets/%s/blockstates/door_top.json" % NS,
      {"variants": {"": {"model": "%s:block/door_top" % NS}}})
# it has no elements, but 1.21.4 still wants a particle texture named in the model
write("assets/%s/models/block/door_top.json" % NS,
      {"ambientocclusion": False, "textures": {"particle": "minecraft:block/oak_planks"}, "elements": []})

lang = {}

for door_id, name, log, log_top, top, bottom in DOORS:
    closed_model = "%s_model" % door_id
    open_model = "%s_model_powered" % door_id
    closed_camo = "%s_model_camo" % door_id
    open_camo = "%s_model_powered_camo" % door_id
    open_mirror = "%s_model_powered_mirror" % door_id
    open_mirror_camo = "%s_model_powered_mirror_camo" % door_id
    open_side = "%s_model_powered_side" % door_id
    open_side_camo = "%s_model_powered_side_camo" % door_id
    open_both = "%s_model_powered_mirror_side" % door_id
    open_both_camo = "%s_model_powered_mirror_side_camo" % door_id

    closed = textured(TEMPLATE_CLOSED, log, log_top, top, bottom)
    opened = textured(TEMPLATE_OPEN, log, log_top, top, bottom)

    poses = {
        closed_model: closed,
        open_model: opened,
        closed_camo: without_posts(closed),
        open_camo: without_posts(opened),
        open_mirror: mirror_leaf(opened, "flip"),
        open_mirror_camo: without_posts(mirror_leaf(opened, "flip")),
        open_side: mirror_leaf(opened, "side"),
        open_side_camo: without_posts(mirror_leaf(opened, "side")),
        open_both: mirror_leaf(opened, "both"),
        open_both_camo: without_posts(mirror_leaf(opened, "both")),
    }

    for model_name, model in poses.items():
        write("assets/%s/models/block/%s.json" % (NS, model_name), model)

    write("assets/%s/models/item/%s.json" % (NS, door_id), {"parent": "%s:block/%s" % (NS, closed_model)})

    # 1.21.4 wants a client item definition per item, pointing at the model above
    write("assets/%s/items/%s.json" % (NS, door_id),
          {"model": {"type": "minecraft:model", "model": "%s:item/%s" % (NS, door_id)}})

    closed_pair = (closed_model, closed_camo)
    opened_models = {
        (False, False): (open_model, open_camo),
        (False, True): (open_side, open_side_camo),
        (True, False): (open_mirror, open_mirror_camo),
        (True, True): (open_both, open_both_camo),
    }

    write("assets/%s/blockstates/%s.json" % (NS, door_id),
          blockstate({key: closed_pair for key in opened_models}))
    write("assets/%s/blockstates/%s_open.json" % (NS, door_id), blockstate(opened_models))
    write("data/%s/loot_table/blocks/%s.json" % (NS, door_id), loot(door_id))
    write("data/%s/loot_table/blocks/%s_open.json" % (NS, door_id), loot(door_id))

    vanilla_door = top[:-len("_top")]  # "oak_door_top" -> "oak_door"
    write("data/%s/recipe/%s.json" % (NS, door_id), recipe(door_id, vanilla_door))
    write("data/%s/advancement/recipes/%s.json" % (NS, door_id), unlock(door_id, vanilla_door))

    lang["block.%s.%s" % (NS, door_id)] = name
    print("wrote", door_id)

write("assets/%s/lang/en_us.json" % NS, lang)
print("wrote lang for", len(lang), "doors")
