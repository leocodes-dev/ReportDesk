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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Regression guard for a binary incompatibility seen on Paper 1.21.11: that core turned {@code
 * InventoryView} from an abstract class into an interface, so calling {@code
 * getView().getTopInventory()} from a plugin compiled against 1.20.1 raises {@code
 * IncompatibleClassChangeError} at runtime. The GUI must use {@code InventoryEvent#getInventory()}
 * instead, which is a stable class-declared method whose semantics are exactly the top inventory.
 */
class GuiBinaryCompatibilityTest {

  @Test
  void guiHandlersNeverCallInventoryViewMethodsDirectly() throws IOException {
    for (Class<?> type : List.of(GuiClickListener.class, GuiService.class)) {
      byte[] bytes;
      try (InputStream stream = type.getResourceAsStream(type.getSimpleName() + ".class")) {
        assertNotNull(stream, "missing compiled class for " + type.getName());
        bytes = stream.readAllBytes();
      }

      // A class can only invoke a method whose name appears in its constant pool. If neither
      // handler refers to getTopInventory at all, the 1.20->1.21 class/interface switch cannot
      // affect them.
      String constantPool = new String(bytes, StandardCharsets.ISO_8859_1);
      assertFalse(
          constantPool.contains("getTopInventory"),
          type.getSimpleName() + " still calls InventoryView#getTopInventory directly");
      assertFalse(
          constantPool.contains("getBottomInventory"),
          type.getSimpleName() + " still calls InventoryView#getBottomInventory directly");
    }
  }
}
