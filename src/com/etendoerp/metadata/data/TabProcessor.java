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

import static com.etendoerp.metadata.utils.Utils.evaluateDisplayLogicAtServerLevel;
import static org.openbravo.client.application.process.BaseProcessActionHandler.hasAccess;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import com.etendoerp.metadata.builders.FieldBuilder;
import com.etendoerp.metadata.builders.FieldBuilderWithoutColumn;
import com.etendoerp.metadata.cache.ADCacheProvider;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.openbravo.dal.service.Restrictions;
import org.openbravo.base.exception.OBException;
import org.openbravo.base.model.Entity;
import org.openbravo.base.model.ModelProvider;
import org.openbravo.base.model.Property;
import org.openbravo.client.application.Process;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBCriteria;
import org.openbravo.dal.service.OBDal;
import org.openbravo.model.ad.access.FieldAccess;
import org.openbravo.model.ad.access.Role;
import org.openbravo.model.ad.access.TabAccess;
import org.openbravo.model.ad.access.WindowAccess;
import org.openbravo.model.ad.datamodel.Column;
import org.openbravo.model.ad.ui.Field;
import org.openbravo.model.ad.ui.Tab;

import com.etendoerp.metadata.builders.FieldBuilderWithColumn;
import com.etendoerp.redis.interfaces.CachedConcurrentMap;
import java.util.function.BiFunction;
import java.util.function.BiConsumer;
import org.hibernate.exception.GenericJDBCException;

/** Builds and caches field-level metadata for Etendo tabs. */
public class TabProcessor {
  private TabProcessor() { }

  private static final Logger logger = LogManager.getLogger(TabProcessor.class);
  private static final String FIELD_CACHE = "FIELDS_METADATA";
  private static final String FIELD_ACCESS_CACHE = "FIELD_ACCESS_METADATA";
  private static final CachedConcurrentMap<String, JSONObject> fieldCache = new CachedConcurrentMap<>(FIELD_CACHE);
  private static final CachedConcurrentMap<String, JSONObject> fieldAccessCache = new CachedConcurrentMap<>(
      FIELD_ACCESS_CACHE);

  /**
   * Encapsulates the functional interfaces needed to process field items.
   */
  private static class FieldProcessors<T> {
    final Function<T, Column> columnExtractor;
    final Function<T, String> customJsExtractor;
    final Function<T, String> clientClassExtractor;
    final Function<T, String> nameExtractor;
    final BiConsumer<T, String> nameSetter;
    final BiFunction<T, Boolean, JSONObject> fieldMapper;

    FieldProcessors(Function<T, Column> columnExtractor, Function<T, String> customJsExtractor,
        Function<T, String> clientClassExtractor, Function<T, String> nameExtractor,
        BiConsumer<T, String> nameSetter, BiFunction<T, Boolean, JSONObject> fieldMapper) {
      this.columnExtractor = columnExtractor;
      this.customJsExtractor = customJsExtractor;
      this.clientClassExtractor = clientClassExtractor;
      this.nameExtractor = nameExtractor;
      this.nameSetter = nameSetter;
      this.fieldMapper = fieldMapper;
    }
  }

  /**
   * A field without process access is kept: Classic shows its button disabled, so the field is
   * flagged with {@code isProcessAccessible} instead of being dropped (see
   * {@link ProcessAccessChecker}).
   */
  private static boolean isFieldAccessible(Field field) {
    return field.isActive() && evaluateDisplayLogicAtServerLevel(field);
  }

  private static boolean isFieldAccessAccessible(FieldAccess fieldAccess) {
    return fieldAccess.isActive() && isFieldAccessible(fieldAccess.getField());
  }

