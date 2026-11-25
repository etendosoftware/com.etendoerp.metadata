package com.etendoerp.metadata.builders;

import static com.etendoerp.metadata.MetadataTestConstants.COLUMN_ID;
import static com.etendoerp.metadata.MetadataTestConstants.FIELD_ID;
import static com.etendoerp.metadata.builders.FieldBuilderWithColumnTestHelpers.invokePrivate;
import static com.etendoerp.metadata.builders.FieldBuilderWithColumnTestHelpers.mockDataToJsonConverter;
import static com.etendoerp.metadata.builders.FieldBuilderWithColumnTestHelpers.setJson;
import static com.etendoerp.metadata.builders.FieldBuilderWithColumnTestHelpers.setupOBDalWithTabCriteria;
import static com.etendoerp.metadata.builders.FieldBuilderWithColumnTestHelpers.setupWindowAccessMocks;
import static com.etendoerp.metadata.MetadataTestConstants.LIST_ID;
import static com.etendoerp.metadata.MetadataTestConstants.REF_LIST;
import static com.etendoerp.metadata.MetadataTestConstants.TABLE_ID;
import static com.etendoerp.metadata.MetadataTestConstants.TEST_COLUMN_NAME;
import static com.etendoerp.metadata.MetadataTestConstants.TEST_FIELD;
import static com.etendoerp.metadata.MetadataTestConstants.TEST_TABLE_NAME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;

import org.codehaus.jettison.json.JSONArray;
import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.openbravo.base.model.Entity;
import org.openbravo.base.model.Property;
import org.openbravo.base.model.domaintype.DomainType;
import org.openbravo.client.application.ApplicationConstants;
import org.openbravo.client.application.DynamicExpressionParser;
import org.openbravo.client.kernel.KernelUtils;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBCriteria;
import org.openbravo.dal.service.OBDal;
import org.openbravo.model.ad.access.FieldAccess;
import org.openbravo.model.ad.access.Role;
import org.openbravo.model.ad.access.WindowAccess;
import org.openbravo.model.ad.datamodel.Column;
import org.openbravo.model.ad.datamodel.Table;
import org.openbravo.model.ad.domain.Reference;
import org.openbravo.model.ad.system.Language;
import org.openbravo.model.ad.ui.Field;
import org.openbravo.model.ad.ui.FieldGroup;
import org.openbravo.model.ad.ui.FieldGroupTrl;
import org.openbravo.model.ad.ui.Process;
import org.openbravo.model.ad.ui.Tab;
import org.openbravo.model.ad.ui.Window;
import org.openbravo.service.json.DataResolvingMode;
import org.openbravo.service.json.DataToJsonConverter;

import java.util.Map;

import org.openbravo.model.ad.domain.ReferencedTree;
import org.openbravo.userinterface.selector.Selector;
import org.openbravo.userinterface.selector.SelectorField;

import com.etendoerp.metadata.data.ProcessAccessChecker;
import com.etendoerp.metadata.data.ReferenceSelectors;
import com.etendoerp.metadata.utils.Constants;
import com.etendoerp.metadata.utils.LegacyUtils;
import com.etendoerp.metadata.utils.Utils;

@MockitoSettings(strictness = Strictness.LENIENT)
@ExtendWith(MockitoExtension.class)
@SuppressWarnings("java:S1448")
class FieldBuilderWithColumnTest {

    @Mock
    private Field field;
    @Mock
    private FieldAccess fieldAccess;
    @Mock
    private Column column;
    @Mock
    private Reference reference;
    @Mock
    private Table table;
    @Mock
    private Tab tab;
    @Mock
    private Tab referencedTab;
    @Mock
    private Window referencedWindow;
    @Mock
    private Language language;
    @Mock
    private Process process;
    @Mock
    private Property referencedProperty;
    @Mock
    private Property fieldProperty;
    @Mock
    private Entity referencedEntity;
    @Mock
    private Entity tabEntity;
    @Mock
    private OBDal obDal;
    @Mock
    private OBCriteria<Tab> criteria;
    @Mock
    private OBContext obContext;
    private static final String PAYMENT_TERMS = "paymentTerms";
    private static final String SELECTOR_KEY = "selector";
    private static final String OUT_FIELDS_KEY = "outFields";
    private static final String BUTTON_REF_LIST_STRING = "buttonRefList";
    private static final String WINDOW_ID_STRING = "window-id";
    private static final String ROLE_ID_STRING = "role-id";
    private static final String PROCESS_ID_KEY = "processId";

    private static final String METH_CHECK_ACCESS_IN_DB = "checkAccessInDB";
    private static final String METH_IS_WINDOW_ACCESSIBLE = "isWindowAccessible";
    private static final String METH_ADD_LINK_ACCESSIBILITY = "addLinkAccessibilityInfo";

    private static final String IS_REFERENCE_WINDOW_STRING = "isReferencedWindowAccessible";
    private static final String FIELD_GROUP_COLLAPSED = "fieldGroupCollapsed";
    private static final String FIELD_GROUP_NAME = "fieldGroupName";
    private static final String LANG_ES = "es_ES";
    private static final String FIELD_GROUP_BASE_NAME = "Main Information";
    private static final String PROP_REFERENCED_WINDOW_ID = "referencedWindowId";
    private static final String GRID_DISPLAY_LOGIC_EXPRESSION = "gridDisplayLogicExpression";

    private FieldBuilderWithColumn fieldBuilder;

