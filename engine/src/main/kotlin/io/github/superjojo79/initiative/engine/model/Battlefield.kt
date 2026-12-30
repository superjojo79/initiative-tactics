package io.github.superjojo79.initiative.engine.model

/** Élément interactif ou décor posé sur un hexagone. */
sealed interface Feature {
    val id: Int
    val type: FeatureType
    val tag: String?
}

/** Caisse explosive : détruite, elle explose (rayon 1, 4 dégâts). */
data class Explosive(
    override val id: Int,
    override val tag: String? = null,
    val hp: Int = 4,
    val maxHp: Int = 4,
) : Feature {
    override val type: FeatureType get() = FeatureType.EXPLOSIVE
}

/** Console pirate : utilisée par une unité adjacente (1 PA). */
data class Console(
    override val id: Int,
    override val tag: String? = null,
    val effect: ConsoleEffect,
    val group: Int = 0,
    val targetFeatureId: Int? = null,
    val reusable: Boolean = false,
    val used: Boolean = false,
) : Feature {
    override val type: FeatureType get() = FeatureType.CONSOLE
}

/** Tourelle automatique : tire seule en fin de manche, peut être piratée au contact. */
data class Turret(
    override val id: Int,
    override val tag: String? = null,
    val side: Side = Side.ENEMY,
    val hp: Int = 5,
    val maxHp: Int = 5,
    val power: Int = 3,
    val range: Int = 4,
    val active: Boolean = true,
) : Feature {
    override val type: FeatureType get() = FeatureType.TURRET
}

/** Générateur de champ : +1 couvert aux unités alliées dans son rayon tant qu'il est actif. */
data class Generator(
    override val id: Int,
    override val tag: String? = null,
    val side: Side = Side.ENEMY,
    val hp: Int = 8,
    val maxHp: Int = 8,
    val active: Boolean = true,
    val radius: Int = 2,
) : Feature {
    override val type: FeatureType get() = FeatureType.GENERATOR
}

/** Balise : repère décoratif ou objectif, traversable. */
data class Beacon(
    override val id: Int,
    override val tag: String? = null,
) : Feature {
    override val type: FeatureType get() = FeatureType.BEACON
}

/** Pont d'énergie posé sur du vide : traverseable uniquement quand il est actif. */
data class Bridge(
    override val id: Int,
    override val tag: String? = null,
    val group: Int = 0,
    val active: Boolean = false,
) : Feature {
    override val type: FeatureType get() = FeatureType.BRIDGE
}

/** Barrière d'énergie déployée : infranchissable, bloque la vue, fournit un demi-couvert. */
data class Barrier(
    override val id: Int,
    override val tag: String? = null,
    val hp: Int = 6,
    val maxHp: Int = 6,
) : Feature {
    override val type: FeatureType get() = FeatureType.BARRIER
}

/** Case de la carte : terrain, élévation (0 ou 1) et élément éventuel. */
data class Tile(
    val terrain: TerrainType,
    val elevation: Int = 0,
    val feature: Feature? = null,
)

/** Grille de jeu immuable. */
data class Battlefield(
    val width: Int,
    val height: Int,
    val tiles: Map<Hex, Tile>,
) {
    fun tile(hex: Hex): Tile? = tiles[hex]

    fun contains(hex: Hex): Boolean = tiles.containsKey(hex)

    fun hexes(): List<Hex> = tiles.keys.toList()

    fun withTile(hex: Hex, tile: Tile): Battlefield = copy(tiles = tiles + (hex to tile))

    fun updateTile(hex: Hex, transform: (Tile) -> Tile): Battlefield {
        val current = tiles[hex] ?: return this
        return withTile(hex, transform(current))
    }

    companion object {
        /** Construit une grille [width] × [height] de tuiles identiques, ordonnée ligne par ligne. */
        fun grid(width: Int, height: Int, default: Tile = Tile(TerrainType.PLAIN)): Battlefield {
            val map = LinkedHashMap<Hex, Tile>(width * height)
            for (row in 0 until height) {
                for (col in 0 until width) {
                    map[Hex.fromOffset(col, row)] = default
                }
            }
            return Battlefield(width, height, map)
        }
    }
}
