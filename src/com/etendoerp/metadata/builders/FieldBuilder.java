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

import java.util.List;
import java.util.stream.Collectors;

import java.util.Optional;

import org.codehaus.jettison.json.JSONArray;
import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.openbravo.base.exception.OBException;
import org.openbravo.client.application.ApplicationConstants;
import org.openbravo.base.model.Entity;
import org.openbravo.base.model.ModelProvider;
import org.openbravo.base.model.Property;
import org.openbravo.base.model.domaintype.DomainType;
import org.openbravo.base.model.domaintype.ForeignKeyDomainType;
import org.openbravo.base.model.domaintype.PrimitiveDomainType;
import org.openbravo.client.application.DynamicExpressionParser;
import org.openbravo.client.kernel.RequestContext;
import org.openbravo.dal.core.DalUtil;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;
import org.openbravo.data.FieldProvider;
import org.openbravo.data.Sqlc;
import org.openbravo.database.ConnectionProvider;
import org.openbravo.erpCommon.utility.ComboTableData;
import org.openbravo.erpCommon.utility.Utility;
import org.openbravo.model.ad.access.FieldAccess;
import org.openbravo.model.ad.datamodel.Column;
import org.openbravo.model.ad.domain.Reference;
import org.openbravo.model.ad.domain.ReferencedTree;
import org.openbravo.model.ad.system.Language;
import org.openbravo.model.ad.ui.Field;
import org.openbravo.model.ad.ui.Process;
import org.openbravo.model.ad.ui.ProcessParameter;
import org.openbravo.model.ad.ui.Tab;
import org.openbravo.service.datasource.DataSource;
import org.openbravo.service.datasource.DatasourceField;
import org.openbravo.service.db.DalConnectionProvider;
import org.openbravo.service.json.DataResolvingMode;
import org.openbravo.service.json.JsonConstants;
import org.openbravo.userinterface.selector.Selector;
import org.openbravo.userinterface.selector.SelectorField;

import com.etendoerp.metadata.data.ReferenceSelectors;
import com.etendoerp.metadata.utils.Constants;
import com.etendoerp.metadata.utils.SelectorPropertiesUtil;

/**
 * Abstract base class for building field metadata in JSON format.
 * Provides common functionality for all field types and defines the contract
 * for field-specific implementations through template methods.
 *
 * @author Futit Services S.L.
 */
public abstract class FieldBuilder extends Builder {
    protected final Field field;
    protected final FieldAccess fieldAccess;
    protected final JSONObject json;
    protected final Language lang;

    /**
     * Constructs a FieldBuilder with the specified field and access permissions.
     * Initializes the JSON object with basic field data and sets up the language
     * context.
     *
     * @param field       The UI field entity containing field definition and
     *                    properties
     * @param fieldAccess The field access permissions (can be null for default
     *                    permissions)
     */
    protected FieldBuilder(Field field, FieldAccess fieldAccess) {
        this.field = field;
        this.fieldAccess = fieldAccess;
        this.json = converter.toJsonObject(field, DataResolvingMode.FULL_TRANSLATABLE);
        this.lang = OBContext.getOBContext().getLanguage();
    }

    /**
     * Determines if a field represents a process (button or action field).
     * Checks both legacy process actions and new process definitions.
     *
     * @param field The field to check for process functionality
     * @return true if the field has an associated process action or definition,
     *         false otherwise
     */
    public static boolean isProcessField(Field field) {
        Process processAction = field.getColumn().getProcess();
        org.openbravo.client.application.Process processDefinition = field.getColumn().getOBUIAPPProcess();

        return (processAction != null || processDefinition != null);
    }

    /**
     * Creates selector information JSON for a given field and reference.
     * Determines the appropriate selector type (custom selector, tree selector, or
     * combo table)
     * and delegates to the specific selector info creation method.
     *
     * @param fieldId The unique identifier of the field
     * @param ref     The reference definition that may contain selector
     *                configurations
     * @return JSONObject containing complete selector configuration for the field
     * @throws JSONException if there's an error creating the JSON structure
     */
    public static JSONObject getSelectorInfo(String fieldId, Reference ref) throws JSONException {
        ReferenceSelectors result = getReferenceSelectors(ref);

        JSONObject selectorInfo;
        if (result.selector != null) {
            selectorInfo = addSelectorInfo(fieldId, result.selector);
        } else if (result.treeSelector != null) {
            selectorInfo = addTreeSelectorInfo(fieldId, result.treeSelector);
        } else {
            selectorInfo = addComboTableSelectorInfo(fieldId);
        }

        addLegacySearchUrl(selectorInfo, ref);

        return selectorInfo;
    }

