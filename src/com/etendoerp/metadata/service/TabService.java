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

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;
import org.openbravo.model.ad.access.TabAccess;
import org.openbravo.model.ad.access.WindowAccess;
import org.openbravo.model.ad.ui.Tab;

import com.etendoerp.metadata.builders.RoleAccessResolver;
import com.etendoerp.metadata.builders.TabBuilder;
import com.etendoerp.metadata.exceptions.NotFoundException;

/** Serves GET /meta/tab/{id} with tab metadata including fields. */
public class TabService extends MetadataService {
    /**
     * Creates a new TabService for the given request/response pair.
     *
     * @param request  the HTTP request
     * @param response the HTTP response
     */
    public TabService(HttpServletRequest request, HttpServletResponse response) {
        super(request, response);
    }

    @Override
    public void process() throws IOException {
        try {
            OBContext.setAdminMode(true);
            String pathInfo = getRequest().getPathInfo();
            String tabId = extractTabId(pathInfo);

            if (tabId == null || tabId.isEmpty()) {
                throw new NotFoundException("Invalid tab path: " + pathInfo);
            }

            Tab tab = OBDal.getInstance().get(Tab.class, tabId);

            if (tab == null) {
                throw new NotFoundException("Tab not found: " + tabId);
            }

            writeWithETag(createTabBuilder(tab).toJSON());
        } finally {
            OBContext.restorePreviousMode();
        }
    }

    /**
     * Applies the role's Tab Access and Field Access when the role has an active Window Access for
     * the tab's window. Without it the tab is served as before (editable): this endpoint also feeds
     * the Pick and Execute grids, whose referenced windows are usually not granted to the role.
     */
    static TabBuilder createTabBuilder(Tab tab) {
        WindowAccess windowAccess = RoleAccessResolver.findActiveWindowAccess(OBContext.getOBContext().getRole(),
                tab.getWindow());
        if (windowAccess == null) {
            return new TabBuilder(tab, null, false);
        }

        TabAccess tabAccess = RoleAccessResolver.indexActiveTabAccessesByTabId(
                RoleAccessResolver.findTabAccesses(windowAccess)).get(tab.getId());
        boolean isTabReadOnly = RoleAccessResolver.isTabReadOnly(windowAccess, tab);
        return TabBuilder.withResolvedAccess(tab, tabAccess, RoleAccessResolver.findFieldAccesses(tabAccess),
                isTabReadOnly);
    }

    /**
     * Extract the ID of the tab path from request
     * Handles paths like: /etendo/sws/com.etendoerp.metadata.meta/tab/3ACD18ADFBA8406086852B071250C481
     * Or just: /tab/3ACD18ADFBA8406086852B071250C481
     */
    private String extractTabId(String pathInfo) {
        if (pathInfo == null) {
            return null;
        }
        int tabIndex = pathInfo.indexOf("/tab/");
        if (tabIndex == -1) {
            return null;
        }

        String tabIdPart = pathInfo.substring(tabIndex + 5);

        int queryIndex = tabIdPart.indexOf('?');
        if (queryIndex != -1) {
            tabIdPart = tabIdPart.substring(0, queryIndex);
        }

        if (tabIdPart.endsWith("/")) {
            tabIdPart = tabIdPart.substring(0, tabIdPart.length() - 1);
        }

        return tabIdPart;
    }
}