    @BeforeEach
    void setUp() {
        when(field.getId()).thenReturn(FIELD_ID);
        when(field.getColumn()).thenReturn(column);
        when(field.getTab()).thenReturn(tab);
        when(field.getName()).thenReturn(TEST_FIELD);
        when(field.isReadOnly()).thenReturn(false);

        when(column.getDBColumnName()).thenReturn(TEST_COLUMN_NAME);
        when(column.getTable()).thenReturn(table);
        when(column.getReference()).thenReturn(reference);
        when(column.getReferenceSearchKey()).thenReturn(reference);
        when(column.isUpdatable()).thenReturn(true);
        when(column.isMandatory()).thenReturn(false);

        when(reference.getId()).thenReturn("reference-id");

        when(tab.getTable()).thenReturn(table);
        when(table.getDBTableName()).thenReturn(TEST_TABLE_NAME);
        when(table.getDataOriginType()).thenReturn(ApplicationConstants.TABLEBASEDTABLE);

        when(fieldProperty.getEntity()).thenReturn(tabEntity);
        when(tabEntity.getTableId()).thenReturn(TABLE_ID);

        when(obContext.getLanguage()).thenReturn(language);

        // Clear static cache via reflection
        try {
            java.lang.reflect.Field cacheField = FieldBuilderWithColumn.class.getDeclaredField("windowAccessCache");
            cacheField.setAccessible(true);
            Map<?, ?> cache = (Map<?, ?>) cacheField.get(null);
            cache.clear();
        } catch (Exception e) {
            fail("Could not clear windowAccessCache: " + e.getMessage());
        }
    }

    /* ---------------------------------------------------------------------- */
    /* Helpers */
    /* ---------------------------------------------------------------------- */

    private JSONObject executeToJSON(Runnable extraMocks) throws JSONException {
        try (MockedStatic<OBContext> mockedOBContext = mockStatic(OBContext.class);
                MockedStatic<KernelUtils> mockedKernelUtils = mockStatic(KernelUtils.class);
                MockedConstruction<DataToJsonConverter> ignored = mockConstruction(
                        DataToJsonConverter.class,
                        (mock, context) -> {
                            JSONObject base = new JSONObject().put("id", FIELD_ID);
                            when(mock.toJsonObject(any(Field.class),
                                    eq(DataResolvingMode.FULL_TRANSLATABLE)))
                                    .thenReturn(base);
                            when(mock.toJsonObject(any(Column.class),
                                    eq(DataResolvingMode.FULL_TRANSLATABLE)))
                                    .thenReturn(new JSONObject().put("id",
                                            COLUMN_ID));
                        })) {

            mockedOBContext.when(OBContext::getOBContext).thenReturn(obContext);
            mockedKernelUtils.when(() -> KernelUtils.getProperty(field)).thenReturn(fieldProperty);

            when(obContext.getLanguage()).thenReturn(language);

            if (extraMocks != null) {
                extraMocks.run();
            }

            fieldBuilder = spy(new FieldBuilderWithColumn(field, fieldAccess));
            doReturn(new String[] { TEST_FIELD })
                    .when(fieldBuilder).resolveHQLColumnName(true, TEST_TABLE_NAME, TEST_COLUMN_NAME);
            return fieldBuilder.toJSON();
        }
    }

    private JSONObject executeWithExpressionParser(
            String jsExpression,
            Runnable extraMocks) throws JSONException {

        try (MockedConstruction<DynamicExpressionParser> ignored = mockConstruction(
                DynamicExpressionParser.class,
                (mock, context) -> when(mock.getJSExpression()).thenReturn(jsExpression))) {
            return executeToJSON(extraMocks);
        }
    }

    /* ---------------------------------------------------------------------- */
    /* Tests */
    /* ---------------------------------------------------------------------- */

    @Test
    void testToJSONWithProcessAction() throws JSONException {
        when(column.getProcess()).thenReturn(process);

        try (MockedStatic<ProcessActionBuilder> mocked = mockStatic(ProcessActionBuilder.class)) {

            mocked.when(() -> ProcessActionBuilder.getFieldProcess(field, process))
                    .thenReturn(new JSONObject().put(PROCESS_ID_KEY, "process-id"));

            JSONObject result = executeToJSON(null);
            assertTrue(result.has("processAction"));
        }
    }

    /**
     * Tests that a button field carries the role's process access, so the client can disable the
     * button as Classic does instead of hiding it.
     *
     * @throws JSONException if the field JSON cannot be built or read
     */
    @Test
    void testToJSONFlagsProcessAccessOfButtonField() throws JSONException {
        when(column.getProcess()).thenReturn(process);

        try (MockedStatic<ProcessActionBuilder> mocked = mockStatic(ProcessActionBuilder.class);
                MockedStatic<ProcessAccessChecker> checker = mockStatic(ProcessAccessChecker.class)) {

            mocked.when(() -> ProcessActionBuilder.getFieldProcess(field, process))
                    .thenReturn(new JSONObject().put(PROCESS_ID_KEY, "process-id"));
            checker.when(() -> ProcessAccessChecker.isProcessAccessible(field)).thenReturn(false);

            JSONObject result = executeToJSON(null);
            assertFalse(result.getBoolean(Constants.JSON_IS_PROCESS_ACCESSIBLE_KEY));
        }
    }

