# Fluxite

**Power your abilities, automate your base, and build a Dyson Sphere.**

Fluxite is a NeoForge tech mod for Minecraft 1.21.1 built around FE power, a portable ability core, upgradeable machines, and a Dyson Sphere that visibly grows around the Sun.

## Dependencies

- **Minecraft** 1.21.1
- **NeoForge** 21.1+
- **GeckoLib** 4.8.4+ (required)
- **Optional:** JEI (recipes), Jade (energy and block info), Curios (Core slot), ComputerCraft (Lua control for batteries, capacitors, fluxmeters, lamps, railguns, receivers and Dyson Terminals), plus Draconic Evolution and FTB Chunks integrations when installed.

## Main Features

### Fluxite Core & Abilities

| | |
|:---:|---|
| <img src="readme/images/fluxite_core.png" width="112" alt="Fluxite Core"> | **Fluxite Core** — stores RF and opens its menu with Shift+use, where you install upgrade chips and ability modules. Carry it in your inventory, offhand or a Curios slot; if it has enough FE, it cancels lethal damage like a powered Totem of Undying (2-minute cooldown, shortened by a Resistor Node). |
| <img src="readme/images/fluxite_drone.png" width="112" alt="Fluxite Drone"> | **Fluxite Drone** — sends out two drones that flank you for 5 seconds and fire beams at your target. Hold the ability key to launch heavy drones with much larger beams and 4× damage (1-minute cooldown). |
| <img src="readme/images/fluxite_warp.png" width="112" alt="Fluxite Warp"> | **Fluxite Warp** — Shift+use to bookmark a location, then use again to warp back for 100 RF per block. Power Chips extend the range, and 16 slotted power modules unlock cross-dimensional travel. |
| <img src="readme/images/fluxite_blink_strike.png" width="112" alt="Fluxite Blink Strike"> | **Fluxite Blink Strike** — press once to mark a target, then press again to blink behind it with a knockback punch. Power Chips add extra teleports; a strong enough Resistor Node stops the mark. |
| <img src="readme/images/dyson_laser_module.png" width="112" alt="Dyson Laser Control Module"> | **Dyson Laser Control Module** — press the ability key twice to paint a target for an orbital laser strike from the Dyson Sphere. Power Chips widen the beam, extend the burn and raise the laser-pixel cost. |
| <img src="readme/images/advanced_dyson_laser_module.png" width="112" alt="Advanced Dyson Laser Control Module"> | **Advanced Dyson Laser Control Module** — the same orbital strike, plus a sky portal that lets you fire underground, at night or in other dimensions when the Sun is out of view. |
| <img src="readme/images/upgrade_chips.gif" width="200" alt="Upgrade Chips cycling through tiers I, II and III"> | **Upgrade Chips** — **Power** boosts ability damage and output, **Efficiency** cuts RF costs, **Speed** speeds up abilities and machines, **RF Storage** raises capacity in the Core, batteries and assemblers, and **Resistor Nodes** reduce incoming damage. Tiers I–III stack. |

### Power & Machines

| | |
|:---:|---|
| <img src="readme/images/power_generation.png" width="224" alt="Fluxite Generator and Solar Panel"> | **Fluxite Generator & Solar Panel** — the Generator burns fuel to produce FE, while the Solar Panel generates FE from sunlight. Speed Chips speed up the Generator and Power Chips raise the Solar Panel's output. |
| <img src="readme/images/fluxite_battery.png" width="112" alt="Fluxite Battery"> | **Fluxite Battery** — stores RF for your network. Upgrades multiply its capacity, and each face can be configured for input or output. |
| <img src="readme/images/cables_fluxmeter.png" width="224" alt="Fluxite Cable and Fluxmeter"> | **Fluxite Cable & Fluxmeter** — Cables move RF between connected machines, and the Fluxmeter reports the RF flowing through it with an adjustable cap and custom label. |
| <img src="readme/images/assemblers.png" width="224" alt="Fluxite Assembler and Ore Assembler"> | **Fluxite Assembler & Ore Assembler** — the Assembler crafts Fluxite components using RF and accepts storage, speed and efficiency chips; the Ore Assembler recreates ores from RF, with yields depending on the ore. |
| <img src="readme/images/fluxite_furnace.png" width="112" alt="Fluxite Furnace"> | **Fluxite Furnace** — a powered smelter that cooks four stacks at once, with upgrades and per-face item configuration. |
| <img src="readme/images/fluxite_container.png" width="112" alt="Fluxite Container"> | **Fluxite Container** — 128 slots of storage with 8× stack sizes and animated doors. |
| <img src="readme/images/residue.png" width="224" alt="Residue Extractor and Crystallized Residue"> | **Residue Extractor & Crystallized Residue** — orbital lasers can pack destroyed blocks into Crystallized Residue; the Extractor unpacks it into a 27-slot buffer with per-face input and output control. |
| <img src="readme/images/fluxite_heater.png" width="112" alt="Fluxite Heater"> | **Fluxite Heater** — uses RF to melt snow around it. |
| <img src="readme/images/solar_receiver.png" width="224" alt="Solar Receiver and Collector Extender"> | **Solar Receiver & Collector Extender** — the Receiver forms a collector multiblock core that harvests solar and Dyson energy; each ring of Extenders doubles capacity, and charging beams can burn entities. |
| <img src="readme/images/capacitors.png" width="240" alt="Energy Capacitors"> | **Energy Capacitors** — Energy, Infused and Synaptic Capacitors are high-capacity RF buffers for the Dyson network. |
| <img src="readme/images/energy_transformer.png" width="112" alt="Energy Transformer"> | **Energy Transformer** — a receiver multiblock output component that adds 20M RF/t of base transfer. |
| <img src="readme/images/infusion_bridge.png" width="112" alt="Infusion Bridge"> | **Infusion Bridge** — links Fluxite power and automation to Draconic Evolution reactors. |

