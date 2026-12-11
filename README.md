# DSitPlugin

Paper plugin that lets players sit on blocks, sit on each other and crawl. Companion mod: none.

## Requirements

- Minecraft 1.21.11, Paper, Java 21
- Optional: PlaceholderAPI 2.11.x (compile-time `compileOnly`, runtime `softdepend`)
- Poses (`lay`, `legsup`, `bellyflop`, `spin`) are not implemented yet; they are planned as a second stage on top of PacketEvents.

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
| `PluginKeys` | PDC key and role (`SEAT`, `SPACER`) of entities created by the plugin |
| `OperationGuard` | marks entities the plugin is mounting, dismounting or teleporting, so listeners ignore own operations |
| `WorldRules` | world blacklist/whitelist and `dsit.bypass.world` |
| `SeatFactory` | spawns marker armor stands (seats on blocks) and `Interaction` entities (spacers between stacked players) |
| `SitRules` | stateless checks for a seat (blacklist, headroom, distance, ray trace) |
| `SitManager` | seats on blocks: create, stop, validate, rotate, piston relocation |
| `PlayerSitManager` | stacks of players: links, spacers, eject, get off |
| `CrawlManager` | crawl state, client-side barrier, corridor and double-sneak starts |
| `DSitApiImpl` | implementation of the public API |
| `DSitPlaceholderExpansion` | PlaceholderAPI expansion; loaded only if PlaceholderAPI is enabled |
| `api` | public API: `DSitApi`, `Seat`, `SeatOptions`, result enums, `StopReason` |
| `api.event` | Bukkit events (pre events are cancellable) |
| `command.DSitCommand` | Brigadier trees `createSit()` and `createCrawl()` |
| `config.BlockEntryRegistry` | parser and index of block entries (`name;bonus[state]`, `#tag`) |
| `listener` | `SitListener`, `PlayerSitListener`, `CrawlListener`, `BlockChangeListener`, `SessionListener` |
| `model` | `SitSeat`, `PlayerLink`, `CrawlState`, `BlockKey` |
| `storage.ToggleStore` | personal switches, YAML, async atomic writes |
| `util` | `SeatGeometry`, `CorridorProbe`, `Angles`, `AtomicFiles` |

Threading: everything that touches the Bukkit API runs on the main thread. The only async work is writing `toggles.yml` from a serialized snapshot.

Lifecycle:

1. `onEnable`: default config, settings, managers (constructor injection), listeners, commands (lifecycle event), API service, `ToggleStore.start()`, `SitManager.start()` (removes orphaned seat entities), `PlayerSitManager.start()`, PlaceholderAPI, `DSitLoadedEvent`.
2. `onDisable`: placeholders, crawls (barriers restored), stacks (spacers removed), seats (entities teleported to the stand-up position, entities removed), toggles (synchronous save).
3. `/dsit reload`: `DSitReloadEvent` (cancellable), config and language, PlaceholderAPI re-registered. Active seats, stacks and crawls are kept.

## Public API

```java
DSitApi api = Bukkit.getServicesManager().load(DSitApi.class);
Seat seat = api.getSeat(player);
SitResult result = api.sit(player, block, SeatOptions.defaults().withOffset(0, 0.1, 0));
api.stopSit(player, true);
```

All methods must be called from the main thread. API calls do not check permissions, toggles, worlds or distances; the cancellable pre events are the only filter.

| Area | Methods |
|---|---|
| Sit | `isSitting`, `getSeat`, `getSeats`, `sit`, `moveSeat`, `stopSit` |
| PlayerSit | `isSittingOnPlayer`, `hasPlayerPassengers`, `sitOnPlayer`, `stopPlayerSit` |
| Crawl | `isCrawling`, `startCrawl`, `stopCrawl` |
| Toggles | `getToggle`, `setToggle` (`ToggleType`: `SIT`, `PLAYER_SIT`, `CRAWL`) |

Events (package `net.dvmn2.dsitplugin.api.event`):

| Event | Cancellable | Fired |
|---|---|---|
| `PreSitEvent` / `SitEvent` | yes / no | before / after an entity sits on a block |
| `PreGetUpEvent` / `GetUpEvent` | if `reason.isCancellable()` / no | before / after a seat is removed |
| `PrePlayerSitEvent` / `PlayerSitEvent` | yes / no | before / after a player sits on a player |
| `PrePlayerGetOffEvent` / `PlayerGetOffEvent` | if `reason.isCancellable()` / no | before / after stack links of a player are removed (one pair per stop) |
| `PreCrawlEvent` / `CrawlEvent` | yes / no | before / after a crawl starts |
| `PreCrawlStopEvent` / `CrawlStopEvent` | if `reason.isCancellable()` / no | before / after a crawl stops |
| `DSitReloadEvent` | yes | before reload |
| `DSitLoadedEvent` | no | after enable and after reload |

