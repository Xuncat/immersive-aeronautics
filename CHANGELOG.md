# Immersive Aeronautics 0.3.0

## Upgrading

- Back up the entire world and configuration before upgrading. Keep germplasm crates with their world's saved data. Remove the previous mod JAR on both the server and clients.
- If the Breeding Vat has its connections on the second layer, move the water pipe and power connection down one block. Facing the front, count from the left along the bottom of the rear wall. Water goes in column two and power in column four.
- When coming from 0.2, check the Excavator settings and oxygen supply for lunar engines. The 0.3.0-beta.1 changes below are included in 0.3.0.

## Machinery and documentation

- The airlock slides sideways in 16 ticks. Its collision follows the moving panel. An open airlock maintains pressure, but a dismantled one vents the room.
- The Mixer-Settler circulates one bucket in a dedicated chamber and draws extractant one stage at a time. Fresh feed from another deposit can queue independently. Hover over the impeller to inspect the circulating batch.
- Enclosed both reactor conveyors, integrated workshop ports into their housings and updated the connected battery casing, electrical contacts and electrolyte flanges.
- Redrew the NdFeB ingot, magnet, motor, germplasm indexer and chemical-resistant seal. Adjusted the outlines of both PTFE filters.
- Rewrote the Chinese and English Engineer's Manual entries. JEI now shows separation, breeding and filter repair.

## Agriculture and lunar industry

- Sample sugar cane, industrial hemp, oak saplings and glow berries in the Gene Analyzer. Cross recorded parents in the Breeding Vat. Earth preserves inherited alleles. The Moon adds mutation rolls, including nine special traits. Field propagation retains the line. Garden cloches keep the parent and deliver ordinary produce plus any special yield.
- Store recorded offspring in a Germplasm Crate fitted to an output cup or connected to the vat. Each genotype holds up to 64 samples across generations. Filter the archive by allele or trait and recover individual samples. Move crates within the same save and back up the entire world.
- Added a two-tab progression guide with 55 advancements, personal breeding discoveries with offline credit, machine loops, airlock and flight sounds, and oxygen warnings with subtitles.
- Added an optional development test world with equipped stations on Earth and the Moon. No test structures or starter supplies are added to normal worlds.
- Upgrade the Immersive Petroleum portable generator with a high-performance motor. The new single-block generator supplies 512 FE/t, accepts diesel fuels, plant oil and alcohols, and retains fuel and charge when moved. Both portable generators require sealed, oxygenated rooms on the Moon.
- Extract borax from Hardened Clay Pan deposits. Use iron, borax and a 100 g rare earth metal lot (at least 90% Pr and Nd combined) to make NdFeB alloy. Press it into permanent magnets for high-performance motors.
- The Moon now has 14 game days of sunlight followed by 14 of darkness. Earth weather, sleep and day-time commands do not alter the lunar cycle.
- Immersive Technology solar collectors track lunar sunlight and generate 1.5 times their configured output on the Moon, up to 192 FE/t by default. Reflectors stay linked overnight while solar towers and melters lose heat.

# Immersive Aeronautics 0.3.0-beta.1

- Build a solid cuboid of lead-acid cells and use the Engineer's Hammer to assemble it and configure individual faces. Cells share energy and electrolyte. Each holds up to 2,000 mB and stores up to 2,000,000 FE. The new production chain uses pressed lead grids, separators and a PTFE-lined reactor.
- Lunar bases now support sealed fluid pipes, conveyors and wire feedthroughs. On the Moon, IE diesel generators require a sealed, oxygenated room.
- Excavators can tap lunar water ice veins in the maria. Successful rolls yield 10% water ice and 90% regolith. Default size weights are 70%, 20%, 8% and 2% from small to giant.
- PTFE reactor filters retain precipitate and residue, can break during processing and support automatic replacement.
- Added a 9×3×4 mixer-settler with a draggable separation spectrum, selectable purity target, stage cap and cascade mode. KREEP assays follow the material through crushing, leaching, separation, precipitation and arc reduction. Both phases can be reprocessed.

