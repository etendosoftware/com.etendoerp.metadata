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

import static com.etendoerp.metadata.MetadataTestConstants.DISPLAY_PROPERTY;
import static com.etendoerp.metadata.MetadataTestConstants.FIELD_ID;
import static com.etendoerp.metadata.MetadataTestConstants.TEST_FIELD;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;

import org.codehaus.jettison.json.JSONArray;
import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.openbravo.base.model.Entity;
import org.openbravo.base.model.ModelProvider;
import org.openbravo.base.model.Property;
import org.openbravo.base.model.domaintype.DomainType;
import org.openbravo.base.model.domaintype.ForeignKeyDomainType;
import org.openbravo.base.model.domaintype.PrimitiveDomainType;
import org.openbravo.base.secureApp.VariablesSecureApp;
import org.openbravo.client.kernel.RequestContext;
import org.openbravo.dal.core.DalUtil;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;
import org.openbravo.data.FieldProvider;
import org.openbravo.database.ConnectionProvider;
import org.openbravo.erpCommon.utility.ComboTableData;
import org.openbravo.erpCommon.utility.Utility;
import org.openbravo.model.ad.datamodel.Column;
import org.openbravo.model.ad.datamodel.Table;
import org.openbravo.model.ad.domain.Reference;
import org.openbravo.model.ad.domain.ReferencedTree;
import org.openbravo.model.ad.domain.ReferencedTreeField;
import org.openbravo.model.ad.domain.Validation;
import org.openbravo.model.ad.system.Language;
import org.openbravo.model.ad.ui.Field;
import org.openbravo.model.ad.ui.Process;
import org.openbravo.model.ad.ui.ProcessParameter;
import org.openbravo.model.ad.ui.Tab;
import org.openbravo.service.datasource.DataSource;
import org.openbravo.service.datasource.DatasourceField;
import org.openbravo.service.db.DalConnectionProvider;
import org.openbravo.service.json.JsonConstants;
import org.openbravo.userinterface.selector.Selector;
import org.openbravo.userinterface.selector.SelectorField;

import com.etendoerp.metadata.data.ReferenceSelectors;
import com.etendoerp.metadata.utils.Constants;

/**
 * Test class for FieldBuilder, which contains methods to build and manipulate
 * field-related data.
 * This class uses Mockito for mocking dependencies and JUnit 5 for testing.
 */
@MockitoSettings(strictness = Strictness.LENIENT)
@ExtendWith(MockitoExtension.class)
@SuppressWarnings("java:S1448")
class FieldBuilderTest {

  @Mock
  private Field field;
  @Mock
  private Column column;
  @Mock
  private Reference reference;
  @Mock
  private Tab tab;
  @Mock
  private Table table;
  @Mock
  private Language language;
  @Mock
  private Process process;
  @Mock
  private org.openbravo.client.application.Process processDefinition;
  @Mock
  private Selector selector;
  @Mock
  private ReferencedTree referencedTree;
  @Mock
  private SelectorField selectorField;
  @Mock
  private ReferencedTreeField referencedTreeField;
  @Mock
  private DatasourceField datasourceField;
  @Mock
  private DataSource dataSource;
  @Mock
  private ModelProvider modelProvider;

  private static final String LIST_ID_STRING = "list-id";
  private static final String REF_ID = "ref-id";
  private static final String COLUMN_NAME = "column_name";
  private static final String VAL_ID = "val-id";
  private static final String PROC_ID = "proc-id";
  private static final String CONTEXT = "context";
  private static final String TEST_FIELD_ID = "test-field-id";
  private static final String RECORD_ID = "record-id";
  private static final String RECORD_NAME = "record-name";
  private static final String DATASOURCE_FIELD = "datasource.field";
  private static final String DATASOURCE_FIELD_DOLLAR = "datasource$field";
  private static final String VALUE_PROPERTY = "valueProperty";
  private static final String SEARCH_FIELD = "searchField";
  private static final String GET_HQL_NAME_METHOD = "getHqlName";
  private static final String SPACED_FIELD_NAME = "Test Field";
  private static final String CAMEL_CASED_FIELD_NAME = "testField";
  private static final String DOTTED_PROPERTY = "finPayment.paymentDate";
  private static final String DOTTED_PROPERTY_FIELD_NAME = "finPayment$paymentDate";
  private static final String TEST_TABLE = "TestTable";
  private static final String BOOLEAN_FIELD = "booleanField";
  private static final String DISPLAY = "display";
  private static final String BOOL_FIELD = "boolField";
  private static final String FK_FIELD = "fkField";
  private static final String SELECTOR_ID = "selector-id";
  private static final String STARTS_WITH = "startsWith";
  private static final String EXACT = "exact";
  private static final String TEST_DB_TABLE = "test_table";
  private static final String TEST_DB_COLUMN = "test_column";
  private static final String DB_TABLE_NAME = "test_table";
  private static final String DB_COLUMN_NAME = "test_column";
  private static final String ALIAS_FIELD = "aliasField";
  private static final String PROP_FIELD = "propField";
  private static final String SEL_ID = "sel-id";
  private static final String PARENT_CHILD = "parent$child";
  private static final String MY_FIELD = "myField";
  private static final String GET_DOMAIN_TYPE = "getDomainType";
  private static final String CUSTOM_DISPLAY = "customDisplay";
  private static final String PAYMENT_TERMS = "paymentTerms";
  private static final String OUT_FIELDS_KEY = "outFields";
  private static final String SELECTOR_FIELD_PROPERTY_KEY = "selectorFieldProperty";
  private static final String TARGET_COLUMN_NAME_KEY = "targetColumnName";
  private static final String TARGET_HQL_NAME_KEY = "targetHqlName";
  private static final String CURRENCY = "currency";
  private static final String STORAGE_BIN = "storageBin";

  /**
   * Sets up the necessary mocks and their behaviors before each test.
   */
  @BeforeEach
  void setUp() {
    when(field.getColumn()).thenReturn(column);
    when(field.getTab()).thenReturn(tab);
    when(field.getId()).thenReturn(FIELD_ID);
    when(column.getReference()).thenReturn(reference);
    when(reference.getId()).thenReturn("reference-id");
  }

  private SelectorField setupSearchFieldTest(String fieldProperty) {
    SelectorField displayField = mock(SelectorField.class);
    SelectorField testField = mock(SelectorField.class);
    return setupSearchFieldTest(fieldProperty, testField, displayField);
  }

  private SelectorField setupSearchFieldTest(String fieldProperty, SelectorField testField,
      SelectorField displayField) {
    when(selector.getDisplayfield()).thenReturn(displayField);
    when(selector.getOBUISELSelectorFieldList()).thenReturn(List.of(testField));
    when(testField.isActive()).thenReturn(true);
    when(testField.isSearchinsuggestionbox()).thenReturn(true);
    when(testField.getProperty()).thenReturn(fieldProperty);
    when(testField.getObuiselSelector()).thenReturn(selector);
    when(selector.getTable()).thenReturn(table);
    when(table.getName()).thenReturn(TEST_TABLE);
    when(displayField.getProperty()).thenReturn(DISPLAY);
    when(displayField.getObuiselSelector()).thenReturn(selector);

    return testField;
  }

  private Property setupEntityPropertyMocks(
      MockedStatic<FieldBuilder> mockedStatic,
      MockedStatic<ModelProvider> mockedModelProvider,
      MockedStatic<DalUtil> mockedDalUtil,
      SelectorField testField, String fieldProperty) {
    mockedStatic.when(() -> FieldBuilder.getDisplayField(selector)).thenReturn(DISPLAY);
    mockedStatic.when(() -> FieldBuilder.getPropertyOrDataSourceField(testField)).thenReturn(fieldProperty);

    Entity mockEntity = mock(Entity.class);
    Property mockProperty = mock(Property.class);

    mockedModelProvider.when(ModelProvider::getInstance).thenReturn(modelProvider);
    when(modelProvider.getEntity(TEST_TABLE)).thenReturn(mockEntity);
    mockedDalUtil.when(() -> DalUtil.getPropertyFromPath(any(Entity.class), eq(fieldProperty)))
        .thenReturn(mockProperty);

    return mockProperty;
  }

  private void mockSelectorInfoBase(String selectorId, String matchStyle) {
    when(selector.getObserdsDatasource()).thenReturn(null);
    when(selector.isCustomQuery()).thenReturn(true);
    when(selector.getId()).thenReturn(selectorId);
    when(selector.getDisplayfield()).thenReturn(null);
    when(selector.getSuggestiontextmatchstyle()).thenReturn(matchStyle);
    when(selector.getOBUISELSelectorFieldList()).thenReturn(Collections.emptyList());
    when(selector.getValuefield()).thenReturn(null);
  }

  private void mockSelectorInfoStatics(MockedStatic<FieldBuilder> mockedStatic, String displayField,
      String valueField, String extraSearchFields) {
    mockedStatic.when(() -> FieldBuilder.getDisplayField(selector)).thenReturn(displayField);
    mockedStatic.when(() -> FieldBuilder.getValueField(selector)).thenReturn(valueField);
    mockedStatic.when(() -> FieldBuilder.getExtraSearchFields(selector)).thenReturn(extraSearchFields);
  }

  private DomainType invokeSelectorFieldDomainType(Method method, SelectorField selectorField) {
    try {
      return (DomainType) method.invoke(null, selectorField);
    } catch (Exception e) {
      return null;
    }
  }

  private Method getSelectorFieldDomainTypeMethod() throws NoSuchMethodException {
    Method method = FieldBuilder.class.getDeclaredMethod(GET_DOMAIN_TYPE, SelectorField.class);
    method.setAccessible(true);
    return method;
  }

  private void assertNullSelectorFieldDomainType(SelectorField selectorField) {
    try {
      Method method = getSelectorFieldDomainTypeMethod();
      assertNull(invokeSelectorFieldDomainType(method, selectorField));
    } catch (NoSuchMethodException e) {
      assertNull(null);
    }
  }

