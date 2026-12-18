# DSitPlugin

Paper plugin that lets players sit on blocks, sit on each other and crawl. Companion mod: none.

## Requirements

- Minecraft 1.21.11, Paper, Java 21
- Optional: PlaceholderAPI 2.11.x (`compileOnly`, runtime `softdepend`)
- Optional: PacketEvents (`compileOnly com.github.retrooper:packetevents-spigot:2.14.0`, runtime `softdepend` on the plugin `packetevents`, not shaded). Without it poses are unavailable and crawling falls back to barrier blocks.

## Build and run

```bash
gradle wrapper         # once: the wrapper files are not part of this source drop
./gradlew build        # build/libs/DSitPlugin-<version>.jar
./gradlew runServer    # Paper 1.21.11 test server
```

## Architecture

Package `net.dvmn2.dsitplugin`:

| Class | Responsibility |
|---|---|
| `DSitPlugin` | composition root: wiring, enable/disable order, `reloadAll()` |
| `DSitSettings` | immutable snapshot of `config.yml` (nested records) |
| `Lang` | RU/EN message tables (MiniMessage), `auto` picks the client locale |
| `Permissions` | permission node constants |
| `PluginKeys` | PDC key and role (`SEAT`, `SPACER`, `ANCHOR`) of entities created by the plugin |
| `OperationGuard` | marks entities the plugin is mounting, dismounting or teleporting, so listeners ignore own operations |
| `WorldRules` | world blacklist/whitelist and `dsit.bypass.world` |
| `SeatFactory` | spawns marker armor stands (seats on blocks and poses) and `Interaction` entities (spacers between stacked players, anchors of grabs) |
| `PoseEffects` | side effects of a pose: invisible real player, twin lifecycle, rest reset, night skipping, snoring, nausea |
| `Twin`, `TwinFactory` | the copy other players see; implemented in `packet`. The factory registers the packet filter and is closed on disable |
| `CeilingRenderer`, `BarrierCeiling` | client-side crawl ceiling; the barrier version is the fallback without PacketEvents |
| `SitRules` | stateless checks for a seat (blacklist, headroom, distance, ray trace) |
| `SitManager` | seats on blocks and poses (a pose is a seat with a pose type): create, stop, validate, rotate, piston relocation |
| `PlayerSitManager` | stacks of players: links, spacers, eject, get off |
| `GrabManager` | grabs: a player held in a pose by an invisible `Interaction` anchor; per-tick upkeep (re-mount, twin follow), release on anchor removal |
| `CrawlManager` | crawl state, client-side ceiling (through `CeilingRenderer`), corridor and double-sneak starts |
| `DSitApiImpl` | implementation of the public API |
| `DSitPlaceholderExpansion` | PlaceholderAPI expansion; loaded only if PlaceholderAPI is enabled |
| `api` | public API: `DSitApi`, `Seat`, `SeatOptions`, result enums, `StopReason` |
| `api.event` | Bukkit events (pre events are cancellable) |
| `command.DSitCommand` | Brigadier trees `createSit()`, `createLay()`, `createLegsUp()`, `createBellyflop()`, `createSpin()`, `createCrawl()` and `createGrab()` |
| `config.BlockEntryRegistry` | parser and index of block entries (`name;bonus[state]`, `#tag`) |
| `listener` | `SitListener`, `PlayerSitListener`, `PoseListener`, `CrawlListener`, `BlockChangeListener`, `GrabListener`, `SessionListener` |
| `model` | `SitSeat`, `PoseState`, `PlayerLink`, `CrawlState`, `TwinSpec`, `BlockKey` |
| `storage.ToggleStore` | personal switches, YAML, ordered async atomic writes, a corrupt file is moved aside |
| `util` | `SeatGeometry`, `CrawlGeometry`, `CorridorProbe`, `Angles`, `AtomicFiles` |
| `packet` | everything that touches PacketEvents: `PacketTwin`, `PacketTwinFactory`, `RealPlayerFilter`, `ShulkerCeiling`, `Packets`. Nothing outside this package imports PacketEvents, so the plugin runs without it |

Threading: everything that touches the Bukkit API runs on the main thread. The only async work is writing `toggles.yml` from a serialized snapshot (numbered, so an older snapshot never overwrites a newer one). PlaceholderAPI may call the expansion from any thread, so the read-only lookups it uses (`SitManager.getSeat(UUID)`, `hasSeat`, `isSitting`, `isPosing`, `CrawlManager.isCrawling(UUID)`, `ToggleStore.get`) are backed by concurrent collections; every other method of the managers is main thread only.

Lifecycle:

