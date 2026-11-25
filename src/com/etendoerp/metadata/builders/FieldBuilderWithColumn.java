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

import com.etendoerp.metadata.cache.ADCacheProvider;
import com.etendoerp.metadata.data.ProcessAccessChecker;
import com.etendoerp.metadata.data.ReferenceSelectors;
import com.etendoerp.metadata.utils.Constants;
import com.etendoerp.metadata.utils.LegacyUtils;
import com.etendoerp.metadata.utils.Utils;
import org.apache.commons.lang3.StringUtils;
import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.openbravo.dal.service.Restrictions;
import org.openbravo.base.model.Entity;
import org.openbravo.base.model.ModelProvider;
import org.openbravo.base.model.Property;
import org.openbravo.client.application.ApplicationConstants;
import org.openbravo.client.application.DynamicExpressionParser;
import org.openbravo.client.kernel.KernelUtils;
import org.openbravo.dal.service.OBDal;
import org.openbravo.data.Sqlc;
import org.openbravo.model.ad.access.FieldAccess;
import org.openbravo.model.ad.datamodel.Column;
import org.openbravo.model.ad.ui.Field;
import org.openbravo.model.ad.ui.Process;
import org.openbravo.model.ad.ui.Tab;
import org.openbravo.model.ad.ui.Window;
import org.openbravo.service.json.DataResolvingMode;

import static com.etendoerp.metadata.utils.Utils.getAnyReferencedTab;
import static com.etendoerp.metadata.utils.Utils.getReferencedTab;
import org.openbravo.base.model.domaintype.DomainType;
import org.openbravo.dal.core.OBContext;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.openbravo.model.ad.access.WindowAccess;
import org.openbravo.model.ad.access.Role;
import org.openbravo.dal.service.OBCriteria;

/**
 * Concrete implementation of FieldBuilder for fields with database columns.
 * Extends the base functionality to handle column-specific properties such as
 * column metadata, referenced entities, process definitions, selectors, and
 * read-only logic.
 *
 * @author Futit Services S.L.
 */
public class FieldBuilderWithColumn extends FieldBuilder {
    private static final Map<String, Boolean> windowAccessCache = new ConcurrentHashMap<>();

    /**
     * Clears the cache used to store window accessibility results for roles.
     * This forces a database check on subsequent evaluations of referenced window accessibility.
     */
    public static void clearWindowAccessCache() {
        windowAccessCache.clear();
    }

    private static final String COLUMN_NAME = "columnName";
    private static final String COLUMN = "column";
    private static final String IS_MANDATORY = "isMandatory";
    private static final String INPUT_NAME = "inputName";
    private static final String IS_PARENT_RECORD_PROPERTY = "isParentRecordProperty";
    private static final String REFERENCED_ENTITY = "referencedEntity";
    private static final String REFERENCED_WINDOW_ID = "referencedWindowId";
    private static final String REFERENCED_TAB_ID = "referencedTabId";
    private static final String SELECTOR = "selector";
    private static final String REF_LIST = "refList";
    private static final String BUTTON_REF_LIST = "buttonRefList";
    private static final String PROCESS_DEFINITION = "processDefinition";
    private static final String PROCESS_ACTION = "processAction";
    private static final String READ_ONLY_LOGIC_EXPRESSION = "readOnlyLogicExpression";
    private static final String IS_REFERENCED_WINDOW_ACCESSIBLE = "isReferencedWindowAccessible";
    private static final String NULL_STRING = "null";

    private final Map<String, Tab> tabCache;
    private final Set<String> accessibleWindowIds;

    /**
     * Constructs a FieldBuilderWithColumn without a request-scoped cache (backward-compatible).
     */
    public FieldBuilderWithColumn(Field field, FieldAccess fieldAccess) {
        this(field, fieldAccess, null, null);
    }

    /**
     * Constructs a FieldBuilderWithColumn with a shared request-scoped Tab cache and
     * a pre-loaded set of accessible window IDs, reducing repeated DB lookups across
     * fields in the same tab build.
     *
     * @param field               The UI field entity with an associated database column
     * @param fieldAccess         The field access permissions (can be null)
     * @param tabCache            Mutable map shared across all fields in the tab build; keyed by entity name
     * @param accessibleWindowIds Pre-loaded set of window IDs accessible to the current role
     */
    public FieldBuilderWithColumn(Field field, FieldAccess fieldAccess,
            Map<String, Tab> tabCache, Set<String> accessibleWindowIds) {
        super(field, fieldAccess);
        this.tabCache = tabCache;
        this.accessibleWindowIds = accessibleWindowIds;
    }