    @Test
    void testToJSONWithLegacyProcess() throws JSONException {
        try (MockedStatic<LegacyUtils> legacy = mockStatic(LegacyUtils.class);
                MockedStatic<LegacyProcessResolver> resolver = mockStatic(LegacyProcessResolver.class);
                MockedStatic<ProcessActionBuilder> builder = mockStatic(ProcessActionBuilder.class)) {

            resolver.when(() -> LegacyProcessResolver.isLegacy(field)).thenReturn(true);
            legacy.when(() -> LegacyUtils.getLegacyProcess(FIELD_ID)).thenReturn(process);

            builder.when(() -> ProcessActionBuilder.getFieldProcess(field, process))
                    .thenReturn(new JSONObject().put(PROCESS_ID_KEY, "legacy"));

            JSONObject result = executeToJSON(null);
            assertTrue(result.has("processAction"));
        }
    }

    @Test
    void testToJSONWithReadOnlyLogic() throws JSONException {
        when(column.getReadOnlyLogic()).thenReturn("@test@='Y'");

        JSONObject result = executeWithExpressionParser(
                "test == 'Y'",
                null);

        assertEquals("test == 'Y'", result.getString("readOnlyLogicExpression"));
    }

    @Test
    void testToJSONWithComplexDisplayLogic() throws JSONException {
        when(field.getDisplayLogic())
                .thenReturn("@Product@='Y' & @Customer@!='null'");

        JSONObject result = executeWithExpressionParser(
                "context.Product=='Y' && context.Customer!=null",
                null);

        assertNotNull(result);
    }

    /**
     * Asserts that when the field has a non-blank {@code displaylogicgrid}
     * (such as the {@code @ACCT_DIMENSION_DISPLAY@} placeholder classic UI
     * rewrites per field), the resulting JSON exposes the rewritten
     * expression under {@code gridDisplayLogicExpression}.
     */
    @Test
    void testToJSONWithGridDisplayLogic() throws JSONException {
        String rewritten = "(context.$IsAcctDimCentrally === 'Y' && context['$Element_BP_APP_L'] === 'Y')";
        when(field.getDisplaylogicgrid()).thenReturn("@ACCT_DIMENSION_DISPLAY@");

        JSONObject result = executeWithExpressionParser(rewritten, null);

        assertTrue(result.has(GRID_DISPLAY_LOGIC_EXPRESSION));
        assertEquals(rewritten, result.getString(GRID_DISPLAY_LOGIC_EXPRESSION));
    }

    /**
     * Asserts that {@code gridDisplayLogicExpression} is omitted when the
     * field's {@code displaylogicgrid} column is {@code null} (the typical
     * case for non-accounting-dimension fields).
     */
    @Test
    void testToJSONWithoutGridDisplayLogicWhenNull() throws JSONException {
        when(field.getDisplaylogicgrid()).thenReturn(null);

        JSONObject result = executeToJSON(null);

        assertFalse(result.has(GRID_DISPLAY_LOGIC_EXPRESSION));
    }

    /**
     * Asserts that {@code gridDisplayLogicExpression} is omitted when the
     * field's {@code displaylogicgrid} column is blank, matching the
     * defensive guard in {@code FieldBuilder#addGridDisplayLogic}.
     */
    @Test
    void testToJSONWithoutGridDisplayLogicWhenBlank() throws JSONException {
        when(field.getDisplaylogicgrid()).thenReturn("   ");

        JSONObject result = executeToJSON(null);

        assertFalse(result.has(GRID_DISPLAY_LOGIC_EXPRESSION));
    }

    @Test
    void testToJSONWithMandatoryColumn() throws JSONException {
        when(column.isMandatory()).thenReturn(true);

        JSONObject result = executeToJSON(null);
        assertNotNull(result);
    }

    @Test
    void testToJSONWithButtonReferenceList() throws JSONException {
        when(column.getReference().getId()).thenReturn(Constants.BUTTON_REFERENCE_ID);

        org.openbravo.model.ad.domain.List item = mock(org.openbravo.model.ad.domain.List.class);

        when(item.getId()).thenReturn(LIST_ID);
        when(item.getSearchKey()).thenReturn("BTN");
        when(item.get(anyString(), any(Language.class), anyString()))
                .thenReturn("Button");

        when(reference.getADListList()).thenReturn(List.of(item));

        JSONObject result = executeToJSON(null);

        assertTrue(result.has(BUTTON_REF_LIST_STRING));
        assertEquals(1, result.getJSONArray(BUTTON_REF_LIST_STRING).length());
    }

    @Test
    void testToJSONWithoutButtonReference() throws JSONException {
        when(column.getReference().getId()).thenReturn("OTHER");

        JSONObject result = executeToJSON(null);
        assertFalse(result.has(BUTTON_REF_LIST_STRING));
    }

    @Test
    void testToJSONWithEmptyReferenceList() throws JSONException {
        when(reference.getId()).thenReturn(Constants.LIST_REFERENCE_ID);
        when(reference.getADListList()).thenReturn(Collections.emptyList());

        JSONObject result = executeToJSON(null);

        assertTrue(result.has(REF_LIST));
        assertEquals(0, result.getJSONArray(REF_LIST).length());
    }