    /**
     * Adds the Classic info-window URL of a Search reference to the selector JSON, when one
     * exists. The new UI uses it to open the legacy selector popup inside an iframe instead
     * of the native React modal. References without a Search info-window mapping (e.g. plain
     * TableDir combos) are left untouched.
     *
     * @param selectorInfo the selector JSON being built
     * @param ref          the field/parameter reference (may be {@code null})
     * @throws JSONException if the value cannot be written into the JSON object
     */
    private static void addLegacySearchUrl(JSONObject selectorInfo, Reference ref) throws JSONException {
        Optional<String> legacySearchUrl = LegacyProcessResolver.resolveSearchPopupUrl(ref);
        if (legacySearchUrl.isPresent()) {
            selectorInfo.put(Constants.LEGACY_SEARCH_URL, legacySearchUrl.get());
        }
    }

    /**
     * Extracts selector and tree selector instances from a reference definition.
     * Analyzes the reference to find configured selectors and tree selectors.
     *
     * @param ref The reference definition to analyze (can be null)
     * @return ReferenceSelectors object containing found selector and tree selector
     *         instances
     */
    public static ReferenceSelectors getReferenceSelectors(Reference ref) {
        Selector selector = null;
        ReferencedTree treeSelector = null;

        if (ref != null) {
            if (!ref.getOBUISELSelectorList().isEmpty()) {
                selector = ref.getOBUISELSelectorList().get(0);
            }
            if (!ref.getADReferencedTreeList().isEmpty()) {
                treeSelector = ref.getADReferencedTreeList().get(0);
            }
        }

        return new ReferenceSelectors(selector, treeSelector);
    }

    /**
     * Creates selector information for a basic combo table selector.
     * Used when no custom selector or tree selector is configured.
     * Sets up default table-based selection with standard parameters.
     *
     * @param fieldId The unique identifier of the field
     * @return JSONObject with combo table selector configuration
     * @throws JSONException if there's an error creating the JSON structure
     */
    private static JSONObject addComboTableSelectorInfo(String fieldId) throws JSONException {
        JSONObject selectorInfo = new JSONObject();

        ProcessParameter field = OBDal.getInstance().get(ProcessParameter.class, fieldId);
        JSONArray comboData = null;

        if (field != null && (field.getProcess() != null || field.getReference() != null)) {
            comboData = new JSONArray();
            try {
                ConnectionProvider connProvider = DalConnectionProvider.getReadOnlyConnectionProvider();
                var vars = RequestContext.get().getVariablesSecureApp();
                var comboTableData = new ComboTableData(vars, connProvider,
                        field.getReference().getId(), field.getDBColumnName(),
                        field.getReferenceSearchKey() != null ? field.getReferenceSearchKey().getId() : "",
                        field.getValidation() != null ? field.getValidation().getId() : null,
                        Utility.getContext(connProvider, vars, "#AccessibleOrgTree", ""),
                        Utility.getContext(connProvider, vars, "#User_Client", ""), 0);
                Utility.fillSQLParameters(connProvider, vars, null, comboTableData,
                        field.getProcess().getId(),
                        Utility.getContext(connProvider, vars, "#AD_Org_ID", field.getProcess().getId()));
                var select = comboTableData.select(false);
                for (FieldProvider fieldProvider : select) {
                    String id = fieldProvider.getField("ID");
                    String name = fieldProvider.getField("NAME");
                    JSONObject entry = new JSONObject();
                    entry.put("id", id);
                    entry.put("name", name);
                    comboData.put(entry);
                }
            } catch (Exception e) {
                logger.error("Error filling combo data for field {}", fieldId, e);
                throw new OBException(e);
            }
        }

        selectorInfo.put(Constants.SELECTOR_DEFINITION_PROPERTY, (Object) null);
        selectorInfo.put(JsonConstants.SORTBY_PARAMETER, JsonConstants.IDENTIFIER);
        selectorInfo.put(JsonConstants.TEXTMATCH_PARAMETER, JsonConstants.TEXTMATCH_SUBSTRING);
        selectorInfo.put(Constants.DATASOURCE_PROPERTY, Constants.TABLE_DATASOURCE);
        selectorInfo.put(JsonConstants.NOCOUNT_PARAMETER, true);
        selectorInfo.put(Constants.FIELD_ID_PROPERTY, fieldId);
        selectorInfo.put(Constants.DISPLAY_FIELD_PROPERTY, JsonConstants.IDENTIFIER);
        selectorInfo.put(Constants.VALUE_FIELD_PROPERTY, JsonConstants.ID);
        selectorInfo.put(JsonConstants.SELECTEDPROPERTIES_PARAMETER, JsonConstants.ID);
        selectorInfo.put(JsonConstants.ADDITIONAL_PROPERTIES_PARAMETER, JsonConstants.ID + ",");
        if (comboData != null) {
            selectorInfo.put(Constants.RESPONSE_VALUES, comboData);
        }

        return selectorInfo;
    }

