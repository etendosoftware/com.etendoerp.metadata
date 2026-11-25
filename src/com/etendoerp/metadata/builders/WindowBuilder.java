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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.codehaus.jettison.json.JSONArray;
import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.openbravo.dal.service.Restrictions;
import org.openbravo.dal.service.OBDal;
import org.openbravo.model.ad.access.FieldAccess;
import org.openbravo.model.ad.access.Role;
import org.openbravo.model.ad.access.TabAccess;
import org.openbravo.model.ad.access.WindowAccess;
import org.openbravo.model.ad.ui.Tab;
import org.openbravo.model.ad.ui.Window;
import org.openbravo.service.json.DataResolvingMode;

import org.openbravo.dal.core.OBContext;
import com.etendoerp.metadata.cache.ADCacheProvider;
import com.etendoerp.metadata.exceptions.NotFoundException;
import com.etendoerp.metadata.exceptions.UnauthorizedException;
import com.etendoerp.metadata.utils.Constants;

/**
 * Builds a JSON representation of a window including its tabs and role-based access permissions.
 */
public class WindowBuilder extends Builder {
    private static final Map<String, Boolean> tabAllowedCache = new ConcurrentHashMap<>();
    private final String id;

    /**
     * Creates a new WindowBuilder for the window with the given ID.
     *
     * @param id the database ID of the window to build
     */
    public WindowBuilder(String id) {
        this.id = id;
    }

    private static WindowAccess getWindowAccess(String id) {
        OBDal dal = OBDal.getReadOnlyInstance();
        Window adWindow = ADCacheProvider.getWindow(id);
        if (adWindow == null) {
            adWindow = dal.get(Window.class, id);
        }

        if (adWindow == null) {
            throw new NotFoundException("Window with ID " + id + " not found.");
        }

        Role role = OBContext.getOBContext().getRole();
        WindowAccess windowAccess = RoleAccessResolver.findActiveWindowAccess(role, adWindow);

        if (windowAccess == null) {
            boolean windowExistsForSomeRole = dal.createCriteria(WindowAccess.class) //
                    .add(Restrictions.eq(WindowAccess.PROPERTY_ACTIVE, true)) //
                    .add(Restrictions.eq(WindowAccess.PROPERTY_WINDOW, adWindow)) //
                    .setMaxResults(1) //
                    .uniqueResult() != null;

            if (!windowExistsForSomeRole) {
                throw new UnauthorizedException("Role " + role.getName() + " is not authorized for window " + id);
            }

            // Role has no explicit access configured: signal implicit read-only access
            return null;
        }

        return windowAccess;
    }

    /**
     * Builds the tabs of the window in dictionary order, applying the role's Tab Access and Field
     * Access exactly as Classic does: the read-only state comes from Classic's own rule and the
     * Field Access is applied on top of the complete field list of each tab.
     */
    private static JSONArray createTabsJson(WindowAccess windowAccess, List<TabAccess> tabAccesses, List<Tab> tabs) {
        final List<JSONObject> result = new ArrayList<>();
        final Map<String, TabAccess> activeTabAccessByTabId = RoleAccessResolver.indexActiveTabAccessesByTabId(
                tabAccesses);
        final Map<String, List<FieldAccess>> fieldAccessesByTabAccessId = RoleAccessResolver
                .findFieldAccessesByTabAccessId(new ArrayList<>(activeTabAccessByTabId.values()));

        for (Tab tab : tabs) {
            if (isTabAllowedCached(tab)) {
                TabAccess tabAccess = activeTabAccessByTabId.get(tab.getId());
                List<FieldAccess> fieldAccesses = RoleAccessResolver.fieldAccessesOf(tabAccess,
                        fieldAccessesByTabAccessId);
                boolean isTabReadOnly = RoleAccessResolver.isTabReadOnly(windowAccess, tab);
                result.add(TabBuilder.withResolvedAccess(tab, tabAccess, fieldAccesses, isTabReadOnly).toJSON());
            }
        }

        return new JSONArray(result);
    }

    /**
     * Clears the cache used to store whether a tab is allowed for the current context.
     * This forces a re-evaluation of tab access permissions on subsequent requests.
     */
    public static void clearTabAllowedCache() {
        tabAllowedCache.clear();
    }

    private static boolean isTabAllowedCached(Tab tab) {
        // Implement proper displayLogic evaluation with parent tab context
        return tabAllowedCache.computeIfAbsent(tab.getId(), id -> true);
    }

    public JSONObject toJSON() {
        WindowAccess windowAccess = getWindowAccess(id);
        // getWindowAccess() returns null for the implicit read-only fallback path (no
        // AD_Window_Access for this role, but another role has one). Surface it so the client can
        // tell it apart from a real grant instead of assuming any HTTP 200 means "access granted".
        boolean isWindowAccessible = windowAccess != null;

        Window window = windowAccess != null
                ? windowAccess.getWindow()
                : OBDal.getReadOnlyInstance().get(Window.class, id);

        List<TabAccess> tabAccesses = windowAccess != null
                ? RoleAccessResolver.findTabAccesses(windowAccess)
                : Collections.emptyList();

        JSONObject windowJson = converter.toJsonObject(window, DataResolvingMode.FULL_TRANSLATABLE);

        try {
            windowJson.put("id", window.getId());
            // Written before the tabs array on purpose: createTabsJson() may throw a JSONException
            // that is only logged below, and the access signal must survive a degraded response.
            windowJson.put(Constants.JSON_IS_WINDOW_ACCESSIBLE_KEY, isWindowAccessible);
            windowJson.put("tabs", createTabsJson(windowAccess, tabAccesses, window.getADTabList()));
        } catch (JSONException e) {
            logger.error("Error creating JSON for window tabs: {}", e.getMessage(), e);
        }

        return windowJson;
    }
}