  /**
   * Builds a cached JSON object of fields from a list of field-like items, applying access filtering.
   *
   * @param <T>              the type of field items (e.g. Field or FieldAccess)
   * @param id               the entity ID used for cache keying
   * @param updated          the last-updated timestamp used for cache keying
   * @param data             the list of field-like items to process
   * @param accessPredicate  predicate that determines if a field item is accessible
   * @param columnExtractor  function to extract the column from a field item
   * @param customJsExtractor function to extract custom JS from a field item
   * @param clientClassExtractor function to extract the client class from a field item
   * @param nameExtractor    function to extract the name from a field item
   * @param nameSetter       consumer to set a new name on a field item
   * @param fieldMapper      function to convert a field item to JSON
   * @param cache            the concurrent map cache to store results
   * @return a JSON object mapping field names to their JSON representations
   */
  @SuppressWarnings("java:S107")
  public static <T> JSONObject getFields(String id, String updated, List<T> data, Predicate<T> accessPredicate,
                                         Function<T, Column> columnExtractor, Function<T,String> customJsExtractor,
      Function<T, String> clientClassExtractor,
      Function<T, String> nameExtractor,
      BiConsumer<T, String> nameSetter,
      BiFunction<T, Boolean, JSONObject> fieldMapper,
      ConcurrentMap<String, JSONObject> cache) {
    String cacheKey = getCacheKey(id, updated);
    JSONObject list = cache.get(cacheKey);
    if (list != null) return list;

    FieldProcessors<T> processors = new FieldProcessors<>(columnExtractor, customJsExtractor,
        clientClassExtractor, nameExtractor, nameSetter, fieldMapper);
    JSONObject result = new JSONObject();

    for (T fieldLike : data) {
      try {
        if (accessPredicate.test(fieldLike)) {
          processFieldItem(fieldLike, processors, result);
        }
      } catch (GenericJDBCException e) {
          throw new OBException("Error processing tab fields via JDBC", e.getSQLException());
      } catch (Exception e) {
        logger.warn("Error processing field: {} - {}", fieldLike, e.getMessage(), e);
      }
    }

    cache.put(cacheKey, result);
    return result;
  }

  private static <T> void processFieldItem(T fieldLike, FieldProcessors<T> processors,
      JSONObject result) throws JSONException {
    Column column = processors.columnExtractor.apply(fieldLike);
    if (column != null) {
      processFieldWithColumn(fieldLike, column, processors.fieldMapper, result);
    } else {
      processFieldWithoutColumn(fieldLike, processors, result);
    }
  }

  private static <T> void processFieldWithColumn(T fieldLike, Column column,
      BiFunction<T, Boolean, JSONObject> fieldMapper, JSONObject result) throws JSONException {
    String entityColumnName = getEntityColumnName(column);
    if (entityColumnName != null) {
      JSONObject fieldJson = fieldMapper.apply(fieldLike, true);
      result.put(getFieldKey(fieldJson, entityColumnName), fieldJson);
    } else {
      logger.warn("Could not determine entity column name for column: {} - skipping field",
          column.getDBColumnName());
    }
  }

  /**
   * A property field whose path crosses a related record is keyed by its path (e.g.
   * {@code finPayment$paymentDate}), as Classic names it. Keying it by the property of its column
   * ({@code paymentDate}) would collide with a property of the tab's own entity.
   */
  private static String getFieldKey(JSONObject fieldJson, String entityColumnName) {
    String propertyFieldName = FieldBuilder.getPropertyFieldName(
        fieldJson.optString(Field.PROPERTY_PROPERTY, null));
    return propertyFieldName != null ? propertyFieldName : entityColumnName;
  }

  private static <T> void processFieldWithoutColumn(T fieldLike, FieldProcessors<T> processors,
      JSONObject result) throws JSONException {
    String customJs = processors.customJsExtractor.apply(fieldLike);
    String clientClass = processors.clientClassExtractor.apply(fieldLike);
    String fieldName = processors.nameExtractor.apply(fieldLike);

    if (customJs != null && clientClass != null && fieldName != null && processors.nameSetter != null) {
      String fieldKey = fieldName + "_" + clientClass;
      String newFieldName = fieldName + " " + "Canva";
      // Set the display name, build the JSON, then restore the original name so
      // cached entity objects (e.g. from ADCS) are not permanently mutated.
      processors.nameSetter.accept(fieldLike, newFieldName);
      JSONObject fieldJson = processors.fieldMapper.apply(fieldLike, false);
      processors.nameSetter.accept(fieldLike, fieldName);
      result.put(fieldKey, fieldJson);
    } else {
      logger.warn("Field has null column and null custom javascript - skipping field: {}", fieldLike);
    }
  }

  /**
   * Returns the fields JSON for a tab, using its field list and default access rules.
   *
   * @param tab the tab whose fields to retrieve
   * @return a JSON object mapping field names to their JSON representations
   */
  public static JSONObject getTabFields(Tab tab) {
    // Use ADCS-cached fields if available (avoids lazy-loading tab.getADFieldList()).
    // Defensive copy: ADCS fields are shared across threads; getFields() may mutate
    // field names via nameSetter for custom JS fields.
    List<Field> fields = ADCacheProvider.getFieldsOfTab(tab);
    if (fields != null) {
      fields = new java.util.ArrayList<>(fields);
    } else {
      fields = tab.getADFieldList();
    }

    Map<String, Tab> tabCache = new HashMap<>();
    // holder[0] is null until the first field is processed; loadAccessibleWindowIds() is never
    // called on a cache hit because getFields() returns before invoking the fieldMapper lambda.
    @SuppressWarnings("unchecked")
    Set<String>[] holder = new Set[]{null};
    return getFields(tab.getId() + getServerDisplayLogicKey(fields), tab.getUpdated().toString(), fields,
        TabProcessor::isFieldAccessible,
        Field::getColumn, Field::getEtmetaCustomjs, Field::getClientclass, Field::getName,
        Field::setName, (field, withCol) -> {
          if (holder[0] == null) holder[0] = loadAccessibleWindowIds();
          return getJSONField(field, withCol, tabCache, holder[0]);
        }, fieldCache);
  }

