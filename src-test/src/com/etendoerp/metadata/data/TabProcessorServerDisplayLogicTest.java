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
package com.etendoerp.metadata.data;

import static com.etendoerp.metadata.MetadataTestConstants.TEST_COLUMN_NAME;
import static com.etendoerp.metadata.MetadataTestConstants.TEST_DATE;
import static com.etendoerp.metadata.MetadataTestConstants.TEST_EXCEPTION;
import static com.etendoerp.metadata.MetadataTestConstants.TEST_PROPERTY_NAME;
import static com.etendoerp.metadata.MetadataTestConstants.TEST_TABLE_NAME;
import static com.etendoerp.metadata.MetadataTestConstants.TEST_TAB_ID;
import static com.etendoerp.metadata.MetadataTestConstants.TEST_WINDOW_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;
import static org.mockito.quality.Strictness.LENIENT;

import java.util.List;
import java.util.Map;

import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.openbravo.base.model.Entity;
import org.openbravo.base.model.ModelProvider;
import org.openbravo.base.model.Property;
import org.openbravo.dal.core.OBContext;
import org.openbravo.model.ad.access.FieldAccess;
import org.openbravo.model.ad.access.TabAccess;
import org.openbravo.model.ad.datamodel.Column;
import org.openbravo.model.ad.datamodel.Table;
import org.openbravo.model.ad.ui.Field;
import org.openbravo.model.ad.ui.Tab;
import org.openbravo.model.ad.ui.Window;

import com.etendoerp.metadata.builders.FieldBuilderWithColumn;
import com.etendoerp.metadata.utils.Utils;

/**
 * Tests that the fields of a tab are cached by what the display logic evaluated in the server shows right now, so a
 * change of a preference it reads (e.g. {@code @UomManagement@}) gives the fields of the new state (ETC-63).
 */
@MockitoSettings(strictness = LENIENT)
@ExtendWith(MockitoExtension.class)
class TabProcessorServerDisplayLogicTest {

  private static final String FIELD_ID_KEY = "fieldId";
  private static final String FIELD_ACCESS_ID = "fieldAccessId";
  private static final String TAB_FIELD_VALUE = "tabField";
  private static final String TEST_FIELD_NAME = "testFieldName";

  @Mock
  private Tab mockTab;
  @Mock
  private Field mockField;
  @Mock
  private FieldAccess mockFieldAccess;
  @Mock
  private Column mockColumn;
  @Mock
  private Table mockTable;
  @Mock
  private Window mockWindow;
  @Mock
  private Entity mockEntity;
  @Mock
  private Property mockProperty;
  @Mock
  private ModelProvider mockModelProvider;
  @Mock
  private OBContext mockOBContext;

  private MockedStatic<ModelProvider> staticModelProvider;
  private MockedStatic<OBContext> staticOBContext;
  private MockedStatic<Utils> staticUtils;

  @BeforeEach
  void setUp() {
    staticModelProvider = mockStatic(ModelProvider.class);
    staticOBContext = mockStatic(OBContext.class);
    staticUtils = mockStatic(Utils.class);

    staticModelProvider.when(ModelProvider::getInstance).thenReturn(mockModelProvider);
    staticOBContext.when(OBContext::getOBContext).thenReturn(mockOBContext);
    staticUtils.when(() -> Utils.evaluateDisplayLogicAtServerLevel(any(Field.class))).thenReturn(true);

    when(mockField.getColumn()).thenReturn(mockColumn);
    when(mockField.getTab()).thenReturn(mockTab);
    when(mockField.isActive()).thenReturn(true);
    when(mockField.getName()).thenReturn(TEST_FIELD_NAME);

    when(mockFieldAccess.getField()).thenReturn(mockField);
    when(mockFieldAccess.isActive()).thenReturn(true);

    when(mockColumn.getDBColumnName()).thenReturn(TEST_COLUMN_NAME);
    when(mockColumn.getTable()).thenReturn(mockTable);
    when(mockTable.getName()).thenReturn(TEST_TABLE_NAME);

    when(mockTab.getWindow()).thenReturn(mockWindow);
    when(mockWindow.getId()).thenReturn(TEST_WINDOW_ID);

    when(mockModelProvider.getEntity(TEST_TABLE_NAME)).thenReturn(mockEntity);
    when(mockEntity.getPropertyByColumnName(TEST_COLUMN_NAME)).thenReturn(mockProperty);
    when(mockProperty.getName()).thenReturn(TEST_PROPERTY_NAME);

    when(mockOBContext.toString()).thenReturn("testContext");
  }

