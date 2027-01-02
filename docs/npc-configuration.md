
## Basic Configuration

### Required Fields

```yaml
class: de.erethon.aether.creature.AetherBaseMob
# The Java class that handles this NPC's behavior
# Common options:
#   - de.erethon.aether.creature.AetherBaseMob (basic mob)
#   - de.erethon.aether.creature.AetherPlayer (player-like NPC)
#   - de.erethon.aether.creature.ModelledMob (uses Daedalus)
#   - de.erethon.aether.creature.hellhound.Hellhound (a ModelledMob that rises from the ashes, runs and does not burn)

displayType: pig
# The base Minecraft entity type to use for hitbox and basic behavior
# Examples: pig, zombie, skeleton, player, villager, etc.

version: 1
# Configuration version number. Mobs will get updated if their version is below this number.
```

### Display & Identity

```yaml
name:
  en: "My NPC"  # English name
  de: "Mein NPC"  # German name

model: "my_model_id"
# Optional. Daedalus model ID to use for this NPC. Only works with ModelledMob class.

mobCategory: MONSTER
# Optional. Override the mob category, used for spawning limits
# Options: MONSTER, CREATURE, AMBIENT, WATER_CREATURE, WATER_AMBIENT, MISC
# Default: MONSTER
```

### General Settings

```yaml
instancable: false
# If true, each player sees their own instance of this NPC
# Useful for quest NPCs or personal interactions
# Default: false

config:
  collision: true
  # If true, the NPC has collision with players and entities
  # Default: true
  
  persistent: false
  # If true, the NPC persists across chunk unloads. For example in vanilla, most monsters are not persistent.
  # Default: false
  
  invulnerable: false
  # If true, the NPC cannot take any damage
  # Default: false
  
  invulnerableToPlayers: false
  # If true, the NPC cannot take damage from players specifically but can still take damage from other mobs or environmental sources
  # Default: false
  
  glowing: false
  # If true, the NPC will have the glowing effect
  # Default: false
  
  gravity: true
  # If true, the NPC is affected by gravity
  # Default: true
  
  nametagVisible: false
  # If true, the NPC's nameplate is visible
  # Default: false
  
  noDamageTicks: 20
  # Number of ticks the NPC is invulnerable after taking damage
  # Default: 20 (1 second)
  
  maximumAir: 20
  # Maximum air the NPC can have underwater (in ticks)
  # Default: 20
```

### Player Skin (only for AetherPlayer)

```yaml
skin: "https://minesk.in/abc123def456"
# Mineskin URL for player skin
# Get skins from https://mineskin.org

skins:
  - "https://minesk.in/abc123def456"
  - "https://minesk.in/xyz789ghi012"
# Optional. List of multiple skins - one will be randomly selected per spawn
# If specified, overrides the single 'skin' value
```

---

## Spells

Spells are cast at specific triggers. Requires Spellbook plugin.

```yaml
spells:
  onAttack:
    # Spells cast when the NPC attacks
    Cleave:
      chance: 20  # 20% chance to cast
    DaggerThrow:
      chance: 15  # 15% chance to cast
  
  onDamaged:
    # Spells cast when the NPC takes damage
    DashBack:
      chance: 10  # 10% chance to cast
    Heal:
      chance: 5
  
  onTimer:
    # Spells cast on a timer (periodically)
    Buff:
      chance: 100  # Cast every timer tick
  
  onDeath:
    # Spells cast when the NPC dies
    Explosion:
      chance: 100  # Always cast on death
  
  onTarget:
    # Spells cast when the NPC targets an entity
    WarCry:
      chance: 50  # 50% chance when targeting
```

Spell names must match spell IDs defined in Spellbook configuration.

---

## Leveling System

Set `level: 5` for a mob with a fixed level and the shared combat stats. Use
`leveling` to choose among weighted levels or to define level-specific loot.
A level supplied by a spawner, a region, or QuestsXL takes precedence over the
creature file. A fixed `level` in the creature file takes precedence over its
weighted selection.

Aether copies `mob-attribute-curves.yml` to its data folder on first startup.
Each configured stat uses `base × (1 + growth × (level − 1))^exponent`, with the
curve input limited to levels 1–20. Mobs with a chosen level or an authored
curve stat use the curves. An unlevelled NPC can opt in with
`useAttributeCurves: true`, and a creature can opt out with `useAttributeCurves: false`.

For stats with an active curve, Aether adds both the creature's top-level
`attributes` value and the inherited `leveling.<level>.attributes` roll to the
curve. Use negative values for weaker variants. Attributes without an active
curve, such as movement speed, use absolute values. For example, this level 5
skirmisher uses shared stats with 12 less HP.

```yaml
level: 5
attributes:
  0:
    id: max_health
    value: -12
```

The curve is the normal mob on the map. Everything stronger or weaker gets a
`rank`, which multiplies the curve. `trash` is the default.

| Rank | For | Fight alone |
| --- | --- | --- |
| `minion` | summoned creatures and swarms | 2-4 s |
| `trash` | normal mobs on the map | 7-10 s |
| `dungeon` | normal mobs in dungeons | 10-15 s |
| `veteran` | tough ones on the map and in dungeons | 16-23 s |
| `elite` | elites and leaders | 30-45 s |
| `boss` | bosses and guardians | made for groups |

Offsets do not grow with the level, so a mob with several levels should only
use a rank. On a fixed level they can make a mob up to 30 % weaker or stronger.
Arrows of bows and crossbows deal 80 % of the attack of the mob.

Reload Aether after changing the curve file. The curves apply to new spawns.
Saved mobs keep their existing stats until their creature version is bumped or
they respawn.

