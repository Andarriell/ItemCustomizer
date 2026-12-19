# Journal des changements

Toutes les versions d'ItemCustomizer, de la plus récente à la première. Les commandes sont écrites sous leur nom actuel,
`/icustom`, même quand une ancienne version affichait `/ic`.

Les jars publiés sont dans les [releases](https://github.com/Andarriell/ItemCustomizer/releases). Les versions antérieures à
la 0.23.2 ont servi aux essais et n'y sont pas.

## 0.39.0 — 2026-12-20

### Ajouté
- Rareté : Unique, Événement et Maudit s'ajoutent à n'importe quel palier (« Primordial » et « Maudit »), sur une ligne à eux sous celle du
  palier. Ils peuvent toujours se mettre seuls. Dans `raretes.yml`, `en-plus: true` fait d'un palier un ajout (7 au plus).
- Pack de ressources : `infobulles-combinees`, pour un cadre propre à chaque palier avec chaque ajout (voir le README). Sans lui, l'item montre
  le cadre de son palier.

### Modifié
- Menu Rareté : les paliers sont en haut, les ajouts ont leur rangée en dessous. Un clic sur un ajout déjà posé le retire.

### Corrigé
- Menu Rareté : quand un item avait perdu une seule de ses deux lignes (en-tête ou pied), le menu ne le disait pas.

**En mettant à jour** : rien à faire si `raretes.yml` n'a jamais été modifié, il est remplacé. Sinon il reste tel quel : pour que Unique,
Événement et Maudit se combinent, ajouter `en-plus: true` à chacun, puis `/icustom reload`. Les items déjà créés ne changent pas.

## 0.38.0 — 2026-12-19

### Ajouté
- Menu de l'objet : un clic droit sur « Nom et description » ouvre directement la description à écrire.

### Modifié
- Menu « Nom et description » : un clic gauche sur une ligne ouvre toute la description, avec ses numéros de ligne. « Ajouter une ligne »
  aussi, avec une ligne vide déjà numérotée à la fin. La fenêtre d'une seule ligne et le bouton « Tout écrire » ont disparu.
- Pour insérer une ligne, appuyer sur Entrée dans la fenêtre (à la place de Maj + clic droit).
- Un clic gauche sur une ligne ajoutée par la rareté ouvre le menu Rareté. `/icustom lore modifier` peut toujours en changer le texte.

### Corrigé
- Fenêtre de la description : dès 5 lignes, le bouton « Effets » sortait de l'écran. Les trois boutons sont sur une rangée, et au-delà de
  8 lignes le rendu en couleur ne s'affiche qu'avec « Voir le rendu ».
- Une description aux lignes nombreuses et larges pouvait s'ouvrir dans un champ vide.

**En mettant à jour** : rien à faire.

## 0.37.0 — 2026-12-19

### Ajouté
- « Tout écrire » : toute la description dans une seule fenêtre, avec les numéros de ligne. Chaque ligne garde ses effets, même après en
  avoir ajouté, retiré ou déplacé.
- Fenêtre d'une ligne : « Ligne précédente » et « Ligne suivante » enregistrent et passent à l'autre. « Effets » ouvre le menu des
  couleurs, pour le nom aussi.
- Effets d'une ligne : les autres lignes sont en haut du menu, à un clic. « Toutes les lignes » les règle d'un coup.
- « Voir le rendu » montre un texte en couleur avant de l'enregistrer.

### Modifié
- Tout ce qui s'écrivait dans le chat s'écrit dans une fenêtre : nom, description, message, identifiant, modèle, texture de tête, don...
  Plus de délai pour répondre, et un texte refusé revient avec la raison, à corriger.
- Nom et description : le champ ne montre plus les balises. Corriger un mot garde les effets ; une balise écrite à la main les remplace.
- Menu « Nom et description » : le clic droit sur une ligne ouvre ses effets, Maj + clic droit insère une ligne au-dessus. C'était
  l'inverse.

### Corrigé
- Une ligne de description traduite par le jeu, posée par un autre plugin ou une commande, ne pouvait pas être ouverte pour la modifier.

**En mettant à jour** : rien à faire. La partie `saisie` de `config.yml` ne sert plus, elle peut être effacée.

## 0.36.0 — 2026-12-18

### Ajouté
- Recherche de « Créer un objet » (la boussole) : en français (« épée en diamant »), par ID (`minecraft:mace` donne cet item, seul) ou
  par groupe du jeu (`#swords`). Le mode « Prendre l'apparence » en profite aussi.
- `recherche.yml` : des mots à ajouter à ceux que la recherche connaît déjà.
- `/icustom creer <item>` : avec un ID, ouvre l'éditeur directement dessus ; avec autre chose, lance la recherche. Tab complète les ID.
  Un item en cours déjà modifié n'est remplacé qu'après un clic de confirmation.

### Modifié
- La recherche va dans tout Minecraft. Avant, elle ne sortait pas de la liste de `creation.yml` : ces items viennent maintenant en
  premier.
- Les résultats sont classés, du plus proche au plus lointain. Avant, ils étaient par ordre alphabétique.
- La recherche s'écrit dans une fenêtre au lieu du chat. Si elle ne trouve rien, la fenêtre revient avec la raison.

**En mettant à jour** : rien à faire, `recherche.yml` est créé au démarrage. Le commentaire en tête d'un ancien `creation.yml` dit encore
que la recherche se limite à cette liste ; ce n'est plus vrai.

## 0.35.0 — 2026-12-18

### Ajouté
- Pack de ressources : des textures pour les objets de la bibliothèque, un par un. Le README explique comment faire les siennes. Le
  réglage `objets: true` propose le pack à tous les joueurs, même s'il ne contient que cela.
- Pack de ressources : `retrait`, des pixels laissés devant chaque ligne d'infobulle quand `titre-centre` est sur `false`. Le texte passait
  sur les coins du cadre.

### Modifié
- Enregistrer un objet dans la bibliothèque donne aussi son identifiant aux exemplaires identiques que l'on a sur soi. Pris avant
  l'enregistrement, ils n'en avaient pas, donc pas la texture du pack. Ils ne comptent toujours pas dans une édition limitée.
- Après « Enregistrer », le menu reste sur l'objet de la bibliothèque : « Mettre à jour » remplace « Enregistrer », et « Prendre
  l'objet » en sort un vrai exemplaire, compté et certifié. Avant, il donnait une simple copie.

**En mettant à jour** : rien à faire, `objets` et `retrait` s'ajoutent à la partie `pack` de `config.yml`. Avec un pack qui a des
`largeurs` et `titre-centre: false`, le texte des infobulles avance de 8 pixels ; `retrait: 0` le remet comme avant. Un exemplaire pris avant
l'enregistrement et rangé dans un coffre reste sans identifiant : le reprendre dans la bibliothèque.

## 0.34.0 — 2026-12-18

### Ajouté
- Pack de ressources : `infobulle-menus`, un cadre d'infobulle pour les boutons des menus. L'item qu'on édite et ceux de la
  bibliothèque gardent la leur, celle que verront les joueurs.
- Menu « Rareté » : avec un pack qui a les cadres de palier, chaque palier montre le sien avant d'être choisi.

**En mettant à jour** : rien à faire, le réglage s'ajoute à la partie `pack` de `config.yml`, vide : les boutons gardent l'infobulle
ordinaire. Le cadre demande un pack prévu pour, décrit dans le README.

## 0.33.0 — 2026-12-18

### Ajouté
- Pack de ressources : `couleur-titre`, la couleur des titres sur le décor des menus. Ils étaient toujours beige clair, donc
  illisibles sur un décor clair. Le titre d'une suppression reste rouge, plus clair ou plus foncé selon cette couleur.

**En mettant à jour** : rien à faire, le réglage s'ajoute à la partie `pack` de `config.yml` avec la couleur d'avant.

## 0.32.0 — 2026-12-18

### Modifié
- `/icustom`, main vide, ouvre un accueil : « Créer un objet », « Bibliothèque », « Items des plugins ». Avant, la liste des items de
  base s'ouvrait directement. Elle reste accessible d'un coup avec `/icustom creer`.
- Un item en cours n'est plus rouvert d'office par `/icustom` : il a sa case dans l'accueil.

## 0.31.0 — 2026-12-18

### Ajouté
- Attributs : chacun a sa propre icône. Plus de la moitié n'avaient qu'une feuille de papier.
- Pack de ressources : `effets: true` remplace les fioles des menus par l'icône de chaque effet (attributs compris, quand un effet
  veut dire la même chose).