- Lunar maria and highlands now host KREEP veins. Core samples and excavated rock show the same persistent rare earth grade, shares of up to 15 elements, and shared uses defined by data pack tags. Successful rolls yield 90% rare earth-rich rock and 10% apatite.

- Excavator veins now have four persistent sizes and refill every seven game days across dimensions. Wheels unload before stopping on depletion and resume when replenished. Carried core samples show reserves and a countdown. Server settings can restore IE behavior. Existing depletion counts are retained without rescaling.
- The Excavator now yields Apatite on 10% of successful Ancient Seabed rolls and 5% of successful Dolomite rolls. Only calcite yields decrease. The Crusher turns one Apatite into one Apatite Dust.
- Mining uranium ore for raw uranium now gives a 20% chance of one Raw Vanadium per block. Crush it into one Vanadium Dust. Crushing uranium ore directly gives a separate 20% chance of one Vanadium Dust while retaining the original uranium and lead yields.
- Lunar travel now maps eight horizontal blocks on Earth to one on the Moon. An empty seat no longer prevents dismantling. Rebuilding at the same pad restores the exact return address. Ships without one search for a safe landing near the scaled coordinates.
- Removed Immersive Petroleum reservoir scans from lunar mare and highland biomes to avoid a cross-dimension chunk loading stall during departure.
- Detached machine ports reject transfers. Reactor inlets reserve one tank per fluid, and the panel can lock a recipe before the first ingredient arrives.
- Hydrofluoric acid uses one glowstone dust per batch. Updated the manuals, tank limits and cockpit instructions.
- The mod JAR includes the MIT license.

# Immersive Aeronautics 0.2.1beta

- Industrial machines can be broken by hand, including in Creative mode. In Survival, use a suitable pickaxe to recover the block you break. Sneak to leave the rest of the structure in place.
- Use the Engineer's Screwdriver on an industrial redstone control to invert its signal. The Engineer's Hammer still forms machines and switches reactor fluid outlets, tank ends and ventilation fans.
- Revised the English and Chinese Engineer's Manual, with separate entries for space suits and lunar habitats.

# Immersive Aeronautics 0.2.0-beta.1

- JEI lists filled coated buckets by fluid, temperature and amount, and separates oxygen bottles by fill level.
- Industrial panels follow the revised machine layouts and show process progress and blocked outputs.
- Configure insulated tank ends with the Engineer's Hammer. Red vents discard only compatible pipe deliveries beyond 12,000 mB. Redstone pauses venting and automatic output. See Insulated Tank Overflow in the Engineer's Manual.
- Upgrading from before alpha.9? Back up the world and dismantle retired industrial layouts before upgrading. Rebuild using the current projections.

# Immersive Aeronautics 0.2.0-alpha.9

- The six revised industrial layouts are now the only build options. The Engineer's Manual and projector use the same templates. Both reactors sort incoming fluids through one shared inlet.
- Back up your world. Empty and dismantle original and early prototype machines before upgrading, then select fresh projections and rebuild. No migration is provided for retired layouts.

# Immersive Aeronautics 0.2.0-alpha.8

- Rebuild the compressor heads, plate-fin exchanger, spinner, loom and both reactor vessels. Existing builds, port positions and recipes stay compatible. Selection and collision now follow the fixed assemblies and roller profiles, including the controller cell and open conveyor throats.

- Industrial machines keep ingredients in their visible slots and tanks until completion. A redstone stop, loss of power or cooling, or a blocked outlet pauses work. Withdrawing required inputs resets progress. The reclaim button and cold-loss setting have been removed. Finish any active batches in the previous build before upgrading.
- All industrial screens show the player inventory. Textile machines show the recipe selector only for ambiguous inputs or existing locks.
- Match compressor collision and selection to its body. Animate the original pixel-art cooling fans during processing. Use metal finishes on decorative braces and collars while keeping port colors.
- Update the seal mold, render the airlock item with its block textures, and carry the tank side bands across the gauge face.
- Scale player fall distance for damage by the active lunar gravity multiplier.