    @Test
    void testIsParentRecordPropertyTrue() throws JSONException {
        Tab parentTab = mock(Tab.class);
        Table parentTable = mock(Table.class);
        Entity parentEntity = mock(Entity.class);

        when(column.isLinkToParentColumn()).thenReturn(true);
        when(parentTab.getTable()).thenReturn(parentTable);
        when(parentTable.getDBTableName()).thenReturn(TEST_TABLE_NAME);
        when(parentTable.getDataOriginType()).thenReturn(ApplicationConstants.TABLEBASEDTABLE);

        when(referencedProperty.getEntity()).thenReturn(parentEntity);
        when(fieldProperty.getReferencedProperty()).thenReturn(referencedProperty);

        try (MockedStatic<OBContext> mockedOBContext = mockStatic(OBContext.class);
                MockedStatic<KernelUtils> mockedKernelUtils = mockStatic(KernelUtils.class);
                MockedStatic<org.openbravo.base.model.ModelProvider> mockedModelProvider = mockStatic(
                        org.openbravo.base.model.ModelProvider.class);
                MockedStatic<OBDal> mockedOBDal = mockStatic(OBDal.class);
                MockedStatic<Utils> mockedUtils = mockStatic(Utils.class);
                MockedConstruction<DataToJsonConverter> ignored = mockConstruction(
                        DataToJsonConverter.class,
                        (mock, context) -> {
                            JSONObject base = new JSONObject().put("id", FIELD_ID);
                            when(mock.toJsonObject(any(Field.class),
                                    eq(DataResolvingMode.FULL_TRANSLATABLE)))
                                    .thenReturn(base);
                            when(mock.toJsonObject(any(Column.class),
                                    eq(DataResolvingMode.FULL_TRANSLATABLE)))
                                    .thenReturn(new JSONObject().put("id",
                                            COLUMN_ID));
                        })) {

            mockedOBContext.when(OBContext::getOBContext).thenReturn(obContext);
            when(obContext.getLanguage()).thenReturn(language);

            // Mock OBDal to avoid EntityAccessChecker null issue
            mockedOBDal.when(OBDal::getInstance).thenReturn(obDal);
            setupOBDalWithTabCriteria(obDal, table, criteria);

            // Mock Utils.getReferencedTab to avoid internal OBDal call
            mockedUtils.when(() -> Utils.getReferencedTab(any(Property.class))).thenReturn(null);

            KernelUtils kernelUtilsInstance = mock(KernelUtils.class);
            mockedKernelUtils.when(KernelUtils::getInstance).thenReturn(kernelUtilsInstance);
            when(kernelUtilsInstance.getParentTab(tab)).thenReturn(parentTab);
            mockedKernelUtils.when(() -> KernelUtils.getProperty(field)).thenReturn(fieldProperty);

            org.openbravo.base.model.ModelProvider modelProviderInstance = mock(
                    org.openbravo.base.model.ModelProvider.class);
            mockedModelProvider.when(org.openbravo.base.model.ModelProvider::getInstance)
                    .thenReturn(modelProviderInstance);
            when(modelProviderInstance.getEntityByTableName(TEST_TABLE_NAME)).thenReturn(parentEntity);

            fieldBuilder = spy(new FieldBuilderWithColumn(field, fieldAccess));
            doReturn(new String[] { TEST_FIELD })
                    .when(fieldBuilder).resolveHQLColumnName(true, TEST_TABLE_NAME, TEST_COLUMN_NAME);
            JSONObject result = fieldBuilder.toJSON();

            assertTrue(result.has("isParentRecordProperty"));
            assertTrue(result.getBoolean("isParentRecordProperty"));
        }
    }

    @Test
    void testReferencedPropertyExceptionIsHandled() throws JSONException {
        try (MockedStatic<OBContext> mockedOBContext = mockStatic(OBContext.class);
                MockedStatic<KernelUtils> mockedKernelUtils = mockStatic(KernelUtils.class);
                MockedConstruction<DataToJsonConverter> ignored = mockConstruction(
                        DataToJsonConverter.class,
                        (mock, context) -> {
                            JSONObject base = new JSONObject().put("id", FIELD_ID);
                            when(mock.toJsonObject(any(Field.class),
                                    eq(DataResolvingMode.FULL_TRANSLATABLE)))
                                    .thenReturn(base);
                            when(mock.toJsonObject(any(Column.class),
                                    eq(DataResolvingMode.FULL_TRANSLATABLE)))
                                    .thenReturn(new JSONObject().put("id",
                                            COLUMN_ID));
                        })) {

            mockedOBContext.when(OBContext::getOBContext).thenReturn(obContext);
            when(obContext.getLanguage()).thenReturn(language);

            mockedKernelUtils.when(() -> KernelUtils.getProperty(field))
                    .thenThrow(new RuntimeException("Test exception"));

            fieldBuilder = spy(new FieldBuilderWithColumn(field, fieldAccess));
            doReturn(new String[] { TEST_FIELD })
                    .when(fieldBuilder).resolveHQLColumnName(true, TEST_TABLE_NAME, TEST_COLUMN_NAME);
            JSONObject result = fieldBuilder.toJSON();

            // Should not throw, and should not have referencedEntity
            assertNotNull(result);
            assertFalse(result.has("referencedEntity"));
        }
    }