`StopReason` carries two flags: `isCancellable()` (a "pre" event can veto) and `movesEntity()` (the entity is teleported to the stand-up position).

| Reason | Cancellable | Moves entity |
|---|---|---|
| `BLOCK_BREAK`, `DAMAGE`, `GET_UP`, `KICKED` | yes | yes |
| `ENVIRONMENT`, `SWITCH` | yes | no |
| `PLUGIN`, `DISCONNECT` | no | yes |
| `DEATH`, `GAMEMODE_CHANGE`, `TELEPORT` | no | no |

## Protocol

None.

## Data and files

| File | Format | Version | Notes |
|---|---|---|---|
| `plugins/DSitPlugin/config.yml` | YAML | none | see `MODRINTH.md` |
| `plugins/DSitPlugin/toggles.yml` | YAML, keys `version`, `sit`, `playersit`, `crawl` | `1` | UUID lists of players whose switch differs from the configured default; written every 30 s when dirty, and on disable |

Because only deviations are stored, changing `default-enabled` flips the effective value for players listed in the file. There is no migration; an unknown `version` is not checked yet because only version 1 exists.

Entities created by the plugin are non-persistent `Interaction` entities with the PDC key `dsitplugin:role` (`SEAT` or `SPACER`). Orphans are removed on enable and on `EntitiesLoadEvent`.

## Conventions and constraints

- Seats on blocks are marker armor stands: the rider attaches at the stand's position and the body follows the stand's yaw (an `Interaction` entity did not turn the rider). Spacers between stacked players are `Interaction` entities; a rider attaches at the top of their hitbox minus the vanilla vehicle attachment of the player (0.6 blocks). Seat height is controlled by `SeatGeometry.ALIGN_BLOCKS`, spacer height by `SeatFactory.SPACER_BOX_HEIGHT_BLOCKS`.
- `OperationGuard` is mandatory around every mount, dismount and teleport the plugin performs. Without it `SitListener` and `SessionListener` would treat the plugin's own operations as foreign and stop the seat.
- Every cancellable `EntityDismountEvent` on a seat or spacer is cancelled and handled by the plugin, so the teleport to the stand-up position never runs inside a vanilla dismount. A dismount by a sneaking player is `GET_UP` (ignored if `get-up.on-sneak` is false); any other dismount (`/ride`, another plugin) is `PLUGIN`. `isCancellable()` is not used to tell sneaking from forced dismounts.
- Block changes under a seat are caught twice: cancellable events veto the change if a listener refuses the stop; `SitManager` also compares `BlockData` with the creation snapshot every 10 ticks, which covers placement and physics. Pistons relocate seats and suppress validation for 6 ticks.
- The crawl barrier exists only on the client (`sendBlockChange`). Its bottom must lie between the swimming hitbox top (0.6 x scale) and the crouching hitbox top (1.5 x scale) above the feet, otherwise the client collides with it or is free to stand up. Only passable blocks are replaced. A barrier is a full block, so its bottom is always an integer: for scales below about 1.1, and under partial ceilings such as an upper-half trapdoor, no integer height fits and the player is not forced to crawl. A fractional collider (client-side shulker) is needed for those cases.
- `EntityToggleSwimEvent` also fires for the plugin's own `setSwimming(true)`; the listener cancels only events that turn swimming off, otherwise the server never learns the player crawls and rubber-bands them in low gaps.
- Pulled blocks of a sticky piston are moved towards the piston; the direction is derived from block positions because the piston block is already `moving_piston` when the retract event fires.
- Messages are in `Lang` (RU and EN tables in code), so there are no language files and admins cannot edit or silence individual messages.
- Intentionally dropped from the original design: WorldGuard, GriefPrevention and PlotSquared integrations, legacy language files, import of foreign data.
- Handlers that mutate state run at `HIGH` or `HIGHEST` with `ignoreCancelled = true`; `HIGHEST` is used for the mount guard and the teleport cleanup so that later cancellation by other plugins is rare.

Checks that need a running server:

1. Verified: a seated player's hips sit on the block surface (`SeatGeometry.ALIGN_BLOCKS`; recheck after the switch to armor stands).
2. Rider follows the seat yaw (armor stand): rotating seat and stair seats.
3. Verified: stacks of players work.
4. Sit, then run `/ride @s dismount`: the player stands on top of the block. With `get-up.on-sneak: false` sneaking must not get the player up, while `/ride @s dismount` still must.
5. Crawl at scale 1 on flat ground and into a 1-block gap, no rubber-banding. Known gaps: scale 0.5, and an upper-half trapdoor over an 1.8-block opening (see Conventions).
6. Verified: `EntityMountEvent` and `EntityDismountEvent` are in `org.bukkit.event.entity`.
7. Piston push and pull (including sticky retract) carry the seat.

## License

All Rights Reserved. Copyright (c) DVMN2.