  @AfterEach
  void tearDown() throws ReflectiveOperationException {
    staticModelProvider.close();
    staticOBContext.close();
    staticUtils.close();
    // The caches are static: a test must not see the fields another one cached
    clearCacheField("fieldCache");
    clearCacheField("fieldAccessCache");
  }

  private void clearCacheField(String fieldName) throws ReflectiveOperationException {
    java.lang.reflect.Field field = TabProcessor.class.getDeclaredField(fieldName);
    field.setAccessible(true);
    Object cache = field.get(null);
    if (cache instanceof Map) {
      ((Map<?, ?>) cache).clear();
    }
  }

  private static final String SERVER_DISPLAY_LOGIC = "@UomManagement@='Y'";

  /**
   * Makes the display logic evaluated in the server of {@code mockField} answer {@code visible}, as it does when
   * the preference it reads is enabled (true) or not (false).
   */
  private void serverDisplayLogicShows(boolean visible) {
    when(mockField.getId()).thenReturn(FIELD_ID_KEY);
    when(mockField.getDisplayLogicEvaluatedInTheServer()).thenReturn(SERVER_DISPLAY_LOGIC);
    staticUtils.when(() -> Utils.evaluateDisplayLogicAtServerLevel(any(Field.class))).thenReturn(visible);
  }

  /**
   * A preference read by the display logic evaluated in the server changes while the server runs: the fields of the
   * tab must be built again, not taken from the cache of the previous answer (ETC-63: Operative Quantity and
   * Alternative UOM never appeared after enabling UOM management).
   */
  @Test
  void testGetTabFieldsBuildsTheFieldsAgainWhenTheServerDisplayLogicChanges() throws JSONException {
    when(mockTab.getId()).thenReturn(TEST_TAB_ID);
    when(mockTab.getUpdated()).thenReturn(TEST_DATE);
    when(mockTab.getADFieldList()).thenReturn(List.of(mockField));
    JSONObject expectedJSON = new JSONObject();
    expectedJSON.put(FIELD_ID_KEY, TAB_FIELD_VALUE);

    try (MockedConstruction<FieldBuilderWithColumn> ignored = mockConstruction(FieldBuilderWithColumn.class,
        (mock, context) -> when(mock.toJSON()).thenReturn(expectedJSON))) {
      serverDisplayLogicShows(false);
      assertEquals(0, TabProcessor.getTabFields(mockTab).length());

      serverDisplayLogicShows(true);
      JSONObject enabled = TabProcessor.getTabFields(mockTab);
      assertTrue(enabled.has(TEST_PROPERTY_NAME));

      serverDisplayLogicShows(false);
      assertEquals(0, TabProcessor.getTabFields(mockTab).length(), "the fields hidden again must not come from the cache");
    }
  }

  /**
   * While the display logic evaluated in the server gives the same answer the cache is used: the key only changes
   * when a field is shown or hidden differently.
   */
  @Test
  void testGetTabFieldsReusesTheCacheWhileTheServerDisplayLogicKeepsItsAnswer() throws JSONException {
    when(mockTab.getId()).thenReturn(TEST_TAB_ID);
    when(mockTab.getUpdated()).thenReturn(TEST_DATE);
    when(mockTab.getADFieldList()).thenReturn(List.of(mockField));
    JSONObject expectedJSON = new JSONObject();
    expectedJSON.put(FIELD_ID_KEY, TAB_FIELD_VALUE);

    try (MockedConstruction<FieldBuilderWithColumn> builders = mockConstruction(FieldBuilderWithColumn.class,
        (mock, context) -> when(mock.toJSON()).thenReturn(expectedJSON))) {
      serverDisplayLogicShows(true);
      TabProcessor.getTabFields(mockTab);
      TabProcessor.getTabFields(mockTab);

      assertEquals(1, builders.constructed().size());
    }
  }

