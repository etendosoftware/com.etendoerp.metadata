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

import static com.etendoerp.metadata.MetadataTestConstants.DATASOURCE_NAME;
import static com.etendoerp.metadata.MetadataTestConstants.ETMETA_ON_GRID_LOAD;
import static com.etendoerp.metadata.MetadataTestConstants.ETMETA_ON_PARAMETER_CHANGE;
import static com.etendoerp.metadata.MetadataTestConstants.JS_EXPRESSION;
import static com.etendoerp.metadata.MetadataTestConstants.PARAMETER_ID;
import static com.etendoerp.metadata.MetadataTestConstants.READONLY_LOGIC;
import static com.etendoerp.metadata.MetadataTestConstants.READ_ONLY_LOGIC_EXPRESSION;
import static com.etendoerp.metadata.MetadataTestConstants.REF_LIST;
import static com.etendoerp.metadata.MetadataTestConstants.SELECTOR;
import static com.etendoerp.metadata.MetadataTestConstants.VALUE;
import static com.etendoerp.metadata.MetadataTestConstants.LABEL;
import static com.etendoerp.metadata.MetadataTestConstants.WINDOW;
import static com.etendoerp.metadata.MetadataTestConstants.WINDOW_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.codehaus.jettison.json.JSONArray;
import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openbravo.client.application.DynamicExpressionParser;
import org.openbravo.client.application.Parameter;
import org.openbravo.client.application.RefWindow;
import org.openbravo.dal.core.OBContext;
import org.openbravo.model.ad.domain.Reference;
import org.openbravo.model.ad.system.Language;
import org.openbravo.model.ad.ui.FieldGroup;
import org.openbravo.model.ad.ui.Window;
import org.openbravo.service.json.DataResolvingMode;
import org.openbravo.service.json.DataToJsonConverter;

import com.etendoerp.metadata.utils.Constants;

/**
 * Unit tests for ParameterBuilder using pure mocking approach.
 * Tests all the functionality including readonly logic, selector references, list references, and window references.
 */
@ExtendWith(MockitoExtension.class)
@SuppressWarnings("java:S1450")
class ParameterBuilderTest {

  private Parameter mockParameter;
  private OBContext mockContext;
  private Language mockLanguage;
  private Reference mockReference;
  private Reference mockReferenceSearchKey;

  private static final String DISPLAY_LOGIC_EXPRESSION = "displayLogicExpression";
  private static final String FIELD_GROUP_COLLAPSED_PROPERTY = "fieldGroupCollapsed";

  /**
   * Customizes the JSON the mocked {@link DataToJsonConverter} returns. Unlike
   * {@link java.util.function.Consumer}, its single method may throw
   * {@link JSONException}, mirroring {@link JSONObject#put(String, Object)}.
   */
  @FunctionalInterface
  private interface ConverterJsonCustomizer {
    void accept(JSONObject json) throws JSONException;
  }


  /**
   * Sets up mock objects before each test execution.
   * Initializes mockParameter, mockContext, and mockLanguage with basic configuration.
   */
  @BeforeEach
  void setUp() {
    mockParameter = mock(Parameter.class);
    mockContext = mock(OBContext.class);
    mockLanguage = mock(Language.class);
    mockReference = mock(Reference.class);
    mockReferenceSearchKey = mock(Reference.class);

    when(mockContext.getLanguage()).thenReturn(mockLanguage);
  }

  /**
   * Sets up basic reference mocks.
   */
  private void setupReference(String referenceId) {
    if (referenceId != null) {
      when(mockParameter.getReadOnlyLogic()).thenReturn(null);
      when(mockParameter.getReference()).thenReturn(mockReference);
      when(mockParameter.getReferenceSearchKey()).thenReturn(mockReferenceSearchKey);
      lenient().when(mockParameter.getId()).thenReturn(PARAMETER_ID);
      when(mockReference.getId()).thenReturn(referenceId);
    }
  }