    /**
     * Adds list information for a reference's AD List entries.
     * 
     * @param ref The reference containing the AD List entries
     * @return JSONArray containing list entries with value and label
     * @throws JSONException if an error occurs while creating or populating the
     *                       * {@link JSONObject} or {@link JSONArray}
     */
    static JSONArray addADListList(Reference ref) throws JSONException {
        JSONArray selectorInfo = new JSONArray();
        for (org.openbravo.model.ad.domain.List list : ref.getADListList()) {
            JSONObject listElement = new JSONObject();
            listElement.put("id", list.getId());
            listElement.put("value", list.getSearchKey());
            listElement.put("label", list.get(org.openbravo.model.ad.domain.List.PROPERTY_NAME,
                    OBContext.getOBContext().getLanguage(), list.getId()));
            selectorInfo.put(listElement);
        }
        return selectorInfo;
    }

    /**
     * Creates selector information for a tree-based selector.
     * Configures tree datasource with display and value fields from the tree
     * definition.
     *
     * @param fieldId      The unique identifier of the field
     * @param treeSelector The tree selector configuration
     * @return JSONObject with tree selector configuration
     * @throws JSONException if there's an error creating the JSON structure
     */
    private static JSONObject addTreeSelectorInfo(String fieldId, ReferencedTree treeSelector) throws JSONException {
        JSONObject selectorInfo = new JSONObject();

        selectorInfo.put(Constants.DATASOURCE_PROPERTY, Constants.TREE_DATASOURCE);
        selectorInfo.put(Constants.SELECTOR_DEFINITION_PROPERTY, treeSelector.getId());
        selectorInfo.put("treeReferenceId", treeSelector.getId());
        if (treeSelector.getDisplayfield() != null) {
            selectorInfo.put(JsonConstants.SORTBY_PARAMETER, treeSelector.getDisplayfield().getProperty());
            selectorInfo.put(Constants.DISPLAY_FIELD_PROPERTY, treeSelector.getDisplayfield().getProperty());
        }
        selectorInfo.put(JsonConstants.TEXTMATCH_PARAMETER, JsonConstants.TEXTMATCH_SUBSTRING);
        selectorInfo.put(JsonConstants.NOCOUNT_PARAMETER, true);
        selectorInfo.put(Constants.FIELD_ID_PROPERTY, fieldId);
        selectorInfo.put(Constants.VALUE_FIELD_PROPERTY, treeSelector.getValuefield().getProperty());
        selectorInfo.put(JsonConstants.SELECTEDPROPERTIES_PARAMETER, JsonConstants.ID);
        selectorInfo.put(JsonConstants.ADDITIONAL_PROPERTIES_PARAMETER, JsonConstants.ID + ",");

        return selectorInfo;
    }

