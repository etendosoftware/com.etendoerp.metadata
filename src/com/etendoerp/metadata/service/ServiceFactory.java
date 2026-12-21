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

package com.etendoerp.metadata.service;

import javax.servlet.RequestDispatcher;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import com.etendoerp.metadata.exceptions.InternalServerException;
import com.etendoerp.metadata.exceptions.NotFoundException;
import com.etendoerp.metadata.utils.LegacyUtils;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiFunction;

import static com.etendoerp.metadata.utils.Constants.*;

/**
 * Routes incoming HTTP requests to the appropriate MetadataService implementation.
 *
 * @author luuchorocha
 */
public final class ServiceFactory {

    private ServiceFactory() {
    }

    private static final Logger log = LogManager.getLogger(ServiceFactory.class);

    private static final Map<String, BiFunction<HttpServletRequest, HttpServletResponse, MetadataService>> EXACT_MATCH_SERVICES = new LinkedHashMap<>();
    private static final Map<String, BiFunction<HttpServletRequest, HttpServletResponse, MetadataService>> PREFIX_MATCH_SERVICES = new LinkedHashMap<>();

    static {
        // Exact match services
        EXACT_MATCH_SERVICES.put(SESSION_PATH, SessionService::new);
        EXACT_MATCH_SERVICES.put(MENU_PATH, MenuService::new);
        EXACT_MATCH_SERVICES.put(MESSAGE_PATH, MessageService::new);
        EXACT_MATCH_SERVICES.put(LABELS_PATH, LabelsService::new);
        EXACT_MATCH_SERVICES.put(PREFERENCES_PATH, PreferencesService::new);
        EXACT_MATCH_SERVICES.put(WIDGET_CLASSES_PATH, WidgetClassesService::new);
        EXACT_MATCH_SERVICES.put(EMAIL_SEND_PATH, EmailSendService::new);
        EXACT_MATCH_SERVICES.put(EMAIL_CONFIG_PATH, EmailConfigService::new);
        EXACT_MATCH_SERVICES.put(EMAIL_ATTACHMENTS_PATH, EmailAttachmentService::new);
        EXACT_MATCH_SERVICES.put(CHANGE_PROFILE_PATH, ChangeProfileService::new);
        EXACT_MATCH_SERVICES.put(LOGIN_PATH, LoginService::new);
        EXACT_MATCH_SERVICES.put(LOGIN_DEFAULTS_PATH, LoginDefaultsService::new);
        EXACT_MATCH_SERVICES.put(LOGIN_GUARD_PATH, LoginGuardService::new);
        EXACT_MATCH_SERVICES.put(LOGIN_CONFIG_PATH, LoginConfigService::new);
        EXACT_MATCH_SERVICES.put(LOGIN_LABELS_PATH, LoginLabelsService::new);
        EXACT_MATCH_SERVICES.put(LOGIN_SESSION_PATH, LoginSessionService::new);
        EXACT_MATCH_SERVICES.put(LOGOUT_PATH, LogoutService::new);
        EXACT_MATCH_SERVICES.put(RECENT_DOCUMENTS_PATH, RecentDocumentsService::new);
        EXACT_MATCH_SERVICES.put(GRID_CONFIGURATION_PATH, GridConfigurationService::new);
        EXACT_MATCH_SERVICES.put(RECENT_ITEMS_PATH, RecentItemsService::new);
        EXACT_MATCH_SERVICES.put(PROCESS_MONITOR_PATH, ProcessMonitorService::new);
        EXACT_MATCH_SERVICES.put(INSTANCE_PURPOSE_PATH, InstancePurposeService::new);
        EXACT_MATCH_SERVICES.put(FORM_PERSONALIZATION_PATH, FormPersonalizationService::new);
        EXACT_MATCH_SERVICES.put(UI_EXTENSIONS_PATH, UiExtensionsService::new);
        EXACT_MATCH_SERVICES.put(FORMATS_PATH, FormatsService::new);

        // Prefix match services (order matters for overlapping prefixes)
        PREFIX_MATCH_SERVICES.put(WINDOW_PATH, WindowService::new);
        PREFIX_MATCH_SERVICES.put(TAB_PATH, TabService::new);
        PREFIX_MATCH_SERVICES.put(LANGUAGE_PATH, LanguageService::new);
        PREFIX_MATCH_SERVICES.put(LOCATION_PATH, LocationMetadataService::new);
        PREFIX_MATCH_SERVICES.put(TOOLBAR_PATH, ToolbarService::new);
        PREFIX_MATCH_SERVICES.put(SAVED_VIEW_PATH, SavedViewService::new);
        PREFIX_MATCH_SERVICES.put(REPORT_AND_PROCESS_PATH, ReportAndProcessService::new);
        PREFIX_MATCH_SERVICES.put(PROCESS_EXECUTION_PATH, ProcessExecutionService::new);
        PREFIX_MATCH_SERVICES.put(PROCESS_MONITOR_DETAIL_PATH, ProcessMonitorService::new);
        PREFIX_MATCH_SERVICES.put(PROCESS_PATH, ProcessMetadataService::new);
        PREFIX_MATCH_SERVICES.put(DASHBOARD_PATH, DashboardService::new);
        PREFIX_MATCH_SERVICES.put(FAVORITES_PATH, FavoritesService::new);
        PREFIX_MATCH_SERVICES.put(WIDGET_DATA_PATH, WidgetDataService::new);
        PREFIX_MATCH_SERVICES.put(EMAIL_PATH, EmailService::new);
        PREFIX_MATCH_SERVICES.put(LEGACY_PATH, LegacyService::new);
    }