- Pack de ressources : `titre-centre: true` met le nom et le palier au milieu de l'infobulle, avec plus de place sous l'ornement
  du haut.

### Modifié
- Attributs : l'infobulle d'une icône ne montre plus les caractéristiques de l'item qui sert d'image.

**En mettant à jour** : les deux réglages s'ajoutent à la partie `pack` de `config.yml`, sur `false`. Ils demandent un pack prévu pour,
décrit dans le README.

## 0.30.0 — 2026-12-18

### Ajouté
- Pack de ressources, facultatif et éteint au départ, réglé dans `config.yml`, partie `pack`. Ce qu'il doit contenir est dans le
  README. Il peut apporter :
  - un décor autour des menus du plugin ;
  - un cadre d'infobulle par palier de rareté. Les items déjà créés en profitent : le cadre n'est pas écrit dans l'item, il est
    ajouté à ce que le serveur envoie.
- Qui n'a pas chargé le pack garde les menus et les infobulles de Minecraft. `obligatoire: true` en fait une condition pour entrer.

### Modifié
- Confirmation de suppression : le bouton « Oui, supprimer » rappelle l'identifiant de l'item.

**En mettant à jour** : rien à faire, la partie `pack` s'ajoute toute seule à la fin de `config.yml`, vide. La partie `decor` de la
0.29.0, restée une version d'essai, devient `pack` : y recopier `adresse` et `sha1`, et mettre `menus: true`.

