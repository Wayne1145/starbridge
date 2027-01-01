# Verification log

## 2027-01-01 · Everything at the helms in random order, a moved helm, and the monsters of the Moon

`qa/station-voyage/run.py --storm` is new. Three players press everything at three helms on two stations in a fixed random order, with landings in between, and the server then stops on the way to Mars and carries on after a restart. Local dedicated server, GalaxySpace, no Valkyrien Skies.

- **Found by it:** without Valkyrien Skies, "near-ground flight" and a calibration away from the helm threw out of the packet handler, so the player got no answer. With the fix the same order of actions throws nothing.
- **Found by reading, then reproduced with a new check in `--faults`:** a helm that was mined and put down again came back with navigation tier 1 instead of 3 and 0 instead of 2,000,000 FE, and refused the rocket that had calibrated it. With the fix the same steps keep all three.
- **Found in the crew voyage, whose server kept falling behind:** hundreds of monster drops on the Moon. Advanced Rocketry hurts every creature without a suit in a vacuum, including Galacticraft's monsters that are marked as needing no air, and it takes over the air of Galacticraft's worlds by default. `--monsters` is new and runs the same scene for 1,200 ticks with nobody near the ground:

| Companion jar | Monsters that appeared | Died | Items on the ground |
|---|---|---|---|
| before | 258 | 188 | 144 |
| with the fix | 90 | 0 | 0 |

Results on a local dedicated server, each from a fresh world:

| Check | Companion jar | Result |
|---|---|---|
| `--storm`: 21 departures, 6 arrivals, then a stop on the way to Mars and a restart | before | Passed |
| `--faults`, with the moved helm | before | Passed |
| `--monsters` | with the fix | Passed; fails with the one before |
| `--crew`: two survival players to the Moon and Mars | with the fix | Passed, both at full health, no item left on the Moon |
| Solo voyage to the Moon, home and Mars, then a restart | with the fix | Passed |
| `--seats`: leaving and rejoining in every original vehicle | with the fix | Passed |
| 141 unit tests | | Passed |

The companion jar's only change is the air rule, so the first two were not repeated with it. After the restart on the way to Mars the energy may differ by up to 20 FE, because the ship flies on for a moment before the server stops. Not covered: real players, graphical clients, Valkyrien Skies, and the monsters of worlds other than the Moon.

## 2027-01-01 · Faults around the helm

`qa/station-voyage/run.py --faults` is new. It ran on the local dedicated server with GalaxySpace and without Valkyrien Skies, first with the mod as merged in `4ffe916`, where nine checks failed, and then with the fixes, where the same steps passed:

- The owner of a station could not take the helm back from an operator who had left the game during a voyage.
- A station wrecked on its way home from Mars turned around and then stood still for lack of energy.
- The fare counted from the port of departure although the station had been moved meanwhile: 60,000 instead of 160,000 FE.
- Distress cargo went into the fuel and result slots of a furnace.
- A full heavy Galacticraft oxygen tank gave 270 seconds but lost only a tenth of its content and was refused afterwards; a half-full tank was refused outright.
- Advanced Rocketry's advanced motor did not count as an engine. It counts as one now, although its thrust is five times that of the plain motor.
- The voyage of a broken helm never ended.
- The helm's store fell from 6,000,000 to 2,000,000 FE when the fuel tanks, 140 blocks away, were not loaded.

`--crew`, the single-pilot voyage and the check after a restart were repeated with the same build and passed, as did the 141 unit tests.

Not covered: the graphical client. Hosted runs were left out on purpose, so how the new message at the helm looks was not seen.

## 2027-01-01 · Two survival players, a reopened save, and leaving the game in a seat