    private static MetadataService buildLegacyForwardService(HttpServletRequest req, HttpServletResponse res,
            String path) {
        return new MetadataService(req, res) {
            @Override
            public void process() throws ServletException, IOException {
                try {
                    handleLegacySession(req, path);
                    forwardToPath(req, res, path);
                } catch (Exception e) {
                    rethrowLegacyException(e);
                }
            }
        };
    }

    private static void handleLegacySession(HttpServletRequest req, String path) {
        LegacyUtils.UsedByLinkSessionKey key = LegacyUtils.resolveUsedByLinkSessionKey(req, path);
        if (key == null) {
            return;
        }

        HttpSession session = req.getSession(true);
        session.setAttribute(key.windowId() + "|" + key.columnName(), key.recordId());
    }

    private static void forwardToPath(HttpServletRequest req, HttpServletResponse res, String path)
            throws ServletException, IOException {
        RequestDispatcher dispatcher = req.getServletContext().getRequestDispatcher(path);
        if (dispatcher == null) {
            throw new ServletException("No dispatcher found for path: " + path);
        }
        dispatcher.forward(req, res);
    }

    private static void rethrowLegacyException(Exception e) throws ServletException, IOException {
        if (e instanceof ServletException)
            throw (ServletException) e;
        if (e instanceof IOException)
            throw (IOException) e;
        throw new InternalServerException("Failed to forward legacy request: " + e.getMessage(), e);
    }

    /**
     * Normalizes the request's path info by stripping the legacy SWS/meta servlet-name
     * prefixes, so it can be matched against the exact/prefix routing tables.
     *
     * @param req the incoming HTTP request
     * @return the normalized path, or an empty string if the request has no path info
     */
    public static String normalizePath(final HttpServletRequest req) {
        return req.getPathInfo() != null
                ? req.getPathInfo()
                    .replace("/com.etendoerp.metadata.meta/", "/")
                    .replace("/com.etendoerp.metadata.sws/", "/")
                : "";
    }

    /**
     * Returns the MetadataService that handles the given request path.
     *
     * @param req the incoming HTTP request
     * @param res the HTTP response
     * @return the matching service instance
     */
    public static MetadataService getService(final HttpServletRequest req, final HttpServletResponse res) {
        final String path = normalizePath(req);

        // Check exact matches first
        if (EXACT_MATCH_SERVICES.containsKey(path)) {
            return EXACT_MATCH_SERVICES.get(path).apply(req, res);
        }

        // Check prefix matches
        for (Map.Entry<String, BiFunction<HttpServletRequest, HttpServletResponse, MetadataService>> entry : PREFIX_MATCH_SERVICES
                .entrySet()) {
            if (path.startsWith(entry.getKey())) {
                return entry.getValue().apply(req, res);
            }
        }

        // Check legacy paths
        if (LegacyUtils.isLegacyPath(path)) {
            return buildLegacyForwardService(req, res, path);
        }

        throw new NotFoundException();
    }
}