  /**
   * The same for the fields of a tab access (the role path): a change of the preference gives another set of fields.
   */
  @Test
  void testGetTabFieldsWithTabAccessBuildsTheFieldsAgainWhenTheServerDisplayLogicChanges() throws JSONException {
    TabAccess mockTabAccess = mock(TabAccess.class);
    when(mockTabAccess.getId()).thenReturn(TEST_TAB_ID);
    when(mockTabAccess.getUpdated()).thenReturn(TEST_DATE);
    JSONObject expectedJSON = new JSONObject();
    expectedJSON.put(FIELD_ACCESS_ID, "tabAccessField");

    try (MockedConstruction<FieldBuilderWithColumn> ignored = mockConstruction(FieldBuilderWithColumn.class,
        (mock, context) -> when(mock.toJSON()).thenReturn(expectedJSON))) {
      serverDisplayLogicShows(false);
      assertEquals(0, TabProcessor.getTabFields(mockTabAccess, List.of(mockFieldAccess)).length());

      serverDisplayLogicShows(true);
      assertTrue(TabProcessor.getTabFields(mockTabAccess, List.of(mockFieldAccess)).has(TEST_PROPERTY_NAME));
    }
  }

  /**
   * A field without display logic evaluated in the server adds nothing to the key, whatever the evaluation says.
   */
  @Test
  void testGetTabFieldsKeepsItsKeyForAFieldWithoutServerDisplayLogic() throws JSONException {
    when(mockTab.getId()).thenReturn(TEST_TAB_ID);
    when(mockTab.getUpdated()).thenReturn(TEST_DATE);
    when(mockTab.getADFieldList()).thenReturn(List.of(mockField));
    when(mockField.getDisplayLogicEvaluatedInTheServer()).thenReturn(null);
    JSONObject expectedJSON = new JSONObject();
    expectedJSON.put(FIELD_ID_KEY, TAB_FIELD_VALUE);

    try (MockedConstruction<FieldBuilderWithColumn> builders = mockConstruction(FieldBuilderWithColumn.class,
        (mock, context) -> when(mock.toJSON()).thenReturn(expectedJSON))) {
      TabProcessor.getTabFields(mockTab);
      TabProcessor.getTabFields(mockTab);

      assertEquals(1, builders.constructed().size());
      staticUtils.verify(() -> Utils.evaluateDisplayLogicAtServerLevel(any(Field.class)), times(1));
    }
  }

  /**
   * A display logic that cannot be evaluated does not break the request: the field adds nothing to the key and the
   * fields of the tab are built without it.
   */
  @Test
  void testGetTabFieldsDoesNotFailWhenTheServerDisplayLogicCannotBeEvaluated() {
    when(mockTab.getId()).thenReturn(TEST_TAB_ID);
    when(mockTab.getUpdated()).thenReturn(TEST_DATE);
    when(mockTab.getADFieldList()).thenReturn(List.of(mockField));
    when(mockField.getId()).thenReturn(FIELD_ID_KEY);
    when(mockField.getDisplayLogicEvaluatedInTheServer()).thenReturn(SERVER_DISPLAY_LOGIC);
    staticUtils.when(() -> Utils.evaluateDisplayLogicAtServerLevel(any(Field.class)))
        .thenThrow(new IllegalStateException(TEST_EXCEPTION));

    JSONObject result = TabProcessor.getTabFields(mockTab);

    assertNotNull(result);
    assertEquals(0, result.length());
  }
}