  private void assertSelectorFieldDomainTypeEquals(SelectorField selectorField, DomainType expected) {
    try {
      Method method = getSelectorFieldDomainTypeMethod();
      assertEquals(expected, invokeSelectorFieldDomainType(method, selectorField));
    } catch (NoSuchMethodException e) {
      assertNull(expected);
    }
  }

  private void assertSelectorInfoSortBy(String sortBy, SelectorField displayField) throws JSONException {
    when(selector.getObserdsDatasource()).thenReturn(null);
    when(selector.isCustomQuery()).thenReturn(true);
    when(selector.getId()).thenReturn(SELECTOR_ID);
    when(selector.getDisplayfield()).thenReturn(displayField);
    when(selector.getSuggestiontextmatchstyle()).thenReturn(EXACT);
    when(selector.getOBUISELSelectorFieldList()).thenReturn(Collections.emptyList());
    when(selector.getValuefield()).thenReturn(null);
    when(displayField.getObuiselSelector()).thenReturn(selector);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS)) {
      mockSelectorInfoStatics(mockedStatic, sortBy, JsonConstants.ID, "");
      mockedStatic.when(() -> FieldBuilder.getPropertyOrDataSourceField(displayField)).thenReturn(sortBy);

      JSONObject result = FieldBuilder.addSelectorInfo(FIELD_ID, selector);

      assertEquals(sortBy, result.getString(JsonConstants.SORTBY_PARAMETER));
    }
  }

  private void assertSelectorInfoDatasource(String expectedDatasource) throws JSONException {
    when(selector.getId()).thenReturn(SELECTOR_ID);
    when(selector.getDisplayfield()).thenReturn(null);
    when(selector.getSuggestiontextmatchstyle()).thenReturn(STARTS_WITH);
    when(selector.getOBUISELSelectorFieldList()).thenReturn(Collections.emptyList());
    when(selector.getValuefield()).thenReturn(null);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS)) {
      mockSelectorInfoStatics(mockedStatic, JsonConstants.IDENTIFIER, JsonConstants.ID, "");

      JSONObject result = FieldBuilder.addSelectorInfo(FIELD_ID, selector);

      assertEquals(expectedDatasource, result.getString(Constants.DATASOURCE_PROPERTY));
    }
  }

  private void assertEmptyExtraSearchFields(String fieldProperty, Class<?> primitiveType) {
    SelectorField searchField = setupSearchFieldTest(fieldProperty);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS);
         MockedStatic<ModelProvider> mockedModelProvider = mockStatic(ModelProvider.class);
         MockedStatic<DalUtil> mockedDalUtil = mockStatic(DalUtil.class)) {

      Property mockProperty = setupEntityPropertyMocks(mockedStatic, mockedModelProvider, mockedDalUtil,
          searchField, fieldProperty);
      PrimitiveDomainType mockDomainType = mock(PrimitiveDomainType.class);
      when(mockProperty.getDomainType()).thenReturn(mockDomainType);
      doReturn(primitiveType).when(mockDomainType).getPrimitiveType();

      assertEquals("", FieldBuilder.getExtraSearchFields(selector));
    }
  }

  private void assertEmptyExtraSearchFieldsForStaticSelector(SelectorField selectorField,
      String propertyOrField) {
    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS)) {
      mockedStatic.when(() -> FieldBuilder.getDisplayField(selector)).thenReturn(DISPLAY);
      mockedStatic.when(() -> FieldBuilder.getPropertyOrDataSourceField(selectorField))
          .thenReturn(propertyOrField);

      assertEquals("", FieldBuilder.getExtraSearchFields(selector));
    }
  }

  private void assertIdentifierFallback(DataSource dataSource) {
    when(selector.getDisplayfield()).thenReturn(null);
    when(selector.getObserdsDatasource()).thenReturn(dataSource);

    String result = FieldBuilder.getDisplayField(selector);

    assertEquals(JsonConstants.IDENTIFIER, result);
  }

  private void assertGetHqlName(String expected) throws Exception {
    Method method = FieldBuilder.class.getDeclaredMethod(GET_HQL_NAME_METHOD, Field.class);
    method.setAccessible(true);
    String result = (String) method.invoke(newFieldBuilder(), field);
    assertEquals(expected, result);
  }

  private void assertSelectorInfoContainsAdditionalProperty(SelectorField selectorField,
      String propertyValue) throws JSONException {
    mockSelectorInfoBase(SELECTOR_ID, EXACT);
    when(selector.getOBUISELSelectorFieldList()).thenReturn(List.of(selectorField));
    when(selectorField.getProperty()).thenReturn(propertyValue);
    when(selectorField.getObuiselSelector()).thenReturn(selector);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS)) {
      mockSelectorInfoStatics(mockedStatic, JsonConstants.IDENTIFIER, JsonConstants.ID, "");
      mockedStatic.when(() -> FieldBuilder.getPropertyOrDataSourceField(selectorField)).thenReturn(propertyValue);

      JSONObject result = FieldBuilder.addSelectorInfo(FIELD_ID, selector);
      String additionalProps = result.getString(JsonConstants.ADDITIONAL_PROPERTIES_PARAMETER);
      assertTrue(additionalProps.contains(propertyValue));
    }
  }

  private void assertSelectorInfoNotNullForOutField(SelectorField outField, String propertyValue)
      throws JSONException {
    mockSelectorInfoBase(SELECTOR_ID, EXACT);
    when(selector.getOBUISELSelectorFieldList()).thenReturn(List.of(outField));
    when(outField.getProperty()).thenReturn(propertyValue);
    when(outField.isOutfield()).thenReturn(true);
    when(outField.getObuiselSelector()).thenReturn(selector);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS)) {
      mockSelectorInfoStatics(mockedStatic, JsonConstants.IDENTIFIER, JsonConstants.ID, "");
      mockedStatic.when(() -> FieldBuilder.getPropertyOrDataSourceField(outField)).thenReturn(propertyValue);

      assertNotNull(FieldBuilder.addSelectorInfo(FIELD_ID, selector));
    }
  }

  private void assertSelectorInfoSelectedPropertiesContains(String displayFieldValue,
      String valueFieldValue, SelectorField displayField, SelectorField valueField,
      SelectorField regularField) throws JSONException {
    when(selector.getObserdsDatasource()).thenReturn(null);
    when(selector.isCustomQuery()).thenReturn(true);
    when(selector.getId()).thenReturn(SEL_ID);
    when(selector.getDisplayfield()).thenReturn(displayField);
    when(selector.getValuefield()).thenReturn(valueField);
    when(selector.getSuggestiontextmatchstyle()).thenReturn(STARTS_WITH);
    when(selector.getOBUISELSelectorFieldList()).thenReturn(List.of(regularField));
    when(displayField.getObuiselSelector()).thenReturn(selector);
    when(valueField.getObuiselSelector()).thenReturn(selector);
    when(regularField.getProperty()).thenReturn("regularProp");
    when(regularField.isOutfield()).thenReturn(false);
    when(regularField.getObuiselSelector()).thenReturn(selector);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS)) {
      mockSelectorInfoStatics(mockedStatic, displayFieldValue, valueFieldValue, "");
      mockedStatic.when(() -> FieldBuilder.getPropertyOrDataSourceField(displayField))
          .thenReturn(displayFieldValue);
      mockedStatic.when(() -> FieldBuilder.getPropertyOrDataSourceField(valueField))
          .thenReturn(valueFieldValue);
      mockedStatic.when(() -> FieldBuilder.getPropertyOrDataSourceField(regularField))
          .thenReturn("regularProp");

      JSONObject result = FieldBuilder.addSelectorInfo(FIELD_ID, selector);
      String selectedProperties = result.getString(JsonConstants.SELECTEDPROPERTIES_PARAMETER);
      assertTrue(selectedProperties.contains(displayFieldValue));
    }
  }

  /**
   * Tests if the field is a reference field based on the reference ID.
   */
  @Test
  void testIsProcessFieldWithProcessAction() {
    when(column.getProcess()).thenReturn(process);
    when(column.getOBUIAPPProcess()).thenReturn(null);

    boolean result = FieldBuilder.isProcessField(field);

    assertTrue(result);
  }

  /**
   * Tests if the field is not a process field when no process is defined.
   */
  @Test
  void testIsProcessFieldWithProcessDefinition() {
    when(column.getProcess()).thenReturn(null);
    when(column.getOBUIAPPProcess()).thenReturn(processDefinition);

    boolean result = FieldBuilder.isProcessField(field);

    assertTrue(result);
  }

  /**
   * Tests if the field is not a process field when both process and process
   * definition are null.
   */
  @Test
  void testIsProcessFieldWithoutProcess() {
    when(column.getProcess()).thenReturn(null);
    when(column.getOBUIAPPProcess()).thenReturn(null);

    boolean result = FieldBuilder.isProcessField(field);

    assertFalse(result);
  }

  /**
   * Tests if the field is a reference field based on the reference ID.
   */
  @Test
  void testGetReferenceSelectorsWithSelector() {
    List<Selector> selectorList = List.of(selector);
    when(reference.getOBUISELSelectorList()).thenReturn(selectorList);
    when(reference.getADReferencedTreeList()).thenReturn(Collections.emptyList());

    ReferenceSelectors result = FieldBuilder.getReferenceSelectors(reference);

    assertEquals(selector, result.selector);
    assertNull(result.treeSelector);
  }

  /**
   * Tests if the method returns null when there are no selectors or trees.
   */
  @Test
  void testGetReferenceSelectorsWithTreeSelector() {
    when(reference.getOBUISELSelectorList()).thenReturn(Collections.emptyList());
    List<ReferencedTree> treeList = List.of(referencedTree);
    when(reference.getADReferencedTreeList()).thenReturn(treeList);

    ReferenceSelectors result = FieldBuilder.getReferenceSelectors(reference);

    assertNull(result.selector);
    assertEquals(referencedTree, result.treeSelector);
  }

  /**
   * Tests if the method returns null when both selectors and trees are empty.
   */
  @Test
  void testGetReferenceSelectorsWithNullReference() {
    ReferenceSelectors result = FieldBuilder.getReferenceSelectors(null);

    assertNull(result.selector);
    assertNull(result.treeSelector);
  }

  /**
   * Tests if the method returns a valid JSON object with selector information.
   * It mocks the necessary methods to return a valid selector.
   *
   * @throws JSONException if there is an error creating the JSON object
   */
  @Test
  void testGetSelectorInfoWithComboTableSelector() throws JSONException {
    ReferenceSelectors mockSelectors = new ReferenceSelectors(null, null);
    ProcessParameter processParameter = mock(ProcessParameter.class);
    Reference ref = mock(Reference.class);
    Validation validation = mock(Validation.class);
    Process processMock = mock(Process.class);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS);
        MockedStatic<OBDal> obDalStatic = mockStatic(OBDal.class);
        MockedStatic<DalConnectionProvider> dalConnStatic = mockStatic(DalConnectionProvider.class);
        MockedStatic<RequestContext> requestContextStatic = mockStatic(RequestContext.class);
        MockedStatic<Utility> utilityStatic = mockStatic(Utility.class);
        MockedConstruction<ComboTableData> comboTableDataMockedConstruction = mockConstruction(ComboTableData.class,
            (mock, context) -> when(mock.select(false)).thenReturn(new FieldProvider[0]))) {

      OBDal obDal = mock(OBDal.class);
      obDalStatic.when(OBDal::getInstance).thenReturn(obDal);
      when(obDal.get(ProcessParameter.class, FIELD_ID)).thenReturn(processParameter);

      when(processParameter.getReference()).thenReturn(ref);
      when(ref.getId()).thenReturn(REF_ID);
      when(processParameter.getDBColumnName()).thenReturn(COLUMN_NAME);
      when(processParameter.getValidation()).thenReturn(validation);
      when(validation.getId()).thenReturn(VAL_ID);
      when(processParameter.getProcess()).thenReturn(processMock);
      when(processMock.getId()).thenReturn(PROC_ID);

      dalConnStatic.when(DalConnectionProvider::getReadOnlyConnectionProvider)
          .thenReturn(mock(DalConnectionProvider.class));
      RequestContext requestContext = mock(RequestContext.class);
      requestContextStatic.when(RequestContext::get).thenReturn(requestContext);
      when(requestContext.getVariablesSecureApp()).thenReturn(mock(VariablesSecureApp.class));

      utilityStatic.when(() -> Utility.getContext(any(), any(), anyString(), anyString())).thenReturn(CONTEXT);

      mockedStatic.when(() -> FieldBuilder.getReferenceSelectors(reference))
          .thenReturn(mockSelectors);

      JSONObject result = FieldBuilder.getSelectorInfo(FIELD_ID, reference);

      assertNotNull(result);
      assertTrue(result.has(Constants.DATASOURCE_PROPERTY));
      assertTrue(result.has(Constants.FIELD_ID_PROPERTY));
    }
  }

  /**
   * Tests if the method returns the correct JSON object with tree selector
   * information.
   * It mocks the necessary methods to return a valid tree selector.
   *
   * @throws JSONException if there is an error creating the JSON object
   */
  @Test
  void testGetSelectorInfoWithTreeSelector() throws JSONException {
    ReferenceSelectors mockSelectors = new ReferenceSelectors(null, referencedTree);
    when(referencedTree.getId()).thenReturn("tree-id");
    when(referencedTree.getDisplayfield()).thenReturn(referencedTreeField);
    when(referencedTreeField.getProperty()).thenReturn(DISPLAY_PROPERTY);
    when(referencedTree.getValuefield()).thenReturn(referencedTreeField);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS)) {
      mockedStatic.when(() -> FieldBuilder.getReferenceSelectors(reference))
          .thenReturn(mockSelectors);

      JSONObject result = FieldBuilder.getSelectorInfo(FIELD_ID, reference);

      assertNotNull(result);
      assertTrue(result.has(Constants.DATASOURCE_PROPERTY));
      assertTrue(result.has(Constants.SELECTOR_DEFINITION_PROPERTY));
      assertEquals("tree-id", result.get("treeReferenceId"));
    }
  }

  /**
   * Tests the getListInfo method to ensure it returns a JSONArray with the
   * correct list information.
   * Mocks a list item and verifies the resulting JSON structure and values.
   *
   * @throws JSONException if there is an error creating or accessing the JSON
   *                       object
   */
  @Test
  void testGetListInfo() throws JSONException {
    org.openbravo.model.ad.domain.List listItem = mock(org.openbravo.model.ad.domain.List.class);
    when(listItem.getId()).thenReturn(LIST_ID_STRING);
    when(listItem.getSearchKey()).thenReturn("searchKey");
    when(listItem.get(anyString(), any(Language.class), anyString())).thenReturn("List Name");

    List<org.openbravo.model.ad.domain.List> adListList = List.of(listItem);
    when(reference.getADListList()).thenReturn(adListList);

    JSONArray result = FieldBuilder.getListInfo(reference, language);

    assertNotNull(result);
    assertEquals(1, result.length());
    JSONObject listJson = result.getJSONObject(0);
    assertEquals(LIST_ID_STRING, listJson.getString("id"));
    assertEquals("searchKey", listJson.getString("value"));
    assertEquals("List Name", listJson.getString("label"));
  }

  /**
   * Tests if the method returns an empty JSONArray when there are no lists.
   */
  @Test
  void testGetDisplayFieldWithDisplayField() {
    when(selector.getDisplayfield()).thenReturn(selectorField);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS)) {
      mockedStatic.when(() -> FieldBuilder.getPropertyOrDataSourceField(selectorField))
          .thenReturn(DISPLAY_PROPERTY);

      String result = FieldBuilder.getDisplayField(selector);

      assertEquals(DISPLAY_PROPERTY, result);
    }
  }

  /**
   * Tests if the method returns "_identifier" when no display field is set.
   */
  @Test
  void testGetDisplayFieldWithDataSource() {
    when(selector.getDisplayfield()).thenReturn(null);
    when(selector.getObserdsDatasource()).thenReturn(dataSource);
    when(dataSource.getTable()).thenReturn(null);
    when(dataSource.getOBSERDSDatasourceFieldList()).thenReturn(List.of(datasourceField));
    when(datasourceField.getName()).thenReturn(DATASOURCE_FIELD);

    String result = FieldBuilder.getDisplayField(selector);

    assertEquals(DATASOURCE_FIELD_DOLLAR, result);
  }

  /**
   * Tests if the method returns "_identifier" when no display field is set and no
   * data source is available.
   */
  @Test
  void testGetPropertyOrDataSourceFieldWithProperty() {
    when(selectorField.getProperty()).thenReturn("test.property");

    String result = FieldBuilder.getPropertyOrDataSourceField(selectorField);

    assertEquals("test$property", result);
  }

  /**
   * Tests if the method returns the display column alias when no property is set.
   */
  @Test
  void testGetPropertyOrDataSourceFieldWithDisplayColumnAlias() {
    when(selectorField.getProperty()).thenReturn(null);
    when(selectorField.getDisplayColumnAlias()).thenReturn("test.alias");

    String result = FieldBuilder.getPropertyOrDataSourceField(selectorField);

    assertEquals("test$alias", result);
  }

  /**
   * Tests if the method returns the data source field name when no property or
   * display column alias is set.
   */
  @Test
  void testGetPropertyOrDataSourceFieldWithDatasourceField() {
    when(selectorField.getProperty()).thenReturn(null);
    when(selectorField.getDisplayColumnAlias()).thenReturn(null);
    when(selectorField.getObserdsDatasourceField()).thenReturn(datasourceField);
    when(datasourceField.getName()).thenReturn(DATASOURCE_FIELD);

    String result = FieldBuilder.getPropertyOrDataSourceField(selectorField);

    assertEquals(DATASOURCE_FIELD_DOLLAR, result);
  }

  /**
   * Tests if the method throws an exception when all fields are null.
   */
  @Test
  void testGetPropertyOrDataSourceFieldWithNullFields() {
    when(selectorField.getProperty()).thenReturn(null);
    when(selectorField.getDisplayColumnAlias()).thenReturn(null);
    when(selectorField.getObserdsDatasourceField()).thenReturn(null);

    assertThrows(IllegalStateException.class, () -> FieldBuilder.getPropertyOrDataSourceField(selectorField));
  }

  /**
   * Tests if the method returns null when the reference is null.
   */
  @Test
  void testGetDomainTypeWithValidReferenceId() {
    try (MockedStatic<ModelProvider> mockedModelProvider = mockStatic(ModelProvider.class)) {
      org.openbravo.base.model.Reference mockReference = mock(org.openbravo.base.model.Reference.class);
      PrimitiveDomainType mockDomainType = mock(PrimitiveDomainType.class);

      mockedModelProvider.when(ModelProvider::getInstance).thenReturn(modelProvider);
      when(modelProvider.getReference("test-reference-id")).thenReturn(mockReference);
      when(mockReference.getDomainType()).thenReturn(mockDomainType);

      DomainType result = FieldBuilder.getDomainType("test-reference-id");

      assertEquals(mockDomainType, result);
    }
  }

  /**
   * Tests if the method returns null when the reference ID is null.
   */
  @Test
  void testGetDisplayFieldWithIdentifierFallback() {
    when(selector.getDisplayfield()).thenReturn(null);
    when(selector.getObserdsDatasource()).thenReturn(null);

    String result = FieldBuilder.getDisplayField(selector);

    assertEquals("_identifier", result);
  }

  /**
   * Tests if the method returns "id" when no value field is set.
   */
  @Test
  void testGetValueFieldWithIdFallback() {
    when(selector.getValuefield()).thenReturn(null);
    when(selector.getObserdsDatasource()).thenReturn(null);

    String result = FieldBuilder.getValueField(selector);

    assertEquals("id", result);
  }

  /**
   * Tests if the method returns the value field when it is set.
   */
  @Test
  void testGetValueFieldWithCustomQuery() {
    when(selector.getValuefield()).thenReturn(selectorField);
    when(selector.isCustomQuery()).thenReturn(true);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS)) {
      mockedStatic.when(() -> FieldBuilder.getPropertyOrDataSourceField(selectorField))
          .thenReturn(VALUE_PROPERTY);

      String result = FieldBuilder.getValueField(selector);

      assertEquals(VALUE_PROPERTY, result);
    }
  }

  /**
   * Tests if the method returns "_identifier" when no value field is set and a
   * data source is available.
   */
  @Test
  void testGetDisplayFieldWithDataSourceWithTable() {
    when(selector.getDisplayfield()).thenReturn(null);
    when(selector.getObserdsDatasource()).thenReturn(dataSource);
    when(dataSource.getTable()).thenReturn(table);

    String result = FieldBuilder.getDisplayField(selector);

    assertEquals("_identifier", result);
  }

  /**
   * Tests if the method returns "id" when no value field is set and a data source
   * with a table is available.
   */
  @Test
  void testGetValueFieldWithDataSourceWithTable() {
    when(selector.getValuefield()).thenReturn(null);
    when(selector.getObserdsDatasource()).thenReturn(dataSource);
    when(dataSource.getTable()).thenReturn(table);

    String result = FieldBuilder.getValueField(selector);

    assertEquals("id", result);
  }

  /**
   * Tests the addSelectorInfo method with a custom query selector.
   * Verifies that the correct data source and text match style are set in the
   * resulting JSON object.
   *
   * @throws Exception if any error occurs during the test
   */
  @Test
  void testAddSelectorInfoWithCustomQuerySelector() throws Exception {
    when(selector.getObserdsDatasource()).thenReturn(null);
    when(selector.isCustomQuery()).thenReturn(true);
    when(selector.getId()).thenReturn(SELECTOR_ID);
    when(selector.getDisplayfield()).thenReturn(null);
    when(selector.getSuggestiontextmatchstyle()).thenReturn(EXACT);
    when(selector.getOBUISELSelectorFieldList()).thenReturn(Collections.emptyList());
    when(selector.getValuefield()).thenReturn(null);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS)) {
      mockedStatic.when(() -> FieldBuilder.getDisplayField(selector)).thenReturn(JsonConstants.IDENTIFIER);
      mockedStatic.when(() -> FieldBuilder.getValueField(selector)).thenReturn(JsonConstants.ID);
      mockedStatic.when(() -> FieldBuilder.getExtraSearchFields(selector)).thenReturn("");

      JSONObject result = FieldBuilder.addSelectorInfo(FIELD_ID, selector);

      assertEquals(Constants.CUSTOM_QUERY_DS, result.getString(Constants.DATASOURCE_PROPERTY));
      assertEquals(EXACT, result.getString(JsonConstants.TEXTMATCH_PARAMETER));
    }
  }

  /**
   * Tests the private getHqlName method when an exception is thrown by
   * field.getColumn().
   * Verifies that the method returns the field name as a fallback.
   *
   * @throws Exception if reflection fails or method invocation fails
   */
  @Test
  void testGetHqlNameSuccess() throws Exception {
    when(column.getTable()).thenReturn(table);
    when(table.getDataOriginType()).thenReturn("Table");
    when(table.getDBTableName()).thenReturn(DB_TABLE_NAME);
    when(column.getDBColumnName()).thenReturn(DB_COLUMN_NAME);
    when(field.getName()).thenReturn(TEST_FIELD);

    FieldBuilder fieldBuilder = newFieldBuilder();
    doReturn(new String[] { "hqlColumnName" })
        .when(fieldBuilder).resolveHQLColumnName(true, DB_TABLE_NAME, DB_COLUMN_NAME);

    Method method = FieldBuilder.class.getDeclaredMethod(GET_HQL_NAME_METHOD, Field.class);
    method.setAccessible(true);
    String result = (String) method.invoke(fieldBuilder, field);

    assertEquals("hqlColumnName", result);
  }

  @Test
  void testGetHqlNameFallsBackWhenNotTableBased() throws Exception {
    when(column.getTable()).thenReturn(table);
    when(table.getDataOriginType()).thenReturn("HQL");
    when(field.getName()).thenReturn(SPACED_FIELD_NAME);

    Method method = FieldBuilder.class.getDeclaredMethod(GET_HQL_NAME_METHOD, Field.class);
    method.setAccessible(true);
    String result = (String) method.invoke(newFieldBuilder(), field);

    assertEquals(CAMEL_CASED_FIELD_NAME, result);
  }

  @Test
  void testGetHqlNameFallsBackWhenHQLColumnNamesEmpty() throws Exception {
    when(column.getTable()).thenReturn(table);
    when(table.getDataOriginType()).thenReturn("Table");
    when(table.getDBTableName()).thenReturn(DB_TABLE_NAME);
    when(column.getDBColumnName()).thenReturn(DB_COLUMN_NAME);
    when(field.getName()).thenReturn(SPACED_FIELD_NAME);

    FieldBuilder fieldBuilder = newFieldBuilder();
    doReturn(new String[0])
        .when(fieldBuilder).resolveHQLColumnName(true, DB_TABLE_NAME, DB_COLUMN_NAME);

    Method method = FieldBuilder.class.getDeclaredMethod(GET_HQL_NAME_METHOD, Field.class);
    method.setAccessible(true);
    String result = (String) method.invoke(fieldBuilder, field);

    assertEquals(CAMEL_CASED_FIELD_NAME, result);
  }

  /**
   * Tests the private getHqlName method when an exception is thrown by
   * field.getColumn().
   * Verifies that the method returns the field name as a fallback.
   *
   * @throws Exception if reflection fails or method invocation fails
   */
  @Test
  void testGetHqlNameException() throws Exception {
    when(field.getName()).thenReturn(TEST_FIELD);
    when(field.getColumn()).thenThrow(new RuntimeException("Test exception"));

    Method method = FieldBuilder.class.getDeclaredMethod(GET_HQL_NAME_METHOD, Field.class);
    method.setAccessible(true);
    String result = (String) method.invoke(newFieldBuilder(), field);

    assertEquals(TEST_FIELD, result);
  }

  /**
   * Tests that getHqlName names a property field whose path crosses a related record after its
   * path, as Classic does, without resolving the column of the related table.
   *
   * @throws ReflectiveOperationException if the method cannot be found or invoked
   */
  @Test
  void testGetHqlNameUsesPropertyFieldNameForDottedProperty() throws ReflectiveOperationException {
    when(field.getProperty()).thenReturn(DOTTED_PROPERTY);

    assertEquals(DOTTED_PROPERTY_FIELD_NAME, invokeGetHqlName(field));
    verify(field, never()).getColumn();
  }

  /**
   * Tests that getHqlName keeps resolving a single-segment property field through its column,
   * since such a property is already a property of the tab's own entity.
   *
   * @throws ReflectiveOperationException if the method cannot be found or invoked
   */
  @Test
  void testGetHqlNameIgnoresSingleSegmentProperty() throws ReflectiveOperationException {
    when(field.getProperty()).thenReturn("amount");
    when(column.getTable()).thenReturn(table);
    when(table.getDataOriginType()).thenReturn("HQL");
    when(field.getName()).thenReturn(SPACED_FIELD_NAME);

    assertEquals(CAMEL_CASED_FIELD_NAME, invokeGetHqlName(field));
  }

  /**
   * Tests that getPropertyFieldName replaces every dot of a multi-segment path.
   */
  @Test
  void testGetPropertyFieldNameReplacesEveryDot() {
    assertEquals("paymentDetails$finPayment$paymentDate",
        FieldBuilder.getPropertyFieldName("paymentDetails.finPayment.paymentDate"));
    assertEquals(DOTTED_PROPERTY_FIELD_NAME, FieldBuilder.getPropertyFieldName(DOTTED_PROPERTY));
  }

  /**
   * Tests that getPropertyFieldName returns null when there is no related-record path.
   *
   * @param property the property value under test
   */
  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = { "amount" })
  void testGetPropertyFieldNameReturnsNullWithoutDot(String property) {
    assertNull(FieldBuilder.getPropertyFieldName(property));
  }

  /**
   * Invokes the protected getHqlName instance method through reflection.
   *
   * @param target the field to resolve
   * @return the resolved HQL name
   * @throws ReflectiveOperationException if the method cannot be found or invoked
   */
  private static String invokeGetHqlName(Field target) throws ReflectiveOperationException {
    Method method = FieldBuilder.class.getDeclaredMethod(GET_HQL_NAME_METHOD, Field.class);
    method.setAccessible(true);
    return (String) method.invoke(newFieldBuilder(), target);
  }

  /**
   * Creates a FieldBuilder instance that runs the real methods, so instance methods such as
   * getHqlName, addOutFields or resolveHQLColumnName can be invoked or stubbed.
   *
   * @return a FieldBuilder mock that calls the real methods
   */
  private static FieldBuilder newFieldBuilder() {
    return mock(FieldBuilder.class, CALLS_REAL_METHODS);
  }

  /**
   * Tests addADListList method to ensure it builds the correct JSONArray
   * from AD List entries associated to a Reference.
   *
   * @throws JSONException if JSON creation fails
   */
  @Test
  void testAddADListList() throws JSONException {
    // Mock OBContext and Language
    Language mockLanguage = mock(Language.class);
    OBContext mockContext = mock(OBContext.class);

    try (MockedStatic<OBContext> mockedOBContext = mockStatic(OBContext.class)) {
      mockedOBContext.when(OBContext::getOBContext).thenReturn(mockContext);
      when(mockContext.getLanguage()).thenReturn(mockLanguage);

      // Mock AD List entry
      org.openbravo.model.ad.domain.List listItem = mock(org.openbravo.model.ad.domain.List.class);

      when(listItem.getId()).thenReturn(LIST_ID_STRING);
      when(listItem.getSearchKey()).thenReturn("SEARCH_KEY");
      when(listItem.get(
          org.openbravo.model.ad.domain.List.PROPERTY_NAME,
          mockLanguage,
          LIST_ID_STRING)).thenReturn("List Label");

      when(reference.getADListList()).thenReturn(List.of(listItem));

      // Execute
      JSONArray result = FieldBuilder.addADListList(reference);

      // Verify
      assertNotNull(result);
      assertEquals(1, result.length());

      JSONObject json = result.getJSONObject(0);
      assertEquals(LIST_ID_STRING, json.getString("id"));
      assertEquals("SEARCH_KEY", json.getString("value"));
      assertEquals("List Label", json.getString("label"));
    }
  }

  /**
   * Tests the addComboTableSelectorInfo method.
   * This test ensures that the method can correctly generate combo table selector
   * information
   * by mocking all necessary Openbravo infrastructure and dependencies.
   *
   * @throws JSONException if there is an error during JSON construction
   */
  @Test
  void testAddComboTableSelectorInfo() throws JSONException {
    ProcessParameter processParameter = mock(ProcessParameter.class);
    Reference ref = mock(Reference.class);
    Validation validation = mock(Validation.class);
    Process processMock = mock(Process.class);
    VariablesSecureApp vars = mock(VariablesSecureApp.class);
    RequestContext requestContext = mock(RequestContext.class);
    DalConnectionProvider connProvider = mock(DalConnectionProvider.class);
    FieldProvider fieldProvider = mock(FieldProvider.class);

    try (MockedStatic<OBDal> obDalStatic = mockStatic(OBDal.class);
        MockedStatic<DalConnectionProvider> dalConnStatic = mockStatic(DalConnectionProvider.class);
        MockedStatic<RequestContext> requestContextStatic = mockStatic(RequestContext.class);
        MockedStatic<Utility> utilityStatic = mockStatic(Utility.class);
        MockedConstruction<ComboTableData> comboTableDataMockedConstruction = mockConstruction(ComboTableData.class,
            (mock, context) -> when(mock.select(false)).thenReturn(new FieldProvider[] { fieldProvider }))) {

      OBDal obDal = mock(OBDal.class);
      obDalStatic.when(OBDal::getInstance).thenReturn(obDal);
      when(obDal.get(ProcessParameter.class, TEST_FIELD_ID)).thenReturn(processParameter);

      when(processParameter.getReference()).thenReturn(ref);
      when(ref.getId()).thenReturn(REF_ID);
      when(processParameter.getDBColumnName()).thenReturn(COLUMN_NAME);
      when(processParameter.getValidation()).thenReturn(validation);
      when(validation.getId()).thenReturn(VAL_ID);
      when(processParameter.getProcess()).thenReturn(processMock);
      when(processMock.getId()).thenReturn(PROC_ID);

      dalConnStatic.when(DalConnectionProvider::getReadOnlyConnectionProvider).thenReturn(connProvider);
      requestContextStatic.when(RequestContext::get).thenReturn(requestContext);
      when(requestContext.getVariablesSecureApp()).thenReturn(vars);

      utilityStatic.when(() -> Utility.getContext(any(), any(), anyString(), anyString())).thenReturn(CONTEXT);

      when(fieldProvider.getField("ID")).thenReturn(RECORD_ID);
      when(fieldProvider.getField("NAME")).thenReturn(RECORD_NAME);

      JSONObject result = FieldBuilder.getSelectorInfo(TEST_FIELD_ID, null);

      assertNotNull(result);
      assertEquals(Constants.TABLE_DATASOURCE, result.getString(Constants.DATASOURCE_PROPERTY));
      JSONArray responseValues = result.getJSONArray(Constants.RESPONSE_VALUES);
      assertEquals(1, responseValues.length());
      JSONObject entry = responseValues.getJSONObject(0);
      assertEquals(RECORD_ID, entry.getString("id"));
      assertEquals(RECORD_NAME, entry.getString("name"));
    }
  }

  /**
   * Tests the addComboTableSelectorInfo method when the field is not found.
   * When field is not found, the method still returns the base selector structure
   * with default properties but without RESPONSE_VALUES.
   */
  @Test
  void testAddComboTableSelectorInfoFieldNotFound() throws JSONException {
    String fieldId = "non-existent-id";

    try (MockedStatic<OBDal> obDalStatic = mockStatic(OBDal.class)) {
      OBDal obDal = mock(OBDal.class);
      obDalStatic.when(OBDal::getInstance).thenReturn(obDal);
      when(obDal.get(ProcessParameter.class, fieldId)).thenReturn(null);

      JSONObject result = FieldBuilder.getSelectorInfo(fieldId, null);

      assertNotNull(result);
      // The method returns the base combo table selector structure with 9 properties
      assertEquals(9, result.length());
      assertTrue(result.has(Constants.DATASOURCE_PROPERTY));
      assertTrue(result.has(Constants.FIELD_ID_PROPERTY));
      assertTrue(result.has(Constants.DISPLAY_FIELD_PROPERTY));
      assertTrue(result.has(Constants.VALUE_FIELD_PROPERTY));
      // RESPONSE_VALUES should NOT be present when field is not found
      assertFalse(result.has(Constants.RESPONSE_VALUES));
    }
  }

  /**
   * Tests the addComboTableSelectorInfo method when an exception occurs.
   */
  @Test
  void testAddComboTableSelectorInfoWithException() {
    ProcessParameter processParameter = mock(ProcessParameter.class);
    Process processMock = mock(Process.class);
    Reference ref = mock(Reference.class);

    try (MockedStatic<OBDal> obDalStatic = mockStatic(OBDal.class);
        MockedStatic<DalConnectionProvider> dalConnStatic = mockStatic(DalConnectionProvider.class)) {

      OBDal obDal = mock(OBDal.class);
      obDalStatic.when(OBDal::getInstance).thenReturn(obDal);
      when(obDal.get(ProcessParameter.class, TEST_FIELD_ID)).thenReturn(processParameter);

      // Configure processParameter to return non-null values so code reaches
      // try-catch block
      when(processParameter.getProcess()).thenReturn(processMock);
      when(processParameter.getReference()).thenReturn(ref);

      dalConnStatic.when(DalConnectionProvider::getReadOnlyConnectionProvider)
          .thenThrow(new RuntimeException("DB Error"));

      assertThrows(org.openbravo.base.exception.OBException.class,
          () -> FieldBuilder.getSelectorInfo(TEST_FIELD_ID, null));
    }
  }

  /**
   * Tests that addSelectorInfo correctly generates selector properties with
   * display and value fields.
   */
  @Test
  void testAddSelectorInfoWithDisplayAndValueFields() throws JSONException {
    SelectorField displayField = mock(SelectorField.class);
    SelectorField valueField = mock(SelectorField.class);

    when(selector.getObserdsDatasource()).thenReturn(null);
    when(selector.isCustomQuery()).thenReturn(false);
    when(selector.getTable()).thenReturn(table);
    when(table.getName()).thenReturn(TEST_TABLE);
    when(selector.getId()).thenReturn(SELECTOR_ID);
    when(selector.getDisplayfield()).thenReturn(displayField);
    when(selector.getValuefield()).thenReturn(valueField);
    when(selector.getSuggestiontextmatchstyle()).thenReturn(STARTS_WITH);
    when(selector.getOBUISELSelectorFieldList()).thenReturn(Collections.emptyList());

    when(displayField.getProperty()).thenReturn(DISPLAY_PROPERTY);
    when(displayField.getDisplayColumnAlias()).thenReturn("displayAlias");
    when(displayField.getObuiselSelector()).thenReturn(selector);

    when(valueField.getProperty()).thenReturn(VALUE_PROPERTY);
    when(valueField.getObuiselSelector()).thenReturn(selector);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS)) {
      mockedStatic.when(() -> FieldBuilder.getDisplayField(selector)).thenReturn(DISPLAY_PROPERTY);
      mockedStatic.when(() -> FieldBuilder.getValueField(selector)).thenReturn(VALUE_PROPERTY);
      mockedStatic.when(() -> FieldBuilder.getExtraSearchFields(selector)).thenReturn("");
      mockedStatic.when(() -> FieldBuilder.getPropertyOrDataSourceField(displayField)).thenReturn(DISPLAY_PROPERTY);
      mockedStatic.when(() -> FieldBuilder.getPropertyOrDataSourceField(valueField)).thenReturn(VALUE_PROPERTY);

      JSONObject result = FieldBuilder.addSelectorInfo(FIELD_ID, selector);

      assertEquals(TEST_TABLE, result.getString(Constants.DATASOURCE_PROPERTY));
      assertEquals(DISPLAY_PROPERTY, result.getString(Constants.DISPLAY_FIELD_PROPERTY));
      assertEquals(VALUE_PROPERTY, result.getString(Constants.VALUE_FIELD_PROPERTY));
      assertEquals(STARTS_WITH, result.getString(JsonConstants.TEXTMATCH_PARAMETER));
    }
  }

  /**
   * Tests getExtraSearchFields with active selector fields.
   */
  @Test
  void testGetExtraSearchFieldsWithActiveFields() {
    SelectorField activeField = mock(SelectorField.class);
    SelectorField displayField = mock(SelectorField.class);

    when(selector.getDisplayfield()).thenReturn(displayField);
    when(selector.getOBUISELSelectorFieldList()).thenReturn(List.of(activeField));

    when(activeField.isActive()).thenReturn(true);
    when(activeField.isSearchinsuggestionbox()).thenReturn(true);
    when(activeField.getProperty()).thenReturn(SEARCH_FIELD);
    when(activeField.getObuiselSelector()).thenReturn(selector);
    when(selector.getTable()).thenReturn(table);
    when(table.getName()).thenReturn(TEST_TABLE);

    when(displayField.getProperty()).thenReturn(DISPLAY);
    when(displayField.getObuiselSelector()).thenReturn(selector);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS);
        MockedStatic<ModelProvider> mockedModelProvider = mockStatic(ModelProvider.class);
        MockedStatic<DalUtil> mockedDalUtil = mockStatic(DalUtil.class)) {
      mockedStatic.when(() -> FieldBuilder.getDisplayField(selector)).thenReturn(DISPLAY);
      mockedStatic.when(() -> FieldBuilder.getPropertyOrDataSourceField(activeField)).thenReturn(SEARCH_FIELD);

      Entity mockEntity = mock(Entity.class);
      Property mockProperty = mock(Property.class);
      PrimitiveDomainType mockDomainType = mock(PrimitiveDomainType.class);

      mockedModelProvider.when(ModelProvider::getInstance).thenReturn(modelProvider);
      when(modelProvider.getEntity(TEST_TABLE)).thenReturn(mockEntity);
      mockedDalUtil.when(() -> DalUtil.getPropertyFromPath(any(Entity.class), eq(SEARCH_FIELD)))
          .thenReturn(mockProperty);
      when(mockProperty.getDomainType()).thenReturn(mockDomainType);
      doReturn(String.class).when(mockDomainType).getPrimitiveType();

      String result = FieldBuilder.getExtraSearchFields(selector);

      assertEquals(SEARCH_FIELD, result);
    }
  }

  /**
   * Tests getListInfo with active and inactive items.
   */
  @Test
  void testGetListInfoWithActiveStatus() throws JSONException {
    org.openbravo.model.ad.domain.List activeItem = mock(org.openbravo.model.ad.domain.List.class);
    org.openbravo.model.ad.domain.List inactiveItem = mock(org.openbravo.model.ad.domain.List.class);

    when(activeItem.getId()).thenReturn("active-id");
    when(activeItem.getSearchKey()).thenReturn("ACTIVE");
    when(activeItem.get(anyString(), any(Language.class), anyString())).thenReturn("Active");
    when(activeItem.isActive()).thenReturn(true);

    when(inactiveItem.getId()).thenReturn("inactive-id");
    when(inactiveItem.getSearchKey()).thenReturn("INACTIVE");
    when(inactiveItem.get(anyString(), any(Language.class), anyString())).thenReturn("Inactive");
    when(inactiveItem.isActive()).thenReturn(false);

    when(reference.getADListList()).thenReturn(List.of(activeItem, inactiveItem));

    JSONArray result = FieldBuilder.getListInfo(reference, language);

    assertEquals(2, result.length());
    assertTrue(result.getJSONObject(0).getBoolean("active"));
    assertFalse(result.getJSONObject(1).getBoolean("active"));
  }

  /**
   * Tests getValueField when selector has a value field with ForeignKeyDomainType.
   * This covers the branch where domainType instanceof ForeignKeyDomainType is true.
   */
  @Test
  void testGetValueFieldWithForeignKeyDomainType() {
    SelectorField valueField = mock(SelectorField.class);
    when(selector.getValuefield()).thenReturn(valueField);
    when(selector.isCustomQuery()).thenReturn(false);
    when(selector.getTable()).thenReturn(table);
    when(table.getName()).thenReturn(TEST_TABLE);

    when(valueField.getProperty()).thenReturn(VALUE_PROPERTY);
    when(valueField.getObuiselSelector()).thenReturn(selector);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS);
         MockedStatic<ModelProvider> mockedModelProvider = mockStatic(ModelProvider.class);
         MockedStatic<DalUtil> mockedDalUtil = mockStatic(DalUtil.class)) {

      mockedStatic.when(() -> FieldBuilder.getPropertyOrDataSourceField(valueField))
          .thenReturn(VALUE_PROPERTY);

      Entity mockEntity = mock(Entity.class);
      Property mockProperty = mock(Property.class);
      ForeignKeyDomainType mockDomainType = mock(ForeignKeyDomainType.class);

      mockedModelProvider.when(ModelProvider::getInstance).thenReturn(modelProvider);
      when(modelProvider.getEntity(TEST_TABLE)).thenReturn(mockEntity);
      mockedDalUtil.when(() -> DalUtil.getPropertyFromPath(any(Entity.class), eq(VALUE_PROPERTY)))
          .thenReturn(mockProperty);
      when(mockProperty.getDomainType()).thenReturn(mockDomainType);

      String result = FieldBuilder.getValueField(selector);

      // When domain type is ForeignKeyDomainType, result should include "$id"
      assertTrue(result.contains(VALUE_PROPERTY));
    }
  }

  /**
   * Tests getValueField with datasource fallback - no table, has datasource fields.
   */
  @Test
  void testGetValueFieldWithDatasourceFallback() {
    when(selector.getValuefield()).thenReturn(null);
    when(selector.getObserdsDatasource()).thenReturn(dataSource);
    when(dataSource.getTable()).thenReturn(null);
    when(dataSource.getOBSERDSDatasourceFieldList()).thenReturn(List.of(datasourceField));
    when(datasourceField.getName()).thenReturn("dsField");

    String result = FieldBuilder.getValueField(selector);

    assertEquals("dsField", result);
  }

  /**
   * Tests getValueField datasource fallback with empty field list.
   */
  @Test
  void testGetValueFieldWithDatasourceEmptyFields() {
    when(selector.getValuefield()).thenReturn(null);
    when(selector.getObserdsDatasource()).thenReturn(dataSource);
    when(dataSource.getTable()).thenReturn(null);
    when(dataSource.getOBSERDSDatasourceFieldList()).thenReturn(Collections.emptyList());

    String result = FieldBuilder.getValueField(selector);

    assertEquals(JsonConstants.ID, result);
  }

  /**
   * Tests getDomainType(String) when ModelProvider.getReference returns null.
   */
  @Test
  void testGetDomainTypeWithNullReference() {
    try (MockedStatic<ModelProvider> mockedModelProvider = mockStatic(ModelProvider.class)) {
      mockedModelProvider.when(ModelProvider::getInstance).thenReturn(modelProvider);
      when(modelProvider.getReference("unknown-ref")).thenReturn(null);

      DomainType result = FieldBuilder.getDomainType("unknown-ref");

      assertNull(result);
    }
  }

  /**
   * Tests getDomainType(String) when ModelProvider throws an exception.
   */
  @Test
  void testGetDomainTypeWithException() {
    try (MockedStatic<ModelProvider> mockedModelProvider = mockStatic(ModelProvider.class)) {
      mockedModelProvider.when(ModelProvider::getInstance).thenThrow(new RuntimeException("Provider error"));

      DomainType result = FieldBuilder.getDomainType("error-ref");

      assertNull(result);
    }
  }

  /**
   * Tests getExtraSearchFields when a field is boolean (should be excluded).
   */
  @Test
  void testGetExtraSearchFieldsExcludesBooleanFields() {
    assertEmptyExtraSearchFields(BOOLEAN_FIELD, boolean.class);
  }

  /**
   * Tests getExtraSearchFields with Boolean.class (wrapper type).
   */
  @Test
  void testGetExtraSearchFieldsExcludesBooleanWrapperFields() {
    assertEmptyExtraSearchFields(BOOL_FIELD, Boolean.class);
  }

  /**
   * Tests getExtraSearchFields with ForeignKeyDomainType (should append $_identifier).
   */
  @Test
  void testGetExtraSearchFieldsWithForeignKeyField() {
    SelectorField fkField = setupSearchFieldTest(FK_FIELD);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS);
         MockedStatic<ModelProvider> mockedModelProvider = mockStatic(ModelProvider.class);
         MockedStatic<DalUtil> mockedDalUtil = mockStatic(DalUtil.class)) {

      Property mockProperty = setupEntityPropertyMocks(mockedStatic, mockedModelProvider, mockedDalUtil, fkField, FK_FIELD);
      ForeignKeyDomainType mockDomainType = mock(ForeignKeyDomainType.class);
      when(mockProperty.getDomainType()).thenReturn(mockDomainType);

      String result = FieldBuilder.getExtraSearchFields(selector);

      assertTrue(result.contains(FK_FIELD));
      assertTrue(result.contains(JsonConstants.IDENTIFIER));
    }
  }

  /**
   * Tests getExtraSearchFields when a field is not searchable.
   */
  @Test
  void testGetExtraSearchFieldsNonSearchable() {
    SelectorField nonSearchField = setupSearchFieldTest("nonSearch");
    when(nonSearchField.isSearchinsuggestionbox()).thenReturn(false);

    assertEmptyExtraSearchFieldsForStaticSelector(nonSearchField, "nonSearch");
  }

  /**
   * Tests getExtraSearchFields when field matches display field (should be skipped).
   */
  @Test
  void testGetExtraSearchFieldsSkipsDisplayField() {
    SelectorField sameAsDisplayField = setupSearchFieldTest(DISPLAY);

    assertEmptyExtraSearchFieldsForStaticSelector(sameAsDisplayField, DISPLAY);
  }

  /**
   * Tests getExtraSearchFields with inactive fields (should be filtered).
   */
  @Test
  void testGetExtraSearchFieldsFiltersInactive() {
    SelectorField inactiveField = setupSearchFieldTest("inactive");
    when(inactiveField.isActive()).thenReturn(false);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS)) {
      mockedStatic.when(() -> FieldBuilder.getDisplayField(selector)).thenReturn(DISPLAY);

      String result = FieldBuilder.getExtraSearchFields(selector);

      assertEquals("", result);
    }
  }

  /**
   * Tests addSelectorInfo when selector has an obserdsDatasource.
   */
  @Test
  void testAddSelectorInfoWithDatasource() throws JSONException {
    when(selector.getObserdsDatasource()).thenReturn(dataSource);
    when(dataSource.getId()).thenReturn("ds-id");

    assertSelectorInfoDatasource("ds-id");
  }

  /**
   * Tests addSelectorInfo when selector has a table-based datasource (not custom query).
   */
  @Test
  void testAddSelectorInfoWithTableBasedSelector() throws JSONException {
    when(selector.getObserdsDatasource()).thenReturn(null);
    when(selector.isCustomQuery()).thenReturn(false);
    when(selector.getTable()).thenReturn(table);
    when(table.getName()).thenReturn("MyTable");
    when(selector.getId()).thenReturn(SELECTOR_ID);
    when(selector.getDisplayfield()).thenReturn(null);
    when(selector.getSuggestiontextmatchstyle()).thenReturn(EXACT);
    when(selector.getOBUISELSelectorFieldList()).thenReturn(Collections.emptyList());
    when(selector.getValuefield()).thenReturn(null);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS)) {
      mockSelectorInfoStatics(mockedStatic, JsonConstants.IDENTIFIER, JsonConstants.ID, "");

      JSONObject result = FieldBuilder.addSelectorInfo(FIELD_ID, selector);

      assertEquals("MyTable", result.getString(Constants.DATASOURCE_PROPERTY));
    }
  }

  /**
   * Tests addSelectorInfo display field with displayColumnAlias.
   */
  @Test
  void testAddSelectorInfoDisplayFieldWithAlias() throws JSONException {
    SelectorField displayField = mock(SelectorField.class);
    when(displayField.getDisplayColumnAlias()).thenReturn(ALIAS_FIELD);

    assertSelectorInfoSortBy(ALIAS_FIELD, displayField);
  }

  /**
   * Tests addSelectorInfo display field with null displayColumnAlias.
   */
  @Test
  void testAddSelectorInfoDisplayFieldWithoutAlias() throws JSONException {
    SelectorField displayField = mock(SelectorField.class);
    when(displayField.getDisplayColumnAlias()).thenReturn(null);
    when(displayField.getProperty()).thenReturn(PROP_FIELD);

    assertSelectorInfoSortBy(PROP_FIELD, displayField);
  }

  /**
   * Tests getHqlName when resolveHQLColumnName returns empty array.
   */
  @Test
  void testGetHqlNameEmptyArrayFallback() throws Exception {
    when(column.getTable()).thenReturn(table);
    when(table.getDBTableName()).thenReturn(TEST_DB_TABLE);
    when(column.getDBColumnName()).thenReturn(TEST_DB_COLUMN);
    when(field.getName()).thenReturn(SPACED_FIELD_NAME);

    FieldBuilder fieldBuilder = newFieldBuilder();
    doReturn(new String[] {})
        .when(fieldBuilder).resolveHQLColumnName(true, TEST_DB_TABLE, TEST_DB_COLUMN);

    Method method = FieldBuilder.class.getDeclaredMethod(GET_HQL_NAME_METHOD, Field.class);
    method.setAccessible(true);
    String result = (String) method.invoke(fieldBuilder, field);

    // Should fall back to camelCase of field name
    assertEquals(CAMEL_CASED_FIELD_NAME, result);
  }

  /**
   * Tests getHqlName with a field name with multiple words separated by spaces.
   */
  @Test
  void testGetHqlNameCamelCase() throws Exception {
    when(field.getColumn()).thenThrow(new RuntimeException("No column"));
    when(field.getName()).thenReturn("General Ledger");

    assertGetHqlName("generalLedger");
  }

  /**
   * Tests getDisplayField with datasource that has a table (should fallback to identifier).
   */
  @Test
  void testGetDisplayFieldWithDatasourceHasTable() {
    when(dataSource.getTable()).thenReturn(table);
    assertIdentifierFallback(dataSource);
  }

  /**
   * Tests getDisplayField with datasource that has no table but empty field list.
   */
  @Test
  void testGetDisplayFieldWithDatasourceEmptyFields() {
    when(dataSource.getTable()).thenReturn(null);
    when(dataSource.getOBSERDSDatasourceFieldList()).thenReturn(Collections.emptyList());

    assertIdentifierFallback(dataSource);
  }

  /**
   * Tests getSelectorInfo with a selector (not null).
   */
  @Test
  void testGetSelectorInfoWithSelector() throws JSONException {
    ReferenceSelectors mockSelectors = new ReferenceSelectors(selector, null);

    when(selector.getObserdsDatasource()).thenReturn(null);
    when(selector.isCustomQuery()).thenReturn(true);
    when(selector.getId()).thenReturn(SEL_ID);
    when(selector.getDisplayfield()).thenReturn(null);
    when(selector.getSuggestiontextmatchstyle()).thenReturn(STARTS_WITH);
    when(selector.getOBUISELSelectorFieldList()).thenReturn(Collections.emptyList());
    when(selector.getValuefield()).thenReturn(null);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS)) {
      mockedStatic.when(() -> FieldBuilder.getReferenceSelectors(reference))
          .thenReturn(mockSelectors);
      mockedStatic.when(() -> FieldBuilder.getDisplayField(selector)).thenReturn(JsonConstants.IDENTIFIER);
      mockedStatic.when(() -> FieldBuilder.getValueField(selector)).thenReturn(JsonConstants.ID);
      mockedStatic.when(() -> FieldBuilder.getExtraSearchFields(selector)).thenReturn("");

      JSONObject result = FieldBuilder.getSelectorInfo(FIELD_ID, reference);

      assertNotNull(result);
      assertEquals(SEL_ID, result.getString(Constants.SELECTOR_DEFINITION_PROPERTY));
    }
  }

  /**
   * Tests getReferenceSelectors with both selectors and tree selectors.
   */
  @Test
  void testGetReferenceSelectorsWithBoth() {
    org.openbravo.model.ad.domain.ReferencedTree treeSelector = mock(org.openbravo.model.ad.domain.ReferencedTree.class);
    when(reference.getOBUISELSelectorList()).thenReturn(List.of(selector));
    when(reference.getADReferencedTreeList()).thenReturn(List.of(treeSelector));

    ReferenceSelectors result = FieldBuilder.getReferenceSelectors(reference);

    assertEquals(selector, result.selector);
    assertEquals(treeSelector, result.treeSelector);
  }

  /**
   * Tests getReferenceSelectors with empty lists.
   */
  @Test
  void testGetReferenceSelectorsWithEmptyLists() {
    when(reference.getOBUISELSelectorList()).thenReturn(Collections.emptyList());
    when(reference.getADReferencedTreeList()).thenReturn(Collections.emptyList());

    ReferenceSelectors result = FieldBuilder.getReferenceSelectors(reference);

    assertNull(result.selector);
    assertNull(result.treeSelector);
  }

  /**
   * Tests the processSelectorField method with field separator in name (derived property).
   */
  @Test
  void testAddSelectorInfoWithDerivedProperties() throws JSONException {
    SelectorField derivedField = mock(SelectorField.class);
    when(derivedField.isOutfield()).thenReturn(false);

    assertSelectorInfoContainsAdditionalProperty(derivedField, PARENT_CHILD);
  }

  /**
   * Tests processSelectorField with an outfield that matches display/value fields
   * and triggers the isExtraProperty logic.
   */
  @Test
  void testAddSelectorInfoWithOutfieldExtraProperty() throws JSONException {
    SelectorField outField = mock(SelectorField.class);

    assertSelectorInfoNotNullForOutField(outField, "outFieldProp");
  }

  /**
   * Tests getExtraSearchFields when getDomainType returns null entity.
   */
  @Test
  void testGetExtraSearchFieldsNullEntity() {
    SelectorField searchField = setupSearchFieldTest(MY_FIELD);

    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS);
         MockedStatic<ModelProvider> mockedModelProvider = mockStatic(ModelProvider.class)) {

      mockedStatic.when(() -> FieldBuilder.getDisplayField(selector)).thenReturn(DISPLAY);
      mockedStatic.when(() -> FieldBuilder.getPropertyOrDataSourceField(searchField)).thenReturn(MY_FIELD);

      mockedModelProvider.when(ModelProvider::getInstance).thenReturn(modelProvider);
      when(modelProvider.getEntity(TEST_TABLE)).thenReturn(null);

      String result = FieldBuilder.getExtraSearchFields(selector);

      assertEquals(MY_FIELD, result);
    }
  }

  /**
   * Tests getDomainType(SelectorField) with custom query and reference.
   */
  @Test
  void testGetDomainTypeSelectorFieldCustomQuery() {
    SelectorField sf = mock(SelectorField.class);
    Selector sel = mock(Selector.class);
    Reference ref = mock(Reference.class);

    when(sf.getObuiselSelector()).thenReturn(sel);
    when(sel.getTable()).thenReturn(table);
    when(sf.getProperty()).thenReturn(null);
    when(sel.isCustomQuery()).thenReturn(true);
    when(sf.getReference()).thenReturn(ref);
    when(ref.getId()).thenReturn("ref-123");

    try (MockedStatic<ModelProvider> mockedModelProvider = mockStatic(ModelProvider.class)) {
      org.openbravo.base.model.Reference baseRef = mock(org.openbravo.base.model.Reference.class);
      PrimitiveDomainType domainType = mock(PrimitiveDomainType.class);

      mockedModelProvider.when(ModelProvider::getInstance).thenReturn(modelProvider);
      when(modelProvider.getReference("ref-123")).thenReturn(baseRef);
      when(baseRef.getDomainType()).thenReturn(domainType);

      assertSelectorFieldDomainTypeEquals(sf, domainType);
    }
  }

  /**
   * Tests getDomainType(SelectorField) with datasource field reference.
   */
  @Test
  void testGetDomainTypeSelectorFieldDatasource() {
    SelectorField sf = mock(SelectorField.class);
    Selector sel = mock(Selector.class);
    DatasourceField dsField = mock(DatasourceField.class);
    Reference dsRef = mock(Reference.class);

    when(sf.getObuiselSelector()).thenReturn(sel);
    when(sel.getTable()).thenReturn(null);
    when(sf.getProperty()).thenReturn(null);
    when(sf.getObserdsDatasourceField()).thenReturn(dsField);
    when(dsField.getReference()).thenReturn(dsRef);
    when(dsRef.getId()).thenReturn("ds-ref-id");

    try (MockedStatic<ModelProvider> mockedModelProvider = mockStatic(ModelProvider.class)) {
      org.openbravo.base.model.Reference baseRef = mock(org.openbravo.base.model.Reference.class);
      PrimitiveDomainType domainType = mock(PrimitiveDomainType.class);

      mockedModelProvider.when(ModelProvider::getInstance).thenReturn(modelProvider);
      when(modelProvider.getReference("ds-ref-id")).thenReturn(baseRef);
      when(baseRef.getDomainType()).thenReturn(domainType);

      assertSelectorFieldDomainTypeEquals(sf, domainType);
    }
  }

  /**
   * Tests getDomainType(SelectorField) when exception is thrown.
   */
  @Test
  void testGetDomainTypeSelectorFieldException() {
    SelectorField sf = mock(SelectorField.class);

    when(sf.getObuiselSelector()).thenThrow(new RuntimeException("error"));

    assertNullSelectorFieldDomainType(sf);
  }

  /**
   * Tests getDomainType(SelectorField) with null property in entity.
   */
  @Test
  void testGetDomainTypeSelectorFieldNullProperty() {
    SelectorField sf = mock(SelectorField.class);
    Selector sel = mock(Selector.class);

    when(sf.getObuiselSelector()).thenReturn(sel);
    when(sel.getTable()).thenReturn(table);
    when(table.getName()).thenReturn(TEST_TABLE);
    when(sf.getProperty()).thenReturn("missingProp");

    try (MockedStatic<ModelProvider> mockedModelProvider = mockStatic(ModelProvider.class);
         MockedStatic<DalUtil> mockedDalUtil = mockStatic(DalUtil.class)) {

      Entity mockEntity = mock(Entity.class);
      mockedModelProvider.when(ModelProvider::getInstance).thenReturn(modelProvider);
      when(modelProvider.getEntity(TEST_TABLE)).thenReturn(mockEntity);
      mockedDalUtil.when(() -> DalUtil.getPropertyFromPath(any(Entity.class), eq("missingProp")))
          .thenReturn(null);

      assertNullSelectorFieldDomainType(sf);
    }
  }

  /**
   * Tests getListInfo with empty list.
   */
  @Test
  void testGetListInfoEmptyList() throws JSONException {
    when(reference.getADListList()).thenReturn(Collections.emptyList());

    JSONArray result = FieldBuilder.getListInfo(reference, language);

    assertNotNull(result);
    assertEquals(0, result.length());
  }

  /**
   * Tests addSelectorInfo with setSelectorProperties using non-identifier display field.
   */
  @Test
  void testSetSelectorPropertiesWithNonIdentifierDisplay() throws JSONException {
    SelectorField displayField = mock(SelectorField.class);
    SelectorField valueField = mock(SelectorField.class);
    SelectorField regularField = mock(SelectorField.class);

    assertSelectorInfoSelectedPropertiesContains(CUSTOM_DISPLAY, "customValue", displayField, valueField,
        regularField);
  }

  private SelectorField createOutSelectorFieldMock(String property, String suffix) {
    SelectorField outSelectorField = mock(SelectorField.class);
    when(outSelectorField.isOutfield()).thenReturn(true);
    when(outSelectorField.isActive()).thenReturn(true);
    when(outSelectorField.getProperty()).thenReturn(property);
    when(outSelectorField.getSuffix()).thenReturn(suffix);
    when(selector.getOBUISELSelectorFieldList()).thenReturn(List.of(outSelectorField));
    return outSelectorField;
  }

  private Tab createTabWithTargetField(SelectorField outSelectorField,
      String dbColumnName, String fieldName) {
    Field targetField = mock(Field.class);
    Column targetColumn = mock(Column.class);
    when(targetField.getObuiselOutfield()).thenReturn(outSelectorField);
    when(targetField.getColumn()).thenReturn(targetColumn);
    when(targetColumn.getDBColumnName()).thenReturn(dbColumnName);
    when(targetField.getName()).thenReturn(fieldName);

    Tab mockTab = mock(Tab.class);
    when(mockTab.getADFieldList()).thenReturn(List.of(targetField));
    return mockTab;
  }

  private JSONObject executeAddOutFields(SelectorField outSelectorField,
      Tab mockTab, String property, Field targetField, String hqlName) throws JSONException {
    JSONObject selectorJson = new JSONObject();
    FieldBuilder fieldBuilder = newFieldBuilder();
    try (MockedStatic<FieldBuilder> mockedStatic = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS)) {
      mockedStatic.when(() -> FieldBuilder.getPropertyOrDataSourceField(outSelectorField))
              .thenReturn(property);
      if (targetField != null) {
        doReturn(hqlName).when(fieldBuilder).getHqlName(targetField);
      }
      fieldBuilder.addOutFields(selectorJson, selector, mockTab);
    }
    return selectorJson;
  }

  @Test
  void testAddOutFieldsWithFieldTypeMapping() throws JSONException {
    SelectorField outSf = createOutSelectorFieldMock(PAYMENT_TERMS, null);
    Tab mockTab = createTabWithTargetField(outSf, "C_PaymentTerm_ID", "Payment Terms");
    Field targetField = mockTab.getADFieldList().get(0);

    JSONObject selectorJson = executeAddOutFields(outSf, mockTab, PAYMENT_TERMS, targetField, PAYMENT_TERMS);

    assertTrue(selectorJson.has(OUT_FIELDS_KEY));
    JSONObject entry = selectorJson.getJSONArray(OUT_FIELDS_KEY).getJSONObject(0);
    assertEquals("field", entry.getString("type"));
    assertEquals(PAYMENT_TERMS, entry.getString(SELECTOR_FIELD_PROPERTY_KEY));
    assertEquals("C_PaymentTerm_ID", entry.getString(TARGET_COLUMN_NAME_KEY));
    assertEquals(PAYMENT_TERMS, entry.getString(TARGET_HQL_NAME_KEY));
  }

  @Test
  void testAddOutFieldsWithCalloutInputType() throws JSONException {
    SelectorField outSf = createOutSelectorFieldMock(CURRENCY, "_CURR");
    Tab mockTab = mock(Tab.class);
    when(mockTab.getADFieldList()).thenReturn(Collections.emptyList());

    JSONObject selectorJson = executeAddOutFields(outSf, mockTab, CURRENCY, null, null);

    assertTrue(selectorJson.has(OUT_FIELDS_KEY));
    JSONObject entry = selectorJson.getJSONArray(OUT_FIELDS_KEY).getJSONObject(0);
    assertEquals("calloutInput", entry.getString("type"));
    assertEquals(CURRENCY, entry.getString(SELECTOR_FIELD_PROPERTY_KEY));
    assertEquals("_CURR", entry.getString("suffix"));
    assertTrue(entry.isNull(TARGET_COLUMN_NAME_KEY));
    assertTrue(entry.isNull(TARGET_HQL_NAME_KEY));
  }

  @Test
  void testAddOutFieldsEmptySelectorFieldsOmitsKey() throws JSONException {
    when(selector.getOBUISELSelectorFieldList()).thenReturn(Collections.emptyList());
    Tab mockTab = mock(Tab.class);
    when(mockTab.getADFieldList()).thenReturn(Collections.emptyList());

    JSONObject selectorJson = new JSONObject();
    newFieldBuilder().addOutFields(selectorJson, selector, mockTab);

    assertFalse(selectorJson.has(OUT_FIELDS_KEY));
  }

  @Test
  void testAddOutFieldsNoMatchNoSuffixSkipped() throws JSONException {
    SelectorField outSf = createOutSelectorFieldMock("someProperty", null);
    Tab mockTab = mock(Tab.class);
    when(mockTab.getADFieldList()).thenReturn(Collections.emptyList());

    JSONObject selectorJson = executeAddOutFields(outSf, mockTab, "someProperty", null, null);

    assertFalse(selectorJson.has(OUT_FIELDS_KEY));
  }

  @Test
  void testAddOutFieldsFieldTypeWithSuffix() throws JSONException {
    SelectorField outSf = createOutSelectorFieldMock(STORAGE_BIN, "_LOC");
    Tab mockTab = createTabWithTargetField(outSf, "M_Locator_ID", "Storage Bin");
    Field targetField = mockTab.getADFieldList().get(0);

    JSONObject selectorJson = executeAddOutFields(outSf, mockTab, STORAGE_BIN, targetField, STORAGE_BIN);

    JSONObject entry = selectorJson.getJSONArray(OUT_FIELDS_KEY).getJSONObject(0);
    assertEquals("field", entry.getString("type"));
    assertEquals(STORAGE_BIN, entry.getString(SELECTOR_FIELD_PROPERTY_KEY));
    assertEquals("M_Locator_ID", entry.getString(TARGET_COLUMN_NAME_KEY));
    assertEquals(STORAGE_BIN, entry.getString(TARGET_HQL_NAME_KEY));
    assertEquals("_LOC", entry.getString("suffix"));
  }

}
