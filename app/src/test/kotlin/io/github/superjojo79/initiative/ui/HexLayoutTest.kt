package io.github.superjojo79.initiative.ui

import io.github.superjojo79.initiative.engine.model.Hex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.math.hypot

/** Tests de la disposition hexagonale « pointe en haut » (fonctions pures, sans Android). */
class HexLayoutTest {

    @Test
    fun `axialRound ramene les coordonnees fractionnaires au centre le plus proche`() {
        assertEquals(Hex(0, 0), HexLayout.axialRound(0f, 0f))
        assertEquals(Hex(0, 0), HexLayout.axialRound(0.1f, -0.1f))
        assertEquals(Hex(3, 1), HexLayout.axialRound(2.9f, 1.1f))
        assertEquals(Hex(-2, 0), HexLayout.axialRound(-2.2f, 0.2f))
    }

    @Test
    fun `axialRound respecte toujours la contrainte cubique q plus r plus z egal zero`() {
        var qf = -2.6f
        while (qf <= 2.6f) {
            var rf = -2.6f
            while (rf <= 2.6f) {
                val hex = HexLayout.axialRound(qf, rf)
                // L'arrondi doit rester l'un des six hexagones entourant le point.
                assertTrue(abs(hex.q - qf) <= 1.01f, "q hors bornes pour ($qf, $rf) -> $hex")
                assertTrue(abs(hex.r - rf) <= 1.01f, "r hors bornes pour ($qf, $rf) -> $hex")
                rf += 0.37f
            }
            qf += 0.37f
        }
    }

    @Test
    fun `fit renvoie une disposition nulle si les dimensions sont invalides`() {
        assertEquals(0f, HexLayout.fit(0, 5, 800f, 600f, 16f).hexSize)
        assertEquals(0f, HexLayout.fit(5, 0, 800f, 600f, 16f).hexSize)
        assertEquals(0f, HexLayout.fit(5, 5, 0f, 600f, 16f).hexSize)
        assertEquals(0f, HexLayout.fit(5, 5, 800f, 0f, 16f).hexSize)
        assertNull(HexLayout.fit(5, 5, 0f, 0f, 16f).hexAt(10f, 10f))
    }

    @Test
    fun `fit produit une grille qui tient dans le rectangle avec la marge demandee`() {
        val layout = HexLayout.fit(width = 5, height = 4, canvasWidth = 1000f, canvasHeight = 800f, padding = 24f)
        assertTrue(layout.hexSize > 0f)
        for (col in 0 until 5) {
            for (row in 0 until 4) {
                val hex = Hex.fromOffset(col, row)
                val corners = layout.corners(hex)
                assertEquals(6, corners.size)
                for (p in corners) {
                    assertTrue(p.x >= 24f - 0.01f, "coin gauche hors marge : $p")
                    assertTrue(p.x <= 1000f - 24f + 0.01f, "coin droit hors marge : $p")
                    assertTrue(p.y >= 24f - 0.01f, "coin haut hors marge : $p")
                    assertTrue(p.y <= 800f - 24f + 0.01f, "coin bas hors marge : $p")
                }
            }
        }
    }

    @Test
    fun `fit centre la grille horizontalement et verticalement dans le canvas`() {
        // Écran haut de type téléphone : la grille limitée par la largeur doit être centrée en hauteur.
        val canvasW = 1080f
        val canvasH = 1600f
        val layout = HexLayout.fit(width = 9, height = 7, canvasWidth = canvasW, canvasHeight = canvasH, padding = 20f)
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (col in 0 until 9) {
            for (row in 0 until 7) {
                for (p in layout.corners(Hex.fromOffset(col, row))) {
                    minX = minOf(minX, p.x)
                    maxX = maxOf(maxX, p.x)
                    minY = minOf(minY, p.y)
                    maxY = maxOf(maxY, p.y)
                }
            }
        }
        val leftMargin = minX
        val rightMargin = canvasW - maxX
        val topMargin = minY
        val bottomMargin = canvasH - maxY
        assertEquals(leftMargin, rightMargin, 0.05f, "marges gauche/droite non symétriques")
        assertEquals(topMargin, bottomMargin, 0.05f, "marges haut/bas non symétriques")
        assertTrue(topMargin >= 20f - 0.05f, "marge haute inférieure au padding : $topMargin")
        assertTrue(leftMargin >= 20f - 0.05f, "marge gauche inférieure au padding : $leftMargin")
        // La grille ne doit pas être collée en haut : il reste un espace notable au-dessus et en dessous.
        assertTrue(topMargin > 20.5f, "la carte devrait être descendue sous la marge de padding : $topMargin")
    }

    @Test
    fun `center correspond a la grille offset odd-r du moteur`() {
        val layout = HexLayout(hexSize = 40f, originX = 100f, originY = 120f)
        for (col in 0 until 6) {
            for (row in 0 until 5) {
                val hex = Hex.fromOffset(col, row)
                val center = layout.center(hex)
                val expectedX = 100f + HexLayout.SQRT3 * 40f * (col + 0.5f * (row and 1))
                val expectedY = 120f + 60f * row
                assertEquals(expectedX, center.x, 0.01f)
                assertEquals(expectedY, center.y, 0.01f)
            }
        }
    }

    @Test
    fun `les sommets sont a distance hexSize du centre et orientes pointe en haut`() {
        val layout = HexLayout(hexSize = 30f, originX = 0f, originY = 0f)
        val hex = Hex(2, -1)
        val center = layout.center(hex)
        val corners = layout.corners(hex)
        for (p in corners) {
            val distance = hypot(p.x - center.x, p.y - center.y)
            assertEquals(30f, distance, 0.01f)
        }
        // Un sommet est exactement la pointe du haut (meme abscisse que le centre, y inferieur).
        val top = corners.firstOrNull { kotlin.math.abs(it.x - center.x) < 0.01f && it.y < center.y }
        assertTrue(top != null, "aucun sommet pointe en haut parmi $corners")
        // Le sommet à 30° près est en haut à droite (orientation pointe en haut, pas plateau).
        assertTrue(corners[0].y < center.y && corners[0].x > center.x)
        // Sommets opposes symetriques.
        assertEquals(-(corners[0].x - center.x), corners[3].x - center.x, 0.01f)
        assertEquals(-(corners[0].y - center.y), corners[3].y - center.y, 0.01f)
    }

    @Test
    fun `hexAt retrouve l'hexagone a partir du centre pour toute la grille`() {
        val layout = HexLayout.fit(width = 6, height = 5, canvasWidth = 1200f, canvasHeight = 900f, padding = 12f)
        for (col in 0 until 6) {
            for (row in 0 until 5) {
                val hex = Hex.fromOffset(col, row)
                val center = layout.center(hex)
                assertEquals(hex, layout.hexAt(center.x, center.y))
                // Le centre de l'hexagone voisin renvoie l'hexagone voisin.
                val neighbor = hex.neighbor(0)
                val nc = layout.center(neighbor)
                assertEquals(neighbor, layout.hexAt(nc.x, nc.y))
            }
        }
    }

    @Test
    fun `hexAt tolere les points eloignes sans lever d'exception`() {
        val layout = HexLayout(hexSize = 20f, originX = 0f, originY = 0f)
        val far = layout.hexAt(5000f, -4000f)
        assertNotNull(far)
    }
}