    @Test
    void testGetColumnUpdatableReturnsTrueWhenColumnIsNull() throws JSONException {
        when(field.getColumn()).thenReturn(null);

        try (MockedStatic<OBContext> mockedOBContext = mockStatic(OBContext.class);
                MockedStatic<KernelUtils> mockedKernelUtils = mockStatic(KernelUtils.class);
                MockedConstruction<DataToJsonConverter> ignored = mockConstruction(
                        DataToJsonConverter.class,
                        (mock, context) -> {
                            JSONObject base = new JSONObject().put("id", FIELD_ID);
                            when(mock.toJsonObject(any(Field.class),
                                    eq(DataResolvingMode.FULL_TRANSLATABLE)))
                                    .thenReturn(base);
                        })) {

            mockedOBContext.when(OBContext::getOBContext).thenReturn(obContext);
            when(obContext.getLanguage()).thenReturn(language);

            mockedKernelUtils.when(() -> KernelUtils.getProperty(field)).thenReturn(fieldProperty);

            // FieldBuilderWithColumn cannot be instantiated with null column
            // This test verifies the getColumnUpdatable method returns true when column is
            // null
            // by checking that FieldBuilderWithColumn handles the null case in
            // getColumnUpdatable
            when(field.getColumn()).thenReturn(column); // reset for constructor
            fieldBuilder = new FieldBuilderWithColumn(field, fieldAccess);

            // After construction, simulate null column
            when(field.getColumn()).thenReturn(null);
            // The getColumnUpdatable should return true as fallback
            assertTrue(fieldBuilder.getColumnUpdatable());
        }
    }

    @Test
    void testCheckAccessInDBAccessible() throws Exception {
        Role role = mock(Role.class);
        String windowId = WINDOW_ID_STRING;
        @SuppressWarnings("unchecked")
        OBCriteria<WindowAccess> criteriaMock = mock(OBCriteria.class);

        try (MockedStatic<OBDal> mockedOBDal = mockStatic(OBDal.class);
                MockedStatic<OBContext> mockedOBContext = mockStatic(OBContext.class);
                MockedConstruction<DataToJsonConverter> ignored = mockConstruction(DataToJsonConverter.class)) {

            mockedOBContext.when(OBContext::getOBContext).thenReturn(obContext);
            mockedOBDal.when(OBDal::getReadOnlyInstance).thenReturn(obDal);
            setupWindowAccessMocks(obDal, windowId, criteriaMock, mock(WindowAccess.class));

            fieldBuilder = new FieldBuilderWithColumn(field, fieldAccess);
            boolean result = (boolean) invokePrivate(fieldBuilder, METH_CHECK_ACCESS_IN_DB,
                    new Class[] { Role.class, String.class }, role, windowId);
            assertTrue(result);
        }
    }

    @Test
    void testCheckAccessInDBNotAccessible() throws Exception {
        Role role = mock(Role.class);
        String windowId = WINDOW_ID_STRING;
        @SuppressWarnings("unchecked")
        OBCriteria<WindowAccess> criteriaMock = mock(OBCriteria.class);

        try (MockedStatic<OBDal> mockedOBDal = mockStatic(OBDal.class);
                MockedStatic<OBContext> mockedOBContext = mockStatic(OBContext.class);
                MockedConstruction<DataToJsonConverter> ignored = mockConstruction(DataToJsonConverter.class)) {

            mockedOBContext.when(OBContext::getOBContext).thenReturn(obContext);
            mockedOBDal.when(OBDal::getReadOnlyInstance).thenReturn(obDal);
            setupWindowAccessMocks(obDal, windowId, criteriaMock, null);

            fieldBuilder = new FieldBuilderWithColumn(field, fieldAccess);
            boolean result = (boolean) invokePrivate(fieldBuilder, METH_CHECK_ACCESS_IN_DB,
                    new Class[] { Role.class, String.class }, role, windowId);
            assertFalse(result);
        }
    }

    @Test
    void testIsWindowAccessibleCached() throws Exception {
        Role role = mock(Role.class);
        when(role.getId()).thenReturn(ROLE_ID_STRING);
        String windowId = WINDOW_ID_STRING;
        @SuppressWarnings("unchecked")
        OBCriteria<WindowAccess> criteriaMock = mock(OBCriteria.class);

        try (MockedStatic<OBDal> mockedOBDal = mockStatic(OBDal.class);
                MockedStatic<OBContext> mockedOBContext = mockStatic(OBContext.class);
                MockedConstruction<DataToJsonConverter> ignored = mockConstruction(DataToJsonConverter.class)) {
            mockedOBContext.when(OBContext::getOBContext).thenReturn(obContext);
            when(obContext.getRole()).thenReturn(role);
            mockedOBDal.when(OBDal::getReadOnlyInstance).thenReturn(obDal);

            setupWindowAccessMocks(obDal, windowId, criteriaMock, mock(WindowAccess.class));

            fieldBuilder = new FieldBuilderWithColumn(field, fieldAccess);

            // First call hits DB
            invokePrivate(fieldBuilder, METH_IS_WINDOW_ACCESSIBLE, new Class[] { String.class }, windowId);
            // Second call should use cache
            invokePrivate(fieldBuilder, METH_IS_WINDOW_ACCESSIBLE, new Class[] { String.class }, windowId);

            verify(obDal, times(1)).createCriteria(WindowAccess.class);
        }
    }

    @Test
    void testToJSONWithPropertyFieldSetsCorrectInputNameAndPropertyPath() throws JSONException {
        // field.getProperty() returns a non-null value → triggers the property-field branch
        // in addColumnSpecificProperties(), which generates inp_propertyField_* inputName
        // and adds column.propertyPath.
        String propertyPath = "testEntity.testProp";
        String expectedInputName = "inp_propertyField_testfield_testColumn"; // Sqlc("testField") → "testfield"

        JSONObject result = executeToJSON(() -> when(field.getProperty()).thenReturn(propertyPath));

        assertEquals(expectedInputName, result.getString("inputName"),
                "inputName for property fields must follow FormInitializationComponent naming convention");
        assertTrue(result.getJSONObject("column").has("propertyPath"),
                "column JSON must expose propertyPath so the frontend can detect property fields");
        assertEquals(propertyPath, result.getJSONObject("column").getString("propertyPath"));
    }

