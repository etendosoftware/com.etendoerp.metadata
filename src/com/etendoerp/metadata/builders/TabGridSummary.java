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

import java.util.Optional;

import org.hibernate.criterion.Order;
import org.hibernate.criterion.Restrictions;
import org.openbravo.client.application.ApplicationConstants;
import org.openbravo.client.application.GCSystem;
import org.openbravo.client.application.GCTab;
import org.openbravo.client.application.window.StandardWindowComponent;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBCriteria;
import org.openbravo.dal.service.OBDal;
import org.openbravo.model.ad.datamodel.Table;
import org.openbravo.model.ad.ui.Tab;

/**
 * Resolves whether the grid of a tab may show summary functions (the summary row), with the same rules as Etendo
 * Classic ({@code OBViewGridComponent.getAllowSummaryFunctions}):
 * <ol>
 * <li>a tab whose table is HQL or datasource based never allows them;</li>
 * <li>otherwise the tab's grid configuration decides when it says yes or no; the first one by sequence number and
 * id, as {@code StandardWindowComponent} picks it ({@code D} means "use the default");</li>
 * <li>otherwise the system grid configuration decides;</li>
 * <li>otherwise they are allowed.</li>
 * </ol>
 */
public final class TabGridSummary {

  /** Key of the flag in the tab JSON. */
  public static final String ALLOW_SUMMARY_FUNCTIONS = "allowSummaryFunctions";

  static final String TAB_CONFIG_YES = "Y";
  static final String TAB_CONFIG_NO = "N";

  private TabGridSummary() {
  }

  /**
   * Resolves whether the grid of a tab allows summary functions.
   *
   * @param tab the tab whose grid is shown
   * @return {@code true} when summary functions are allowed
   */
  public static boolean resolve(Tab tab) {
    if (isQueryBasedTable(tab.getTable())) {
      return false;
    }
    OBContext.setAdminMode(true);
    try {
      String tabConfig = getTabConfigValue(tab);
      if (TAB_CONFIG_YES.equals(tabConfig)) {
        return true;
      }
      if (TAB_CONFIG_NO.equals(tabConfig)) {
        return false;
      }
      return getSystemConfigValue();
    } finally {
      OBContext.restorePreviousMode();
    }
  }

  /**
   * Whether the data of a table comes from an HQL query or a datasource instead of the table itself.
   *
   * @param table the table of the tab
   * @return {@code true} for HQL and datasource based tables
   */
  static boolean isQueryBasedTable(Table table) {
    String dataOriginType = table.getDataOriginType();
    return ApplicationConstants.HQLBASEDTABLE.equals(dataOriginType)
        || ApplicationConstants.DATASOURCEBASEDTABLE.equals(dataOriginType);
  }

  /**
   * The summary setting of the tab's grid configuration.
   *
   * @param tab the tab
   * @return {@code Y}, {@code N}, {@code D} or {@code null} when the tab has no grid configuration
   */
  static String getTabConfigValue(Tab tab) {
    OBCriteria<GCTab> criteria = OBDal.getInstance().createCriteria(GCTab.class);
    criteria.add(Restrictions.eq(GCTab.PROPERTY_TAB, tab));
    criteria.addOrder(Order.asc(GCTab.PROPERTY_SEQNO));
    criteria.addOrder(Order.asc(GCTab.PROPERTY_ID));
    criteria.setMaxResults(1);
    GCTab tabConfig = (GCTab) criteria.uniqueResult();
    return tabConfig == null ? null : tabConfig.getAllowSummaryFunctions();
  }

  /**
   * The summary setting of the system grid configuration.
   *
   * @return its value, or {@code true} when there is no system grid configuration
   */
  static boolean getSystemConfigValue() {
    Optional<GCSystem> systemConfig = StandardWindowComponent.getSystemGridConfig();
    return systemConfig.map(config -> !Boolean.FALSE.equals(config.isAllowSummaryFunctions())).orElse(true);
  }
}
