# DK game

Original medieval browser strategy game (villages, buildings, armies, attacks, tribes). Solo project by Martin, built with AI help. Do not copy names, art or text from Tribal Wars or other games.

## Layout

- `server/rules` – pure Java game rules (formulas, costs, production). No Spring or database code. Balance values live in `rules/src/main/resources/balance/*.json`, never in code.
- `server/app` – Spring Boot API: accounts, worlds, villages. Flyway migrations in `app/src/main/resources/db/migration`.
- `client` – Nuxt (SPA mode, `ssr: false`) web client. Translations in `client/i18n/locales/{en,sk,cs}.json`.
- Client game screens live under `pages/village/[id]/` (overview, `building/[key]`, troops, send, map, reports, ranking). `pages/village/[id].vue` is the shell: menus and resource bar stay, only the screen changes. Screens read shared state with `useVillageState()` (load, `act()` for actions, server clock).
- `client/public/skins/<name>/manifest.json` – maps image keys (`building.sawmill`, `resource.ore`) to files. Always reference images by key through `<GameIcon name="…">`.
- `deploy/` – Docker Compose for one server (Postgres, app, Caddy).

## Rules for changes

- The server decides everything: costs, timers, battles, resources. The client only displays and sends intents.
- Every API error is `{ "code": "snake_case_key", "fields": [] }`; the client translates `errors.<code>`. Add the key to all three locale files (a test checks they match).
- Language comes from the domain (`utils/domainLocale.ts`: .cz Czech, .sk Slovak, .com English, plus `NUXT_PUBLIC_DOMAIN_LOCALES` at build time). There the domain wins over the account's saved language; elsewhere (localhost, test server) the footer shows a language switcher.
- Resource keys stay `timber`, `stone`, `ore` in code and database, but players see Wood, Clay and Iron (Clay Pit = `quarry`, Iron Mine = `mine`). Don't rename the keys.
- Look: the village shell uses layout `game` (full-width red top bar, content in `.game-frame`, small footer `GameFooter`). Colours are CSS variables in `assets/main.css` (`--sheet` for screens, `--panel` for boxes inside them, `.bar-head` gradient for section bars).
- Any user-visible text goes through i18n in EN, SK and CS. Note: `|` in vue-i18n messages is a plural separator; write `{'|'}` for a literal pipe.
- Resources are lazy: stored amount + `resources_at`, computed with `ResourceCalculator` on read. Never tick them in a job.
- Every change to a village goes through `VillageService.lockAndSettle` (row lock, then apply everything finished since the last update in time order, then produce up to now). The event worker (`GameWorker`) only wakes villages at `events.due_at`; it never contains game logic of its own.
- Recruiting (phase 1) must finish units one at a time: finished = floor((now - starts_at) / per_unit_seconds), usable at once. Martin asked for this explicitly.
- Armies: `movements` (attack, support, return) and `stations` (support standing in another village). Arrivals are resolved inside `lockAndSettle` of the target village, in time order with builds and recruits (`ArrivalHandler`). Troops away still count toward their home village's population. Reading a village never locks another village (avoids deadlocks); the worker resolves arrivals at `events.due_at`.
- Smithy: tech level per unit in `village_techs` (0 = not researched, 1 = researched, more = upgraded, +`smithy.bonusPerLevel` attack/defense each). Units with `research.smithyLevel` 0 are known from the start. One research at a time (`research_orders`), applied in `lockAndSettle`. In battle attackers use their home village's techs, all defenders (support included) the defending village's.
- Siege (`rules/SiegeRules`, values under `siege`): rams lower the Rampart for the fight and, after a win, surviving rams tear levels down; surviving trebuchets damage the attack's `siege_target` building (Keep by default). Buildings never drop below their start level.
- Market (`market/MarketService`, values under `market`): merchants are busy while travelling (`TRADE` out, `TRADE_RETURN` home, `movements.merchants`) and while reserved by the village's open `market_offers`. Goods ride in the movement's loot columns and fill the target up to its storage on arrival. Posting an offer pays its goods at once; accepting locks the acceptor's village, then the offer row, and sends two deliveries. The seller's village is never locked by an accept.
- Manor and gold crowns (`manor/`, values under `conquest`): players store only `crowns_minted`. Claims = the player's envoys (home, training, away, stationed) + villages beyond the first, counted by `Crowns.claims` in SQL; claims lock 1 + 2 + ... + N crowns. So a dead or cancelled envoy frees its crowns without any write. Recruiting envoys locks the player row after the village (`ManorService.checkEnvoys`). Units with research `maxLevel` 1 and `smithyLevel` 0 don't show in the Smithy.
- Conquest (`rules/ConquestRules`): villages store `allegiance` + `allegiance_at` and regain it lazily (`Village.allegiance`, world `allegiance_speed`). After a won attack each surviving Envoy takes 20-35; at 0 the village changes owner inside `ArrivalHandler.battle` (allegiance 25, one Envoy stays, open offers close into the village), and `lockAndSettle` drops its training and research queues. Envoys can't be sent beyond `conquest.maxDistance`. A player left with no village gets a new one from `GET /worlds/{id}/me` (`WorldService.restart`).
- Reports: one row per player (`reports.data` JSON written by the server, rendered per `kind` by `ReportBody.vue`). Share links (`report_shares`, random token, `GET /api/public/reports/{token}` without login, page `/report/{token}`) and forwarded copies (`forwarded_by`) strip hidden parts on the server (`ReportHiding`); hidden fields arrive as null.
- Messages (`message/MessageService`, plain SQL): `conversations`, `conversation_members` (`last_read_at`; deleting = leaving, the last one out removes it), `messages`. Unread = a message by someone else after `last_read_at`; the count rides on the village view (`unreadMessages`). Bodies are stored raw; the client parses tags with `utils/bbcode.ts` and renders them with `MessageBody.vue` (components via `h()`, never `v-html`). Tags: b i u s, quote=Name, coord, player, tribe, report (40-hex token). Villages and players in tags are looked up with `POST /worlds/{id}/resolve-tags`. New tags: parser, `TOOLBAR_TAGS`, MessageBody, locales.
- Admin portal (`admin/`, client `pages/admin/*`, layout `admin`): accounts have `role` PLAYER or ADMIN. `AccountStatusFilter` re-reads the account on every request, so bans and role changes work at once; `/api/admin/**` needs ADMIN. First admins come from `ADMIN_EMAILS` (comma separated, applied at startup and on register). Every admin change is written to `admin_actions` through `AdminLog` in the same transaction. Admins can't ban themselves or drop their own role. World settings are `WorldSettings` (`World.apply`); map size can only grow and the balance version is fixed once a world has villages.
- Battle formulas live in `rules/BattleRules` and `LootRules`, with values under `battle` in the balance JSON.
- Buildings are built and upgraded only from the Keep screen; other building screens show the effect now and at the next level only. The build queue runs one order at a time: only the first counts down.
- Map: `/map` loads villages in 20 x 20 blocks as the player drags; `/minimap` sends compact `[x, y, kind]` dots. Scenery (forest, lake) is decorative, derived from coordinates on the client. The map camera never goes into the URL while panning (the shell keys screens by full path, so a URL change rebuilds the screen). Clicking a village opens a ring of actions on the map; add new village actions to `actions` in `map.vue`. Player profiles: `GET /api/worlds/{id}/players/{playerId}`, screen `player/[playerId]`.
- World settings are multipliers on the balance data (an admin portal will set them per world). Game code never reads `World.getSpeed()` directly: use `productionPace()`, `buildPace()`, `recruitPace()`, `unitPace()`, `traderPace()` (speed x the setting's own multiplier). A new world-dependent value = a new multiplier column with default 1, not a hard-coded number.
- Schema changes are new Flyway migrations; never edit an applied one.

## Commands

- Server tests: `cd server && ./gradlew test` (needs Postgres; default `jdbc:postgresql://localhost:5432/dk_test`, user/password `dk`/`dk`, override with `DB_TEST_URL`).
- Run server: `cd server && ./gradlew :app:bootRun` (database `dk` on localhost).
- Client: `cd client && pnpm install && pnpm dev` (proxies `/api` to localhost:8080), `pnpm test`, `pnpm typecheck`, `pnpm build`.