1. `onEnable`: default config, settings, managers (constructor injection), listeners, commands (lifecycle event), API service, `ToggleStore.start()`, `SitManager.start()` (removes orphaned seat entities), `PlayerSitManager.start()`, `GrabManager.start()` (removes orphaned anchors), PlaceholderAPI, `DSitLoadedEvent`.
2. `onDisable`: placeholders, grabs (players released first, anchors removed), stacks (spacers removed), seats (entities teleported to the stand-up position, entities removed), crawls (ceilings restored), toggles (synchronous save).
3. `/dsit reload`: `DSitReloadEvent` (cancellable), config and language, PlaceholderAPI re-registered. Active seats, stacks and crawls are kept.

## Public API

```java
DSitApi api = Bukkit.getServicesManager().load(DSitApi.class);
Seat seat = api.getSeat(player);
SitResult result = api.sit(player, block, SeatOptions.defaults().withOffset(0, 0.1, 0));
api.stopSit(player, true);
```

All methods must be called from the main thread. API calls do not check permissions, toggles, worlds or distances; the cancellable pre events are the only filter. The `stop*` methods use `StopReason.API`, which is cancellable, so they return false if a listener vetoed the stop.

| Area | Methods |
|---|---|
| Sit | `isSitting`, `getSeat`, `getSeats`, `sit`, `moveSeat`, `stopSit` |
| Poses | `isPosing`, `getPoseType`, `pose`, `arePosesAvailable` (a pose is a `Seat` with `getPoseType() != null`; `stopSit` ends it) |
| PlayerSit | `isSittingOnPlayer`, `hasPlayerPassengers`, `sitOnPlayer`, `stopPlayerSit` |
| Grab | `isGrabbed`, `getGrabAnchor`, `grab` (a null pose type holds the player sitting), `release` (`stopSit` and every other way of getting up are refused for a grabbed player) |
| Crawl | `isCrawling`, `startCrawl`, `stopCrawl` |
| Toggles | `getToggle`, `setToggle` (`ToggleType`: `SIT`, `PLAYER_SIT`, `CRAWL`) |

Events (package `net.dvmn2.dsitplugin.api.event`):

| Event | Cancellable | Fired |
|---|---|---|
| `PreSitEvent` / `SitEvent` | yes / no | before / after an entity sits on a block |
| `PreGetUpEvent` / `GetUpEvent` | if `reason.isCancellable()` / no | before / after a seat is removed |
| `PrePoseEvent` / `PoseEvent` | yes / no | before / after a player goes into a pose |
| `PrePoseStopEvent` / `PoseStopEvent` | if `reason.isCancellable()` / no | before / after a pose ends |
| `PrePlayerSitEvent` / `PlayerSitEvent` | yes / no | before / after a player sits on a player |
| `PrePlayerGetOffEvent` / `PlayerGetOffEvent` | if `reason.isCancellable()` / no | before / after stack links of a player are removed (one pair per stop) |
| `PreGrabEvent` / `GrabEvent` | yes / no | before / after a player is grabbed (`getPose()` is null for sitting) |
| `GrabReleaseEvent` | no | after a grabbed player was released and the anchor removed (`RELEASE`, `DEATH` or `DISCONNECT`) |
| `PreCrawlEvent` / `CrawlEvent` | yes / no | before / after a crawl starts |
| `PreCrawlStopEvent` / `CrawlStopEvent` | if `reason.isCancellable()` / no | before / after a crawl stops |
| `DSitReloadEvent` | yes | before reload |
| `DSitLoadedEvent` | no | after enable and after reload |

`StopReason` carries two flags: `isCancellable()` (a "pre" event can veto) and `movesEntity()` (the entity is teleported to the stand-up position). `releasesGrab()` is true only for `RELEASE`, `DEATH` and `DISCONNECT`: the seat of a grabbed player ends for no other reason.

| Reason | Cancellable | Moves entity |
|---|---|---|
| `BLOCK_BREAK`, `DAMAGE`, `GET_UP`, `KICKED` | yes | yes |
| `ENVIRONMENT`, `SWITCH` | yes | no |
| `API` | yes | yes |
| `PLUGIN`, `DISCONNECT`, `RELEASE` | no | yes |
| `DEATH`, `GAMEMODE_CHANGE`, `TELEPORT` | no | no |

## Protocol

None.

## Data and files

| File | Format | Version | Notes |
|---|---|---|---|
| `plugins/DSitPlugin/config.yml` | YAML | none | see `MODRINTH.md` |
| `plugins/DSitPlugin/toggles.yml` | YAML, keys `version`, `sit`, `playersit`, `crawl` | `1` | UUID lists of players whose switch differs from the configured default; written every 30 s when dirty, and on disable |

Because only deviations are stored, changing `default-enabled` flips the effective value for players listed in the file. There is no migration; a file with a newer `version` is read with a warning. An unreadable file is moved to `toggles.yml.corrupt` and the plugin starts with no stored switches.