  /**
   * Helper to execute a selector test.
   */
  private JSONObject executeSelectorTest(String referenceId, String datasource) throws Exception {
    setupReference(referenceId);
    try (MockedStatic<FieldBuilder> mockedFieldBuilder = mockStatic(FieldBuilder.class)) {
      JSONObject selectorInfo = new JSONObject();
      if (datasource != null) {
        selectorInfo.put(DATASOURCE_NAME, datasource);
      } else {
        selectorInfo.put("referenceType", referenceId);
      }
      mockedFieldBuilder.when(() -> FieldBuilder.getSelectorInfo(PARAMETER_ID, mockReferenceSearchKey))
          .thenReturn(selectorInfo);

      return executeToJSON(null, null);
    }
  }

  /**
   * Helper to execute a list test.
   */
  private JSONObject executeListTest(String referenceId, String itemId, String value, String label) throws Exception {
    setupReference(referenceId);
    try (MockedStatic<FieldBuilder> mockedFieldBuilder = mockStatic(FieldBuilder.class)) {
      JSONArray refListInfo = new JSONArray();
      JSONObject listItem = new JSONObject();
      if (itemId != null) {
        listItem.put("id", itemId);
      }
      listItem.put(VALUE, value);
      listItem.put(LABEL, label);
      refListInfo.put(listItem);

      mockedFieldBuilder.when(() -> FieldBuilder.getListInfo(mockReferenceSearchKey, mockLanguage))
          .thenReturn(refListInfo);

      return executeToJSON(null, null);
    }
  }

  /**
   * Helper method to execute toJSON with proper static mocks and construction mocks.
   * Centralizes the common mocking boilerplate to reduce code duplication.
   *
   * @param extraMocks additional mocking configuration to run within the mock context
   * @param baseName optional name to include in the base JSONObject
   * @return the resulting JSONObject from parameterBuilder.toJSON()
   * @throws Exception if processing fails
   */
  private JSONObject executeToJSON(Runnable extraMocks, String baseName) throws Exception {
    return executeToJSON(extraMocks, baseName, null);
  }

  /**
   * Helper method to execute toJSON with proper static mocks and construction mocks,
   * allowing the caller to enrich the JSON the mocked converter returns. This models
   * the {@link DataToJsonConverter} auto-emitting additional entity properties (such
   * as the parameter-level {@code etmeta*} hooks) so the builder's pass-through
   * contract can be asserted.
   *
   * @param extraMocks additional mocking configuration to run within the mock context
   * @param baseName optional name to include in the base JSONObject
   * @param converterJsonCustomizer optional customizer applied to the base JSON the
   *                                converter returns (e.g. to add etmeta keys); may be {@code null}
   * @return the resulting JSONObject from parameterBuilder.toJSON()
   * @throws Exception if processing fails
   */
  private JSONObject executeToJSON(Runnable extraMocks, String baseName,
      ConverterJsonCustomizer converterJsonCustomizer) throws Exception {
    try (MockedStatic<OBContext> mockedOBContext = mockStatic(OBContext.class);
         MockedConstruction<DataToJsonConverter> ignored = mockConstruction(DataToJsonConverter.class,
             (mock, context) -> {
               JSONObject parameterJson = new JSONObject();
               parameterJson.put("id", PARAMETER_ID);
               if (baseName != null) {
                 parameterJson.put("name", baseName);
               }
               if (converterJsonCustomizer != null) {
                 converterJsonCustomizer.accept(parameterJson);
               }
               when(mock.toJsonObject(any(), eq(DataResolvingMode.FULL_TRANSLATABLE))).thenReturn(parameterJson);
             })) {

      mockedOBContext.when(OBContext::getOBContext).thenReturn(mockContext);

      if (extraMocks != null) {
        extraMocks.run();
      }

      ParameterBuilder parameterBuilder = new ParameterBuilder(mockParameter);
      return parameterBuilder.toJSON();
    }
  }

  /**
   * Tests that the ParameterBuilder constructor creates an instance successfully.
   */
  @Test
  void constructorCreatesInstanceSuccessfully() throws Exception {
    executeToJSON(null, null);
    // If no exception, it was successfull
  }

