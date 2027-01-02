# Ten Rings: Ascension

Uitbreiding op de mod **Ten Rings - Doomsday** (hyisnoob) voor Minecraft 1.20.1 met Forge 47.x. Voor eigen gebruik.
Je hebt de originele mod nodig (getest met 0.18.0). Die zit hier niet bij en wordt niet aangepast.

## Installeren
Zet `tenrings-forge-1.20.1-0.18.0.jar` en `tenrings-ascension-forge-1.20.1-1.1.0.jar` samen in je `mods`-map.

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

### Combo's
Gebruik binnen 10 seconden na een skill de ring die erbij hoort, dan smelten ze samen. Naast de hotbar zie je of er een combo klaarstaat; druk dan nog een keer op **R**. Het ringwiel laat zien welke ring bij welke hoort. Een combo zet beide ringen op cooldown.

| Ringen | Combo |
|---|---|
| Storm + Getij | Onweersvloed |
| Vlam + Wind | Vuurtornado |
| Vorst + Berg | Hemelgletsjer |
| Zon + Schaduw | Totale Eclips |
| Leegte + Eeuwigheid | Einde der Tijden |

### Ringlevels
Elke ring gaat van level 1 tot 5, bij 10, 30, 60 en 100 ervaring. Een skill geeft 1 punt, of 2 als je iets raakt; een rake combo geeft beide ringen 3. De ring van een bewaker die je opnieuw verslaat, geeft 15. Per level doet de skill 15% meer schade en is de cooldown 10% korter. Op level 5 krijgt de skill zijn meesterversie, met extra beelden. Een combo telt als het laagste level van de twee ringen.

### De Eerste Drager
Heb je alle tien de ringen, sla dan nog een keer op de gong. Tianming gebruikt alle elementen en staat twee keer weer op. Hij laat het **Hart van de Eerste** vallen: rechtsklik ontgrendelt de **Ascended-vorm**. Elk volgend hart geeft alle ringen 20 ervaring.

Ascended (toets **H**) duurt 60 seconden: je vliegt, je skills doen 1,5 keer zoveel schade en staan altijd in hun meesterversie, je krijgt minder schade en geneest langzaam. Nog een keer **H** stopt de vorm. Daarna 3 minuten cooldown.

Toetsen: **R** skill, **G** ringwiel, **H** Ascended-vorm, **B** filmcamera aan/uit. Aan te passen bij Besturing.

Commando's (cheats aan): `/ascension rings <0-10>`, `/ascension levels <1-5>`, `/ascension form` en `/ascension cooldowns`.

## Instellingen
- `config/tenrings_ascension-common.toml`: limiet van de Doomsday (standaard en maximaal 100.000 blokken), schade, cooldown, sterkte van de bewakers, de tijd voor een combo en de duur en cooldown van de Ascended-vorm.
- `config/tenrings_ascension-client.toml`: filmcamera, flitsen, schudden en gloed.

De skills en combo's slopen zelf geen blokken; alleen de originele Doomsday doet dat.

## Ontwikkelen
`./gradlew build` maakt de jar in `build/libs`. `python3 tools/make_assets.py` maakt modellen, texturen, geluiden en taalbestanden opnieuw.
`./gradlew runDemo` start het spel met een testhulp (`src/dev`, niet in de jar).