## 0.28.1 — 2026-12-17

### Ajouté
- Rareté : « Divin », « Primordial » et « Astral », au même rang que « Céleste » (six étoiles). À choisir selon l'histoire de
  l'objet.

## 0.28.0 — 2026-12-17

### Ajouté
- Rareté : un septième palier, « Céleste », au-dessus de « Mythique ».
- Trois paliers à part, sans étoiles : « Unique », « Événement » et « Maudit ». Ils disent ce qu'est l'objet, pas s'il est plus
  rare qu'un autre.

### Modifié
- Nouvelles couleurs pour les six paliers d'origine, plus faciles à distinguer : « Épique » (violet) et « Mythique » (rouge) se
  confondaient, « Rare » passe du cyan au bleu. Leurs textes ne changent pas.

**En mettant à jour** : `raretes.yml` est remplacé tout seul s'il n'a jamais été modifié ; sinon il est laissé tel quel (pour avoir
la nouvelle charte : supprimer le fichier, puis `/icustom reload`). Les items déjà créés gardent leurs anciennes couleurs, qui sont
écrites dedans. Pour en mettre un à jour : recliquer sur son palier dans le menu, puis l'enregistrer.

## 0.27.1 — 2026-12-17

### Modifié
- Fenêtre de commande : le décor s'assombrit derrière et les textes sont plus clairs, pour rester lisibles devant la neige ou
  le ciel. C'est seulement à l'écran de celui qui écrit : il ne reçoit aucun effet.

## 0.27.0 — 2026-12-17

La 0.26.0 n'est jamais sortie : ses changements sont ici.

### Ajouté
- La commande d'un item s'écrit dans une fenêtre, comme celle du bloc de commande, et plus dans le chat : un champ, la liste des
  commandes permises, « Terminé » et « Annuler ». Si la commande est refusée, la fenêtre se rouvre avec le texte et la raison.
- Clic droit sur une commande déjà dans l'item : la modifier, sans la retirer ni la réécrire.

### Retiré
- L'action « Commande du joueur », lancée avec ses propres permissions. Il ne reste que « Commande console », qui marche pour
  tout le monde. Comme c'est la console qui la lance, il faut dire pour qui : `spawn {joueur}`, et non `spawn`.

**En mettant à jour** : un item qui a déjà une « Commande du joueur » ne fait plus rien à ce déclencheur, sans être usé ni
consommé. Le menu des actions et `/icustom info` le signalent ; un clic droit sur l'action la refait en « Commande console ».

## 0.25.0 — 2026-12-17

### Sécurité
- Un item ne peut plus lancer n'importe quelle commande, seulement celles de la liste `commandes-permises` de `config.yml` :
  `give`, `effect`, `xp`, `spawn`, `home` et `warp` au départ. Avant, un compte avec `itemcustomizer.staff` pouvait créer un
  item qui le rendait opérateur, ou en piéger un pour un admin.
