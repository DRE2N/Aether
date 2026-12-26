"""Iva and Oren. He is a heavy sword in a flooded hall, she is shears and thread."""


def numbered(pack, name, numbers, digits=1):
    return [f"{pack}/{name}{n:0{digits}d}" for n in numbers]


POOLS = {
    "air": numbered("swishes", "swish-", (9, 7, 8)),
    "light": numbered("swishes", "swish-", (1, 5, 10)),
    "blade": numbered("sword", "sword.", (2, 5, 8)),
    "clash": numbered("clash", "sword_clash.", (1, 4, 8)),
    "shears": numbered("shears", "garden_shears_", (1, 2), 2) + ["shears/hair_scissors_02"],
    "snip": numbered("shears", "hair_scissors_", (1, 2), 2) + ["shears/garden_shears_02"],
    "slam": numbered("misc", "slam_", (2, 3, 7), 2),
    "splash": numbered("misc", "splash_", (1, 2), 2),
    "gong": ["misc/gong_02"],
    "thread": numbered("misc", "spring_", (1, 2, 6), 2),
    "rip": numbered("more", "Velcro_", (1, 2, 3), 2),
    "cloth": numbered("more", "Cloth_", (1, 6, 7), 2),
    "deep": ["horror/Very Bassy 3", "horror/Very Bassy 2", "horror/Bassy 6"],
    "eerie": ["horror/Mid 13", "horror/Mid 10"],
    "shriek": ["horror/High 18", "horror/High 1"],
    "heart": ["heart/heartbeat_fast_reverb"],
    "breath": ["ghost/ghostbreath"],
}

SOUNDS = {
    "oren/swing": (.62, 3, .22, [(0, 1, "air", .42, dict(low=70, high=5000)), (.03, .5, "blade", .55, dict(high=4500, long=.7)), (0, .35, "cloth", .7, dict(long=.5))]),
    "oren/hit": (.7, 3, .15, [(0, 1, "slam", .8, {}), (0, .5, "clash", .55, dict(high=5000, long=.4)), (0, .35, "splash", .8, {})]),
    "oren/slam": (.9, 3, .45, [(0, 1, "slam", .55, {}), (0, .7, "deep", 1.1, dict(long=2.2)), (.03, .7, "splash", .55, {}), (0, .4, "gong", .5, dict(high=2500, long=1.4))]),
    "iva/swing": (.5, 3, .15, [(0, .9, "light", .7, dict(low=200)), (.05, .8, "shears", .85, dict(high=9000)), (0, .3, "cloth", 1.3, dict(long=.3))]),
    "iva/hit": (.6, 3, .12, [(0, 1, "snip", .8, dict(high=9000)), (0, .7, "slam", 1.3, dict(long=.25)), (.02, .35, "rip", 1.1, dict(high=8000, long=.25))]),
    # Three seconds, in which the thread is pulled tight. It ends when the worlds flip.
    "dread": (.6, 1, .2, [(0, .9, "heart", 1, dict(keep=True)), (1.1, 1, "heart", 1.15, dict(keep=True)), (2.05, 1, "heart", 1.3, dict(keep=True)),
                          (0, .5, "eerie", 1.1, dict(back=True, long=2.9, slow=1.5)), (1.0, .28, "thread", .7, {}), (1.8, .34, "thread", .95, {}), (2.4, .42, "thread", 1.3, {})]),
    "tear": (.95, 2, .5, [(0, 1, "rip", .42, dict(high=8000)), (0, .8, "rip", .75, {}), (0, .9, "deep", .9, dict(long=2.6)), (.02, .5, "thread", .5, {}), (.1, .35, "shriek", .8, dict(long=2))]),
    "thread": (.8, 1, .6, [(0, 1, "thread", .5, {}), (0, .6, "snip", .6, {}), (.12, .7, "deep", .75, dict(long=3)), (.2, .45, "breath", .8, dict(keep=True))]),
    "stagger": (.8, 2, .4, [(0, 1, "clash", .5, dict(high=6000)), (0, .8, "slam", .6, {}), (0, .7, "gong", .7, dict(high=3500)), (.25, .3, "breath", 1, dict(long=1.6))]),
}
