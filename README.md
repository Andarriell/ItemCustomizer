# ItemCustomizer

Plugin Paper pour créer des items personnalisés en jeu, par menus : objets RP, récompenses d'événement, items à pouvoirs.
Les items d'autres plugins se personnalisent aussi, et les boissons de
[TheBrewingProject](https://github.com/BreweryTeam/TheBrewingProject) sont proposées directement dans les menus.

## Ce qu'il fait

- **Éditeur en menus** : nom et description en couleur (MiniMessage ou `&c`), rareté, apparence, têtes, potions,
  enchantements, attributs.
- **Recherche** : l'item de base se trouve par son nom français ou anglais, son ID ou un groupe du jeu.
- **Pouvoirs** : actions au clic (messages, effets, commandes...), effets passifs, protections, recharge et nombre
  d'utilisations.
- **Bibliothèque** : items enregistrés, à prendre ou à donner ; `{joueur}`, `{date}`, `{numero}` et `{max}` sont remplacés
  au moment du don. Éditions limitées et certificats d'authenticité.
- **Items des autres plugins** : leur plugin d'origine est reconnu et sert de filtre dans la bibliothèque. Avec
  TheBrewingProject, les boissons se prennent depuis « Créer un objet », par recette et par qualité, scellées ou non, avec
  une bouteille souvenir si on veut. Un tonneau ou un alambic ne peut pas effacer une boisson personnalisée.

## Installation

| | Version |
|---|---|
| Paper | 26.2 |
| Java | 25 |
| TheBrewingProject (facultatif) | 3.3.3 |

Télécharger le jar dans les [releases](https://github.com/Andarriell/ItemCustomizer/releases) (ou le
[compiler](#compiler)), le mettre dans `plugins/`, en retirant l'ancienne version, et redémarrer le serveur. Au démarrage,
un cadre dans la console indique ce qui est chargé.

La commande est `/icustom` (nom complet : `/itemcustomizer`). Le raccourci `/ic` marche aussi, sauf avec CMI, qui le garde
pour lui.

## Permissions

Chaque niveau comprend le précédent.

| Permission | Par défaut | Permet |
|---|---|---|
| `itemcustomizer.utiliser` | tous | profiter des pouvoirs des items reçus |
| `itemcustomizer.animateur` | op | ouvrir la bibliothèque, prendre et donner ses items, sauf ceux qui lancent des commandes |
| `itemcustomizer.staff` | op | créer et modifier les items, éditions limitées, commandes dans les items (celles que `config.yml` permet) |
| `itemcustomizer.admin` | op | supprimer de la bibliothèque, `reload` |

Avec LuckPerms, par exemple : `/lp group <groupe> permission set itemcustomizer.animateur true`.

### Commandes lancées par les items

Dans le menu « Actions » d'un item, « Commande console » ouvre une fenêtre où l'écrire, comme celle du bloc de commande. Un clic
droit sur une commande déjà dans l'item la modifie.

C'est la console qui les lance, donc elles marchent même pour un joueur qui n'en a pas la permission. Écrire `{joueur}` à la
place du pseudo de celui qui utilise l'item : `give {joueur} diamond 3`, `spawn {joueur}`.

Un item ne peut lancer que les commandes listées dans `config.yml`, une par ligne, juste leur nom. Au départ :

```yaml
commandes-permises:
  - give
  - effect
  - xp
  - spawn
  - home
  - warp
```

Pour en ajouter une : écrire son nom dans la liste, puis `/icustom reload`. Ça ne se fait pas en jeu, exprès : un compte de
l'équipe volé ne peut pas s'en servir pour devenir opérateur.

> **Attention** : n'ajouter que des commandes sans danger.
> `op` est toujours refusée. Les autres commandes trop puissantes (`lp`, `execute`, `sudo`...) doivent être écrites en entier,
> par exemple `lp user {joueur} parent addtemp vip 1d` : seule cette commande exacte est alors permise.

## Commandes

| Commande | Rôle | Permission |
|---|---|---|
| `/icustom` | éditeur de l'item en main ; main vide, accueil (créer un objet, bibliothèque, items des plugins) ; bibliothèque pour un animateur | animateur |
| `/icustom biblio`, `/icustom liste` | bibliothèque en menu, liste des identifiants | animateur |
| `/icustom prendre <id> [quantité]` | prendre un item | animateur |
| `/icustom donner <joueur\|@a> <id> [quantité]` | donner un item, aussi depuis la console | animateur (pour `@a`, aussi `minecraft.command.selector`) |
| `/icustom info` | authenticité et protections de l'item en main | animateur |
| `/icustom creer [item]` | créer un item ; avec un ID (`minecraft:mace`), l'éditeur s'ouvre directement dessus | staff |
| `/icustom nom`, `/icustom lore` | changer son nom ou sa description | staff |
| `/icustom sauver <id> [remplacer]` | enregistrer l'item en main | staff |
| `/icustom edition <id> <nombre\|illimitee>` | édition limitée | staff |
| `/icustom supprimer <id>` | retirer de la bibliothèque | admin |
| `/icustom reload` | recharger les fichiers | admin |
| `/icustom aide` | les commandes auxquelles on a droit | animateur |

### Trouver un item de base

Dans « Créer un objet », la boussole ouvre une fenêtre de recherche. `/icustom creer` suivi du même texte fait pareil.

| Écrire | Trouve |
|---|---|
| `minecraft:mace` | cet item, seul |
| `épée en diamant`, `diamond sword` | les items qui ont tous ces mots, en français ou en anglais |
| `#swords` | les items d'un groupe (tag) du jeu ou d'un datapack |

La recherche va dans tout Minecraft et montre d'abord les items de `creation.yml`. Les noms français viennent d'un dictionnaire livré avec
le plugin, car le serveur ne connaît que les identifiants. S'il manque un mot, l'ajouter dans `recherche.yml`, puis
`/icustom reload` :

```yaml
mots:
  gourdin: "mace"
```

### Écrire un nom, une description

Tout ce qui s'écrit passe par une fenêtre. « Terminé » enregistre, « Annuler » ou Échap ne change rien. Un texte refusé n'est pas
perdu : la fenêtre revient avec la raison.

Dans « Nom et description » :

| Geste | Effet |
|---|---|
| Clic gauche sur une ligne | écrire la description : toutes les lignes dans une seule fenêtre |
| « Ajouter une ligne » | la même fenêtre, avec une ligne vide de plus à la fin |
| Clic droit sur une ligne | ses effets : couleur, dégradé, gras, italique... pour elle ou pour toutes les lignes |
| Maj + clic gauche sur une ligne | la supprimer |

Dans le menu de l'objet, un clic droit sur « Nom et description » ouvre directement la description.

- Le champ ne montre que les mots : en corriger un garde les effets. Le bouton « Effets » ouvre le menu qui les règle. Un texte dont les
  effets changent en route (`<red>Danger <gold>et or`) est montré avec ses balises.
- Une balise (`<red>`, `<gradient:red:gold>`) ou un code (`&c`) écrits à la main marchent aussi, et remplacent les effets d'avant.
- Dans la description, la touche Entrée ajoute une ligne où se trouve le curseur. Chaque ligne commence par son numéro (`3│ `), qui n'est
  jamais enregistré : il dit quels effets elle garde. En déplaçant une ligne, prendre son numéro avec elle ; une ligne ajoutée n'en a pas
  besoin. Les lignes de la rareté ne s'écrivent pas là : un clic gauche sur l'une d'elles ouvre le menu Rareté.
- Le rendu en couleur est au-dessus du champ. Quand la description est trop longue pour laisser les boutons à l'écran, il attend un clic sur
  « Voir le rendu ».

## Rareté

Le menu « Rareté » pose deux choses, ensemble ou séparément :

- un **palier** (Commun, Rare, Légendaire, Primordial...) : un seul par item ;
- un **ajout**, Unique, Événement ou Maudit : un seul aussi, en plus du palier.

Un item Primordial et Maudit se termine par ces deux lignes :

```
✦✦✦✦✦✦ Primordial
◆ Maudit
```

Les deux listes sont dans `raretes.yml`, avec leurs textes et leurs couleurs. Un ajout est un palier qui porte `en-plus: true`.

## Pack de ressources (facultatif)

Avec un pack de ressources à soi, on peut changer :

- la texture des objets de la bibliothèque, un par un ;
- le fond des menus du plugin ;
- le cadre d'infobulle de leurs boutons ;
- le cadre d'infobulle de chaque palier de rareté ;
- les fioles des menus, remplacées par l'icône de chaque effet.

**Aucun pack n'est fourni** : les images sont à dessiner, et tout est décrit dans [Faire son pack](#faire-son-pack). Chaque partie est
indépendante, on peut n'en faire qu'une. Dans `config.yml` :

```yaml
pack:
  adresse: "https://exemple.fr/mon-pack.zip"
  sha1: "empreinte SHA-1 du zip, 40 caractères"
  obligatoire: false
  menus: true
  couleur-titre: "#F3E2C0"
  effets: false
  objets: false
  infobulles: [commun, rare, epique]
  infobulles-combinees: false
  largeurs: []
  infobulle-menus: []
  titre-centre: false
  retrait: 8
```

| Réglage | Rôle |
|---|---|
| `adresse` | lien de téléchargement direct du zip, accessible aux joueurs ; vide : pas de pack |
| `sha1` | empreinte du zip, à changer à chaque fois que le fichier change |
| `obligatoire` | `true` : qui refuse le pack ne peut pas entrer |
| `menus` | `true` si le pack contient le [fond des menus](#fond-des-menus) |
| `couleur-titre` | couleur des titres sur ce fond, entre guillemets : claire sur un fond sombre, foncée sur un fond clair |
| `effets` | `true` si le pack contient les [icônes d'effets](#icônes-deffets) |
| `objets` | `true` si le pack contient des [textures d'objets](#textures-dobjets) |
| `infobulles` | paliers et ajouts de `raretes.yml` qui ont leur [cadre](#cadres-des-paliers) |
| `infobulles-combinees` | `true` si le pack contient aussi le [cadre de chaque palier avec chaque ajout](#palier-et-ajout-ensemble) |
| `largeurs` | [largeurs dessinées](#cadre-avec-un-ornement-au-milieu) pour ces cadres ; vide : un seul cadre, étiré |
| `infobulle-menus` | largeurs dessinées du [cadre des boutons](#cadre-des-boutons-de-menu) ; vide : infobulle ordinaire |
| `titre-centre` | `true` si le pack contient la police du [nom au milieu](#nom-au-milieu) ; demande des largeurs |
| `retrait` | sans `titre-centre`, pixels laissés [devant chaque ligne](#texte-écarté-des-coins) ; demande des largeurs |

Puis `/icustom reload`.

Seul celui qui a chargé le pack voit ces textures ; les autres gardent l'apparence de Minecraft. Les cadres d'infobulle ne sont
pas écrits dans les items : le serveur les ajoute à ce qu'il envoie. Les items déjà créés en profitent donc, et rien n'est à
défaire si le pack est retiré.

L'infobulle reste ordinaire, même avec le pack, dans les offres des marchands, sur un item montré dans le chat, et pour un item vu à
l'intérieur d'un sac.

Le pack est proposé à tous les joueurs dès que `objets` vaut `true` ou qu'un palier a son cadre d'infobulle. Sinon, il ne sert qu'aux
menus et n'est proposé qu'à ceux qui ont `itemcustomizer.animateur` ou plus.

### Faire son pack

Un pack est un dossier mis en zip, avec `pack.mcmeta` à la racine du zip (et non dans un sous-dossier). Les images sont des PNG. Pour
partir de celles du jeu, ouvrir `.minecraft/versions/26.2/26.2.jar` comme un zip : le coffre est dans
`assets/minecraft/textures/gui/container/generic_54.png`, l'infobulle dans `assets/minecraft/textures/gui/sprites/tooltip/`.

Dans `pack.mcmeta` :

```json
{
  "pack": {
    "description": "Mon pack ItemCustomizer",
    "min_format": 88,
    "max_format": 200
  }
}
```

Une fois le zip fait :

1. Le mettre en ligne, à une adresse qui télécharge directement le fichier.
2. Calculer son empreinte : `Get-FileHash -Algorithm SHA1 mon-pack.zip` dans PowerShell, `sha1sum mon-pack.zip` sous Linux.
3. Écrire l'adresse et l'empreinte dans `config.yml`, puis `/icustom reload`.

Pour un essai sur son propre PC, `python -m http.server 8123 --bind 127.0.0.1` lancé dans le dossier du zip suffit, avec l'adresse
`http://127.0.0.1:8123/mon-pack.zip`. Si un damier violet apparaît, une image demandée par `config.yml` manque dans le pack ou porte un
autre nom.

### Fond des menus

Réglage : `menus: true`. Une image par hauteur de menu, de 3 à 6 rangées. Si une taille manque, ces menus gardent le coffre ordinaire.

| Rangées | Image | Taille |
|---|---|---|
| 3 | `menu3.png` | 176 × 168 |
| 4 | `menu4.png` | 176 × 186 |
| 5 | `menu5.png` | 176 × 204 |
| 6 | `menu6.png` | 176 × 222 |

L'image remplace tout le coffre, donc elle doit contenir les cases. Minecraft impose leur place. Chaque case fait 18 × 18 pixels,
bordure comprise, et la première commence à 7 pixels du bord gauche :

- cases du menu : à partir de 17 pixels du haut ;
- inventaire du joueur : 3 rangées, à partir de 18 × rangées + 30 ;
- barre du bas : à 18 × rangées + 88.

Le titre est écrit par-dessus, à 6 pixels du haut, centré sur le menu et coupé à 126 pixels.

Mettre les images dans `assets/itemcustomizer/textures/font/`, puis créer deux fichiers.

`assets/itemcustomizer/font/decor.json` :

```json
{
  "providers": [
    {"type": "space", "advances": {"\uE100": -8, "\uE101": -169}},
    {"type": "bitmap", "file": "itemcustomizer:font/menu3.png", "height": 168, "ascent": 13, "chars": ["\uE003"]},
    {"type": "bitmap", "file": "itemcustomizer:font/menu4.png", "height": 186, "ascent": 13, "chars": ["\uE004"]},
    {"type": "bitmap", "file": "itemcustomizer:font/menu5.png", "height": 204, "ascent": 13, "chars": ["\uE005"]},
    {"type": "bitmap", "file": "itemcustomizer:font/menu6.png", "height": 222, "ascent": 13, "chars": ["\uE006"]}
  ]
}
```

`assets/itemcustomizer/lang/en_us.json` :

```json
{
  "itemcustomizer.decor.3": "\uE100\uE003\uE101",
  "itemcustomizer.decor.4": "\uE100\uE004\uE101",
  "itemcustomizer.decor.5": "\uE100\uE005\uE101",
  "itemcustomizer.decor.6": "\uE100\uE006\uE101"
}
```

Chaque image est un caractère, dessiné par le titre du menu : un premier espace négatif recule jusqu'au bord gauche, un second ramène
au point de départ, où le titre est écrit.

**Image plus grande que le coffre**, qui dépasse de X pixels à gauche et de Y en haut, pour une largeur totale L : mettre `ascent` à
13 + Y, le premier espace à −(8 + X) et le second à 7 + X − L. La colonne de droite de l'image ne doit pas être entièrement transparente,
car le jeu ne la compterait pas.

**Image plus fine** : un caractère ne peut pas dépasser 256 pixels de côté. Au-delà, découper l'image en morceaux, un caractère chacun,
avec un espace négatif entre deux. `height` est la taille à l'écran : un morceau de 256 pixels avec `height` à 128 est deux fois plus
fin.

**Le mot « Inventaire »** est écrit par-dessus l'image. Pour l'enlever, vider sa traduction dans la langue des joueurs ; il disparaît
alors de tous les coffres. Pour le français, `assets/minecraft/lang/fr_fr.json` :

```json
{"container.inventory": ""}
```

### Cadres des paliers

Réglage : `infobulles: [rare, ...]`, avec les identifiants de `raretes.yml`. Dans
`assets/itemcustomizer/textures/gui/sprites/tooltip/infobulle/`, deux images par palier :

- `rare_background.png`, dessinée d'abord : le fond et le cadre ;
- `rare_frame.png`, par-dessus : le reste, ou une image transparente.

L'image dépasse le texte de 12 pixels de chaque côté, et le texte est toujours écrit par-dessus. Chacune a son fichier de découpe, qui dit
quels bords garder quand le jeu l'agrandit. Pour une image de 100 × 100 pixels, `rare_background.png.mcmeta` et
`rare_frame.png.mcmeta` :

```json
{"gui": {"scaling": {"type": "nine_slice", "width": 100, "height": 100, "border": 12, "stretch_inner": true}}}
```

`border` est la taille des coins, qui ne sont jamais déformés. Une image plus fine garde les mêmes nombres : pour `width` à 100, elle peut
faire 200 ou 400 pixels.

### Palier et ajout ensemble

Un item qui a un palier et un ajout (Rare et Maudit) montre le cadre de son palier. Pour lui en donner un à lui, mettre
`infobulles-combinees: true` et ajouter un dossier par palier, avec une paire d'images par ajout :
`infobulle/rare/maudit_background.png` et `infobulle/rare/maudit_frame.png`, chacune avec son `.mcmeta`. Avec des largeurs :
`infobulle/rare/maudit_170_background.png`, etc.

Il les faut pour **tous** les paliers et tous les ajouts de la liste `infobulles` : le jeu montre un damier violet à la place d'une image
absente.

### Cadre avec un ornement au milieu

Le jeu étire le milieu des bords, donc un ornement placé au centre serait déformé. Pour l'éviter, dessiner le cadre en plusieurs
largeurs et les donner dans `largeurs`, par exemple `[170, 200, 240]`. Le plugin prend la première où le texte tient et élargit
l'infobulle à cette taille exacte.

- Les fichiers s'appellent `rare_170_background.png`, `rare_170_frame.png`, `rare_200_background.png`, etc., avec leurs `.mcmeta`.
- L'ornement va dans `_frame`, dont `width` vaut la largeur plus 24 : 194 pour 170.
- Le fond peut être la même image pour toutes les largeurs, puisqu'il s'étire sans dommage.
- Le pack doit contenir la police qui sert à élargir, `assets/itemcustomizer/font/espaces.json` :

```json
{"providers": [{"type": "space", "advances": {
  "\uE000": 1, "\uE001": 2, "\uE002": 4, "\uE003": 8, "\uE004": 16,
  "\uE005": 32, "\uE006": 64, "\uE007": 128, "\uE008": 256, "\uE009": 512
}}]}
```

Par exemple, pour un ornement de 11 pixels de haut, `rare_170_frame.png.mcmeta`, avec une image de 194 × 13 :

```json
{"gui": {"scaling": {"type": "nine_slice", "width": 194, "height": 13,
  "border": {"left": 1, "top": 11, "right": 1, "bottom": 1}, "stretch_inner": true}}}
```

### Cadre des boutons de menu

Réglage : `infobulle-menus: [100, 170, 240]`. Même principe, toujours avec des largeurs et la police `espaces`, mais un dossier plus haut,
dans `assets/itemcustomizer/textures/gui/sprites/tooltip/` : `infobulle-menu_100_background.png`, `infobulle-menu_100_frame.png`, etc.
Beaucoup de boutons ont peu de texte : prévoir de petites largeurs.

Un objet montré pour lui-même (celui qu'on édite, ceux de la bibliothèque et des autres plugins) garde l'infobulle que verront les
joueurs, et chaque palier du menu « Rareté » montre son propre cadre.

### Texte écarté des coins

Réglage : `retrait: 8`, avec des largeurs. Le texte commence là où le jeu l'écrit, à 12 pixels du bord de l'image : des coins plus gros
passent dessous. Ce réglage avance le nom et chaque ligne de la description, de 0 à 40 pixels, pour les objets et pour les boutons de menu.
Il ne sert à rien avec `titre-centre: true`.

Les lignes que le jeu ajoute lui-même (enchantements, attributs, « Incassable », auteur d'un livre...) gardent leur place. La plupart se
masquent dans le menu « Apparence » de l'item.

### Nom au milieu

Réglage : `titre-centre: true`, avec des largeurs. Le nom et les lignes du palier sont mis au milieu, le nom 3 pixels plus bas, et une ligne
vide le suit. L'ornement du haut a ainsi plus de place : jusqu'à 11 pixels, il ne touche pas le nom, accents des majuscules compris.

Il faut pour cela une copie de la police du jeu, abaissée de 3 pixels, dans `assets/itemcustomizer/font/nom.json` :

1. Copier `assets/minecraft/font/include/default.json` depuis le jar du jeu.
2. Y réduire chaque `ascent` de 3 : 7 devient 4, 10 devient 7.
3. Ajouter `{"type": "reference", "id": "minecraft:include/space"}` au début de la liste `providers`, et
   `{"type": "reference", "id": "minecraft:default"}` à la fin : un symbole absent de la copie est alors écrit à sa hauteur habituelle.

Un nom que le jeu traduit, ou écrit dans un autre alphabet, reste à gauche.

### Icônes d'effets

Réglage : `effets: true`. La fiole des menus est remplacée par le modèle d'item `itemcustomizer:effet/NOM`, pour chaque effet de Minecraft
(`speed`, `strength`...). Il en faut un par effet : `assets/itemcustomizer/items/effet/NOM.json` et son modèle. Un pack peut
reprendre les images du jeu sans les copier, en ajoutant leur dossier `mob_effect` aux images d'items
(`assets/minecraft/atlases/items.json`, source de type `minecraft:directory`).

### Textures d'objets

Réglage : `objets: true`. Le pack reconnaît un objet à son identifiant de bibliothèque, celui de `/icustom donner`. Exemple avec une épée en
diamant enregistrée sous `epee_feu` ; trois fichiers à créer.

1. L'image, carrée, de 16, 32, 64 ou 128 pixels de côté, sur fond transparent :
   `assets/itemcustomizer/textures/item/objet/epee_feu.png`.

2. Le modèle, `assets/itemcustomizer/models/item/objet/epee_feu.json`. Le `parent` décide de la façon de le tenir : `minecraft:item/handheld`
   pour une arme ou un outil, `minecraft:item/handheld_mace` pour une masse, `minecraft:item/generated` pour le reste.

```json
{"parent": "minecraft:item/handheld", "textures": {"layer0": "itemcustomizer:item/objet/epee_feu"}}
```

3. Le choix, dans le fichier de l'objet de départ : ici `assets/minecraft/items/diamond_sword.json`. `on_true` est le modèle d'`epee_feu`,
   `on_false` celui de toutes les autres épées en diamant.

```json
{"model": {
  "type": "minecraft:condition",
  "property": "minecraft:component",
  "predicate": "minecraft:custom_data",
  "value": {"PublicBukkitValues": {"itemcustomizer:id": "epee_feu"}},
  "on_true": {"type": "minecraft:model", "model": "itemcustomizer:item/objet/epee_feu"},
  "on_false": {"type": "minecraft:model", "model": "minecraft:item/diamond_sword"}
}}
```

- Dans `on_false`, recopier ce que contient `model` dans le même fichier du jeu (`assets/minecraft/items/` du jar). Pour certains objets,
  comme l'arc, le trident ou la boussole, c'est bien plus qu'une ligne.
- Deux objets partis du même item : mettre une seconde condition dans le `on_false` de la première.
- Si l'item a un autre modèle choisi dans « Apparence », c'est le fichier de ce modèle qu'il faut compléter.

Pour une image différente dans l'inventaire et dans la main, faire deux modèles et remplacer `on_true` par :

```json
{
  "type": "minecraft:select",
  "property": "minecraft:display_context",
  "cases": [{"when": ["gui", "fixed", "on_shelf"],
             "model": {"type": "minecraft:model", "model": "itemcustomizer:item/objet/epee_feu-inventaire"}}],
  "fallback": {"type": "minecraft:model", "model": "itemcustomizer:item/objet/epee_feu"}
}
```

Sont reconnus les exemplaires sortis de la bibliothèque, et ceux que l'on a sur soi au moment d'enregistrer l'objet. Un exemplaire pris avant,
et rangé ailleurs, garde l'apparence de Minecraft : le reprendre dans la bibliothèque. Changer l'image ensuite suffit, les objets déjà donnés
suivent le pack.

## Fichiers (`plugins/ItemCustomizer/`)

| Fichier | Contenu |
|---|---|
| `config.yml` | réglages et commandes permises aux items, commentés dans le fichier |
| `creation.yml` | items proposés par « Créer un objet », montrés en premier par la recherche |
| `recherche.yml` | mots ajoutés à la recherche |
| `raretes.yml` | paliers de rareté |
| `bibliotheque.yml` | items enregistrés |
| `cle-actions.key` | **clé secrète** qui signe les pouvoirs et les certificats |

`cle-actions.key` ne doit jamais être partagée ni publiée : avec elle, on peut fabriquer un item qui lance les commandes
permises, ou une fausse récompense. Si elle est perdue, les pouvoirs des items existants ne fonctionnent plus. La sauvegarder
avec `bibliotheque.yml`.

## Compiler

Il faut un JDK 25.

```
./gradlew build
```

Le jar sort dans `build/libs/`. Sous Windows : `gradlew.bat build`.

## Versions

Ce qui change d'une version à l'autre est dans le [journal des changements](CHANGELOG.md).

## Licence

[MIT](LICENSE) : réutilisation et modification libres, en gardant le nom de l'auteur.

`src/test/resources/brewing/recipes.yml` vient de TheBrewingProject (MIT aussi), sa licence est à côté.
