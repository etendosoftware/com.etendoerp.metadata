/*
 *************************************************************************
 * The contents of this file are subject to the Etendo License
 * (the "License"), you may not use this file except in compliance with
 * the License.
 * You may obtain a copy of the License at
 * https://github.com/etendosoftware/etendo_core/blob/main/legal/Etendo_license.txt
 * Software distributed under the License is distributed on an
 * "AS IS" basis, WITHOUT WARRANTY OF ANY KIND, either express or
 * implied. See the License for the specific language governing rights
 * and limitations under the License.
 * All portions are Copyright © 2021-2026 FUTIT SERVICES, S.L
 * All Rights Reserved.
 * Contributor(s): Futit Services S.L.
 *************************************************************************
 */

package com.etendoerp.metadata.builders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.openbravo.database.ConnectionProvider;
import org.openbravo.erpCommon.utility.Utility;

/**
 * Tests {@link ToolbarBuilder#resolveButtonName}: the label of a toolbar button comes from its Classic
 * message in the language of the user, and the stored name is the answer when the message does not exist.
 */
class ToolbarBuilderButtonNameTest {
  private static final String SPANISH = "es_ES";
  private static final String NEW_RECORD = "New Record";

  private static final String KEY = "ETMETA_ToolbarButton_NEW";

  @Test
  void usesTheMessageInTheLanguageOfTheUser() {
    ConnectionProvider connection = mock(ConnectionProvider.class);
    try (MockedStatic<Utility> utility = Mockito.mockStatic(Utility.class)) {
      utility.when(() -> Utility.messageBD(connection, KEY, SPANISH, false)).thenReturn("Nuevo registro");

      assertEquals("Nuevo registro", ToolbarBuilder.resolveButtonName(connection, "NEW", SPANISH, NEW_RECORD));
    }
  }

  @Test
  void keepsTheStoredNameWhenThereIsNoMessage() {
    ConnectionProvider connection = mock(ConnectionProvider.class);
    try (MockedStatic<Utility> utility = Mockito.mockStatic(Utility.class)) {
      // Classic answers the key itself when the message does not exist
      utility.when(() -> Utility.messageBD(connection, KEY, "en_US", false)).thenReturn(KEY);

      assertEquals(NEW_RECORD, ToolbarBuilder.resolveButtonName(connection, "NEW", "en_US", NEW_RECORD));
    }
  }

  @Test
  void keepsTheStoredNameWhenTheMessageIsEmpty() {
    ConnectionProvider connection = mock(ConnectionProvider.class);
    try (MockedStatic<Utility> utility = Mockito.mockStatic(Utility.class)) {
      utility.when(() -> Utility.messageBD(connection, KEY, SPANISH, false)).thenReturn(" ");

      assertEquals(NEW_RECORD, ToolbarBuilder.resolveButtonName(connection, "NEW", SPANISH, NEW_RECORD));
    }
  }

  @Test
  void keepsTheStoredNameWhenTheButtonHasNoAction() {
    assertEquals("Custom", ToolbarBuilder.resolveButtonName(mock(ConnectionProvider.class), null, SPANISH, "Custom"));
  }
}
