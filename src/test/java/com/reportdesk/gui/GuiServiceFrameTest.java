/*
 * ReportDesk - Enterprise-grade player reporting and evidence system.
 * Copyright (C) 2026 William
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package com.reportdesk.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

/**
 * Covers the two pure helpers behind the two-tone menu frame: the perimeter test that decides
 * which slots form the brand border and which are the interior background, and the material-name
 * parser used to fall back safely when a configured material name is invalid.
 */
class GuiServiceFrameTest {

  @Test
  void everySlotOfTheTopRowIsBorder() {

    for (int slot = 0; slot <= 8; slot++) {

      assertTrue(GuiService.isFrameBorder(slot), "slot " + slot + " must be border");
    }
  }

  @Test
  void everySlotOfTheBottomRowIsBorder() {

    for (int slot = 45; slot <= 53; slot++) {

      assertTrue(GuiService.isFrameBorder(slot), "slot " + slot + " must be border");
    }
  }

  @Test
  void firstAndLastColumnOfMiddleRowsAreBorder() {

    for (int slot = 9; slot <= 44; slot += 9) {

      int rowStart = slot;

      int rowEnd = slot + 8;

      assertTrue(GuiService.isFrameBorder(rowStart));

      assertTrue(GuiService.isFrameBorder(rowEnd));
    }
  }

  @Test
  void interiorSlotsAreNotBorder() {

    // Row 2 (19-25) interior: columns 1..7 are background, the frame columns are border.
    assertFalse(GuiService.isFrameBorder(20));

    assertFalse(GuiService.isFrameBorder(24));

    assertFalse(GuiService.isFrameBorder(31));

    assertFalse(GuiService.isFrameBorder(40));
  }

  @Test
  void validMaterialNamesResolve() {

    assertEquals(
        Material.LIGHT_BLUE_STAINED_GLASS_PANE,
        GuiService.safeMaterial("LIGHT_BLUE_STAINED_GLASS_PANE", null));

    // Parsing is case-insensitive and trims surrounding whitespace.
    assertEquals(
        Material.LIGHT_GRAY_STAINED_GLASS_PANE,
        GuiService.safeMaterial(" light_gray_stained_glass_pane ", null));
  }

  @Test
  void blankAndInvalidMaterialNamesReturnTheFallback() {

    Material fallback = Material.GRAY_STAINED_GLASS_PANE;

    assertEquals(fallback, GuiService.safeMaterial(null, fallback));

    assertEquals(fallback, GuiService.safeMaterial("", fallback));

    assertEquals(fallback, GuiService.safeMaterial("   ", fallback));

    assertEquals(fallback, GuiService.safeMaterial("not-a-real-material", fallback));
  }
}