    /**
     * Builds the complete JSON representation of a field with column-specific
     * properties.
     * Calls the parent method to add basic properties, then adds column-specific
     * metadata
     * including column information, referenced entities, processes, selectors, and
     * logic expressions.
     *
     * @return JSONObject containing complete field metadata with column-specific
     *         properties
     * @throws JSONException if there's an error building the JSON structure
     */
    @Override
    public JSONObject toJSON() throws JSONException {
        try {
            // Call parent method to add basic properties
            super.toJSON();

            // Add column-specific properties
            addColumnSpecificProperties(field);
            resolveAndAddReferenceInfo(field);
            addReadOnlyLogic(field);
            addProcessInfo(field);
            addSelectorReferenceList(field);
            addComboSelectInfo(field);
            addButtonReferenceValues(field);
            addLinkAccessibilityInfo();
        } catch (Exception e) {
            logger.warn("Error building JSON for field {}: {}", field.getId(), e.getMessage(), e);
        }

        return json;
    }

    /**
     * Determines if the database column associated with this field is updatable.
     * Overrides the base implementation to check the actual column's updatable
     * property.
     *
     * @return true if the column exists and is updatable, true as fallback if
     *         column is null
     */
    @Override
    protected boolean getColumnUpdatable() {
        return field.getColumn() == null || field.getColumn().isUpdatable();
    }

    /**
     * Adds column-specific properties to the field JSON.
     * Includes column metadata, mandatory status, input name, column name,
     * and parent record relationship information.
     *
     * @param field The field with associated column to extract properties from
     * @throws JSONException if there's an error updating the JSON structure
     */
    private void addColumnSpecificProperties(Field field) throws JSONException {
        Column column = field.getColumn();
        boolean mandatory = column.isMandatory();
        boolean isParentRecordProperty = isParentRecordProperty(field, field.getTab());
        JSONObject columnJson = converter.toJsonObject(field.getColumn(), DataResolvingMode.FULL_TRANSLATABLE);
        String columnName = column.getDBColumnName();

        String propertyPath = field.getProperty();
        String inputName;
        if (propertyPath != null && !propertyPath.isEmpty()) {
            // Property field: inputName must match FormInitializationComponent.setValuesInRequest()
            // convention: "inp_propertyField_" + lowerCamelCase(fieldName) + "_" + columnDBName
            String transformedFieldName = Sqlc.TransformaNombreColumna(field.getName()).replace(" ", "");
            inputName = "inp_propertyField_" + transformedFieldName + "_" + columnName;
            columnJson.put("propertyPath", propertyPath);
        } else {
            inputName = getInputName(column);
        }

        json.put(COLUMN_NAME, columnName);
        json.put(COLUMN, columnJson);
        json.put(IS_MANDATORY, mandatory);
        json.put(INPUT_NAME, inputName);
        json.put(IS_PARENT_RECORD_PROPERTY, isParentRecordProperty);
    }

    /**
     * Resolves the referenced entity for FK fields in a single pass, caching the Tab lookup
     * by entity name within the current tab build to avoid repeated DB queries.
     * Also finds the color property in the same traversal.
     *
     * @param field The field that may reference another entity
     * @throws JSONException if there's an error updating the JSON structure
     */
    private void resolveAndAddReferenceInfo(Field field) throws JSONException {
        Property referenced;
        try {
            referenced = KernelUtils.getProperty(field).getReferencedProperty();
        } catch (Exception e) {
            logger.warn("Error retrieving referenced property for field {}: {}", field.getId(), e.getMessage(), e);
            return;
        }

        if (referenced == null) {
            return;
        }

        String entityName = referenced.getEntity().getName();
        Tab referencedTab = resolveTab(entityName, referenced);

        json.put(REFERENCED_ENTITY, entityName);
        if (referencedTab != null) {
            Window win = referencedTab.getWindow();
            if (win != null) {
                json.put(REFERENCED_WINDOW_ID, win.getId());
                json.put(REFERENCED_TAB_ID, referencedTab.getId());
            } else {
                json.put(REFERENCED_WINDOW_ID, JSONObject.NULL);
                json.put(REFERENCED_TAB_ID, JSONObject.NULL);
            }
        } else {
            json.put(REFERENCED_WINDOW_ID, JSONObject.NULL);
            json.put(REFERENCED_TAB_ID, JSONObject.NULL);
        }

        Property colorProp = findColorProperty(referenced.getEntity());
        if (colorProp != null) {
            json.put(Constants.COLOR_FIELD_NAME, colorProp.getName());
        }
    }