    /**
     * Tests that a property field whose path crosses a related record is named after that path, the
     * key under which the datasource returns its value, instead of the property of its column.
     *
     * @throws JSONException if JSON creation fails
     */
    @Test
    void testToJSONWithDottedPropertyFieldUsesPathAsHqlName() throws JSONException {
        JSONObject result = executeToJSON(() -> when(field.getProperty()).thenReturn("testEntity.testProp"));

        assertEquals("testEntity$testProp", result.getString("hqlName"),
                "hqlName of a property field must match the datasource key of its _extraProperties value");
    }

    /* ---------------------------------------------------------------------- */
    /* Color field name tests */
    /* ---------------------------------------------------------------------- */

    /**
     * Helper that builds a full try-with-resources block, allowing callers to provide extra
     * mock setup for {@code Utils} and the referenced property/entity.
     */
    private JSONObject executeToJSONWithUtils(Runnable extraMocks) throws JSONException {
        try (MockedStatic<OBContext> mockedOBContext = mockStatic(OBContext.class);
                MockedStatic<KernelUtils> mockedKernelUtils = mockStatic(KernelUtils.class);
                MockedStatic<OBDal> mockedOBDal = mockStatic(OBDal.class);
                MockedStatic<Utils> mockedUtils = mockStatic(Utils.class);
                MockedConstruction<DataToJsonConverter> ignored = mockConstruction(
                        DataToJsonConverter.class,
                        (mock, context) -> {
                            JSONObject base = new JSONObject().put("id", FIELD_ID);
                            when(mock.toJsonObject(any(Field.class),
                                    eq(DataResolvingMode.FULL_TRANSLATABLE))).thenReturn(base);
                            when(mock.toJsonObject(any(Column.class),
                                    eq(DataResolvingMode.FULL_TRANSLATABLE)))
                                    .thenReturn(new JSONObject().put("id", COLUMN_ID));
                        })) {

            mockedOBContext.when(OBContext::getOBContext).thenReturn(obContext);
            when(obContext.getLanguage()).thenReturn(language);
            mockedKernelUtils.when(() -> KernelUtils.getProperty(field)).thenReturn(fieldProperty);
            mockedUtils.when(() -> Utils.getReferencedTab(any(Property.class))).thenReturn(null);

            // Prevent OBDal.get() from hitting EntityAccessChecker when referencedProperty is non-null
            mockedOBDal.when(OBDal::getInstance).thenReturn(obDal);
            setupOBDalWithTabCriteria(obDal, table, criteria);

            if (extraMocks != null) {
                extraMocks.run();
            }

            fieldBuilder = spy(new FieldBuilderWithColumn(field, fieldAccess));
            doReturn(new String[] { TEST_FIELD })
                    .when(fieldBuilder).resolveHQLColumnName(true, TEST_TABLE_NAME, TEST_COLUMN_NAME);
            return fieldBuilder.toJSON();
        }
    }

    @Test
    void testColorFieldNamePresentWhenReferencedEntityHasColorProperty() throws JSONException {
        Property colorProperty = mock(Property.class);
        DomainType colorDomainType = mock(DomainType.class);
        org.openbravo.base.model.Reference colorReference = mock(org.openbravo.base.model.Reference.class);

        when(colorProperty.isOneToMany()).thenReturn(false);
        when(colorProperty.isId()).thenReturn(false);
        when(colorProperty.getDomainType()).thenReturn(colorDomainType);
        when(colorDomainType.getReference()).thenReturn(colorReference);
        when(colorReference.getId()).thenReturn(Constants.COLOR_REFERENCE_ID);
        when(colorProperty.getName()).thenReturn("color");

        when(fieldProperty.getReferencedProperty()).thenReturn(referencedProperty);
        when(referencedProperty.getEntity()).thenReturn(referencedEntity);
        when(referencedEntity.getProperties()).thenReturn(List.of(colorProperty));

        JSONObject result = executeToJSONWithUtils(null);

        assertTrue(result.has(Constants.COLOR_FIELD_NAME),
                "colorFieldName must be present when referenced entity has a Color-typed property");
        assertEquals("color", result.getString(Constants.COLOR_FIELD_NAME));
    }

    @Test
    void testColorFieldNameAbsentWhenReferencedEntityHasNoColorProperty() throws JSONException {
        Property nonColorProperty = mock(Property.class);
        DomainType nonColorDomainType = mock(DomainType.class);
        org.openbravo.base.model.Reference nonColorReference = mock(org.openbravo.base.model.Reference.class);

        when(nonColorProperty.isOneToMany()).thenReturn(false);
        when(nonColorProperty.isId()).thenReturn(false);
        when(nonColorProperty.getDomainType()).thenReturn(nonColorDomainType);
        when(nonColorDomainType.getReference()).thenReturn(nonColorReference);
        when(nonColorReference.getId()).thenReturn("10"); // String reference, not Color

        when(fieldProperty.getReferencedProperty()).thenReturn(referencedProperty);
        when(referencedProperty.getEntity()).thenReturn(referencedEntity);
        when(referencedEntity.getProperties()).thenReturn(List.of(nonColorProperty));

        JSONObject result = executeToJSONWithUtils(null);

        assertFalse(result.has(Constants.COLOR_FIELD_NAME),
                "colorFieldName must be absent when referenced entity has no Color-typed property");
    }