  /**
   * Tests the toJSON method returns basic parameter JSON without additional features.
   * Verifies that when a parameter has no readonly logic or reference, the method
   * returns a basic JSON object with core parameter information only.
   * 
   * @throws Exception if JSON processing fails
   */
  @Test
  void toJSONReturnsBasicParameterJSON() throws Exception {
    when(mockParameter.getReadOnlyLogic()).thenReturn(null);
    when(mockParameter.getReference()).thenReturn(null);

    JSONObject result = executeToJSON(null, "Test Parameter");

    assertNotNull(result);
    assertEquals(PARAMETER_ID, result.getString("id"));
    assertEquals("Test Parameter", result.getString("name"));
    assertFalse(result.has(READ_ONLY_LOGIC_EXPRESSION));
    assertFalse(result.has(SELECTOR));
    assertFalse(result.has(REF_LIST));
    assertFalse(result.has(WINDOW));
  }

  /**
   * Tests the toJSON method includes readonly logic expression when present.
   * Verifies that when a parameter has readonly logic defined, the method
   * processes it through DynamicExpressionParser and includes the JavaScript expression.
   * 
   * @throws Exception if JSON processing or expression parsing fails
   */
  @Test
  void toJSONWithReadOnlyLogicIncludesExpression() throws Exception {
    when(mockParameter.getReadOnlyLogic()).thenReturn(READONLY_LOGIC);
    when(mockParameter.getReference()).thenReturn(null);

    try (MockedConstruction<DynamicExpressionParser> ignored = mockConstruction(DynamicExpressionParser.class,
             (mock, context) -> when(mock.getJSExpression()).thenReturn(JS_EXPRESSION))) {
      
      JSONObject result = executeToJSON(null, null);

      assertNotNull(result);
      assertTrue(result.has(READ_ONLY_LOGIC_EXPRESSION));
      assertEquals(JS_EXPRESSION, result.getString(READ_ONLY_LOGIC_EXPRESSION));
    }
  }

  /**
   * Tests the toJSON method excludes readonly logic expression when blank.
   * Verifies that when a parameter has blank or whitespace-only readonly logic,
   * the method does not include the readOnlyLogicExpression in the JSON output.
   * 
   * @throws Exception if JSON processing fails
   */
  @Test
  void toJSONWithBlankReadOnlyLogicDoesNotIncludeExpression() throws Exception {
    when(mockParameter.getReadOnlyLogic()).thenReturn("   ");
    when(mockParameter.getReference()).thenReturn(null);

    JSONObject result = executeToJSON(null, null);

    assertNotNull(result);
    assertFalse(result.has(READ_ONLY_LOGIC_EXPRESSION));
  }

  /**
   * Tests the toJSON method includes selector information for selector references.
   * Verifies that when a parameter has a selector reference type (table reference),
   * the method includes selector information obtained from FieldBuilder.
   *
   * @throws Exception if JSON processing or selector info retrieval fails
   */
  @Test
  void toJSONWithSelectorReferenceIncludesSelectorInfo() throws Exception {
    JSONObject result = executeSelectorTest("18", "TestDataSource");

    assertNotNull(result);
    assertTrue(result.has(SELECTOR));
    JSONObject selector = result.getJSONObject(SELECTOR);
    assertEquals("TestDataSource", selector.getString(DATASOURCE_NAME));
  }

  /**
   * Tests the toJSON method includes selector information for the multi-record
   * selector reference (OBUISEL_Multi Selector). Without this, Process Definition
   * parameters such as NotPostedDocuments.accounting_status reach the client with
   * no `selector` block, which prevents the multi-record picker modal from
   * resolving its datasource or grid columns.
   *
   * @throws Exception if JSON processing or selector info retrieval fails
   */
  @Test
  void toJSONWithMultiSelectorReferenceIncludesSelectorInfo() throws Exception {
    JSONObject result = executeSelectorTest(Constants.MULTI_SELECTOR_REFERENCE_ID, "List");

    assertNotNull(result);
    assertTrue(result.has(SELECTOR));
    JSONObject selector = result.getJSONObject(SELECTOR);
    assertEquals("List", selector.getString(DATASOURCE_NAME));
  }