    /**
     * Creates comprehensive selector information for a custom selector.
     * Handles datasource determination, field properties, and search configuration.
     *
     * @param fieldId  The unique identifier of the field
     * @param selector The custom selector configuration
     * @return JSONObject with complete custom selector configuration
     * @throws JSONException if there's an error creating the JSON structure
     */
    protected static JSONObject addSelectorInfo(String fieldId, Selector selector) throws JSONException {
        String dataSourceId;
        JSONObject selectorInfo = new JSONObject();

        if (selector.getObserdsDatasource() != null) {
            dataSourceId = selector.getObserdsDatasource().getId();
        } else if (selector.isCustomQuery()) {
            dataSourceId = Constants.CUSTOM_QUERY_DS;
        } else {
            dataSourceId = selector.getTable().getName();
        }

        selectorInfo.put(Constants.DATASOURCE_PROPERTY, dataSourceId);
        selectorInfo.put(Constants.SELECTOR_DEFINITION_PROPERTY, selector.getId());
        selectorInfo.put("filterClass", "org.openbravo.userinterface.selector.SelectorDataSourceFilter");

        if (selector.getDisplayfield() != null) {
            selectorInfo.put(JsonConstants.SORTBY_PARAMETER,
                    selector.getDisplayfield().getDisplayColumnAlias() != null
                            ? selector.getDisplayfield().getDisplayColumnAlias()
                            : selector.getDisplayfield().getProperty());
        } else {
            selectorInfo.put(JsonConstants.SORTBY_PARAMETER, JsonConstants.IDENTIFIER);
        }
        selectorInfo.put(JsonConstants.NOCOUNT_PARAMETER, true);
        selectorInfo.put(Constants.FIELD_ID_PROPERTY, fieldId);
        // For now we only support suggestion style search (only drop down)
        selectorInfo.put(JsonConstants.TEXTMATCH_PARAMETER, selector.getSuggestiontextmatchstyle());

        SelectorPropertiesUtil.setSelectorProperties(selector.getOBUISELSelectorFieldList(), selector.getDisplayfield(),
                selector.getValuefield(), selectorInfo);

        selectorInfo.put("extraSearchFields", getExtraSearchFields(selector));
        selectorInfo.put(Constants.DISPLAY_FIELD_PROPERTY, getDisplayField(selector));
        selectorInfo.put(Constants.VALUE_FIELD_PROPERTY, getValueField(selector));

        if (selector.getProcessDefintion() != null) {
            selectorInfo.put("hasProcessDefinitionRelated", true);
            selectorInfo.put("processDefinitionId", selector.getProcessDefintion().getId());
        }

        JSONArray gridColumns = new JSONArray();
        for (SelectorField selectorField : selector.getOBUISELSelectorFieldList()) {
            if (selectorField.isActive() && selectorField.isShowingrid()) {
                gridColumns.put(SelectorPropertiesUtil.buildGridColumn(selectorField));
            }
        }
        selectorInfo.put("gridColumns", gridColumns);
        selectorInfo.put("pickListColumns", SelectorPropertiesUtil.buildPickListColumns(selector));

        if (gridColumns.length() > 0) {
            selectorInfo.put("hasTableRelated", true);
        }

        return selectorInfo;
    }

    /**
     * Adds out-field mappings to the selector JSON for a custom OBUISEL selector.
     * Iterates selector fields marked as out-fields and resolves target mappings
     * from the tab's field list.
     *
     * Two types of out-field entries are produced:
     * <ul>
     *   <li>{@code "field"} — the selector field is referenced by an AD_Field in the tab
     *       via {@code obuiselOutfield}. The frontend uses this to set a form field value directly.</li>
     *   <li>{@code "calloutInput"} — the selector field has a suffix but no AD_Field references it.
     *       The frontend uses this to populate the callout payload.</li>
     * </ul>
     *
     * If no out-field entries are produced, the {@code "outFields"} key is omitted from the JSON.
     *
     * @param selectorJson The selector JSON object to augment with out-fields
     * @param selector     The OBUISEL selector entity
     * @param tab          The tab containing the field that uses this selector
     * @throws JSONException if there's an error updating the JSON structure
     */
    public void addOutFields(JSONObject selectorJson, Selector selector, Tab tab)
            throws JSONException {
        List<SelectorField> outFields = selector.getOBUISELSelectorFieldList().stream()
                .filter(sf -> Boolean.TRUE.equals(sf.isOutfield()) && Boolean.TRUE.equals(sf.isActive()))
                .collect(Collectors.toList());

        if (outFields.isEmpty()) {
            return;
        }

        List<Field> tabFields = tab.getADFieldList();
        JSONArray outFieldsArray = new JSONArray();

        for (SelectorField sf : outFields) {
            String selectorFieldProperty = getPropertyOrDataSourceField(sf);
            List<Field> matchedFields = tabFields.stream()
                    .filter(f -> sf.equals(f.getObuiselOutfield()))
                    .collect(Collectors.toList());

            if (!matchedFields.isEmpty()) {
                for (Field matchedField : matchedFields) {
                    outFieldsArray.put(buildOutFieldEntry(
                            "field", selectorFieldProperty, matchedField, sf.getSuffix()));
                }
            } else if (sf.getSuffix() != null && !sf.getSuffix().isEmpty()) {
                outFieldsArray.put(buildCalloutInputEntry(selectorFieldProperty, sf.getSuffix()));
            }
        }

        if (outFieldsArray.length() > 0) {
            selectorJson.put("outFields", outFieldsArray);
        }
    }

    private JSONObject buildOutFieldEntry(String type, String selectorFieldProperty,
            Field targetField, String suffix) throws JSONException {
        JSONObject entry = new JSONObject();
        entry.put("type", type);
        entry.put("selectorFieldProperty", selectorFieldProperty);
        entry.put("targetColumnName", targetField.getColumn().getDBColumnName());
        entry.put("targetHqlName", getHqlName(targetField));
        entry.put("suffix", suffix);
        return entry;
    }

    private static JSONObject buildCalloutInputEntry(String selectorFieldProperty, String suffix)
            throws JSONException {
        JSONObject entry = new JSONObject();
        entry.put("type", "calloutInput");
        entry.put("selectorFieldProperty", selectorFieldProperty);
        entry.put("targetColumnName", (Object) null);
        entry.put("targetHqlName", (Object) null);
        entry.put("suffix", suffix);
        return entry;
    }