```yaml
leveling:
  1:  # Level 1 configuration
    weight: 100
    # Weight for random selection. Higher = more common.
    # Example: If level 1 has weight 100 and level 2 has weight 50,
    # level 1 will spawn 66% of the time, level 2 33% of the time.
    
    attributes:
      # Attribute bonuses for this level
      0:
        id: "max_health"
        value: 10  # HP added to the shared curve
      1:
        id: "attack_damage"
        min: 10  # Absolute value for this uncurved attribute
        max: 15
    
    loot:
      # Level-specific loot (overrides base loot)
      xp:
        min: 10
        max: 20
        # Random XP between 10 and 20
      
      items:
        - "minecraft:iron_sword;100"
        - "minecraft:iron_ingot;50"
  
  5:  # Level 5 configuration
    weight: 50
    # Less common than level 1
    
    attributes:
      0:
        id: "max_health"
        min: 15
        max: 25
      1:
        id: "attack_damage"
        value: 25
      2:
        id: "movement_speed"
        value: 0.3
    
    loot:
      xp:
        value: 100
        # Fixed XP value
      
      items:
        - "minecraft:diamond_sword;100"
        - "minecraft:diamond;75"
        - "erethon:legendary_item;10"
  
  10:  # Level 10 configuration (boss level)
    weight: 10
    # Very rare spawn
    
    attributes:
      0:
        id: "max_health"
        value: 100
      1:
        id: "attack_damage"
        value: 50
      2:
        id: "armor"
        value: 20
      3:
        id: "knockback_resistance"
        value: 1.0
    
    loot:
      xp:
        min: 500
        max: 1000
      
      items:
        - "erethon:boss_drop;100"
        - "minecraft:nether_star;50"
```

### How Leveling Works

1. When no fixed or external level is supplied, Aether selects a level using the configured weights.
2. For each level attribute, Aether uses the highest configured level at or below the selected level.
3. Loot uses the highest configured level at or below the selected level.

Example:
- Level 3 spawns but only levels 1, 5, and 10 are configured
- The level 3 health curve receives the level 1 health bonus.
- Attack damage comes from level 1
- Loot comes from level 1

### Migrating absolute combat stats

Run the migration against old creature YAML before loading it with curves.
Pass the complete curve configuration used by the target server. The tool
prints the files it would change. Add `--write` to apply the offsets.

```powershell
java --class-path <snakeyaml-2.7.jar> tools/MigrateMobAttributeCurves.java <creatures-dir> src/main/resources/mob-attribute-curves.yml
```

Migration preserves authored values and ranges at their configured levels.
Top-level values use the fixed `level`, or level 1 when there is no fixed level.
Inherited offsets continue to follow the curve between authored levels.

---

## Interaction

### Messages

```yaml
interaction:
  messages:
    # Messages displayed above the NPC
    - "Hello there!"
    - "How can I help you?"
    - "Welcome, traveler!"
  
  randomTalker: true
  # If true, randomly says one of the messages when players are nearby
  # Default: false
```

### Sounds

```yaml
interaction:
  sounds:
    attack: "minecraft:entity_wolf_howl"
    # Sound played when attacking
    
    ambient: "minecraft:entity_villager_ambient"
    # Sound played periodically
    
    shoot: "minecraft:entity_skeleton_shoot"
    # Sound played when shooting projectiles
    
    death: "minecraft:entity_zombie_death"
    # Sound played on death
    
    hurt: "minecraft:entity_player_hurt"
    # Sound played when taking damage
```

All sounds are optional. Use Minecraft sound IDs from the Bukkit Sound enum.

---

## Combat

### Team/Faction

```yaml
team: "Brotherhood"
# Optional. Faction name for team-based combat
# NPCs in the same team won't attack each other
```

### Home Location

```yaml
homeLocation:
  x: 100
  y: 64
  z: 200
  range: 32
  # NPC will try to stay within this range of the home location
  # Useful for guards or stationary NPCs.
  # NPCs spawned from a Spawner or QXL event will automatically set their home location to their spawn point.
```

---

## QXL Integration

Aether supports QuestsXL integration through the `qxl` section. This allows you to add QuestsXL actions and conditions to your NPCs.

```yaml
qxl:
  # Standard QuestsXL action/condition format
  # See QuestsXL documentation for available actions and conditions
  # https://erethon.de/docs/questsxl
  
  # Example actions:
  onDeathActions:
    - "give_item: item=diamond; amount=5"
  visibilityConditions:
    - "has_quest: quest=my_quest"
```
---

## Natural spawns in caves

Camps from `mob-spawns.yml` stand on the surface. A biome with `underground: true` gets them on the floor of its caves instead, for players who are more than 8 blocks below the surface. The mobs keep their own levels there, and the mobs and levels of regions do not count.

```yaml
biomes:
  erethon:mushroom_cave:
    underground: true
    mobs:
      Cave_Mushroom_Brown: 2
      Cave_Mushroom_Red: 1
```

## AI Configuration

AI controls the NPC's behavior through goals and targets.

```yaml
ai:
  goals:
    # Goals define what actions the NPC takes
    # Format: <priority>;<goal_type>;<parameters>
    - "0;float"
    - "1;melee_attack;0.25;true"
    - "2;random_stroll;0.2;80;false"
    - "3;look_at_players;8;100"
    - "4;random_look_around"
  
  targets:
    # Targets define what the NPC attacks
    # Format: <priority>;<target_type>;<parameters>
    - "0;hurt_target"
    - "1;nearest_attackable;player;true"
```

### Available Goals

#### Movement Goals

**FLOAT**
```yaml
- "0;float"
```
Makes the NPC float in water.

