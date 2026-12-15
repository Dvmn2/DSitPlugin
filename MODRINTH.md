# DSitPlugin

Paper plugin that lets players sit on stairs, slabs and carpets, sit on each other, and crawl through one-block-high gaps.

## Features

- Sit on blocks by right-clicking the top face with an empty hand, or with `/sit`.
- Stairs get a proper seat: the player sits against the back of the step and looks over its open side.
- Sit on other players. Stacks of several players are supported, with an optional size limit.
- Lie down, lie with the legs up, lie face down or spin with `/lay`, `/legsup`, `/bellyflop` and `/spin` (needs PacketEvents).
- Crawl with `/crawl`, automatically when sneaking in front of a one-block-high passage, or by sneaking twice while looking down.
- Hold a player sitting or in a pose with `/grab` (administrators): the player cannot get up and follows an invisible anchor entity until it is removed.
- Per-player switches for each feature.
- Command blacklist while sitting, world blacklist and whitelist.
- PlaceholderAPI placeholders and a developer API with events.

## Requirements

- Paper 1.21.11, Java 21
- Optional: PlaceholderAPI
- Optional but recommended: PacketEvents. It is required for poses, and with it crawling works under partial ceilings (trapdoors, slabs) and at any player scale

## Installation

1. Put `DSitPlugin-<version>.jar` into the `plugins` folder.
2. Start the server. `plugins/DSitPlugin/config.yml` is created.
3. Adjust the config and run `/dsit reload`.

## Commands

| Command | Permission | Description |
|---|---|---|
| `/dsit`, `/sit` | `dsit.sit` | Sit down on the block under you, or get up |
| `/dsit toggle [on\|off]` | `dsit.sit.toggle` | Switch sitting on blocks for yourself |
| `/dsit toggle <targets> [on\|off]` | `dsit.toggle.others` | Same, for other players |
| `/dsit playertoggle [on\|off]` | `dsit.playersit.toggle` | Switch sitting on players for yourself |
| `/dsit playertoggle <targets> [on\|off]` | `dsit.toggle.others` | Same, for other players |
| `/dsit reload` | `dsit.reload` | Reload `config.yml` |
| `/dlay`, `/lay`, `/layback` | `dsit.lay` | Lie down, or get up |
| `/dlegsup`, `/legsup` | `dsit.legsup` | Lie with the legs raised, or get up |
| `/dbellyflop`, `/bellyflop` | `dsit.bellyflop` | Lie face down, or get up |
| `/dspin`, `/spin` | `dsit.spin` | Spin, or get up |
| `/dcrawl`, `/crawl` | `dsit.crawl` | Start or stop crawling |
| `/dcrawl toggle [on\|off]` | `dsit.crawl.toggle` | Switch automatic crawling for yourself |
| `/dcrawl toggle <targets> [on\|off]` | `dsit.toggle.others` | Same, for other players |
| `/dgrab`, `/grab` `<targets> <sit\|lay\|legsup\|bellyflop\|spin>` | `dsit.grab` | Hold players sitting or in a pose at an invisible anchor (an `Interaction` entity) spawned at their feet |
| `/dgrab release <targets>` | `dsit.grab` | Release grabbed players |

Without `on` or `off` the switch is inverted.

## Permissions