    /**
     * Generates list information for reference list fields (dropdown options).
     * Converts reference list entries into JSON format with localized labels.
     *
     * @param refList  The reference containing list definitions
     * @param language The language for label localization
     * @return JSONArray containing list options with id, value, and localized label
     * @throws JSONException if there's an error creating the JSON structure
     */
    public static JSONArray getListInfo(Reference refList, Language language) throws JSONException {
        JSONArray result = new JSONArray();

        for (org.openbravo.model.ad.domain.List list : refList.getADListList()) {
            JSONObject listJson = new JSONObject();

            listJson.put("id", list.getId());
            listJson.put("value", list.getSearchKey());
            listJson.put("label", list.get(org.openbravo.model.ad.domain.List.PROPERTY_NAME, language, list.getId()));
            listJson.put("color",
                    list.get(org.openbravo.model.ad.domain.List.PROPERTY_ETMETACOLOR, language, list.getId()));
            listJson.put("active", list.isActive());

            result.put(listJson);
        }

        return result;
    }

    /**
     * Determines which fields should be available for text searching in selector
     * suggestions.
     * Filters out boolean fields and configures foreign key fields appropriately.
     *
     * @param selector The selector configuration to analyze
     * @return Comma-separated string of field names available for text search
     */
    public static String getExtraSearchFields(Selector selector) {
        final String displayField = getDisplayField(selector);
        final StringBuilder sb = new StringBuilder();
        for (SelectorField selectorField : selector.getOBUISELSelectorFieldList().stream().filter(
                SelectorField::isActive).collect(Collectors.toList())) {
            String fieldName = getPropertyOrDataSourceField(selectorField);
            if (fieldName.equals(displayField)) {
                continue;
            }
            // prevent booleans as search fields, they don't work
            if (selectorField.isSearchinsuggestionbox() && !isBoolean(selectorField)) {

                // handle the case that the field is a foreign key
                // in that case always show the identifier
                final DomainType domainType = getDomainType(selectorField);
                if (domainType instanceof ForeignKeyDomainType) {
                    fieldName = fieldName + DalUtil.FIELDSEPARATOR + JsonConstants.IDENTIFIER;
                }

                if (sb.length() != 0) {
                    sb.append(",");
                }
                sb.append(fieldName);
            }
        }
        return sb.toString();
    }

    /**
     * Determines the display field for a selector.
     * Uses configured display field or falls back to intelligent defaults based on
     * datasource type.
     *
     * @param selector The selector configuration
     * @return The property name to use for display purposes
     */
    public static String getDisplayField(Selector selector) {
        if (selector.getDisplayfield() != null) {
            return getPropertyOrDataSourceField(selector.getDisplayfield());
        }

        // try to be intelligent when there is a datasource
        if (selector.getObserdsDatasource() != null) {
            final DataSource dataSource = selector.getObserdsDatasource();
            // a complete manual datasource which does not have a table
            // and which has a field defined
            if (dataSource.getTable() == null && !dataSource.getOBSERDSDatasourceFieldList().isEmpty()) {
                final DatasourceField dsField = dataSource.getOBSERDSDatasourceFieldList().get(0);
                return dsField.getName().replace(DalUtil.DOT, DalUtil.FIELDSEPARATOR);
            }
        }

        // in all other cases use an identifier
        return JsonConstants.IDENTIFIER;
    }

    /**
     * Determines the value field for a selector.
     * Uses configured value field or falls back to defaults, handling foreign key
     * fields appropriately.
     *
     * @param selector The selector configuration
     * @return The property name to use for value storage
     */
    public static String getValueField(Selector selector) {
        if (selector.getValuefield() != null) {
            final String valueField = getPropertyOrDataSourceField(selector.getValuefield());
            if (!selector.isCustomQuery()) {
                final DomainType domainType = getDomainType(selector.getValuefield());
                if (domainType instanceof ForeignKeyDomainType) {
                    return valueField + DalUtil.FIELDSEPARATOR + JsonConstants.ID;
                }
            }
            return valueField;
        }

        if (selector.getObserdsDatasource() != null) {
            final DataSource dataSource = selector.getObserdsDatasource();
            // a complete manual datasource which does not have a table
            // and which has a field defined
            if (dataSource.getTable() == null && !dataSource.getOBSERDSDatasourceFieldList().isEmpty()) {
                final DatasourceField dsField = dataSource.getOBSERDSDatasourceFieldList().get(0);
                return dsField.getName();
            }
        }

        return JsonConstants.ID;
    }

