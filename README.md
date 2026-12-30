# AsterShop

A menu shop with about 1,300 items and protection against money exploits.

## Features

- Follows the server's crafting and smelting recipes. Nothing sells for more than it costs to buy or craft from the shop
- Only sells plain items, so named and enchanted gear is safe
- `/sellall`, `/sellhand`, `/sellgui` and `/worth`
- `/shop search <item>`
- Ranks can earn more: `astershop.multiplier.150` pays 1.5 times as much, up to what the item costs in the shop

## Commands

| Command | What it does |
| --- | --- |
| `/shop [category]`, `/shop search <item>` | Open the shop |
| `/sellall [item]`, `/sellhand`, `/sellgui` | Sell |
| `/worth` | See what the item in your hand sells for |

## Install

Needs **Paper 26.4** or newer and **Java 25**. Needs Vault (or VaultUnlocked) and an economy plugin such as AsterEconomy.

1. Stop the server.
2. Put `AsterShop-4.0.0.jar` in `plugins`.
3. Start the server and edit `plugins/AsterShop/shops.yml`. Texts and menus are in `config.yml` and `gui.yml`.

### Coming from ZyreShop

Remove the old ZyreShop jar first. On its first start AsterShop copies `plugins/ZyreShop` to `plugins/AsterShop`, with your settings and all player data. The old folder stays as a backup.

Your prices are kept, so read the console after the first start: it lists every price that was too high.

Your copied config keeps its old texts and colours. To get the new look, delete the `messages` section (or the whole file) and restart: missing settings use the new defaults.

## Build

```bash
mvn clean package
```

Needs JDK 25. The jar is `target/AsterShop-4.0.0.jar`. GitHub Actions also builds it for every push to `main` and every pull request.