  /**
   * Tests the toJSON method includes display logic expression when present.
   * Verifies that when a parameter has display logic defined, the method
   * processes it through DynamicExpressionParser and includes the JavaScript expression.
   * 
   * @throws Exception if JSON processing or expression parsing fails
   */
  @Test
  void toJSONWithDisplayLogicIncludesExpression() throws Exception {
    when(mockParameter.getDisplayLogic()).thenReturn("P_Display_Logic");
    when(mockParameter.getReference()).thenReturn(null);

    try (MockedConstruction<DynamicExpressionParser> ignored = mockConstruction(DynamicExpressionParser.class,
             (mock, context) -> when(mock.getJSExpression()).thenReturn("parsedDisplayLogic"))) {

      JSONObject result = executeToJSON(null, null);

      assertNotNull(result);
      assertTrue(result.has(DISPLAY_LOGIC_EXPRESSION));
      assertEquals("parsedDisplayLogic", result.getString(DISPLAY_LOGIC_EXPRESSION));
    }
  }

  /**
   * Tests the toJSON method excludes display logic expression when blank.
   */
  @Test
  void toJSONWithBlankDisplayLogicDoesNotIncludeExpression() throws Exception {
    when(mockParameter.getDisplayLogic()).thenReturn("   ");
    when(mockParameter.getReference()).thenReturn(null);

    JSONObject result = executeToJSON(null, null);

    assertNotNull(result);
    assertFalse(result.has(DISPLAY_LOGIC_EXPRESSION));
  }

  /**
   * Tests the toJSON method includes reference list information for list references.
   * Verifies that when a parameter has a list reference type, the method
   * includes reference list information with list items obtained from FieldBuilder.
   * 
   * @throws Exception if JSON processing or list info retrieval fails
   */
  @Test
  void toJSONWithListReferenceIncludesRefListInfo() throws Exception {
    JSONObject result = executeListTest(Constants.LIST_REFERENCE_ID, "list-item-1", "VALUE1", "List Item 1");

    assertNotNull(result);
    assertTrue(result.has(REF_LIST));
    JSONArray refList = result.getJSONArray(REF_LIST);
    assertEquals(1, refList.length());
    JSONObject item = refList.getJSONObject(0);
    assertEquals("list-item-1", item.getString("id"));
    assertEquals("VALUE1", item.getString(VALUE));
    assertEquals("List Item 1", item.getString(LABEL));
  }

  /**
   * Tests the toJSON method includes window information for window references.
   * Verifies that when a parameter has a window reference type, the method
   * includes window information obtained from WindowBuilder for the referenced window.
   * 
   * @throws Exception if JSON processing or window info retrieval fails
   */
  @Test
  void toJSONWithWindowReferenceIncludesWindowInfo() throws Exception {
    RefWindow mockRefWindow = mock(RefWindow.class);
    Window mockWindow = mock(Window.class);

    setupReference(Constants.WINDOW_REFERENCE_ID);

    List<RefWindow> refWindows = new ArrayList<>();
    refWindows.add(mockRefWindow);
    when(mockReferenceSearchKey.getOBUIAPPRefWindowList()).thenReturn(refWindows);
    when(mockRefWindow.getWindow()).thenReturn(mockWindow);
    when(mockWindow.getId()).thenReturn(WINDOW_ID);

    try (MockedConstruction<WindowBuilder> ignored = mockConstruction(WindowBuilder.class,
             (mock, context) -> {
               JSONObject windowJson = new JSONObject();
               windowJson.put("id", WINDOW_ID);
               windowJson.put("name", "Test Window");
               when(mock.toJSON()).thenReturn(windowJson);
             })) {

      JSONObject result = executeToJSON(null, null);

      assertNotNull(result);
      assertTrue(result.has(WINDOW));
      JSONObject window = result.getJSONObject(WINDOW);
      assertEquals(WINDOW_ID, window.getString("id"));
      assertEquals("Test Window", window.getString("name"));
    }
  }

