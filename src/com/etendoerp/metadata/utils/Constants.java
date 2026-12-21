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

package com.etendoerp.metadata.utils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Shared path and configuration constants for the metadata module.
 *
 * @author luuchorocha
 */
@SuppressWarnings("java:S1075")
public class Constants {
    private Constants() { }

    public static final String MODULE_BASE_PATH = "/meta";
    public static final String SERVLET_PATH = "/forward";
    public static final String LEGACY_PATH = "/legacy";
    public static final String SERVLET_FULL_PATH = MODULE_BASE_PATH.concat(SERVLET_PATH);
    public static final String SESSION_PATH = "/session";
    public static final String MENU_PATH = "/menu";
    public static final String WINDOW_PATH = "/window/";
    public static final String TAB_PATH = "/tab/";
    public static final String LANGUAGE_PATH = "/language";
    public static final String MESSAGE_PATH = "/message";
    public static final String LABELS_PATH = "/labels";
    public static final String PREFERENCES_PATH = "/preferences";
    public static final String LOGOUT_PATH = "/logout";
    /**
     * Endpoints still reachable while the user's password is expired. They are the minimum the new UI
     * needs to render the mandatory password-change screen: the session payload carrying the
     * {@code passwordExpired} flag, the translations, the language list and the preferences the client
     * always loads right after the session. Every other metadata endpoint is rejected with 401 until
     * the password is updated.
     */
    public static final List<String> PASSWORD_EXPIRED_ALLOWED_PATHS = Collections.unmodifiableList(Arrays.asList(
            SESSION_PATH, LABELS_PATH, LANGUAGE_PATH, PREFERENCES_PATH, LOGOUT_PATH));
    /**
     * Stable error code returned when the caller's password is expired. The new UI matches it exactly
     * to tell this rejection apart from a generic session failure, so it must not be turned into prose.
     */
    public static final String PASSWORD_EXPIRED_ERROR = "PasswordExpired";
    /** Error returned with a 401 when the caller's token was revoked through {@code /logout}. */
    public static final String TOKEN_REVOKED_ERROR = "Token has been revoked";
    /** Error returned with a 401 when the caller's token is malformed, badly signed or expired. */
    public static final String INVALID_TOKEN_ERROR = "Invalid or expired token";
    public static final String SSO_PATH = "/sso/";
    public static final boolean DEFAULT_CHECKON_SAVE = true;
    public static final boolean DEFAULT_EDITABLE_FIELD = true;
    public static final String LIST_REFERENCE_ID = "17";
    public static final String CUSTOM_QUERY_DS = "F8DD408F2F3A414188668836F84C21AF";
    public static final String TABLE_DATASOURCE = "ComboTableDatasourceService";
    public static final String TREE_DATASOURCE = "90034CAE96E847D78FBEF6D38CB1930D";
    public static final String LINK_TO_PARENT_DATASOURCE = "610BEAE5E223447DBE6FF672B703F72F";
    public static final String AD_TREE_STRUCTURE = "ADTree";
    public static final String LINK_TO_PARENT_STRUCTURE = "LinkToParent";
    public static final String DATASOURCE_PROPERTY = "datasourceName";
    public static final String SELECTOR_DEFINITION_PROPERTY = "_selectorDefinitionId";
    /**
     * Selector JSON key carrying the Classic info-window URL (e.g. {@code /info/Product.html})
     * for a Search reference. When present, the new UI opens that page inside an iframe popup
     * (legacy delegation) instead of the native React selector modal.
     */
    public static final String LEGACY_SEARCH_URL = "legacySearchUrl";
    public static final String FIELD_ID_PROPERTY = "fieldId";
    public static final String DISPLAY_FIELD_PROPERTY = "displayField";
    public static final String VALUE_FIELD_PROPERTY = "valueField";
    public static final String TAB_ID = "tabId";
    public static final String SWS_SWS_ARE_MISCONFIGURED = "SWS - SWS are misconfigured";
    public static final String SWS_INVALID_CREDENTIALS = "SWS - You must specify a username and password or a valid token";
    public static final int SERVLET_PATH_LENGTH = SERVLET_PATH.length();
    public static final String INPUT_NAME_PREFIX = "inp";
    public static final String RESPONSE_VALUES = "response";
    private static final String SELECTOR_REFERENCE_ID = "95E2A8B50A254B2AAE6774B8C2F28120";
    public static final String BUTTON_REFERENCE_ID = "28";
    public static final String BUTTON_LIST_REFERENCE_ID = "FF80818132F94B500132F9575619000A";
    private static final String SEARCH_REFERENCE_ID = "30";
    private static final String TABLE_DIR_REFERENCE_ID = "19";
    private static final String TABLE_REFERENCE_ID = "18";
    private static final String TREE_REFERENCE_ID = "8C57A4A2E05F4261A1FADF47C30398AD";
    public static final List<String> SELECTOR_REFERENCES = Collections.unmodifiableList(Arrays.asList(
            TABLE_REFERENCE_ID, TABLE_DIR_REFERENCE_ID,
            SEARCH_REFERENCE_ID, SELECTOR_REFERENCE_ID, TREE_REFERENCE_ID));
    public static final String WINDOW_REFERENCE_ID = "FF80818132D8F0F30132D9BC395D0038";
    /**
     * OBUISEL_Multi Selector Reference base id. Process Definition parameters
     * carrying this reference render as multi-record pickers in the new UI and
     * must include the same `selector` JSON block as standard selectors so the
     * client can resolve datasource + grid columns.
     */
    public static final String MULTI_SELECTOR_REFERENCE_ID = "87E6CFF8F71548AFA33F181C317970B5";
    public static final String FORM_CLOSE_TAG = "</FORM>";
    public static final String FRAMESET_CLOSE_TAG = "</FRAMESET>";
    public static final String HEAD_CLOSE_TAG = "</HEAD>";
    public static final String OPTIONS = "OPTIONS";
    public static final String GET = "GET";
    public static final String POST = "POST";
    public static final String PUT = "PUT";
    public static final String PATCH = "PATCH";
    public static final String DELETE = "DELETE";
    public static final String HEAD = "HEAD";