Entities created by the plugin are non-persistent (marker `ArmorStand` seats and `Interaction` spacers) and carry the PDC key `dsitplugin:role` (`SEAT` or `SPACER`). Orphans are removed on enable and on `EntitiesLoadEvent`.

## Conventions and constraints

- Poses are seats. Sit and pose share one map per entity, so they exclude each other and `SWITCH` works the same; the block occupancy sets are separate (`SitManager.isOccupied(block, pose)`). A piston ends a pose instead of moving it.
- A pose hides the real player and shows a twin: the real player is made invisible (equipment for the player itself is emptied every tick) and removed from the client of every viewer except itself: `PacketTwin` sends a destroy packet and `RealPlayerFilter` (a PacketEvents send listener) drops the spawn packets of the real entity for those viewers. `hideEntity` is deliberately not used for the pose, because it makes `Player#canSee` false for every plugin (voice chat, chat, vanish plugins) while the pose lasts. When a viewer loses the twin, `hideEntity` followed by `showEntity` in the same tick makes the server spawn the real entity again (the server never noticed the concealment); this is skipped while the plugin is being disabled, because `hideEntity` refuses a disabled plugin. Viewers are synchronised every tick and require `viewer.canSee(player)`, so a player who vanishes during a pose loses the twin at once, and snoring is played only to the viewers who can see the sleeper. The twin is a packet-only player entity with a random UUID, listed nowhere in the tab list. Lying poses need a fake white bed block at the world's minimum height in the seat column (`sendBlockChange`), sent before the twin; the client reads the bed facing to orient the sleeper. `LEGS_UP` additionally seats the twin on a packet-only invisible marker armor stand (a `marker` entity type is not created by the client). A client resets the pose of an entity that starts riding, so the pose is sent again 1 and 3 ticks after the spawn. All metadata indices live at the top of `PacketTwin` and are valid for 1.21.11 only (the avatar rework of 1.21.9 moved skin parts to 16).
- A seat armor stand has maximum health 1: the client draws a health bar for a living vehicle, but with a maximum below 2 the heart count rounds to zero and the bar is not drawn. An `Interaction` seat would not show the bar either, but it does not turn the rider.
- Seats on blocks are marker armor stands: the rider attaches at the stand's position and the body follows the stand's yaw (an `Interaction` entity did not turn the rider). Spacers between stacked players are `Interaction` entities; a rider attaches at the top of their hitbox minus the vanilla vehicle attachment of the player (0.6 blocks). Seat height is controlled by `SeatGeometry.ALIGN_BLOCKS`, spacer height by `SeatFactory.SPACER_BOX_HEIGHT_BLOCKS`.
- A grab is a locked seat (`SitSeat.isLocked()`, an anchor is set): a pose, or plain sitting (`/dgrab <targets> sit`, no pose type, no twin, no PacketEvents needed; its events are `SitEvent` and `GetUpEvent`, not the pose events). `/dgrab` spawns a non-persistent `Interaction` anchor (width 0.1, height `SeatGeometry.ALIGN_BLOCKS`, not responsive) at the feet of the target; the seat armor stand rides the anchor and the player rides the stand, so the server carries the player when something moves the anchor (`/tp`, `/ride`, a datapack, a plugin that keeps passengers, for example `TeleportFlag.EntityState.RETAIN_PASSENGERS`). `GrabManager` checks every tick that the chain is intact (it re-mounts if a teleport or a dismount broke it) and moves the twin with `Twin.moveTo`: teleport packets, and a new fake bed with the twin shown again once it is more than 8 blocks from its bed column. A locked seat is not in `byBlock`, so block changes, pistons, kicks and validation never touch it, and `SitManager.stop` refuses every reason except `RELEASE`, `DEATH` and `DISCONNECT`. A foreign teleport of a grabbed player is cancelled (`GrabListener`, `LOWEST`). A grab ends when the anchor becomes invalid (noticed within one tick), the anchor changes world, the seat entity disappears, the player dies or quits, `/dgrab release` or `DSitApi.release` is used, or the plugin is disabled; the player is then moved to the anchor position. Grabs are not saved across restarts or relogs.
- `OperationGuard` is mandatory around every mount, dismount and teleport the plugin performs. Without it `SitListener` and `SessionListener` would treat the plugin's own operations as foreign and stop the seat.
- Every cancellable `EntityDismountEvent` on a seat or spacer is cancelled and handled by the plugin, so the teleport to the stand-up position never runs inside a vanilla dismount. A dismount by a sneaking player is `GET_UP` (ignored if `get-up.on-sneak` is false); any other dismount (`/ride`, another plugin) is `PLUGIN`. `isCancellable()` is not used to tell sneaking from forced dismounts.
- Block changes under a seat are caught twice: cancellable events veto the change if a listener refuses the stop; `SitManager` also compares `BlockData` with the creation snapshot every 10 ticks, which covers placement and physics. Pistons relocate seats and suppress validation for 6 ticks.
- The crawl ceiling exists only on the client. With PacketEvents it is a closed shulker (`ShulkerCeiling`). The client snaps a shulker to the block grid (Y to whole blocks, X and Z to the block centre), so a fractional height cannot be sent as a position. The shulker therefore hangs from the top face of a whole block (attach face up) and its lid opens downwards; the lid extends the hitbox by `0.25 * (1 - cos(pi * peek))` blocks, up to 0.5. The plan picks the lowest whole block above the swimming hitbox and, if that is above the crouching hitbox top, opens the lid just enough to bring the bottom 0.02 x scale below it. This reaches every height at scale 1 or more and most heights at scale 0.5. The lid opening formula is from memory of the game code; `settings.crawl.debug-show-ceiling` makes the shulker visible to check it with F3+B.
- The barrier version: Its bottom must lie between the swimming hitbox top (0.6 x scale) and the crouching hitbox top (1.5 x scale) above the feet, otherwise the client collides with it or is free to stand up. Only passable blocks are replaced. A barrier is a full block, so its bottom is always an integer: for scales below about 1.1, and under partial ceilings such as an upper-half trapdoor, no integer height fits and the player is not forced to crawl. A fractional collider (client-side shulker) is needed for those cases.
- `EntityToggleSwimEvent` also fires for the plugin's own `setSwimming(true)`; the listener cancels only events that turn swimming off, otherwise the server never learns the player crawls and rubber-bands them in low gaps.
- Pulled blocks of a sticky piston are moved towards the piston; the direction is derived from block positions because the piston block is already `moving_piston` when the retract event fires.
- Messages are in `Lang` (RU and EN tables in code), so there are no language files and admins cannot edit or silence individual messages.
- Intentionally dropped from the original design: WorldGuard, GriefPrevention and PlotSquared integrations, legacy language files, import of foreign data.
- Handlers that mutate state run at `HIGH` or `HIGHEST` with `ignoreCancelled = true`; `HIGHEST` is used for the mount guard and the teleport cleanup so that later cancellation by other plugins is rare.