| Permission | Default | Description |
|---|---|---|
| `dsit.sit` | everyone | Use `/dsit` |
| `dsit.sit.click` | everyone | Sit by right-clicking a block |
| `dsit.sit.toggle` | everyone | Use `/dsit toggle` |
| `dsit.playersit` | everyone | Sit on players by right-clicking them |
| `dsit.playersit.toggle` | everyone | Use `/dsit playertoggle` |
| `dsit.crawl` | everyone | Use `/dcrawl` |
| `dsit.crawl.sneak` | everyone | Start crawling automatically |
| `dsit.crawl.toggle` | everyone | Use `/dcrawl toggle` |
| `dsit.lay` | everyone | Use `/dlay` |
| `dsit.legsup` | everyone | Use `/dlegsup` |
| `dsit.bellyflop` | everyone | Use `/dbellyflop` |
| `dsit.spin` | everyone | Use `/dspin` |
| `dsit.kick.sit` | op | Take a block another player already sits on |
| `dsit.kick.pose` | op | Take a block another player already lies on |
| `dsit.bypass.command` | nobody | Use blacklisted commands while sitting |
| `dsit.bypass.world` | nobody | Ignore the world blacklist and whitelist |
| `dsit.bypass` | nobody | Both bypass permissions |
| `dsit.grab` | op | Use `/dgrab` |
| `dsit.reload` | op | Use `/dsit reload` |
| `dsit.toggle.others` | op | Switch the personal toggles of other players |
| `dsit.admin` | op | `dsit.reload`, `dsit.grab`, `dsit.toggle.others`, `dsit.kick.sit`, `dsit.kick.pose`; does not include bypass |

## Configuration

File: `plugins/DSitPlugin/config.yml`. Reload with `/dsit reload`; active seats, stacks and crawls are kept.

| Key | Type | Default | Range | Description |
|---|---|---|---|---|
| `settings.language` | string | `auto` | `ru`, `en`, `auto` | Message language; `auto` uses the player's client language, English as fallback |
| `settings.integrations.placeholderapi` | boolean | `true` | | Register placeholders when PlaceholderAPI is installed |
| `settings.get-up.on-damage` | boolean | `false` | | Get up when taking damage |
| `settings.get-up.on-sneak` | boolean | `true` | | Get up when sneaking |
| `settings.get-up.return-to-origin` | boolean | `false` | | Return to the place where the player sat down |
| `settings.get-up.on-block-break` | boolean | `true` | | Get up when the block under the seat disappears |
| `settings.allow-unsafe-locations` | boolean | `false` | | Allow seats under low ceilings and on tall blocks |
| `settings.allow-multiple-per-block` | boolean | `false` | | Allow several sitters on one block |
| `settings.center-on-block` | boolean | `true` | | Seat at the block centre |
| `settings.show-hints` | boolean | `true` | | Show the "press sneak to get up" hint |
| `settings.sit.materials` | list | stairs, slabs, wool carpets, moss carpets, snow | | Blocks that can be sat on by click |
| `settings.sit.bottom-part-only` | boolean | `true` | | Only lower halves of slabs and stairs |
| `settings.sit.empty-hand-only` | boolean | `true` | | Sit by click only with an empty main hand |
| `settings.sit.max-distance-blocks` | double | `0.0` | `0..64` | Maximum distance to the block centre; `0` is unlimited |
| `settings.sit.default-enabled` | boolean | `true` | | Default of the personal switch |
| `settings.playersit.allow-players` | boolean | `true` | | Allow sitting on real players |
| `settings.playersit.allow-npcs` | boolean | `true` | | Allow sitting on NPC players |
| `settings.playersit.max-stack` | int | `0` | `0..64` | Maximum players in a stack; `0` is unlimited |
| `settings.playersit.sneak-ejects` | boolean | `true` | | Sneaking throws riders off |
| `settings.playersit.return-to-bottom` | boolean | `false` | | Teleport to the bottom of the stack when getting up |
| `settings.playersit.empty-hand-only` | boolean | `true` | | Sit on players only with an empty main hand |
| `settings.playersit.max-distance-blocks` | double | `0.0` | `0..64` | Maximum distance between the players; `0` is unlimited |
| `settings.playersit.default-enabled` | boolean | `true` | | Default of the personal switch |
| `settings.playersit.disable-while-gliding` | boolean | `false` | | Refuse sitting on players while gliding |
| `settings.crawl.get-up-on-sneak` | boolean | `true` | | Sneaking stops the crawl |
| `settings.crawl.corridor` | boolean | `true` | | Start crawling in front of a one-block-high passage |
| `settings.crawl.double-sneak` | boolean | `false` | | Start crawling by sneaking twice while looking down |
| `settings.crawl.double-sneak-pitch-degrees` | int | `75` | `0..90` | Minimum look-down angle |
| `settings.crawl.double-sneak-window-ms` | int | `400` | `50..5000` | Maximum time between the two sneaks, milliseconds |
| `settings.crawl.default-enabled` | boolean | `true` | | Default of the personal switch |
| `settings.crawl.debug-show-ceiling` | boolean | `false` | | Diagnostics: show the invisible ceiling shulker (use F3+B) |
| `settings.pose.allow-interaction` | boolean | `false` | | Allow clicking, hitting and shooting in a pose |
| `settings.pose.reset-rest` | boolean | `true` | | Reset the time since last rest when lying down |
| `settings.pose.snoring-sounds` | boolean | `false` | | Snoring while lying |
| `settings.pose.snoring-night-only` | boolean | `true` | | Snore only at night |
| `settings.pose.skip-night` | boolean | `true` | | Lying players do not prevent skipping the night |
| `settings.pose.spin-nausea` | boolean | `false` | | Nausea after the spin pose |
| `settings.world-blacklist` | list | empty | | Worlds where the plugin is disabled |
| `settings.world-whitelist` | list | empty | | If not empty, the only worlds where the plugin works |
| `settings.material-blacklist` | list | empty | | Blocks that can never be sat on |
| `settings.command-blacklist` | list | `skin`, `nick` | | Commands refused while sitting |