**Graphical client.** Hosted run [`53096384117`](https://github.com/Wayne1145/starbridge/actions/runs/53096384117) (`e51f406`) passed the `creative-flight` journey; the build of the same commit is [`53096380431`](https://github.com/Wayne1145/starbridge/actions/runs/53096380431). After Mars the journey now does more:

- It looks down from the station at each of the 41 worlds on the star chart. Every picture was looked at, and every rocket display named the right world. ExtraPlanets' Ceres shows the raw key `planet.CeresEp`, because that mod's language file spells it `CeresEP`.
- It closes the single-player save while the station orbits Mars and opens it again. The station was still there with its landing site.
- It then switches to survival mode and rides the rocket to Mars and back in the suit from the install guide. The player was not hurt. Suit, station, rocket and fuel are provided by the test.

Run `53083859264` had shown six second ExtraPlanets worlds (Jupiter, Venus, Io, Europa, Titan and Pluto "2.0") as grey moons. They have their own colours now.

**Two survival players on a local dedicated server.** `qa/station-voyage/run.py --crew` flies one station with two vulnerable players, each with a rocket of their own, to the Moon and Mars. It passed with GalaxySpace loaded and without Valkyrien Skies. The suited players kept full health; an unsuited guest on the open deck fell from 20 to 0.5 in 15 seconds. It found and now covers:

- **Two rockets on one site.** The second rocket landed on the first, which then burnt all its fuel without leaving. It now lands on level ground at least 9 blocks away. On the station, every rocket without a docking pad of its own goes to the centre; with a pad chosen for each, they stood apart.
- **Leaving the game in a seat.** The vehicle came back empty, without hull, fuel or cargo, and in the air it stayed where it was. Retrofit saves original entities with the 1.7.10 method that writes nothing for one with a rider. `run.py --seats` repeats this in every Galacticraft, ExtraPlanets and GalaxySpace rocket, lander, entry pod and buggy.
- **The captain leaves during a voyage.** The voyage pauses and can be resumed at the helm.
- **A player left on the Moon** while the station went to Mars rode their rocket straight back to the station.

The single-pilot voyage and the restart check were repeated with the same code. Earlier local runs on this page had no GalaxySpace: the test server still had ExtraPlanets' default settings, with which Retrofit skips GalaxySpace. The repeat ran with the two settings from the install guide and passed.

The 10.7 second pause of run `53077615608` did not come back in four later runs; the longest pause was 1.5 seconds. Its cause is unknown.

Not covered: real players with mouse and keyboard, several graphical clients, earning the suit, station and rocket in survival, choosing a docking pad by clicking in the rocket's window (the test sends the choice directly), and everything listed as not covered below.

## 2027-01-01 · What the pilot sees: own rocket, Mars and Galacticraft's map

Hosted run [`53077615608`](https://github.com/Wayne1145/starbridge/actions/runs/53077615608) (`7e585a0`) repeated the whole `creative-flight` journey below and passed; the build of the same commit is [`53077610588`](https://github.com/Wayne1145/starbridge/actions/runs/53077610588). All 17 screenshots were looked at. They show that three display faults of run `52065652793` are gone:

- **Own rocket.** The rocket now stands on the deck or ground with its pilot inside. Before, it was drawn inside the deck below a floating pilot.
- **Mars.** The rocket's display names "火星" and the ground below the station is red. Before, both were the Earth.
- **Galacticraft's destination map.** The map is drawn. The test now clicks the Earth, the Moon and the launch button on it instead of setting the Moon in code, and the rocket landed on the Moon. Before, the screenshot showed only the sky. Retrofit drops the map's own projection, which left the whole picture too deep for the modern screen, so players would have seen the same.

All three fixes are in the dock add-on. Its check against Advanced Rocketry 1.4.0-32 now covers seven original classes.

`qa/station-voyage` was repeated with the new add-on on the local dedicated server without Valkyrien Skies. The Moon, home, Mars and the check after a restart passed. Both tests now also check that the pilot sits at the height of the seat after each landing, in a rocket with a tank above the seat.

Run `53075705617` (`47628a9`) flew both round trips but stopped on the destination map because of a mistake in the test. Its first picture in the rocket read "Dest: N/A"; the later ones, and all of run `53077615608`, name the destination. The test puts the chip into the rocket on the server, and the client had probably not heard of it yet; this was not confirmed.

The client log of the passing run has four "Can't keep up" warnings. Three report 2 to 3 seconds; the one at the first departure from the Earth reports 10.7 seconds. The earlier runs did not exceed 4 seconds there, and the cause was not looked into.

Not covered: how worlds other than the Moon and Mars look from a station, where a world gets the closest of Advanced Rocketry's own pictures, seats that are not in the middle of a rocket, several players, and everything listed as not covered below.

## 2026-12-27 · Station voyage in the graphical client: Moon and Mars

Hosted run [`52065652793`](https://github.com/Wayne1145/starbridge/actions/runs/52065652793) (`076ce65`) passed `creative-flight` in the full pack with Valkyrien Skies 2.4.11 installed; the build of the same commit is [`52065649024`](https://github.com/Wayne1145/starbridge/actions/runs/52065649024). A creative player in a single-player world, driven by simulated mouse and keyboard input, did the following for the Moon and then for Mars:

- Right-clicked the helm on the station, picked the world on the star chart and started the autopilot.
- Opened the landing chart, clicked a site at 40, 40, and pressed "进入轨道". The fares were 60,000 and 160,000 FE.
- Walked to the original rocket, right-clicked it to get in and pressed the jump key. Advanced Rocketry landed it on the chosen site.
- Pressed the jump key again, returned to the station deck, got out and walked back to the helm.

It then took an original Galacticraft rocket from the creative menu and flew it from the ground to the Moon. The client was running for about 13 minutes. The artifact `remote-flight-menus-52065652793-1` holds 17 screenshots, the client log and the list of actions. The client log has four "Can't keep up" warnings of 2 to 4 seconds.

The earlier runs found three bugs that the dedicated server test could not see. Each fix was confirmed by repeating the same steps:

- Right-clicking a rocket never seated the player (run `52039019311`). The server test sent the two packets of a click in the opposite order; it now uses the client's order.
- The jump key did not launch the rocket, although the screen says "Press Space to take off!" (run `52040160953`, attempt 2).
- In single player the station went back to the Earth right after it arrived at Mars, with the fare already charged (same run). Dedicated servers are not affected.

Run `52040160953` attempt 1 never opened a game window and tested nothing. Runs `52035898410` and `52036973610` stopped at the star chart because the test registered and unpacked its station in the same tick, which no player can do.

On January 1, 2027, `qa/station-voyage` was repeated with the same code on a local dedicated server without Valkyrien Skies. It passed the Moon, home and Mars, with the client's packet order for boarding, and the save check after one restart. A first attempt was cut off by the script's default limit of 15 minutes while the rocket was leaving Mars; the full run took about 17 minutes and needs `--limit 1800` on this machine.

Known at the time, and fixed in the entry above: while you ride a rocket, your own screen draws it too low by a little more than the height of its seat. The test rocket disappeared into the station deck and its pilot seemed to float. Advanced Rocketry shifts the rocket for its own pilot, and Retrofit does not expect that. The flight itself is not affected.

Two more display faults were seen and are fixed in the entry above. At Mars the rocket's own display names the destination "Earth" and the view below the station is still the Earth, because Advanced Rocketry does not list Mars; the rocket does land on Mars. The picture of Galacticraft's destination map shows only the sky: the map was open and offered the Moon, which the test selected in code rather than by a click. Whether a player would see the map is not established.

Not covered: survival mode and breathing on the surface, several players, real mouse and keyboard, launching and building a station by hand, navigation calibration, station power, random orbit events, and leaving and reopening a single-player world with a station at Mars. The test provides the station, the assembled rocket, its fuel and the helm's energy. The `FactoryTrial` in `qa/native-fuel` now uses the package with test fixtures and compiles, but was not run: it starts a client on the local desktop, and its later steps still wait for the old shipyard screen that new rockets no longer open.

## 2026-12-27 · Station voyage: crewed round trips to the Moon, home and Mars

A local dedicated Forge 47.4.28 server with the full original packs ran `qa/station-voyage` against the release jar and the rebuilt dock add-on, on a fresh world. Valkyrien Skies was left out because its physics library crashes on this machine when it opens about 90 dimensions.

- One simulated pilot in survival mode, without operator rights but set to take no damage, flew one station from the Earth to the Moon, back home and on to Mars. The fares were 60,000, 60,000 and 160,000 FE. The helm, the pilot and 17 diamonds in a chest stayed in place on every leg.
- At each stop the pilot rode the same original rocket down to the surveyed site and launched from there back to the station deck. The run checks that the pilot is seated after each landing and after each return.
- After each of two restarts the station was still in orbit of Mars and all three landing sites were kept. A second station, saved in orbit of a world that does not exist, was brought back to the Earth.

The flight log holds nine "Can't keep up" warnings, at departures and world changes. Most report 2 to 5 seconds; arriving above the Moon took 7 seconds and above Mars 10. The server kept pace on the ground and while cruising.

The first runs failed and led to these fixes, each confirmed by the final run: stations stayed at the Earth when sent to any world but the Moon; crewed rockets refused to launch for such worlds; every home landing site was reported as occupied; the crew fell out of the rocket when it changed worlds; a second launch from the same pad stopped at 1,000 blocks against the invisible remains of the first; Mars ground was ticked block by block and slowed the server; and a restart moved the station from Mars back to the Earth.

The same tree passed 140 unit tests, 14 game tests, the dock add-on's check against Advanced Rocketry 1.4.0-32 and 24 MCP bridge tests. The release jar contains no test fixtures.

Not covered: the graphical client, real players, Valkyrien Skies installed together, launching a station from the ground with a rocket, breathing on the surface, navigation calibration, power generation on the station and random orbit events. The hosted workflows were not run.

## 2026-11-29 · Round 5: batched orbit drawing, finer hulls, hull breach cost

Branch `round5-polish` (`eaa0c76`) on hosted Linux runners with the full original packs:

- Remote home-port map `46244627934` passed. This includes the 19 × 2 × 300 cabin, which now measures through chunk tickets instead of a blocking load, and the rendered traffic states with the new sky, bodies and hull models.
- Lunar field `46244630817` passed: the lunar walk, native dungeon, boss, key and return aboard the same ship.
- Neither log contains a "Can't keep up" warning.
- Remote home-port map `46246708591` (`ea87be3`) passed and saved a chase view once the hull model arrived. The 19 × 2 × 300 cabin arrived as 5,702 surface cells and drew as one long deck. The engine glow showed while cruising, and the overlapping debris fields carried a single label. The radar frames of the earlier run were taken one to two seconds after the helm opened, before the hull survey had arrived; by the time the radar steps ended, the model was already present. [Chase view](images/home-port/chase-view.png)

Not covered: frame rate on real GPUs, because the hosted client uses software rendering. Planet lighting and the atmosphere rim were not visible, because the target was more than 6,000 units away. The engine glow sits at the hull's centre rather than its stern. The drop from about 2,000 to under 20 draw submissions per frame is counted from the code, not measured. Cargo loss on a hull breach is covered by `HullBreachTest` only; no hosted run reached zero integrity.

## 2026-11-29 · Round 4: on-the-spot ship rating, fleet energy and archived evidence

These runs used branch `round4-foundations` with the full original packs on hosted Linux runners.

- Lunar field `46217085405` (`9478611`) passed. It restored the archived lunar opening from the `qa-evidence-archive` release, walked the original Moon, verified the native dungeon interaction, boss, key and return aboard the same ship, and kept the world for a later leg. The earlier attempt `46214261939` reached the Moon and returned, but its audit compared the fare with the unrated setup value. Attempt `46216472621` failed because the archived save was no longer in git.
- Remote home-port map `46216476703` (`a5a53de`) passed the return from the Moon to an alternate home berth and seven rendered traffic states. Attempt `46214268610` timed out because the 19 × 2 × 300 cabin reached unloaded chunks and the rating scan stayed in progress. The scan now loads the ship's own chunks.
- Original survival pair `46219048755` (`e73d034`) passed. Attempt `46218034066` failed because the trial read an archived camp from its former path.
- Hosted ten-player fleet `46217926848` (`9478611`) passed. Ten identities flew 100-, 200- and 300-block hulls to the original Moon, Venus and Ceres. Its 60-second measured window averaged 20.08 TPS with a 43 ms 95th-percentile tick and a 98 ms worst tick.

Not covered: rendered checks of the new radar hazard markers and of the space cargo from a distress beacon. Unit tests cover the cargo picker and the fare scaling for every QA fixture hull.

On November 27, 2026, a dedicated Forge server reproduced the original fuel source rejecting an empty bucket with the user’s installed JAR. With the hotfix, a simulated player collected the original bucket in survival and creative, and flowing fuel could not be collected. The same build listed the original bucket in the Starbridge creative tab and global creative search. The installed JAR now matches that build. Rendered client and JEI checks remain pending. [Fuel bucket evidence](fuel-bucket-verification.json)

Ten network identities remained on the same hosted dedicated server for 120 consecutive minute samples. The moving crew occupied three prepared cabins. The slowest minute averaged 19.997 TPS, and the longest measured tick was 633 ms. All ten characters and the three chests saved normally. The 20 and 30 player endurance stages still require a host for the full continuous schedule. [Two-hour run and replay](hosted-ten-hours-verification.json)

The continued expedition reached the dungeon in hosted run `45017370923`. A non-op survival client descended from the saved ledge and the server recorded a right-click on the original Galacticraft brick. The game saved the engineer at Y=25 farther down the same passage. The original boss, key, chest reward and same-ship return remain to be verified. [Original block event and closed world](continued-lunar-field-verification.json)

Run `45033335545` continued from the injured engineer’s save. It stopped cleanly on the original Moon at Y=20 at full health. Comparing the stopped regions with the pre-blast checkpoint shows a gap six to nine blocks wide across the original hallway. The fixture has a new path that checks footing and can use the engineer’s cobblestone at a visible gap. The boss, key and return assertions still failed in this run.

Run `45034891414` resumed the same expedition from its pre-blast checkpoint. It stayed on the original floor and stopped at about (367, 25, -101), alive with 18.47 health. Offline region reads found a continuous original floor to within reach of the natural boss room and treasure chest. Boss, key and return still require a successful run. [Closed world and current continuation](continued-lunar-field-verification.json)

The next saved leg `45035718844` contained two original keys in the explorer’s inventory and two pickups in the game statistics. The native chest remained locked. The run lacks a recorded boss defeat and is still incomplete. The carried keys can be used for a separately witnessed chest interaction and return aboard the same vessel. A resumed run `45037594991` kept both keys but stayed on a raised brick. The saved region has walkable original brick one block lower on three sides. The observer can now use those steps and still avoid gaps in the hallway.

Two dedicated server runs prepared all 40 physical storage chunks on either side before the 300-block ship crossed to the original Moon. The measured portal entry took 0.77 and 0.82 s, versus 1.27 s in the earlier run. Native assembly remained close to one second. The final stopped world retained the pilot, all slotted cargo and one fare. Passengers now receive a localized progress bar while the ship prepares. The hosted `45031570333` run confirmed the Chinese bar in two rendered frames. The captain returned to the selected home berth with seven diamonds in a separate prepared 300-block test hull. [Rendered approach and stop-save evidence](wide-landing-progress-verification.json) [Timing and saved worlds](prepared-approach-verification.json)

The shared chunk loader also passed a single-ship regression on a dedicated server with one simulated survival pilot. The stopped Moon save kept 19,522 blocks, 4,530 block entities, 28 inventories, the slot change for 17 diamonds and one 12,000 FE fare. Hosted run `45054350563` then recorded two Chinese clients confirming on the same tick. Both pilots were alive aboard their original lunar vessels with their separate cargo and fares. The workflow failed its hull bounds assertion, and this run did not archive the region files. [Single-ship replay](prepared-approach-verification.json) [Two-client observations](parallel-wide-approach-verification.json)

Run `45055660963` archived the two stopped ships. Offline replay verified 20,103 occupied blocks and 4,500 barrels per ship, with a 19 × 8 × 300 occupied hull. Both non-op survivors and their original cargo saved on the Moon. The cloud job counted the wall furnace twice in its expectation. The corrected auditor passed against the original archive from that run. [Archived dual landing and replay](parallel-wide-approach-verification.json)

In the hosted pair, the two assembly stages occupied 2.65 and 2.78 seconds on separate ticks. A dedicated server profile on the same ship scale measured 0.98 and 1.04 seconds. Of 30 server-thread samples taken inside native assembly, 29 were in the block move. A stopped-world audit again verified both hulls and their cargo. [Assembly profile and stopped worlds](parallel-wide-approach-verification.json)

Four dedicated-server runs compared ordinary block iteration with moving each chunk in ascending height order. All four saved both ships and cargo. The alternate ordering did not consistently shorten assembly and the second cross-dimension portal was slower in both trials. The existing order remains in use. [Paired timings](parallel-wide-approach-verification.json)

Run `45056823618` reached both lunar berths. The captain’s lunar equipment page showed the sealed suit and then returned to the chart without a Back click. The chart now applies a same-ship reply to the parent page while the kit stays open. In `45058440198` both clients received the replayed reply, stayed on the equipment page, clicked Back and landed. The independent replay verified both surviving players, 20,103 blocks per ship and the separate cargo and landing fees. Native assembly still took 3.66 and 4.39 seconds. [Client interaction evidence](parallel-wide-approach-verification.json)

Run `45057804576` opened the original Galacticraft treasure chest with a carried key and took one original schematic. The chest count fell from one to zero and the schematic was still on the same survival explorer at shutdown. The return walker stalled underground with three keys and 21 cooked beef. [Lunar chest and stopped player](continued-lunar-field-verification.json)

A hosted continuation opened the archived lunar world and recovered the same engineer at the saved coordinates. The Chinese terminal identified an original dungeon brick at a range of 37 blocks. The fixture then stopped during its sight check. [Rejoin coordinates and original frame](continued-lunar-field-verification.json)

The hosted client in run `45007800265` paired, revoked and paired the actual CC:Tweaked computer again, then authorized the MCP bridge. Lua issued the first course to the Galacticraft Moon. MCP held the ship and resumed the course. The pilot took over using the rebound thrust key, and both external controls were rejected. The pilot clicked cruise to release control. Lua then braked and MCP issued a course again. The fixture supplied the cabin, energy and computer. [Input, telemetry and screenshots](hosted-computer-flight-verification.json)

A 300-block original ship could lose an accepted descent while its landing survey shared the server tick budget. The confirming scan now gets time while it makes progress. One simulated non-op captain landed with all 19,522 blocks, 4,530 block entities, 28 slotted inventories and a single 12,000 FE fare in the saved original Moon. The fixture started the approach in range and exercised the normal server controls. Native assembly took 1.16 s and passage entry took 1.27 s in this run. [Stopped worlds and measurements](confirmed-approach-verification.json)

On a stopped copy of the original Galacticraft Moon expedition, the surviving engineer approached a cave visible from two crater rims and inspected its wall with the Chinese navigation terminal. The wall was natural Moon rock. The latest saved leg ended with the engineer in the cave carrying three rations and the original ship marker. Four zero-player server restarts separately confirmed that the original dungeon shaft opens to the sky and the chambers connect below it. The player has yet to find the dungeon and return with its loot. [Cold saves and passability](../qa/lunar-cold-audit/README.md). [Route, saved player and photographs](lunar-natural-search-verification.json)

One rendered Chinese survival client found the Starbridge advancement tab after taking a crafting table and before it had a compass. Taking the compass unlocked the slate recipe. The player crafted the slate, opened the same tab, saw its rebound Use key U, pressed U and switched between both launch pad views. The fixture supplied the crafting materials. The saved world records the three advancements in order with cheats off. [Screens, input and saved advancements](first-steps-verification.json)

One non-op pilot selected the live CC:Tweaked computer in the graphical helm, revoked its pairing and selected it again. The dedicated server recorded the sequence, and the native Lua and external MCP controls yielded to the pilot. Closing the helm immediately after refreshing its device list kept the window closed. [Device picker evidence](device-picker-verification.json)

One Chinese Forge 1.20.1 survival client opened Workshop from the tower in its crafted navigation terminal. The recipe view displayed the original press, the two named potions for sixteen furnace bricks, and the generator and battery. Back returned to the same tower. In a separate workbench interaction the player searched the vanilla recipe book, clicked the press, and took the result. The saved inventory contains one original Advanced Rocketry press. The fixture supplied the piston, three iron ingots and first-flight ingredients. [Rendered screens, installed JARs and saved inventory](workshop-verification.json).

On the landing instrument a blocked berth now draws an amber cross and offers a direct map correction. A second full-pack test kept two non-op players on the previously unvisited ExtraPlanets Venus and GalaxySpace Ceres for 200 concurrent ticks. On shutdown each player was saved alive in the selected original dimension, both ships retained their distinct cargo and paid receipt, and the disk passage journal was empty. [Blocked berth](images/berths/occupied-map.png) · [After reselection](images/berths/reselected-map.png) · [First visits](concurrent-orbits-verification.json)

On Forge 1.20.1 the two Chinese survival clients clicked the same lunar berth. The instrument disabled descent for the second ship. Its captain selected a different site on the map and landed with the original cargo. When both captains confirmed separate berths in the same tick, both arrived. All four arrivals charged exactly 12,000 FE. VS logged three waits for ticking assembly chunks. The 48-hour attempt completed 38 minutes 1 second with ten independently moving accounts on three fixed hulls. The disk guard stopped the dedicated server cleanly before the 20- and 30-player stages. [Screenshots, frozen windows and both runs](concurrent-orbits-verification.json)

The full-pack 48-hour run started on November 22, 2026 at 06:08:07 Beijing time after ten independent accounts were moving. It uses the same main JAR as the verified 200- and 300-block returns. [Measured windows and exact installation](concurrent-orbits-verification.json)

A fresh survival host crafted the chart terminal and helm from supplied ingredients using vanilla recipe-book placement, opened the graphical helm recipe, placed the helm, bound the terminal and returned from its guide to the same chart. A separate no-cheat integrated-server test recorded 33 manual input ticks, a vent refill, a leak and a second full client joining over loopback. See the [results and limits](first-flight-and-lan.json) and [crafting screen](images/first-helm-recipe.png).

## Starter recipes and carrying field notes

A Chinese survival client crafted the terminal, selected the tower in the shipyard blueprint and followed the seven rods to their workbench recipe. On the same candidate it marked a ship and a second site, chose the return bearing and walked back to the original column. Both marks were present on the terminal when the stopped player save was inspected. The fixture supplied initial crafting materials and a cabin. [Live original recipes](starter-materials-verification.json) · [Field map and saved marks](field-survey-verification.json)

## 200- and 300-block original ships returning under load

A native ship could reach the Moon while its stern subsequently fell outside the pilot’s chunk view. A single return click now keeps the selected course while the server loads the whole docked hull in batches. Two separate fresh runs flew a 200 × 7 × 6 ship and a 300 × 7 × 6 ship with one rendered non-operator captain and 29 Forge protocol connections. Each kept all cargo, charged 12,000 FE in each direction and saved an empty ledger. The 200-block sample averaged 19.10 TPS for 100 seconds. The 300-block sample averaged 19.59 TPS for 110 seconds. VS reported two and three recoverable chunk waits respectively. [Conditions, saved cargo and performance samples](large-roundtrips-verification.json)

## Original Galacticraft oxygen equipment from the helm and crew guide

Two non-op survival players used the Chinese interface on Forge 1.20.1. The captain selected the Moon in the helm, opened the equipment page and clicked to open Galacticraft's container. A crew member with no ship binding reached the same button from a navigation terminal. Each placed one original mask, one oxygen gear and two filled tanks into their personal slots. The server verified the captain had equipped all four while the engineer's items were still in the hotbar, then verified both players' inventories after the engineer finished. Two new saves exercised the failure messages with Galacticraft absent and with its original server GUI handler declining the request. Each player remained on the same page with their items intact. The tests supplied the equipment and helm, and drove two separate rendered clients. [Inputs, server inventories and installed hashes](original-oxygen-equipment.json) · [Crew entry](images/equipment/crew-guide.png) · [Original equipment](images/equipment/original-slots.png)

## Full-pack lunar survival with the original suits

The native GalaxySpace solar hazard killed the captain on an open lunar deck at (394.5, 66, 192.5) while he wore a full Advanced Rocketry pressure suit and carried two full Galacticraft oxygen tanks. Eight accepted solar hits of three points each matched the eight damage events on the modern server. The death message on the host was generic. In the full-pack repeat, both crew wore the four original GalaxySpace suit pieces, each sealed using the registered Advanced Rocketry reactor output. Each recipe takes the piece and a diamond. The captain stayed at 20 HP, and the engineer brought an original chest reward aboard. The two crew and the same ship returned home with separate 12,000 FE fares and no pending passage. The test supplied the equipment, starting hull and dungeon positions, and provided combat potions to the engineer. [Events, installed files, receipts and player actions](original-radiation-verification.json)
In the `2cfb7f3e` build, both crew reached the moon, but the engineer slipped onto lunar rock 0.875 blocks below the top of the ship’s chest. The old one-block arrival tolerance closed the journal. The `e1927ec3` build checks the collision surface in the actual ship and observes stable footing before recording delivery. Its two-client run `releasecrew5` recorded the engineer standing at Y=64.875 on top of the chest with the captain aboard the same ship. Both finished the original dungeon mission, survived the return and brought back one name tag. The two legs each charged 12,000 FE. The dedicated server saved all dimensions. Its largest logged backlog was 4.372 seconds. The test used a 3,200 MiB server heap, view and simulation distances of four and two local clients. [The earlier stopped save and releasecrew5 evidence](original-radiation-verification.json)

The packaged GitHub Actions build at `8196ce8` was also installed on a fresh dedicated server and two complete survival clients. Both crew returned alive on their original ship with one name tag. The saved world contained the reward, both 12,000 FE receipts and no pending passage. The first offline startup lacked a Retrofit library. The successful repeat used the populated runtime cache, and two VS chunk waits resumed. [Exact package, provisions and assertions](original-radiation-verification.json) · [Public build](https://github.com/Wayne1145/starbridge/actions/runs/44947273292)

## Landing instruments on the original Moon

Two full, non-op survival clients reached the original Moon after the captain rejected a site outside the lunar border, chose a berth that became occupied, used go-around and selected clear ground at (64, −64). An armour stand appeared after the berth initially showed clear. Confirmation caught it before VS assembly or a fare. The crew and their 11 diamonds arrived at a site with ground height 58 and a one-block height difference across the footprint. An independent check under all 33 ship blocks found a minimum ground clearance of 0.0 blocks. The final run on the same `347c4ef0` JAR at all three endpoints returned both crew, the same ship and all cargo to the recorded home port. Each leg charged 12,000 FE exactly once. The server saved all dimensions, with a maximum logged backlog of 2.90 seconds and no watchdog or heap error. The fixture supplied the ship, power and equipment. The first survey had relied on an inaccurate motion heightmap, and its return ended in a 180.63-second watchdog timeout and heap errors. [Results, original logs and installed hashes](landing-instrument-verification.json) · [A freshly occupied berth](images/landing-occupied.png) · [The captain’s terrain and hull display](images/landing-terrain.png)

## Three occupied orbital ships on a dedicated server

Three stationary cabins measuring 100, 200 and 300 blocks long by 8 wide by 4 high cruised toward the original Moon. Each 1,200-tick sample saw movement from every connected account, positive progress for all three ships and 180 stone from the furnaces. The 10, 20 and 30 connection cohorts averaged 20.002, 19.999 and 19.995 TPS. At 30 connections the server tick body took 27.16 ms at p95, 32.63 ms at p99 and 51.70 ms at its peak. The server saved all dimensions and generated no crash report. Two pre-sampling startup warnings reported backlogs of 2.09 and 2.13 seconds. A single Forge process hosted the independent loopback connections. Each cohort ran for one minute on the shared test machine with view and simulation distances of 3. The test supplied the cabins, positions, energy and routes. Long-term capacity, remote latency, physical landings and graphical client frame rates need their own measurements. [Both endpoints, per-ship checkpoints, tick distribution and installed hashes](connected-fleet-verification.json) · [Reproduce the sample](../qa/connected-fleet/orbital-run.md)

## 2026-11-22 · CC:Tweaked and MCP through the graphical helm

On a dedicated Forge server, the captain paired the ship’s real CC:Tweaked advanced computer and enabled the local agent from the GUI. An unpaired Lua call failed. After pairing, its startup program read the original Galacticraft chart and moved the ship on automatic lunar approach. The external MCP process successfully held and resumed the orbit. Thrust from the captain’s cockpit displaced both external controllers, each saw a rejection, and clicking cruise allowed both to operate again. [Game, Lua and MCP evidence](computer-flight-verification.json)

## Native two-person mission to the original Moon

On a dedicated server, two survival clients boarded the same rocket at the original Advanced Rocketry assembler. The captain selected the Galacticraft Moon and a landing area in the helm. The engineer fought the original skeleton boss, picked up its key, opened the original reward menu, and moved four gunpowder from the dungeon into the ship chest. On the way home the engineer disconnected and rejoined the same cabin. The crew and original chest arrived home with both 12,000 FE receipts and no pending voyage. The test supplied the starting structure, energy, suits and combat provisions, and moved the engineer between the boss room, treasure chest and parked ship. Native chunk-resume warnings and a 15.1-second backlog occurred. The server produced no watchdog crash report. [Run data and logs](original-crew-verification.json) · [Reward menu](images/original-moon-reward-menu.png) · [Loading the ship chest](images/moon-cargo-menu.png)

The repeat using the same `03bbd62c` production JAR on all three processes returned three wheat from the chest, confirmed the two 12,000 FE payments, and restored the engineer after disconnection. The ship retained 74,948 FE. The server closed normally after both crew arrived. The largest logged backlog was 18.0 seconds. [Installed hashes, inventory and server logs](original-crew-verification.json)

## Original Moon return interrupted during payment

The old `restart3` build kept the two crew, cargo and 74,952 FE but left a paid voyage open after a dedicated server restart. With the corrected `d9cf6b9d` JAR, two full survival clients logged into a copy of that save. The original ship retained 16 diamonds, the bread from its lunar chest, eight furnace materials and the same paid receipt. The voyage cleared automatically. In a fresh trip on the same corrected build (`restart5`), the two crew used the original assembler and seats. The engineer took one original Galacticraft schematic and loaded it through the ship chest. The first JVM was terminated after the return fare was saved and before either passenger was marked delivered. Both clients rejoined the second JVM on the same ship, with the schematic, diamonds, eight furnace materials and exactly 74,958 FE remaining from 86,958. Both recovery checks passed at ten-tick sampling intervals across 100 ticks. The fresh run used a prepared shipyard, equipment, fuel, energy and dungeon positioning. The largest logged backlog was 6.895 seconds. [Ship IDs, original and restored inventory, both JVMs, both clients and file hashes](original-crew-verification.json) · [Reproduction](../qa/original-flight/README.md)

The between-process archive from `restart5` contains three of the four required region files per world. All six available chunk stamps match the paid passage, and the offline reader found the original receipt and cargo. It returned an incomplete result for the full hull. The game assertions above were made on the loaded save. A repeat with the same build (`restart6`) timed out on the outbound leg. Both crew were alive on the Moon, but the engineer stood at the bottom of the ship, below a usable deck. That save never reached the planned shutdown. Other interruption points need their own tests.

The combined build `347c4ef0` completed the original shipyard, dungeon and interrupted return in `restart7`. Between JVMs, all four hull regions per world were present. Every one of the eight saved chunk records had the same transaction as the physical receipt. The offline reader found 16 diamonds and one original Galacticraft schematic in their recorded slots, eight iron materials in the furnace, and no duplicate containers on the Moon. The return took 86,942 FE down to 74,942 FE. After restart, both clients rejoined the same living crew and ship. The journal was empty and the result held across 100 ticks. Two pre-interruption backlogs peaked at 2.423 seconds. [Both JVMs, raw region hashes and recovered inventory](original-crew-verification.json)

## Original Moon cabin oxygen and cargo return

Two non-op clients tested an Advanced Rocketry vacuum on the original Galacticraft Moon. The captain used the vent panel to refill from inventory and stayed at 20 HP in the sealed room. The exposed engineer dropped to 13.5 HP by tick 160. Opening the hatch caused genuine damage and fatigue. Resealing stopped the damage. The fixture controlled the hatch and supplied the cartridge. An earlier open-deck trip using complete original suits returned both living crew, eleven diamonds and six furnace items, with separate outbound and return receipts for 12,000 FE. The dedicated watchdog recorded a 180-second tick on that return. The voyage passed inventory and billing assertions and failed server availability. [Data, log hashes and screenshot](original-crew-verification.json) · [Reproduce the checks](../qa/original-flight/README.md)

## 2026-11-22 · Production original-world encounters

Fresh Forge 47.4.28 worlds with the five original mods and the production Starbridge seed fix generated the Galacticraft Moon dungeon. A further fix preserved the original ExtraPlanets and GalaxySpace boss-room entities while placing blocks across generation boundaries. Each of three full non-op survival clients fought a naturally spawned boss and used the dropped original key on its own treasure chest. The Ceres and Venus chests contained a tier-four rocket blueprint and a Venus rover blueprint. Two follow-up clients took those exact items, navigated the original NASA Workbench UI and unlocked pages 6666 and 6674 in Galacticraft player data. Equipment and room entry were prepared by the test fixture. [Original world results, controls and upstream item IDs](original-worlds-production.json) · [Install the pinned dependencies](original-runtime.md)

## 2026-11-22 · First flight screen and original lunar encounter

A non-op survival player in a full Forge client used an unpaired navigation slate to open First Flight, selected the shipyard tab and closed it through the normal controls. The fixture supplied equipment and placed the player in the naturally generated lunar boss room. After the client provider fix, the player fought the original Skeleton Boss, picked up its original tier-one key, unlocked the native chest and took two iron ingots through its GUI. The server positioned the character beside the chest after pickup. The test did not cover the flight to this encounter. The same profile had one connection timeout before a successful retry. [Inputs, screenshots and assertions](original-runtime-verification.json)

## 2026-11-22 · Original Galacticraft lunar dungeon

Two dedicated worlds used seed `576618501` on Forge 47.4.28. The unmodified Retrofit 0.6.2-beta did not produce Galacticraft dungeon brick in chunk (29,16). A separate fixture supplying the host world seed during terrain generation produced original dungeon brick there. The saved region contained the configured Galacticraft Skeleton Boss spawner at (396,27,193) and its locked, empty tier-one treasure chest at (369,25,190), before any player connected. The larger combined stack also loaded and saved Galacticraft's Moon on a dedicated server. [Run evidence](original-runtime-verification.json) · [Reproduction](../qa/retrofit-lunar-seed/README.md)

## 2026-11-22 · Third-person orbital helm and occupied decks

A non-op survival captain used a remapped thrust key, steered, clicked cruise and brake, selected a landing coordinate, left the cockpit and reopened it by using the ship core. The landing display kept descent disabled while the ship was outside the approach envelope. During powered flight a second survival player walked upstairs, moved three amethyst shards from the chest and opened the running furnace. Two complete game clients sent scripted input to a dedicated Forge 47.4.28 server. The fixture prepared a fixed cabin and an orbital leg. [Server results, client action logs and cockpit captures](orbital-controls-verification.json)

Run b1 repeated the trip with a 300-block-long, 6-block-wide test hull containing 1,844 actual blocks, two furnaces and one chest. Both players remained near the bow. The forward furnace smelted an iron ingot and the aft furnace at Z=299 smelted a stone block. The original rocket assembly, atmospheric handover, a wider or denser vessel, and 10–30 player operation remain separate verification items. [Reproduce the two-client scenario](../qa/orbital-cabin/README.md)

## 2026-11-22 · Advanced Rocketry native assembler on Forge 1.20.1

In a new dedicated server world, commands placed the original launchpad, tower and assembler. The fixture used Advanced Rocketry 1.4.0-32, LibVulpes 0.2.8-37 and Retrofit 0.6.2-beta on Forge 47.4.28 / Java 17.0.8. No clients connected. The fixture restored a pending upstream machine job with a known box, counter and power supply. The original machine consumed the power, scanned the blocks and decided the outcome. Automatic platform detection, the GUI buttons, survival power supply and native launch remain untested. [Runtime results and raw log references](shipyard-verification.json)

The original scanner reported missing guidance, insufficient thrust and insufficient tank capacity as the test ship changed. A 15-block ship with a loaded chest and furnace passed the scan. Assembly then stopped in `StorageChunk.copyWorldBB` because the old tile could not be reconstructed. Retrofit disabled the assembler. Both cargo slots were still at the original coordinates when rechecked, and no rocket existed. A second ship with the same layout used plain iron in those two positions. Its original machine completed the build, cleared the hull from the pad and produced an `advancedrocketry:rocket` entity. The two inventory blocks were tested together.

The follow-up with Starbridge 0.3.0-dev used a Forge FakePlayer on the dedicated server. The original button handler recognized a 3×3 platform with a six-block tower, scanned an 18-cell hull and assembled a genuine rocket. The live snapshot preserved 17 diamonds, five amethyst added after the build began, eight furnace items and the active furnace counter (21). The native seat, original flight check, powered ascent and handoff to the fixed cabin succeeded. The simulated pilot arrived aboard with the same core and cargo. The departure port stayed above the original platform while the stationary cabin was at a different location. Test setup supplied machine power and propellant. See `bridge_fix` in the [observations](shipyard-verification.json). No client was connected in this run.

A separate graphical run used a real Minecraft client, Forge 47.4.28 on both sides and an ordinary dedicated server. `ShipyardPilot` played in survival without operator privileges. The client right-clicked the original machine, changed blueprint layers, rotated the drawing, viewed the actual hull, scanned, assembled, refueled with an Advanced Rocketry bucket, boarded and launched through the visible buttons. The original rocket received 1,000 mB of propellant. The server observed it ascending under power and verified the pilot, the original rocket UUID, 17 diamonds and eight furnace items after the move into the one fixed cabin. The client then rendered the star chart. The fixture supplied the original pad, a prebuilt 18-cell hull, machine power and the full bucket. Galacticraft was absent in this profile. See `real_client_ui` in the [paired results](shipyard-verification.json) and the [illustrated player guide](shipyard.md).


Two full Forge clients then repeated the launch together on a dedicated server. Both players were in survival without operator privileges. The shipyard supplied the hull, two original seat blocks, machine power and a filled native bucket. The captain drove the original rocket while a companion seat carried the engineer. The server observed the two players together during powered ascent and separately seated in the fixed cabin. The engineer walked 1.20 blocks, opened the original ship’s chest and clicked one diamond into their inventory. The server verified 16 diamonds remained in the chest, the engineer held one, eight items remained in the furnace and the source rocket had retired. The captain’s chart, the engineer’s container and the server assertions all passed on `pair-replay-2`. [Client and server evidence](shipyard-verification.json) · [Reproduction](shipyard-fixture.md)

In another run the engineer disconnected during powered ascent at Y=196.92. The server delivered the captain to the fixed cabin while the engineer remained offline. After reconnecting to that server, the engineer arrived at their own seat and walked to the chest to take one diamond. Both actual clients and the dedicated server passed. See `real_two_client_reconnect` in the [shipyard observations](shipyard-verification.json).

A non-op survival client also repaired a genuine rejected hull. The fixture removed the original guidance computer and supplied that item in the pilot’s hotbar. Clicking **Show part** opened the third deck of the construction diagram and highlighted the missing computer. The player placed it on the ship, rescanned successfully and reached the cabin using the dock buttons. The server verified the original rejection, consumed part and successful rescan. [Image of the highlighted part](images/shipyard/07-missing-guidance.png) · [Client and server assertions](shipyard-verification.json)

## 2026-11-22 · 10, 20 and 30 connected players aboard three original ships

An ordinary Forge 47.4.28 dedicated server reopened saved Advanced Rocketry hulls 100, 200 and 300 blocks long, checked all 27 original chest and furnace stations, and accepted independently logged-in Forge TCP sessions. One complete Minecraft client rendered the pilot’s cabin. Another process completed the full Forge network handshake for each of the other players and handled chunk packets, position corrections, movement and keepalives. The test used peaceful survival, 39 forced hull chunks, a server view and simulation radius of three chunks, a 3,600 MiB maximum Java heap and four processors. The 22 furnaces on the two larger decks kept producing iron throughout. [Raw results, timing distribution and peer evidence](native-fleet-verification.json) · [Rendered cabin](images/fleet/100-block-pilot-deck.png) · [Reproduction](../qa/connected-fleet/native-hulls.md)

| Connected | Timed interval | Mean TPS | 95th percentile tick | Longest tick | Observed heap used | Iron ingots produced |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 10 | 60 s | 20.00 | 29.22 ms | 121 ms | 1023–1699 MiB | 132 |
| 20 | 120 s | 20.00 | 24.04 ms | 69 ms | 1049–1741 MiB | 264 |
| 30 | 600 s | 20.00 | 19.65 ms | 889 ms | 1109–1748 MiB | 1,320 |

The 30-player run completed 12,000 ticks over ten minutes. Four ticks exceeded 50 ms. The three ships were stationary during this measurement. Server performance with large view distances, a full population independently rendering and exploring, or continuous uptime across days remains open.

On the earlier B6 build, with 30 TCP players online, the full pilot then successfully navigated the original 100 × 7 × 6 ship to Galacticraft’s Moon. The lunar VS ship was #122, with the original core and rocket identity, 85 diamonds, 40 furnace items and 87,481 FE. After the pilot selected home and clicked touchdown, the production dedicated server crashed during Valkyrien Skies 2.4.11’s player/chunk tracking. Its exception was `Player not watching chunk that we thought they were` at `postTickGame`. The saved return journal was still uncommitted with the pilot marked undelivered. An independent read of both regions found all 912 block entities in the Overworld footprint, all 85 diamonds and 40 furnace items, and zero block entities in the old Moon footprint. The connected large-ship round trip failed. [Crash, UI, raw region audit and saved return receipt](native-fleet-verification.json) · [Actual return cockpit](images/fleet/100-block-return-cockpit.png)

On a separate copy of that crashed save, a new dedicated JVM started with the same production package and the same real pilot rejoined in survival. The pending return settled after 100 observed player ticks. The living pilot was aboard the same core and original rocket in the Overworld with 85 diamonds and 40 furnace items. The new receipt matched the interrupted leg, charged exactly 12,000 FE (86,950 to 74,950) and left no pending passage. [Cold restart assertions and server log](native-fleet-verification.json)

The corrected build `51cd4205` completed the same 100 × 7 × 6 lunar round trip on a fresh 30-connection server. The captain opened the bridge and used the paired terminal on the Moon to choose home. The original rocket, five freight stations with 85 diamonds and 40 furnace items, and the living pilot all returned. The two 12,000 FE fares have distinct matching receipts and the saved journal is empty. One full client rendered the trip. The 29 peers exchanged Forge play traffic. Across 1,620 ticks over 81.23 seconds the server averaged 19.94 TPS. Three VS assembly waits timed out and resumed. The server saved every dimension and produced no crash report. The two longer ships remained parked. [Run data and raw file hashes](native-fleet-verification.json)

The same test passed with the crew-arrival build `e1927ec3`. In `crewdeck1`, a collision ray beneath the captain found the actual `minecraft:iron_block` deck at the Moon and `minecraft:iron_block` back at the home berth. Measured foot-to-deck gaps were 0.00000 and 0.00000 blocks. The 30 connections held for 1,654 measured ticks (85.32 s). Both landings preserved all 85 diamonds and 40 furnace items. The two distinct fares settled for 12,000 FE each. The saved ledger was empty and the server shut down without a crash report. [Installed builds, measurements and logs](native-fleet-verification.json)

## 2026-11-22 · Full-length native rocket assembly and clean restart

An ordinary Forge server assembled two-deck ships on upgraded Advanced Rocketry pads, scanned their full length, created the original rocket, fueled it through original buckets, lifted one simulated pilot into a fixed cabin and preserved the ship through a separate server process. Each ship was seven blocks wide and six high. The fixture built the hull, supplied power and propellant, kept the pad chunks loaded and set the original build timer to `0.01`. There were no clients in these scale tests. [Measurements and raw evidence](loaded-shipyard-verification.json) · [Reproduction](../qa/shipyard-load/README.md)

| Length | Occupied hull blocks / block entities | Chests / working furnaces | Diamonds / furnace inputs and outputs after restart | Slowest observed assembly tick | Slowest observed ascent and handoff tick |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 100 | 2,213 / 912 | 5 / 5 | 85 / 40 | 105 ms | 429 ms |
| 200 | 4,421 / 1,820 | 9 / 9 | 153 / 72 | 530 ms | 1,259 ms |
| 300 | 6,629 / 2,728 | 13 / 13 | 221 / 104 | 480 ms | 2,342 ms |

The first probes recorded maximum ascent ticks of 2.41, 3.14 and 3.16 seconds. The subsequent build prepared the destination during native assembly and saved the hull’s two footprints through the Forge region writer. Those runs used the native scanner’s full fuel estimate as well. All three pilots reached their cabins and all three saves reopened intact. The remaining stalls exceed a 50 ms tick budget, particularly for a 300-block hull. Wider ships, real clients tracking a native rocket at those sizes, and sustained 10–30-player operation need their own measurements.

## 2026-11-21 · Two clients took the same ship to the UnBound Moon and back

On a local dedicated server, `OrbitCaptain` and `OrbitEngineer` traveled from the Overworld to `unbound:moon` and returned aboard the same 52-block ship. Both game clients displayed the lunar berthing message. The server verified both crew members aboard at each arrival, both lunar landing journal entries, the original core UUID and VS ship ID 43. At the end, the ship belonged to the Overworld and the Moon had no core at its former storage position. [Recorded observations](expedition-verification.json)

| Checkpoint | Core energy | Crew aboard | Cargo checked by the server |
| --- | ---: | ---: | --- |
| Before departure | 200,000 FE | 2 | 17 diamonds in the chest and 8 items across the furnace input and output |
| Moon berth | 188,000 FE | 2 | Same counts. The fixture then added 5 amethyst shards to a second chest slot. |
| Home berth | 176,000 FE | 2 | 17 diamonds, 5 items in the return slot and 8 across the furnace input and output |

Each leg charged 12,000 FE. The fixture assembled a parked 7 × 7 iron deck with a flight core, chest and furnace. It seeded the journal prerequisites for both players, gave the captain the Moon discovery, placed both on deck and invoked the usual departure method on the server. The furnace started with 8 iron ore and 3 coal. Its check summed the input and output counts, leaving the smelting rate and remaining fuel unmeasured. At the Moon berth the server opened the engineer's container, wrote the shards directly and closed it. The test checked the return slot's count. Manual telescope use, client inventory clicks and use of machinery on a moving deck still need a gameplay test. [DedicatedVoyageSmoke.java](../src/fixtures/java/dev/starbridge/testing/DedicatedVoyageSmoke.java)

During both transfers, VS logged physics frames for ship 43 while it could not find that ID. The server also reported being 2,213 ms (44 ticks) behind after lunar arrival. The run did not profile the cause or individual transfer timings. The fixture timer reached 1,440 server ticks including the wait for the crew to log in. Large crewed ships, sustained 10–30-player operation, restart recovery and continuous flight between worlds require separate tests.

After the fix for a crash between charging the core and committing its receipt, the same two-client fixture passed again (`run-expedition-pair-a6/server/voyage-result.json`). Both crew, the original ship, the cargo counts and the two 12,000 FE charges matched the first run. VS again logged late ship frames and the server reported 2,337 ms (46 ticks) behind. The on-disk unit regression reopens the ledger on both sides of billing. The 0.2 UnBound run did not interrupt a live payment. The original Galacticraft Moon test above covers that interruption on 0.3.0-dev.

The Java 17 build produced the 0.2.0-dev reobfuscated JAR. Its 63 JUnit cases and the 24 separate Python bridge cases passed.

A separate Forge GameTest run loaded UnBound and recorded 14 required cases as passed. Thirteen ran their gameplay checks. The fourteenth, `assembledCoreMovesRealShip`, explicitly logged a skip for its native-flight check. Executed cases included the UnBound journal and oxygen integration, cabin behavior and a simulated expedition from salvage and archaeology through relay construction and dispatch. The rescue test also checked that a pod from an earlier order could not complete the next rescue. This run and the two-client voyage both used Minecraft 1.20.1, Forge 47.4.28 and Java 17. The raw logs and result paths are listed in the [verification record](expedition-verification.json).

## 2026-11-15–16 · Earlier flight and integration tests

Test session: 2026-11-15–16 (Asia/Shanghai). Local Java 17.0.8, Gradle 8.9, Forge 1.20.1-47.4.10, VS 2.4.11, KFF 4.11.0 and CC:Tweaked 1.116.2. All worlds and caches are isolated inside this project.

## Completed observations

- First full `test build`: successful, reobfuscated JAR produced; 32 initial JUnit cases passed.
- Integrated JUnit run for this session: 57 cases passed (flight controller, VS adapter contracts/lifecycle, blueprint generation, input policy, assembly bounds, control leases, launch handshake, physics-acknowledgement watchdog, strict JSON and request expiry).
- Python MCP bridge: 23 cases passed, including a stdio subprocess talking to a temporary HTTP fixture. This does not certify live game control.
- Forge GameTest server starts without VS or CC installed. Datapacks and the two custom dimensions load.
- Real game test generated two 100×32×23 ships concurrently. Recorded 14,709 blocks / 25 block entities / 2716 ms and 14,685 blocks / 1 block entity / 2871 ms. The test checked aggregate direct block writes never exceed 256 per tick and that machinery contents survive generation. GameTest ticks can run faster than real time; these figures are not normal-server flight performance.
- Existing-block protection test passed; generation preserved a pre-existing gold block and refused the conflicting build.
- Exploration site idempotence and one-time reward/NBT checks passed.

## Corrected failures

- Moon height sampling now requests generated chunks first. The corresponding first-visit outpost placement bug was fixed. Re-run passed.
- Detached-core permissions are now verified separately from live authorization. Re-run passed.
- Static parking now modifies VS's authoritative server ship state. Changing only the transient physics state caused launch rollback. An ordinary-server re-run passed parked launch and HOLD.

## Real runtime results

`build/final-gametest-console.log`: eight game behavior tests passed, including real HTTP authentication/opt-in/revocation, terrain generation, site persistence, reward integrity, energy/NBT, and concurrent ship generation. The ninth GameTest explicitly skips native flight by default; the diagnostic can be reproduced with `-PnativeGameTest`. It is **not** counted as a native flight pass.

The final artifact was also rebuilt and exercised without either VS or CC installed: `build/standalone-final-console.log` reports success for all eight applicable game behavior tests, with the native flight case explicitly skipped. Optional integration startup therefore remains verified after the lifecycle and watchdog changes. The packaged JAR includes its GPL license, loader metadata, original textures and dimension data.

Native movement is verified using ordinary dedicated servers with a real local client observer, not a mocked physics API:

| Test | Blocks / block entities | Assembly | Arrival error | Mean / p95 server tick |
| --- | --- | --- | --- | --- |
| Small ship | 50 / 1 | 277 ms | 0.02784 blocks | 11.42 / 28.66 ms |
| 100-block ship, 24 machines | 14,709 / 25 | 514 ms | 0.02446 blocks | 9.50 / 25.58 ms |
| 100-block final regression, acknowledgement watchdog enabled | 14,709 / 25 | 558 ms | 0.18610 blocks | 12.14 / 36.52 ms |

Both naturally reached an eight-block waypoint, entered HOLD, stayed within the position/speed limits for 20 ticks, and consumed FE. The 100-block test used a measured external supply through the normal FE capability (100,000 FE/tick cap). Mean/p95 includes fixture preparation and assembly work; maximum tick was about 520 ms for the 100-block case. These are short single-ship observations, not a 30-player capacity result.

Primary result files: `run-smoke-arrival/starbridge-smoke-result.json` and `run-smoke-100/starbridge-smoke-result.json`.

`run-smoke-100-final/starbridge-smoke-result.json` confirms the final lifecycle/acknowledgement implementation still flies: successful native acknowledgements, no retained error, natural HOLD for 20 ticks, final speed 0.04685 blocks/s and settling drift 0.01784 blocks. These measurements vary between runs and should not be presented as fixed performance guarantees.

The client also loaded the mod in Chinese, rendered the original core texture and the generated multi-deck cabin, and successfully assembled a separate 14,685-block ship in 440 ms. It exposed the need to park newly assembled ships; that behavior is now implemented. The flight HUD itself has not yet received complete interactive visual QA.

## Unresolved evidence

- With no connected observer, native bodies did not move even during the unpowered gravity baseline. Both the GameTest and ordinary dedicated-server reproductions are retained. Do not claim unattended/offline cargo flight works.
- The first 300×64×33 test generated **124,507 blocks / 25 block entities** in 31,787 ms and assembled them in **11,882 ms**. It did not crash, but the native force callback count remained zero and waypoint travel timed out. A roughly 12-second server stall is unacceptable as a normal multiplayer interaction. This result is a failure, not supported 300-block flight.
- The 300-block run reported 20 available Java processors and an 8,531,214,336-byte max heap. It used one client observer and a measured 200,000 FE/tick test supply. No multi-client load was simulated.
- A physics-acknowledgement watchdog is implemented. In `run-smoke-300-guarded` and `run-smoke-300-lifecycle`, the drive stopped after its initial bounded grace period with a retained error, instead of endlessly purchasing force leases. Strong callback retention and early server-start subscription were also tested; neither established successful 300-block flight. In the early-subscription run callbacks occurred before the large assembly, but no force application was acknowledged afterward. The root cause is still unresolved; GC and a simple distance-only explanation were not proven.

## Not yet established

For this 0.2 physical-flight prototype, crew walking and working during powered flight, whole-ship transfers at 100–300 blocks in length, 200/300-block successful physical flight, 10–30 simultaneous players, long-run tick budgets, moving life support, rotation control, obstacle avoidance and docking remain unverified. The November 21 test covers a parked 52-block ship crossing dimensions with two passengers. Galacticraft/addon content has not been ported.

月面徒步在双人专服落地后的同一存档副本中完成。单人继续出舱，服务端最后一次定期取样累计 628 格。工程师从相距 93 格的休息点打开图选中原船，实走 112 格，用六块圆石登船。停稳十刻时，原座椅碰撞面到脚底的间隙是零。原地牢入口仍待找到。[月面实测、分段与证据](lunar-surface-walk-verification.json)

The returning captain used personally gathered wood to build a 5 by 5 surface shelter in the same dedicated survival save. Both door halves, all 55 planks, the indoor chest, workbench, and stored supplies were verified from a frozen region after normal shutdown. The engineer was offline for this part. [Survival camp evidence](../qa/survival-expedition/surface-camp-verification.json)

在保持 GalaxySpace 原规则的月面，穿戴原装备的工程师尝试吃烤土豆，被提示需要氧气。另一次从相同休息点出发，用三份原脱水马铃薯罐头把饥饿值从 10 补到 16。中文客户端另行打开了出舱装备的「野外口粮」，看到了罐体和两个生马铃薯的工作台配方。[操作、截图及保存结果](lunar-rations-verification.json)

A Chinese survival client opened the original press setup from the workshop, switched the diagram on and off and returned to the same recipe. It then placed a real tin block on obsidian, installed its own crafted press and flipped the lever. The integrated server recorded the input gone and four original tin plates. After shutdown the plates were in the player inventory, the obsidian and press remained and the input position was air. The fixture supplied the initial materials. [Setup, screenshots, game and save evidence](press-operation-verification.json)

In the dedicated two-character campaign the returning engineer mined twelve raw iron, smelted it, crafted tools, and excavated a lit 52-step staircase. After gathering redstone from its lower branch, the engineer carried it back, made a piston and the original hand press at the workbench and put the press in the captain’s indoor chest. The frozen region contains the press, seven redstone and nine staircase torches. The isolated server used the published main JAR and the two corrected recipes in its world datapack. [Campaign checkpoint and original evidence](../qa/survival-expedition/survival-press-verification.json)

中文单人生存客户端在关闭作弊的主世界用预置材料制成舰桥和终端。从绑定后的星图点击「地表勘察」，记录脚下位置，返回后仍能打开刚选中的月球装备。空手开舰桥时，灰色按钮的提示说明须手持终端。请求地图后立即关掉舰桥，14 客户端刻后画面仍在游戏世界。停服存档里同一个终端保留正确的标记。[操作、画面及存档](helm-survey-verification.json)

月面搜索从前次存档连续进行两段。工程师在第二段走过 1,433 格，读取 25 次勘察图，排查两个地表候选，满血保存退出。尚未从坑沿看到原地牢砖。分段行程包含折返，不能用来推算新探索的面积。[月面搜索原始记录](lunar-surface-walk-verification.json)

同一名工程师在关闭作弊的中文单人副本中，从终端点进「坑沿观察」，界面显示距准星两格的天然月岩。之后在新版勘察图从 128 格缩小到 256 格，再逐步放大到 32 格，悬停时显示 Y 65。截图中 Y 61 和 Y 57 之间有坡沿亮线，相邻的两格 Y 63 没有。真客户端由测试程序操作。此段尚未观察到原地牢砖。较早的岩面观察用例在截图后遇到 Windows 测试文件占用，恢复记录已另行复核。[本轮操作、存档及截图像素](lunar-survey-detail-verification.json)

在另建的主世界试验台，关闭作弊的中文生存客户端依次对准露出的原砖、挡在另一块砖前的月面草皮、天空。界面分别显示原模组的「月球地牢砖块」、「月面草皮」以及空准星，前两次读数都是 3 格。远征副本 `transect-h` 随后保存了满血工程师和原船标记，仍待在野外发现入口。[两轮对照、截图及远征存档](lunar-rock-identification-verification.json)

中文客户端从船坞补给页打开四种原机装桶图，点开原输入口与输出口各自的工作台配方并返回。另一场非 OP 专服中，存档在反应器已产出 240 mB 后正常停服。原存档的独立副本恢复原机和玩家，以同一批气体产满一桶，玩家亲自加注原火箭。停服核对油量 1,000 / 4,500 mB 以及玩家背包的四个空桶。测试预置了机器、工作原料与未组装船体。[实际图形界面](bucket-transfer-verification.json) · [专服与存档](native-propellant-verification.json)

旧版已组装的原船重开后，船坞会显示发射准备。中文客户端看到的 1,000 / 4,500 mB、推力 30、自重 18，均与原火箭实体落盘读数一致。玩家还能点击示例并返回准备页。[界面与存档](packed-dock-verification.json)

On the ordinary two-player survival save the captain mined original Galacticraft tin ore, built an indoor furnace and smelted nine GC ingots. Manually placing one ingot in each of the nine workbench slots produced one original LibVulpes tin block. The legacy recipe-book selection had left the ingots in the inventory. The stopped world contains the tin block, press and lever in the same indoor chest. [Workbench and saved materials](../qa/survival-expedition/survival-tin-verification.json)

The client opened both layers of each original fuel machine, selected the reactor output and opened its matching workbench recipe. All 19 displayed positions were checked against the saved original controllers, joined structural materials, machine ports and old Forge registry. [Rendered assembly plans and factory comparison](machine-layout-verification.json).

A Chinese survival client clicked the tin block in the unpowered press diagram and saw nine ingot slots. After switching on the preview, the input slot was empty and the recipe button still opened the same nine slots. Back preserved the powered preview and then the selected workshop recipe. The client used prepared materials. Its saved world had cheats off. [Screenshot](images/materials/press-tin-icon.png) · [Controls, game logs and saved world](tin-recipe-route-verification.json)

The Chinese Forge Mods menu opened the flight setup screen with just the modern Starbridge JAR, with the full original pack, and with only the dock companion removed. The last case identified the dock alone and opened its download confirmation. A separate survival client crafted its slate and returned from both setup entries to the shipyard. [Inputs, screenshots and tested builds](flight-setup-verification.json)

在同一空背包专服存档中，工程师用营地熔炉炼铁，在工作台做出指南针，又把六份河沙烧成玻璃并制成 16 块玻璃板。10:15 正常保存后，营地箱中有一个指南针和这 16 块玻璃板，工程师还带着两根甘蔗。该检查点的航图终端尚未制成。[角色背包和营地箱存档](../qa/survival-expedition/survival-tin-verification.json)

首航终端的俯视图和侧视图现在可直接选择发射台、塔架和组装机，材料栏也可用键盘选择。无图形测试核对了两幅图的部件与边界。新增配方跳转、键盘输入、安装检查和返回原视图仍待真实客户端复测。[构建及测试范围](shipyard-blueprint-input.json)

同档工程师在上海时间 10:50:17 正常保存退出。存档中两株甘蔗上方仍是空气，营地箱有一枚指南针和 16 块玻璃板。同档首台终端的制作和开图仍待验收。[存档与原始日志](../qa/survival-expedition/survival-tin-verification.json)

在全扩展 Forge 专服上，两名无 OP 的模拟生存玩家使用不同舰桥验证了原图纸推进星图科技。Galacticraft 二级图纸让火星的阻挡条件由科技变成燃料，ExtraPlanets 四级图纸解锁 GalaxySpace 金星，十级图纸解锁开普勒 22b。另一位船主用副手的四级火箭校准了自己的舰桥。正常重启后，两个舰桥分别保留十级、四级和各自的船主。旧图纸变种、已换槽及越权输入未改变舰桥或物品。物品由专服测试提供，另在 GitHub 的独立测试机用发布包完成了关闭作弊的中文生存操作，退出后从存档读取了二级舰桥和原槽中的图纸。[远程界面记录](remote-menu-verification.json)。[专服数据与测试范围](navigation-calibration-verification.json) · [可离线复核的原存档片段](../qa/navigation-calibration/evidence/dedicated-calibration.zip)

工作站输入保护已用十个图形 QA 入口、六次 PowerShell 调用和四种 Gradle 任务组合复核。测试替身记录了配方与供电诊断的专服启动参数及正常停服。Gradle 仅执行临时项目里的文件写入任务。[输入保护验证](../qa/input-policy/verification.json)

2026-11-22，公开构建 `4ff3daf` 在 GitHub 托管中文单人生存客户端完成月球返航。船长用已配对的终端进入星图，点回原母港又选回附近泊位。首次降落因新放入的障碍遭拒，移除后再次确认，船长与七颗钻石落在原母港偏移 `(63, -37)` 的位置。着陆前后 89,434 到 77,434 FE，停服存档保留同一份收据。船、货物、药效及障碍由夹具准备。[六帧回放与证据范围](remote-home-port-verification.json) · [复核命令](../qa/home-berths/README.md)

GitHub 的 Ubuntu 专服在 `db84994` 的完整发行包上持续观测十个无 OP 生存连接 75.016 秒。三个预置固定舱分别长 100、200、300 格，均宽 8、高 4。一个客户端维持十条 Forge TCP 连接。60.028 秒窗口内十个账号一直在线并移动，三船巡航，1,208 刻折合 20.12 TPS，熔炉产出 407 块石头。正常停服后十人均满血留在对应舱内，三箱各有 3、5、7 颗钻石。连续 48 小时仍待专门验收。[人员位置、版本与测量](linux-fleet-verification.json) · [原始观测文件](evidence/linux-fleet/44990561659-1.zip)

云端运行 `44990561398` 在包含船体快照改动的 `db84994` 上完成一次原月球返航。中文生存船长在着陆仪遇障后再降落，预置小船及七颗钻石回港，航费扣除 12,000 FE。六张图和停服结果已回放，300 格船体的跨维耗时仍待测。[场景数据](hull-capture-verification.json) · [原始归档](evidence/remote-home-port/44990561398.zip)

在 300 格长的原船上，原高级火箭组装机分别拒绝服主禁止携带的箱子和原油箱。船坞指出各自的楼层和格子，拆除后重新扫描，停服存档保留允许的木桶、陷阱箱及炉内物品。托管中文生存客户端 44995223739 已切层、定位、旋转、拆箱和重扫。两张有箱子的画面都能看见完整准星，修好后准星消失；停服木桶保留七颗钻石。[原扫描、定位和存档](shipyard-forbidden-blocks.json)

独立 Linux 三舰长测的五项专项离线检查已通过，覆盖满员时长、连接身份、样本连续性、巡航进度、进程中断和本机启动拦截。JDK 17 已构建测试附属。截至 2026 年 11 月 22 日，真实 48 小时运行仍待独立主机。[构建与测试范围](../qa/linux-fleet/long-validation.json) · [独立主机操作](../qa/linux-fleet/README.md)

托管运行 `44991338272` 在 `9d91edf` 的原 Galacticraft 月球上，记录了单个程序操作的中文生存角色标记飞船、查看九组地形剖面并辨认天然月石。甲板、终端与装备预置，作弊关闭。8,200 刻后保存退出。路程读数包含纵向跳跃，最后 25 个采样点的平面坐标相同。触及原地牢砖的验收失败，角色没有击败首领或取得钥匙。[结果与位置范围](hosted-lunar-field-verification.json) · [四张截图、剖面及行走轨迹](evidence/lunar-field/44991338272-1.zip)

2026 年 11 月 22 日，远端两套独立渲染客户端从空背包起步。专服分别记录每人合成 20 块白桦木板、1 个工作台、8 根木棍、1 把木镐，与停服后的个人合成统计完全一致。船长带着 19 块圆石，工程师带着 14 块，两人均满血。两套客户端的十步操作、正常退出和专服停服存档均已回放核实。[双人生存记录](hosted-survival-pair-verification.json)

同档续档 `45030714868` 读到船长第 75 步和工程师第 39 步。船长重做工台、木镐与木斧，工程师的等待点比实地高一格。测试未完成原发射台，正常关服的世界可以继续。新路径按实地高度等候，采木卡住时会另找可触及的木头。[原作业、坐标和关服证据](hosted-survival-yard-verification.json)

另一份有完整空背包起点的原营地存档，在 `45033038360` 走通甘蔗生长、制纸、制作首台航图终端和三处界面。工程师用实际右键打开自制终端，点安装检查、俯视图和侧视图，两人正常关服，游标为 299 与 700。关服档有工程师的终端。随后 `45036721941` 同档到 309/712，工程师做出原座椅。关服档显示两人死亡后背包为空，原发射台与座椅未放置。[两段操作记录和关服结果](hosted-survival-yard-verification.json)

300 × 19 × 8 原船在零客户端专服从主世界实际传送到 Galacticraft 月球。第一次选泊位、读取、转移并核对船体共 2.174 秒，原生传送占 0.563 秒。同一艘 182 号船的 19,522 个方块状态、4,530 个机器位置和 28 份物品槽逐项对齐，离港船位已清空。计时不含船员、扣费、磁盘落盘与客户端交付。[阶段耗时](hull-capture-verification.json) · [停服原区块](evidence/hull-capture/wide-transfer-worlds.zip)

五个独立的纯专服进程从同一艘 300 格原船的存档出发。只等待到第 289 刻时，离港读取用了 978 毫秒。分批加载 40 个源区块后，另一次读取用了 84 毫秒。临走前挪槽的 17 颗钻石与两端存档逐项对齐。详见[原区块预读对照](source-chunk-preload-verification.json)。

托管运行 `44993373915` 在原月球走过 968.63 格平面路程，最远离船 311.90 格。15 次观察距离各自选定的坑沿均不足 2.60 格。四张截图里有三类实测剖面和天然月岩，角色满血保存。服务端没有原地牢砖交互、首领或钥匙事件。[轨迹、剖面和事件](evidence/lunar-field/44993373915-1.zip) · [实测数据](hosted-lunar-field-verification.json)

舰桥的船员航行仪表和邻船雷达已通过 JDK 17 构建。单元检查覆盖后方航迹、相对速度及换序或丢失信号后的锁定。云端验收会分别使用实际的双客户端船员和预置雷达目标。实际图形检查结果以对应的运行归档为准。

在远端专服 `44995223785` 中，非船主工程师亲自打开舰桥仪表，看到船长从巡航切到手动再恢复，随后从熔炉取了一个铁锭。两份生存角色存档、三帧仪表和熔炉截图均已核对。两人由程序操作，船体与材料由专服预置。[实测范围与原始归档](crew-display-verification.json) · [船员的中文界面](images/crew-instruments/under-way.png)

纯专服用两名模拟船长从同一个服务端刻请求两艘 300 × 19 × 8 船降到原月球不同泊位。关服后每艘均保留 19,522 个船体方块、4,530 个方块实体、28 份库存、自己的船长和一笔 12,000 FE 的收费。同刻两次原生组装约 1.84 秒，之后分两刻移交。第二处冷泊位规划约 1.40 秒。这轮直接调用着陆交接入口。[双舰实测和存档](parallel-wide-approach-verification.json)

2026 年 11 月 23 日，两名模拟生存船长经正常服务端勘测和确认，分别将两艘 300 格船落到原月球。两艘在第 471 刻确认，第 699 和 700 刻分开组装，各用 0.86 和 0.97 秒，分别保留 40 个地表区块。关服复核通过，两艘各保留完整船体、28 份库存、一位船长和一次 12,000 FE 收费。本次为零客户端专服，双客户端界面并发仍待验收。[计时及关服证据](parallel-wide-approach-verification.json)

同一原船在另外两次独立专服复测中，两舰各有 54 刻同时预载物理存储，两次原生跨维交接仍分开执行。以确认刻为起点，后一次交接由第 319 刻提前至第 290 和 292 刻。后一次原生交接的实际耗时从 492 毫秒上升到 963 和 1,041 毫秒。两次均从关服档查到完整船与货物。[交接计时与顺序](parallel-wide-approach-verification.json)

确认泊位后的 40 个地表区块现在会保留到现有泊位预约结束。300 格原船用正常服务端动作确认，本轮测得原船装配约 1.00 秒，最终泊位检查 41 毫秒，跨维入口 563 毫秒。关服后船员、原船方块、库存和收费全数核对通过。[原始计时和运行证据](prepared-approach-verification.json)

月面续档 `45040178121` 保存了原地牢走廊中的角色，生命 7.84，带两把原钥匙和 23 块熟牛肉。`71ae8c8` 的云端渲染客户端 `45041631565` 同档继续，角色食用随身补给后以 16.07 生命正常保存，仍有两把钥匙。`38b8b4f` 的云端同档运行 `45043762741` 复核角色从普通箱盖走下，新增约 886 格地牢行程，两把钥匙和 16.07 生命在关服档中保留。开原箱、装货和同船返航仍未通过。[续档证据](continued-lunar-field-verification.json)

双人原营地续档 `45058440034` 从 `45053892915` 正常接续。船长用原配方合成九块发射台，关服区块确认两块已铺在崖边，另七块在船长背包。工程师的终端和原座椅仍在营地箱。两端和专服均正常退出，游标为 338 和 719。剩余边缘格改从原档有地面的岸边操作，房舍与已完成的订单保持原样。[关服方块、回放与归档](hosted-survival-yard-verification.json)

月球续档 `45060947361` 从原锁箱档继续。角色在真实客户端吃随身食物并沿原地牢返回井口，关服生命和饥饿均为 20，背包有一张原星际图纸和四把原钥匙。原档区块确认角色停在一根独立圆石柱上，距同高北岸七格。该轮尚未装船返航，原刷怪器仍记为未击败。[存档和运行证据](continued-lunar-field-verification.json)

2026-11-23，云端 `45064227784` 用关闭作弊的中文生存客户端从航图终端点开跟踪芯片和钛板。精密装配机批次为 900 刻、50 RF/刻，轧机批次为 300 刻、20 RF/刻。两张中文截图、返回按钮记录和加载包摘要均已核对。最早一轮漏装高级火箭和 LibVulpes，停在安装页，后续用例加入了两项依赖。专服另读到精密装配机三层、轧机两层，包括要留空的原格。[配方与原结构观测](original-machine-recipes-verification.json)

云端 `45065118434` 从配方页实际点击打开三层精密装配机和两层轧机，回到原配方及导航电脑。截图发现返回按钮仍写「返回制油」，材料入口已改为「返回配方」。零玩家专服另读到 5×5×5 的原电弧炉、105 个结构格、铁锭与木炭加工钢以及从金红石矿加工钛的配方。[截图和原始数据](original-machine-recipes-verification.json)

中文云端 `45065889946` 已完成跟踪芯片、钛板和钛锭三条材料跳转，打开精密装配机、轧机与五层电弧炉后逐级回到导航电脑。实际点击「原机器配方」从普通钛锭页切到金红石矿加工，三个结构页均显示「返回配方」。复核了六张观测截图、发行主包和退出存档记录。[完整图形路径](original-machine-recipes-verification.json)

月球返程 `45064001712` 从井口补桥，在原地表走回已登记的船边，生命和饥饿为满值。原档仍有原星际图纸。角色停在固定船舱旁，未把图纸装入船箱。回放定位到登船检测漏掉固定舱以及走路先停在船外，后续从此处接续真实上船操作。[同档证据](continued-lunar-field-verification.json)

双人原营地 `45063266054` 的关服区块确认九块原发射台都已铺好。两人都在普通死亡界面复活，工程师的原座椅和终端仍在营地箱。续档保留 347 和 720 的订单游标，在白天从营地取回座椅再装上发射台。[双人存档核验](hosted-survival-yard-verification.json)

用原控制器实际检查了材料界面的三种摆法。零玩家专服按图摆放精密装配机、轧机和电弧炉，三个原控制器均报告结构完成。正常关服后从原方块实体读回 `completeStructure=1`。方块由测试提供，补料和操作仍由双人生存路线单独核验。[原结构诊断和关服结果](original-machine-recipes-verification.json)

无钥匙复测 `45066536466` 正常停在原地牢，生命 15.45，饥饿 16，未遇原首领。原地盘回放只用角色已有脚印，回到已走过的走廊需 162 个路点。接续从同一关服档起步。[无钥匙存档证据](continued-lunar-field-verification.json)

双人原营地 `45068118045` 从 `45063266054` 的关服档接续。工程师等到白天，从原营地箱取回座椅和终端，将座椅装在中央。两个普通生存客户端和专服正常退出，两人满血。独立回放核对原订单前缀、游标 347 和 728，以及关服区块内的九块原发射台和原座椅。工程师仍带着原终端。同档还需塔架、组装机、加注与起飞。[双人关服证据](hosted-survival-yard-verification.json)

月球续档 `45068120877` 记录了角色对原骷髅首领的攻击和一把原钥匙的拾取。原档中的箱子 `(394,25,-60)` 从上锁、空箱变为已解锁、十四组原物品。关服时角色满血，背包无钥匙。旧测试只记录现代死亡事件，并在钥匙消耗后停止尝试开箱。现已在测试代码里补记原首领掉落阶段及钥匙实体，并在核对钥匙消耗和解锁后继续使用同一箱子。JDK 17 编译和本地离线回放通过。击杀归属、开箱和装货仍需远端复测。[原区块和拾取记录](continued-lunar-field-verification.json)

`45067272621` 的月面续档在登记固定舱记录带原图纸的玩家登船。独立读档确认玩家满血、图纸在背包，原船货箱还只有三枚原有紫水晶碎片，船体仍在月球且有 90,000 FE。旧用例停在装货步骤。复测使用登记舰桥旁的货箱，记录玩家触及的面、实际容器和转移图纸的物品槽。[关服船体和玩家](continued-lunar-field-verification.json)

月球 `45070451400` 从登船关服档续跑。中文生存客户端在 1.53 格外右击实际货箱南面，把原星际图纸从物品槽移入货箱，再用游戏内航线回到母港。关服档独立回放核对同一船号、乘员、收费票据和货箱。图纸 `LegacyMeta:1` 与三枚原有紫水晶碎片都在，返航扣费 12,000 FE，乘员满血。总验收仍缺本次击杀首领及关联钥匙，这些断言在同一场测试未通过。[关服档与实际操作](continued-lunar-field-verification.json)

`45071397550` 的中文生存客户端从终端打开导航电脑工作台配方。预置一块正确型号、三块错误型号的原电路和两份红石。界面显示背包可填 3/9 格，独立读图核对三个青色加号和六个橙色叉号。原精密装配机、轧机和电弧炉的配方和结构也能逐级打开，再返回原配方。[渲染截图](images/materials/guidance-stock.png) · [运行与加载证据](original-machine-recipes-verification.json)

从零钥匙的月面续档 `45069717679` 记录了原骷髅首领的死亡阶段、同一个钥匙实体的实际拾取、消耗钥匙解锁原箱以及第二次右击打开容器。玩家取出原图纸并返回井口，以满血关服。旧测试在此只考虑快捷栏里的一块圆石，背包还有 129 块已挖的原月面砖。观察客户端已改用随身原砖尝试补桥，下一段继续装货和返港。[逐事件与关服证据](continued-lunar-field-verification.json)

无客户端的原包专服以实际配方管理器核对，四块原锡板、铁杆和两份红石合成四枚原电池，电池和熔炉合成一台原燃煤发电机。三块锡板和错误锡板变种两种对照均无产物。专服正常保存。此结果验证原配方，双人续档的采矿、压板和工作台取件另有场景。[原配方、安装与关服记录](../qa/survival-expedition/generator-power-verification.json)

`45072727712` 完成同档原月球首领至返港的验收。它从刚击败原首领并取出图纸的 `45069717679` 关服档接续，原井口六格空隙落盘为实际铺下的原月面砖。玩家在船上实际右击货箱、把图纸从背包转入货箱，再按正常界面返港。独立重读归档核对同船号、原图纸、出发货物、满血生存角色、结清的跨维航程和 12,000 FE 扣费。这条路线使用预置开局飞船和装备。双人空背包造出飞船、升空并完成全程继续单独验收。[运行、事件与关服原件](continued-lunar-field-verification.json)

`45070006663` 的普通双人生存续档保留九块原发射台和原座椅，船长合成了 32 块橡木板和八根木棍。两人满血正常退出，工程师仍有终端。关服地形确认工作台东侧的目标站位脚下为空，两个客户端一直尝试到达该格。已改用实地有地面的西侧站位，并验证原游标 353/729 前缀完整保留。[存档和订单](hosted-survival-yard-verification.json)

独立 Forge 1.20.1 专服已读取并执行原塔架、组装机和舰桥的实际工作台配方。每格塔架用七根原钢杆，示例船坞的六格需要四十二根。材料页按背包已有成品和每批产量显示尚需制作的批数。配方结果来自服务端格子，中文托管 `45077318198` 用带两格成品的生存角色确认材料页显示余四批，并从车间打开电弧炉配方和五层结构。电弧炉控制器配方需要四块下界砖物品。启动用的控制电路也可从工作台做出。三锭钢可制四根钢杆，从零做齐六格塔架需要十一批钢杆，共三十三锭钢。车间页新增电弧炉、轧机和精密装配机的图标，点进配方即可打开原结构。[配方与原始结果](original-shipyard-recipe-verification.json)

无客户端专服把一块煤放入原燃煤发电机，发电机紧贴电弧炉顶部的原能量口。用实际铁锭和木炭运行 4,380 个服务端刻后，输出口第四格产出一枚原钢锭。正常关服的区块也保留了对应物品。测试附属预摆机器并为所在区块保持活动。[产物、输出槽和关服记录](original-shipyard-recipe-verification.json)

中文生存客户端 `45078887349` 已从车间电弧炉配方翻到第五层，点击供电口查看煤、发电机和能量口图示。关作弊运行使用构建 `45078892836`。[客户端供电图](images/materials/machine-arc-coal-power.png)

2026-11-23 的纯专服复测在同一服务端刻确认两艘 300 格原船的月球着陆，各船装配分刻完成，耗时约 892 和 1,002 毫秒。正常关服后独立核对每艘 19,522 个非空气方块、两名模拟船长、两批货物和各自的 12,000 FE 票据。日志仍报告了区块等候超时和落后。[原始计时与关服复查](parallel-wide-approach-verification.json)

正常跨维时，恢复方块实体的日志从累计 4,950 条逐格记录改为两条汇总。相同无界面双舰场景再次落盘两艘原船、对应货物和独立收费。逐格数据仍可用 DEBUG 日志查看。飞船原生装配的停顿仍需独立测量。[前后对照与关服复核](parallel-wide-approach-verification.json)

无客户端专服确认原小型压板器的一块金矿出两份金粉，一块原铜矿出两份铜粉。材料页从电路的输入接到原机配方和红石操作图。托管中文客户端 `45081398344` 已打开这个入口并确认一矿两粉的显示。[原配方](original-shipyard-recipe-verification.json)

日志汇总版在两个中文生存客户端完成两处 300 格原船的登月交接。关服回放核对了实际地图、两船存档、船员存活、货物及各自的收据。两次原生装配约为 2.72 和 3.06 秒，分别占一刻。[托管工作与独立回放](parallel-wide-approach-verification.json)

双人生存托管 `45082204741` 从 `45073999326` 续档，关服后独立核对两个玩家的订单前缀、库存、原发射台、原座椅和倒模坑。船长在干岸取得一桶水，停服仍有一只空桶。游标为 389/745。铸造黑曜石留到下一次续档。[原档和回放](hosted-survival-yard-verification.json)

`45124240202` 的双 300 格原船均在原月球着陆。独立回放核对两艘各 20,103 个方块、船首船尾货物及各一笔 12,000 FE 收费。两次单刻装配用时 3.75 和 5.21 秒。243 个原生装配栈样本中，107 个经过 VS 放置船体模板，39 个经过原地置换屏障方块，34 个经过移除原方块。该双舰场景未采到 Retrofit 方块实体列表搜索。[关服和采样证据](parallel-wide-approach-verification.json)

细分计时的托管运行 `45126106107` 再次验证两艘原船的着陆、货物和收据。两次模板放置分别耗时 3.79 和 4.96 秒，各发出 663,127 次区块请求。嵌套请求累计耗时 3.12 和 4.45 秒。该数据含观测开销，区块查询次数包含缓存命中。[关服和分段计时](parallel-wide-approach-verification.json)

`45128986238` 使用组装期间的区块查询复用再次完成相同双舰场景。独立回放核对原月球两艘船、货物与收费。两次单刻组装用时 4.99 和 5.58 秒，服务端复用了 11,628 / 11,842 和 18,665 / 18,898 次 FULL 区块请求。两轮运行使用不同的托管 runner，仍有数秒停顿需要处理。[关服证据与原始日志](parallel-wide-approach-verification.json)

`45130893428` 两艘船通过关服复核。模板放置的区块查询内，等待区块并处理相关任务的代码分别占了约 1.70 和 2.67 秒。两次均进入该代码 3,381 次。下一轮使用已知的两个测试存储区做预加载对照。[双舰原值](parallel-wide-approach-verification.json)

Forge 1.20.1 无界面专服的金矿掉落探针读到普通铁镐掉原金，带精准采集的同种镐掉完整金矿石。原小型压板器配方接受后者。托管 `45082405797` 通过工作台配方合并后的中文机器配方流程，压板器两张证据图因同一刻截图而相同，需分刻重测拉杆切换。[原配方和运行数据](original-shipyard-recipe-verification.json)

双人 `45083644488` 从取水后的 `45082204741` 同档续跑。船长站在干台装一桶熔岩，在自摆的圆石坑中用水铸成黑曜石，再收回水桶。正常关服，独立回放确认原发射台、原座椅和实际黑曜石，游标为 397/746。[关服档与回放](hosted-survival-yard-verification.json)

中文托管 `45084134486` 从原电弧炉五层图点耐火砖，实际画面显示背包 17、结构需 81、还需四批。压板器通电前后也已分开渲染，画面分别显示精准采集说明和两份金粉。此构建的返回按钮仍写「返回造船图」，后续已改为「返回机器结构」。[配方画面与来源](original-shipyard-recipe-verification.json)

中文托管 `45084646456` 从电弧炉隔热砖配方点开抗火和力量药水，沿粗制药水查看下界疣与水瓶。自动生存客户端实际点击这些入口并保存三张不同的游戏截图。此段验证的是配方指引，实际采料和酿造要在同一双人档继续。[酿造图与运行结果](original-shipyard-recipe-verification.json)

`45085460795` 的中文生存客户端重新走过三种药水和原耐火砖用量，用新按钮回到原机器结构。无界面专服另确认锡块被真实红石信号消耗，停止后的实体区块里有四块原锡板，变种是 5。[运行证据](original-shipyard-recipe-verification.json)

托管 `45086664065` 的中文生存客户端在粗制药水页点出水瓶，实际打开空玻璃瓶的工作台配方，并核对玻璃材料。图形步骤已经过客户端操作核对。玩家装瓶实物仍待原双人档的后续阶段。[截图和实际操作](original-shipyard-recipe-verification.json)

`45084490472` 双人续档完成原压板器安装并实际通电。关服查到锡块被消耗，原压板器和拉杆仍在。两人先后被幻翼击杀，回放未查到四块锡板进入工程师背包。本次停在游标 397/758，保留完整上一个安全档复测。

`45088801543` 双人同档复测通过。两人正常睡觉，两角色日志保留了各自的操作。工程师实际装好并通电启动原压板器，原服务端记录掉落四块锡板，关服档也保存了这四块变种为 5 的锡板。独立回放核对上次订单前缀与原营地，游标 401/764。[同档证据](hosted-survival-yard-verification.json)

`45089806264` 正常关服，船长制作铁镐并采红石，途中死于熔岩。工程师带原锡板、原铁杆和工作台自制熔炉停服，尚未做出电池和发电机。两人游标 417/776。回到空背包远征的原完好压板档改用已读档确认干燥的矿点。[失败档及续档](hosted-survival-yard-verification.json)

`45096760436` 用 GitHub 托管 Linux 上的两名 Forge 生存客户端从 `45088801543` 正常续档并关服。船长到达 `(-124,-16,-85)` 的干地，挖掉 `(-124,-16,-86)` 的红石并拾取，返程在 `(-120.30,-3,-90.51)` 被骷髅射杀。工程师保存了锡板、原铁杆和自制熔炉。独立回放核对两名角色的订单游标 `415/776` 及原营地，未能在营地交付红石，也未制作电池或发电机。[双人关服证据](hosted-survival-yard-verification.json)

`45109840580` 从同一完好的 `45088801543` 续档通过。船长从同一干地矿点采回红石并通过原营地箱交付。工程师实际手摆原配方做出四枚电池，再用其中一枚和自己制作的熔炉合成原燃煤发电机。关服游标 `422/782`，工程师背包保留三枚电池和一台发电机。船长日志中没有触发新增的远距离举盾动作。`45112975556` 已从此档续跑 `surface-metals`。[原始日志和背包索引](hosted-survival-yard-verification.json)

`45116338133` 在 GitHub 托管 Linux 的全原包纯专服核对电弧炉控制器的原工作台配方。变种 3 控制电路需要四份铜粉，变种 4 用户界面电路需要四份金粉，两种电路均可在建炉前制作。铜矿可在原小型压板器压粉。日志确认服务器正常关服，全程零客户端。此结果用于准备双人同档制作控制器。[报告和原始文件摘要](original-shipyard-recipe-verification.json)

`45112975556` 的双人采矿阶段未通过。工程师完成备料并保留原发电机，船长的寻路器结束了采钛任务，测试角色没有重启采矿。关服档保留两人和原营地，游标 `424/788`。续档保留已完成的操作，改从存档内已核对的干地接近钛矿，并补上寻路取消后的重试。[关服记录](hosted-survival-yard-verification.json)

`45120790242` 的中文生存客户端从控制电路点进原压板器。携带三块星际铜矿和十一块锡矿时，界面首先选中星际铜矿并显示库存 3。实际点选 LibVulpes 铜矿再切回，通电图显示两份铜粉。上游原注册表与截图确认星际铜矿变种 5 和 LibVulpes 铜系列变种 4，早期测试输出把它们写成了铝。两张截图使用关闭作弊的客户端。双人同档操作原机器仍待实测。[画面和运行数据](original-shipyard-recipe-verification.json)

`45123123956` 用更正变种名称后的构建重新运行了中文生存客户端。两次切换原料均成功，三块星际铜矿与十一块锡矿在同一背包中时显示铜矿库存 3，通电示意为两个铜粉。成品包记录与客户端实际加载的主包哈希一致，两幅界面截图已核对。[复验数据](original-shipyard-recipe-verification.json)

`45118019766` 从已在地下的档前往远处地表路标时超时。船长关服仍在 Y=28，两个游标保留 `424/788`。独立回放确认正常关服及背包保留。接续改用采矿前已完成原发电机的 `45109840580`。新路线在营地附近以正常挖掘逐格造三个干燥阶梯，读档核对十四格原变种 8 矿石，需实测采集与返程。[关服证据](hosted-survival-yard-verification.json)

`45122980408` 双人采矿未完成。船长挖完第一条浅阶梯，在首次开采金红石时停在游标 455，关服保留铁镐及装备。工程师完成备料并回营，游标 788。新订单从同一个关服档接续，先回已走通过的红石洞采八颗钻石，制钻石镐后回原阶梯。[双人关服记录](hosted-survival-yard-verification.json)

`45128529365` 的托管纯专服确认原金红石变种 8 带钻石镐采集标签，铁镐不满足要求。钻石镐对应的实际掉落表为一块变种 8 原矿。终端材料页已加可点选的钻石镐图标，托管中文生存客户端 `45129601885` 实际点开钻石镐并看到了钻石和木棍的工作台插槽，再返回钛锭配方。[专服证据](original-shipyard-recipe-verification.json)

`45131472890` 的中文生存客户端从原压板器点金矿石，查看精准采集指引，点附魔台阅读工作台原料，再返回通电示意。界面同时提供铁砧配方入口。具体附魔和原矿加工需双人同档进一步验收。[界面证据](original-shipyard-recipe-verification.json)

`45132797267` 预加载了两处已知测试船位。写入前独立核对每处 40 个区块均就绪，实际组装 1.41 和 0.91 秒，落地后的原船、货物和费用通过关服复核。正常着陆流程的动态预分配另测。[固定场景数据](parallel-wide-approach-verification.json)

`45128534295` 从之前的浅阶梯成功返回地面并挖到钻石旁边的干通道。船长在挖两格挡路的原包矿石时卡住，关服保留双人进度 `481/788`。`45135020671` 改从同档中可由铁镐挖掘的深板岩旁路继续。[关服证据](hosted-survival-yard-verification.json)

`45135020671` 双人同档的采矿验收通过。船长从已挖矿道旁的深板岩绕开原矿，用八颗实采钻石制作一把钻石镐，带回十四块变种 8 原金红石及五颗钻石。工程师保留实际制造的原燃煤发电机。独立复核关服世界和双人游标 `649/788`，下界门备料从这个档继续。[续档证据](hosted-survival-yard-verification.json)

`45140743415` 未通过两艘 300 格船的动态船位预加载验证。两处预留均有 88/88 区块就绪，两个模板的实际写入范围均有 40/40 区块就绪，模板写入分别用时约 403 和 251 毫秒。写入后的船芯查询要求生成额外区块，主世界含水层抛出数组越界，工程师死亡且专服关停失败。动态预留仅在隔离测试开启，船芯查询改用实际模板网格和已加载区块，等待重新运行。[原始数据](parallel-wide-approach-verification.json)

`45136974051` 下界门备料未通过。船长完成黑曜石和燧石采集后在返程掉进岩浆。独立回放确认船长游标 657、背包为空，工程师游标 788，服务器正常保存。续跑使用仍保留钻石镐和原矿的 `45135020671` 存档。[续档数据](hosted-survival-yard-verification.json)

`45152365961` 普通双舰着陆与独立关服回放通过。两名中文客户端均以无作弊、非管理员生存身份确认着陆。两艘原船各保留 20,103 格、原货物和船员，各只扣一次 12,000 FE。模板坐标修复后两次单刻组装约 2.96 和 3.19 秒。`45152359175` 动态预加载仍未通过。两艘都在各自预留船位完成原生组装与船芯定位，约 1.12 和 0.84 秒，工程师留在主世界原舱位置后坠亡。隔离试验现将主世界船位区块维持到泊位租期结束，同时记录 VS 是否已载入新船。[两次原始结果](parallel-wide-approach-verification.json)

本机两次纯专服启动验收了空船位的取消与重启。取消时已有四个区块就绪，VS 删除了临时空船。另一条空船位登记留到重启，VS 未把这艘空船序列化。Starbridge 在重启后清理登记，能为同一个船芯再次分配并取消船位。关服回放保留原实体船，最后的临时登记列表为空。此过程无玩家，由测试夹具从实际船位分配入口运行。[关服数据](parallel-wide-approach-verification.json)

`45553030024` 延长预留区块票据后，两艘原船的模板和船芯均已写入，但 VS 始终未加载对应船，工程师仍在主世界坠亡。VS 2.4.11 核心按质量清理空船。新实现从分配器副本查看接下来的船位，并在正式组装时交给 VS 原生创建船。纯专服两次关服回放确认预热和取消没有推进真实分配器，没有新增 VS 船记录，重启时清除了旧格式的船位登记。双客户端仍须复测。[证据](parallel-wide-approach-verification.json)

`45549555451` 双人生存续档保留 651/788 的游标。船长走到已核对的砂砾位置，拾得砂砾后停在刚挖掉的格内，自动操作未能放回砂砾。关服回放保留钻石镐、五颗钻石和原金红石。续档只修改尚未完成的指令，让角色退回岸上再放砂砾。[关服数据](hosted-survival-yard-verification.json)

`45554532430` 的预测预热通过中文双客户端和独立关服审计。两艘 300 × 19 × 8 格原船的实际模板落在预测的位置，各有 40/40 个区块准备好。每次整段原生组装约 1.74 秒和 1.02 秒，两艘均保留 20,103 格、原机器和货物，船员活着到达原月球，各只扣一次 12,000 FE。专服仍可看到组装停顿。预热已接入 VS 2.4.11 的默认着陆路径，等待同场景重跑。[关服数据](parallel-wide-approach-verification.json)

`45554949807` 在 Forge 的启动画面初始化 OpenGL 时超时，船长未登录，也未开始执行续档操作。证据包含早期加载日志。托管生存客户端关闭独立启动画面，仍用其专用 Xvfb 渲染游戏，续档继续使用 `45549555451`。[运行记录](hosted-survival-yard-verification.json)

`45555582577` 用默认服务端配置完成两艘原船的同刻确认、双方独立落地及关服回放。两处预测位置均命中，模板所需区块均已就绪。组装分别占用约 1.29 和 0.98 秒。JFR 的 188 个组装样本中，78 个在模板写入，76 个在清除旧舱方块的两次原生遍历。下一轮优化按这两个实际耗时段验证。默认配置的取消和重启清理也在两次零玩家纯专服中通过。[实测数据](parallel-wide-approach-verification.json)

大船性能观察器分别测量了原舱的占位方块替换和随后的清空。在两名模拟玩家的独立本机专服里，两次清除共用约 285 和 167 毫秒，落地后关服核对通过。此处的纯专服结果用来校验测量，待实客户端给出相同指标。[原始证据](parallel-wide-approach-verification.json)

`45557050030` 的真实双客户端运行测得原舱清除约 576 和 531 毫秒，随后新舱模板写入约 687 和 347 毫秒。两船通过关服后的原船、货物、收费和船员复核。区块顺序试验使用同一组场景和测量入口。[原始数据](parallel-wide-approach-verification.json)

`45558009076` 按源区块排列方块的对照通过着陆和关服审计。原舱清除分别用时 672 和 514 毫秒，较同场景基线有增有减。总组装约 1.34 和 0.89 秒，未显示稳定收益，保留原组装顺序。[对照数据](parallel-wide-approach-verification.json)

`45560919199` 单人中文客户端用实际着陆仪点击确认。夹具在所选净空泊位排空能源，界面显示储备不足的处理方法，仍选择偏移 `63, -37` 的泊位。夹具恢复能源后，玩家再次确认并载七颗钻石返回主世界。实际停服存档保留收费凭据，只扣一次 12,000 FE。[画面及存档核对](remote-home-port-verification.json)

`45556248559` 从带砂砾的同档进服后仍停在取燧石，船长被幻翼击杀。关服复核 651/788，船长背包为空，保留原完好档作为续档来源。新测试先把砂砾带到营地边的平地，站稳后再重复挖掘。[生存证据](hosted-survival-yard-verification.json)

`45560243493` 单独跑原砂砾坡的打火石阶段仍失败。船长在该处被幻翼击杀，游标停在 651，读档确认背包为空。`45561857436` 继续使用已有砂砾及装备的原档。黑曜石备料阶段已用关服世界核对采矿路线的 52 个支撑点与 26 个待挖格，客户端尚待验证。[同档记录](hosted-survival-yard-verification.json)

`45561857436` 在原营地外的砂砾阶段未通过。关服统计记录三次实际放置、三次开挖、两次拾到砂砾，未拾到新增燧石。随后船长在屋外被幻翼击杀，游标停在 654。续档从仍有装备的原存档回到原小屋补地板，在屋顶下取燧石，并记录每次放置、挖掘和拾取。[同档数据](hosted-survival-yard-verification.json)

`45564226863` 的托管专服扩容诊断通过。同一 JVM 连续保留原有连接并加到 10、20、30 个，每档满员移动两分钟。回放八个观测窗口，确认三艘原航线持续前进、机器运作、手中货物及停服账号位置。最慢的一刻约 663 毫秒，最慢的整分钟约 20 TPS。托管夹具实际读取三箱货物和 30 个玩家存档。正式 48 小时验收仍需可独立长跑的测试机。[扩容数据](linux-fleet-verification.json)

`45566571692` 的中文着陆仪实际显示 `0 / 12000 FE` 和空储备表。补能后从原泊位继续回港，关服确认收费和七颗钻石。[画面与关服结果](remote-home-port-verification.json)

`45565421721` 已从原双人存档补好小屋地板，船长带着砂砾和原矿保存。放置时脚所在的格子正确，但玩家碰撞箱仍压着相邻砂砾格，阶段停在 656。修正后从同档继续。[关服数据](hosted-survival-yard-verification.json)

`45568023631` 同档打火石阶段通过。船长在原小屋收取实际挖出的燧石，用工作台合成一把打火石，并保留原钻石镐和矿材。独立回放确认合成事件和双人关服游标 660/788。黑曜石备料 `45570141661` 从这份存档续跑。[双人证据](hosted-survival-yard-verification.json)

`45557137256` 在 Forge 47.4.28 上复验十连接连续两小时。它使用 `912daef` 的构建，十条 TCP 连接共享一个渲染进程。独立回放确认同一专服的 120 个完整分钟窗口均满员且所有身份有移动，最慢一分钟约 20 TPS，最慢一刻约 612 毫秒。托管关服审计记录了十名生存角色、三箱各 3、5、7 颗钻石和空 OP 列表。20 人和 30 人的长测仍待进行。[实测数据](linux-fleet-verification.json) · [原始窗口和关服审计](evidence/linux-fleet/45557137256-1.zip)

`45575288297` 的 Forge 47.4.28 中文生存客户端通过下界材料和讲台配方检查。玩家从粗制药水点下界疣，打开打火石配方，返回后继续原酿造路线。金矿指引中的讲台图标也能实际打开并返回。独立核对了结果和三张原始截图。[客户端证据](evidence/original-survival-pair/45575288297-recipes.zip)

`45570141661` 的双人同档黑曜石备料失败。船长到达北岸，自动采矿随后跑入其他洞道，船长在关服前已丢失钻石镐和打火石。保留前一份完好关服档 `45568023631`，改在已核对的实心底面逐格开采和拾取。脚本已编译，实际开采待续档。[关服记录及日志](evidence/original-survival-pair/45570141661-excerpt.zip)

`45576943202` 在同档保留了钻石镐、打火石和原矿。船长到达北岸，触发骷髅防御后一直停在进浅水的站位指令。关服回放游标为 742/788，船长仍有 7.5 生命值。接该档复跑，普通玩家先用背包圆石铺踏板。[关服结果与动作日志](evidence/original-survival-pair/45576943202-excerpt.zip)

`45583594592` 的双人存档完成六块圆石步道，并挖掉了矿面第一块黑曜石。独立读取关服实体文件确认掉落物仍在原矿格，距离船长脚下低两格。船长有 7.5 生命值，保留原钻石镐和打火石。续档先下到原矿格拾取，再经相邻台阶回圆石步道。[同档数据](hosted-survival-yard-verification.json)

`45602088144` 用 Forge 47.4.28、Retrofit 与完整原包及 JEI 15.75.0.239 启动了中文客户端。客户端到达标题画面，在新建的创造世界使用实际绑定的物品栏键。高级火箭、Galacticraft、ExtraPlanets 和 GalaxySpace 在创造栏与 JEI 的物品列表中均有可见物品，客户机正常关服。[原始画面与结果](original-inventory-verification.json)

`45608106355` 续档时下到了原矿格，未拾到先前的掉落物。回到采掘前的同一关服档后，`45611735926` 的船长拾到前两块黑曜石，第三块掉在步道下两格，关服时仍在矿坑内。后续逐格下降到新掉落物，并用较低的圆石步道开采第二排。[关服数据](hosted-survival-yard-verification.json)

用户测试实例中安装的 `v0.3.0-pre.1` 两个原文件也在本机的独立纯专服通过了加载核对。高级火箭、Galacticraft 和两个扩展全部启用，原月球 `retrofit:legacy_dim_-28` 生成区块并完成关服保存。测试使用 Forge 47.4.28 与可用于专服的其他模组。用户实例的图形验收需有本机新日志。[安装实例证据](original-inventory-verification.json)

`45628476393` 的中文客户端装齐原包，但故意缺少 1.7.10 运行库且设为永不下载。从星航安装检查由 Galacticraft 前往 Retrofit，点「重启时询问下载」，文件实际改回 `ask`，界面显示重启提示并可返回组件。另一独立客户端预置运行库后进入创造世界，再次在两种物品栏看见所有主要原包。[操作记录与画面](original-inventory-verification.json)

2026-11-26 复核用户 PCL 实例中的 `v0.3.0-pre.2`。两份星航文件和九份锁定依赖的 SHA-256 均吻合，Forge 47.4.28 启动配置中的 93 项库文件及已修补客户端通过校验。用 JDK 17 直接运行 Retrofit 的客户端文件检查，缺件为零。上一份用户启动日志仍是 2026-11-25 18:04 的 Forge 47.2.18、Java 21，记录了缺少旧运行库并跳过原模组。重开 PCL 后的加载和入档待用户实测。[本机检查结果](original-inventory-verification.json)

2026-11-26 12:17 和 12:30，用户手动从 PCL 启动 `v0.3.0-pre.3`。PCL 进程从前一日 17:26 持续运行，两次都实际使用 Forge 47.2.18 和 Java 21.0.1。在旧 Forge 的修补客户端查不到 Retrofit 注册物品时调用的 `ResourceLocation.parse(String)`，在 47.4.28 的客户端查得到。CC:Tweaked 的注册对象错误发生在 Retrofit 失败之后，Valkyrien Skies 另有 Mixin 错误。已备份启动配置，并在该实例直接指定本机 JDK 17。离线复核通过 93 项 Windows 启动库、8 个 Forge JAR 和 11 个星航及锁定依赖的校验。用户完全退出并重开 PCL 后手动复测，届时再查实际启动版本、创造栏和 JEI。[本机崩溃与修复记录](original-inventory-verification.json)

对照 `45748991259` 的原始输入和画面时间戳，单人返航着陆仪约 16 秒后确认降落。LAN 船长在同一界面停留约 127.5 秒，未记录到确认降落。缺少当时的测绘状态和进近速度，具体阻塞点待确认。静态检查发现旧测绘可一直等待世界区块载入。后续开发包限制每个测绘任务同时等候四个区块。持续 300 个服务端刻没有进展时释放区块票，并在着陆仪保留原泊位和重试按钮。离线构建、90 项单元测试与包校验通过，已同步本机测试实例。新版的实际降落和超时恢复待人工验证。[测绘修改与联机证据](integrated-fleet-verification.json)

公开发行的 `v0.3.0-pre.4` 来自 `d9027b3` 的 GitHub 构建 `45765926930`，通过 Java 和 MCP 单元测试、旧侧附属构建及安装包校验。重新下载的发布 ZIP 与构建产物 SHA-256 一致。用户 PCL 实例已同步两份发行 JAR，新包首次启动等待用户操作。[发行数据](integrated-fleet-verification.json)

同日，后续开发包在 Forge 模组元数据声明最低版本 47.4.28。离线构建通过 90 个单元测试，并核对安装包中 46 个文件的校验值。更新的主 JAR 已替换到用户测试实例，原 `pre.3` 文件已备份。版本提示和游戏启动仍待用户手动验证。[开发包和实例摘要](original-inventory-verification.json)

`45633711758` 用圆石干阶回到上层。第五矿格已挖，掉落物在流水下一格，关服前仍保留四块黑曜石。续档保留已执行动作，选择读档确认有实心底的另六处干矿格。[关服证据](hosted-survival-yard-verification.json)

预发行版 `v0.3.0-pre.2` 的两份安装文件在同一台零玩家纯专服生成并保存 Galacticraft 月球、ExtraPlanets 谷神星和 GalaxySpace 谷神星。关服后分别校验三个区块中的原模组方块。

`45636897240` 的船长在开采池西缘死于岩浆。恢复 `45633711758` 的完好存档，保留四块黑曜石和已完成动作，回营后到同一主世界的天然废弃传送门取剩余六块。读档确认六格原黑曜石与脚下的实心平台。

`45664986061` 的船长铺平两格积水，拿着四块黑曜石返回营地并在原床休息。前往天然废弃门时被骷髅击杀，复活后走到目标时已没有原钻石镐。续用 `45646893037` 的完好档，在营地取既有羊肉，补充食物和生命值后再出发。

`45677800613` 继续同一双人档。船长回营、睡原床、从原营地箱取羊肉，随后烤羊肉和牛肉。读关服人物数据确认 15.13 点生命值、四块黑曜石、原钻石镐、打火石和剩余一块牛排。旧测试等待 16 点没有完成，续用这份原档，并从白天出发。

`45685489714` 从天然废弃门挖出三块并逐块拾取，关服时船长持有七块黑曜石、原钻石镐和打火石。僵尸把船长推离矿面，关服游标 875。续档在白天回到已核对的下段取余料。

`45687609018` 补采三块，并带十块返回营地。十块里已有三块装进原版下界门框，还有七块留在背包。关服游标 896。上层方块需要站到临时踏台才能点到支撑的顶面，续档保留原底框并补齐上层。

`45698929894` 从关服游标 909 继续。船长用自己的黑曜石和打火石点亮营地传送门，进入下界采岩后原路返回。回营时被掠夺者射杀。关服审计确认十块黑曜石、六格主世界传送门、下界回程门，以及营地遗落的 20 块下界岩、原钻石镐和原钛矿等装备。双人档从 946/788 继续，先捡回地上的工具与矿料。[关服证据](hosted-survival-yard-verification.json)

`45702248967` 从该档重启时，船长先入服，约 60 秒后在原小屋内被掠夺者射杀。工程师在船长入服约 104 秒后才到，两人尚未接到续档操作。已调整隔离客户端的进服时机，等两端到标题画面再放行。复测从掉落物只经历 62 刻的 `45698929894` 继续。

`45708810839` 的隔离中文客户端在 Forge 模组菜单打开「首航安装检查」，画面显示 Forge 47.4.28 和 Java 17。旧库缺失时实际点按钮恢复了下载提示。另一完整客户端确认高级火箭、Galacticraft 和两个扩展均出现在创造栏和 JEI。验证的安装包已发布为 `v0.3.0-pre.3` 并同步用户实例。版本不符时的提示尚无独立画面，本机实际进档也仍待确认。[界面与数据](original-inventory-verification.json)

`v0.3.0-pre.3` 使用用户实例的两份实际 JAR 在独立零玩家专服正常启动、保存和退出。读取关服区块确认 Galacticraft 月球与两个扩展各自的谷神星均由原包生成。专服使用可用于服务端的其他模组。[关服数据](original-inventory-verification.json)

`45714272271` 在同一旅程从 909/788 继续，完成点火、进入下界、采岩并返回主世界。关服存档 `build/hosted-survival-45714272271/cloud-world.zip` 保留船长 18 块下界岩、钻石镐和 14 块原钛矿。该作业因期望旧铁镐而报失败，出发和返程的原始存档均查不到这把铁镐。更新后的库存检查已对旧作业的关服存档复核，托管重测待完成。

`45715790557` 重新从同档 909/788 续跑，通过托管验证与独立关服回放。船长靠普通生存操作完成搭框、点火、进门、采岩和返回，关服仍有 21 块下界岩、钻石镐和 14 块原钛矿。回放核对两名非 OP 角色、原发射台、六格主世界传送门和下界回程门。`45716729782` 接同档验证工程师补食、采料及制作红砖。[原始回放和存档摘要](hosted-survival-yard-verification.json)

`45718564454` 的中文生存客户端从原电弧炉隔热砖逐级点击红砖块、红砖和黏土球，读到黏土来源，打开石铲配方并回到隔热砖。此场景核对实际界面，采料另由双人续档验证。[截图和输入证据](original-shipyard-recipe-verification.json)

`45716729782` 的工程师从营地熔炉取出牛排并实际回血，外出后采到 72 个黏土球。自动寻矿绕行后在新增黏土目标上超时，关服游标 795，角色仍活着，完整存档继续使用。已用关服区块核对附近六格浅水黏土和干岸位置。

`45722841283` 完成指定河湾的六格采掘，关服存档中工程师有 92 个黏土球、9.67 点生命和原先的木材。`45724927880` 挖掉身旁最后一格后反复停下来换气，关服仍有 92 个黏土球。同时回查 `45716729782` 发现，船长在露天等候时已被幻翼击杀，丢失下界岩。新试验从较早的完整背包 `45715790557` 继续，船长回屋休息，工程师在营地附近分批采掘，水中拾取使用常规游动输入。

`45733186281` 确认船长带 21 个下界岩回营，测试未完成，因为工程师在固定站位已无法接触下一格黏土。关服确认两人均存活。现让测试角色根据可见面选择附近干岸。`45734541828` 的托管单人和 LAN 客户端均加载原包，未完成进档。后续脚本使用通过安装界面验证的同一份 Forge 启动配置。

`45748991259` 使用完整原包与两种扩展复测。预置正版密封服后，中文单人客户端实际飞往原月球、点着陆，再使用配对终端返航。关服保留 85 颗钻石和 40 个铁锭，两程各结算 12,000 FE。LAN 分支的普通访客经独立回环连接，与船长同船抵达原月球。船长使用终端后已打开返航着陆仪，未能开始母港降落。正在记录着陆仪状态以辨明原因。[原始操作和审计](integrated-fleet-verification.json)

2026-11-26，用户报告原高级火箭升空后回到发射台。用户存档中有完整固定舱和原船记录，旧乘员收据已被清除。新版先保存船舱和乘员收据，退出旧座位后再传送，随后验证玩家仍在同一船舱才完成交接。旧存档可由船主在原组装机点击「返回船舱」。GitHub 独立创造客户端从创造栏取出原推进剂桶、原创造能量口、原发动机和星际一级火箭。用改绑的物品栏键关闭船坞，随后实际扫描、组装、加注、登船和起飞。同船通过星图、巡航和着陆仪降落 Galacticraft 原月球。随后独立的星际一级火箭在原发射台起飞，按空格确认缺降落伞的提示。测试夹具在 GalaxySpace 提供的原星图内选中月球，再用回车确认，客户端落到月面。测试场景预先搭好了结构并给舰桥充能。公开分支的 PR 自动构建通过，实机场景保留为手动触发。[本轮证据](creative-flight-retest.json)

## 旧模组调用契约核对（2026-11-28）

`hardening-and-onboarding` 分支把 6 个兼容类中100 多处反射查找改为 `LegacyApis` 里登记的 70 项引用，并在服务器启动时由 `LegacyStartupCheck` 逐项核对。

- 单元测试：`./gradlew test build` 共 101 项全部通过，其中新增 `LegacyContractTest`（解析成功、缺失项按名称报告、按类加载器只解析一次、运行时未启动）、`FlightInstallTest` 的「版本不符」用例、`LangParityTest`（中英键一致、无重复键）。
- 静态核对：用 `javap` 对照 Retrofit 0.6.2-beta 主包及其内嵌的 `legacy-bridge.jar`，以及 Galacticraft 3.0.12.504，确认宿主侧方法、`DimensionIds.real/realType`、`GalaxyRegistry` 与 `CelestialBody` 的成员都存在。
- 运行时核对：Forge 47.4.28 专用服务端（仅监听 127.0.0.1，纯服务端，无客户端），装 Retrofit 0.6.2-beta、VS 2.4.11、KFF 4.11.0 和本分支主包，`retrofit/mods` 放 Galacticraft、ExtraPlanets、GalaxySpace（SHA-256 与锁定清单一致）。Retrofit 拉取 1.7.10 运行时后服务器正常启动，日志只报告 `advancedrocketry not installed (22 references unused)` 与 `libvulpes not installed (9 references unused)`，Retrofit 和 Galacticraft 的全部引用解析成功，没有不兼容警告。

未验证：
- Advanced Rocketry 1.4.0-32 与 LibVulpes 0.2.8-37 在 CurseForge 上找不到（该页 1.7.10 版本只到 1.2.5），AR/LibVulpes 的 31 项引用只按原代码中的名称迁移，未对照实物。
- 未运行客户端，因此没有核对安装检查界面里「版本不符」的实际显示，也没有从全新生存存档走 README 流程。

## 玩法改动核对（2026-11-28，`gameplay-stakes`）

- `./gradlew test build`：112 项单元测试全部通过。新增 `GameplayStakesTest` 11 项，覆盖：评级上下限；小船（300 块、8 引擎、2 油箱）往返月球约 3.4 块煤，百格货船（4,200 块）约 20 块，均在目标区间；装满燃料罐的最重船体能装下最远航线的起航能量；推重比 0.5、1、1.5、2 下巡航都能进入大气窗口，且最近距离始终大于 50；同一航线陨石带每次相同、离两端天体足够远；只有超速才受损；求救信标约三分之一航程出现，且只有在范围内停稳才会累计。
- `runGameTestServer`：14 项全部通过。新增供氧器测试（氧气罐、无关物品、`LegacyMeta` 读写），煤的换能断言改为 32,000 FE。
- 专用服务端（Forge 47.4.28，装 Galacticraft、ExtraPlanets、GalaxySpace）：启动日志确认 `galacticraftcore:item.oxygentanklightfull`、`oxygentankmedfull`、`oxygentankheavyfull` 均已注册；`advancedrocketry:item.bucketoxygen` 因未装 AR 显示为 absent。
- 附带发现：默认配置下 GalaxySpace 与 ExtraPlanets 合装时，Retrofit 报告 GalaxySpace 加载失败（"Two space station types registered with the same home planet ID: -29"），需要按 ExtraPlanets 作者的共存说明调整配置。

未验证：没有 Advanced Rocketry 原包，无法在真实服务端起飞，所以船况测量（AR 引擎和燃料罐方块 ID 计数）、轨道里的性能和能耗、陨石带伤害、故障维修、求救奖励发放、紧急返航，以及驾驶台和星图的新界面都没有在游戏里实测过。GC 氧气瓶在 Retrofit 下是以 `LegacyMeta` 还是原版耐久保存余量也未确认，代码两种都支持。导航绑定依赖 GC 物品，GameTest 环境里没有，未测试；火箭物品上的绑定标签能否在 Retrofit 的物品转换中保留也未确认。
