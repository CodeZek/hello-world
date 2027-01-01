# Ten Rings: Ascension

Uitbreiding op de mod **Ten Rings - Doomsday** (hyisnoob) voor Minecraft 1.20.1 met Forge 47.x. Voor eigen gebruik.
Je hebt de originele mod nodig (getest met 0.18.0). Die zit hier niet bij en wordt niet aangepast.

## Installeren
Zet `tenrings-forge-1.20.1-0.18.0.jar` en `tenrings-ascension-forge-1.20.1-1.0.0.jar` samen in je `mods`-map.

## Spelen
1. Maak de **Hemelse Gong**: bovenste rij goud, ender pearl, goud; midden amethist, bel, amethist; onderste rij drie goud.
2. Rechtsklik op een open plek: de volgende bewaker daalt neer. Sluipen + rechtsklik kiest een eerdere bewaker.
3. Versla hem, pak de ring en klik rechts met de ring in je hand: je krijgt de skill. Dat gaat op volgorde, van ring 1 tot en met 10.
4. Na de tiende ring krijg je ook de originele Ten Rings met de Doomsday-ultimate.

| # | Bewaker | Skill |
|---|---|---|
| 1 | Raiden, Wachter van de Storm | Hemelse Toorn |
| 2 | Kagutsu, Shogun van de Vlam | Drakeninferno |
| 3 | Nerath, Heerser van het Getij | Leviathanvloed |
| 4 | Yukara, Bleke Keizerin | Absoluut Nulpunt |
| 5 | Gorran, de Levende Berg | Vuist van de Berg |
| 6 | Sylphane, Danser van de Storm | Drakentornado |
| 7 | Amenra, Heraut van de Dageraad | Zonnelans |
| 8 | Kuro, de Ongeziene | Duizend Sneden |
| 9 | Xal-Vorath, de Holle Ster | Singulariteit |
| 10 | Wenzhao, Hoeder van de Tien | Oordeel der Eeuwigheid |

Toetsen: **R** skill, **G** ringwiel, **B** filmcamera aan/uit. Aan te passen bij Besturing.

Commando's (cheats aan): `/ascension rings <0-10>` en `/ascension cooldowns`.

## Instellingen
- `config/tenrings_ascension-common.toml`: limiet van de Doomsday (standaard en maximaal 100.000 blokken), schade, cooldown en sterkte van de bewakers.
- `config/tenrings_ascension-client.toml`: filmcamera, flitsen, schudden en gloed.

De tien skills slopen zelf geen blokken; alleen de originele Doomsday doet dat.

## Ontwikkelen
`./gradlew build` maakt de jar in `build/libs`. `python3 tools/make_assets.py` maakt modellen, texturen, geluiden en taalbestanden opnieuw.
`./gradlew runDemo` start het spel met een testhulp (`src/dev`, niet in de jar).