  /**
   * Tests the toJSON method includes selector information for all supported selector reference types.
   * Verifies that the method correctly identifies and processes all known selector reference IDs
   * (table, table directory, search, product, and business partner references).
   * 
   * @throws Exception if JSON processing or selector info retrieval fails
   */
  @Test
  void toJSONWithAllSelectorReferenceTypesIncludesSelectorInfo() throws Exception {
    String[] selectorReferenceIds = { "18", "19", "30", "95E2A8B50A254B2AAE6774B8C2F28120", "8C57A4A2E05F4261A1FADF47C30398AD" };

    for (String referenceId : selectorReferenceIds) {
      JSONObject result = executeSelectorTest(referenceId, null);

      assertNotNull(result);
      assertTrue(result.has(SELECTOR), "Selector should be present for reference ID: " + referenceId);
      JSONObject selector = result.getJSONObject(SELECTOR);
      assertEquals(referenceId, selector.getString("referenceType"));
    }
  }

  /**
   * Tests the toJSON method with a complex parameter that includes all features.
   * Verifies that when a parameter has readonly logic, selector reference, and all
   * other features combined, the method correctly includes all information in the JSON output.
   * 
   * @throws Exception if JSON processing, expression parsing, or selector info retrieval fails
   */
  @Test
  void toJSONWithComplexParameterIncludesAllFeatures() throws Exception {
    setupReference("18");
    when(mockParameter.getReadOnlyLogic()).thenReturn(READONLY_LOGIC);

    try (MockedStatic<FieldBuilder> mockedFieldBuilder = mockStatic(FieldBuilder.class);
         MockedConstruction<DynamicExpressionParser> ignored = mockConstruction(DynamicExpressionParser.class,
             (mock, context) -> when(mock.getJSExpression()).thenReturn(JS_EXPRESSION))) {

      JSONObject selectorInfo = new JSONObject();
      selectorInfo.put(DATASOURCE_NAME, "ComplexDataSource");
      mockedFieldBuilder.when(() -> FieldBuilder.getSelectorInfo(PARAMETER_ID, mockReferenceSearchKey))
          .thenReturn(selectorInfo);

      JSONObject result = executeToJSON(null, "Complex Parameter");

      assertNotNull(result);
      assertEquals(PARAMETER_ID, result.getString("id"));
      assertEquals("Complex Parameter", result.getString("name"));
      assertTrue(result.has(READ_ONLY_LOGIC_EXPRESSION));
      assertEquals(JS_EXPRESSION, result.getString(READ_ONLY_LOGIC_EXPRESSION));
      assertTrue(result.has(SELECTOR));
      JSONObject selector = result.getJSONObject(SELECTOR);
      assertEquals("ComplexDataSource", selector.getString(DATASOURCE_NAME));
    }
  }

  /**
   * Tests the toJSON method excludes reference information when reference is null.
   * Verifies that when a parameter has no reference defined, the method
   * does not include selector, refList, or window information in the JSON output.
   * 
   * @throws Exception if JSON processing fails
   */
  @Test
  void toJSONWithNullReferenceDoesNotIncludeReferenceInfo() throws Exception {
    when(mockParameter.getReadOnlyLogic()).thenReturn(null);
    when(mockParameter.getReference()).thenReturn(null);

    JSONObject result = executeToJSON(null, null);

    assertNotNull(result);
    assertFalse(result.has(SELECTOR));
    assertFalse(result.has(REF_LIST));
    assertFalse(result.has(WINDOW));
  }

  /**
   * Tests the toJSON method excludes reference information for unknown reference types.
   * Verifies that when a parameter has an unknown or unsupported reference type,
   * the method does not include selector, refList, or window information in the JSON output.
   * 
   * @throws Exception if JSON processing fails
   */
  @Test
  void toJSONWithUnknownReferenceTypeDoesNotIncludeReferenceInfo() throws Exception {
    Reference localMockReference = mock(Reference.class);

    when(mockParameter.getReadOnlyLogic()).thenReturn(null);
    when(mockParameter.getReference()).thenReturn(localMockReference);
    when(localMockReference.getId()).thenReturn("UNKNOWN_REFERENCE_ID");

    JSONObject result = executeToJSON(null, null);

    assertNotNull(result);
    assertFalse(result.has(SELECTOR));
    assertFalse(result.has(REF_LIST));
    assertFalse(result.has(WINDOW));
  }