- La liste ne se change que dans le fichier, pas en jeu. `op` est toujours refusée ; les commandes trop puissantes (`lp`,
  `execute`, `sudo`...) doivent y être écrites en entier.
- La console note qui a essayé de mettre une commande non permise dans un item.

### Ajouté
- Le menu des actions montre les commandes permises, et signale celles d'un item qui ne le sont plus. `/icustom info` aussi.

### Corrigé
- Avec CMI, une action `effect give ...` ne faisait rien : CMI remplace `/effect` par le sien. C'est maintenant celui de
  Minecraft qui est lancé.
- Une option ajoutée à `config.yml` par une mise à jour arrivait sans ses explications.

**En mettant à jour** : les items déjà créés sont concernés. Si l'un d'eux lance une commande absente de la liste, il ne fait
plus rien à ce clic, sans être usé ni consommé, et la console dit laquelle. Pour la permettre : ajouter son nom à
`commandes-permises`, puis `/icustom reload`.

## 0.24.0 — 2026-12-17

### Modifié
- L'éditeur de recettes de TheBrewingProject, les ingrédients de brassage et les indices de BreweryRecipes ne font plus partie
  de la version partagée : ils ne sont plus proposés dans les menus ni les commandes. Ils restent réservés au serveur pour
  lequel ils ont été écrits.
- Les items des autres plugins sont toujours pris en charge : boissons de TheBrewingProject dans « Créer un objet », plugin
  d'origine, boissons scellées, bouteille souvenir, protection contre le tonneau et l'alambic.

### Corrigé
- Une faute de frappe dans `config.yml` le faisait remplacer par les réglages d'origine au démarrage suivant. Il est
  maintenant laissé tel quel, avec une erreur dans la console.

**En mettant à jour** : les recettes déjà faites restent dans TheBrewingProject et continuent de marcher. Une recette encore
« en test » reste réservée à l'équipe ; pour l'ouvrir aux joueurs, la retirer de `recettes-en-test.yml`, puis
`/icustom reload`.

## 0.23.4 — 2026-12-17

### Corrigé
- Avec CMI, la touche Tab après `/icustom` ne proposait plus rien quelques secondes après le démarrage : CMI remplace la
  complétion de `/ic`, et les deux noms partageaient la même. `/ic` est maintenant une commande à part.
- Recettes : un effet aux bornes inversées (`poison/1-0/20-0`) était annoncé « illisible » et il fallait le recréer.
  TheBrewingProject charge ces effets sans rien dire, puis échoue quand un joueur boit la boisson. L'éditeur explique
  maintenant le problème, et ouvrir l'effet puis « Valider » le remet à l'endroit (`poison/0-1/0-20`).

## 0.23.3 — 2026-12-17

### Modifié
- Les menus, les messages et la console affichent toujours `/icustom`. CMI intercepte le `/ic` des joueurs même quand la
  commande appartient à ItemCustomizer, et aucune détection n'est fiable.
- Cadre de démarrage : un second logo, en caractères ordinaires, quand la fenêtre de Paper est ouverte (sa police déforme les
  blocs du premier) ou que la console ne sait pas les afficher.

## 0.23.2 — 2026-12-17

Première version publiée sur GitHub.

### Modifié
- Le lien du plugin mène au profil GitHub de l'auteur.

### Ajouté
- Licence MIT (ajoutée au dépôt juste après la publication du jar).

## 0.23.1 — 2026-12-17

### Modifié
- Logo du cadre de démarrage dans un style « Tron », en bleu néon.

## 0.23.0 — 2026-12-17

### Ajouté
- Un cadre dans la console, une fois tous les plugins chargés : version, bibliothèque, raretés, état de la clé des pouvoirs,
  liaisons avec TheBrewingProject et BreweryRecipes. Ce qui ne marche pas est en rouge.

### Modifié
- Ce cadre remplace les messages de démarrage écrits un par un. `/icustom reload` résume le résultat en une ligne.

## 0.22.0 — 2026-12-17

### Modifié
- **Quatre permissions**, chacune comprenant la précédente : `utiliser`, `animateur` (nouvelle), `staff`, `admin`.
  - `animateur` ouvre la bibliothèque, prend et donne les items, sauf ceux qui lancent des commandes.
  - `staff` peut maintenant mettre des commandes dans les items, ce qui équivaut à un accès console.
  - Supprimer de la bibliothèque passe de `staff` à `admin`.