Block entries accept `block`, `namespace:block`, `#tag` and `#namespace:tag`, with an optional seat height bonus (-2.0 to 2.0 blocks) and block state:

```yaml
settings:
  sit:
    materials:
      - "#stairs"
      - "#slabs"
      - "oak_log[axis=x];0.1"
      - "snow"
```

A command blacklist entry matches the command name only; `/minecraft:skin` is treated as `skin`.

Placeholders (PlaceholderAPI): `%dsit_sitting%`, `%dsit_posing%`, `%dsit_pose%` (`none`, `lay`, `legs_up`, `bellyflop` or `spin`), `%dsit_crawling%`, `%dsit_toggle%`, `%dsit_playertoggle%`, `%dsit_crawltoggle%`; all but `%dsit_pose%` return `true` or `false`.

## Data

| File | Description |
|---|---|
| `plugins/DSitPlugin/config.yml` | Configuration |
| `plugins/DSitPlugin/toggles.yml` | Players whose personal switches differ from the configured defaults |

If `toggles.yml` cannot be read, it is renamed to `toggles.yml.corrupt` and the plugin starts without stored switches. Back up by copying the folder. To reset personal switches, stop the server and delete `toggles.yml`. If you change a `default-enabled` value, players listed in `toggles.yml` get the opposite of the new default.

## Companion mod

None.

## Troubleshooting

- **Nothing happens on right click.** Check `dsit.sit.click`, that the main hand is empty (`settings.sit.empty-hand-only`), that you click the top face of a listed block and are not sneaking, and that the world is not blacklisted.
- **"This spot is already taken".** Another player sits there. Enable `settings.allow-multiple-per-block` or give the permission `dsit.kick.sit`.
- **A command is refused while sitting.** It is in `settings.command-blacklist`; give `dsit.bypass.command` or remove it.
- **Crawling does not start automatically.** The player needs `dsit.crawl.sneak`, `settings.crawl.corridor` or `settings.crawl.double-sneak`, the personal switch on, and must stand on the ground.
- **"Poses are unavailable".** Install the PacketEvents plugin (the Spigot/Paper build) and restart the server.
- **A grabbed player cannot get up.** That is the point of `/grab`: release with `/grab release <player>` or remove the anchor, for example `/kill @e[type=interaction,limit=1,sort=nearest]`. The anchor does not move by itself; move it with `/tp` or another plugin that keeps passengers.
- **Poses look wrong or the console shows packet errors.** Update PacketEvents to the latest release for your Minecraft version.
- **Console warnings about the config.** An invalid value was replaced by its default; the message names the key.

## License

All Rights Reserved. Copyright (c) DVMN2.