    /**
     * Checks if a selector field represents a boolean type.
     * Boolean fields are excluded from search functionality as they don't work well
     * with text search.
     *
     * @param selectorField The selector field to check
     * @return true if the field is of boolean type, false otherwise
     */
    private static boolean isBoolean(SelectorField selectorField) {
        final DomainType domainType = getDomainType(selectorField);
        if (domainType instanceof PrimitiveDomainType) {
            PrimitiveDomainType primitiveDomainType = (PrimitiveDomainType) domainType;
            return boolean.class == primitiveDomainType.getPrimitiveType()
                    || Boolean.class == primitiveDomainType.getPrimitiveType();
        }
        return false;
    }

    /**
     * Retrieves the domain type for a selector field.
     * Handles different selector field configurations (table-based, custom query,
     * datasource-based).
     *
     * @param selectorField The selector field to analyze
     * @return The domain type of the field, or null if cannot be determined
     */
    private static DomainType getDomainType(SelectorField selectorField) {
        try {
            if (selectorField.getObuiselSelector().getTable() != null && selectorField.getProperty() != null) {
                final String entityName = selectorField.getObuiselSelector().getTable().getName();
                final Entity entity = ModelProvider.getInstance().getEntity(entityName);
                if (entity == null) {
                    logger.warn("Entity not found for table: {}", entityName);
                    return null;
                }
                final Property property = DalUtil.getPropertyFromPath(entity, selectorField.getProperty());
                if (property == null) {
                    logger.warn("Property {} not found in entity {}", selectorField.getProperty(), entityName);
                    return null;
                }
                return property.getDomainType();
            } else if (selectorField.getObuiselSelector().getTable() != null
                    && selectorField.getObuiselSelector().isCustomQuery() && selectorField.getReference() != null) {
                return getDomainType(selectorField.getReference().getId());
            } else if (selectorField.getObserdsDatasourceField() != null
                    && selectorField.getObserdsDatasourceField().getReference() != null) {
                return getDomainType(selectorField.getObserdsDatasourceField().getReference().getId());
            }
        } catch (Exception e) {
            logger.warn("Error getting domain type for selector field {}: {}",
                    selectorField.getId(), e.getMessage(), e);
        }
        return null;
    }

    /**
     * Gets the domain type for a reference by its ID.
     *
     * @param referenceId The unique identifier of the reference
     * @return The domain type associated with the reference
     * @throws IllegalStateException if no reference is found for the given ID
     */
    public static DomainType getDomainType(String referenceId) {
        try {
            final org.openbravo.base.model.Reference reference = ModelProvider.getInstance().getReference(referenceId);
            if (reference == null) {
                logger.warn("No reference found for referenceId: {}", referenceId);
                return null;
            }
            return reference.getDomainType();
        } catch (Exception e) {
            logger.warn("Error getting domain type for referenceId {}: {}", referenceId, e.getMessage(), e);
            return null;
        }
    }

    /**
     * Extracts the property name or datasource field name from a selector field.
     * Handles different types of selector field configurations and normalizes path
     * separators.
     *
     * @param selectorField The selector field to extract the name from
     * @return The property or field name with normalized path separators
     * @throws IllegalStateException if the selector field has no valid property or
     *                               datasource field
     */
    public static String getPropertyOrDataSourceField(SelectorField selectorField) {
        final String result;
        if (selectorField.getProperty() != null) {
            result = selectorField.getProperty();
        } else if (selectorField.getDisplayColumnAlias() != null) {
            result = selectorField.getDisplayColumnAlias();
        } else if (selectorField.getObserdsDatasourceField() != null) {
            result = selectorField.getObserdsDatasourceField().getName();
        } else {
            throw new IllegalStateException(
                    "Selector field " + selectorField + " has a null datasource and a null property");
        }
        return result.replace(DalUtil.DOT, DalUtil.FIELDSEPARATOR);
    }

    /**
     * Generates the input name for a database column.
     * Used for form input field naming in the UI.
     *
     * @param column The database column
     * @return The standardized input name for the column
     */
    protected static String getInputName(Column column) {
        return "inp" + Sqlc.TransformaNombreColumna(column.getDBColumnName());
    }

