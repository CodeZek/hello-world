# Vincent – AI-medespeler voor Minecraft (Forge 1.20.1)

Vincent is een extra speler in je singleplayerwereld. Hij hakt, mint, craft, vecht, eet, bouwt en praat met je in het Engels.
Zijn "brein" draait gratis op je eigen (Shadow-)pc via [Ollama](https://ollama.com).

## Installeren

1. Zet `vincent-1.20.1-0.1.0.jar` in je `mods`-map (Forge 1.20.1).
2. Installeer Ollama op dezelfde pc als Minecraft en start het.
3. Open een wereld. Vincent komt na een paar seconden binnen.
4. Typ één keer `/vincent brain download`. Het model (`qwen3.5:4b`) wordt dan opgehaald.

Het model gebruikt ongeveer 3 tot 4 GB geheugen, het liefst van je videokaart. Is dat ruim genoeg, dan is `qwen3.5:9b` (6,6 GB) slimmer:
zet `model = "qwen3.5:9b"` in `config/vincent-common.toml` en typ daarna `/vincent brain download`.

Zonder Ollama werkt Vincent ook, maar dan begrijpt hij alleen de eenvoudige opdrachten hieronder.

## Praten en opdrachten

Typ gewoon in de chat. Nederlands begrijpt hij ook, hij antwoordt in het Engels.

| Wat je typt | Wat hij doet |
|---|---|
| `get me 10 iron` / `haal 10 ijzer voor mij` | verzamelt of craft het en brengt het |
| `craft a stone pickaxe` | maakt het voor zichzelf |
| `build a house` / `build a big house` / `build a stone tower` | verzamelt materiaal en bouwt |
| `get some food` | jaagt en kookt |
| `put your stuff in the chest` | legt zijn spullen in een kist in de buurt |
| `follow me` / `stay` / `come here` / `stop` | volgen, wachten, komen, stoppen |
| `do your own thing` | speelt zelfstandig verder in jouw buurt |

Overige commando's: `/vincent status`, `join`, `leave`, `come` (teleporteert), `stop`, `study` (leer alle mods nu), `guides <vraag>`, `lookup <naam>`, `forget`, `brain`.

## Mods en handboeken

Bij elke start leest Vincent de handboeken van alle mods die dan geïnstalleerd zijn: Patchouli, Modonomicon, andere
handboekmappen, Ponder-teksten en tooltips, en FTB Quests. Recepten en drops leest hij uit het spel zelf. Wissel je van mods, dan past hij zich dus aan.

Mods zonder handboek zoekt hij één keer op bij Modrinth. In rustige momenten maakt hij per mod eigen notities; met `/vincent study`
doet hij dat meteen. Die kennis staat in `config/vincent/mods.json` en geldt voor al je werelden.

Weet hij iets niet, dan zoekt hij de naam op bij Modrinth, de Minecraft Wiki en de FTB-wiki. Alleen de naam van de mod of het item
wordt verstuurd, nooit jullie chat. Uitzetten kan met `lookThingsUpOnline = false`.

Machines uit mods (zoals een press van Create) kan hij uitleggen, maar nog niet zelf bedienen.

## Instellingen

`config/vincent-common.toml`: model, spraakzaamheid, hoe ver hij van je weg mag, of hij uit je kisten mag pakken en of hij mag teleporteren.
Zijn geheugen staat per wereld in `<wereld>/vincent/memory.json`.

## Zelf bouwen

`./gradlew build` (Java 17). De jar komt in `build/libs`.
`./gradlew runServer "-Pselftest=surv;24000;fast"` speelt een testscenario af met een nagemaakte vriend; die testcode zit niet in de gewone jar.
