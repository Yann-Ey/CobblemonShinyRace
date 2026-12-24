# Décisions

## Validées par Yann
- 2026-12-22 : version **1v1, vol de shiny et combat final** (la version solo existe déjà en français). Voler = capturer avant l'autre ; un shiny déjà capturé ne se vole pas.
- Règles communes à ses mods : pas de filet de sécurité, tout en français, stade du mod gambling (non redistribuable, hors dépôt), HUD masquable avec H.
- 2026-12-22 : direction artistique commune. **Menus** en stand de fête foraine (bois, store, fiches). **En jeu** minimaliste : pas de barre en haut, pas de bois, l'heure et les têtes en bas à droite, une étincelle et une distance au-dessus du shiny.
- 2026-12-22 : scènes validées par Yann sur vidéo : écran de duel « VS » façon jeux Pokémon, entrée de boss (silhouette, flash, nom géant), Panthéon à la place du podium, notifications avec une image et deux ou trois mots. Les autres annonces gardent l'enseigne en bois. Planches du menu simplifiées (« trop détaillées »).
- Images des Pokémon des scènes et de la barre de boss : pixel art de Pokémon Noir et Blanc, **jamais dans Git** (non redistribuable). Elles sont lues dans un pack de textures à part (`assets/fairground/textures/pokemon/<numéro>[s].png`, têtes dans `heads/`). Sans le pack, le modèle 3D de Cobblemon est utilisé.

## Choix par défaut de Claude (réversibles, dans la config ou le menu)
- Chances 1 / 3 / 10 / 30 / 100 % ; 3 défis par palier, les mêmes pour tous.
- Durée 2 h (1 à 3 h) ; légendaire final tiré au sort, au plus tard 15 min avant la fin.
- Sacrifice : 3 shiny relâchés = 1 défi, une fois par palier. Défi éclair toutes les 20 min, chance doublée 3 min.
- Mini-duel à mi-partie : le gagnant prend un shiny au perdant (seule façon de perdre un shiny capturé). Désactivable.
- Un shiny apparu reste au moins 2 min.
- Seul en jeu, le mod marche aussi : le légendaire apparaît près du joueur.
- Les défis s'affichent en maintenant Tab, et 7 s quand ils changent.
- La barre de boss du chrono n'est gardée que pour un client sans le mod.
- La touche de combat de Cobblemon (R) est libérée toute seule au lancement : les raccourcis d'autres mods (Iris, JEI…) restés par défaut dessus sont retirés.
- Partie gardée dans `<monde>/cobblemonshinyrace/partie.json` (toutes les 10 s). Au retour, elle attend en pause que tout le monde soit là ; `/shiny resume` repart sans attendre. `/shiny stop` l'efface.
- Les grands moments de la partie sont annoncés au mod B-roll s'il est installé (`BrollMarks`, côté client), pour les repères et les plans extérieurs ; ni paquet réseau ni dépendance en plus.