    // HTTP caching headers
    public static final String ETAG_HEADER = "ETag";
    public static final String CACHE_CONTROL_HEADER = "Cache-Control";
    public static final String IF_NONE_MATCH_HEADER = "If-None-Match";
    public static final String CACHE_CONTROL_PRIVATE_MUST_REVALIDATE = "private, must-revalidate";
    public static final String CACHE_CONTROL_PRIVATE_NO_CACHE = "private, no-cache";
    public static final String LOCATION_PATH = "/location/";
    public static final String EMAIL_PATH = "/email";
    public static final String EMAIL_SEND_PATH = "/email/send";
    public static final String EMAIL_CONFIG_PATH = "/email/config";
    public static final String EMAIL_ATTACHMENTS_PATH = "/email/attachments";
    public static final String TOOLBAR_PATH = "/toolbar";
    public static final String SAVED_VIEW_PATH = "/saved-views";
    public static final String GRID_CONFIGURATION_PATH = "/grid-configuration";
    public static final String REPORT_AND_PROCESS_PATH = "/report-and-process/";
    public static final String PROCESS_PATH = "/process/";
    public static final String PROCESS_EXECUTION_PATH = "/process-execution";
    public static final String PROCESS_MONITOR_PATH = "/process-monitor";
    public static final String PROCESS_MONITOR_DETAIL_PATH = PROCESS_MONITOR_PATH + "/";
    public static final String INSTANCE_PURPOSE_PATH = "/instance-purpose";
    public static final String FORM_PERSONALIZATION_PATH = "/form-personalization";
    public static final String UI_EXTENSIONS_PATH = "/ui-extensions";
    public static final String FORMATS_PATH = "/formats";
    public static final String LOCALE_KEY = "Locale";
    public static final String DEFAULT_LOCALE = "en_US";
    public static final String PUBLIC_JS_PATH = "/web/js/";
    public static final String DASHBOARD_PATH = "/dashboard/";
    public static final String WIDGET_DATA_PATH = "/widget/";
    public static final String WIDGET_CLASSES_PATH = "/widget/classes";
    public static final String FAVORITES_PATH = "/favorites";
    public static final String RECENT_DOCUMENTS_PATH = "/recent-documents";
    public static final String RECENT_ITEMS_PATH = "/recent-items";
    public static final String CHANGE_PROFILE_PATH = "/change-profile";
    public static final String LOGIN_PATH = "/login";
    public static final String LOGIN_DEFAULTS_PATH = "/login-defaults";
    public static final String LOGIN_GUARD_PATH = "/login-guard";
    /** System configuration the login screen applies before the user logs in (ForcedLoginURL). */
    public static final String LOGIN_CONFIG_PATH = "/login-config";
    /** Texts of the login screen in a given language, before the user logs in. */
    public static final String LOGIN_LABELS_PATH = "/login-labels";
    public static final String LOGIN_SESSION_PATH = "/login-session";