### The Dyson Sphere

| | |
|:---:|---|
| <img src="readme/images/dyson_sails_frames.png" width="224" alt="Solar Sail and Dyson Frame"> | **Solar Sails & Dyson Frames** — load them into a Solar Railgun to complete pixels of a real, visible Dyson Sphere around the Sun. Pixels need sails (20,000 by default) and then frames to finish; completed pixels generate FE and link storage across your Dyson network. |
| <img src="readme/images/solar_railgun.png" width="112" alt="Solar Railgun"> | **Solar Railgun** — launches Solar Sails and Dyson Frames toward the Sun. |
| <img src="readme/images/dyson_terminal.png" width="112" alt="Dyson Terminal"> | **Dyson Terminal** — plan your sphere on a 3D cube: choose pixels and colours, and assign separate sail, frame and laser targets. It is owner-private by default with a public-access toggle and a small holographic preview of the Sun. |

### World, Creatures & Light

| | |
|:---:|---|
| <img src="readme/images/fluxite_ore.gif" width="112" alt="Fluxite Ore switching between stone and deepslate"> | **Fluxite Ore & Deepslate Fluxite Ore** — spawn in larger veins in the Overworld; mine them for Fluxite Shards. |
| <img src="readme/images/fluxite_construct.png" width="160" alt="Fluxite Construct"> | **Fluxite Construct** — a hostile boss that can arrive as a meteor near active Dyson builders at midday or be spawned with its spawn egg. It has paired hand lasers, a charged heavy beam, dashes, jet jumps and jet ascent, and switches to a sideways laser sword slash at close range. It regenerates while damaged, ignores fall damage, poison, lava and drowning, and gets stronger with each drop per player. |
| <img src="readme/images/lamp.gif" width="128" alt="Fluxite Lamp changing colour"> | **Fluxite Lamps** — 16 dye colours that can be recoloured in place, placed side by side into connected light grids, and controlled per lamp or as a whole grid with ComputerCraft. |

## Quick Usage

1. **Mine Fluxite Ore** for Shards, press them into Fluxite Plates, then build a Fluxite Assembler to make Circuits, Logic Arrays and Neural Processors.
2. **Get power flowing:** place a Fluxite Generator (fuel) or Solar Panel (sunlight), connect machines with Fluxite Cables, and add a Fluxite Battery for storage.
3. **Craft a Fluxite Core** and Shift+use it to open its menu. Install RF Storage Upgrades, ability modules and chips, then carry the Core in your inventory, offhand or Curios slot. Bind the four ability keys in **Controls → Fluxite** (defaults: **H, J, K, L**).
4. **Build your factory:** Assemblers, Ore Assembler, Furnace, Container, Residue Extractor and Fluxite Lamps all accept chips or configure their faces from their screens.
5. **Start the Dyson Sphere:** build a Solar Receiver with Collector Extenders, place a Solar Railgun, load it with Solar Sails and Dyson Frames, and plan the sphere at a Dyson Terminal. Completed pixels generate power, and filled pixels unlock up to 2× output.
6. **Go late game:** use the Dyson Laser Control Modules for orbital strikes, upgrade Dyson storage with Capacitors and Transformers, and watch for the Fluxite Construct falling as a meteor when you spend time building your sphere.

---

**Sound credits:** Collector beam — [firestorm185 / Mikes-MultiMedia](https://freesound.org/people/firestorm185/sounds/423221/) · Orbital beam — [musical-roper1911](https://pixabay.com/sound-effects/musical-roper1911-heavy-beam-weapon-de-clicked-104519/) · Railgun shot — [film-special-effects](https://pixabay.com/sound-effects/film-special-effects-rail1a-73510/) · Boss battle music — ["Blood Ascendant" by DavidJBarrios](https://pixabay.com/music/metal-epic-boss-battle-instrumental-metal-quotblood-ascendantquot-515739/)