  /**
   * Tests the toJSON method includes reference list information for button references.
   * 
   * @throws Exception if JSON processing or list info retrieval fails
   */
  @Test
  void toJSONWithButtonReferenceIncludesRefListInfo() throws Exception {
    JSONObject result = executeListTest(Constants.BUTTON_REFERENCE_ID, null, "BUTTON_VAL", "Button Label");

    assertNotNull(result);
    assertTrue(result.has(REF_LIST));
    JSONArray refList = result.getJSONArray(REF_LIST);
    assertEquals(1, refList.length());
  }

  /**
   * Tests the toJSON method includes reference list information for button list references.
   *
   * @throws Exception if JSON processing or list info retrieval fails
   */
  @Test
  void toJSONWithButtonListReferenceIncludesRefListInfo() throws Exception {
    JSONObject result = executeListTest(Constants.BUTTON_LIST_REFERENCE_ID, null, "LIST_VAL", "List Label");

    assertNotNull(result);
    assertTrue(result.has(REF_LIST));
  }

  /**
   * Tests that the toJSON method emits {@code fieldGroupCollapsed = true} when the
   * parameter's AD_FieldGroup has IsCollapsed flagged true. This mirrors the
   * classic UI rule implemented in OBViewParamGroup#isExpanded so that the
   * section opens collapsed by default in the new UI.
   *
   * @throws Exception if JSON processing fails
   */
  @Test
  void toJSONEmitsFieldGroupCollapsedTrueWhenIsCollapsedIsTrue() throws Exception {
    FieldGroup mockFieldGroup = mock(FieldGroup.class);
    when(mockFieldGroup.isCollapsed()).thenReturn(Boolean.TRUE);
    when(mockParameter.getFieldGroup()).thenReturn(mockFieldGroup);
    when(mockParameter.getReadOnlyLogic()).thenReturn(null);
    when(mockParameter.getReference()).thenReturn(null);

    JSONObject result = executeToJSON(null, null);

    assertNotNull(result);
    assertTrue(result.has(FIELD_GROUP_COLLAPSED_PROPERTY));
    assertTrue(result.getBoolean(FIELD_GROUP_COLLAPSED_PROPERTY));
  }

  /**
   * Tests that the toJSON method emits {@code fieldGroupCollapsed = false} when the
   * parameter's AD_FieldGroup has IsCollapsed flagged false. In the classic UI
   * such a section opens expanded by default.
   *
   * @throws Exception if JSON processing fails
   */
  @Test
  void toJSONEmitsFieldGroupCollapsedFalseWhenIsCollapsedIsFalse() throws Exception {
    FieldGroup mockFieldGroup = mock(FieldGroup.class);
    when(mockFieldGroup.isCollapsed()).thenReturn(Boolean.FALSE);
    when(mockParameter.getFieldGroup()).thenReturn(mockFieldGroup);
    when(mockParameter.getReadOnlyLogic()).thenReturn(null);
    when(mockParameter.getReference()).thenReturn(null);

    JSONObject result = executeToJSON(null, null);

    assertNotNull(result);
    assertTrue(result.has(FIELD_GROUP_COLLAPSED_PROPERTY));
    assertFalse(result.getBoolean(FIELD_GROUP_COLLAPSED_PROPERTY));
  }

  /**
   * Tests that the toJSON method omits the {@code fieldGroupCollapsed} property
   * entirely when the parameter does not belong to a FieldGroup. The classic UI
   * has no concept of collapsing for ungrouped parameters, so the client should
   * not receive a flag in that case.
   *
   * @throws Exception if JSON processing fails
   */
  @Test
  void toJSONOmitsFieldGroupCollapsedWhenParameterHasNoFieldGroup() throws Exception {
    when(mockParameter.getFieldGroup()).thenReturn(null);
    when(mockParameter.getReadOnlyLogic()).thenReturn(null);
    when(mockParameter.getReference()).thenReturn(null);

    JSONObject result = executeToJSON(null, null);

    assertNotNull(result);
    assertFalse(result.has(FIELD_GROUP_COLLAPSED_PROPERTY));
  }

