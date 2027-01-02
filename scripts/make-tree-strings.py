#!/usr/bin/env python3
"""Writes app/src/main/res/values/tree.xml from the tech tree (spec 10.13): the names of nodes, actions and phenomena.

Run from anywhere after the data file changes: python3 scripts/make-tree-strings.py
TreeStringsTest fails while the file does not match the data.
"""

import json
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parent.parent
DATA = ROOT / "assets/data/tech-tree.json"
OUT = ROOT / "app/src/main/res/values/tree.xml"

# Read as "somebody saw ... for the first time" (spec 5.3), so each is a thing and not an id spelled out
PHENOMENA = {
    "naturalFire": "a wild fire", "cookedByFire": "food cooked by a fire", "sparks": "sparks",
    "nightSky": "the night sky", "animalTracks": "animal tracks", "deadAnimal": "a dead animal",
    "coldNight": "a cold night", "fishSeen": "fish in the water", "illnessSeen": "illness", "woundSeen": "a wound",
    "birthSeen": "a birth", "drought": "a drought", "driedFood": "food dried by the sun", "bentBranch": "a bent branch spring back",
    "floatingLog": "a floating log", "coloredEarth": "coloured earth", "seedSprouting": "a seed sprout",
    "youngAnimal": "a young animal", "clayHardened": "clay that had hardened", "spoiledFood": "food gone bad",
    "flood": "a flood", "soilTired": "tired soil", "richGrowth": "rich growth where animals had been",
    "tannedHide": "a hide that had tanned", "fermentedFood": "food that had fermented", "saltCrust": "a crust of salt",
    "heavyLoad": "the strain of a heavy load", "oreChanged": "ore changed by fire", "violenceSeen": "violence",
    "charredWood": "charred wood", "windFire": "the wind fanning a fire", "rollingLog": "a rolling log",
    "windPush": "the wind pushing things along", "meltedSand": "melted sand", "hotFurnace": "a furnace burn very hot",
    "flowingWater": "flowing water", "hardenedPowder": "powder set hard after rain", "epidemic": "an epidemic",
    "pulpDried": "pulp dried into a sheet", "smokeIllness": "illness from smoke", "lightBent": "light bending",
    "ashAndFat": "what ash and fat make together", "steam": "steam", "lodestonePull": "the pull of a lodestone",
    "flashBurn": "a sudden flash of fire", "floodedShaft": "a flooded mine shaft",
    "milkerImmunity": "milkers spared by an illness", "staticSpark": "a spark from dry cloth or sky", "oilSeep": "oil seeping up",
    "elasticSap": "sap that stretches", "lightDarkens": "something darkened by light", "birdFlight": "birds in flight",
    "iceFormed": "ice", "mouldKills": "mould killing what causes rot", "pestSwarm": "a swarm of pests", "pollution": "pollution",
}


def words(camel):
    return re.sub(r"(?<=[a-z])(?=[A-Z])", " ", camel).lower()


def escape(text):
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "\\'").replace('"', '\\"')


def string(name, text):
    return f'    <string name="{name}">{escape(text)}</string>'


def main():
    tree = json.loads(DATA.read_text(encoding="utf-8"))
    seen = {e["id"] for n in tree["nodes"] for e in n["exposure"] if e["kind"] == "phenomenon"}
    unknown = seen - PHENOMENA.keys()
    assert not unknown, f"phenomena without words: {sorted(unknown)}"
    lines = [
        '<?xml version="1.0" encoding="utf-8"?>',
        "<!-- Made by scripts/make-tree-strings.py from assets/data/tech-tree.json. Do not edit by hand. -->",
        "<resources>",
        "    <!-- Names of the nodes of the tech tree: node_ and the id with _ for - -->",
        *(string("node_" + n["id"].replace("-", "_"), n["name"]) for n in tree["nodes"]),
        "    <!-- What somebody does: action_ and the id -->",
        *(string("action_" + a["id"], words(a["id"])) for a in tree["actions"]),
        "    <!-- What somebody saw: phenomenon_ and the id -->",
        *(string("phenomenon_" + key, text) for key, text in PHENOMENA.items()),
        "</resources>",
        "",
    ]
    OUT.write_text("\n".join(lines), encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