**RANDOM_STROLL**
```yaml
- "2;random_stroll;<speed>;<interval>;<checkNoActionTime>"
```
- `speed` - Movement speed multiplier (e.g., 0.2)
- `interval` - Ticks between movement attempts (e.g., 80)
- `checkNoActionTime` - Whether to check if the mob is doing nothing (true/false)

**RANDOM_SWIM**
```yaml
- "2;random_swim;<speed>;<interval>;<checkNoActionTime>"
```
Same parameters as RANDOM_STROLL but for swimming.

**AVOID_WATER**
```yaml
- "1;avoid_water"
```
Makes the NPC avoid walking into water.

**FLEE_SUN**
```yaml
- "1;flee_sun;<speedModifier>"
```
- `speedModifier` - Speed multiplier when fleeing sun (e.g., 0.25)

**RESTRICT_SUN**
```yaml
- "1;restrict_sun"
```
Prevents the NPC from moving into sunlight.

**PANIC**
```yaml
- "1;panic;<speedModifier>"
```
- `speedModifier` - Speed multiplier when panicking (e.g., 0.3)

**DOOR_INTERACT**
```yaml
- "1;door_interact"
```
Allows the NPC to open doors.

#### Combat Goals

**MELEE_ATTACK**
```yaml
- "1;melee_attack;<speedModifier>;<followTargetIfNotSeen>"
```
- `speedModifier` - Speed multiplier when chasing target (e.g., 0.25)
- `followTargetIfNotSeen` - Whether to follow target through blocks (true/false)

**RANGED_BOW_ATTACK**
```yaml
- "0;ranged_bow_attack;<speedModifier>;<minDistance>;<maxDistance>"
```
- `speedModifier` - Movement speed during combat (e.g., 0.2)
- `minDistance` - Minimum attack distance in blocks (e.g., 4)
- `maxDistance` - Maximum attack distance in blocks (e.g., 20)

**RANGED_CROSSBOW_ATTACK**
```yaml
- "0;ranged_crossbow_attack;<minDistance>;<maxDistance>"
```
- `minDistance` - Minimum attack distance in blocks (e.g., 4)
- `maxDistance` - Maximum attack distance in blocks (e.g., 20)