    /**
     * Returns the Tab for the given entity, using the request-scoped tabCache when available.
     * Uses a two-phase lookup to preserve the original addReferencedProperty behavior:
     * first without an active filter, then with active=true as fallback when no Window is found.
     * Null results are cached to prevent repeated queries for entities with no registered Tab.
     */
    private Tab resolveTab(String entityName, Property referenced) {
        if (tabCache == null) {
            return resolveTabTwoPhase(referenced);
        }
        if (tabCache.containsKey(entityName)) {
            return tabCache.get(entityName);
        }
        Tab tab = resolveTabTwoPhase(referenced);
        tabCache.put(entityName, tab);
        return tab;
    }

    private static Tab resolveTabTwoPhase(Property referenced) {
        // Phase 1: no active filter — matches original addReferencedProperty behavior
        Tab tab = getAnyReferencedTab(referenced);
        // Phase 2: if no tab or tab has no window, fallback to active-only lookup
        if (tab == null || tab.getWindow() == null) {
            Tab fallback = getReferencedTab(referenced);
            if (fallback != null) {
                tab = fallback;
            }
        }
        return tab;
    }

    /**
     * Determines if a field represents a parent record property.
     * Checks if the field's column is a link to parent column and if the referenced
     * entity matches the parent tab's entity.
     *
     * @param field The field to check for parent record relationship
     * @param tab   The current tab context
     * @return true if the field represents a parent record property, false
     *         otherwise
     */
    private boolean isParentRecordProperty(Field field, Tab tab) {
        Entity parentEntity = null;

        if (field.getColumn().isLinkToParentColumn()) {
            Tab parentTab = KernelUtils.getInstance().getParentTab(tab);
            // If the parent table is not based in a db table, don't try to retrieve the
            // record
            // Because tables not based on db tables do not have BaseOBObjects
            // See issue https://issues.openbravo.com/view.php?id=29667
            if (parentTab != null && ApplicationConstants.TABLEBASEDTABLE.equals(
                    parentTab.getTable().getDataOriginType())) {
                parentEntity = ModelProvider.getInstance().getEntityByTableName(parentTab.getTable().getDBTableName());
            }

            try {
                Property property = KernelUtils.getProperty(field);
                Property referencedProperty = property.getReferencedProperty();
                if (referencedProperty == null) {
                    return false;
                }
                Entity referencedEntity = referencedProperty.getEntity();
                return referencedEntity.equals(parentEntity);
            } catch (Exception e) {
                // If any error occurs while getting the property, return false gracefully
                String errorMessage = String.format("Error checking parent record property for field %s: %s",
                        field.getId(), e.getMessage());
                logger.warn(errorMessage, e);
                return false;
            }
        } else {
            return false;
        }
    }

    /**
     * Finds the first property in the given entity that has a Color-type AD_Reference (ID "27").
     *
     * @param entity The referenced entity to inspect
     * @return The color property, or null if none found
     */
    private Property findColorProperty(Entity entity) {
        return entity.getProperties().stream()
                .filter(p -> !p.isOneToMany() && !p.isId() && isColorProperty(p))
                .findFirst()
                .orElse(null);
    }

    /**
     * Returns true if the property's domain type corresponds to the Color AD_Reference (ID "27").
     *
     * @param p The property to check
     * @return true if the property is a Color-typed column
     */
    private boolean isColorProperty(Property p) {
        DomainType dt = p.getDomainType();
        if (dt == null) {
            return false;
        }
        org.openbravo.base.model.Reference ref = dt.getReference();
        return ref != null && Constants.COLOR_REFERENCE_ID.equals(ref.getId());
    }