    @Test
    void testColorFieldNameAbsentWhenNoReferencedProperty() throws JSONException {
        // fieldProperty.getReferencedProperty() returns null by default (not mocked)
        JSONObject result = executeToJSONWithUtils(null);

        assertFalse(result.has(Constants.COLOR_FIELD_NAME),
                "colorFieldName must be absent when the field has no referenced property");
    }

    @Test
    void testAddLinkAccessibilityInfoWhenAccessible() throws JSONException {
        // Prepare JSON with referencedWindowId
        JSONObject json = new JSONObject();
        json.put(PROP_REFERENCED_WINDOW_ID, WINDOW_ID_STRING);

        Role role = mock(Role.class);
        when(role.getId()).thenReturn(ROLE_ID_STRING);
        @SuppressWarnings("unchecked")
        OBCriteria<WindowAccess> criteriaMock = mock(OBCriteria.class);

        try (MockedStatic<OBContext> mockedOBContext = mockStatic(OBContext.class);
                MockedStatic<OBDal> mockedOBDal = mockStatic(OBDal.class);
                MockedConstruction<DataToJsonConverter> ignored = mockConstruction(DataToJsonConverter.class)) {

            mockedOBContext.when(OBContext::getOBContext).thenReturn(obContext);
            when(obContext.getRole()).thenReturn(role);
            mockedOBDal.when(OBDal::getReadOnlyInstance).thenReturn(obDal);

            setupWindowAccessMocks(obDal, WINDOW_ID_STRING, criteriaMock, mock(WindowAccess.class));

            fieldBuilder = new FieldBuilderWithColumn(field, fieldAccess);
            try {
                setJson(fieldBuilder, json);
                invokePrivate(fieldBuilder, METH_ADD_LINK_ACCESSIBILITY, new Class[] {});

                assertTrue(json.has(IS_REFERENCE_WINDOW_STRING));
                assertTrue(json.getBoolean(IS_REFERENCE_WINDOW_STRING));
            } catch (Exception e) {
                fail("Reflection failed: " + e.getMessage());
            }
        }
    }

    @Test
    void testFieldGroupCollapsedTrueIsSerializedInJSON() throws JSONException {
        FieldGroup fieldGroup = mock(FieldGroup.class);
        when(fieldGroup.isCollapsed()).thenReturn(Boolean.TRUE);
        when(field.getFieldGroup()).thenReturn(fieldGroup);

        JSONObject result = executeToJSON(null);

        assertTrue(result.has(FIELD_GROUP_COLLAPSED));
        assertTrue(result.getBoolean(FIELD_GROUP_COLLAPSED));
    }

    @Test
    void testFieldGroupCollapsedFalseIsSerializedInJSON() throws JSONException {
        FieldGroup fieldGroup = mock(FieldGroup.class);
        when(fieldGroup.isCollapsed()).thenReturn(Boolean.FALSE);
        when(field.getFieldGroup()).thenReturn(fieldGroup);

        JSONObject result = executeToJSON(null);

        assertTrue(result.has(FIELD_GROUP_COLLAPSED));
        assertFalse(result.getBoolean(FIELD_GROUP_COLLAPSED));
    }

    @Test
    void testFieldGroupCollapsedKeyAbsentWhenNoFieldGroup() throws JSONException {
        when(field.getFieldGroup()).thenReturn(null);

        JSONObject result = executeToJSON(null);

        assertFalse(result.has(FIELD_GROUP_COLLAPSED));
        assertFalse(result.has(FIELD_GROUP_NAME));
    }

    @Test
    void testFieldGroupNameWithMatchingTranslationIsSerializedInJSON() throws JSONException {
        FieldGroup fieldGroup = mock(FieldGroup.class);
        FieldGroupTrl trl = mock(FieldGroupTrl.class);
        Language trlLanguage = mock(Language.class);

        when(language.getId()).thenReturn(LANG_ES);
        when(trlLanguage.getId()).thenReturn(LANG_ES);
        when(trl.getLanguage()).thenReturn(trlLanguage);
        when(trl.getName()).thenReturn("Información Principal");
        when(fieldGroup.getADFieldGroupTrlList()).thenReturn(List.of(trl));
        when(fieldGroup.isCollapsed()).thenReturn(Boolean.FALSE);
        when(field.getFieldGroup()).thenReturn(fieldGroup);

        JSONObject result = executeToJSON(null);

        assertTrue(result.has(FIELD_GROUP_NAME));
        assertEquals("Información Principal", result.getString(FIELD_GROUP_NAME));
    }

    @Test
    void testFieldGroupNameFallsBackToBaseNameWhenNoMatchingTranslation() throws JSONException {
        FieldGroup fieldGroup = mock(FieldGroup.class);
        FieldGroupTrl trl = mock(FieldGroupTrl.class);
        Language trlLanguage = mock(Language.class);

        when(language.getId()).thenReturn(LANG_ES);
        when(trlLanguage.getId()).thenReturn("en_US");
        when(trl.getLanguage()).thenReturn(trlLanguage);
        when(trl.getName()).thenReturn(FIELD_GROUP_BASE_NAME);
        when(fieldGroup.getADFieldGroupTrlList()).thenReturn(List.of(trl));
        when(fieldGroup.getName()).thenReturn(FIELD_GROUP_BASE_NAME);
        when(fieldGroup.isCollapsed()).thenReturn(Boolean.FALSE);
        when(field.getFieldGroup()).thenReturn(fieldGroup);

        JSONObject result = executeToJSON(null);

        assertTrue(result.has(FIELD_GROUP_NAME));
        assertEquals(FIELD_GROUP_BASE_NAME, result.getString(FIELD_GROUP_NAME));
    }