    // Audit Fields
    public static final String CREATION_DATE = "creationDate";
    public static final String CREATED_BY = "createdBy";
    public static final String UPDATED = "updated";
    public static final String UPDATED_BY = "updatedBy";

    // Audit DB Columns
    public static final String DB_CREATED = "Created";
    public static final String DB_CREATED_BY = "CreatedBy";
    public static final String DB_UPDATED = "Updated";
    public static final String DB_UPDATED_BY = "UpdatedBy";

    // Color
    public static final String COLOR_REFERENCE_ID = "27";
    public static final String COLOR_FIELD_NAME = "colorFieldName";

    // Window types
    public static final String JSON_WINDOW_TYPE_KEY = "windowType";

    // Window access
    /**
     * Window JSON key emitted by {@code WindowBuilder}: {@code true} when the current role has an
     * active {@code AD_Window_Access} record for the window, {@code false} when the window is
     * served through the implicit read-only fallback (no explicit grant for this role, but some
     * other role has one). The new UI reads it to render an "Access Denied" screen on deep-links,
     * since the implicit path still answers HTTP 200 with full metadata.
     * <p>
     * Same predicate as the per-field {@code isReferencedWindowAccessible} flag emitted by
     * {@code FieldBuilderWithColumn}, applied to the window itself.
     */
    public static final String JSON_IS_WINDOW_ACCESSIBLE_KEY = "isWindowAccessible";

    // === Role access JSON keys (Tab Access / Field Access / Process Access) ===
    public static final String JSON_IS_READ_ONLY_KEY = "isReadOnly";
    public static final String JSON_IS_EDITABLE_KEY = "isEditable";
    public static final String JSON_IS_UPDATABLE_KEY = "isUpdatable";
    public static final String JSON_CHECK_ON_SAVE_KEY = "checkOnSave";
    public static final String JSON_COLUMN_NAME_KEY = "columnName";
    /**
     * Key flagging a button field whose process the current role cannot run. Classic keeps such a
     * button visible but disabled (WindowSettingsActionHandler.getNotAccessibleProcesses), and so
     * does the new UI.
     */
    public static final String JSON_IS_PROCESS_ACCESSIBLE_KEY = "isProcessAccessible";
    /** Preference that makes every process of a window require an explicit Process Access grant. */
    public static final String SECURED_PROCESS_PREFERENCE = "SecuredProcess";

    // === Legacy process action JSON keys ===
    //
    // Keys used to serialize {@link com.etendoerp.metadata.builders.LegacyProcessParams}
    // into the JSON payload that {@code ProcessActionBuilder} attaches to the
    // {@code processAction} field of every legacy-iframe button. These values must
    // remain stable; the client reads them in
    // {@code client/packages/MainUI/utils/processes/manual/utils.ts:tryResolveFromApi}.

    /** Classic HTML page URL (e.g. {@code /SalesOrder/Header_Edition.html}). */
    public static final String LEGACY_URL = "url";
    /** WAD {@code Command} parameter value (e.g. {@code BUTTONDocAction104} or {@code DEFAULT}). */
    public static final String LEGACY_COMMAND = "command";
    /** DB name of the tab's primary-key column, sent as {@code keyColumnName} query param. */
    public static final String LEGACY_KEY_COLUMN_NAME = "keyColumnName";
    /** DB name of the tab's primary-key column, sent as {@code inpkeyColumnId} query param. */
    public static final String LEGACY_INP_KEY_COLUMN_ID = "inpkeyColumnId";
    /**
     * Snapshot of {@code inp*} column-name placeholders. Each entry follows
     * {@code "inp<camelCaseColumn>" → "$record.<jpaProperty>[!coercion]"}; the client
     * resolves the {@code $record.*} placeholders at button-click time.
     */
    public static final String LEGACY_ADDITIONAL_PARAMETERS = "additionalParameters";
}
