package io.github.janhurn9400.liquidy.ui.common

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser
import io.github.janhurn9400.liquidy.data.Focus

private fun p(d: String) = PathParser().parsePathString(d).toPath()

// Material icons (Apache 2.0) on a 24 grid, standing in for the original's moon, person, bed and work badge
private val MOON = p("M12,3a9,9 0,1 0,9 9c0,-0.46 -0.04,-0.92 -0.1,-1.36a5.389,5.389 0,0 1,-4.4 2.26,5.403 5.403,0 0,1 -3.14,-9.8c-0.44,-0.06 -0.9,-0.1 -1.36,-0.1z")
private val PERSON = p("M12,12c2.21,0 4,-1.79 4,-4s-1.79,-4 -4,-4 -4,1.79 -4,4 1.79,4 4,4zM12,14c-2.67,0 -8,1.34 -8,4v2h16v-2c0,-2.66 -5.33,-4 -8,-4z")
private val BED = p("M7,13c1.66,0 3,-1.34 3,-3S8.66,7 7,7s-3,1.34 -3,3 1.34,3 3,3zM19,7h-8v7H3V5H1v15h2v-3h18v3h2v-9c0,-2.21 -1.79,-4 -4,-4z")
private val WORK = p("M20,6h-4V4c0,-1.11 -0.89,-2 -2,-2h-4c-1.11,0 -2,0.89 -2,2v2H4c-1.11,0 -1.99,0.89 -1.99,2L2,19c0,1.11 0.89,2 2,2h16c1.11,0 2,-0.89 2,-2V8c0,-1.11 -0.89,-2 -2,-2zM14,6h-4V4h4v2z")

fun focusGlyph(f: Focus?): Path = when (f) { Focus.Personal -> PERSON; Focus.Sleep -> BED; Focus.Work -> WORK; else -> MOON }