  /**
   * Returns the fields JSON for a tab access record, applying role-level field access restrictions.
   *
   * @param tabAccess the tab access record whose field access list to process
   * @return a JSON object mapping field names to their JSON representations
   */
  public static JSONObject getTabFields(TabAccess tabAccess) {
    return getTabFields(tabAccess, tabAccess.getADFieldAccessList());
  }

  /**
   * Returns the fields JSON for a tab access record, applying role-level field access restrictions,
   * using an explicitly supplied field access list instead of lazily loading it from
   * {@code tabAccess}. Used when the caller has already batch-loaded field access records for
   * several tabs at once, to avoid a per-tab query.
   *
   * @param tabAccess       the tab access record used for cache keying and access checks
   * @param fieldAccessList the field access records to process
   * @return a JSON object mapping field names to their JSON representations
   */
  public static JSONObject getTabFields(TabAccess tabAccess, List<FieldAccess> fieldAccessList) {
    Map<String, Tab> tabCache = new HashMap<>();
    @SuppressWarnings("unchecked")
    Set<String>[] holder = new Set[]{null};
    List<Field> fields = fieldAccessList.stream().map(FieldAccess::getField).collect(Collectors.toList());
    return getFields(tabAccess.getId() + getServerDisplayLogicKey(fields), tabAccess.getUpdated().toString(),
        fieldAccessList,
        TabProcessor::isFieldAccessAccessible, fieldAccess -> fieldAccess.getField().getColumn(),
        fieldAccess -> fieldAccess.getField().getEtmetaCustomjs(),
        fieldAccess -> fieldAccess.getField().getClientclass(),
        fieldAccess -> fieldAccess.getField().getName(),
        (fieldAccess, name) -> fieldAccess.getField().setName(name),
        (access, withCol) -> {
          if (holder[0] == null) holder[0] = loadAccessibleWindowIds();
          return getJSONField(access, withCol, tabCache, holder[0]);
        }, fieldAccessCache);
  }

  /**
   * Resolves the DAL entity property name for a given database column.
   *
   * @param column the database column to resolve
   * @return the entity property name, or {@code null} if it cannot be resolved
   */
  public static String getEntityColumnName(Column column) {
    if (column == null) {
      logger.warn("Column parameter is null in getEntityColumnName");
      return null;
    }

    if (column.getTable() == null) {
      logger.warn("Column has null table: {}", column.getDBColumnName());
      return null;
    }

    String tableName = column.getTable().getName();
    String columnName = column.getDBColumnName();
    Entity entity = ModelProvider.getInstance().getEntity(tableName);

    if (entity == null) {
      logger.warn("No entity found for table: {}", tableName);
      return null;
    }

    Property property = entity.getPropertyByColumnName(columnName);

    if (property == null) {
      logger.warn("No property found for column: {} in table: {}", columnName, tableName);
      return null;
    }

    return property.getName();
  }

  /**
   * Converts a Field entity to its JSON representation (no cache — for isolated callers).
   */
  public static JSONObject getJSONField(Field field, boolean withColumn) {
    try {
      if (withColumn) {
        return new FieldBuilderWithColumn(field, null).toJSON();
      }
      return new FieldBuilderWithoutColumn(field, null).toJSON();
    } catch (JSONException e) {
      logger.warn(e.getMessage(), e);
      return new JSONObject();
    }
  }

  /**
   * Converts a FieldAccess entity to its JSON representation (no cache — for isolated callers).
   */
  public static JSONObject getJSONField(FieldAccess access, boolean withColumn) {
    try {
      if (withColumn) {
        return new FieldBuilderWithColumn(access.getField(), access).toJSON();
      }
      return new FieldBuilderWithoutColumn(access.getField(), access).toJSON();
    } catch (JSONException e) {
      logger.warn(e.getMessage(), e);
      return new JSONObject();
    }
  }