    /**
     * Adds selector information for fields that use selector-based references.
     * Configures custom selectors, tree selectors, or combo table selectors
     * based on the field's reference configuration.
     * * Handles exceptions gracefully to prevent breaking the entire field JSON
     * generation
     * if the selector configuration is invalid.
     *
     * @param field The field that may have selector functionality
     * @throws JSONException if there's an error updating the JSON structure
     *                       (outside the try-catch)
     */
    private void addComboSelectInfo(Field field) throws JSONException {
        if (isSelectorField(field)) {
            try {
                var ref = field.getColumn().getReferenceSearchKey();
                JSONObject selectorJson = getSelectorInfo(field.getId(), ref);

                ReferenceSelectors refSelectors = getReferenceSelectors(ref);
                if (refSelectors.selector != null) {
                    addOutFields(selectorJson, refSelectors.selector, field.getTab());
                }

                json.put(SELECTOR, selectorJson);
            } catch (Exception e) {
                logger.error("Error retrieving selector info for field: {} ({}). Skipping selector configuration.",
                        field.getId(), field.getName(), e);
            }
        }
    }

    /**
     * Adds reference list information for fields that use list-based references.
     * Provides dropdown options for fields with predefined value lists.
     *
     * @param field The field that may have reference list functionality
     * @throws JSONException if there's an error updating the JSON structure
     */
    private void addSelectorReferenceList(Field field) throws JSONException {
        if (isRefListField(field)) {
            json.put(REF_LIST, getListInfo(field.getColumn().getReferenceSearchKey(), language));
        }
    }

    /**
     * Adds button reference values for fields that are buttons with reference
     * lists.
     * Provides dropdown options for button fields configured with reference lists.
     * 
     * @param field The field that may be a button with reference list functionality
     * @throws JSONException if there's an error updating the JSON structure
     */
    private void addButtonReferenceValues(Field field) throws JSONException {
        if (isButtonField(field) && field.getColumn().getReferenceSearchKey() != null) {
            json.put(BUTTON_REF_LIST, addADListList(field.getColumn().getReferenceSearchKey()));
        }
    }

    /**
     * Adds process information for fields that trigger processes or actions.
     * Handles both legacy processes and new process definitions.
     * Includes process action buttons and process definition metadata.
     *
     * @param field The field that may have associated process functionality
     * @throws JSONException if there's an error updating the JSON structure
     */
    private void addProcessInfo(Field field) throws JSONException {
        boolean isLegacy = LegacyProcessResolver.isLegacy(field);
        if (!isProcessField(field) && !isLegacy) {
            return;
        }

        org.openbravo.client.application.Process processDefinition = field.getColumn().getOBUIAPPProcess();
        if (processDefinition != null) {
            json.put(PROCESS_DEFINITION, Utils.getFieldProcess(field));
        }

        Process processAction = resolveProcessAction(field, isLegacy);
        if (processAction != null) {
            json.put(PROCESS_ACTION, ProcessActionBuilder.getFieldProcess(field, processAction));
        }

        json.put(Constants.JSON_IS_PROCESS_ACCESSIBLE_KEY, ProcessAccessChecker.isProcessAccessible(field));
    }

    private Process resolveProcessAction(Field field, boolean isLegacy) {
        Process columnProcess = field.getColumn().getProcess();
        if (columnProcess != null) {
            return columnProcess;
        }
        if (isLegacy) {
            // Posted and CreateFrom have no AD_Process linked; create a minimal stub so the
            // builder can still serialize fieldId/columnId and attach the legacy params.
            return LegacyUtils.getLegacyProcess(field.getId());
        }
        return null;
    }

    /**
     * Adds read-only logic expression to the field JSON if configured on the
     * column.
     * Read-only logic controls field editability based on dynamic conditions.
     * Converts Etendo read-only logic syntax to JavaScript expressions.
     *
     * @param field The field whose column may have read-only logic configured
     * @throws JSONException if there's an error updating the JSON structure
     */
    private void addReadOnlyLogic(Field field) throws JSONException {
        String readOnlyLogic = field.getColumn().getReadOnlyLogic();

        if (readOnlyLogic != null && !readOnlyLogic.isBlank()) {
            DynamicExpressionParser parser = new DynamicExpressionParser(readOnlyLogic, field.getTab(), field);
            json.put(READ_ONLY_LOGIC_EXPRESSION, parser.getJSExpression());
        }
    }