    /**
     * Generates the HQL (Hibernate Query Language) property name for a field.
     * A property field whose path crosses a related record is named after its path
     * (see {@link #getPropertyFieldName(String)}).
     * Otherwise, attempts to determine the correct HQL name from database table and column
     * information.
     * If matched, returns the HQL property name via DataSourceUtils.
     * If column lookup fails, matches the field name normalized to camelCase (e.g.
     * "General Ledger" -> "generalLedger")
     * to align with HQL alias conventions.
     *
     * @param field The field to generate HQL name for
     * @return The HQL property name, or camelCased field name as fallback
     */
    protected String getHqlName(Field field) {
        String propertyFieldName = getPropertyFieldName(field.getProperty());
        if (propertyFieldName != null) {
            return propertyFieldName;
        }
        try {
            Column fieldColumn = field.getColumn();
            if (ApplicationConstants.TABLEBASEDTABLE.equals(fieldColumn.getTable().getDataOriginType())) {
                String dbTableName = fieldColumn.getTable().getDBTableName();
                String dbColumnName = fieldColumn.getDBColumnName();
                String[] names = resolveHQLColumnName(true, dbTableName, dbColumnName);

                if (names.length > 0) {
                    return names[0];
                }
            }
        } catch (Exception e) {
            logger.warn(e.getMessage(), e);
        }

        String name = field.getName().replaceAll("\\s+", "");
        return Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }

    /**
     * Resolves the HQL column name from the DAL model metadata.
     * Extracted as a protected instance method so tests can override it via spy
     * without depending on external helper classes.
     *
     * @param exceptionOnFail whether to throw an OBException when the entity/property is not found
     * @param dbTableName     the database table name
     * @param dbColumnName    the database column name
     * @return array with [hqlPropertyName, typeName]
     */
    protected String[] resolveHQLColumnName(boolean exceptionOnFail, String dbTableName, String dbColumnName) {
        Entity entity = ModelProvider.getInstance().getEntityByTableName(dbTableName);
        if (exceptionOnFail && entity == null) {
            logger.error("Entity of {} not found.", dbTableName);
            throw new OBException();
        }

        Property property = entity != null ? entity.getPropertyByColumnName(dbColumnName, false) : null;
        if (exceptionOnFail && property == null) {
            throw new OBException();
        }

        String hqlPropertyName = property != null ? property.getName() : "null";
        String typeName = "String";
        if (property != null && property.isPrimitive()) {
            typeName = property.getPrimitiveType().getSimpleName();
        }

        return new String[] { hqlPropertyName, typeName };
    }

    /**
     * Returns the name of a property field whose property path crosses a related record
     * (e.g. {@code finPayment.paymentDate} becomes {@code finPayment$paymentDate}).
     * Classic names these fields the same way (OBViewFieldHandler.getName), and it is the key under
     * which the datasource returns the value requested through {@code _extraProperties}.
     *
     * @param property the AD_Field property path, may be {@code null}
     * @return the property field name, or {@code null} when the property does not contain a dot
     */
    public static String getPropertyFieldName(String property) {
        if (property == null || !property.contains(DalUtil.DOT)) {
            return null;
        }
        return property.replace(DalUtil.DOT, DalUtil.FIELDSEPARATOR);
    }

    /**
     * Builds the complete JSON representation of the field.
     * Template method that calls specific property addition methods in sequence.
     * Subclasses can override to add additional properties after calling
     * super.toJSON().
     *
     * @return JSONObject containing the complete field metadata
     * @throws JSONException if there's an error building the JSON structure
     */
    @Override
    public JSONObject toJSON() throws JSONException {
        try {
            addAccessProperties(fieldAccess);
            addHqlName(field);
            addDisplayLogic(field);
            addGridDisplayLogic(field);
            addIsAuditField(field);
            addFieldGroupCollapsed(field);
        } catch (Exception e) {
            logger.warn("Error building basic JSON for field {}: {}", field.getId(), e.getMessage(), e);
        }

        return json;
    }

    /**
     * Checks if the field corresponds to a standard audit field based on its DB
     * column name.
     *
     * @param field The field to check
     * @return true if the field is an audit field (Created, CreatedBy, Updated,
     *         UpdatedBy), false otherwise
     */
    protected boolean isAuditField(Field field) {
        if (field.getColumn() == null) {
            return false;
        }
        String dbColumnName = field.getColumn().getDBColumnName();
        return Constants.DB_CREATED.equalsIgnoreCase(dbColumnName) ||
                Constants.DB_CREATED_BY.equalsIgnoreCase(dbColumnName) ||
                Constants.DB_UPDATED.equalsIgnoreCase(dbColumnName) ||
                Constants.DB_UPDATED_BY.equalsIgnoreCase(dbColumnName);
    }

    /**
     * Adds the isAuditField property to the field JSON.
     * This property helps the frontend identify audit fields regardless of their ID
     * or configuration.
     *
     * @param field The field being processed
     * @throws JSONException if an error occurs while adding the property
     */
    protected void addIsAuditField(Field field) throws JSONException {
        if (isAuditField(field)) {
            json.put("isAuditField", true);
        }
    }