  private static JSONObject getJSONField(Field field, boolean withColumn,
      Map<String, Tab> tabCache, Set<String> accessibleWindowIds) {
    try {
      if (withColumn) {
        return new FieldBuilderWithColumn(field, null, tabCache, accessibleWindowIds).toJSON();
      }
      return new FieldBuilderWithoutColumn(field, null).toJSON();
    } catch (JSONException e) {
      logger.warn(e.getMessage(), e);
      return new JSONObject();
    }
  }

  private static JSONObject getJSONField(FieldAccess access, boolean withColumn,
      Map<String, Tab> tabCache, Set<String> accessibleWindowIds) {
    try {
      if (withColumn) {
        return new FieldBuilderWithColumn(access.getField(), access, tabCache, accessibleWindowIds).toJSON();
      }
      return new FieldBuilderWithoutColumn(access.getField(), access).toJSON();
    } catch (JSONException e) {
      logger.warn(e.getMessage(), e);
      return new JSONObject();
    }
  }

  /**
   * Loads all window IDs accessible to the current role in a single query.
   * Returns an empty set if the role cannot be resolved.
   */
  private static Set<String> loadAccessibleWindowIds() {
    try {
      OBContext context = OBContext.getOBContext();
      Role role = context != null ? context.getRole() : null;
      if (role == null) {
        return Collections.emptySet();
      }
      OBCriteria<WindowAccess> criteria = OBDal.getReadOnlyInstance().createCriteria(WindowAccess.class);
      criteria.add(Restrictions.eq(WindowAccess.PROPERTY_ROLE, role));
      criteria.add(Restrictions.eq(WindowAccess.PROPERTY_ACTIVE, true));
      Set<String> result = new HashSet<>();
      for (WindowAccess wa : criteria.list()) {
        if (wa.getWindow() != null) {
          result.add(wa.getWindow().getId());
        }
      }
      return result;
    } catch (Exception e) {
      logger.warn("Error loading accessible window IDs: {}", e.getMessage(), e);
      return Collections.emptySet();
    }
  }

  /**
   * Clears the internal field metadata cache.
   * This method removes all cached JSONObject representations of standard fields
   * to ensure that subsequent requests fetch fresh metadata from the database.
   */
  public static void clearFieldCache() {
    fieldCache.clear();
  }

  /**
   * Clears the internal field access metadata cache.
   * This method removes all cached JSONObject representations of fields accessed
   * via specific tab access configurations, ensuring fresh metadata is loaded.
   */
  public static void clearFieldAccessCache() {
    fieldAccessCache.clear();
  }

  /**
   * Checks whether the current role has access to the process linked to a field's column.
   *
   * @param field    the field to check
   * @param windowId the window ID used for access evaluation
   * @return {@code true} if access is granted or no process is linked
   */
  public static boolean hasAccessToProcess(Field field, String windowId) {
    Column col = field.getColumn();

    if (col == null) return true;

    Process process = col.getOBUIAPPProcess();

    if (process == null) return true;

    return hasAccess(process, Map.of("windowId", windowId));
  }

  /**
   * Identifies which fields the display logic evaluated in the server hides right now. It is part of the key of the
   * field cache: that logic reads preferences (e.g. {@code @UomManagement@}), so the same tab gives another set of
   * fields once a preference changes. Without it the first answer stayed cached until the server restarted and
   * fields such as Operative Quantity and Alternative UOM never appeared after enabling UOM management, which
   * Classic shows at the next login. The key is empty when no field is hidden, so tabs without that logic keep
   * their key.
   *
   * @param fields the fields of the tab
   * @return an empty string, or the ids of the fields the server logic hides, prefixed with {@code !}
   */
  private static String getServerDisplayLogicKey(Collection<Field> fields) {
    StringBuilder hidden = new StringBuilder();
    for (Field field : fields) {
      if (isHiddenByServerDisplayLogic(field)) {
        hidden.append(field.getId());
      }
    }
    return hidden.length() == 0 ? "" : "!" + hidden;
  }

  private static boolean isHiddenByServerDisplayLogic(Field field) {
    try {
      return field.getDisplayLogicEvaluatedInTheServer() != null && !evaluateDisplayLogicAtServerLevel(field);
    } catch (Exception e) {
      // A logic that cannot be evaluated adds nothing to the key; building the fields skips that field and logs it
      logger.warn("Could not evaluate the display logic in the server of field {}: {}", field, e.getMessage());
      return false;
    }
  }

  private static String getContext() {
    OBContext obContext = OBContext.getOBContext();

    return obContext != null ? obContext.toString() : "";
  }

  private static String getCacheKey(String id, String updated) {
    return String.join("#", id, updated, getContext());
  }
}