# Immersive Aeronautics 0.2.0-alpha.7

- Reform Immersive Petroleum naphtha with an activated chromium catalyst. Route mixed aromatics to a PTFE reactor and use the hydrogen byproduct to make ammonia.
- Feed mixed aromatics, ammonia and sulfuric acid into the PTFE reactor. Wet-spin the resulting dope into aramid fiber bundles and weave them into aramid fabric. The spinner and loom show gold strands and cloth while processing aramid.
- Use either aramid or aerospace fabric for the reinforcing layer of a suit liner. One aramid fabric also replaces three leather in an alternate recipe for eight IE conveyor belts. Existing cracking, polyethylene and leather routes remain available.
- Both new liquids support world placement. Use a reinforced coated bucket to transport spinning dope.

# Immersive Aeronautics 0.2.0-alpha.6

- Weave six industrial hemp fibers into one IE Tough Fabric or two steel wires into one woven steel mesh. Use mesh to make two sealed vents or three steel safety ladders per craft.
- Use the IE mold blueprint to make a reusable seal mold. Press one PE or PTFE plate into three gaskets or chemical-resistant seals. The original crafting recipes remain available.
- Hammer an aerospace alloy ingot into a plate at a crafting table or use the same pattern in the IE assembler.
- The industrial loom now draws the feed paths and progress arrow as one continuous channel. Textile machines show only real inventory items. Click the padlock above the output to select a recipe and hover for details.

# Immersive Aeronautics 0.2.0-alpha.5

- Choose Auto or lock a spinning machine or industrial loom to a recipe ID. Shared inputs wait for a decision. Stop with redstone to reclaim an unfinished batch before switching.
- Textile input slots accept item or fluid tags in data packs. The loom allocates a complete batch across stacks. Recipe changes preserve reserved materials. Missing locked recipes pause production.
- The machine panel and JEI present the loaded ingredients, quantities and processing costs. The two standard textile recipes are unchanged. Extra integration recipes live only in the test pack.

# Immersive Aeronautics 0.2.0-alpha.4

- Install a complete 2×2×1 wall fan with one item. Face the opening from inside and place it at the lower left. The recipe is unchanged. Breaking any quarter removes the unit and opens the wall.
- The four quarters share one 1000 mB oxygen buffer and one power store. Connect oxygen at the rear and power around the perimeter. Use at least one pipe to clear the legs of an IE sheetmetal tank. Insulated tanks can connect directly.
- Watch the four-blade rotor accelerate during supply, reverse during recovery and coast to rest when flow stops. Use the Engineer’s Hammer on any quarter to switch modes. Replace test builds of the old single-block fan before use.

# Immersive Aeronautics 0.2.0-alpha.3

- Fit a Compact Airlock Door in a 1×2 opening. Right-click the panel or frame to toggle it. A redstone signal holds it open.
- A single door simulates a full airlock. Opening it keeps the habitat sealed. Breaking it vents the room. The doorway itself holds no breathable oxygen.
- Assemble the door from an aviation frame, reinforced aviation glass, two gaskets and an IE steel mechanical component. See the bilingual Engineer's Manual and JEI for details.

# Immersive Aeronautics 0.2.0-alpha.2

- Craft seven new parts for suits, ventilation fans, insulated tanks and both aviation engineering blocks. All four suit pieces together use four aerospace fabrics. Other material costs and batch yields stay the same.
- Fit a plain empty cylinder into the chestplate. Fill it with up to 1000 mB of ambient oxygen from an insulated tank. Use the held chestplate or sneak-use the tank while equipped with both hands empty.
- Draw from the worn chestplate first, then inventory and offhand cylinders. A twin-cylinder pack shows the built-in supply status. The HUD displays separate reserves and warns at 150 mB combined.
- Update the English and Chinese manual, JEI guidance and automated crafting checks.

# Immersive Aeronautics 0.2.0-alpha.1