    /**
     * Adds the fieldGroupCollapsed and fieldGroupName properties to the field JSON
     * when the field belongs to a FieldGroup. fieldGroupCollapsed reflects the
     * FieldGroup's isCollapsed configuration so the frontend can initialize the
     * section's expanded/collapsed state correctly. fieldGroupName is the translated
     * name of the FieldGroup in the user's current language, falling back to the base
     * name when no translation exists.
     *
     * @param field The field being processed
     * @throws JSONException if an error occurs while adding the property
     */
    protected void addFieldGroupCollapsed(Field field) throws JSONException {
        org.openbravo.model.ad.ui.FieldGroup fg = field.getFieldGroup();
        if (fg != null) {
            json.put("fieldGroupCollapsed", Boolean.TRUE.equals(fg.isCollapsed()));
            json.put("fieldGroupName", getTranslatedFieldGroupName(fg));
        }
    }

    private String getTranslatedFieldGroupName(org.openbravo.model.ad.ui.FieldGroup fg) {
        String langId = lang.getId();
        for (org.openbravo.model.ad.ui.FieldGroupTrl trl : fg.getADFieldGroupTrlList()) {
            if (langId.equals(trl.getLanguage().getId())) {
                return trl.getName();
            }
        }
        return fg.getName();
    }

    /**
     * Adds access control properties to the field JSON.
     * Determines field editability, read-only status, and update permissions based
     * on
     * field access configuration and column properties.
     *
     * @param access The field access permissions (can be null for defaults)
     * @throws JSONException if there's an error updating the JSON structure
     */
    protected void addAccessProperties(FieldAccess access) throws JSONException {
        boolean checkOnSave = access != null ? access.isCheckonsave() : Constants.DEFAULT_CHECKON_SAVE;
        boolean editableField = access != null ? access.isEditableField() : Constants.DEFAULT_EDITABLE_FIELD;
        boolean fieldIsReadOnly = field.isReadOnly();
        boolean isColUpdatable = getColumnUpdatable();
        boolean readOnly = fieldIsReadOnly || (access != null && !access.isEditableField());

        json.put("checkOnSave", checkOnSave);
        json.put("isEditable", editableField);
        json.put("isReadOnly", readOnly);
        json.put("isUpdatable", isColUpdatable);
    }

    /**
     * Determines if the associated column is updatable.
     * Template method that allows subclasses to provide column-specific logic.
     * Base implementation returns true for fields without columns.
     *
     * @return true if the column is updatable, false otherwise
     */
    protected boolean getColumnUpdatable() {
        return true; // Default implementation for fields without columns
    }

    /**
     * Adds the HQL name property to the field JSON.
     * The HQL name is used for database queries and data binding.
     *
     * @param field The field to extract HQL name from
     * @throws JSONException if there's an error updating the JSON structure
     */
    protected void addHqlName(Field field) throws JSONException {
        String hqlName = getHqlName(field);
        json.put("hqlName", hqlName);
    }

    /**
     * Adds display logic expression to the field JSON if configured.
     * Display logic controls field visibility based on dynamic conditions.
     * Converts Etendo display logic syntax to JavaScript expressions.
     *
     * @param field The field that may have display logic configured
     * @throws JSONException if there's an error updating the JSON structure
     */
    private void addDisplayLogic(Field field) throws JSONException {
        String displayLogic = field.getDisplayLogic();

        if (displayLogic != null && !displayLogic.isBlank()) {
            DynamicExpressionParser parser = new DynamicExpressionParser(displayLogic, field.getTab(), field);
            json.put("displayLogicExpression", parser.getJSExpression());
        }
    }

    /**
     * Adds the grid display logic expression to the field JSON if configured.
     * Mirrors {@link #addDisplayLogic} but operates on the field's
     * {@code displaylogicgrid} column, which classic UI feeds through the same
     * {@link DynamicExpressionParser} so placeholders like
     * {@code @ACCT_DIMENSION_DISPLAY@} are rewritten per field. Without this the
     * client receives the raw placeholder and cannot evaluate it.
     *
     * @param field The field that may have a grid display logic configured
     * @throws JSONException if there's an error updating the JSON structure
     */
    private void addGridDisplayLogic(Field field) throws JSONException {
        String gridDisplayLogic = field.getDisplaylogicgrid();

        if (gridDisplayLogic != null && !gridDisplayLogic.isBlank()) {
            DynamicExpressionParser parser = new DynamicExpressionParser(gridDisplayLogic, field.getTab(), field);
            json.put("gridDisplayLogicExpression", parser.getJSExpression());
        }
    }
}