Checks that need a running server (items 11 to 14 cover grabs):

1. Seat height (`SeatGeometry.ALIGN_BLOCKS`) and the rider following the seat yaw: verified for armor stands.
2. Pose heights, measured on the floor, a full block, a carpet and a trapdoor, at scale 0.5, 1 and 2: `LAY` and `BELLYFLOP` back or chest on the floor, `LEGS_UP` back on the floor (the vehicle is placed exactly at the twin height because a sleeping rider has no attachment offset), `SPIN` standing on the floor.
3. Lying orientation: the head is behind and the feet point where the player looked when the pose started. If reversed, swap `direction.getOppositeFace()` in `PacketTwin`.
4. Head turning (`LAY`, `LEGS_UP` within 45 degrees; `BELLYFLOP` follows the player), equipment, skin layers, glowing and invisibility changes during a pose. Known limit: the twin of a left-handed player holds items in the right hand.
5. The nick: other players must see exactly one nick above the twin. The posing player may see a second nick above their own twin.
6. Leaving the pose restores the real block where the fake bed was, equipment, visibility, glowing and the night-skip flag; nothing hangs in the air on other clients.
7. Crawl with the shulker ceiling: scale 0.5, scale 2, a 1.8-block gap with an upper-half trapdoor, and walking out of the gap.
8. Sit then `/ride @s dismount`: the player stands on top of the block. With `get-up.on-sneak: false` sneaking must not get the player up, while `/ride @s dismount` still must.
9. Piston push and pull (including sticky retract and chains of blocks) carry a seat; a pose ends.
10. Without PacketEvents: poses report that they are unavailable, sitting and PlayerSit work, crawling uses barriers, the plugin enables without errors.
11. Grab height: after `/dgrab <player> lay` or `sit` the pose rests exactly where the player stood, as at a normal seat. If it is off, the passenger attachment of a marker armor stand on an `Interaction` differs from `SeatFactory.ANCHOR_BOX_HEIGHT_BLOCKS`.
12. Moving the anchor with `/tp @e[type=interaction,limit=1,sort=nearest] ~ ~5 ~`, with `/ride <anchor> mount <admin>` and with a datapack: the player and the twin follow without flicker for every pose, also across a block column and farther than 8 blocks (the twin is shown again around a new bed). Moving the anchor to another world releases the player.
13. Sneaking, `/ride @s dismount`, damage, `/dlay`, `/dsit`, a foreign `/tp`, a gamemode change and `DSitApi.stopSit` must not release a grabbed player; `/kill` of the anchor, `/dgrab release`, death, quitting and a server stop must, and no anchor or seat entity may stay behind.
14. Grabbing a player who sits, lies, rides another player, crawls or sits in a boat.

## License

All Rights Reserved. Copyright (c) DVMN2.
