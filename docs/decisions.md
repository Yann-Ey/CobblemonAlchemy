# Décisions

## Choisies par Yann
- 22/12/2026 : on combine des **éléments** (façon Infinite Craft), pas deux blocs.
- 22/12/2026 : l'atelier est une table d'alchimiste en textures 16x16, avec des clins d'œil Pokémon (dessinée par `tools/art/workshop_table.py`).
- 22/12/2026 : affichage en jeu sans panneau ni barre en haut : l'heure, puis la tête de chaque joueur et ses éléments. Une touche (H) le cache.
- 22/12/2026 : ombre derrière chaque Pokémon de l'atelier.
- 22/12/2026 : bois calme partout (Yann : « planches trop détaillées ») : lames de 16 pixels, presque unies, sans clous.
- 22/12/2026 : menu en stand de fête foraine, repris du code commun de CobblemonShinyRace (`FairGui`, `FairButton`, `SetupScreen`).
- 22/12/2026 : contour de la Poké Ball toujours blanc ; la rareté se lit dans la couleur du nom du Pokémon.
- 22/12/2026 : écran de duel plein cadre, Panthéon du gagnant, notifications sans cadre (style commun à tous les mods, repris de CobblemonShinyRace).

## Choix par défaut de Claude (modifiables)
- 5 éléments de départ, 60 min, 5 niveaux d'expérience offerts, pas de starter.
- Coût d'un Pokémon : 1 niveau (commun), 3 (rare), 8 (légendaire). Les combinaisons d'éléments sont gratuites.
- Le Pokémon fabriqué est réservé 60 s à son créateur, puis volable.
- Chaque Ball du créateur réussit au moins à 100 % (commun), 75 % (rare) ou 30 % (légendaire) : à l'essai, 5 Balls de suite rataient un Magmar déjà payé 3 niveaux. Un voleur garde les chances de Cobblemon.
- Les huit badges de Kanto du rebord s'allument avec les éléments découverts.
- Annulation : contrôlée chaque seconde, PC compris. Une espèce que deux joueurs possèdent disparaît partout et ne peut plus être refaite de la partie. Seule l'espèce exacte compte, et on attend la fin d'un combat en cours. Les Pokémon d'avant la partie ne sont jamais touchés ; l'objet tenu est rendu.
- Cadenas : un seul Pokémon protégé par joueur, choix définitif. Le double de l'adversaire disparaît quand même. Si toute une équipe est annulée, l'autre joueur gagne sans combat.
- Indices : toutes les 10 minutes, chacun voit la silhouette d'un Pokémon adverse encore annulable (jamais celui sous cadenas). Elle reste épinglée dans l'atelier.
- Un Pokémon fabriqué reste sur place jusqu'à sa capture (vu en jeu à deux : Magmar s'enfuyait à 26 blocs après une Ball ratée).
- Le choix de starter de Cobblemon est coupé pendant la partie, sauf si l'option du menu l'offre.
- Au Panthéon, la recette de chaque Pokémon s'affiche sous lui (`alchemy/Recipe`) : trois étapes au plus, notées sur le Pokémon lui-même. Rien pour un Pokémon attrapé hors de l'atelier.
- Images des Pokémon : celles du pack de textures privé `fairground` s'il est installé, sinon les modèles 3D de Cobblemon. Jamais dans ce dépôt.
- Paire sans recette : « Ça ne donne rien ». Les paires déjà essayées sont grisées.
- La touche de combat de Cobblemon (R) est libérée toute seule au lancement : les raccourcis d'autres mods (Iris, JEI…) restés par défaut dessus sont retirés.
- Partie gardée dans `<monde>/cobblemonalchemy/partie.json` (toutes les 10 s). Au retour, elle attend en pause que tout le monde soit là ; `/alchemy resume` repart sans attendre. `/alchemy stop` l'efface.
- Le stade est lu en arrière-plan avec `ArenaFile`, sans tout garder en objets : `NbtIo.readCompressed` faisait planter le jeu à 2,5 Go de mémoire.

## Pas encore fait
Choix des 6 en 60 s, légendaires de l'add-on Complete Cobblemon Collection, grand livre (150 éléments, 500 Pokémon).
