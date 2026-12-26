<p align="center">
  <img src="docs/logo.png" width="256" alt="Logo de Cobblemon Shiny Race">
</p>

# Cobblemon Shiny Race

Course à deux vers 100 % de chances de shiny, dans un monde Cobblemon normal, puis combat au stade avec des shiny uniquement.

## Le principe
1. Tout le monde part à **0 %** : aucun shiny.
2. Cinq paliers de trois défis tirés au sort font monter la chance : **1, 3, 10, 30, puis 100 %**.
3. Un shiny appartient à **celui qui le capture** : on peut attraper celui de l'autre avant lui. Un shiny déjà capturé est protégé.
4. Le premier à 100 % reçoit une Master Ball et fait venir un **légendaire shiny** entre les joueurs.
5. À la fin du chrono : téléportation au stade et **combat final** au niveau 50.

En route : défis éclair, sacrifice de shiny pour valider un défi, et mini-duel à mi-partie.

## Installation
Fabric 1.21.1, Fabric API, Cobblemon 1.8.4 et ce mod, chez chaque joueur. `/shiny menu` règle et lance la partie.

## Commandes
| Commande | Effet |
|---|---|
| `/shiny menu` | menu de réglage et de lancement |
| `/shiny start [minutes]`, `/shiny stop`, `/shiny arena` | lancer, arrêter, passer au combat final |
| `/shiny defis` | mes défis en cours |
| `/shiny sacrifice [n]` | valider le défi n contre 3 shiny relâchés |
| `/shiny debug palier\|eclair\|legendaire\|duel\|seed` | déclencher un événement (test ou secours en tournage) |

Touche **H** : cacher ou montrer le HUD (modifiable dans les options de Minecraft). Maintenir **Tab** : mes défis et les shiny de chacun.

Pour avoir les Pokémon en pixel art dans les scènes et la barre de boss, chaque joueur active le pack `pokemon-pixel-art.zip` (privé, non redistribuable, donc absent du dépôt). Sans lui, ce sont les modèles 3D de Cobblemon.

## Développement
Règles : [AGENTS.md](AGENTS.md). Conception : [docs/conception.md](docs/conception.md). `./gradlew build runGametest` compile et teste.

## Logo

Dracaufeu shiny et le drapeau d'arrivée, photographiés dans le jeu avec le Studio photo de [BrollStudio](https://github.com/Yann-Ey/BrollStudio). Le modèle de Dracaufeu vient de [Cobblemon](https://modrinth.com/mod/cobblemon), sous licence [CC BY-NC 3.0](https://creativecommons.org/licenses/by-nc/3.0/deed.fr) : pas d'usage commercial du logo.