- Les cases et les commandes auxquelles on n'a pas droit sont masquées ou grisées, avec la permission qui manque.

### Ajouté
- La console note qui met une commande dans un item, et laquelle.

**En mettant à jour** : relire la liste des personnes qui ont `itemcustomizer.staff`.

## 0.21.0 — 2026-12-17

### Ajouté
- Case « Supprimer un item » dans la bibliothèque, et un écran de confirmation Oui / Non qui prévient de ce qui sera perdu
  (compteur d'une édition limitée, recettes qui utilisent l'item). Le raccourci, la fiche et `/icustom supprimer` passent par
  le même écran ; la console supprime sans demander.

## 0.20.3 — 2026-12-17

### Corrigé
- Un item essayé en créatif restait en recharge une fois en survie, et semblait ne pas marcher. L'équipe en créatif n'a plus
  ni recharge ni utilisation décomptée (réservé aux admins si l'item lance des commandes).

### Ajouté
- `/icustom info` dit ce que fait l'item, la recharge restante, ou « Aucun pouvoir ».
- L'équipe est prévenue quand une zone protégée ou un autre plugin bloque le clic.

## 0.20.2 — 2026-12-17

### Corrigé
- Un livre de connaissance personnalisé était détruit au clic droit en survie s'il n'avait pas d'action au clic droit, ou si ses
  pouvoirs venaient d'un serveur avec une autre clé.

## 0.20.1 — 2026-12-13

### Corrigé
- Les menus et les messages citaient `/ic` même quand un autre plugin (CMI) avait pris cette commande.

## 0.20.0 — 2026-12-13

### Ajouté
- Liaison avec **BreweryRecipes** : case « Indices pour les joueurs » sur une recette. Papier lisible ou gribouillis, complet,
  codé, incertain ou écrit ivre, à prendre ou à donner à un joueur ou à tous ; livre de recettes.
- BreweryRecipes se recharge tout seul quand une recette est appliquée, ouverte ou mise en test.

## 0.19.0 — 2026-12-13

### Ajouté
- « Prendre l'objet » marche aussi pendant la modification d'un item de la bibliothèque ; l'exemplaire est compté.
- Case « Item en main » dans « Créer un objet ».

## 0.18.0 — 2026-12-12

### Modifié
- Trois permissions (`utiliser`, `staff`, `admin`) au lieu d'une vingtaine. Les anciennes permissions de détail n'existent plus.
- « Appliquer » une recette ne demande plus de permission de TheBrewingProject.

### Retiré
- Réglages `nom-max`, `ligne-max` et `lignes-max` de `config.yml`. `poids-max` reste.

## 0.17.2 — 2026-12-12

### Modifié
- Une seule rareté dans toute l'interface, celle de `raretes.yml`. Le menu Apparence proposait celle de Minecraft.

## 0.17.1 — 2026-12-12

### Corrigé
- « Vider la description » effaçait aussi la ligne de rareté.
- Une ligne insérée tout en haut séparait l'en-tête « Mythique » du reste de la rareté.
- « Style du nom » n'avait pas de case de rareté tant qu'aucun palier n'était choisi.

## 0.17.0 — 2026-12-12

### Modifié
- Plugin réservé à l'équipe : pour un joueur, la commande n'existe plus (ni aide, ni complétion, ni menu). Les pouvoirs des
  items reçus marchent toujours.

## 0.16.0 — 2026-12-12

### Ajouté
- Recettes **en test** : toute nouvelle recette, ou copie, n'est brassable que par l'équipe jusqu'à son ouverture aux joueurs.
  L'ouverture et la fermeture sont immédiates.

## 0.15.0 — 2026-12-12

### Ajouté
- Case « Prendre la boisson » dans l'éditeur de recette, dans la qualité choisie, sans avoir à la brasser.

## 0.14.0 — 2026-12-12

### Ajouté
- Case « Ingrédients de l'étape » sur la page de la recette, et ajout d'un ingrédient en cliquant dans son inventaire.

## 0.13.0 — 2026-12-12

### Modifié
- La rareté ajoute sa ligne de description et sa brillance, sans plus jamais toucher au nom. « Assortir à la rareté », dans
  « Style du nom », lui donne les couleurs du palier si on le demande.

### Corrigé
- La brillance restait en passant d'un palier brillant à un autre qui ne l'est pas.

## 0.12.0 — 2026-12-12

### Ajouté
- Case « Item en cours » dans les menus, pour revenir au dernier item ouvert. Même chose pour la recette en cours, au clic droit.

### Corrigé
- Un objet déjà enregistré dans la bibliothèque était encore considéré comme non enregistré.

## 0.11.0 — 2026-12-12

### Ajouté
- **Éditeur de recettes** pour TheBrewingProject (`/icustom recettes`) : créer, modifier, dupliquer et supprimer des recettes,
  avec leurs étapes, leurs ingrédients et des réglages par qualité. Le reste de `recipes.yml` n'est pas touché, et une
  sauvegarde est faite avant chaque écriture.

## 0.10.0 — 2026-12-12

### Ajouté
- Un item de la bibliothèque peut servir d'ingrédient de brassage, sous le nom `itemcustomizer:<id>`. Une imitation ne compte
  pas.

### Corrigé
- Sceller une boisson personnalisée à l'établi lui faisait perdre sa personnalisation : c'est maintenant refusé.

## 0.9.1 — 2026-12-12

### Corrigé
- « Prendre l'objet » laissait `{joueur}` et `{date}` tels quels.
- Les informations d'une boisson scellée ne s'affichaient pas.
- À la fin du délai de saisie, le texte tapé partait dans le chat public sans prévenir.

## 0.9.0 — 2026-12-10

### Ajouté
- Boissons scellées avec une étiquette, et bouteille souvenir : la bouteille vide garde le nom de la boisson, qui l'a bue et
  quand.
- Recette, qualité et score d'une boisson dans `/icustom info`, la bibliothèque et l'éditeur.
- Le tonneau et l'alambic refusent une boisson personnalisée, qu'ils effaceraient ; le chaudron refuse un item protégé.

## 0.8.0 — 2026-12-07

### Ajouté
- Modifier un item déjà dans la bibliothèque, en gardant son compteur et sa limite.
- Une fiche par item de la bibliothèque : modifier, prendre, donner, édition limitée, supprimer.

## 0.7.0 — 2026-12-07

### Ajouté
- Plugin d'origine des items, affiché et utilisable comme filtre dans la bibliothèque. Réglage `origines.ignorer`.
- Liaison avec **TheBrewingProject** : ses boissons dans « Créer un objet », par recette et par qualité.

## 0.6.1 — 2026-12-06

### Corrigé
- Aperçus du menu Style, qui montraient le résultat du clic au lieu de l'effet.

### Ajouté
- Bouton « Retour » dans la bibliothèque.

## 0.6.0 — 2026-12-06

### Ajouté
- Style du nom et des lignes sans écrire de balises : couleur, dégradé (14 tout prêts), gras, italique, souligné, barré.

## 0.5.0 — 2026-12-06

### Modifié
- Les nombres, couleurs, sons, effets et joueurs se choisissent dans des menus, plus dans le chat.

### Corrigé
- Le premier clic sur la rareté ne changeait rien.

## 0.4.0 — 2026-12-04

### Ajouté
- Actions au clic droit, au clic gauche, en frappant, en éliminant ou en consommant ; effets passifs.
- Protections : pas un ingrédient, pas d'enclume, pas posable, gardé à la mort, lié au joueur.
- Dons personnalisés (`{joueur}`, `{date}`, `{numero}`, `{max}`), éditions limitées, certificats d'authenticité signés.
- Paliers de rareté (`raretes.yml`), têtes et potions.

## 0.3.1 — 2026-12-04

### Modifié
- « Créer un objet » ne propose plus que des items pour le RP et les récompenses, choisis dans `creation.yml`.

## 0.3.0 — 2026-12-04

### Ajouté
- « Créer un objet » : partir de zéro, sans avoir l'item en main, dans un menu façon créatif.

## 0.2.0 — 2026-12-01

### Ajouté
- Menus Apparence, Enchantements, Attributs et Composants.
- Bibliothèque d'items, à prendre et à donner.
- Actions au clic, signées avec la clé du serveur pour qu'on ne puisse pas les fabriquer en créatif.

## 0.1.0 — 2026-12-01

Première version : nom et description de l'item en main, en couleur, par menu ou par commande.