- Spin molten polyethylene and weave yarn with aerospace alloy wire and glass fibre. Use the IE metal press with a wire mold for alloy wire.
- Prepare four catalyst precursors in a reactor and activate them in the alloy kiln for ammonia, methanol, oxidation and hydrogenation.
- Update five industrial machine interfaces and their JEI categories. Add sealed lunar habitats with oxygen diffusion, leakage and reversible ventilation fans.
- Disable water source regeneration on the Moon by default. Lunar compressors need an external gas supply.
- Add a four-piece space suit, refillable oxygen cylinders, a reserve gauge and a low-oxygen warning. Carry spare cylinders for automatic changeover.
- Find shallow water ice deposits in newly generated lunar lowlands. Use a pickaxe, then recover water with an empty bucket or an Immersive Engineering squeezer.
- Add suit and water instructions to the English and Chinese spacecraft manual.
- Connect habitat blowers directly to insulated tanks or fluid pipes. Supply mode draws ambient oxygen on demand, and recovery mode returns it through the same line. Reduce the normal buffer to 1000 mB while keeping legacy overfilled buffers drainable.

# Immersive Aeronautics 0.1.3

- Stabilize paired side-module launch checks, unified main-ship fueling and synchronized separation recovery.
- Verify the updated controls and Moon round trip in game.

# Immersive Aeronautics 0.1.2

- Update the main rocket with a 32-layer nose cone and a metal cargo bay.
- Update the English and Chinese manuals and retain support for legacy structure identifiers.

# Immersive Aeronautics 0.1.1

- Keep ascent and coast in a freely lookable cabin, with brief exterior views for launch, Earth entry and final landing.
- Generate the sky transition, reentry heat glow, vibration and attitude correction at runtime using the same spacecraft geometry.
- Keep the cabin and moving stars visible while dimensions load, then wait for the destination before descending.
- Give Moon landings a separate smooth braking curve without atmospheric heating.
- Restore the player's original camera setting after landing; Esc returns to the cabin without advancing the flight clock.
- Restore first-person hands and held items in cabin views throughout the flight.
- Charge 24,000 mB of each main propellant separately for the Moon-bound flight and the return flight. The return console checks the remaining reserves and shows any shortages before departure.
- Update the Engineer's Manual and cockpit labels to reflect the new fuel costs. The common configuration now uses `travel.moonLegBucketUnits`.

# Immersive Aeronautics 0.1.0-beta.1

First public beta for Minecraft 1.21.1 and NeoForge 21.1.268.

## Highlights

- Build an industrial production line for aerospace alloys, polyethylene, PTFE, cryogenic air and rocket propellants.
- Form the main spacecraft and optional side modules with Immersive Engineering-style multiblocks.
- Launch a short trial flight or travel to the Moon, leave the cabin, and return to the launch site.
- Use the Engineer's Manual, projection templates and JEI integration to find structures and recipes.
- Recover multiblock inventories, catalysts and reserved solid ingredients when dismantling in Survival mode.
- Continue a single-player journey after a normal server restart, including a journey in progress and a landed Moon trip.

## Required dependencies

- Minecraft Java 1.21.1
- NeoForge 21.1.268
- Immersive Engineering 12.4.2-194
- Immersive Petroleum 4.5.0-39
- Immersive Technology 3.0.0-b1520-alpha
- Immersive Convergence 2.0.0-b124-release

JEI 19.76.1.484 and Mezz Config 0.7.1 are optional. They were used for the recipe and fluid display checks.

## Verification

- Static resource and documentation checks pass.
- The latest recorded GameTest gate passed 139 required tests.
- Single-player Moon travel, return travel, normal restart recovery and the cinematic skip key were tested.

## Known beta limits

- Multiplayer long-running travel has not been fully tested.
- Forced termination and power-loss recovery have not been fully tested.
- Moon resources, life support and base construction are outside this beta's scope.

## Installation

Install the beta JAR together with all required dependencies on both client and server. Create a backup before testing a new world or upgrading an existing world.