    /**
     * Determines if a field uses reference list functionality.
     * Checks if the field's column reference is of list type.
     *
     * @param field The field to check for reference list functionality
     * @return true if the field uses a list reference, false otherwise
     */
    private boolean isRefListField(Field field) {
        Column column = field.getColumn();

        return column != null && Constants.LIST_REFERENCE_ID.equals(column.getReference().getId());
    }

    /**
     * Determines if a field uses selector functionality.
     * Checks if the field's column reference is one of the supported selector
     * types.
     *
     * @param field The field to check for selector functionality
     * @return true if the field uses a selector reference, false otherwise
     */
    private boolean isSelectorField(Field field) {
        Column column = field.getColumn();

        return column != null && Constants.SELECTOR_REFERENCES.contains(column.getReference().getId());
    }

    /**
     * Determines if a field is a process field.
     * Checks if the field's column reference is of process type.
     *
     * @param field The field to check for process functionality
     * @return true if the field is a process field, false otherwise
     */
    private boolean isButtonField(Field field) {
        Column column = field.getColumn();

        return column != null && Constants.BUTTON_REFERENCE_ID.equals(column.getReference().getId());
    }

    /**
     * Injects the 'isReferencedWindowAccessible' property into the JSON object.
     * It checks if a 'referencedWindowId' is present and verifies if the current
     * user
     * has access to that window using a cached strategy.
     *
     * @throws JSONException if there is an error manipulating the JSON object
     */
    private void addLinkAccessibilityInfo() throws JSONException {
        if (json.has(REFERENCED_WINDOW_ID)) {
            String windowId = json.optString(REFERENCED_WINDOW_ID);

            if (StringUtils.isNotEmpty(windowId) && !StringUtils.equals(windowId, NULL_STRING)) {
                boolean isAccessible = accessibleWindowIds != null
                        ? accessibleWindowIds.contains(windowId)
                        : isWindowAccessible(windowId);
                json.put(IS_REFERENCED_WINDOW_ACCESSIBLE, isAccessible);
            } else {
                json.put(IS_REFERENCED_WINDOW_ACCESSIBLE, false);
            }
        }
    }

    /**
     * Checks if the current user role has access to the specified window.
     * Uses a static ConcurrentHashMap to cache results and avoid repetitive DB
     * queries.
     *
     * @param windowId The ID of the window to check
     * @return true if the user has access, false otherwise
     */
    private boolean isWindowAccessible(String windowId) {
        try {
            OBContext context = OBContext.getOBContext();
            Role role = context.getRole();

            if (role == null) {
                return false;
            }

            // "RoleID_WindowID"
            String cacheKey = role.getId() + "_" + windowId;

            return windowAccessCache.computeIfAbsent(cacheKey, k -> checkAccessInDB(role, windowId));

        } catch (Exception e) {
            logger.warn("Error checking window access for window {}: {}", windowId, e.getMessage());
            return false;
        }
    }

    /**
     * Performs the actual database query to check if a role has access to a window.
     * This method is intended to be called only when the cache misses.
     *
     * @param role     The role to check
     * @param windowId The ID of the window
     * @return true if a record exists in AD_Window_Access, false otherwise
     */
    private boolean checkAccessInDB(Role role, String windowId) {
        try {
            OBDal dal = OBDal.getReadOnlyInstance();
            Window window = ADCacheProvider.getWindow(windowId);
            if (window == null) {
                window = dal.get(Window.class, windowId);
            }

            if (window == null) {
                return false;
            }

            OBCriteria<WindowAccess> criteria = dal.createCriteria(WindowAccess.class);
            criteria.add(Restrictions.eq(WindowAccess.PROPERTY_ROLE, role));
            criteria.add(Restrictions.eq(WindowAccess.PROPERTY_WINDOW, window));
            criteria.add(Restrictions.eq(WindowAccess.PROPERTY_ACTIVE, true));

            criteria.setMaxResults(1);

            return criteria.uniqueResult() != null;
        } catch (Exception e) {
            logger.error("DB Error checking access for Role {} and Window {}", role.getId(), windowId, e);
            return false;
        }
    }
}