**KEEP_AWAY**
```yaml
- "1;keep_away;<closest>;<farthest>"
```
For mobs that fight from behind with something else than a bow, such as [moves](#moves). Groups treat them like archers.
- `closest` - It retreats from whoever is closer (default 5.5)
- `farthest` - It follows whoever is farther away (default 12)

**LEAP_AT_TARGET**
```yaml
- "1;leap_at;<leapMotion>"
```
- `leapMotion` - Leap height/power (e.g., 0.4)

#### Interaction Goals

**LOOK_AT_PLAYERS**
```yaml
- "3;look_at_players;<lookDistance>;<probability>"
```
- `lookDistance` - Distance to look at players (e.g., 8)
- `probability` - Chance per tick to look (e.g., 100)

**RANDOM_LOOK_AROUND**
```yaml
- "4;random_look_around"
```
Makes the NPC randomly look around.

### Available Targets

**HURT_TARGET**
```yaml
- "0;hurt_target"
```
Targets entities that hurt this NPC.

**NEAREST_ATTACKABLE**
```yaml
- "1;nearest_attackable;<entityType>;<checkVisibility>"
```
- `entityType` - Entity type to target (e.g., player, zombie, skeleton)
- `checkVisibility` - Whether to require line of sight (true/false)

**AVOID_TARGET**
```yaml
- "1;avoid_target;<entityType>;<maxDistance>;<walkSpeedModifier>;<sprintSpeedModifier>"
```
- `entityType` - Entity type to avoid
- `maxDistance` - Distance to start avoiding (e.g., 10)
- `walkSpeedModifier` - Walking speed when avoiding (e.g., 0.2)
- `sprintSpeedModifier` - Sprint speed when avoiding (e.g., 0.3)

### Running

A model with an animation called `run` uses it instead of `walk` while its mob is faster than 3 blocks per second. Bosses and their
helpers decide themselves how they move.

### Ordinary Blows of Models

```yaml
ai:
  melee:
    reach: 2.4   # blocks from its middle to the farthest place where it hits. Without it, its hitbox decides.
    height: 2    # how far above or below it somebody can stand and still be hit
    ticks: 27    # length of its animation "attack", in which the blow has to land after 10 ticks
    effects:     # effects of Spellbook for whoever is hit, with the ticks they last
      Bleeding: 80
```

Without `ticks`, the animation only begins when the blow hits. Hermes offers the effects `Bleeding`, `Poison` and `Slow`.

`ai.leader: true` makes the mob the leader of its camp. The others follow it, and animals scatter for a moment when it
dies. A camp has at most one of them. Without one, it can get a random leader.

### Moves

Special attacks that the mob does from time to time instead of an ordinary blow. Each is an animation together with a
spell, actions, or both. It needs no class of its own. A mob with moves does not use the attacks of its fighting style.

```yaml
ai:
  movePause: 50      # ticks between two moves, at least. Up to twice as long.
  staggerTicks: 18   # how long it staggers when somebody stops a move. Its model can have an animation "stagger" for that.
  moves:
    slam:
      spell: OrcSlam
      animation: slam
      ticks: 46
      rest: 140
      conditions: ["target_distance_lt;3.8", "target_height_lt;2"]
    call:
      animation: call
      ticks: 48
      rest: 500
      actsAt: 14
      actions: ["enrage;160;16", "play_sound;minecraft:event.raid.horn;6;0.8"]
      conditions: ["squad_calm;2;16"]
```

- `spell` - Cast when the animation begins. Whom it hits, how hard, and the area that is shown before are in the file of the spell.
- `animation` - Of its model. Can be left out.
- `ticks` - Length of the animation.
- `rest` - At least that many ticks until it does the same again.
- `conditions` - The same as in `ai.behavior`. All of them have to be true. Distances are on the ground and grow with the size of the mob.
- `actions` - The same as in `ai.behavior`, done at the tick `actsAt`. Without `actsAt`, that is when the spell does something.
- `urgent: true` - For attacks that keep somebody away. They come before the others and do not wait for `movePause`.
- `interrupt` - What stops it: `heavy` for a blow of at least 12 % of its health (default), `any`, or `never`. A stun always does.
- `interruptibleUntil` - Only before this tick. Without it, as long as the spell needs the mob.

`state_time_at_least`, `cooldown_ready`, `set_cooldown` and `cast_spell` only work in `ai.behavior`.

Spells for moves are in `mob/` of SpellbookSpells. They can be used by any mob, and their values are in their files:

- `mob.Strike` - Shows a circle, a lane or a cone, and hits everybody in it once. Can leap there, pull, push away or hop back.
- `mob.HoldingStrike` - The same, and holds whoever it hits.
- `mob.Lob` - Throws something in an arc that can leave a cloud behind.
- `mob.SweepingBreath` - Breathes fire from one side to the other.
- `mob.MendAlly` - Heals whoever of its side needs it most.

`castTicks` of the spell has to fit the animation, and until `aimTicks` the mob turns to its target.

---

## Advanced Behavior AI (Optional)

`ai.behavior` is an optional state-machine based AI layer for more advanced mobs.

- If `ai.behavior` is **not** set, the mob behaves exactly like before (normal goals + spell triggers + qxl section).
- If `ai.behavior` is set, behavior states run in parallel and can drive advanced decisions.
- `tickInterval` is configurable per mob and defaults to `2` ticks.

```yaml
ai:
  behavior:
    tickInterval: 2
    initialState: combat
    states:
      combat:
        onTick:
          - "cast_spell;FlameBolt;TARGET;40;16"
          - "move_to_target;1.15"
        transitions:
          low_health:
            to: retreat
            priority: 10
            minStateTicks: 20
            conditions:
              - "health_below_pct;35"

      retreat:
        onTick:
          - "move_away_from_attacker;10;1.3"
        transitions:
          recovered:
            to: combat
            conditions:
              - "health_above_pct;55"
              - "state_time_at_least;40"
```

### Behavior State Fields

- `onEnter` - Runs once when entering state
- `onExit` - Runs once when leaving state
- `onTick` - Runs every `tickInterval` while in state
- `onDamaged` - Runs when mob is damaged
- `onAttack` - Runs when mob lands an attack
- `onTarget` - Runs when mob gets a new target
- `onDeath` - Runs on death
- `transitions` - Named transition list with `to`, optional `priority`, optional `minStateTicks`, and `conditions`

### Built-in Conditions (`transitions.*.conditions`)

- `always` - Always returns true. Useful as a fallback transition if no other condition matches.
- `has_target` - True when the mob currently has an attack target. Use this to gate combat-only states.
- `health_below_pct;<percent>` - True when current health is at or below the given percent. Common for enrage or retreat triggers.
- `health_above_pct;<percent>` - True when current health is at or above the given percent. Useful for returning from defensive states.
- `target_distance_lt;<blocks>` - True when the current target is closer than the distance. Good for kiting or panic switches.
- `target_distance_gt;<blocks>` - True when the target is farther away than the distance (or no target exists). Useful to re-enter pressure states.
- `target_height_lt;<blocks>` - True when the target stands less than that above or below the mob.
- `target_reachable` - True when the mob can and may go to its target.
- `target_has_no_effect;<effect>` - True unless the target has this Spellbook effect, for example `Rooted`.
- `ally_below_pct;<percent>;<blocks>` - True when somebody else of its group has less health than that and can be seen.
- `squad_calm;<fighting>;<blocks>` - True when at least that many of its group fight and nobody has made them furious yet.
- `attacker_distance_lt;<blocks>` - True when the last attacking player is within range. Useful for reactive behavior after getting hit.
- `attacker_distance_gt;<blocks>` - True when the last attacking player is outside range (or missing). Useful for disengage logic.
- `state_time_at_least;<ticks>` - True after staying in the current state for at least the given ticks. Prevents rapid state thrashing.
- `cooldown_ready;<key>` - True when the named behavior cooldown has expired. Use together with `set_cooldown` actions.
- `random_chance;<0-100>` - Rolls chance each evaluation cycle and succeeds on hit. Good for small behavior variation.
- `qxl_visibility` - Checks QXL visibility conditions using the last attacking player as context. Useful when AI should respect quest visibility.
- `qxl_spawn` - Checks QXL spawn conditions from the holder. Useful for quest-driven activation/deactivation.

### Built-in Actions (`on*` lists)

- `set_cooldown;<key>;<ticks>`
- `cast_spell;<spellId>;<mode>;<cooldownTicks>;<range>`
  - `mode`: `TARGET`, `SELF`, `NEAREST`, `LAST_DAMAGE`
- `enrage;<ticks>;<blocks>` - Faster and stronger for a while. Also everybody of its group within that many blocks, or only itself without them.
- `play_sound;<sound>;<volume>;<pitch>`
- `move_to_target;<speed>`
- `move_away_from_attacker;<distance>;<speed>`
- `clear_target`
- `set_target_last_attacker`
- `set_target_nearest_player;<range>`
- `look_at_target;<maxYaw>;<maxPitch>`
- `clear_goals`
- `reset_default_goals`
- `apply_goal_profile;<profileId>`

### Goal-Related Actions

- `clear_goals` - Removes all currently active goal and target goals from the mob. Use this when a state should fully pause movement/target AI.
- `reset_default_goals` - Rebuilds the mob's original goals and targets from config (`ai.goals`/`ai.targets`). Use this to cleanly leave scripted phases.
- `apply_goal_profile;<profileId>` - Replaces current goals with a configured profile from `ai.behavior.goalProfiles`. This is the main way to switch combat style between states.

### Goal Profile Switching

You can define alternate goal/target sets and switch to them from behavior actions.

```yaml
ai:
  behavior:
    goalProfiles:
      aggressive:
        goals:
          - "0;float"
          - "1;melee_attack;1.3;true"
        targets:
          - "0;hurt_target"
          - "1;nearest_attackable;player;true"

      defensive:
        goals:
          - "0;float"
          - "2;random_stroll;0.2;80;false"
        targets:
          - "0;hurt_target"
```

Then switch inside a state with:

```yaml
onEnter:
  - "apply_goal_profile;defensive"
```

### One Complete YAML Example

```yaml
ai:
  goals:
    - "0;float"
    - "1;melee_attack;1.0;true"
  targets:
    - "0;hurt_target"
    - "1;nearest_attackable;player;true"

  behavior:
    tickInterval: 2
    goalProfiles:
      normal:
        goals:
          - "0;float"
          - "1;melee_attack;1.0;true"
        targets:
          - "0;hurt_target"
          - "1;nearest_attackable;player;true"
      berserk:
        goals:
          - "0;float"
          - "1;melee_attack;1.5;true"
        targets:
          - "0;hurt_target"
          - "1;nearest_attackable;player;true"

    initialState: normal
    states:
      normal:
        onEnter:
          - "apply_goal_profile;normal"
        transitions:
          enrage:
            to: berserk
            conditions:
              - "health_below_pct;30"

      berserk:
        onEnter:
          - "apply_goal_profile;berserk"
          - "set_cooldown;berserk_lock;80"
        onExit:
          - "reset_default_goals"
        transitions:
          calm:
            to: normal
            conditions:
              - "cooldown_ready;berserk_lock"
              - "health_above_pct;45"
```

For full ready-to-copy behavior examples, see `docs/behavior-ai-examples.md`.

## Boss defiance bar

Any authored Aether creature can opt into the shared boss CC bar, regardless of
its Java entity class or model. The bar opens for a timed window, accepts
control pressure from Spellbook skills, and staggers the boss when depleted.
While broken, AI pauses and incoming damage is multiplied. Ordinary knockback
does not move a configured boss.

```yaml
boss:
  breakbar:
    enabled: true
    name: "Defiance"
    max: 100
    autoWindow: true
    windowTicks: 140
    intervalTicks: 280
    brokenTicks: 100
    damageMultiplier: 1.5
    viewRadius: 32
```

With `autoWindow: true`, the first window opens after 40 ticks and later
windows follow `intervalTicks`. To tie the bar to a specific attack, set
`autoWindow: false` and put `- "open_breakbar"` in that behavior state's
`onEnter` actions. Do not put it in `onTick`: a state transition should choose
the moment players can interrupt. A failed bar resets when its window closes.
Transitions can use `breakbar_broken` or `breakbar_failed` conditions to branch
to stagger recovery or a missed-interrupt attack. A failed result stays available
until the next window opens; the broken condition lasts for the exposed window.
The encounter must still author the dangerous cast and its responses: opening
the bar alone does not create those consequences.

Bar pressure is fixed per skill and does not scale with combat attributes.
At window start, `max` rises by 40% for each additional nearby participant,
up to four participants. The bar is visible to nearby players who can see and
interact with that encounter instance. A solo boss can use a shorter window or
lower bar budget; group encounters can demand coordinated control.

Bosses whose class is an `ActionBoss`, such as the Gilded, fight with moves of
their model. `boss.blowWarnings` marks where a blow is about to land:

```yaml
boss:
  blowWarnings: charged # none (default), charged or all
```

`charged` only marks moves that the boss charges up, and the hands of the Gilded that
fall on somebody. The mark
turns with the boss while it aims and stays where it is once the boss has
committed. Other mobs ignore this setting. Hermes has it on the Boss page.

Some classes have settings of their own. They are described once, in the
`MobSettings` of the class, with a label, a description, limits and the default.
`Aether#registerMobSettings` registers them for the class:

```java
public static final MobSettings SETTINGS = MobSettings.builder()
        .group("Skulls on the ground")
        .number("boss.skulls.seconds", "Skulls kill after (seconds)", 4, 1, 20, 0.1, "How long players have to leave the skulls on the ground.")
        .build();

MobSettingsRegistry.register(GildedBoss.class, GildedSettings.SETTINGS);
```

There are `number`, `whole`, `toggle` and `choice`, and any path in the file of the
mob works. The class reads them with `SETTINGS.ticks(mob, path)` and the like. Hermes
shows the registered fields on the Special page of every mob with that class and
checks them before publishing. It needs no change for a new field.

What an attack takes from a player is set below `boss.damagePercent`, for every attack by its name. It is a share of the full
health of whoever is hit, before armor. `attack` of `MobSettings` adds the field,
and `hurt(player, "slam", push)` of `ActionBoss` takes that much. `nip` does the same
without a push and `enchant` with magic. The name also appears in the statistics on
the page Insights. A move with strikes looks for the
name of its animation, and `part(0.6)` makes one of several strikes weaker:

```java
.multiplier()
.attacks()
.attack("slam", "Slam", 90, 26, "A circle in front of him.") // usual value in percent, ticks until it lands
```

How hard it may hit depends on how long players can see it coming:

| After armor | Attack |
| --- | --- |
| 3 to 10 % | Ground that burns, twice a second |
| 12 to 20 % | Something on the side, helpers |
| 35 to 50 % | Ordinary attack, announced for less than 1.2 seconds |
| 55 to 90 % | Announced for 1.2 seconds or longer |
| more than 100 % | Only what everybody can see coming and has an answer to |

Armor lets through about 75 % at level 15 and 60 % at level 20.

For quick changes, two values multiply everything that a boss and its creatures take
from players: `boss.damageMultiplierPercent` in its file (`multiplier` of `MobSettings`,
0 to 500) counts everywhere, and `damage` of the guardian counts in that dungeon. Both
are in Hermes. They are usually 100 %: if one of them stays somewhere else, change the
attacks instead.

A boss that calls other creatures gives them their health, damage and size with
`helper`. The group names the mobs, so that Hermes can link to them:

```java
.group("Spiderlings", "Broodmother_Spiderling")
.helper("boss.brood.hatchling", "a spiderling", "the Broodmother", 0.6, 16)
```

That adds `boss.brood.hatchlingHealthPercent`, `...DamagePercent` and `...SizePercent`.
The damage is a share of the health of a player as well, before armor.
The boss places the creature with `helper(...)` of `ActionBoss`. What the file of the
creature says about its health and damage does not count then.

`ActionBoss` fires a `BossMomentEvent` when a fight begins and ends, for every phase,
when the boss kneels, when a scene of `playStoppableScene` is over and when something
placed with `helper(...)` is gone. Argus records them, a new boss has nothing to do for it.

A dungeon can change all of these settings for its own fights. Below `settings`, the
mob in its `creatures` has the same paths as in the file here:

```yaml
guardian:
  - id: Broodmother
    health: 8.5
    settings:
      boss:
        brood: {hatchlingHealthPercent: 0.3, hatchlingSizePercent: 150}
```

The Gilded (`class: de.erethon.aether.creature.boss.GildedBoss`) reads these.
The values here are the defaults:

```yaml
boss:
  skulls:
    seconds: 4                  # 1 to 20, until the skulls on the ground kill
  consecration:
    healthPercent: 3.5          # 0.1 to 20, share of his own health that stops it
    controlPercent: 300         # 10 to 1000, control skills that stop it compared with other bosses
  crystals:
    healthPercent: 5            # 0.01 to 20, share of his own health
    sizePercent: 100            # 25 to 300, compared to the files of the crystals
  damagePercent:
    wide: 80           # Wide swing, visible for 1.45 seconds
    cleave: 130        # Cleaver, visible for 2 seconds
    backhand: 60       # Backhand, visible for 0.8 seconds
    stomp: 80          # Stomp, visible for 1.4 seconds
    thrust: 90         # Thrust, visible for 1.2 seconds
    turn: 60           # Dash out of a corner, visible for 0.9 seconds
    four: 130          # Last of four blows, visible for 5.5 seconds
    ring: 70           # Ring of gold, visible for 1.25 seconds
    crack: 80          # Cracks of gold, visible for 1 seconds
    trail: 10          # Burning gold, twice a second
    judgement: 200     # Judgement, visible for 4 seconds
    consecration: 120  # Consecration, visible for 8 seconds
    tide: 70           # Golden tide, visible for 2 seconds
    spear: 60          # Spear, visible for 1.2 seconds
    seal: 70           # Seal on somebody else, visible for 5 seconds
    sealOwn: 30        # Seal on its carrier, visible for 5 seconds
    shard: 50          # Shattered crystal, visible for 1.5 seconds
    shock: 50          # Shock, visible for 1.5 seconds
    cross: 90          # Cross, visible for 2 seconds
    scales: 90         # Scales, visible for 3 seconds
    sunset: 145        # Sunset, visible for 3 seconds
    fall: 80           # His fall, visible for 1.5 seconds
    grip: 120          # Grip, visible for 4 seconds
    hammer: 90         # Hammer, visible for 2.3 seconds
    fist: 90           # Fist, visible for 1.6 seconds
    sweep: 70          # Sweeping hand, visible for 2.1 seconds
    clap: 120          # Clap, visible for 2 seconds
    handWave: 70       # Wave after the clap, visible for 1 seconds
    slam: 80           # Both hands, visible for 1.4 seconds
    grab: 20           # Grab, visible for 2 seconds
```

The judgement is the only attack that ignores armor and dodges. Whoever does not
stand behind a pillar is dead.

The Broodmother (`class: de.erethon.aether.creature.boss.BroodmotherBoss`) also
reads these. The values here are the defaults:

```yaml
boss:
  jump:
    everySeconds: 20            # 5 to 300, on average, a jump on a random player besides those that depend on her health
  brood:
    clutchSeconds: 7            # 2 to 300, also 8.75, a new egg every so often, two from half health on
    ripenSeconds: 14            # 3 to 120, until an egg hatches
    eggHealthPercent: 1         # 0.01 to 20, share of her own health
    eggSizePercent: 100         # 25 to 300, compared to its own file
    hatchlingHealthPercent: 0.6 # the same for a spiderling
    hatchlingDamagePercent: 16  # 0 to 500, share of the health of a player that a bite takes
    hatchlingSizePercent: 100
    hatchlings: 3               # 1 to 6, spiderlings in an egg
    atMost: 9                   # 1 to 20, further eggs wait
  poison:
    seconds: 6                  # 1 to 30, how long a stack lasts
  web:
    seconds: 5                  # 1 to 20, how long a web stays in the face
    opacity: normal             # light, normal or dense
  damagePercent:
    bite: 55           # Bite, visible for 1.3 seconds
    snap: 48           # Snap, visible for 0.9 seconds
    sting: 90          # Sting, visible for 2 seconds
    stomp: 50          # Stomp, visible for 1.2 seconds
    web: 40            # Web, visible for 1.4 seconds
    slam: 115          # Jump on a player, visible for 2.3 seconds
    rock: 50           # Falling rock, visible for 1.5 seconds
    wave: 50           # Wave of her whirl, visible for 2.5 seconds
```

She needs the mobs `Broodmother_Egg` and `Broodmother_Spiderling`, the models
`broodmother_spent`, `brood_egg` and `spiderling` and the effects `Venom` and
`Slow`. Her nest is round with a radius of 21 blocks and walls of 19 blocks to
climb at 90, 210 and 330 degrees (0 is +x, 90 is +z) from where she spawns.
`/aether debug boss <part>` starts `jump`, `slam`, `slam2`, `slam3`, `whirl`, `whirl2`,
`eggs`, `hatch`, `rocks`, `stagger` or one of her moves.

Strix (`class: de.erethon.aether.creature.boss.StrixBoss`) also reads these. The
values here are the defaults:

```yaml
boss:
  trials:
    roundDamagePercent: 5       # 0 to 11, share of her health that a solved round costs
    roundsToPass: 2             # 1 to 3, solved rounds that pass a trial
    failDamagePercent: 70       # 0 to 500, share of the health of every player that a lost round costs
  dictation:
    neededTimePercent: 60       # 20 to 95, share of the time that a group needs in the library if it makes no mistake and never hesitates
    splashDamagePercent: 60     # 0 to 500, share of the health of whoever stands at a wrong desk
    dropDamagePercent: 50       # 0 to 500, share of the health of whoever a drop of ink hits from the second round on
  scales:
    neededTimePercent: 60       # 20 to 95, the same for carrying the weights in the court
    manyWeightsSeconds: 2       # 0 to 10, more time for a round with 11 weights or more, and half of it with more than 8
  games:
    seconds: 130                # 10 to 300, time for all duels in the arena
    damagePercent: 15           # 0 to 33, share of her health that all won duels cost together
    healthPerPlayerPercent: 80  # 0 to 300, what each further player adds to her health in the dungeon
  gaze:
    everySeconds: 25            # 8 to 120, while she fights herself
    warningSeconds: 0.6         # 0.3 to 1.6, from the tone to the moment that counts
    angle: 55                   # 10 to 120, whoever looks closer at her head than that is caught
    porcelainSeconds: 3         # 0.5 to 5, how long they cannot move
    porcelainDamagePercent: 50  # 0 to 300, how much more damage they take meanwhile
    damagePercent: 50           # 0 to 500, what her three feathers take together from whoever is caught. The line above multiplies it
  guardians:                    # shares of the health of Strix
    damagePercent: 100          # 0 to 500, multiplies all damage of the Bailiff and the Figurine
    gladiatorDamagePercent: 100 # 0 to 500, the same for the gladiators
    bailiffHealthPercent: 24    # 0.1 to 200
    figurineHealthPercent: 18   # 0.1 to 200
    gladiatorHealthPercent: 8   # 0.1 to 200, against four players, and more in a small group
    bailiffSizePercent: 100     # 25 to 300, compared to their own files
    figurineSizePercent: 100
    gladiatorSizePercent: 100
  penalties:                    # what a lost trial costs in the next part of the fight
    ink: true                   # library: ink on the screen
    chains: true                # court: only one dodge
    gladiators: true            # arena: whoever still stands fights on her side
  finale:
    damagePercent: 100          # 0 to 500, multiplies all that she does herself in the finale
    rainEverySeconds: 35        # 12 to 300, 20 feathers fall where somebody has just stood
    beamEverySeconds: 40        # 12 to 300, a ray from her eyes turns once around her
    nightEverySeconds: 45       # 15 to 300, only if the trial of the library was lost
    nightSeconds: 15            # 2 to 60
    verdictEverySeconds: 30     # 10 to 300, only if the trial of the court was lost
  damagePercent:
    sweep: 85          # Sweep, visible for 1.7 seconds
    peck: 65           # Peck, visible for 0.9 seconds
    peck2: 65          # Second peck, visible for 0.7 seconds
    pounce: 95         # Pounce, visible for 1.4 seconds
    lookback: 65       # Look back, visible for 0.8 seconds
    whirl: 85          # Whirl, visible for 1.2 seconds
    landing: 45        # Landing, visible for 0.8 seconds
    fan: 65            # Fan of feathers, visible for 1.4 seconds
    rain: 50           # Feather of the rain, visible for 1.3 seconds
    beam: 75           # Beam from her eyes, visible for 1 seconds
    dive: 110          # Dive, visible for 1.6 seconds
    ring: 80           # Rings of the verdict, visible for 1.3 seconds
```

Her figures have `boss.damagePercent` in their own files, with `fist`, `charge`,
`backhand` and `burst` for the Bailiff, `fan`, `spin` and `burst` for the Figurine,
`bash`, `thrust`, `slash`, `rush` and `guard` for the Murmillo and `thrust`, `net`,
`sweep`, `hurl` and `whirl` for the Retiarius.

She needs the mobs `Strix_Bailiff`, `Strix_Figurine`, `Strix_Murmillo` and
`Strix_Retiarius` with their models and the effect `Stun`. Without a figure its
fight is over at once. She also needs her three halls: she spawns in the middle of
the lowest one, the others are 20 and 40 blocks above it, and `StrixHalls` has all
further measures. North is where she sits. She opens and closes the door in the
south and brings everybody from hall to hall. If a group falls, the next Strix at
the same place within a minute goes on where they were.

The time for a round in the library and in the court is not fixed. It follows from
the ways to the desks and to the weights, from the riddle and from how many players
there are. `neededTimePercent` says how much of it a perfect group needs, so 60
leaves 40 % for everything else. The court also needs the models
`strix_weight_1` to `strix_weight_4` and `strix_weight_veiled`.

`/aether debug boss <part>` starts the trials `library`, `court` and `arena`, the
fights `bailiff` and `pair` against her figures, or `finale`, `finale_won` and
`finale_lost`, as if all trials had been passed or lost. `solve` and `fail` decide
the running round, and `skip` ends the current part. `gaze`, `blink`, `dive`,
`stagger` and her moves work wherever they make sense.

The bosses below the cathedral of Rotterswall, Zamuel
(`class: de.erethon.aether.creature.boss.ZamuelBoss`) and Algatus
(`class: de.erethon.aether.creature.boss.AlgatusBoss`), also read these. Zamuel
reads `dome`, Algatus the rest. The values here are the defaults:

```yaml
boss:
  dome:
    seconds: 8                  # 1 to 60
    reflectMostPercent: 25      # 1 to 100, most health of a player a thrown back projectile takes
  knights:
    count: 8                    # 1 to 12
    healthPercent: 1.2          # 0.01 to 20, share of the health of Algatus
    damagePercent: 16           # 0 to 500, share of the health of a player that a blow takes
    sizePercent: 100            # 25 to 300, compared to its own file
  chains:
    seconds: 10                 # 1 to 60
    sharePercent: 50            # 0 to 100, damage to one player that the other chained ones take
  bond:
    seconds: 12                 # 1 to 60
    sharePercent: 100           # 0 to 100, damage to Skarul that the bound player takes
    mostPerSecondPercent: 15    # 1 to 100, share of their health
  # Zamuel
  damagePercent:
    slash: 70          # Slash, visible for 0.9 seconds
    quake: 50          # Quake, visible for 1.5 seconds
    charge: 50         # Charge, visible for 0.8 seconds
  # Algatus
  damagePercent:
    bolt: 27           # Bolt, visible for 0.5 seconds
    discharge: 5       # Discharge, twice a second, visible for 1 seconds
    wave: 110          # End of the discharge, visible for 9.2 seconds
    scream: 50         # Scream of Skarul, visible for 1.2 seconds
    floor: 110         # Burning floor of Skarul, visible for 5 seconds
    embers: 10         # Embers, twice a second
    rain: 60           # Rain of Skarul, visible for 1.3 seconds
```

Algatus needs the mob `Crypt_Knight` and the models `skarul` and
`crypt_knight`. Zamuel stays within 10.5 blocks of where he spawns, on a
platform with a radius of 12. Around Algatus the knights rise on a ring of 14
blocks, and six grave slabs one block high save from the burning floor of
Skarul. `/aether debug boss <part>` starts one of their moves, and `skarul`
changes Algatus at once.

The Twice Born (`class: de.erethon.aether.creature.boss.TwinsBoss`) also reads these.
The values here are the defaults:

```yaml
boss:
  damagePercent:
    slash: 75          # Oren: slash, visible for 1.6 seconds
    backhand: 60       # Oren: backhand, visible for 0.65 seconds
    slam: 120          # Oren: slam, visible for 1.85 seconds
    thrust: 85         # Oren: thrust, visible for 1.25 seconds
    wheel: 50          # Oren: wheel, visible for 1.35 seconds
    flurry: 75         # Iva: last blow of the flurry, visible for 2.1 seconds
    snip: 105          # Iva: snip, visible for 1.5 seconds
    dash: 60           # Iva: dash, visible for 1.05 seconds
    whirl: 40          # Iva: whirl, visible for 1 seconds
    needles: 60        # Iva: needles, visible for 1.1 seconds
    echo: 50           # Echo of a blow, visible for 1.7 seconds
    web: 35            # Thread of her web, visible for 3.2 seconds
    wave: 60           # Wave, visible for 1.3 seconds
```

The Waldschrat (`class: de.erethon.aether.creature.boss.LeshyBoss`) also reads
these. The values here are the defaults:

```yaml
boss:
  totems:
    count: 3                    # they grow around him when the fight begins
    healthPercent: 2            # share of his own health
    regenPercentPerSecond: 0.15 # what every totem that is awake heals him
    radius: 14                  # in blocks from where he rose
  snare:
    seconds: 1.5                # how long roots hold a player
  crows:
    seconds: 5                  # how long crows stay around a player
  blink:
    seconds: 14                 # between two moves to another tree
  wolves:
    count: 3                    # they come when no totem can be woken
  damagePercent:
    claw: 60           # Claw, visible for 0.9 seconds
    slam: 90           # Slam, visible for 1.3 seconds
    ambush: 60         # Ambush, visible for 0.7 seconds
    frenzy: 70         # Last blow of his frenzy, visible for 2.8 seconds
    roots: 20          # Roots, visible for 1.1 seconds
    thorns: 65         # Thorns, visible for 1 seconds
    rot: 6             # Rotten vines, twice a second
```

A dodge frees from the roots and shakes off the crows. A totem without health
falls asleep and he can wake it again. He needs the mobs `Waldschrat_Totem` and
`Waldschrat_Wolf` in his own team and the models `waldschrat` and
`waldschrat_totem`. Players further than 30 blocks from where he rose cannot hurt
him or his totems, and he stays within 22 blocks of it. Only the lower part of
his body needs room, so he can live in a dense forest. `mob-spawns.yml` lets him
appear like other wild monsters. A boss always forms a camp of its own there.



