# ZyreShop 3.4.0

Original ZyreMC server-shop plugin with a compact premium-style GUI and fully editable YAML configuration.

## Included
- 9x3 main category menu
- 9x6 category pages
- 9x3 buy/sell menu
- Editable GUI titles, slots, icons, lore, fillers and navigation
- Editable categories, items, buy prices and sell prices
- Vault economy bridge, including CoinsEngine when exposed through Vault
- Safe material checks (`Material#isItem`) to prevent WATER/LAVA/technical block crashes
- Pagination, `/sellall`, reload command, cooldowns and transaction logs
- Java/Bedrock-friendly inventory menus

## Files
- `config.yml` — general settings, category names/icons/slots and messages
- `shops.yml` — item catalogue and prices
- `gui.yml` — all menu styling and layout

## Commands
- `/shop [category]`
- `/sellall [material]`
- `/zyreshop reload`

## Build
Run the included GitHub Actions workflow and download `ZyreShop-JAR` from the workflow artifacts.