  /**
   * Asserts that {@code key} is present in {@code json} and holds {@link JSONObject#NULL}.
   * Encapsulates the always-present / JSON-null contract assertion so it (and its
   * message strings) is not repeated once per metadata key.
   *
   * @param json the JSON object under test
   * @param key  the metadata key that must always be present with a JSON-null value
   */
  private static void assertPresentAndNull(JSONObject json, String key) {
    assertTrue(json.has(key), key + " must always be present in the payload");
    assertEquals(JSONObject.NULL, json.opt(key), key + " must hold JSON null when the column is empty");
  }

  /**
   * Tests that {@code toJSON()} publishes the parameter-level
   * {@code etmetaOnParameterChange} and {@code etmetaOnGridLoad} hooks from the
   * entity getters when populated. They are emitted explicitly (not relied upon
   * from the converter), so they are present regardless of the role's derived-read
   * access to {@code OBUIAPP_Parameter}.
   *
   * @throws Exception if JSON processing fails
   */
  @Test
  void toJSONKeepsParameterLevelEtmetaHooksWhenPopulated() throws Exception {
    final String onParameterChangeScript = "onParameterChangeScript";
    final String onGridLoadScript = "onGridLoadScript";

    JSONObject result = executeToJSON(() -> {
      when(mockParameter.getEtmetaOnParameterChange()).thenReturn(onParameterChangeScript);
      when(mockParameter.getEtmetaOnGridLoad()).thenReturn(onGridLoadScript);
    }, null, null);

    assertNotNull(result);
    assertEquals(onParameterChangeScript, result.getString(ETMETA_ON_PARAMETER_CHANGE));
    assertEquals(onGridLoadScript, result.getString(ETMETA_ON_GRID_LOAD));
  }

  /**
   * Locks the stable null-vs-absent contract at the parameter level: when the
   * {@code EM_Etmeta_On_Parameter_Change} / {@code EM_Etmeta_On_Grid_Load} columns
   * are empty (the getters return null and the converter omits them), the builder
   * keeps both keys present (never absent) with {@link JSONObject#NULL}. A FE
   * consumer can therefore rely on the keys always existing and only test for
   * {@code null}.
   *
   * @throws Exception if JSON processing fails
   */
  @Test
  void toJSONKeepsParameterLevelEtmetaHooksPresentWhenColumnsEmpty() throws Exception {
    JSONObject result = executeToJSON(null, null, null);

    assertNotNull(result);
    assertPresentAndNull(result, ETMETA_ON_PARAMETER_CHANGE);
    assertPresentAndNull(result, ETMETA_ON_GRID_LOAD);
  }

  /**
   * Tests that {@code toJSON()} publishes the Classic function names of the parameter hooks
   * ({@code onChangeFunction}, {@code onGridLoadFunction}) from the entity getters, so the New UI can resolve
   * them against the module extension scripts whatever the role's read access to the dictionary.
   *
   * @throws Exception if JSON processing fails
   */
  @Test
  void toJSONPublishesClassicHookNames() throws Exception {
    final String onChangeName = "OB.ACME.onChange";
    final String onGridLoadName = "OB.ACME.onGridLoad";

    JSONObject result = executeToJSON(() -> {
      when(mockParameter.getOnChangeFunction()).thenReturn(onChangeName);
      when(mockParameter.getOnGridLoadFunction()).thenReturn(onGridLoadName);
    }, null, null);

    assertEquals(onChangeName, result.getString(Parameter.PROPERTY_ONCHANGEFUNCTION));
    assertEquals(onGridLoadName, result.getString(Parameter.PROPERTY_ONGRIDLOADFUNCTION));
  }

  /**
   * Tests that the Classic function name keys are always present, with JSON null when the columns are empty.
   *
   * @throws Exception if JSON processing fails
   */
  @Test
  void toJSONKeepsClassicHookNamesPresentWhenEmpty() throws Exception {
    JSONObject result = executeToJSON(null, null, null);

    assertPresentAndNull(result, Parameter.PROPERTY_ONCHANGEFUNCTION);
    assertPresentAndNull(result, Parameter.PROPERTY_ONGRIDLOADFUNCTION);
  }
}