    @Test
    void testFieldGroupNameFallsBackToBaseNameWhenTranslationListIsEmpty() throws JSONException {
        FieldGroup fieldGroup = mock(FieldGroup.class);

        when(language.getId()).thenReturn(LANG_ES);
        when(fieldGroup.getADFieldGroupTrlList()).thenReturn(Collections.emptyList());
        when(fieldGroup.getName()).thenReturn("Dimensions");
        when(fieldGroup.isCollapsed()).thenReturn(Boolean.TRUE);
        when(field.getFieldGroup()).thenReturn(fieldGroup);

        JSONObject result = executeToJSON(null);

        assertTrue(result.has(FIELD_GROUP_NAME));
        assertEquals("Dimensions", result.getString(FIELD_GROUP_NAME));
    }

    private JSONObject invokeAddComboSelectInfoAndGetJson(
            ReferenceSelectors selectors,
            MockedStatic<FieldBuilder> mockedFieldBuilder) throws Exception {

        mockedFieldBuilder.when(() -> FieldBuilder.getSelectorInfo(anyString(), any()))
                .thenReturn(new JSONObject());
        mockedFieldBuilder.when(() -> FieldBuilder.getReferenceSelectors(any()))
                .thenReturn(selectors);

        fieldBuilder = new FieldBuilderWithColumn(field, fieldAccess);
        invokePrivate(fieldBuilder, "addComboSelectInfo",
                new Class<?>[] { Field.class }, field);

        java.lang.reflect.Field jsonField = FieldBuilder.class.getDeclaredField("json");
        jsonField.setAccessible(true);
        return (JSONObject) jsonField.get(fieldBuilder);
    }

    @Test
    void testAddComboSelectInfoIncludesOutFieldsForObuiselSelector() throws Exception {
        Selector mockSelector = mock(Selector.class);

        SelectorField outSf = mock(SelectorField.class);
        when(outSf.isOutfield()).thenReturn(true);
        when(outSf.isActive()).thenReturn(true);
        when(outSf.getProperty()).thenReturn(PAYMENT_TERMS);
        when(outSf.getSuffix()).thenReturn(null);
        when(mockSelector.getOBUISELSelectorFieldList()).thenReturn(List.of(outSf));

        Field targetField = mock(Field.class);
        Column targetCol = mock(Column.class);
        when(targetField.getObuiselOutfield()).thenReturn(outSf);
        when(targetField.getColumn()).thenReturn(targetCol);
        when(targetCol.getDBColumnName()).thenReturn("C_PaymentTerm_ID");
        when(targetField.getName()).thenReturn("Payment Terms");
        when(tab.getADFieldList()).thenReturn(List.of(targetField));

        when(reference.getId()).thenReturn("95E2A8B50A254B2AAE6774B8C2F28120");

        try (MockedStatic<OBContext> mockedOBContext = mockStatic(OBContext.class);
             MockedStatic<FieldBuilder> mockedFieldBuilder = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS);
             MockedConstruction<DataToJsonConverter> ignored = mockDataToJsonConverter()) {

            mockedOBContext.when(OBContext::getOBContext).thenReturn(obContext);
            mockedFieldBuilder.when(() -> FieldBuilder.getPropertyOrDataSourceField(outSf))
                    .thenReturn(PAYMENT_TERMS);

            JSONObject json = invokeAddComboSelectInfoAndGetJson(
                    new ReferenceSelectors(mockSelector, null), mockedFieldBuilder);

            assertTrue(json.has(SELECTOR_KEY));
            JSONObject selectorJson = json.getJSONObject(SELECTOR_KEY);
            assertTrue(selectorJson.has(OUT_FIELDS_KEY));
            JSONArray outFields = selectorJson.getJSONArray(OUT_FIELDS_KEY);
            assertEquals(1, outFields.length());
            assertEquals("field", outFields.getJSONObject(0).getString("type"));
            assertEquals(PAYMENT_TERMS, outFields.getJSONObject(0).getString("selectorFieldProperty"));
        }
    }

    @Test
    void testAddComboSelectInfoTreeSelectorDoesNotIncludeOutFields() throws Exception {
        when(reference.getId()).thenReturn("8C57A4A2E05F4261A1FADF47C30398AD");
        ReferencedTree mockTree = mock(ReferencedTree.class);

        try (MockedStatic<OBContext> mockedOBContext = mockStatic(OBContext.class);
             MockedStatic<FieldBuilder> mockedFieldBuilder = mockStatic(FieldBuilder.class, CALLS_REAL_METHODS);
             MockedConstruction<DataToJsonConverter> ignored = mockDataToJsonConverter()) {

            mockedOBContext.when(OBContext::getOBContext).thenReturn(obContext);

            JSONObject json = invokeAddComboSelectInfoAndGetJson(
                    new ReferenceSelectors(null, mockTree), mockedFieldBuilder);

            if (json.has(SELECTOR_KEY)) {
                assertFalse(json.getJSONObject(SELECTOR_KEY).has(OUT_FIELDS_KEY));
            }
        }
    }
}
